package dev.sixik.unigui.xaml.text;

import dev.sixik.unigui.widgets.interaction.CodeAction;
import dev.sixik.unigui.widgets.interaction.CodeDiagnostic;
import dev.sixik.unigui.widgets.interaction.CodeEditor;
import dev.sixik.unigui.widgets.interaction.CompletionContext;
import dev.sixik.unigui.widgets.interaction.CompletionItem;
import dev.sixik.unigui.widgets.interaction.XmlCodeEditor;
import dev.sixik.unigui.xaml.UiDiagnostic;
import dev.sixik.unigui.xaml.edit.NodePath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Подсказки, описания и исправления XAML; каретка в примерах отмечена знаком {@code |}. */
class XamlAssistTest {
    private static final String COMPONENT = """
            <Component xmlns:x="unigui/lang" x:Name="Card">
                <Component.Contract>
                    <Param Name="Title" Type="string" Default="Hi" Description="Card title"/>
                    <Param Name="Open" Type="bool"/>
                    <Event Name="Closed" Direction="Out"/>
                </Component.Contract>
                <VBox id="root">
                    %s
                </VBox>
            </Component>
            """;

    private static CompletionContext at(String marked) {
        int caret = marked.indexOf('|');
        return new CompletionContext(marked.replace("|", ""), "xaml", caret, caret, caret);
    }

    private static List<CompletionItem> complete(String marked) {
        return XamlAssist.DEFAULT.complete(at(marked));
    }

    private static List<String> labels(String marked) {
        return complete(marked).stream().map(CompletionItem::labelPlainText).toList();
    }

    /** Исправления места, отмеченного знаком {@code |}. */
    private static List<CodeAction> fixes(String marked) {
        CompletionContext context = at(marked);
        int line = 1;
        int column = 1;
        for (int i = 0; i < context.cursorIndex(); i++) {
            column++;
            if (context.text().charAt(i) == '\n') {
                line++;
                column = 1;
            }
        }
        return XamlAssist.DEFAULT.actions(context,
                List.of(new CodeEditor.Diagnostic(CodeEditor.Severity.ERROR, line, column, "problem")));
    }

    private static String fixed(String marked, String title) {
        CodeAction action = fixes(marked).stream().filter(item -> item.title().equals(title)).findFirst()
                .orElseThrow(() -> new AssertionError(title + " not in " + fixes(marked)));
        return action.applyTo(marked.replace("|", ""));
    }

    // ------------------------------------------------------------------ разбор

    @Test
    void richTextSuggestsRunsAndTheirAttributesOnlyInTextWidgets() {
        assertTrue(labels("<Label><|").contains("Label.RichText"));
        assertFalse(labels("<TextField><|").contains("TextField.RichText"));
        assertFalse(labels("<Button text='Hi'><|").contains("Button.RichText"));
        assertEquals(List.of("Run"), labels("<Label><Label.RichText><|"));
        assertTrue(labels("<Button><Button.RichText><Run |").containsAll(List.of("color", "text", "font", "fontSize")));
        var sources = labels(COMPONENT.formatted("<Label><Label.RichText><Run text='|'/></Label.RichText></Label>"));
        assertTrue(sources.containsAll(List.of("{Param Title}", "{Param Open}", "{Binding }", "{Translate }", "{Icon }")), sources.toString());
    }

    @Test
    void unfinishedTagDoesNotSwallowTheRest() {
        XamlText text = XamlText.scan("<VBox>\n  <Button te\n  <Label text=\"a\"/>\n</VBox>");
        assertEquals(List.of("VBox", "Button", "Label"), text.elements().stream().map(XamlText.Element::name).toList());
        assertTrue(text.root().orElseThrow().closed());
        assertFalse(text.elements().get(1).closed());
        assertEquals(2, text.root().orElseThrow().nodes().size());
    }

    @Test
    void unclosedQuoteEndsOnItsLine() {
        XamlText text = XamlText.scan("<VBox><Button text=\"abc\n  id=\"b\"/></VBox>");
        assertEquals("abc", text.elements().get(1).value("text").orElseThrow());
        assertEquals("b", text.elements().get(1).value("id").orElseThrow());
    }

    @Test
    void pathsMatchDocumentNodes() {
        String source = "<VBox><VBox.Resources><Style x:Key=\"a\"/></VBox.Resources><Label/><HBox><Button/></HBox></VBox>";
        XamlText text = XamlText.scan(source);
        XamlText.Element button = text.elements().stream().filter(e -> e.name().equals("Button")).findFirst().orElseThrow();
        assertEquals(List.of(new NodePath.Step(null, 1), new NodePath.Step(null, 0)), button.path().steps());
        assertEquals(button, text.find(button.path()).orElseThrow());
        XamlText.Element style = text.elements().stream().filter(e -> e.name().equals("Style")).findFirst().orElseThrow();
        assertEquals(style, text.find(style.path()).orElseThrow());
    }

    @Test
    void scannerSurvivesEveryPrefix() {
        String source = COMPONENT.formatted("<!-- c --><Button text='{Param Title}' onClick=\"{Raise Closed}\"/><![CDATA[<a>]]>");
        for (int i = 0; i <= source.length(); i++) {
            String prefix = source.substring(0, i);
            CompletionContext context = new CompletionContext(prefix, "xaml", i, i, i);
            XamlAssist.DEFAULT.complete(context);
            XamlAssist.DEFAULT.hover(context);
            XamlAssist.locate(prefix, List.of(new UiDiagnostic("x", 1, 1)));
        }
    }

    // ------------------------------------------------------------------ подсказки

    @Test
    void elementsAreOfferedByPlace() {
        assertTrue(labels("<VBox><Bu|</VBox>").contains("Button"));
        assertTrue(labels("<VBox><|</VBox>").contains("VBox.Resources"));
        assertFalse(labels("<VBox><|</VBox>").contains("Param"));
        assertEquals(List.of("Param", "Var", "Event"),
                labels("<Component x:Name=\"A\"><Component.Contract><|</Component.Contract></Component>"));
    }

    @Test
    void closingTagNamesTheOpenElement() {
        assertEquals(List.of("VBox"), labels("<VBox><Label/></|"));
        assertEquals("VBox>", complete("<VBox><Label/></|").get(0).insertText());
    }

    @Test
    void attributesSkipUsedOnesAndOpenTheirValues() {
        List<String> labels = labels("<Button id=\"a\" |/>");
        assertFalse(labels.contains("id"));
        assertTrue(labels.indexOf("text") < labels.indexOf("zIndex"));
        CompletionItem align = complete("<Button |/>").stream().filter(i -> i.labelPlainText().equals("align")).findFirst()
                .orElseThrow();
        assertEquals("align=\"\"", align.insertText());
        assertEquals("align=\"".length(), align.caretOffset());
        assertTrue(align.continues());
        assertFalse(align.description().isEmpty());
    }

    @Test
    void renamingAnAttributeKeepsItsValue() {
        CompletionItem text = complete("<Button te|=\"a\"/>").stream().filter(i -> i.labelPlainText().equals("text"))
                .findFirst().orElseThrow();
        assertEquals("text", text.insertText());
    }

    @Test
    void valuesFollowThePropertyType() {
        assertTrue(labels("<Button enabled=\"|\"/>").containsAll(List.of("true", "false")));
        String component = COMPONENT.formatted("<Button text=\"|\" />");
        assertTrue(labels(component).containsAll(List.of("{Param Title}", "{Binding }")));
        assertEquals(List.of("true", "false", "{Param Open}"),
                labels(COMPONENT.formatted("<Button enabled=\"|\"/>")).subList(0, 3));
        assertTrue(labels(COMPONENT.formatted("<Button onClick=\"|\"/>")).contains("{Raise Closed}"));
        assertTrue(labels(COMPONENT.formatted("<Button text=\"He|\"/>")).isEmpty());
    }

    @Test
    void typesOfParametersAndWiresAreOffered() {
        assertTrue(labels("<Component x:Name=\"A\"><Component.Contract><Param Name=\"a\" Type=\"|\"/></Component.Contract></Component>")
                .containsAll(List.of("string", "int", "bool")));
        String graph = "<Component x:Name=\"A\"><Component.Graph><Node Id=\"n1\" Type=\"Event.Construct\"/>"
                + "<Wire From=\"|\"/></Component.Graph></Component>";
        assertTrue(labels(graph).stream().anyMatch(label -> label.startsWith("n1.")), labels(graph).toString());
        assertTrue(labels("<Component x:Name=\"A\"><Component.Graph><Node Type=\"|\"/></Component.Graph></Component>")
                .contains("Event.Construct"));
    }

    @Test
    void listOpensOnlyWhereItHelps() {
        assertTrue(XamlAssist.DEFAULT.triggers(at("<VBox><|"), '<'));
        assertTrue(XamlAssist.DEFAULT.triggers(at("<Button t|/>"), 't'));
        assertFalse(XamlAssist.DEFAULT.triggers(at("<Button |/>"), ' '));
        assertTrue(XamlAssist.DEFAULT.triggers(at("<Button enabled=\"|\"/>"), '"'));
        assertFalse(XamlAssist.DEFAULT.triggers(at("<Button width=\"1|\"/>"), '1'));
        assertFalse(XamlAssist.DEFAULT.triggers(at("<VBox> |</VBox>"), ' '));
        assertFalse(XamlAssist.DEFAULT.triggers(at("<!-- <B| -->"), 'B'));
    }

    // ------------------------------------------------------------------ описания

    @Test
    void hoverExplainsTypesPropertiesAndReferences() {
        assertTrue(XamlAssist.DEFAULT.hover(at("<But|ton/>")).orElseThrow().title().startsWith("Button"));
        assertEquals("text: string", XamlAssist.DEFAULT.hover(at("<Button te|xt=\"a\"/>")).orElseThrow().title());
        var param = XamlAssist.DEFAULT.hover(at(COMPONENT.formatted("<Button text=\"{Par|am Title}\"/>"))).orElseThrow();
        assertEquals("Param Title: string", param.title());
        assertEquals("Card title\nDefault: Hi", param.body());
        assertTrue(XamlAssist.DEFAULT.hover(at("<VBox> | </VBox>")).isEmpty());
    }

    // ------------------------------------------------------------------ исправления

    @Test
    void misspelledNamesAreCorrected() {
        assertEquals("<VBox><Button></Button></VBox>",
                fixed("<VBox>|<Buton></Buton></VBox>", "Change to <Button>"));
        assertEquals("<Button text=\"a\"/>", fixed("<Button |txet=\"a\"/>", "Change to 'text'"));
        assertEquals("<Button/>", fixed("<Button |foo=\"a\"/>", "Remove 'foo'"));
    }

    @Test
    void wrongValuesAreCorrected() {
        assertEquals("<Button enabled=\"true\"/>", fixed("<Button |enabled=\"ture\"/>", "Change to 'true'"));
        assertEquals("<Button radius=\"4\"/>", fixed("<Button |radius=\"4px\"/>", "Change to '4'"));
        assertEquals("<Button text=\"a\"/>", fixed("<Button |text=a/>", "Put the value in quotes"));
    }

    @Test
    void missingDeclarationIsCreatedInTheContract() {
        String result = fixed(COMPONENT.formatted("<Button |text=\"{Param Subtitle}\"/>"), "Create parameter 'Subtitle'");
        assertTrue(result.contains("""
                        <Event Name="Closed" Direction="Out"/>
                        <Param Name="Subtitle" Type="string"/>
                    </Component.Contract>
                """), result);
        String event = fixed("<Component x:Name=\"A\">\n    <Button |onClick=\"{Raise Go}\"/>\n</Component>",
                "Create event 'Go'");
        assertTrue(event.startsWith("""
                <Component x:Name="A">
                    <Component.Contract>
                        <Event Name="Go" Direction="Out"/>
                    </Component.Contract>
                    <Button"""), event);
    }

    @Test
    void tagsAreClosed() {
        assertEquals("<VBox>\n  <HBox>\n    <Label/>\n  </HBox>\n</VBox>",
                fixed("<VBox>\n  <HBox>\n    <Label/>\n|</VBox>", "Close <HBox>"));
        assertEquals("<VBox><Label/></VBox>", fixed("<VBox><Label/>|</VBx>", "Change to </VBox>"));
        assertEquals("<VBox/>", fixed("<VBox/>|</VBox>", "Remove the extra closing tag"));
    }

    @Test
    void duplicateIdGetsFreeNumber() {
        assertEquals("<VBox><Label id=\"a\"/><Label id=\"a2\"/></VBox>",
                fixed("<VBox><Label id=\"a\"/>|<Label id=\"a\"/></VBox>", "Rename to 'a2'"));
    }

    /** Весь путь, как в редакторе: проверка находит ошибку, первое исправление её убирает. */
    @ParameterizedTest
    @ValueSource(strings = {
            "<VBox><Buton/></VBox>",
            "<VBox><Button txet=\"a\"/></VBox>",
            "<VBox><Button text=a/></VBox>",
            "<VBox><Button text/></VBox>",
            "<VBox><Button text=\"a/>\n<Label/></VBox>",
            "<VBox><Button\n</VBox>",
            "<VBox>\n  <HBox>\n    <Label/>\n</VBox>",
            "<VBox><Label/></VBx>",
            "<VBox><Label/>",
            "<VBox><Label id=\"a\"/><Label id=\"a\"/></VBox>",
            "<VBox><Label text=\"a\" text=\"b\"/></VBox>",
            "<VBox><Button enabled=\"ture\"/></VBox>",
            "<Component xmlns:x=\"https://unigui.dev/xaml\" x:Name=\"A\">\n  <Label text=\"{Param Title}\"/>\n</Component>",
            "<Component xmlns:x=\"https://unigui.dev/xaml\" x:Name=\"A\">\n  <Button onClick=\"{Raise Go}\"/>\n</Component>",
            "<Component xmlns:x=\"https://unigui.dev/xaml\" x:Name=\"A\">\n  <Component.Contract>\n"
                    + "    <Param Name=\"a\" Type=\"strng\"/>\n  </Component.Contract>\n  <Label/>\n</Component>"})
    void firstFixRemovesTheProblem(String source) {
        XmlCodeEditor editor = new XmlCodeEditor(source);
        editor.validateCode();
        assertFalse(editor.diagnostics().isEmpty(), source);
        CompletionContext context = new CompletionContext(source, "xaml", 0, 0, 0);
        List<CodeAction> actions = XamlAssist.DEFAULT.actions(context, editor.diagnostics().subList(0, 1));
        assertFalse(actions.isEmpty(), () -> "nothing offered for " + editor.diagnostics());
        String fixed = actions.get(0).applyTo(source);
        editor.text(fixed);
        editor.validateCode();
        assertEquals(List.of(), editor.diagnostics(), fixed);
    }

    @Test
    void problemsCoverTheWholeWord() {
        String source = "<VBox>\n  <Button txet=\"a\"/>\n</VBox>";
        CodeDiagnostic attribute = XamlAssist.locate(source, List.of(new UiDiagnostic("x", 2, 11))).get(0);
        assertEquals(2, attribute.line());
        assertEquals(11, attribute.column());
        assertEquals(11 + "txet=\"a\"".length(), attribute.endColumn());
    }
}

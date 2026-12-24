package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.event.FocusGainedEvent;
import dev.sixik.unigui.api.event.PointerMovedEvent;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawCommand;
import dev.sixik.unigui.api.render.DrawCommandType;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.schema.Schema;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static dev.sixik.unigui.api.style.StyleKeys.*;
import static dev.sixik.unigui.api.style.WidgetState.*;
import static org.junit.jupiter.api.Assertions.*;

class CodeEditorPartsTest {
    private static final String XML = """
            <StylePack id="test">
              <Style target="CodeEditor" id="script">
                <Part name="Gutter"><Setter property="background" value="#0066AA"/></Part>
                <Part name="LineNumbers">
                  <State name="FOCUSED"><Setter property="color" value="#FF0000"/></State>
                </Part>
                <Part name="Selection">
                  <State name="SELECTED+FOCUSED"><Setter property="color" value="#FF00FF"/></State>
                </Part>
                <Part name="Caret">
                  <State name="FOCUSED"><Setter property="color" value="#00FF00"/></State>
                </Part>
                <Part name="CompletionPopup">
                  <Setter property="background" value="#111133"/>
                  <State name="SELECTED+HOVERED"><Setter property="selectionColor" value="#DD2244"/></State>
                </Part>
              </Style>
            </StylePack>""";
    private final DrawList list = new DrawList();
    private final DefaultRenderContext draw = new DefaultRenderContext(list);
    private final DefaultUIContext ui = new DefaultUIContext().theme(StylePack.from(
            StylePackXml.toXmlString(StylePack.from(XML))));

    private static StylePart part(String name) {
        return StylePart.CODE_EDITOR.stream().filter(p -> p.name().equals(name)).findFirst().orElseThrow();
    }

    private void paint(WidgetBase widget) {
        widget.measure(new LayoutContext(400, 160));
        widget.arrange(new MutableRect(0, 0, 400, 160));
        list.clear();
        widget.renderCached(draw);
    }

    private List<DrawCommand> colored(String hex) {
        return list.commands().stream().filter(c -> c.paint() != null && c.paint().color() != null)
                .filter(c -> c.paint().color().toHexString(false).equals(hex)).toList();
    }

    private List<String> numbers(String hex) {
        return colored(hex).stream().filter(c -> c.type() == DrawCommandType.TEXT)
                .map(c -> c.richText().plainText()).toList();
    }

    @Test
    void bothSchemasAndCodecsExposeOnlySupportedParts() {
        for (String name : List.of("CodeEditor", "XmlCodeEditor")) {
            var type = Schema.builtIns().type(name).orElseThrow();
            assertEquals(List.of("Gutter", "LineNumbers", "Selection", "Caret", "CompletionPopup"),
                    type.styleParts().stream().map(StylePart::name).toList());
            assertEquals(type.styleParts(), List.copyOf(StyleKeyRegistry.builtIns().parts(name)));
            for (var part : type.styleParts()) {
                for (var property : part.properties()) assertTrue(type.property(property.attribute()).orElseThrow().writable());
            }
        }
        assertFalse(StylePackXml.parseEditor(XML.replace("SELECTED+HOVERED", "CHECKED")).valid());
        assertThrows(IllegalArgumentException.class, () -> new CodeEditor().previewPart(part("Caret"), 0, 0, PRESSED));
    }

    @Test
    void oneLineCanBePreviewedWithoutMovingCaretOrLosingViewport() {
        var editor = new CodeEditor("line\n".repeat(1000));
        editor.setUiContextInternal(ui);
        editor.cursorIndex(0);
        paint(editor);
        editor.scrollTo(0, 100);
        editor.previewPart(part("LineNumbers"), 811, 0, FOCUSED);
        paint(editor);
        assertEquals(List.of("812"), numbers("#FF0000"));
        assertEquals(1, colored("#0066AA").size());
        assertFalse(editor.focused());
        assertEquals(0, editor.cursorIndex());
        editor.clearPartPreview();
        paint(editor);
        assertEquals(100f, editor.scrollY());
        assertTrue(numbers("#FF0000").isEmpty());
        editor.lineNumbersVisible(false);
        paint(editor);
        assertTrue(colored("#0066AA").isEmpty());
        assertEquals(0, editor.partCount(part("LineNumbers")));
    }

    @Test
    void selectionAndCaretUseRealDrawingWithoutSimulatingInput() {
        var editor = new CodeEditor("first\nsecond");
        editor.setUiContextInternal(ui);
        var changes = new AtomicInteger();
        editor.onTextChanged(e -> changes.incrementAndGet());
        int cursor = editor.cursorIndex();
        String before = Xaml.save(editor);
        editor.previewPart(part("Selection"), 0, 0, SELECTED.and(FOCUSED));
        paint(editor);
        assertEquals(1, colored("#FF00FF").size());
        assertFalse(editor.hasSelection());
        editor.previewPart(part("Caret"), 0, 0, FOCUSED);
        paint(editor);
        assertEquals(1, colored("#00FF00").size());
        assertTrue(colored("#FF00FF").isEmpty());
        assertEquals(cursor, editor.cursorIndex());
        assertFalse(editor.focused());
        assertFalse(editor.dirty());
        assertEquals(0, changes.get());
        assertEquals(before, Xaml.save(editor));
        editor.clearPartPreview();
        paint(editor);
        assertTrue(colored("#00FF00").isEmpty());
        editor.handle(new FocusGainedEvent(editor, null));
        editor.select(0, 3);
        paint(editor);
        assertEquals(1, colored("#FF00FF").size());
        assertEquals(1, colored("#00FF00").size());
        assertEquals(List.of("1"), numbers("#FF0000"));
    }

    @Test
    void completionPreviewDoesNotQueryProviderOrOpenRealPopup() {
        var editor = new CodeEditor("co");
        editor.setUiContextInternal(ui);
        editor.completionProvider(request -> fail("Preview must not run user code"));
        editor.previewPart(part("CompletionPopup"), 1, 0, SELECTED.and(HOVERED));
        paint(editor);
        assertEquals(1, colored("#DD2244").size());
        assertFalse(editor.completionPopupOpened());
        assertTrue(editor.activeCompletionItems().isEmpty());
        assertEquals("co", editor.text());
        editor.clearPartPreview();
        paint(editor);
        assertTrue(colored("#DD2244").isEmpty());
    }

    @Test
    void realCompletionRowsKeepTheOwnersCascadeAcrossOverlay() {
        var parent = new VBox();
        var editor = new CodeEditor("co");
        editor.completionProvider(request -> List.of(new CompletionItem("color", "color", "property", 0, 2),
                new CompletionItem("columns", "columns", "property", 0, 2)));
        parent.addChild(editor);
        parent.applyQueuedMutations();
        var overlay = new OverlayLayer().content(parent);
        overlay.setUiContextInternal(ui);
        paint(overlay);
        editor.showCompletionPopup();
        paint(overlay);
        assertTrue(editor.completionPopupOpened());
        var content = (WidgetBase) editor.completionPopup().content();
        float x = content.layoutBounds().x() + 4;
        float y = content.layoutBounds().y() + 4;
        content.handle(new PointerMovedEvent(content, x, y, 4, 4, 0));
        paint(overlay);
        assertEquals(1, colored("#DD2244").size());
        assertEquals(2, colored("#111133").size());
        parent.localStyle("CodeEditor", new MutableStyle().put(CODE_COMPLETION_SELECTION, MutableColor.fromHex("#AB12CD")));
        paint(overlay);
        assertEquals(1, colored("#AB12CD").size());
        editor.styleScope(true);
        paint(overlay);
        assertEquals(1, colored("#DD2244").size());
        editor.selectedCompletionIndex(1);
        paint(overlay);
        assertTrue(colored("#DD2244").isEmpty());
        int selection = editor.selectedCompletionIndex();
        editor.popupSelectionColor().setHex("#3366AA");
        paint(overlay);
        assertFalse(colored("#3366AA").isEmpty());
        assertEquals(selection, editor.selectedCompletionIndex());
        editor.partValue(CODE_COMPLETION_SELECTION, null);
        paint(overlay);
        assertTrue(colored("#3366AA").isEmpty());
        editor.hideCompletionPopup();
    }

    @Test
    void previewCanRevealAnOffscreenSuggestionAndRestoreTheRealList() {
        var editor = new CodeEditor();
        editor.maxVisibleCompletionItems(2);
        editor.completionProvider(request -> List.of(new CompletionItem("First", "First"),
                new CompletionItem("Second", "Second"), new CompletionItem("Last", "Last")));
        var overlay = new OverlayLayer().content(editor);
        overlay.setUiContextInternal(ui);
        paint(overlay);
        editor.showCompletionPopup();
        paint(overlay);
        int original = editor.selectedCompletionIndex();
        editor.previewPart(part("CompletionPopup"), 2, 0, SELECTED.and(HOVERED));
        paint(overlay);
        assertEquals(1, colored("#DD2244").size());
        assertEquals(original, editor.selectedCompletionIndex());
        editor.clearPartPreview();
        paint(overlay);
        assertTrue(editor.completionPopupOpened());
        assertTrue(list.commands().stream().anyMatch(c -> c.type() == DrawCommandType.TEXT
                && c.richText().plainText().equals("First")));
        assertTrue(list.commands().stream().noneMatch(c -> c.type() == DrawCommandType.TEXT
                && c.richText().plainText().equals("Last")));
        editor.hideCompletionPopup();
    }

    @Test
    void realGutterHoverMovesTheLineColorWithoutChangingTokenColors() {
        var editor = new CodeEditor("one\ntwo\nthree");
        editor.setUiContextInternal(ui);
        editor.style(s -> s.put(CODE_LINE_NUMBER_COLOR, HOVERED, MutableColor.fromHex("#123ABC")));
        paint(editor);
        for (int line = 1; line <= 2; line++) {
            String number = Integer.toString(line);
            var bounds = list.commands().stream().filter(c -> c.type() == DrawCommandType.TEXT
                    && c.richText().plainText().equals(number)).findFirst().orElseThrow().bounds();
            float x = bounds.x() + 1, y = bounds.y() + 1;
            editor.handle(new PointerMovedEvent(editor, x, y, x, y, 0));
            paint(editor);
            assertEquals(List.of(number), numbers("#123ABC"));
        }
    }

    @Test
    void localOverridesRoundTripAndClearingRestoresTheme() {
        var editor = (CodeEditor) Xaml.load("""
                <CodeEditor text="code" gutterColor="#AABBCC" lineNumberColor="#112233"
                    caretColor="#114422" popupSelectionColor="#772211" selectionColor="#FFCC00"/>""");
        for (var copy : List.of(editor, (CodeEditor) Xaml.load(Xaml.save(editor)),
                (CodeEditor) Xaml.load(Xaml.saveBaml(editor)))) {
            copy.setUiContextInternal(ui);
            paint(copy);
            assertEquals(1, colored("#AABBCC").size());
            assertEquals(List.of("1"), numbers("#112233"));
            assertNotNull(copy.partValue(CARET_COLOR));
            assertNotNull(copy.partValue(CODE_COMPLETION_SELECTION));
            copy.partValue(CODE_GUTTER_COLOR, null);
            paint(copy);
            assertEquals(1, colored("#0066AA").size());
            copy.gutterColor().setHex("#123ABC");
            paint(copy);
            assertEquals(1, colored("#123ABC").size());
        }
    }

    @Test
    void xmlEditorKeepsTokenRunsAndDiagnosticsAlongsideParts() {
        var editor = new XmlCodeEditor("<Button/>");
        editor.setUiContextInternal(new DefaultUIContext().theme(StylePack.from(XML.replace("CodeEditor", "XmlCodeEditor"))));
        editor.autoValidate(false);
        editor.errorColor().setHex("#EF0044");
        editor.diagnostics(List.of(new CodeEditor.Diagnostic(CodeEditor.Severity.ERROR, 1, 2, "problem")));
        paint(editor);
        assertEquals(1, colored("#0066AA").size());
        assertFalse(colored("#EF0044").isEmpty());
        assertTrue(list.commands().stream().anyMatch(c -> c.type() == DrawCommandType.TEXT
                && c.richText().runs().size() > 1 && c.richText().plainText().contains("Button")));
    }
}

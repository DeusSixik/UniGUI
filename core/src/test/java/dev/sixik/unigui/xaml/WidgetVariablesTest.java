package dev.sixik.unigui.xaml;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.Checkbox;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.widgets.interaction.Slider;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.bind.XamlCommandRegistry;
import dev.sixik.unigui.xaml.component.ParamType;
import dev.sixik.unigui.xaml.component.Promotions;
import dev.sixik.unigui.xaml.component.Renames;
import dev.sixik.unigui.xaml.component.WidgetRoot;
import dev.sixik.unigui.xaml.component.WidgetVariables;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.load.DocumentValidator;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.logic.GraphDefinition;
import dev.sixik.unigui.xaml.logic.GraphEdits;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Связь виджетов и графа: имена, события со значением, чтение свойств и места использования. */
final class WidgetVariablesTest {
    private static Widget load(EditorSession session) {
        return Xaml.loadScreen(session.text(), LoadOptions.DEFAULT).root();
    }

    private static <T> T find(Widget root, String id, Class<T> type) {
        return type.cast(Xaml.find(root, id).orElseThrow());
    }

    private static UiNode node(EditorSession session, String name) {
        return WidgetVariables.find(session.document().root(), name).orElseThrow();
    }

    private static void add(EditorSession session, String id, String type, Map<String, String> attributes) {
        assertTrue(session.apply(GraphEdits.addNode(session.document().root(), id, type, attributes, 0, 0)),
                session.diagnostics(EditorSession.Channel.EDIT).toString());
    }

    private static void wire(EditorSession session, String from, String to) {
        assertTrue(session.apply(GraphEdits.connect(session.document().root(), from, to)),
                session.diagnostics(EditorSession.Channel.EDIT).toString());
    }

    private static void valid(EditorSession session) {
        var problems = new DocumentValidator(session.schema()).validate(session.document()).diagnostics();
        assertTrue(problems.isEmpty(), problems + "\n" + session.text());
    }

    // ------------------------------------------------------------------ счётчик

    @Test
    void aCounterIsBuiltFromAPlainScreenWithoutWritingXaml() {
        EditorSession session = EditorSession.create("<VBox><Label id=\"count\" text=\"0\"/><Button id=\"plus\" text=\"+\"/></VBox>");
        assertEquals("CountText", Promotions.promote(session, node(session, "count"), "text",
                Promotions.Kind.VARIABLE, ParamType.INT).orElseThrow());
        String event = Promotions.handler(session, node(session, "plus"), "onClick").orElseThrow();
        add(session, "get", "Var.Get", Map.of("Name", "CountText"));
        add(session, "sum", "Math.Add", Map.of("b", "1"));
        add(session, "set", "Var.Set", Map.of("Name", "CountText"));
        wire(session, "get.value", "sum.a");
        wire(session, "sum.result", "set.value");
        wire(session, event + ".then", "set.exec");
        valid(session);

        Widget screen = load(session);
        Label count = find(screen, "count", Label.class);
        assertEquals("0", count.text());
        for (int i = 0; i < 3; i++) find(screen, "plus", Button.class).click();
        assertEquals("3", count.text());
    }

    @Test
    void aLabelIsWrittenAndReadByName() {
        EditorSession session = EditorSession.create("<VBox><Label id=\"a\" text=\"2\"/><Label id=\"b\"/><Button id=\"go\"/></VBox>");
        String event = Promotions.handler(session, node(session, "go"), "onClick").orElseThrow();
        add(session, "sum", "Math.Add", Map.of("a", "1", "b", "1"));
        add(session, "show", "Widget.Set", Map.of("Target", "a", "Property", "text"));
        add(session, "read", "Widget.Get", Map.of("Target", "a", "Property", "text"));
        add(session, "copy", "Widget.Set", Map.of("Target", "b", "Property", "text"));
        add(session, "seen", "Widget.Get", Map.of("Target", "a", "Property", "visibility"));
        add(session, "hide", "Widget.Set", Map.of("Target", "go", "Property", "visibility"));
        wire(session, event + ".then", "show.exec");
        wire(session, "sum.result", "show.value");
        wire(session, "show.then", "copy.exec");
        wire(session, "read.value", "copy.value");
        wire(session, "copy.then", "hide.exec");
        wire(session, "seen.value", "hide.value");
        valid(session);

        Widget screen = load(session);
        find(screen, "go", Button.class).click();
        assertEquals("2", find(screen, "a", Label.class).text(), "a whole result is shown without .0");
        assertEquals("2", find(screen, "b", Label.class).text());
    }

    // ------------------------------------------------------------------ события со значением

    @Test
    void changeEventsCarryTheNewValue() {
        EditorSession session = EditorSession.create("""
                <VBox>
                  <Slider id="volume" min="0" max="10" value="4"/><Label id="v"/>
                  <Checkbox id="on"/><Label id="c"/>
                  <TextField id="name" text="old"/><Label id="t"/>
                  <ComboBox id="pick" items="a|b"/><Label id="s"/>
                </VBox>""");
        record Case(String widget, String property, String pin, String label) {
        }
        List<Case> cases = List.of(new Case("volume", "onValueChanged", "value", "v"),
                new Case("on", "onCheckedChanged", "checked", "c"),
                new Case("name", "onTextChanged", "text", "t"),
                new Case("pick", "onSelectionChanged", "selectedIndex", "s"));
        for (Case item : cases) {
            String event = Promotions.handler(session, node(session, item.widget()), item.property()).orElseThrow();
            add(session, "set_" + item.label(), "Widget.Set", Map.of("Target", item.label(), "Property", "text"));
            wire(session, event + ".then", "set_" + item.label() + ".exec");
            wire(session, event + "." + item.pin(), "set_" + item.label() + ".value");
        }
        valid(session);

        Widget screen = load(session);
        assertEquals("", find(screen, "v", Label.class).text(), "values of the document are not user changes");
        assertEquals("", find(screen, "t", Label.class).text());
        find(screen, "volume", Slider.class).value(7.0f);
        find(screen, "on", Checkbox.class).checked(true);
        find(screen, "name", TextField.class).text("new");
        find(screen, "pick", ComboBox.class).selectedIndex(1);
        assertEquals(List.of("7", "true", "new", "1"), cases.stream()
                .map(item -> find(screen, item.label(), Label.class).text()).toList());
    }

    @Test
    void aHostCommandIsNotCalledWhileTheDocumentLoads() {
        List<String> calls = new ArrayList<>();
        LoadOptions options = LoadOptions.DEFAULT.commands(XamlCommandRegistry.empty()
                .register("moved", (source, event) -> calls.add("moved")));
        Widget screen = Xaml.loadScreen("<Slider onValueChanged=\"moved\" id=\"s\" max=\"10\" value=\"5\"/>", options).root();
        assertEquals(List.of(), calls);
        find(screen, "s", Slider.class).value(6.0f);
        assertEquals(List.of("moved"), calls);
    }

    @Test
    void theHandlerOfAnActionIsFoundOrRestored() {
        EditorSession session = EditorSession.create("<VBox><Button id=\"go\"/><Button id=\"host\" onClick=\"game.start\"/></VBox>");
        String event = Promotions.handler(session, node(session, "go"), "onClick").orElseThrow();
        int steps = session.undoCount();
        assertEquals(event, Promotions.handler(session, node(session, "go"), "onClick").orElseThrow());
        assertEquals(steps, session.undoCount(), "an existing handler is only shown");
        assertTrue(session.apply(GraphEdits.removeNode(session.document().root(), event)));
        assertTrue(Promotions.handler(session, node(session, "go"), "onClick").isPresent(), "a deleted node comes back");
        assertEquals(1, GraphEdits.read(session.document().root()).nodes().size());
        assertTrue(Promotions.handler(session, node(session, "host"), "onClick").isEmpty(), "a game command is kept");
    }

    // ------------------------------------------------------------------ имена

    @Test
    void renamingAWidgetUpdatesItsNodesInOneStep() {
        EditorSession session = EditorSession.create("<VBox><Label id=\"a\"/><Label id=\"b\"/><Button/></VBox>");
        assertTrue(Renames.widget(session, node(session, "a"), "title"));
        assertEquals("VBox", session.document().root().type().local(), "a name alone does not need a graph");
        assertTrue(WidgetRoot.ensure(session, "Node", () -> session.apply(GraphEdits.addNode(session.document().root(),
                "set", "Widget.Set", Map.of("Target", "title", "Property", "text"), 0, 0))));
        int steps = session.undoCount();
        assertTrue(Renames.widget(session, node(session, "title"), "caption"));
        assertEquals(steps + 1, session.undoCount());
        assertTrue(session.text().contains("Target=\"caption\""), session.text());
        assertFalse(Renames.widget(session, node(session, "caption"), "b"), "the name is taken");
        assertFalse(Renames.widget(session, node(session, "caption"), "two words"));
        assertFalse(session.diagnostics(EditorSession.Channel.EDIT).isEmpty(), "the reason is kept");
        session.undo();
        assertTrue(session.text().contains("Target=\"title\""), session.text());

        UiNode button = WidgetRoot.body(session.document().root()).orElseThrow().children().get(2);
        assertEquals("button1", WidgetVariables.freshName(session.document().root(), button));
    }

    @Test
    void aCopyGetsItsOwnNames() {
        UiDocument document = EditorSession.create("<VBox><HBox id=\"row\"><Label id=\"cell3\"/><Label/></HBox><Label id=\"cell1\"/></VBox>").document();
        UiNode copy = document.root().children().get(0).copy();
        WidgetVariables.renameCopies(document.root(), copy);
        assertEquals("row1", copy.attributeText("id", ""));
        assertEquals("cell2", copy.children().get(0).attributeText("id", ""));
        assertTrue(copy.children().get(1).attributeText("id").isEmpty());
    }

    @Test
    void usesOfADeletedSubtreeAreFoundAndReported() {
        EditorSession session = EditorSession.create("<VBox><HBox id=\"row\"><Label id=\"cell\"/></HBox><Label id=\"other\"/></VBox>");
        assertTrue(WidgetRoot.ensure(session, "Nodes", () -> {
            add(session, "set", "Widget.Set", Map.of("Target", "cell", "Property", "text"));
            add(session, "get", "Widget.Get", Map.of("Target", "other", "Property", "text"));
            add(session, "wait", "Flow.Delay", Map.of());
            add(session, "stop", "Flow.CancelDelay", Map.of("Target", "wait"));
            return true;
        }));
        UiNode root = session.document().root();
        assertEquals(List.of("set"), WidgetVariables.usages(root, node(session, "row")).stream().map(WidgetVariables.Usage::node)
                .map(GraphDefinition.Node::id).toList());
        valid(session);
        UiNode row = node(session, "row");
        WidgetRoot.body(root).orElseThrow().remove(row);
        String problems = new DocumentValidator(session.schema()).validate(session.document()).diagnostics().toString();
        assertTrue(problems.contains("'set' refers to widget 'cell'"), problems);
        assertFalse(problems.contains("'stop'"), problems);
    }
}

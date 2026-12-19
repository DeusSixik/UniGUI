package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.XamlEditorDocument;
import dev.sixik.unigui.editor.style.FlatField;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.graph.NodeGraphPortRef;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.Checkbox;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.component.WidgetRoot;
import dev.sixik.unigui.xaml.component.WidgetVariables;
import dev.sixik.unigui.xaml.edit.DocumentSource;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.load.LoadOptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/** Связь дизайна и графа теми же кнопками и меню, которыми пользуется автор. */
final class DesignGraphLinkTest {
    private EditorSession session;
    private DocumentEditor shell;

    @BeforeEach
    void setUp() {
        open("<VBox><Label text=\"0\"/><Button text=\"+\"/></VBox>");
    }

    private void open(String text) {
        XamlEditorDocument document = new XamlEditorDocument("t", "counter.xaml",
                EditorSession.open(DocumentSource.memory("t", "counter.xaml", text)));
        session = document.session();
        shell = UiEditor.shell(document);
    }

    private static Widget find(Widget widget, String id) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        if (id.equals(widget.id())) return widget;
        for (Widget child : widget.children()) {
            Widget found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }

    private <T> T widget(String panel, String id, Class<T> type) {
        Widget found = find(EditorPanes.pane(shell, panel).content(), id);
        assertNotNull(found, id);
        return type.cast(found);
    }

    private UiNode child(int index) {
        return WidgetRoot.body(session.document().root()).orElseThrow().children().get(index);
    }

    private static List<String> titles(List<ContextMenus.Entry> menu) {
        return menu.stream().map(ContextMenus.Entry::title).filter(Objects::nonNull).toList();
    }

    private static void choose(List<ContextMenus.Entry> menu, String title) {
        menu.stream().filter(entry -> title.equals(entry.title())).findFirst()
                .orElseThrow(() -> new AssertionError(title + " is not in " + titles(menu))).action().run();
    }

    private InspectorPanel inspector() {
        EditorPanes.pane(shell, UiEditor.INSPECTOR);
        return (InspectorPanel) shell.panel(UiEditor.INSPECTOR).orElseThrow();
    }

    private GraphPanel graph() {
        EditorPanes.pane(shell, UiEditor.GRAPH);
        return (GraphPanel) shell.panel(UiEditor.GRAPH).orElseThrow();
    }

    private void wire(String fromNode, String fromPin, String toNode, String toPin) {
        graph().view().addConnection("new" + fromNode + fromPin, new NodeGraphPortRef(fromNode, fromPin),
                new NodeGraphPortRef(toNode, toPin));
    }

    private String mode() {
        return shell.shell().currentLayout();
    }

    @Test
    void aCounterIsAssembledWithTheMouse() {
        session.select(child(0));
        choose(inspector().bindMenu("text"), "Promote to Number Variable");
        session.select(child(1));
        widget(UiEditor.INSPECTOR, "inspector.event.onClick", Button.class).click();
        assertEquals(UiEditor.GRAPH_LAYOUT, mode());
        assertEquals(List.of("Event_ButtonClick_1"), graph().view().selectedItemIds(), "the new event is shown");

        ComponentView.Entry count = new ComponentView.Entry("Var", "LabelText");
        assertNotNull(widget(UiEditor.CONTRACT, "entry.Var.LabelText", Button.class));
        choose(graph().dropMenu(count, 0, 200), "Get LabelText");
        choose(graph().dropMenu(count, 400, 0), "Set LabelText");
        graph().view().spawn("Math_Add", 200, 200);
        assertTrue(session.text().contains("Math.Add"), session.text());
        session.apply(dev.sixik.unigui.xaml.logic.GraphEdits.setAttribute(session.document().root(), "Math_Add_1", "b", "1"));
        wire("Event_ButtonClick_1", "then", "Var_Set_1", "exec");
        wire("Var_Get_1", "value", "Math_Add_1", "a");
        wire("Math_Add_1", "result", "Var_Set_1", "value");
        assertEquals(3, graph().counts().get("wires"), graph().problemText());

        Widget screen = Xaml.loadScreen(session.text(), LoadOptions.DEFAULT).root();
        Button plus = (Button) first(screen, Button.class);
        plus.click();
        plus.click();
        assertEquals("2", ((Label) first(screen, Label.class)).text());
    }

    private static Widget first(Widget widget, Class<?> type) {
        if (type == widget.getClass()) return widget;
        for (Widget child : widget.children()) {
            Widget found = first(child, type);
            if (found != null) return found;
        }
        return null;
    }

    @Test
    void theEventButtonOfAHandledActionLeadsToItsNode() {
        session.select(child(1));
        assertTrue(inspector().menuOf("onClick").contains("Handle in Graph"));
        widget(UiEditor.INSPECTOR, "inspector.event.onClick", Button.class).click();
        shell.context().commands().run("view.designer", shell.context());
        graph().view().clearSelection();
        int steps = session.undoCount();
        widget(UiEditor.INSPECTOR, "inspector.event.onClick", Button.class).click();
        assertEquals(steps, session.undoCount());
        assertEquals(UiEditor.GRAPH_LAYOUT, mode());
        assertEquals(List.of("Event_ButtonClick_1"), graph().view().selectedItemIds());
        assertEquals(List.of("Show in Graph", "Disconnect"), inspector().menuOf("onClick"));
    }

    @Test
    void isVariableNamesAWidgetAndProtectsANameTheGraphNeeds() {
        session.select(child(0));
        Checkbox box = widget(UiEditor.INSPECTOR, "inspector.variable", Checkbox.class);
        assertFalse(box.checked());
        box.checked(true);
        assertEquals("label1", WidgetVariables.name(child(0)).orElseThrow());
        assertNotNull(widget(UiEditor.CONTRACT, "entry.Widget.label1", Button.class));

        ComponentView.Entry entry = new ComponentView.Entry(ComponentView.WIDGET, "label1");
        assertEquals(List.of("Get label1"), titles(graph().dropMenu(entry, 0, 0)), "only the widget itself");
        choose(graph().dropMenu(entry, 0, 0), "Get label1");
        assertEquals(1, graph().counts().get("nodes"));

        session.select(child(0));
        assertFalse(inspector().variable(false));
        assertTrue(WidgetVariables.name(child(0)).isPresent());

        FlatField name = widget(UiEditor.INSPECTOR, "inspector.name", FlatField.class);
        name.text("counter");
        name.commit();
        assertTrue(session.text().contains("Target=\"counter\""), session.text());
        assertNotNull(widget(UiEditor.CONTRACT, "entry.Widget.counter", Button.class));
        name = widget(UiEditor.INSPECTOR, "inspector.name", FlatField.class);
        name.text("two words");
        name.commit();
        assertEquals("counter", widget(UiEditor.INSPECTOR, "inspector.name", FlatField.class).text());
    }

    @Test
    void aWidgetRowSelectsTheWidget() {
        open("<VBox><Label id=\"title\"/><Button/></VBox>");
        widget(UiEditor.CONTRACT, "entry.Widget.title", Button.class).click();
        assertSame(child(0), session.selected().orElseThrow());
        assertTrue(widget(UiEditor.CONTRACT, "entry.Widget.title", ContractRow.class).selected());
        assertNotNull(widget(UiEditor.INSPECTOR, "inspector.name", FlatField.class));
    }

    @Test
    void bindOffersFittingValuesAndLeadsBackToThem() {
        open("""
                <Component x:Name="C" xmlns:x="https://unigui.dev/xaml">
                  <Component.Contract><Var Name="Count" Type="int"/><Var Name="Tint" Type="color"/><Param Name="Busy" Type="bool"/></Component.Contract>
                  <VBox><Slider id="s"/></VBox>
                </Component>""");
        session.select(child(0));
        List<String> value = titles(inspector().bindMenu("value"));
        assertEquals(List.of("Promote to Variable", "Promote to Parameter", "Create Function", "Count"), value);
        choose(inspector().bindMenu("value"), "Count");
        assertEquals(List.of("Go to Count", "Remove binding"), titles(inspector().bindMenu("value")));
        widget(UiEditor.INSPECTOR, "inspector.bound.value", Button.class).click();
        assertTrue(session.selected().isEmpty());
        assertNotNull(widget(UiEditor.INSPECTOR, "var.Count.Type", Widget.class), "Details show the variable");
    }

    @Test
    void deletingAUsedWidgetShowsWhereItIsUsed() {
        open("""
                <Component x:Name="C" xmlns:x="https://unigui.dev/xaml">
                  <Component.Graph><Node Id="show" Type="Widget.Set" Target="title" Property="text"/></Component.Graph>
                  <VBox><Label id="title"/><Label id="free"/></VBox>
                </Component>""");
        ComponentView view = new ComponentView();
        session.select(child(1));
        assertEquals(List.of(), WidgetDeletion.question(shell.context(), view, session));
        session.select(child(0));
        List<ContextMenus.Entry> question = WidgetDeletion.question(shell.context(), view, session);
        assertEquals(List.of("'title' is used in the graph", "Show Set title.text", "Delete with Its Node",
                "Delete Only the Widget", "Cancel"), titles(question));
        choose(question, "Show Set title.text");
        assertEquals("show", view.revealing().orElseThrow());
        assertEquals(UiEditor.GRAPH_LAYOUT, mode());
        int steps = session.undoCount();
        choose(question, "Delete with Its Node");
        assertFalse(session.text().contains("title"), session.text());
        assertEquals(steps + 1, session.undoCount());
        session.undo();
        assertTrue(session.text().contains("Target=\"title\"") && session.text().contains("id=\"title\""));
    }

    @Test
    void aDuplicateGetsItsOwnName() {
        open("<VBox><Label id=\"title\"/></VBox>");
        session.select(child(0));
        assertTrue(UiEdits.duplicateSelected(session));
        assertEquals("title1", WidgetVariables.name(child(1)).orElseThrow());
    }

    @Test
    void aGameCommandCanStillBeTyped() {
        session.select(child(1));
        InspectorPanel inspector = inspector();
        assertEquals(List.of("Handle in Graph", "Run a Game Command"), inspector.menuOf("onClick"));
        session.apply(dev.sixik.unigui.xaml.edit.Edits.setProperty(child(1), "onClick", "shop.open"));
        assertNull(find(EditorPanes.pane(shell, UiEditor.INSPECTOR).content(), "inspector.event.onClick"),
                "the command is edited as text");
    }
}

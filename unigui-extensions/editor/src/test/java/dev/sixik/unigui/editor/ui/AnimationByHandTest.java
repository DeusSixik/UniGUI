package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.style.FlatField;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.graph.NodeGraphPortRef;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.animation.AnimationDefinition;
import dev.sixik.unigui.xaml.animation.AnimationEdits;
import dev.sixik.unigui.xaml.component.WidgetRoot;
import dev.sixik.unigui.xaml.component.WidgetVariables;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.Edits;
import dev.sixik.unigui.xaml.logic.GraphEdits;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.preview.ComponentPreview;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Приёмка анимаций: появление окна и отклик кнопки собираются через панели редактора, без единой строки разметки, и
 * запускаются из графа.
 */
final class AnimationByHandTest {
    @TempDir
    Path temp;

    private Project project;
    private DocumentEditor shell;

    @BeforeEach
    void setUp() {
        project = Project.create(new PackManifest("motion", "1.0", "Motion", ""));
        shell = UiEditor.project(project, temp.resolve("project"), temp.resolve("out/motion.zip"));
    }

    // ------------------------------------------------------------------ действия мышью

    private <T> T panel(String id, Class<T> type) {
        EditorPanes.pane(shell, id).content();
        return type.cast(shell.panel(id).orElseThrow());
    }

    private GraphPanel graph() {
        return panel(UiEditor.GRAPH, GraphPanel.class);
    }

    private InspectorPanel inspector() {
        return panel(UiEditor.INSPECTOR, InspectorPanel.class);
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

    private static void choose(List<ContextMenus.Entry> menu, String title) {
        menu.stream().filter(entry -> title.equals(entry.title())).findFirst().orElseThrow(() -> new AssertionError(title
                + " is not in " + menu.stream().map(ContextMenus.Entry::title).filter(Objects::nonNull).toList())).action().run();
    }

    private void create(String kind, String name) {
        ContentBrowser browser = panel(UiEditor.CONTENT, ContentBrowser.class);
        choose(browser.newMenu(), kind);
        FlatField field = widget(UiEditor.CONTENT, "content.name", FlatField.class);
        field.text(name);
        field.commit();
        browser.open(browser.selectedPath());
    }

    private EditorSession session() {
        return ((dev.sixik.unigui.editor.XamlEditorDocument) shell.context().document().orElseThrow()).session();
    }

    private UiNode root() {
        return session().document().root();
    }

    /** Виджет из палитры, брошенный на контейнер. */
    private UiNode drop(String type, UiNode into, String name, String... look) {
        var info = session().schema().types().stream().filter(found -> found.name().local().equals(type)).findFirst().orElseThrow();
        UiNode made = UiEdits.insertInto(session(), info, into).orElseThrow();
        session().select(made);
        if (!name.isEmpty()) assertTrue(inspector().rename(name));
        for (int i = 0; i < look.length; i += 2) assertTrue(session().apply(Edits.setProperty(made, look[i], look[i + 1])));
        return made;
    }

    private void write(String id, String text) {
        widget(UiEditor.INSPECTOR, id, TextField.class).text(text);
    }

    private String graphName = "";

    /** Нода из палитры полотна. */
    private String spawn(String key, float x, float y) {
        var made = graph().view().spawn(key, x, y);
        assertNotNull(made, key + " " + graph().problemText());
        return made.id();
    }

    /** Провод, протянутый в пустое место, и нода, выбранная в открывшейся палитре. */
    private String pull(String from, String title, float x, float y) {
        NodeGraphPortRef port = ref(from);
        List<GraphPanel.Match> matches = graph().matches(port);
        GraphPanel.Match match = matches.stream().filter(found -> found.entry().title().equals(title)).findFirst()
                .orElseThrow(() -> new AssertionError(title + " is not offered for " + from + ": "
                        + matches.stream().map(found -> found.entry().title()).toList()));
        return graph().addFromWire(match, port, x, y).orElseThrow(() -> new AssertionError(graph().problemText()));
    }

    private static NodeGraphPortRef ref(String pin) {
        int dot = pin.indexOf('.');
        return new NodeGraphPortRef(pin.substring(0, dot), pin.substring(dot + 1));
    }

    private int wires;

    private void wire(String from, String to) {
        int before = GraphEdits.read(root(), graphName).wires().size();
        graph().view().addConnection("hand" + wires++, ref(from), ref(to));
        var now = GraphEdits.read(root(), graphName).wires();
        assertTrue(now.stream().anyMatch(w -> (w.toNode() + "." + w.toPort()).equals(to)
                && (w.fromNode() + "." + w.fromPort()).equals(from)), from + " → " + to + " (" + before + ") " + graph().problemText());
    }


    private void press(String panel, String id) {
        widget(panel, id, Button.class).click();
    }

    private void field(String id, String text) {
        FlatField field = widget(UiEditor.ANIMATIONS, id, FlatField.class);
        field.text(text);
        field.commit();
    }

    /** Новая анимация с включённой записью. */
    private void animation(String name) {
        press(UiEditor.ANIMATIONS, "animations.add");
        field("animations.name", name);
        assertEquals(name, shown().name());
        press(UiEditor.ANIMATIONS, "animations.record");
    }

    /** Ключи выбранного виджета в этот момент: время набирается в поле, значения — в инспекторе. */
    private void keys(String time, String... values) {
        field("animations.time", time);
        for (int i = 0; i < values.length; i += 2) write("inspector.number." + values[i], values[i + 1]);
    }

    private AnimationsPanel animations() {
        return panel(UiEditor.ANIMATIONS, AnimationsPanel.class);
    }

    private AnimationDefinition shown() {
        return AnimationEdits.all(root()).stream().filter(found -> widget(UiEditor.ANIMATIONS, "animations.item." + found.name(),
                ContractRow.class).selected()).findFirst().orElseThrow();
    }

    private String describe(String animation, String target, String property) {
        return AnimationEdits.find(root(), animation).orElseThrow().track(target, property).orElseThrow().keys().stream()
                .map(key -> AnimationEdits.number(key.time()) + "=" + key.value()
                        + (key.easing().equals("linear") ? "" : " " + key.easing())).toList().toString();
    }

    private void easing(String target, String property, float time, String name) {
        animations().selectKey(new AnimationTimeline.KeyRef(target, property, time));
        ComboBox combo = widget(UiEditor.ANIMATIONS, "animations.key.easing", ComboBox.class);
        combo.selectedIndex(combo.items().indexOf(name));
    }

    private void select(String name) {
        session().select(WidgetVariables.find(root(), name).orElseThrow());
    }

    private WidgetBase previewed(String name) {
        ViewportPanel viewport = panel(UiEditor.VIEWPORT, ViewportPanel.class);
        return (WidgetBase) Xaml.find(viewport.previewRoot(), name).orElseThrow();
    }

    // ------------------------------------------------------------------ экран с окном

    private void screen() {
        create("Screen", "window");
        UiNode body = WidgetRoot.body(root()).orElse(root());
        for (UiNode old : List.copyOf(body.children())) {
            session().select(old);
            UiEdits.deleteSelected(session());
        }
        body = WidgetRoot.body(root()).orElse(root());
        drop("Button", body, "open", "text", "Open", "width", "120", "transformOrigin", "center");
        UiNode window = drop("VBox", body, "window", "spacing", "8", "padding", "12", "width", "220", "transformOrigin", "center");
        drop("Label", window, "title", "text", "A window that fades in");
        drop("Button", window, "close", "text", "Close");
    }

    private void build() {
        screen();
        select("window");
        animation("Appear");
        keys("0", "opacity", "0", "scale", "0.8");
        keys("0.25", "opacity", "1", "scale", "1");
        easing("window", "scale", 0.25f, "back-out");
        assertEquals("[0=0, 0.25=1]", describe("Appear", "window", "opacity"));
        assertEquals("[0=0.8, 0.25=1 back-out]", describe("Appear", "window", "scale"));
        assertTrue(WidgetVariables.find(root(), "window").orElseThrow().attributeText("opacity").isEmpty(),
                "the recording does not touch the usual look");

        // Запись начинается с 0.1 с, поэтому обычное значение само становится начальным ключом.
        select("open");
        animation("Hover");
        keys("0.1", "scale", "1.08");
        assertEquals("[0=1, 0.1=1.08]", describe("Hover", "open", "scale"));

        String start = spawn("Event_Construct", 0, 0);
        pull(start + ".then", "Play Appear", 220, 0);
        select("open");
        assertTrue(inspector().handle("onClick"));
        pull(selectedNode() + ".then", "Play Appear", 220, 120);
        select("close");
        assertTrue(inspector().handle("onClick"));
        pull(selectedNode() + ".then", "Play Appear backwards", 220, 240);
        select("open");
        assertTrue(inspector().handle("onHovered"));
        pull(selectedNode() + ".then", "Play Hover", 220, 360);
        assertTrue(inspector().handle("onUnhovered"));
        pull(selectedNode() + ".then", "Play Hover backwards", 220, 480);

        choose(graph().dropMenu(new ComponentView.Entry(ComponentView.ANIMATION, "Appear"), 0, 600), "On Appear finished");
        String finished = GraphEdits.read(root(), graphName).nodes().stream()
                .filter(node -> node.type().equals("Animation.Finished")).findFirst().orElseThrow().id();
        String branch = pull(finished + ".then", "Branch", 220, 600);
        wire(finished + ".reversed", branch + ".condition");
        choose(graph().dropMenu(new ComponentView.Entry(ComponentView.WIDGET, "title"), 220, 700), "Get title");
        String title = GraphEdits.read(root(), graphName).nodes().stream()
                .filter(node -> node.type().equals("Widget.Reference")).findFirst().orElseThrow().id();
        String closed = pull(title + ".value", "Set Text", 440, 600);
        wire(branch + ".true", closed + ".exec");
        assertTrue(session().apply(GraphEdits.setAttribute(root(), graphName, closed, "value", "Opened again")));
        assertEquals(List.of(), session().allDiagnostics(), session().text());
    }

    private String selectedNode() {
        return graph().view().selectedItemIds().get(0);
    }

    @Test
    void aWindowAppearsAndAButtonRespondsWithoutMarkup() {
        build();
        assertEquals(List.of(), project.check());

        ComponentPreview preview = new ComponentPreview(project.schema(), null);
        var result = preview.show(project.session("screens/window.xaml").document());
        assertTrue(result.shown(), result.message());
        Widget screen = preview.host().orElseThrow();
        WidgetBase window = (WidgetBase) Xaml.find(screen, "window").orElseThrow();
        WidgetBase open = (WidgetBase) Xaml.find(screen, "open").orElseThrow();
        Label title = (Label) Xaml.find(screen, "title").orElseThrow();

        assertEquals(0.0f, window.opacity(), 0.001f, "the window starts hidden");
        preview.advance(0.125f);
        assertEquals(0.5f, window.opacity(), 0.001f);
        preview.advance(0.2f);
        assertEquals(1.0f, window.opacity(), 0.001f);
        assertEquals("A window that fades in", title.text());

        open.handle(new dev.sixik.unigui.api.event.PointerEnteredEvent(open, 0, 0, 0, 0, 0));
        preview.advance(0.05f);
        assertEquals(1.04f, open.transform().scale().x(), 0.001f);
        open.handle(new dev.sixik.unigui.api.event.PointerExitedEvent(open, 0, 0, 0, 0, 0));
        preview.advance(0.025f);
        assertEquals(1.02f, open.transform().scale().x(), 0.001f, "the button turns around from where it was");

        ((Button) Xaml.find(screen, "close").orElseThrow()).click();
        preview.advance(0.3f);
        assertEquals(0.0f, window.opacity(), 0.001f);
        assertEquals("Opened again", title.text());
        preview.close();
    }

    /** Предпросмотр — чертёж: граф в нём ничего не проигрывает, а кадр показывает бегунок. */
    @Test
    void theDesignerShowsTheChosenMoment() {
        build();
        assertEquals("Hover", shown().name());
        assertEquals(1.0f, previewed("window").opacity(), "Construct does not hide the window while it is being designed");
        assertEquals(1.08f, previewed("open").transform().scale().x(), 0.001f);

        press(UiEditor.ANIMATIONS, "animations.item.Appear");
        assertEquals(0.0f, previewed("window").opacity());
        assertEquals(1.0f, previewed("open").transform().scale().x(), 0.001f, "the other animation is gone");
        field("animations.time", "0.125");
        assertEquals(0.5f, previewed("window").opacity(), 0.001f);

        // Правка документа пересобирает предпросмотр, но кадр остаётся.
        select("title");
        assertTrue(session().apply(Edits.setProperty(session().selected().orElseThrow(), "text", "Hello")));
        assertEquals(0.5f, previewed("window").opacity(), 0.001f);

        // Без записи инспектор показывает и меняет обычный вид.
        select("window");
        assertEquals("", widget(UiEditor.INSPECTOR, "inspector.number.opacity", TextField.class).text());
        press(UiEditor.ANIMATIONS, "animations.record");
        assertEquals("0.5", widget(UiEditor.INSPECTOR, "inspector.number.opacity", TextField.class).text());

        animations().play(1);
        assertEquals(0.5f, previewed("window").opacity(), 0.001f);
        animations().advance(0.05f);
        assertEquals(0.7f, previewed("window").opacity(), 0.001f);
        animations().advance(1.0f);
        assertEquals(1.0f, previewed("window").opacity(), 0.001f);
        assertEquals("0.25", widget(UiEditor.ANIMATIONS, "animations.time", TextField.class).text());

        press(UiEditor.VIEWPORT, "viewport.animation");
        assertEquals(1.0f, previewed("window").opacity());
        assertEquals("", widget(UiEditor.INSPECTOR, "inspector.number.opacity", TextField.class).text());
    }

    @Test
    void keysAreSetMovedAndRemoved() {
        screen();
        // Виджет без имени получает его вместе с первым ключом, и отменяется это одним шагом.
        UiNode label = drop("Label", WidgetRoot.body(root()).orElse(root()), "");
        assertTrue(session().apply(Edits.removeProperty(label, "id")) || label.attributeText("id").isEmpty());
        animation("Blink");
        session().select(label);
        String before = session().text();
        keys("0.2", "opacity", "0.5");
        String name = WidgetVariables.name(label).orElseThrow();
        assertEquals("[0=1, 0.2=0.5]", describe("Blink", name, "opacity"));
        assertEquals(name, widget(UiEditor.INSPECTOR, "inspector.name", TextField.class).text());
        assertTrue(session().undo());
        assertEquals(before, session().text());
        assertTrue(session().redo());

        AnimationTimeline.KeyRef key = new AnimationTimeline.KeyRef(name, "opacity", 0.2f);
        animations().selectKey(key);
        field("animations.key.value", "0.25");
        animations().moveKey(key, 0.4f);
        assertEquals("[0=1, 0.4=0.25]", describe("Blink", name, "opacity"));
        press(UiEditor.ANIMATIONS, "animations.key.delete");
        assertEquals("[0=1]", describe("Blink", name, "opacity"));

        // Кнопка ключа в строке инспектора ставит ключ с видимым значением и убирает его.
        field("animations.time", "0.1");
        press(UiEditor.INSPECTOR, "inspector.key.rotation");
        assertEquals("[0=0, 0.1=0]", describe("Blink", name, "rotation"));
        press(UiEditor.INSPECTOR, "inspector.key.rotation");
        assertEquals("[0=0]", describe("Blink", name, "rotation"));

        // Имя, на которое смотрит дорожка, не снять, а удаление виджета забирает дорожки с собой.
        assertFalse(inspector().variable(false));
        session().select(WidgetVariables.find(root(), name).orElseThrow());
        assertTrue(UiEdits.deleteSelected(session()));
        assertEquals(List.of(), AnimationEdits.find(root(), "Blink").orElseThrow().tracks());
        assertEquals(List.of(), session().allDiagnostics());

        choose(animations().menu("Blink"), "Delete");
        assertEquals(List.of(), AnimationEdits.all(root()));
        assertFalse(widget(UiEditor.VIEWPORT, "viewport.animation", Button.class).visible()
                && previewed("open").opacity() != 1.0f);
    }

    /** Правимая анимация и её момент принадлежат документу: другая вкладка их не видит и не портит. */
    @Test
    void everyDocumentRemembersItsAnimation() {
        screen();
        animation("Appear");
        select("window");
        keys("0.2", "opacity", "0");
        var first = shell.context().document().orElseThrow();
        create("Screen", "other");
        assertEquals("", ((DocumentView) shell.context().documents().state(shell.context().document().orElseThrow(),
                DocumentView.class, DocumentView::new)).animation);
        shell.context().document(first);
        assertEquals("Appear", shown().name());
        assertEquals("0.2", widget(UiEditor.ANIMATIONS, "animations.time", TextField.class).text());
        assertEquals(0.0f, previewed("window").opacity());
    }
}

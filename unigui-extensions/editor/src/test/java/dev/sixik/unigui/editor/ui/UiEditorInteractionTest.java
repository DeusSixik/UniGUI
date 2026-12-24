package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.input.InputHandle;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.widgets.navigation.TreeView.TreeRowButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.data.VirtualTableView;
import dev.sixik.unigui.widgets.graph.NodeGraph;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.XamlEditorDocument;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.widgets.interaction.Slider;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.DocumentSource;
import dev.sixik.unigui.xaml.edit.EditorSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Взаимодействие через настоящий путь ввода ({@link InputHandle}): щелчки по предпросмотру и горячие клавиши
 * доходят до редактора так же, как в игре.
 */
final class UiEditorInteractionTest {
    private static final float WIDTH = 1280.0f;
    private static final float HEIGHT = 720.0f;
    private static final String SOURCE =
            "<VBox id=\"root\" padding=\"10\" spacing=\"6\"><Label id=\"title\" text=\"Hello\"/>"
                    + "<Button id=\"ok\" text=\"OK\"/></VBox>";

    private EditorSession session;
    private XamlEditorDocument document;
    private DocumentEditor shell;
    private InputHandle input;
    private DefaultUIContext uiContext;

    @BeforeEach
    void setUp() {
        session = EditorSession.open(DocumentSource.memory("doc", "Doc", SOURCE));
        document = new XamlEditorDocument("doc", "Doc", session);
        shell = UiEditor.shell(document);
        uiContext = new DefaultUIContext();
        ((dev.sixik.unigui.impl.widget.WidgetBase) shell.root()).setUiContextInternal(uiContext); // как делает экран: виджеты знают контекст, захват указателя работает
        input = new InputHandle(shell.root(), uiContext);
        layout();
    }

    private void layout() {
        applyAll(shell.root());
        shell.root().measure(new LayoutContext(WIDTH, HEIGHT));
        shell.root().arrange(new MutableRect(0.0f, 0.0f, WIDTH, HEIGHT));
        applyAll(shell.root());
        // Рамка экрана вписывается в панель при отрисовке; в тесте отрисовки нет, поэтому вписываем явно.
        shell.panel(UiEditor.VIEWPORT).ifPresent(panel -> ((ViewportPanel) panel).applyView());
    }

    private static void applyAll(Widget widget) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        for (Widget child : widget.children()) applyAll(child);
    }

    private static Widget find(Widget widget, String id) {
        if (id.equals(widget.id())) return widget;
        for (Widget child : widget.children()) {
            Widget found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }

    private UiNode node(String id) {
        for (UiNode child : session.document().root().children()) if (id.equals(child.attributeText("id", ""))) return child;
        return "root".equals(session.document().root().attributeText("id", "")) && "root".equals(id)
                ? session.document().root() : null;
    }

    private void click(Widget widget) {
        RectView bounds = widget.layoutBounds();
        ViewportPanel viewport = (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
        Widget previewRoot = viewport.previewRoot();
        for (Widget up = widget; up != null && previewRoot != null; up = up.parent()) {
            if (up == previewRoot) {
                bounds = viewport.onScreen(bounds); // виджет предпросмотра лежит под масштабом рамки
                break;
            }
        }
        float x = bounds.x() + bounds.width() / 2.0f;
        float y = bounds.y() + bounds.height() / 2.0f;
        input.pointerMoved(x, y, 0);
        input.pointerPressed(x, y, 0, PointerButton.PRIMARY);
        input.pointerReleased(x, y, 0, PointerButton.PRIMARY);
    }

    /** Щелчок по предпросмотру даёт окну фокус клавиатуры; выбор после него задаётся заново. */
    private void focusEditor() {
        Widget preview = ((ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow()).previewRoot();
        click(find(preview, "title"));
    }

    private static <T extends Widget> List<T> all(Widget root, Class<T> type) {
        List<T> found = new ArrayList<>();
        collect(root, type, found);
        return found;
    }

    private static <T extends Widget> void collect(Widget widget, Class<T> type, List<T> into) {
        if (type.isInstance(widget)) into.add(type.cast(widget));
        for (Widget child : widget.children()) collect(child, type, into);
    }

    // ------------------------------------------------------------------ захват мыши

    /** Маркер размера тянут за пределы Viewport и отпускают над Inspector: перетаскивание там и кончается. */
    @Test
    void aResizeReleasedOverAnotherPanelEnds() {
        ViewportPanel viewport = (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
        click(find(viewport.previewRoot(), "ok"));
        RectView box = viewport.onScreen(viewport.selectedWidget().layoutBounds());
        float x = box.x() + box.width();
        float y = box.y() + box.height();
        int steps = session.undoCount();
        input.pointerMoved(x, y, 0);
        input.pointerPressed(x, y, 0, PointerButton.PRIMARY);
        RectView inspector = EditorPanes.pane(shell, UiEditor.INSPECTOR).content().layoutBounds();
        float outsideX = inspector.x() + inspector.width() / 2.0f;
        input.pointerMoved(outsideX, y + 10.0f, 0);
        String width = node("ok").attributeText("width", "");
        assertFalse(width.isEmpty(), "the drag goes on outside the viewport");
        input.pointerReleased(outsideX, y + 10.0f, 0, PointerButton.PRIMARY);
        assertEquals(steps + 1, session.undoCount());

        input.pointerMoved(x, y, 0);
        input.pointerMoved(x + 5.0f, y + 5.0f, 0);
        assertEquals(width, node("ok").attributeText("width", ""), "the handle is not held any more");
        assertNull(uiContext.capturedPointer(0));
    }

    // ------------------------------------------------------------------ выбор щелчком

    @Test
    void clickingAWidgetInThePreviewSelectsItsNode() {
        Widget preview = ((ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow()).previewRoot();
        assertNotNull(preview);
        click(find(preview, "ok"));
        assertSame(node("ok"), session.selected().orElseThrow());

        click(find(preview, "title"));
        assertSame(node("title"), session.selected().orElseThrow(), "the deepest widget under the pointer wins");
    }

    @Test
    void clickingEmptySpaceOfAContainerSelectsTheContainer() {
        Widget preview = ((ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow()).previewRoot();
        ViewportPanel viewport = (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
        RectView bounds = viewport.onScreen(preview.layoutBounds());
        // правый нижний угол контейнера: ни метки, ни кнопки там нет
        float x = bounds.x() + bounds.width() - 2.0f;
        float y = bounds.y() + bounds.height() - 2.0f;
        input.pointerMoved(x, y, 0);
        input.pointerPressed(x, y, 0, PointerButton.PRIMARY);
        input.pointerReleased(x, y, 0, PointerButton.PRIMARY);
        assertSame(session.document().root(), session.selected().orElseThrow());
    }

    @Test
    void thePreviewDoesNotReactToClicksItself() {
        Widget preview = ((ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow()).previewRoot();
        boolean[] pressed = {false};
        ((dev.sixik.unigui.widgets.interaction.Button) find(preview, "ok")).onClick(event -> pressed[0] = true);
        click(find(preview, "ok"));
        assertFalse(pressed[0], "a design-time click selects instead of pressing the button");
    }

    // ------------------------------------------------------------------ горячие клавиши

    @Test
    void deleteKeyRemovesTheSelectedWidget() {
        focusEditor();
        session.select(node("ok"));
        layout();
        input.keyPressed(KeyCodes.DELETE, 0, 0);
        assertEquals(1, session.document().root().children().size());
        assertSame(session.document().root(), session.selected().orElseThrow());
    }

    @Test
    void ctrlZUndoesAndCtrlYRedoesWhenNoTextFieldHasFocus() {
        focusEditor();
        session.select(node("title"));
        layout();
        input.keyPressed(KeyCodes.D, 0, KeyModifiers.CONTROL); // Duplicate
        assertEquals(3, session.document().root().children().size());

        input.keyPressed(KeyCodes.Z, 0, KeyModifiers.CONTROL);
        assertEquals(2, session.document().root().children().size());
        input.keyPressed(KeyCodes.Y, 0, KeyModifiers.CONTROL);
        assertEquals(3, session.document().root().children().size());
    }

    @Test
    void widgetsAreCopiedCutAndPastedFromTheKeyboard() {
        focusEditor();
        session.select(node("ok"));
        layout();
        input.keyPressed(KeyCodes.C, 0, KeyModifiers.CONTROL);
        input.keyPressed(KeyCodes.V, 0, KeyModifiers.CONTROL);
        assertEquals(3, session.document().root().children().size());
        input.keyPressed(KeyCodes.X, 0, KeyModifiers.CONTROL);
        assertEquals(2, session.document().root().children().size());
        input.keyPressed(KeyCodes.V, 0, KeyModifiers.CONTROL);
        assertEquals(3, session.document().root().children().size());
        assertTrue(uiContext.clipboard().getText().contains("<Button"));
    }

    @Test
    void ctrlSSavesAndShortcutsStaySilentWithoutAMatchingCommand() {
        focusEditor();
        session.select(node("title"));
        layout();
        input.keyPressed(KeyCodes.D, 0, KeyModifiers.CONTROL);
        assertTrue(document.dirty());
        input.keyPressed(KeyCodes.S, 0, KeyModifiers.CONTROL);
        assertFalse(document.dirty());

        int before = session.document().root().children().size();
        input.keyPressed(KeyCodes.Q, 0, KeyModifiers.CONTROL);
        assertEquals(before, session.document().root().children().size());
    }

    @Test
    void shellHandlesKeysDirectlyAndRespectsTextFocus() {
        session.select(node("ok"));
        TextField typing = new TextField("abc");
        assertFalse(shell.shell().handleKey(KeyCodes.DELETE, 0, typing), "Delete belongs to the text field");
        assertEquals(2, session.document().root().children().size());

        assertTrue(shell.shell().handleKey(KeyCodes.DELETE, 0, null));
        assertEquals(1, session.document().root().children().size());
    }

    // ------------------------------------------------------------------ списки значений

    private ComboBox comboFor(String displayName) {
        for (HBox row : all(EditorPanes.pane(shell, UiEditor.INSPECTOR).content(), HBox.class)) {
            List<Label> labels = all(row, Label.class);
            if (!labels.isEmpty() && displayName.equals(labels.get(0).text())) {
                List<ComboBox> combos = all(row, ComboBox.class);
                if (!combos.isEmpty()) return combos.get(0);
            }
        }
        throw new AssertionError("no combo row '" + displayName + "'");
    }

    @Test
    void booleanPropertiesAreChosenFromAList() {
        session.select(node("title"));
        applyAll(EditorPanes.pane(shell, UiEditor.INSPECTOR).content());
        ComboBox enabled = comboFor("Enabled");
        assertEquals(List.of("(default)", "true", "false"), enabled.items());
        assertEquals(0, enabled.selectedIndex(), "an unset property shows the default entry");

        enabled.selectedIndex(2);
        assertEquals("false", node("title").attributeText("enabled", ""));
        assertTrue(document.canUndo());

        document.undo();
        assertEquals(0, comboFor("Enabled").selectedIndex(), "undo restores the unset state");
    }

    /** Строка свойства в инспекторе; группы раскрываются по одной, пока строка не окажется в видимой части окна. */
    private Label visibleRowLabel(String name) {
        Widget content = EditorPanes.pane(shell, UiEditor.INSPECTOR).content();
        List<dev.sixik.unigui.widgets.interaction.Button> headers = all(content,
                dev.sixik.unigui.widgets.interaction.Button.class).stream()
                .filter(button -> button.id().startsWith("inspector.group.")).toList();
        headers.forEach(header -> header.click()); // свернуть всё
        for (dev.sixik.unigui.widgets.interaction.Button header : headers) {
            header.click();
            layout();
            for (HBox row : all(content, HBox.class)) {
                List<Label> labels = all(row, Label.class);
                if (labels.isEmpty() || !name.equals(labels.get(0).text())) continue;
                RectView bounds = labels.get(0).layoutBounds();
                if (bounds.height() > 0.0f && bounds.y() >= 0.0f && bounds.y() + bounds.height() < HEIGHT) {
                    return labels.get(0);
                }
            }
            header.click();
        }
        throw new AssertionError("row '" + name + "' never became visible");
    }

    @Test
    void theRowContextMenuReturnsAPropertyToItsDefault() {
        session.select(node("title"));
        applyAll(EditorPanes.pane(shell, UiEditor.INSPECTOR).content());
        comboFor("Enabled").selectedIndex(1);
        assertEquals("true", node("title").attributeText("enabled", ""));

        Label label = visibleRowLabel("Enabled");
        RectView bounds = label.layoutBounds();
        float x = bounds.x() + bounds.width() / 2.0f;
        float y = bounds.y() + bounds.height() / 2.0f;
        input.pointerMoved(x, y, 0);
        input.pointerPressed(x, y, 0, PointerButton.SECONDARY);
        input.pointerReleased(x, y, 0, PointerButton.SECONDARY);

        for (dev.sixik.unigui.widgets.feedback.ContextMenu menu : all(shell.shell().overlay(),
                dev.sixik.unigui.widgets.feedback.ContextMenu.class)) {
            for (Widget entry : menu.itemWidgets()) {
                if (entry instanceof dev.sixik.unigui.widgets.interaction.Button button
                        && button.text().startsWith("Clear")) button.click();
            }
        }
        assertTrue(node("title").attributeText("enabled").isEmpty(), "the attribute is gone");
    }

    @Test
    void inspectorGroupsCollapseAndExpand() {
        session.select(node("title"));
        Widget content = EditorPanes.pane(shell, UiEditor.INSPECTOR).content();
        applyAll(content);
        List<dev.sixik.unigui.widgets.interaction.Button> headers = all(content,
                dev.sixik.unigui.widgets.interaction.Button.class).stream()
                .filter(button -> button.id().startsWith("inspector.group.")).toList();
        assertTrue(headers.size() >= 2, "the properties are split into groups");
        dev.sixik.unigui.widgets.interaction.Button first = headers.get(0);
        assertTrue(first.text().startsWith("▾"));
        first.click();
        assertTrue(first.text().startsWith("▸"), first.text());
        first.click();
        assertTrue(first.text().startsWith("▾"), first.text());
    }

    @Test
    void hoveringARowInTheHierarchyHighlightsItsWidgetInThePreview() {
        applyAll(EditorPanes.pane(shell, UiEditor.HIERARCHY).content());
        layout();
        TreeRowButton row = all(EditorPanes.pane(shell, UiEditor.HIERARCHY).content(), TreeRowButton.class).stream()
                .filter(button -> button.text().contains("#title")).findFirst().orElseThrow();
        RectView bounds = row.layoutBounds();
        input.pointerMoved(bounds.x() + bounds.width() / 2.0f, bounds.y() + bounds.height() / 2.0f, 0);

        ViewportPanel viewport = (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
        assertSame(find(viewport.previewRoot(), "title"), viewport.hoveredWidget());

        input.pointerMoved(1.0f, 1.0f, 0);
        assertNull(viewport.hoveredWidget(), "leaving the row clears the highlight");
    }

    // ------------------------------------------------------------------ перетаскивание

    private void drag(Widget from, float toX, float toY) {
        RectView start = from.layoutBounds();
        float x = start.x() + start.width() / 2.0f;
        float y = start.y() + start.height() / 2.0f;
        input.pointerMoved(x, y, 0);
        input.pointerPressed(x, y, 0, PointerButton.PRIMARY);
        input.pointerMoved(x + 12.0f, y + 12.0f, 0);
        input.pointerMoved((x + toX) / 2.0f, (y + toY) / 2.0f, 0);
        input.pointerMoved(toX, toY, 0);
        input.pointerReleased(toX, toY, 0, PointerButton.PRIMARY);
    }

    private TreeRowButton hierarchyRow(String text) {
        applyAll(EditorPanes.pane(shell, UiEditor.HIERARCHY).content());
        return all(EditorPanes.pane(shell, UiEditor.HIERARCHY).content(), TreeRowButton.class)
                .stream().filter(button -> button.text().contains(text)).findFirst().orElseThrow();
    }

    private Widget paletteTile(String name) {
        applyAll(EditorPanes.pane(shell, UiEditor.PALETTE).content());
        // Список длинный: поиск оставляет одну плитку в видимой части панели.
        all(EditorPanes.pane(shell, UiEditor.PALETTE).content(), dev.sixik.unigui.widgets.interaction.TextField.class)
                .get(0).text(name);
        applyAll(EditorPanes.pane(shell, UiEditor.PALETTE).content());
        layout();
        return all(EditorPanes.pane(shell, UiEditor.PALETTE).content(), TreeRowButton.class)
                .stream().filter(button -> name.equals(button.text())).findFirst().orElseThrow();
    }

    @Test
    void draggingATypeFromThePaletteOntoTheViewportAddsItToTheWidgetUnderThePointer() {
        Widget tile = paletteTile("Slider");
        Widget preview = ((ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow()).previewRoot();
        RectView target = ((ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow()).onScreen(preview.layoutBounds());
        drag(tile, target.x() + target.width() - 3.0f, target.y() + target.height() - 3.0f);
        UiNode root = session.document().root();
        assertEquals(3, root.children().size(), "the slider joined the container under the pointer");
        assertEquals("Slider", root.children().get(2).type().local());
    }

    @Test
    void draggingATypeOntoAHierarchyRowAddsItThere() {
        Widget tile = paletteTile("Slider");
        layout();
        RectView row = hierarchyRow("#root").layoutBounds();
        drag(tile, row.x() + row.width() / 2.0f, row.y() + row.height() / 2.0f);
        assertEquals("Slider", session.document().root().children().get(2).type().local());
    }

    @Test
    void draggingARowOntoAnotherReordersTheDocument() {
        layout();
        RectView target = hierarchyRow("#ok").layoutBounds();
        drag(hierarchyRow("#title"), target.x() + target.width() / 2.0f, target.y() + target.height() / 2.0f);
        UiNode root = session.document().root();
        assertEquals(List.of("ok", "title"), root.children().stream().map(n -> n.attributeText("id", "")).toList(),
                "the label moved after the button");
    }

    // ------------------------------------------------------------------ холст

    @Test
    void thePreviewIsLaidOutInsideAFixedScreenFrame() {
        ViewportPanel viewport = (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
        layout();
        assertEquals("Canvas", viewport.title());
        assertEquals("1920x1080", combo("viewport.screen").selectedItem());
        assertEquals("GUI Auto: 4", combo("viewport.guiScale").headerButton().text());
        assertEquals(480f, viewport.previewRoot().layoutBounds().width(), 0.5f);
        viewport.guiScale(1);
        viewport.screen("1280x720");
        layout();
        Widget root = viewport.previewRoot();
        assertEquals(1280.0f, root.layoutBounds().width(), 0.5f, "a fixed screen has exactly that size");
        assertEquals(720.0f, root.layoutBounds().height(), 0.5f);

        viewport.screen("854x480");
        layout();
        assertEquals(854.0f, viewport.previewRoot().layoutBounds().width(), 0.5f);
        viewport.screen("Free");
        layout();
        assertTrue(viewport.previewRoot().layoutBounds().width() < 854.0f, "Free fills the panel instead");
    }

    private ComboBox combo(String id) {
        return (ComboBox) find(shell.root(), id);
    }

    /** Окно игры делится на GUI Scale так же, как в Minecraft: Auto, а слишком большой масштаб недоступен. */
    @Test
    void thePreviewFollowsGuiScale() {
        ViewportPanel viewport = (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
        viewport.screen("Free");
        assertFalse(combo("viewport.guiScale").enabled(), "without a window there is nothing to scale");
        assertFalse(combo("viewport.uiScale").enabled());
        viewport.screen("1920x1080");
        layout();
        assertEquals(480.0f, viewport.previewRoot().layoutBounds().width(), 0.5f, "Auto is 4 here");
        assertEquals(List.of("GUI Auto: 4", "GUI 1", "GUI 2", "GUI 3", "GUI 4"), combo("viewport.guiScale").items());
        combo("viewport.guiScale").selectedIndex(2);
        layout();
        assertEquals(960.0f, viewport.previewRoot().layoutBounds().width(), 0.5f);
        assertEquals(540.0f, viewport.previewRoot().layoutBounds().height(), 0.5f);

        viewport.guiScale(4);
        viewport.screen("854x480");
        layout();
        assertEquals(427.0f, viewport.previewRoot().layoutBounds().width(), 0.5f, "the game would reduce 4 to 2");
        assertEquals(2, combo("viewport.guiScale").selectedIndex());
    }

    /** Экран, который не зависит от GUI Scale, в предпросмотре тоже от него не зависит; правка масштаба видна сразу. */
    @Test
    void theOwnScaleOfAScreenIsRespected() {
        ViewportPanel viewport = (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
        viewport.screen("1920x1080");
        session.replaceText("<Screen scaleWithMinecraftGui=\"false\"><VBox/></Screen>");
        layout();
        assertEquals(1920.0f, viewport.previewRoot().layoutBounds().width(), 0.5f);
        session.replaceText("<Screen uiScale=\"2\" scaleWithMinecraftGui=\"false\"><VBox/></Screen>");
        layout();
        assertEquals(960.0f, viewport.previewRoot().layoutBounds().width(), 0.5f);
        assertFalse(combo("viewport.guiScale").enabled());
        assertEquals("GUI Off", combo("viewport.guiScale").selectedItem());
        assertEquals("GUI Off", combo("viewport.guiScale").headerButton().text());
        var ui = combo("viewport.uiScale");
        ui.selectedIndex(ui.items().indexOf("UI 1.25x"));
        layout();
        assertEquals(1536f, viewport.previewRoot().layoutBounds().width(), 0.5f);
        session.replaceText("<VBox/>");
        layout();
        assertTrue(combo("viewport.guiScale").enabled());
        assertEquals(384f, viewport.previewRoot().layoutBounds().width(), 0.5f);
    }

    @Test
    void uiScaleIsSeparateFromCameraZoomAndDoesNotRewriteTheDocument() {
        var viewport = (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
        session.replaceText("<Screen uiScale='2'><VBox/></Screen>");
        String xml = session.text();
        int edits = session.undoCount();
        viewport.guiScale(3);
        layout();
        assertEquals(320, viewport.previewRoot().layoutBounds().width(), 0.1f);
        var modes = combo("viewport.uiScale");
        modes.selectedIndex(modes.items().indexOf("UI 1.5x"));
        layout();
        assertEquals(640f / 1.5f, viewport.previewRoot().layoutBounds().width(), 0.1f);
        assertEquals(240f, viewport.previewRoot().layoutBounds().height(), 0.1f);
        viewport.zoom(2);
        layout();
        assertEquals(240f, viewport.previewRoot().layoutBounds().height(), 0.1f);
        assertEquals(480f, viewport.onScreen(viewport.previewRoot().layoutBounds()).height(), 0.1f);
        modes.selectedIndex(0);
        layout();
        assertEquals(320, viewport.previewRoot().layoutBounds().width(), 0.1f);
        assertEquals(xml, session.text());
        assertEquals(edits, session.undoCount());
    }

    @Test
    void wheelKeepsTheCursorAnchorAndMiddleDragPansWithoutEditing() {
        var viewport = (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
        RectView child = find(viewport.previewRoot(), "ok").layoutBounds();
        var before = viewport.onScreen(child);
        float x = before.x() + before.width() * 0.25f;
        float y = before.y() + before.height() * 0.5f;
        input.pointerMoved(x, y, 0);
        assertTrue(input.pointerScrolled(x, y, 0, 1, 0, 0));
        layout();
        var zoomed = viewport.onScreen(child);
        assertTrue(zoomed.width() > before.width());
        assertEquals(x, zoomed.x() + zoomed.width() * 0.25f, 0.1f);
        assertEquals(y, zoomed.y() + zoomed.height() * 0.5f, 0.1f);
        input.pointerPressed(x, y, 0, PointerButton.MIDDLE);
        input.pointerMoved(x + 24, y + 18, 0);
        input.pointerReleased(x + 24, y + 18, 0, PointerButton.MIDDLE);
        layout();
        var moved = viewport.onScreen(child);
        assertEquals(zoomed.x() + 24, moved.x(), 0.1f);
        assertEquals(zoomed.y() + 18, moved.y(), 0.1f);
        assertTrue(session.selected().isEmpty());
        assertEquals(0, session.undoCount());
        assertEquals(SOURCE, session.text());
        click(find(viewport.previewRoot(), "ok"));
        assertSame(node("ok"), session.selected().orElseThrow());
        combo("viewport.zoom").selectedIndex(0);
        layout();
        assertEquals(before.x(), viewport.onScreen(child).x(), 0.1f);
        assertEquals(before.y(), viewport.onScreen(child).y(), 0.1f);
    }

    @Test
    void canvasWarnsAboutOverflowAndSelectsTheOffendingWidget() {
        session.replaceText("<StackPanel><Label id='lost' position='absolute' left='470' width='70' text='Outside'/></StackPanel>");
        layout();
        var info = (Label) find(shell.root(), "viewport.info");
        assertTrue(info.text().contains("#lost"), info.text());
        click(info);
        assertSame(node("lost"), session.selected().orElseThrow());
        combo("viewport.guiScale").selectedIndex(2);
        layout();
        assertFalse(info.text().contains("#lost"), info.text());
    }

    @Test
    void canvasChecksFixedStyleSizesInNamedSlotsButSkipsScrollableContent() {
        session.replaceText("""
                <StackPanel xmlns:x="https://unigui.dev/xaml">
                    <StackPanel.Resources>
                        <Style x:Key="Wide"><Setter Property="width" Value="520"/></Style>
                    </StackPanel.Resources>
                    <StackPanel.Children><Box Style="Wide" id="shop" height="80"/></StackPanel.Children>
                </StackPanel>
                """);
        layout();
        var info = (Label) find(shell.root(), "viewport.info");
        assertTrue(info.text().contains("#shop"), info.text());
        var scales = combo("viewport.uiScale");
        scales.selectedIndex(scales.items().indexOf("UI 0.75x"));
        layout();
        assertFalse(info.text().contains("does not fit"), info.text());
        session.replaceText("<ScrollView><VBox height='1500'/></ScrollView>");
        layout();
        assertFalse(info.text().contains("does not fit"), info.text());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "1.25", "1.75", "2.25"})
    void canvasAndPlayKeepControlBoundsAndInputAtFractionalScales(String scale) {
        var viewport = (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
        session.replaceText("""
                <VBox spacing="4" padding="4">
                  <Button id="buy" text="Buy" height="26">
                    <Button.Template>
                      <ControlTemplate Target="Button">
                        <StackPanel>
                          <Box background="#176C67" radius="5"/>
                          <Label text="{TemplateBinding text}" horizontalAlignment="center" verticalAlignment="center"/>
                        </StackPanel>
                      </ControlTemplate>
                    </Button.Template>
                  </Button>
                  <ComboBox id="choices" items="Small|Large" height="24"/>
                  <VirtualTableView id="rows" columns="Item:120|Value:80" rowCount="10000" rowHeight="16" height="76"/>
                  <NodeGraph id="nodes" height="80"/>
                </VBox>""");
        String original = session.text();
        viewport.screen("1920x1080");
        viewport.guiScale(2);
        var modes = combo("viewport.uiScale");
        modes.selectedIndex(modes.items().indexOf("UI " + scale + "x"));
        layout();
        var design = viewport.previewRoot();
        assertEquals(960f / Float.parseFloat(scale), design.layoutBounds().width(), 0.1f);
        var expected = new ArrayList<MutableRect>();
        var ids = List.of("buy", "choices", "rows", "nodes");
        for (var id : ids) expected.add(new MutableRect().set(viewport.onScreen(find(design, id).layoutBounds())));
        verifyLargeControls(design);
        viewport.playing(true);
        layout();
        var play = viewport.playRoot();
        for (int i = 0; i < ids.size(); i++) {
            var bounds = viewport.onScreen(find(play, ids.get(i)).layoutBounds());
            var old = expected.get(i);
            assertEquals(old.x(), bounds.x(), 0.1f, ids.get(i));
            assertEquals(old.y(), bounds.y(), 0.1f, ids.get(i));
            assertEquals(old.width(), bounds.width(), 0.1f, ids.get(i));
            assertEquals(old.height(), bounds.height(), 0.1f, ids.get(i));
        }
        verifyLargeControls(play);
        var buy = (Button) find(play, "buy");
        int[] clicks = {0};
        buy.onClick(event -> clicks[0]++);
        clickCenter(expected.get(0));
        assertEquals(1, clicks[0]);
        var choices = (ComboBox) find(play, "choices");
        clickCenter(expected.get(1));
        layout();
        assertTrue(choices.opened());
        var option = viewport.onScreen(choices.optionButton(1).layoutBounds());
        assertTrue(option.y() >= expected.get(1).y() + expected.get(1).height() - 0.1f);
        clickCenter(option);
        assertEquals("Large", choices.selectedItem());
        assertFalse(choices.opened());
        viewport.playing(false);
        assertEquals(original, session.text());
    }

    private void clickCenter(RectView bounds) {
        float x = bounds.x() + bounds.width() / 2;
        float y = bounds.y() + bounds.height() / 2;
        input.pointerPressed(x, y, 0, PointerButton.PRIMARY);
        input.pointerReleased(x, y, 0, PointerButton.PRIMARY);
    }

    private static void verifyLargeControls(Widget root) {
        var table = (VirtualTableView) find(root, "rows");
        table.scrollToRow(9000);
        var graph = (NodeGraph) find(root, "nodes");
        int[] painted = {0};
        for (int i = 0; i < 500; i++) {
            var child = new Label("Node " + i);
            child.renderer((draw, widget) -> painted[0]++);
            graph.addItem("item" + i, child, 10 + 1200 * i, 10);
        }
        graph.arrange(graph.layoutBounds());
        var draw = new DefaultRenderContext(new DrawList());
        table.renderCached(draw);
        graph.renderCached(draw);
        assertTrue(table.firstVisibleRow() <= 9000 && table.lastVisibleRowExclusive() > 9000);
        assertTrue(table.lastVisibleRowExclusive() - table.firstVisibleRow() < 12);
        assertEquals(1, painted[0]);
    }

    @Test
    void spaceDragMovesCanvasButPlayCentersAndStopRestoresTheCamera() {
        var viewport = (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
        var child = find(viewport.previewRoot(), "ok");
        var old = viewport.onScreen(child.layoutBounds());
        float x = old.x() + old.width() / 2;
        float y = old.y() + old.height() / 2;
        input.keyPressed(KeyCodes.SPACE, 0, 0);
        drag(x, y, x - 20, y + 20);
        input.keyReleased(KeyCodes.SPACE, 0, 0);
        layout();
        assertEquals(old.x() - 20, viewport.onScreen(child.layoutBounds()).x(), 0.1f);
        assertTrue(session.selected().isEmpty());
        var moved = viewport.onScreen(child.layoutBounds());
        click(find(shell.root(), "viewport.play"));
        layout();
        assertTrue(viewport.playing());
        assertCentered(viewport);
        var copy = (Button) find(viewport.playRoot(), "ok");
        boolean[] clicked = {false};
        copy.onClick(event -> clicked[0] = true);
        var bounds = viewport.onScreen(copy.layoutBounds());
        x = bounds.x() + bounds.width() / 2;
        y = bounds.y() + bounds.height() / 2;
        input.pointerPressed(x, y, 0, PointerButton.PRIMARY);
        input.pointerReleased(x, y, 0, PointerButton.PRIMARY);
        assertTrue(clicked[0]);
        input.pointerScrolled(x, y, 0, 1, 0, 0);
        assertEquals(bounds.width(), viewport.onScreen(copy.layoutBounds()).width(), 0.01f);
        click(find(shell.root(), "viewport.play"));
        layout();
        var restored = viewport.onScreen(child.layoutBounds());
        assertEquals(moved.x(), restored.x(), 0.1f);
        assertEquals(moved.y(), restored.y(), 0.1f);
        assertEquals(SOURCE, session.text());
    }

    private void assertCentered(ViewportPanel viewport) {
        var area = find(shell.root(), "viewport.canvas").layoutBounds();
        var frame = viewport.onScreen(find(shell.root(), "viewport.frame").layoutBounds());
        assertEquals(area.x() + area.width() / 2, frame.x() + frame.width() / 2, 0.1f);
        assertEquals(area.y() + area.height() / 2, frame.y() + frame.height() / 2, 0.1f);
        assertTrue(frame.width() <= area.width() + 0.1f && frame.height() <= area.height() + 0.1f);
        assertEquals("Fit", combo("viewport.zoom").selectedItem());
    }

    @ParameterizedTest
    @ValueSource(strings = {"viewport.play", "viewport.fullscreen"})
    void playMapsCapturedPointerAndWheelIntoTheRunningScreen(String launch) {
        var viewport = (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
        session.replaceText("<VBox padding='12'><Slider id='range' min='0' max='100' height='40'/></VBox>");
        viewport.screen("1280x720");
        viewport.guiScale(2);
        viewport.zoom(2);
        layout();
        click(find(shell.root(), launch));
        layout();
        assertCentered(viewport);
        var slider = (Slider) find(viewport.playRoot(), "range");
        var box = viewport.onScreen(slider.layoutBounds());
        float y = box.y() + box.height() / 2;
        float x = box.x() + box.width() / 4;
        input.pointerPressed(x, y, 0, PointerButton.PRIMARY);
        assertEquals(25, slider.value(), 0.01f);
        assertSame(slider, uiContext.capturedPointer(0));
        input.pointerMoved(x + box.width() / 2, y, 0);
        assertEquals(75, slider.value(), 0.01f);
        input.pointerReleased(x + box.width() / 2, y, 0, PointerButton.PRIMARY);
        assertNull(uiContext.capturedPointer(0));
        float[] wheel = new float[2];
        slider.on(dev.sixik.unigui.api.event.ScrollEvent.TYPE, event -> {
            wheel[0] = event.rootX();
            wheel[1] = event.localX();
        });
        input.pointerScrolled(x, y, 0, 1, 0, 0);
        assertEquals(slider.layoutBounds().x() + slider.layoutBounds().width() / 4, wheel[0], 0.01f);
        assertEquals(slider.layoutBounds().width() / 4, wheel[1], 0.01f);
    }

    @Test
    void fullScreenKeepsToolbarInputAndLiveCopyWhileSwitchingBackAndForth() {
        var viewport = (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
        session.replaceText("""
                <VBox padding="8" spacing="6">
                  <Button id="ok" text="Apply" height="30"/>
                  <ComboBox id="options" items="First|Second" height="28"/>
                </VBox>""");
        viewport.zoom(3);
        layout();
        String source = session.text();
        var before = EditorState.encode(viewport.documentView());
        click(find(shell.root(), "viewport.fullscreen"));
        layout();
        assertTrue(viewport.playing());
        assertFalse(shell.shell().overlay().content().visible());
        assertCentered(viewport);
        var area = find(shell.root(), "viewport.canvas").layoutBounds();
        assertEquals(WIDTH, area.width(), 0.1f);
        assertEquals(HEIGHT, area.y() + area.height(), 0.1f);
        for (var id : List.of("play", "restore", "screen", "guiScale", "uiScale", "zoom")) {
            var toolbarItem = find(shell.root(), "viewport." + id);
            assertTrue(toolbarItem.visible());
            assertTrue(toolbarItem.layoutBounds().y() < area.y(), id);
        }
        var running = viewport.playRoot();
        var ok = (Button) find(running, "ok");
        int[] clicks = {0};
        ok.onClick(event -> clicks[0]++);
        clickCenter(viewport.onScreen(ok.layoutBounds()));
        assertEquals(1, clicks[0]);
        var options = (ComboBox) find(running, "options");
        clickCenter(viewport.onScreen(options.layoutBounds()));
        layout();
        assertTrue(options.opened());
        clickCenter(viewport.onScreen(options.optionButton(1).layoutBounds()));
        assertEquals("Second", options.selectedItem());
        var zoom = combo("viewport.zoom");
        click(zoom.headerButton());
        layout();
        assertTrue(zoom.opened());
        click(zoom.optionButton(zoom.items().indexOf("100%")));
        layout();
        assertEquals("100%", zoom.selectedItem());
        click(find(shell.root(), "viewport.restore"));
        layout();
        assertTrue(shell.shell().overlay().content().visible());
        assertSame(running, viewport.playRoot());
        assertEquals("Second", options.selectedItem());
        assertCentered(viewport);
        clickCenter(viewport.onScreen(ok.layoutBounds()));
        assertEquals(2, clicks[0]);
        click(find(shell.root(), "viewport.fullscreen"));
        layout();
        assertSame(running, viewport.playRoot());
        click(find(shell.root(), "viewport.play"));
        layout();
        assertFalse(viewport.playing());
        assertTrue(shell.shell().overlay().content().visible());
        assertNull(viewport.playRoot());
        assertEquals("300%", combo("viewport.zoom").selectedItem());
        assertEquals(before, EditorState.encode(viewport.documentView()));
        assertEquals(source, session.text());
    }

    @Test
    void escapeReturnsFreeSizedPlayToThePaneAndChangingDocumentsExitsFullScreen() {
        var viewport = (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
        viewport.screen("Free");
        session.select(node("ok"));
        layout();
        click(find(shell.root(), "viewport.fullscreen"));
        layout();
        assertCentered(viewport);
        assertEquals(WIDTH, viewport.playRoot().layoutBounds().width(), 0.1f);
        clickCenter(viewport.onScreen(find(viewport.playRoot(), "ok").layoutBounds()));
        shell.root().tick(new dev.sixik.unigui.api.core.FrameContext(1, 1f / 60, 0,
                dev.sixik.unigui.api.core.FramePhase.ANIMATION));
        input.keyPressed(KeyCodes.DELETE, 0, 0);
        input.keyReleased(KeyCodes.DELETE, 0, 0);
        assertEquals(SOURCE, session.text());
        assertTrue(input.keyPressed(KeyCodes.ESCAPE, 0, 0));
        input.keyReleased(KeyCodes.ESCAPE, 0, 0);
        layout();
        assertTrue(viewport.playing());
        assertTrue(shell.shell().overlay().content().visible());
        click(find(shell.root(), "viewport.fullscreen"));
        layout();
        assertFalse(shell.shell().overlay().content().visible());
        shell.context().document(null);
        layout();
        assertFalse(viewport.playing());
        assertTrue(shell.shell().overlay().content().visible());
    }

    @Test
    void canvasStateSurvivesRoundTripAndOldSettingsKeepDocumentScale() {
        var view = new DocumentView();
        EditorState.decode("screen=1280x720|gui=2|zoom=1.5", view);
        assertEquals(0, view.uiScale);
        view.panX = -47;
        view.panY = 18;
        view.uiScale = 1.25f;
        var restored = new DocumentView();
        EditorState.decode(EditorState.encode(view), restored);
        assertEquals("1280x720", restored.screen);
        assertEquals(2, restored.guiScale);
        assertEquals(1.25f, restored.uiScale);
        assertEquals(1.5f, restored.zoom);
        assertEquals(-47, restored.panX);
        assertEquals(18, restored.panY);
    }

    @Test
    void clickingAZoomedPreviewStillSelectsTheWidgetUnderThePointer() {
        ViewportPanel viewport = (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
        viewport.guiScale(1);
        viewport.screen("1280x720");
        layout();
        viewport.zoom(0.5f);
        viewport.applyView();

        Widget ok = find(viewport.previewRoot(), "ok");
        RectView onScreen = viewport.onScreen(ok.layoutBounds());
        assertEquals(ok.layoutBounds().width() * 0.5f, onScreen.width(), 0.5f, "the widget is drawn at half size");

        float x = onScreen.x() + onScreen.width() / 2.0f;
        float y = onScreen.y() + onScreen.height() / 2.0f;
        var area = find(shell.root(), "viewport.surface").layoutBounds();
        assertTrue(area.contains(x, y), "The point being clicked is inside the canvas");
        input.pointerMoved(x, y, 0);
        input.pointerPressed(x, y, 0, PointerButton.PRIMARY);
        input.pointerReleased(x, y, 0, PointerButton.PRIMARY);
        assertSame(node("ok"), session.selected().orElseThrow());
    }

    @Test
    void playModeRunsAnIndependentCopyAndLeavesTheEditedPreviewAlone() {
        ViewportPanel viewport = (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
        layout();
        Widget design = viewport.previewRoot();
        boolean[] designPressed = {false};
        ((dev.sixik.unigui.widgets.interaction.Button) find(design, "ok")).onClick(event -> designPressed[0] = true);

        viewport.playing(true);
        assertTrue(viewport.playing());
        Widget copy = viewport.playRoot();
        assertNotNull(copy, "Play builds its own instance of the interface");
        assertNotSame(design, copy);
        boolean[] copyPressed = {false};
        ((dev.sixik.unigui.widgets.interaction.Button) find(copy, "ok")).onClick(event -> copyPressed[0] = true);
        layout();
        click(find(copy, "ok"));
        assertTrue(copyPressed[0], "the copy gets the click");
        assertFalse(designPressed[0], "the edited preview does not");
        assertTrue(session.selected().isEmpty(), "and nothing is selected");

        // Правка документа не попадает в уже запущенную копию.
        session.apply(dev.sixik.unigui.xaml.edit.Edits.setProperty(node("title"), "text", "Changed"));
        assertEquals("Hello", ((Label) find(viewport.playRoot(), "title")).text(), "the running copy keeps what it was started with");

        viewport.playing(false);
        assertNull(viewport.playRoot(), "stopping throws the copy away");
        assertEquals("Changed", ((Label) find(viewport.previewRoot(), "title")).text(), "the design preview followed the edit");
        click(find(viewport.previewRoot(), "ok"));
        assertFalse(designPressed[0], "back in design mode a click selects instead of pressing");
    }

    @Test
    void selectingARowFarDownScrollsTheHierarchyToIt() {
        // Много строк: выбранная в Viewport должна оказаться видимой в иерархии.
        UiNode root = session.document().root();
        for (int i = 0; i < 60; i++) {
            UiNode extra = new UiNode(dev.sixik.unigui.xaml.UiName.of("Label"));
            extra.set("id", "extra" + i);
            session.apply(dev.sixik.unigui.xaml.edit.Edits.addChild(root, root.children().size(), extra));
        }
        applyAll(EditorPanes.pane(shell, UiEditor.HIERARCHY).content());
        layout();
        HierarchyPanel hierarchy = (HierarchyPanel) shell.panel(UiEditor.HIERARCHY).orElseThrow();
        session.select(root.children().get(root.children().size() - 1));
        applyAll(EditorPanes.pane(shell, UiEditor.HIERARCHY).content());
        layout();

        assertTrue(hierarchy.revealSelected(), "the scroll was done when the layout was known");
        RectView row = all(EditorPanes.pane(shell, UiEditor.HIERARCHY).content(), TreeRowButton.class)
                .stream().filter(button -> button.text().contains("#extra59")).findFirst().orElseThrow().layoutBounds();
        RectView panel = EditorPanes.pane(shell, UiEditor.HIERARCHY).content().layoutBounds();
        assertTrue(row.y() >= panel.y() && row.y() + row.height() <= panel.y() + panel.height() + 1.0f,
                "the selected row is inside the visible area: " + row + " in " + panel);
    }

    private java.util.List<String> keys(String property) {
        return dev.sixik.unigui.xaml.animation.AnimationEdits.all(session.document().root()).get(0).track("ok", property)
                .map(track -> track.keys().stream().map(key -> key.time() + "=" + key.value()).toList()).orElse(List.of());
    }

    private void drag(float x, float y, float toX, float toY) {
        input.pointerMoved(x, y, 0);
        input.pointerPressed(x, y, 0, PointerButton.PRIMARY);
        input.pointerMoved((x + toX) / 2.0f, (y + toY) / 2.0f, 0);
        input.pointerMoved(toX, toY, 0);
        input.pointerReleased(toX, toY, 0, PointerButton.PRIMARY);
        layout();
    }

    /** Запись мышью: бегунок тянут по линейке, виджет — по предпросмотру, ключ — по дорожке; Delete убирает ключ. */
    @Test
    void animationsAreRecordedAndEditedWithTheMouse() {
        shell.shell().openPanel(UiEditor.ANIMATIONS);
        layout();
        ((AnimationsPanel) shell.panel(UiEditor.ANIMATIONS).orElseThrow()).add();
        dev.sixik.unigui.xaml.component.WidgetVariables.find(session.document().root(), "ok").ifPresent(session::select);
        layout();
        click(find(shell.root(), "animations.record"));
        layout();
        // Дорожек ещё нет, поэтому шкалы тоже нет: первый ключ ставится в начале.
        ViewportPanel viewport = (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
        viewport.zoom(1);
        RectView ok = viewport.onScreen(viewport.selectedWidget().layoutBounds());
        float okX = ok.x() + ok.width() / 2.0f;
        float okY = ok.y() + ok.height() / 2.0f;
        drag(okX, okY, okX + 10.0f, okY);
        assertEquals(List.of("0.0=10"), keys("x"));
        assertEquals(List.of(), keys("y"), "the widget did not move down");

        RectView ruler = find(shell.root(), "timeline.ruler").layoutBounds();
        float left = ruler.x() + 144.0f;
        float second = ruler.width() - 160.0f; // на шкале пустой анимации одна секунда
        drag(left, ruler.y() + 5.0f, left + second * 0.5f, ruler.y() + 5.0f);
        assertEquals("0.5", ((TextField) find(shell.root(), "animations.time")).text());
        drag(okX, okY, okX + 30.0f, okY);
        assertEquals(List.of("0.0=10", "0.5=40"), keys("x"));

        Widget rows = find(shell.root(), "timeline.rows");
        float y = rows.layoutBounds().y() + 17.0f * 1.5f;
        drag(left + second * 0.5f, y, left + second * 0.8f, y);
        assertEquals(List.of("0.0=10", "0.8=40"), keys("x"));
        int widgets = session.document().root().children().get(0).children().size();
        input.keyPressed(KeyCodes.DELETE, 0, 0);
        assertEquals(List.of("0.0=10"), keys("x"));
        assertEquals(widgets, session.document().root().children().get(0).children().size(), "the widget itself stays");
    }
}

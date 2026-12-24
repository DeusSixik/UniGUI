package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.FocusLostEvent;
import dev.sixik.unigui.api.core.FramePhase;
import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.event.FocusGainedEvent;
import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.event.TextInputEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.XamlEditorDocument;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.navigation.TreeView.TreeRowButton;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.widgets.interaction.XmlCodeEditor;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.DocumentSource;
import dev.sixik.unigui.xaml.edit.EditorSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class UiEditorTest {
    private static final String SOURCE =
            "<VBox id=\"root\"><Label id=\"title\" text=\"Hello\"/><Button id=\"ok\" text=\"OK\"/></VBox>";

    private DocumentSource source;
    private EditorSession session;
    private XamlEditorDocument document;
    private DocumentEditor shell;

    @BeforeEach
    void setUp() {
        source = DocumentSource.memory("doc", "Doc", SOURCE);
        session = EditorSession.open(source);
        document = new XamlEditorDocument("doc", "Doc", session);
        shell = UiEditor.shell(document);
    }

    // ------------------------------------------------------------------ вспомогательное

    private Widget content(String panel) {
        Widget widget = EditorPanes.pane(shell, panel).content();
        applyAll(widget);
        return widget;
    }

    private static void applyAll(Widget widget) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        for (Widget child : widget.children()) applyAll(child);
    }

    private static <T extends Widget> List<T> all(Widget root, Class<T> type) {
        List<T> found = new ArrayList<>();
        collect(root, type, found);
        return found;
    }

    private static <T extends Widget> void collect(Widget widget, Class<T> type, List<T> into) {
        if (type.isInstance(widget)) into.add(type.cast(widget));
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        for (Widget child : widget.children()) collect(child, type, into);
    }

    private XmlCodeEditor code() {
        return all(content(UiEditor.CODE), XmlCodeEditor.class).get(0);
    }

    /** Автор перестал печатать: поле проверяет текст. */
    private static void pause(XmlCodeEditor editor) {
        for (int i = 0; i < 10; i++) {
            editor.tick(new FrameContext(i, 0.05f, 0.0f, FramePhase.values()[0]));
        }
    }

    private List<String> buttonTexts(String panel) {
        return all(content(panel), TreeRowButton.class).stream().map(TreeRowButton::text).toList();
    }

    private TreeRowButton button(String panel, String text) {
        return all(content(panel), TreeRowButton.class).stream().filter(button -> text.equals(button.text()))
                .findFirst().orElseThrow(() -> new AssertionError("no button '" + text + "' in " + buttonTexts(panel)));
    }

    private UiNode node(String id) {
        return find(session.document().root(), id);
    }

    private static UiNode find(UiNode node, String id) {
        if (id.equals(node.attributeText("id", ""))) return node;
        for (UiNode child : node.children()) {
            UiNode found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }

    /** Поле инспектора по заголовку свойства. */
    private TextField inspectorField(String displayName) {
        for (HBox row : all(content(UiEditor.INSPECTOR), HBox.class)) {
            List<Label> labels = all(row, Label.class);
            if (!labels.isEmpty() && displayName.equals(labels.get(0).text())) return all(row, TextField.class).get(0);
        }
        throw new AssertionError("no inspector row '" + displayName + "'");
    }

    // ------------------------------------------------------------------ иерархия

    @Test
    void hierarchyListsEveryNodeAndClickingSelects() {
        List<String> rows = buttonTexts(UiEditor.HIERARCHY);
        assertEquals(3, rows.size(), rows.toString());
        assertTrue(rows.get(0).contains("VBox"));
        HierarchyPanel panel = (HierarchyPanel) shell.panel(UiEditor.HIERARCHY).orElseThrow();
        assertEquals(2, panel.treeNodeOf(session.document().root()).children().size(), "the children hang under the root");
        assertEquals(3, panel.visibleRows());

        button(UiEditor.HIERARCHY, rows.get(1)).click();
        assertSame(node("title"), session.selected().orElseThrow());
        assertSame(node("title"), shell.context().selection().state().active(),
                "the shared selection mirrors the session");
    }

    @Test
    void hierarchyNodesCollapseAndExpand() {
        HierarchyPanel panel = (HierarchyPanel) shell.panel(UiEditor.HIERARCHY).orElseThrow();
        content(UiEditor.HIERARCHY);
        assertEquals(3, buttonTexts(UiEditor.HIERARCHY).size());
        panel.toggle(session.document().root());
        assertEquals(1, buttonTexts(UiEditor.HIERARCHY).size(), "children of a collapsed node are hidden");
        panel.toggle(session.document().root());
        assertEquals(3, buttonTexts(UiEditor.HIERARCHY).size());
    }

    @Test
    void selectingAHiddenNodeFromAnotherPanelExpandsTheWayToIt() {
        HierarchyPanel panel = (HierarchyPanel) shell.panel(UiEditor.HIERARCHY).orElseThrow();
        content(UiEditor.HIERARCHY);
        panel.toggle(session.document().root());
        assertEquals(1, buttonTexts(UiEditor.HIERARCHY).size());
        session.select(node("ok"));
        assertEquals(3, buttonTexts(UiEditor.HIERARCHY).size(), "a click in the viewport reveals the row");
    }

    @Test
    void hierarchyFollowsStructuralEdits() {
        session.select(node("root"));
        UiEdits.insert(session, session.schema().type("Slider").orElseThrow());
        assertEquals(4, buttonTexts(UiEditor.HIERARCHY).size());
    }

    @Test
    void hierarchyFilterNarrowsTheRows() {
        TextField filter = all(content(UiEditor.HIERARCHY), TextField.class).get(0);
        filter.text("ok");
        assertEquals(1, buttonTexts(UiEditor.HIERARCHY).size());
    }

    // ------------------------------------------------------------------ инспектор

    @Test
    void inspectorShowsTheSelectedNodeProperties() {
        assertTrue(all(content(UiEditor.INSPECTOR), Label.class).stream()
                .anyMatch(label -> "Select a widget".equals(label.text())));

        session.select(node("title"));
        assertEquals("Hello", inspectorField("Text").text());
        assertTrue(all(content(UiEditor.INSPECTOR), Label.class).stream()
                .anyMatch(label -> "Label".equals(label.text())), "the type name heads the panel");
    }

    @Test
    void editingAFieldWritesTheDocumentAndUndoRestoresIt() {
        session.select(node("title"));
        inspectorField("Text").text("Bye");
        assertTrue(session.text().contains("text=\"Bye\""), session.text());
        assertTrue(document.canUndo());

        document.undo();
        assertTrue(session.text().contains("text=\"Hello\""), session.text());
        assertEquals("Hello", inspectorField("Text").text(), "the field follows the undo");
    }

    @Test
    void typingDoesNotRebuildTheFieldBeingEdited() {
        session.select(node("title"));
        TextField before = inspectorField("Text");
        before.text("A");
        before.text("AB");
        assertSame(before, inspectorField("Text"), "the same widget keeps the focus");
        assertTrue(session.text().contains("text=\"AB\""));
    }

    @Test
    void anEmptyFieldRemovesTheAttribute() {
        session.select(node("title"));
        inspectorField("Text").text("");
        assertTrue(node("title").attributeText("text").isEmpty(), session.text());
        assertTrue(document.canUndo());
    }

    @Test
    void anInvalidValueIsShownAndDoesNotBreakTheDocument() {
        session.select(node("title"));
        inspectorField("Opacity").text("lots");
        List<Label> problems = all(content(UiEditor.INSPECTOR), Label.class).stream()
                .filter(label -> !label.text().isEmpty() && label.text().toLowerCase().contains("lots")).toList();
        assertFalse(problems.isEmpty(), "the problem text appears under the field");
    }

    // ------------------------------------------------------------------ палитра

    @Test
    void paletteAddsAWidgetIntoTheSelectedContainer() {
        session.select(node("root"));
        button(UiEditor.PALETTE, "Slider").click();
        UiNode root = session.document().root();
        assertEquals(3, root.children().size());
        assertEquals("Slider", root.children().get(2).type().local());
        assertSame(root.children().get(2), session.selected().orElseThrow(), "the new widget becomes selected");
    }

    @Test
    void paletteFallsBackToTheNearestContainerWhenTheSelectionTakesNoChildren() {
        session.select(node("title"));
        button(UiEditor.PALETTE, "Slider").click();
        UiNode root = session.document().root();
        assertEquals(3, root.children().size(), "added next to the label, inside the VBox");
        assertEquals(0, node("title").children().size());
    }

    @Test
    void paletteIsAListOfCollapsibleGroups() {
        PalettePanel palette = (PalettePanel) shell.panel(UiEditor.PALETTE).orElseThrow();
        content(UiEditor.PALETTE);
        assertTrue(palette.groups().size() > 1, "types are grouped by category: " + palette.groups());
        int open = palette.visibleRows();
        palette.toggleGroup(palette.groups().get(0));
        assertTrue(palette.visibleRows() < open, "collapsing a group hides its types");
        palette.toggleGroup(palette.groups().get(0));
        assertEquals(open, palette.visibleRows());
    }

    @Test
    void paletteSearchFiltersTypes() {
        TextField search = all(content(UiEditor.PALETTE), TextField.class).get(0);
        search.text("slid");
        List<String> texts = buttonTexts(UiEditor.PALETTE);
        assertEquals(2, texts.size(), "the group of the match and the match itself: " + texts);
        assertTrue(texts.contains("Slider"), texts.toString());
    }

    // ------------------------------------------------------------------ предпросмотр

    @Test
    void selectionTagClearsTheFirstRowOfTheCanvas() {
        var area = new MutableRect(20, 50, 300, 200);
        var first = new MutableRect(20, 52, 300, 18);
        var last = new MutableRect(20, 230, 300, 18);
        assertTrue(ViewportPanel.selectionTagY(area, first, 14) > first.bottom());
        assertTrue(ViewportPanel.selectionTagY(area, last, 14) + 14 < last.y());
        assertEquals(54f, ViewportPanel.selectionTagY(area, area, 14));
    }

    private ViewportPanel viewport() {
        return (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
    }

    @Test
    void previewShowsTheDocumentAndFollowsEdits() {
        content(UiEditor.VIEWPORT);
        Widget root = viewport().previewRoot();
        assertNotNull(root);
        assertEquals("Hello", ((Label) find(root, "title")).text());

        session.select(node("title"));
        inspectorField("Text").text("Changed");
        assertEquals("Changed", ((Label) find(viewport().previewRoot(), "title")).text());
    }

    private static Widget find(Widget widget, String id) {
        if (id.equals(widget.id())) return widget;
        for (Widget child : widget.children()) {
            Widget found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }

    @Test
    void theSelectedNodeMapsToItsPreviewWidget() {
        content(UiEditor.VIEWPORT);
        assertNull(viewport().selectedWidget());
        session.select(node("ok"));
        assertSame(find(viewport().previewRoot(), "ok"), viewport().selectedWidget());
    }

    @Test
    void aBrokenDocumentKeepsTheLastGoodPreview() {
        content(UiEditor.VIEWPORT);
        Widget before = viewport().previewRoot();
        session.replaceText("<VBox><NoSuchWidget/></VBox>");
        // Документ разобрался, но тип неизвестен: предпросмотр не меняется, причина показана.
        assertSame(before, viewport().previewRoot());
        assertTrue(all(content(UiEditor.VIEWPORT), Label.class).stream()
                .anyMatch(label -> label.text().equals("ERROR: see Output Log")));
    }

    // ------------------------------------------------------------------ текст и диагностика

    @Test
    void tabIndentsTheWayTheFileDoes() {
        XmlCodeEditor editor = code();
        editor.handle(new dev.sixik.unigui.api.event.FocusGainedEvent(editor, null));
        session.replaceText("<VBox>\n    <Label/>\n</VBox>");
        editor.cursorIndex(7);
        var tab = new dev.sixik.unigui.api.event.KeyPressedEvent(editor, dev.sixik.unigui.api.input.KeyCodes.TAB, 0, 0);
        editor.handle(tab);
        assertTrue(tab.isCancelled(), "the focus stays in the text");
        assertEquals("<VBox>\n        <Label/>\n</VBox>", editor.text());

        session.replaceText("<VBox>\n\t<Label/>\n</VBox>");
        editor.cursorIndex(7);
        editor.handle(new dev.sixik.unigui.api.event.KeyPressedEvent(editor, dev.sixik.unigui.api.input.KeyCodes.TAB, 0, 0));
        assertEquals("<VBox>\n\t\t<Label/>\n</VBox>", editor.text());
    }

    @Test
    void codePanelMirrorsTheDocumentBothWays() {
        XmlCodeEditor editor = all(content(UiEditor.CODE), XmlCodeEditor.class).get(0);
        assertEquals(session.text(), editor.text());

        session.select(node("title"));
        inspectorField("Text").text("FromInspector");
        assertEquals(session.text(), editor.text(), "an inspector edit reaches the text");

        editor.text("<VBox id=\"root\"><Label id=\"title\" text=\"FromCode\"/></VBox>");
        assertEquals("FromInspector", ((Label) find(viewport().previewRoot(), "title")).text(),
                "the document waits for a pause");
        assertTrue(session.dirty() && session.text().contains("FromCode"), "but saving would not lose the text");
        pause(editor);
        assertEquals("FromCode", ((Label) find(viewport().previewRoot(), "title")).text(),
                "typing valid XAML updates the preview");
        assertEquals(2, buttonTexts(UiEditor.HIERARCHY).size());
    }

    @Test
    void typingInCodePanel_keepsFieldHistory_andCtrlZRestoresDocument() {
        XmlCodeEditor editor = all(content(UiEditor.CODE), XmlCodeEditor.class).get(0);
        String original = session.text();
        editor.handle(new FocusGainedEvent(editor, null));
        editor.cursorIndex(original.indexOf("Hello") + 5);
        "!!".codePoints().forEach(c -> editor.handle(new TextInputEvent(editor, c, 0)));
        assertTrue(session.text().contains("Hello!!"), "typing reaches the session");
        assertTrue(editor.canUndo(), "the session echo must not clear the field's history");

        // Оболочка отдаёт Ctrl+Z полю, пока в нём печатают.
        assertFalse(shell.shell().handleKey(KeyCodes.Z, KeyModifiers.CONTROL, editor));
        editor.handle(new KeyPressedEvent(editor, KeyCodes.Z, 0, KeyModifiers.CONTROL));
        assertEquals(original, editor.text());
        assertEquals(original, session.text(), "the undone text reaches the session");
    }

    @Test
    void codeEditorShortcuts_areNotTakenByTheShell() {
        XmlCodeEditor editor = all(content(UiEditor.CODE), XmlCodeEditor.class).get(0);
        assertFalse(shell.shell().handleKey(KeyCodes.SLASH, KeyModifiers.CONTROL, editor));
        assertFalse(shell.shell().handleKey(KeyCodes.D, KeyModifiers.CONTROL | KeyModifiers.SHIFT, editor));
        assertFalse(shell.shell().handleKey(KeyCodes.UP, KeyModifiers.ALT, editor));
        assertFalse(shell.shell().handleKey(KeyCodes.ENTER, KeyModifiers.ALT, editor));
        assertFalse(shell.shell().handleKey(KeyCodes.SPACE, KeyModifiers.CONTROL, editor));
        assertFalse(shell.shell().handleKey(KeyCodes.F8, KeyModifiers.SHIFT, editor));
        assertFalse(shell.shell().handleKey(KeyCodes.DOWN, KeyModifiers.ALT, editor));
        assertFalse(shell.shell().handleKey(KeyCodes.Z, KeyModifiers.CONTROL | KeyModifiers.SHIFT, editor));
    }

    @Test
    void invalidTextIsReportedAndLeavesTheDocumentAlone() {
        XmlCodeEditor editor = all(content(UiEditor.CODE), XmlCodeEditor.class).get(0);
        String good = session.text();
        editor.text("<VBox><Label");
        pause(editor);
        assertEquals(1, editor.diagnostics().size());
        assertTrue(session.document().root().children().size() == 2, "the parsed document is unchanged");
        assertFalse(session.allDiagnostics().isEmpty());
        assertEquals(good.contains("Hello"), true);

        List<Label> lines = all(content(UiEditor.DIAGNOSTICS), Label.class);
        assertFalse(lines.isEmpty());
        assertFalse(lines.stream().anyMatch(label -> "No problems".equals(label.text())));
    }

    @Test
    void typedTextBecomesTheDocumentWhenTheFieldLosesFocus() {
        XmlCodeEditor editor = code();
        editor.handle(new FocusGainedEvent(editor, null));
        editor.text(session.text().replace("Hello", "Bye"));
        editor.handle(new FocusLostEvent(editor, null));
        assertEquals("Bye", ((Label) find(viewport().previewRoot(), "title")).text());
    }

    @Test
    void caretSelectsTheWidgetAndSelectionMovesTheCaret() {
        XmlCodeEditor editor = code();
        editor.handle(new FocusGainedEvent(editor, null));
        editor.cursorIndex(session.text().indexOf("Hello"));
        pause(editor);
        assertSame(node("title"), session.selected().orElseThrow());

        // Пока пишут в тексте, выбор в других панелях каретку не уводит.
        int caret = editor.cursorIndex();
        session.select(node("ok"));
        assertEquals(caret, editor.cursorIndex());

        editor.handle(new FocusLostEvent(editor, null));
        session.select(node("title"));
        session.select(node("ok"));
        assertEquals(session.text().indexOf("<Button") + 1, editor.cursorIndex());
    }

    @Test
    void windowsLineBreaksDoNotBreakTheLink() {
        session.replaceText("<VBox id=\"root\">\r\n  <Label id=\"title\"/>\r\n  <Label txet=\"a\"/>\r\n</VBox>");
        XmlCodeEditor editor = code();
        session.select(node("title"));
        assertEquals(editor.text().indexOf("<Label") + 1, editor.cursorIndex());
        assertTrue(session.text().contains("\r\n"), "looking at the text does not rewrite it");
        pause(editor);
        assertEquals(3, editor.diagnostics().get(0).line());
        assertEquals(10, editor.diagnostics().get(0).column());
    }

    @Test
    void clickingAProblemOpensItsPlaceInTheText() {
        session.replaceText("<VBox id=\"root\">\n  <Label id=\"title\" txet=\"Hello\"/>\n</VBox>");
        shell.context().require(DocumentModes.class).show(DocumentModes.Mode.DESIGNER);
        HBox row = all(content(UiEditor.DIAGNOSTICS), HBox.class).get(0);
        row.handle(new PointerPressedEvent(row, 0.0f, 0.0f, 0.0f, 0.0f, 0, PointerButton.PRIMARY));
        assertEquals(DocumentModes.Mode.XAML, shell.context().require(DocumentModes.class).current());
        assertEquals(session.text().indexOf("txet"), code().cursorIndex());
        assertSame(node("title"), session.selected().orElseThrow());
    }

    @Test
    void diagnosticsStartClean() {
        assertTrue(all(content(UiEditor.DIAGNOSTICS), Label.class).stream()
                .anyMatch(label -> "No problems".equals(label.text())));
    }

    // ------------------------------------------------------------------ команды

    @Test
    void editCommandsOperateOnTheSelection() {
        var commands = shell.context().commands();
        assertFalse(commands.find("edit.delete").orElseThrow().enabled(shell.context()), "nothing selected");

        session.select(node("title"));
        assertTrue(commands.run("edit.moveDown", shell.context()));
        assertEquals("ok", session.document().root().children().get(0).attributeText("id", ""));
        assertTrue(commands.run("edit.moveUp", shell.context()));
        assertEquals("title", session.document().root().children().get(0).attributeText("id", ""));
        commands.run("edit.moveUp", shell.context());
        assertEquals("title", session.document().root().children().get(0).attributeText("id", ""), "already first");

        assertTrue(commands.run("edit.duplicate", shell.context()));
        assertEquals(3, session.document().root().children().size());

        UiNode copy = session.selected().orElseThrow();
        assertTrue(commands.run("edit.delete", shell.context()));
        assertFalse(session.document().root().children().contains(copy));
        assertSame(session.document().root(), session.selected().orElseThrow(), "selection moves to the parent");

        assertFalse(commands.find("edit.delete").orElseThrow().enabled(shell.context()), "the root cannot be deleted");
    }

    @Test
    void saveWritesTheSourceAndUndoIsAvailableThroughTheMenuCommands() {
        var commands = shell.context().commands();
        assertFalse(commands.find("file.save").orElseThrow().enabled(shell.context()));

        session.select(node("title"));
        inspectorField("Text").text("Saved");
        assertTrue(commands.run("file.save", shell.context()));
        assertTrue(source.readText().contains("text=\"Saved\""));

        assertTrue(commands.run("edit.undo", shell.context()));
        assertTrue(session.text().contains("Hello"));
    }

    @Test
    void layoutsSwitchTheCenterTab() {
        assertEquals(UiEditor.DESIGNER_LAYOUT, shell.shell().currentLayout());
        assertEquals(UiEditor.VIEWPORT, shell.shell().dock().manager().snapshot().activePaneId());
        shell.shell().applyLayout(UiEditor.XAML_LAYOUT);
        assertEquals(UiEditor.CODE, shell.shell().dock().manager().snapshot().activePaneId());
        assertTrue(shell.shell().isOpen(UiEditor.INSPECTOR));
        assertFalse(shell.shell().isOpen(UiEditor.HIERARCHY));
        shell.shell().openPanel(UiEditor.HIERARCHY);
        assertTrue(shell.shell().isOpen(UiEditor.HIERARCHY));
    }

    @Test
    void foldedBlocksStayWithTheirDocument() {
        String text = "<VBox id=\"root\">\n  <HBox id=\"row\">\n    <Label id=\"title\" text=\"Hello\"/>\n  </HBox>\n</VBox>";
        EditorSession foldedSession = EditorSession.open(DocumentSource.memory("folded", "Folded", text));
        XamlEditorDocument foldedDocument = new XamlEditorDocument("folded", "Folded", foldedSession);
        shell.context().document(foldedDocument);
        XmlCodeEditor editor = all(content(UiEditor.CODE), XmlCodeEditor.class).get(0);
        editor.fold(2);
        assertTrue(editor.isLineHidden(3));

        foldedSession.replaceText(text.replace("Hello", "Hi there"));
        assertTrue(editor.text().contains("Hi there"));
        assertEquals(List.of(2), editor.foldedLines(), "an edit from another panel keeps the fold");

        shell.context().document(document);
        assertEquals(List.of(), editor.foldedLines());
        shell.context().document(foldedDocument);
        assertEquals(List.of(2), editor.foldedLines(), "the fold comes back with the document");
        assertFalse(shell.shell().handleKey(KeyCodes.LEFT_BRACKET, KeyModifiers.CONTROL | KeyModifiers.SHIFT, editor));
        assertFalse(shell.shell().handleKey(KeyCodes.G, KeyModifiers.CONTROL, editor));
    }

    @Test
    void switchingDocumentsRefreshesThePanels() {
        XamlEditorDocument other = new XamlEditorDocument("other", "Other",
                EditorSession.open(DocumentSource.memory("other", "Other", "<HBox id=\"solo\"/>")));
        shell.context().document(other);
        assertEquals(1, buttonTexts(UiEditor.HIERARCHY).size());
        assertEquals("solo", find(viewport().previewRoot(), "solo").id());

        shell.context().document(null);
        assertEquals(0, buttonTexts(UiEditor.HIERARCHY).size());
        assertNull(viewport().previewRoot());
    }
}

package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.EditorDocument;
import dev.sixik.unigui.editor.XamlEditorDocument;
import dev.sixik.unigui.editor.style.FlatField;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.UiName;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.Edits;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Окно проекта: обозреватель файлов, вкладки и режимы документов. */
final class ProjectEditorTest {
    private static final String MAIN = "screens/main.xaml";
    private static final String CARD = "components/card.xaml";

    @TempDir
    Path temp;

    private Project project;
    private DocumentEditor shell;
    private long now = 10_000L;

    @BeforeEach
    void setUp() {
        project = Project.create(new PackManifest("shop", "1.0", "Shop", ""));
        project.createScreen("main");
        project.createComponent("Card");
        project.createStruct("Product");
        project.session(MAIN).replaceText("<VBox id=\"root\"><Button id=\"buy\"/></VBox>");
        shell = UiEditor.project(project, temp.resolve("project"), temp.resolve("out/shop.zip"));
        browser().clock = () -> now;
    }

    private ContentBrowser browser() {
        return (ContentBrowser) shell.panel(UiEditor.CONTENT).orElseThrow();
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

    private Widget inBrowser(String id) {
        return find(EditorPanes.pane(shell, UiEditor.CONTENT).content(), id);
    }

    private Button button(String id) {
        Widget widget = find(shell.root(), id);
        assertNotNull(widget, "no widget " + id);
        return (Button) widget;
    }

    private void click(String path) {
        browser().show(path.substring(0, path.lastIndexOf('/') + 1));
        ((Button) inBrowser("content.file." + path)).click();
    }

    private void open(String path) {
        click(path);
        click(path);
        now += 1_000L;
    }

    private void create(String kind) {
        run(browser().newMenu(), kind);
    }

    private static void run(List<ContextMenus.Entry> menu, String title) {
        menu.stream().filter(entry -> title.equals(entry.title())).findFirst().orElseThrow().action().run();
    }

    private void menu(String path, String title) {
        run(browser().menu(project.entries().stream().filter(entry -> entry.path().equals(path)).findFirst().orElseThrow()), title);
    }

    private void name(String text) {
        FlatField field = (FlatField) inBrowser("content.name");
        field.text(text);
        field.commit();
    }

    private String openTitle() {
        return shell.context().document().map(EditorDocument::title).orElse("");
    }

    private List<String> tabs() {
        return shell.context().documents().open().stream().map(EditorDocument::title).toList();
    }

    private EditorDocument current() {
        return shell.context().document().orElseThrow();
    }

    private String layout() {
        return shell.shell().currentLayout();
    }

    // ------------------------------------------------------------------ вкладки

    private void frames(int count) {
        for (int i = 0; i < count; i++) {
            shell.root().tick(new dev.sixik.unigui.api.core.FrameContext(i, 0.5f, 0.0f,
                    dev.sixik.unigui.api.core.FramePhase.ANIMATION));
        }
    }

    private Project reopen() {
        Project next = Project.create(new PackManifest("shop", "1.0", "Shop", ""));
        next.createScreen("main");
        shell = UiEditor.project(next, temp.resolve("project"), null);
        return next;
    }

    /** Закрыли окно с правками: при следующем открытии их можно вернуть, а файлы проекта не тронуты. */
    @Test
    void unsavedEditsSurviveClosingTheWindow() {
        open(MAIN);
        project.session(MAIN).replaceText("<VBox id=\"late\"/>");
        shell.root().dispose();
        assertTrue(Files.notExists(temp.resolve("project")), "the project itself is not saved");

        project = reopen();
        open(MAIN);
        frames(1);
        assertTrue(find(shell.root(), "recovery.files") != null);
        button("recovery.restore").click();
        assertEquals("<VBox id=\"late\"/>", project.text(MAIN).orElse(""));
        assertTrue(current().dirty());
        assertEquals(project.session(MAIN), ((XamlEditorDocument) current()).session(), "the tab shows the restored text");
        assertTrue(find(shell.root(), "recovery.files") == null, "the question is gone");

        browser().saveAll();
        shell.root().dispose();
        assertTrue(Files.notExists(temp.resolve("project.autosave.zip")), "nothing to recover after saving");
    }

    @Test
    void discardedBackupIsNotOfferedAgain() {
        project.session(MAIN).replaceText("<VBox id=\"late\"/>");
        shell.root().dispose();
        reopen();
        frames(1);
        button("recovery.discard").click();
        shell.root().dispose();
        assertTrue(Files.notExists(temp.resolve("project.autosave.zip")));
    }

    @Test
    void oneClickSelectsAndTwoOpenATab() {
        assertEquals(DocumentModes.START_LAYOUT, layout(), "nothing is open: only the files are shown");
        click(CARD);
        assertEquals(CARD, browser().selectedPath());
        assertEquals("", openTitle());
        now += 5_000L;
        click(CARD);
        assertEquals("", openTitle(), "two slow clicks are not a double click");
        click(CARD);
        assertEquals("card.xaml", openTitle());
        assertTrue(current() instanceof XamlEditorDocument);

        now += 5_000L;
        open(MAIN);
        open(CARD);
        assertEquals(List.of("card.xaml", "main.xaml"), tabs(), "an open file only becomes current");
        button("tab.shop/" + MAIN).click();
        assertEquals("main.xaml", openTitle());
    }

    @Test
    void closingAChangedDocumentAsksAndClosingASavedOneDoesNot() throws IOException {
        project.save(temp.resolve("project"));
        open(MAIN);
        open(CARD);
        assertTrue(DocumentTabs.closeMenu(shell.context(), current()).isEmpty());
        button("tab.close.shop/" + CARD).click();
        assertEquals(List.of("main.xaml"), tabs());

        EditorSession session = project.session(MAIN);
        session.apply(Edits.setProperty(session.document().root(), "spacing", "7"));
        assertTrue(button("tab.shop/" + MAIN).text().startsWith("•"));
        List<ContextMenus.Entry> question = DocumentTabs.closeMenu(shell.context(), current());
        assertEquals(1, shell.context().documents().open().size(), "asking closes nothing yet");
        run(question, "Close without Saving");
        assertEquals(List.of(), tabs());
        assertFalse(project.text(MAIN).orElseThrow().contains("spacing=\"7\""), "the change is dropped");
        assertEquals(DocumentModes.START_LAYOUT, layout());

        open(MAIN);
        session = project.session(MAIN);
        session.apply(Edits.setProperty(session.document().root(), "spacing", "9"));
        run(DocumentTabs.closeMenu(shell.context(), current()), "Save and Close");
        assertEquals(List.of(), tabs());
        assertTrue(Files.readString(temp.resolve("project").resolve(MAIN)).contains("spacing=\"9\""), "saved to disk");
    }

    @Test
    void savingADocumentWritesOnlyItsFile() throws IOException {
        project.save(temp.resolve("project"));
        for (String path : List.of(MAIN, CARD)) {
            open(path);
            EditorSession session = project.session(path);
            UiNode body = dev.sixik.unigui.xaml.component.WidgetRoot.body(session.document().root()).orElseThrow();
            session.apply(Edits.setProperty(body, "opacity", "0.5"));
        }
        assertTrue(current().dirty());
        button("toolbar.file.save").click();
        assertFalse(current().dirty());
        assertTrue(Files.readString(temp.resolve("project").resolve(CARD)).contains("opacity"));
        assertFalse(Files.readString(temp.resolve("project").resolve(MAIN)).contains("opacity"));
        assertTrue(project.unsaved(MAIN));
    }

    // ------------------------------------------------------------------ режимы

    @Test
    void everyDocumentRemembersItsModeAndAStructHasItsOwn() {
        open(MAIN);
        assertEquals(UiEditor.DESIGNER_LAYOUT, layout());
        button("toolbar.mode.Graph").click();
        assertEquals(UiEditor.GRAPH_LAYOUT, layout());
        assertTrue(shell.shell().isOpen(UiEditor.CONTRACT));
        assertFalse(shell.shell().isOpen(UiEditor.PALETTE), "a mode shows only its own panels");

        open("structs/product.xaml");
        assertEquals(UiEditor.FIELDS_LAYOUT, layout());
        assertTrue(shell.shell().isOpen(UiEditor.STRUCT));
        assertNull(find(shell.root(), "toolbar.mode.Graph"), "a struct has no graph");

        open(MAIN);
        assertEquals(UiEditor.GRAPH_LAYOUT, layout());
    }

    @Test
    void aModeKeepsTheUsersArrangementUntilItIsReset() {
        open(MAIN);
        shell.shell().openPanel(UiEditor.RUN);
        button("toolbar.mode.XAML").click();
        assertFalse(shell.shell().isOpen(UiEditor.RUN));
        button("toolbar.mode.Designer").click();
        assertTrue(shell.shell().isOpen(UiEditor.RUN));
        shell.context().commands().run("view.reset", shell.context());
        assertFalse(shell.shell().isOpen(UiEditor.RUN));
    }

    @Test
    void aButtonOfAPlainScreenIsHandledInTheGraph() {
        open(MAIN);
        EditorSession session = project.session(MAIN);
        session.select(session.document().root().children().get(0));
        EditorPanes.pane(shell, UiEditor.INSPECTOR);
        InspectorPanel inspector = (InspectorPanel) shell.panel(UiEditor.INSPECTOR).orElseThrow();
        assertTrue(inspector.menuOf("onClick").contains("Handle in Graph"));
        assertTrue(inspector.handle("onClick"));
        assertEquals(UiEditor.GRAPH_LAYOUT, layout());
        assertTrue(session.text().contains("Event.BuyClick"), session.text());
        assertEquals(1, session.undoCount());
        session.undo();
        assertEquals("VBox", session.document().root().type().local());
    }

    @Test
    void selectionBelongsToItsDocument() {
        open(MAIN);
        EditorSession session = project.session(MAIN);
        UiNode buy = session.document().root().children().get(0);
        session.select(buy);
        open(CARD);
        assertTrue(shell.context().selection().state().items().isEmpty());
        open(MAIN);
        assertSame(buy, shell.context().selection().state().active());
    }

    // ------------------------------------------------------------------ файлы

    @Test
    void aNewFileIsNamedInPlaceAndNamesAreChecked() {
        create("Reusable widget");
        assertTrue(project.has("components/widget1.xaml"));
        name("ProductCard");
        assertTrue(project.has("components/productCard.xaml"), browser().statusText());
        assertFalse(project.has("components/widget1.xaml"));
        assertNotNull(inBrowser("content.file.components/productCard.xaml"));
        assertNull(inBrowser("content.name"));

        create("Screen");
        name("Screen1");
        assertTrue(project.has("screens/Screen1.xaml"), "the suggested name may be kept");

        create("Reusable widget");
        name("ProductCard");
        assertTrue(browser().statusText().contains("already exists"), browser().statusText());
        assertTrue(project.has("components/widget1.xaml"));
    }

    private static dev.sixik.unigui.xaml.UiNode node(dev.sixik.unigui.xaml.UiNode from, String id) {
        if (id.equals(from.attributeText("id", ""))) return from;
        return from.children().stream().map(child -> node(child, id)).filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    private List<ContextMenus.Entry> widgetMenu(EditorSession session, String id) {
        session.select(node(session.document().root(), id));
        return WidgetMenu.entries(shell.context(), new ComponentView(), session);
    }

    /** Wrap With и Extract to Widget: контейнер, вопрос об имени, тег на месте виджета и новый файл в списке. */
    @Test
    void aWidgetIsWrappedAndThenExtracted() {
        open(MAIN);
        EditorSession session = UiEditor.sessionOf(shell.context());
        List<ContextMenus.Entry> wrap = widgetMenu(session, "buy").stream().filter(entry -> "Wrap With".equals(entry.title()))
                .findFirst().orElseThrow().children();
        run(wrap, "HBox");
        assertEquals("HBox", session.selected().orElseThrow().type().local());

        run(WidgetMenu.entries(shell.context(), new ComponentView(), session), "Extract to Widget...");
        FlatField field = (FlatField) find(shell.root(), "extract.name");
        assertEquals("HBoxWidget", field.text());
        field.text("Card");
        assertFalse(button("extract.accept").enabled(), "the name is taken");
        field.text("BuyRow");
        assertTrue(button("extract.accept").enabled());
        button("extract.accept").click();
        assertNull(find(shell.root(), "extract.name"));
        assertTrue(project.has("components/buyRow.xaml"));
        assertTrue(session.text().contains("<BuyRow"), session.text());
        assertSame(session, UiEditor.sessionOf(shell.context()), "the document stays open with its history");
        assertEquals("main.xaml", openTitle());
        assertEquals(List.of(), project.check());
        browser().show("components/");
        assertNotNull(inBrowser("content.file.components/buyRow.xaml"));
        session.undo();
        assertNotNull(node(session.document().root(), "buy"));
    }

    /** Виджет, к которому обращается граф, не выносится: вместо вопроса открывается список мест. */
    @Test
    void aWidgetOfTheGraphIsNotExtracted() {
        open(CARD);
        EditorSession session = UiEditor.sessionOf(shell.context());
        session.replaceText("""
                <Component x:Name="Card" xmlns:x="https://unigui.dev/xaml">
                  <VBox id="root"><HBox id="row"><Label id="name"/></HBox></VBox>
                  <Component.Graph><Node Id="g" Type="Widget.Get" Target="name" Property="text"/></Component.Graph>
                </Component>""");
        run(widgetMenu(session, "row"), "Extract to Widget...");
        assertNull(find(shell.root(), "extract.name"));
        assertFalse(widgetMenu(session, "root").stream().filter(entry -> "Extract to Widget...".equals(entry.title()))
                .findFirst().orElseThrow().enabled(), "the body is the whole widget");
    }

    @Test
    void renamingKeepsTheTabUnderItsNewName() {
        open(CARD);
        open(MAIN);
        menu(CARD, "Rename");
        name("ProductCard");
        assertEquals(List.of("productCard.xaml", "main.xaml"), tabs());
        assertEquals("main.xaml", openTitle());
    }

    @Test
    void deletingIsRefusedWhileTheFileIsUsedAndClosesItsTab() {
        project.session(MAIN).replaceText("<VBox><Card id=\"c\"/></VBox>");
        open(MAIN);
        menu(CARD, "Delete");
        assertTrue(project.has(CARD));
        assertTrue(browser().statusText().contains("used by"), browser().statusText());

        menu(MAIN, "Delete");
        assertFalse(project.has(MAIN));
        assertEquals(List.of(), tabs());
        menu(CARD, "Delete");
        assertFalse(project.has(CARD), "unused once the screen is gone");

        button("content.undo").click();
        button("content.undo").click();
        assertTrue(project.has(MAIN));
        assertTrue(browser().statusText().startsWith("Undid"), browser().statusText());
        button("content.redo").click();
        assertFalse(project.has(MAIN));
    }

    @Test
    void foldersAndSearchNarrowTheList() {
        ((Button) inBrowser("content.folder.components/")).click();
        assertNotNull(inBrowser("content.file." + CARD));
        assertNull(inBrowser("content.file." + MAIN));
        ((Button) inBrowser("content.folder.")).click();
        assertNotNull(inBrowser("content.open.structs/"), "nested folders are shown next to the files");
        ((TextField) inBrowser("content.search")).text("prod");
        assertNull(inBrowser("content.file." + CARD));
        assertNotNull(inBrowser("content.file.structs/product.xaml"));
    }

    @Test
    void widgetsOfTheProjectCanBePlacedButNotInsideThemselves() {
        var card = browser().widgetType(CARD).orElseThrow();
        assertEquals("Card", card.name().local());
        open(MAIN);
        EditorSession main = project.session(MAIN);
        assertTrue(main.schema().contains(UiName.of("Card")), "the palette lists it too");
        main.select(main.document().root());
        assertTrue(UiEdits.insert(main, card).isPresent());
        assertTrue(main.text().contains("<Card"), main.text());
        assertTrue(main.allDiagnostics().isEmpty(), main.allDiagnostics().toString());

        EditorSession own = project.session(CARD);
        own.select(own.document().root().children().get(0));
        assertTrue(UiEdits.insert(own, card).isEmpty(), "a widget inside itself would never end");
    }

    // ------------------------------------------------------------------ проверка, сохранение, экспорт

    @Test
    void checkListsProblemsAndTheyOpenTheirFile() {
        project.session(MAIN).replaceText("<VBox><NoSuchWidget/></VBox>");
        button("content.check").click();
        assertTrue(browser().statusText().contains("1 problem"), browser().statusText());
        Button problem = problem(EditorPanes.pane(shell, UiEditor.CONTENT).content());
        assertNotNull(problem, "the problem is listed");
        problem.click();
        assertEquals("main.xaml", openTitle());
    }

    private static Button problem(Widget widget) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        if (widget instanceof Button button && button.text().contains("NoSuchWidget")) return button;
        for (Widget child : widget.children()) {
            Button found = problem(child);
            if (found != null) return found;
        }
        return null;
    }

    @Test
    void saveAllWritesTheFolderAndExportWritesTheArchive() throws IOException {
        open(MAIN);
        assertTrue(current().dirty(), "it is not on disk yet");
        button("content.save").click();
        assertTrue(Files.isRegularFile(temp.resolve("project/pack.xaml")), browser().statusText());
        assertTrue(Files.isRegularFile(temp.resolve("project").resolve(CARD)));
        assertFalse(current().dirty());

        button("content.export").click();
        assertArrayEquals(project.toArchive(), Files.readAllBytes(temp.resolve("out/shop.zip")));
    }
}

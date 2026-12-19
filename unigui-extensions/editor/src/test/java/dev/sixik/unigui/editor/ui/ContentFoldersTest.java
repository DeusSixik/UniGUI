package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.EditorDocument;
import dev.sixik.unigui.editor.style.FlatField;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.xaml.pack.AssetPack;
import dev.sixik.unigui.xaml.pack.PackLibrary;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Вложенные папки в Content Browser и настройки пака: пространство имён и экспорт под ним. */
final class ContentFoldersTest {
    @TempDir
    Path temp;

    private Project project;
    private DocumentEditor shell;
    private PackLibrary library;

    @BeforeEach
    void setUp() {
        project = Project.create(new PackManifest("shop", "1.0", "Shop", ""));
        project.createScreen("main");
        library = PackLibrary.open(temp.resolve("unigui"));
        shell = UiEditor.project(project, library);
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

    private static void run(List<ContextMenus.Entry> menu, String title) {
        menu.stream().filter(entry -> title.equals(entry.title())).findFirst().orElseThrow().action().run();
    }

    private void name(String text) {
        FlatField field = (FlatField) inBrowser("content.name");
        assertNotNull(field, "the new item waits for a name");
        field.text(text);
        field.commit();
    }

    private List<String> tabs() {
        return shell.context().documents().open().stream().map(EditorDocument::title).toList();
    }

    @Test
    void aFolderIsCreatedNamedAndFilledInPlace() {
        browser().show("screens/");
        run(browser().newMenu(), "Folder");
        name("menus");
        assertTrue(project.hasFolder("screens/menus/"));
        assertNotNull(inBrowser("content.open.screens/menus/"), "the folder shows up as a cell");
        assertNotNull(find(EditorPanes.pane(shell, UiEditor.CONTENT).content(), "content.folder.screens/menus/"),
                "and in the tree");

        browser().show("screens/menus/");
        run(browser().newMenu(), "Screen");
        name("settings");
        assertTrue(project.has("screens/menus/settings.xaml"), project.entries().toString());
        assertEquals("screens/menus/", browser().shownFolder());

        browser().show("components/");
        run(browser().newMenu(), "Screen");
        name("other");
        assertTrue(project.has("screens/other.xaml"), "a screen created elsewhere goes to screens/");
    }

    @Test
    void aFolderRenamesAndDeletesAndItsTabsFollow() {
        String menus = project.createFolder("screens/", "menus");
        project.createScreenIn(menus, "settings");
        browser().open("screens/menus/settings.xaml");
        assertEquals(List.of("settings.xaml"), tabs());

        browser().show("screens/");
        run(browser().folderMenu(menus), "Rename");
        name("windows");
        assertTrue(project.has("screens/windows/settings.xaml"));
        assertEquals(List.of("settings.xaml"), tabs(), "the open tab moved with its file");
        assertEquals("screens/windows/settings.xaml",
                ((ProjectDocument) shell.context().document().orElseThrow()).path());

        assertTrue(browser().folderMenu("screens/").stream().filter(entry -> "Delete".equals(entry.title()))
                .noneMatch(ContextMenus.Entry::enabled), "the kind folders stay");
        run(browser().folderMenu("screens/windows/"), "Delete");
        assertFalse(project.hasFolder("screens/windows/"));
        assertEquals(List.of(), tabs(), "the tab of a deleted file closes");
        assertTrue(browser().statusText().contains("Undo"), browser().statusText());
    }

    @Test
    void filesMoveIntoFoldersOfTheirKind() {
        String menus = project.createFolder("screens/", "menus");
        browser().move("screens/main.xaml", menus);
        assertTrue(project.has("screens/menus/main.xaml"));
        project.createComponent("Card");
        browser().move("components/card.xaml", menus);
        assertTrue(project.has("components/card.xaml"), "a widget does not become a screen");
        assertTrue(browser().statusText().contains("components/"), browser().statusText());
    }

    @Test
    void oneEditorSwitchesBetweenThePacksOfTheLibrary() throws IOException {
        project.save(library.projects().resolve("shop"));
        library.createProject(new PackManifest("hud", "1.0", "HUD", ""));
        Project packOnly = Project.create(new PackManifest("loot", "1.0", "Loot", ""));
        packOnly.createScreen("chest");
        library.export(packOnly);

        List<String> opened = new java.util.ArrayList<>();
        shell = UiEditor.project(project, library.projects().resolve("shop"), library,
                dev.sixik.unigui.xaml.load.LoadOptions.DEFAULT, dev.sixik.unigui.editor.UiEditorTheme.dark(),
                builder -> builder, (next, folder) -> opened.add(next.manifest().id() + "@" + folder.getFileName()));
        ProjectSwitcher switcher = new ProjectSwitcher(library, library.projects().resolve("shop"),
                (next, folder) -> opened.add(next.manifest().id() + "@" + folder.getFileName()), () -> { }, text -> { });
        List<String> titles = switcher.entries().stream().map(ContextMenus.Entry::title)
                .filter(java.util.Objects::nonNull).toList();
        assertEquals(List.of("hud", "• shop", "Import loot.zip (loot)"), titles);

        run(switcher.entries(), "hud");
        run(switcher.entries(), "Import loot.zip (loot)");
        assertEquals(List.of("hud@hud", "loot@loot"), opened);
        assertTrue(Files.isRegularFile(library.projects().resolve("loot/screens/chest.xaml")), "the pack became a project");
        assertTrue(shell.context().commands().find("file.openProject").isPresent());
        assertTrue(shell.context().commands().find("file.newProject").isPresent());
    }

    @Test
    void theNamespaceChangesAndTheExportFollowsIt() throws IOException {
        PackSettings.open(shell.context(), project);
        OverlayLayer overlay = shell.context().require(OverlayLayer.class);
        FlatField namespace = (FlatField) find(overlay, "pack.namespace");
        ToolButton accept = (ToolButton) find(overlay, "pack.accept");
        namespace.text("Bad Id");
        assertFalse(accept.enabled());
        assertFalse(((dev.sixik.unigui.widgets.display.Label) find(overlay, "pack.problem")).text().isEmpty());

        ((ToolButton) inBrowser("content.export")).click();
        Path old = library.packs().resolve("shop.zip");
        assertTrue(Files.isRegularFile(old));

        namespace.text("market");
        ((FlatField) find(overlay, "pack.name")).text("Market");
        assertTrue(accept.enabled());
        accept.click();
        assertEquals("market", project.manifest().id());
        assertEquals("Market", project.manifest().name());
        assertNull(find(overlay, "pack.namespace"), "the window closed");

        ((ToolButton) inBrowser("content.export")).click();
        Path fresh = library.packs().resolve("market.zip");
        assertEquals("market", AssetPack.open(fresh).manifest().id());
        assertFalse(Files.exists(old), "the old pack of this project is gone, the game would load both");
        assertTrue(browser().statusText().contains("removed the old shop.zip"), browser().statusText());

        project.undo();
        assertEquals("shop", project.manifest().id(), "the change is one undo step");
    }
}

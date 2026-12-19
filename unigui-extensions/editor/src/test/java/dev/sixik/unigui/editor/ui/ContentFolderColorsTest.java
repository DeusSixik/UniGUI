package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.style.FlatField;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/** Цвет папок в Content Browser: окно с готовыми цветами, свой цвет, сброс и несколько папок разом. */
final class ContentFolderColorsTest {
    private Project project;
    private DocumentEditor shell;

    @BeforeEach
    void setUp() {
        project = Project.create(new PackManifest("shop", "1.0", "Shop", ""));
        project.createScreen("main");
        shell = UiEditor.project(project, null, null);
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

    private Widget window(String id) {
        Widget found = find(shell.root(), id);
        assertNotNull(found, id);
        return found;
    }

    private static void run(List<ContextMenus.Entry> menu, String title) {
        ContextMenus.Entry entry = menu.stream().filter(item -> title.equals(item.title())).findFirst().orElseThrow();
        assertTrue(entry.enabled(), title);
        entry.action().run();
    }

    @Test
    void aFolderTakesAPresetOrItsOwnColorAndLosesIt() {
        String cards = project.createFolder("components/", "cards");
        run(browser().folderMenu(cards), "Set Color...");
        ((Button) window("folderColor.preset.3")).click();
        assertEquals(Optional.of(FolderColors.PRESETS.get(3)), project.folderColor(cards));
        assertNull(find(shell.root(), "folderColor"), "a preset closes the window");

        run(browser().folderMenu(cards), "Set Color...");
        FlatField hex = (FlatField) window("folderColor.hex");
        assertEquals(FolderColors.PRESETS.get(3), hex.text(), "the window starts from the folder's color");
        hex.text("#12ab34");
        ((Button) window("folderColor.accept")).click();
        assertEquals(Optional.of("#12AB34"), project.folderColor(cards));

        run(browser().folderMenu(cards), "Clear Color");
        assertEquals(Optional.empty(), project.folderColor(cards));
        assertFalse(browser().folderMenu(cards).stream().filter(item -> "Clear Color".equals(item.title()))
                .findFirst().orElseThrow().enabled());
    }

    @Test
    void selectedFoldersAreColoredTogether() {
        String cards = project.createFolder("components/", "cards");
        String icons = project.createFolder("components/", "icons");
        browser().show("components/");
        browser().pick(cards, false, false);
        browser().pick(icons, true, false);
        run(browser().folderMenu(icons), "Set Color...");
        ((Button) window("folderColor.preset.0")).click();
        assertEquals(project.folderColor(cards), project.folderColor(icons));
        assertTrue(project.folderColor(cards).isPresent());
        assertTrue(project.undo());
        assertTrue(project.folderColor(cards).isEmpty() && project.folderColor(icons).isEmpty(), "one undo step");
    }

    @Test
    void aColorIsKeptOnDiskRightAwayWithoutSavingTheProject(@org.junit.jupiter.api.io.TempDir java.nio.file.Path temp)
            throws java.io.IOException {
        java.nio.file.Path folder = temp.resolve("shop");
        project.save(folder);
        Project opened = Project.open(folder);
        DocumentEditor editor = UiEditor.project(opened, folder, null);
        ContentBrowser browser = (ContentBrowser) editor.panel(UiEditor.CONTENT).orElseThrow();
        browser.colorFolders(List.of("screens/"), "#3FB950");
        assertEquals(Optional.of("#3FB950"), Project.open(folder).folderColor("screens/"),
                "a reopened project has the color without Save All");
        browser.colorFolders(List.of("screens/"), null);
        assertFalse(java.nio.file.Files.exists(folder.resolve(Project.FOLDER_COLORS)));
    }
}

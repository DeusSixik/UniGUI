package dev.sixik.unigui.xaml;

import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Вложенные папки проекта: создание, документы в них, переименование, перенос, удаление, диск и пак. */
final class ProjectFoldersTest {
    private static Project project() {
        Project project = Project.create(new PackManifest("shop", "1.0", "Shop", ""));
        project.createScreen("main");
        return project;
    }

    @Test
    void documentsLiveInNestedFolders() {
        Project project = project();
        String menus = project.createFolder("screens/", "menus");
        assertEquals("screens/menus/", menus);
        assertTrue(project.hasFolder(menus), "an empty folder is visible");
        Project.Entry settings = project.createScreenIn(menus, "settings");
        assertEquals("screens/menus/settings.xaml", settings.path());
        String cards = project.createFolder("components/", "cards");
        assertEquals("components/cards/itemCard.xaml", project.createComponentIn(cards, "ItemCard").path());

        assertEquals("", project.rename(settings.path(), "options"));
        assertTrue(project.has("screens/menus/options.xaml"), "renaming keeps the folder");

        assertThrows(IllegalArgumentException.class, () -> project.createFolder("screens/", "bad name"));
        assertThrows(IllegalArgumentException.class, () -> project.createFolder("screens/", "menus"));
        assertThrows(IllegalArgumentException.class, () -> project.createScreenIn("components/", "Wrong"));
        assertTrue(project.toPack().screens().contains("menus/options"));
    }

    @Test
    void foldersRenameMoveAndDeleteAsOneUndoStep() {
        Project project = project();
        String menus = project.createFolder("screens/", "menus");
        project.createScreenIn(menus, "settings");
        project.createFolder(menus, "deep");

        assertEquals("", project.renameFolder(menus, "windows"));
        assertTrue(project.has("screens/windows/settings.xaml"));
        assertTrue(project.hasFolder("screens/windows/deep/"), "nested empty folders move along");
        assertFalse(project.hasFolder(menus));
        project.undo();
        assertTrue(project.has("screens/menus/settings.xaml"));

        assertEquals("", project.move("screens/main.xaml", menus));
        assertTrue(project.has("screens/menus/main.xaml"));
        assertFalse(project.move("screens/menus/main.xaml", "components/").isEmpty(), "a screen stays a screen");
        assertFalse(project.move(menus, menus + "deep/").isEmpty(), "a folder cannot go into itself");
        assertFalse(project.renameFolder("screens/", "x").isEmpty(), "the kind folders stay");

        assertTrue(project.deleteFolder(menus));
        assertFalse(project.has("screens/menus/settings.xaml"));
        assertFalse(project.hasFolder("screens/menus/deep/"));
        project.undo();
        assertTrue(project.has("screens/menus/settings.xaml"));
        assertTrue(project.hasFolder("screens/menus/deep/"));
    }

    @Test
    void aUsedTextureDoesNotMove() {
        Project project = project();
        project.addResource("textures/icons/coin.png", new byte[]{1});
        project.session("screens/main.xaml").replaceText("<ImageView texture=\"icons/coin.png\"/>");
        project.createFolder("textures/", "other");
        String reason = project.move("textures/icons/coin.png", "textures/other/");
        assertTrue(reason.contains("screens/main.xaml"), reason);
        assertTrue(project.has("textures/icons/coin.png"));
    }

    @Test
    void foldersSurviveTheDiskAndThePack(@TempDir Path disk) throws IOException {
        Project project = project();
        String menus = project.createFolder("screens/", "menus");
        project.createFolder(menus, "empty");
        project.createScreenIn(menus, "settings");
        project.save(disk);
        assertTrue(Files.isDirectory(disk.resolve("screens/menus/empty")));

        Project again = Project.open(disk);
        assertTrue(again.hasFolder("screens/menus/empty/"));
        assertTrue(Project.of(project.toPack()).hasFolder("screens/menus/empty/"));

        assertEquals("", again.renameFolder("screens/menus/", "windows"));
        again.save(disk);
        assertFalse(Files.exists(disk.resolve("screens/menus")), "the old folder is gone from the disk");
        assertTrue(Files.isRegularFile(disk.resolve("screens/windows/settings.xaml")));
        assertTrue(Files.isDirectory(disk.resolve("screens/windows/empty")));
        assertEquals(List.of("screens/", "screens/windows/", "screens/windows/empty/"), Project.open(disk).folders());
    }
}

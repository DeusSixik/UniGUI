package dev.sixik.unigui.xaml;

import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/** Цвета папок: правка с отменой, перенос, копия, удаление и файл в папке проекта мимо пака. */
final class ProjectFolderColorsTest {
    @TempDir
    Path temp;

    private static Project project() {
        Project project = Project.create(new PackManifest("shop", "1.0", "Shop", ""));
        project.createScreen("main");
        return project;
    }

    @Test
    void aColorIsOneUndoableStep() {
        Project project = project();
        String cards = project.createFolder("components/", "cards");
        assertTrue(project.folderColor(List.of(cards, "components/"), "#e5534b"));
        assertEquals(Optional.of("#E5534B"), project.folderColor(cards));
        assertEquals(Optional.of("#E5534B"), project.folderColor("components/"), "kind folders can be colored too");
        assertFalse(project.folderColor(List.of(cards), "#E5534B"), "the same color changes nothing");
        assertTrue(project.undo());
        assertEquals(Optional.empty(), project.folderColor(cards));
        assertTrue(project.redo());
        assertTrue(project.folderColor(List.of(cards), null));
        assertEquals(Optional.empty(), project.folderColor(cards));
        assertThrows(IllegalArgumentException.class, () -> project.folderColor(List.of(cards), "red"));
    }

    @Test
    void theColorFollowsTheFolder() {
        Project project = project();
        String cards = project.createFolder("components/", "cards");
        String rare = project.createFolder(cards, "rare");
        project.createComponentIn(rare, "Gem");
        project.folderColor(List.of(cards), "#3FB950");
        project.folderColor(List.of(rare), "#A371F7");
        assertEquals("", project.renameFolder(cards, "decks"));
        assertEquals(Optional.of("#3FB950"), project.folderColor("components/decks/"));
        assertEquals(Optional.of("#A371F7"), project.folderColor("components/decks/rare/"));
        assertEquals(Optional.empty(), project.folderColor(cards));

        String other = project.createFolder("components/", "other");
        assertEquals("", project.move("components/decks/rare/", other));
        assertEquals(Optional.of("#A371F7"), project.folderColor("components/other/rare/"));

        List<String> copy = project.copy(List.of("components/decks/"), "components/").created();
        assertEquals(Optional.of("#3FB950"), project.folderColor(copy.get(0)), "a copy keeps the color");

        assertTrue(project.deleteFolder("components/decks/"));
        assertEquals(Optional.empty(), project.folderColor("components/decks/"));
    }

    @Test
    void colorsAreSavedBesideTheProjectButNotIntoThePack() throws IOException {
        Project project = project();
        String menus = project.createFolder("screens/", "menus");
        project.folderColor(List.of(menus), "#D29922");
        project.save(temp);
        assertTrue(Files.readString(temp.resolve(Project.FOLDER_COLORS)).contains("screens/menus/=#D29922"));
        assertFalse(project.toPack().names().contains(Project.FOLDER_COLORS), "the pack has no editor settings");

        Project reopened = Project.open(temp);
        assertEquals(Optional.of("#D29922"), reopened.folderColor(menus));
        assertFalse(reopened.has(Project.FOLDER_COLORS), "the color file is not a project file");

        reopened.folderColor(List.of(menus), null);
        reopened.save(temp);
        assertFalse(Files.exists(temp.resolve(Project.FOLDER_COLORS)), "no colors, no file");
    }
}

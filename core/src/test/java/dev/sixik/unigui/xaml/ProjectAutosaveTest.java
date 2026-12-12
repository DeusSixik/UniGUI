package dev.sixik.unigui.xaml;

import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;
import dev.sixik.unigui.xaml.project.ProjectAutosave;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectAutosaveTest {
    private static final String MAIN = "screens/main.xaml";
    private static final String EDITED = "<VBox id=\"edited\"/>";

    @TempDir
    Path temp;
    private Path folder;
    private Path backup;
    private Project project;
    private ProjectAutosave autosave;

    @BeforeEach
    void setUp() throws IOException {
        folder = temp.resolve("shop");
        backup = ProjectAutosave.fileFor(folder);
        Project created = Project.create(new PackManifest("shop", "1.0", "Shop", ""));
        created.createScreen("main");
        created.createScreen("second");
        created.save(folder);
        open();
    }

    private void open() throws IOException {
        project = Project.open(folder);
        autosave = new ProjectAutosave(project, folder);
    }

    private void wait(float seconds) {
        for (float t = 0.0f; t < seconds; t += 0.25f) autosave.tick(0.25f);
    }

    /** Ждёт фоновую запись, не вызывая новой: правок нет. */
    private void settled() {
        autosave.flush();
    }

    @Test
    void aPauseAfterAnEditWritesTheBackupAndLeavesTheProjectAlone() throws IOException {
        String before = Files.readString(folder.resolve(MAIN));
        project.session(MAIN).replaceText(EDITED);
        wait(1.0f);
        assertTrue(autosave.written().isEmpty(), "not while the author is still typing");
        wait(3.0f);
        settled();
        assertTrue(autosave.written().isPresent());
        assertTrue(Files.exists(backup));
        assertEquals(before, Files.readString(folder.resolve(MAIN)));
        assertTrue(project.unsaved(MAIN), "the document stays unsaved");
    }

    @Test
    void endlessTypingIsBackedUpToo() throws InterruptedException {
        for (int i = 0; i < 40; i++) {
            project.session(MAIN).replaceText("<VBox id=\"v" + i + "\"/>");
            wait(0.5f);
        }
        for (int i = 0; i < 200 && !Files.exists(backup); i++) Thread.sleep(25L); // запись идёт в фоне
        assertTrue(Files.exists(backup));
    }

    @Test
    void nothingIsWrittenWithoutEditsAndSavingRemovesTheBackup() throws IOException {
        wait(5.0f);
        settled();
        assertFalse(Files.exists(backup));

        project.session(MAIN).replaceText(EDITED);
        settled();
        assertTrue(Files.exists(backup));
        project.save(folder, MAIN);
        settled();
        assertFalse(Files.exists(backup));

        project.session(MAIN).replaceText("<HBox/>");
        settled();
        project.save(folder);
        settled();
        assertFalse(Files.exists(backup));
    }

    /** Структурная правка уже переносит тексты в память проекта: сохранение не меняет содержимого, но копия лишняя. */
    @Test
    void savingAStructuralEditRemovesTheBackup() throws IOException {
        project.createScreen("third");
        settled();
        assertTrue(Files.exists(backup));
        project.save(folder);
        settled();
        assertFalse(Files.exists(backup));
    }

    @Test
    void undoingEverythingRemovesTheBackup() {
        String before = project.text(MAIN).orElseThrow();
        project.session(MAIN).replaceText(EDITED);
        settled();
        project.session(MAIN).replaceText(before);
        settled();
        assertFalse(Files.exists(backup));
    }

    @Test
    void theNextSessionRestoresTextsNewAndDeletedFiles() throws IOException {
        project.session(MAIN).replaceText("<VBox><broken");
        project.createScreen("third");
        project.delete("screens/second.xaml");
        settled();

        open();
        assertEquals(List.of(MAIN, "screens/second.xaml", "screens/third.xaml"), autosave.recovery().orElseThrow().files());
        assertTrue(project.has("screens/second.xaml"), "nothing changes before the answer");
        autosave.restore();
        assertEquals("<VBox><broken", project.text(MAIN).orElseThrow(), "broken text is kept as typed");
        assertTrue(project.has("screens/third.xaml"));
        assertFalse(project.has("screens/second.xaml"));
        assertTrue(project.unsaved(MAIN));
        assertTrue(autosave.recovery().isEmpty());
        settled();
        assertTrue(Files.exists(backup), "still unsaved");

        project.undo();
        assertTrue(project.has("screens/second.xaml"), "restoring can be undone");
        autosave.restore();
        project.redo();
        project.save(folder);
        assertFalse(Files.exists(folder.resolve("screens/second.xaml")));
        settled();
        open();
        assertTrue(autosave.recovery().isEmpty());
    }

    @Test
    void anUnansweredQuestionKeepsTheOldBackup() throws IOException {
        project.session(MAIN).replaceText(EDITED);
        settled();
        byte[] before = Files.readAllBytes(backup);

        open();
        project.session(MAIN).replaceText("<HBox/>");
        wait(20.0f);
        settled();
        assertArrayEquals(before, Files.readAllBytes(backup));

        autosave.discard();
        settled();
        open();
        assertEquals("", autosave.failure());
        assertTrue(autosave.recovery().orElseThrow().files().contains(MAIN), "the new edit is backed up after the answer");
    }

    @Test
    void aBackupEqualToTheProjectIsForgotten() throws IOException {
        project.session(MAIN).replaceText(EDITED);
        settled();
        Project other = Project.open(folder);
        other.session(MAIN).replaceText(EDITED);
        other.save(folder);
        open();
        assertTrue(autosave.recovery().isEmpty());
        settled();
        assertFalse(Files.exists(backup));
    }

    @Test
    void aFailedWriteIsReported() throws IOException {
        Files.createDirectories(backup.resolve("occupied"));
        project.session(MAIN).replaceText(EDITED);
        settled();
        assertTrue(autosave.failure().startsWith("Autosave failed"), autosave.failure());
    }

    @Test
    void aLeftoverOfAnInterruptedWriteIsNotAFile() throws IOException {
        Files.writeString(folder.resolve(MAIN + ".unigui-tmp"), "<VB");
        open();
        assertEquals(2, project.entries().size());
        project.save(folder);
        try (Stream<Path> files = Files.walk(folder)) {
            assertEquals(0, files.filter(file -> file.toString().endsWith("tmp")).count(), "saving replaces it");
        }
    }
}

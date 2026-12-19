package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.xaml.pack.PackLibrary;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Библиотека редактора: создать, открыть, вернуться, убрать проект, добавить пример. */
final class ProjectBrowserTest {
    @TempDir
    Path config;

    private PackLibrary library;
    private EditorApp app;
    private final List<String> closed = new ArrayList<>();

    private static final ProjectBrowser.Example EXAMPLE = new ProjectBrowser.Example("sample", "Sample", "A screen",
            () -> {
                Project project = Project.create(new PackManifest("sample", "1.0", "Sample", ""));
                project.createScreen("main");
                return project;
            });

    @BeforeEach
    void setUp() {
        library = PackLibrary.open(config);
        app = new EditorApp(library, List.of(EXAMPLE), null, () -> closed.add("closed"));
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

    private void click(String id) {
        Widget widget = find(app.root(), id);
        assertNotNull(widget, id);
        ((Button) widget).click();
    }

    @Test
    void anExampleBecomesAProjectAndTheEditorGoesBackToTheLibrary() {
        app.showBrowser();
        assertNull(find(app.root(), "browser.open.sample"));
        click("browser.example.sample");
        assertEquals(List.of("sample"), library.projectNames());
        assertNotNull(app.editor(), "the example opens at once");

        assertTrue(app.editor().context().commands().run("file.projects", app.editor().context()));
        assertNotNull(app.browser());
        assertNotNull(find(app.root(), "browser.open.sample"));
        assertNull(find(app.root(), "browser.example.sample"), "an added example is not offered again");

        click("browser.open.sample");
        assertNotNull(app.editor());
        click("app.close");
        assertEquals(List.of("closed"), closed);
    }

    @Test
    void aNewProjectIsAskedForAndOpened() {
        app.showBrowser();
        click("browser.new");
        ((dev.sixik.unigui.editor.style.FlatField) find(app.root(), "pack.namespace")).text("my_shop");
        click("pack.accept");
        assertEquals(List.of("my_shop"), library.projectNames());
        assertNotNull(app.editor());
    }

    @Test
    void aProjectOpensByNameOrTheLibrarySaysItIsMissing() throws Exception {
        library.createProject(new PackManifest("shop", "1.0", "Shop", ""));
        assertTrue(app.open("shop"));
        assertNotNull(app.editor());
        assertFalse(app.open("nope"));
        assertNotNull(app.browser());
        assertTrue(app.browser().statusText().contains("nope"), app.browser().statusText());
    }

    @Test
    void removingAsksFirstAndKeepsTheFolderInTheTrash() throws Exception {
        library.createProject(new PackManifest("shop", "1.0", "Shop", ""));
        app.showBrowser();
        click("browser.remove.shop");
        assertEquals(List.of("shop"), library.projectNames(), "nothing happens before the answer");
        click("browser.confirm.accept");
        assertEquals(List.of(), library.projectNames());
        try (var trash = Files.list(config.resolve("trash"))) {
            Path moved = trash.findFirst().orElseThrow();
            assertTrue(moved.getFileName().toString().startsWith("shop-"));
            assertTrue(Files.isRegularFile(moved.resolve(PackManifest.FILE)));
        }
        assertNull(find(app.root(), "browser.open.shop"));
        assertTrue(((Label) find(app.root(), "browser.status")).text().startsWith("Removed shop"));
    }
}

package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.xaml.pack.AssetPack;
import dev.sixik.unigui.xaml.pack.AssetPackWriter;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Проект поверх пака мода: отметки файлов в Content Browser и «Reset to Default». */
final class ContentModDefaultsTest {
    private Project project;
    private DocumentEditor shell;

    @BeforeEach
    void setUp() {
        AssetPack modPack = AssetPack.read(new AssetPackWriter(new PackManifest("shop", "1.0", "Shop", ""))
                .add("screens/main.xaml", "<VBox><Label text=\"mod\"/></VBox>")
                .add("screens/list.xaml", "<VBox/>").toBytes());
        project = Project.of(modPack);
        project.defaults(modPack);
        project.createScreen("own");
        shell = UiEditor.project(project, null, null);
    }

    private ContentBrowser browser() {
        ContentBrowser browser = (ContentBrowser) shell.panel(UiEditor.CONTENT).orElseThrow();
        browser.show("screens/");
        return browser;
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

    private String mark(String path) {
        browser();
        Widget tile = find(EditorPanes.pane(shell, UiEditor.CONTENT).content(), "content.file." + path);
        assertNotNull(tile, path);
        return ((ContentTile) tile).markText();
    }

    private ContextMenus.Entry reset(String path) {
        return browser().menu(project.entries().stream().filter(entry -> entry.path().equals(path)).findFirst()
                .orElseThrow()).stream().filter(item -> "Reset to Default".equals(item.title())).findFirst().orElseThrow();
    }

    @Test
    void filesShowWhetherTheyComeFromTheModAndCanGoBack() {
        assertEquals("MOD", mark("screens/main.xaml"));
        assertEquals("", mark("screens/own.xaml"), "a file of the player has no mark");
        assertFalse(reset("screens/main.xaml").enabled(), "an unchanged file has nothing to reset");

        project.session("screens/main.xaml").replaceText("<VBox><Label text=\"player\"/></VBox>");
        assertEquals("EDITED", mark("screens/main.xaml"));
        ContextMenus.Entry reset = reset("screens/main.xaml");
        assertTrue(reset.enabled());
        reset.action().run();
        assertEquals("MOD", mark("screens/main.xaml"));
        assertTrue(project.text("screens/main.xaml").orElseThrow().contains("mod"));
    }

    @Test
    void aProjectWithoutAModHasNoMarksAndNoReset() {
        project.defaults(null);
        assertEquals("", mark("screens/main.xaml"));
        assertTrue(browser().menu(project.entries().get(0)).stream()
                .noneMatch(item -> "Reset to Default".equals(item.title())));
    }
}

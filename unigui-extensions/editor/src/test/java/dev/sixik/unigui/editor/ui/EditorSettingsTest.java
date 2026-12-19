package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.EditorDocument;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.interaction.Slider;
import dev.sixik.unigui.xaml.pack.PackLibrary;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.pack.UiSettings;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Вид редактора переживает закрытие окна: плитки, папки, вкладки, режим документа, раскладка. */
final class EditorSettingsTest {
    @TempDir
    Path config;

    private PackLibrary library;

    @BeforeEach
    void setUp() throws Exception {
        library = PackLibrary.open(config);
        Project project = library.createProject(new PackManifest("shop", "1.0", "Shop", ""));
        project.createScreen("cart");
        project.createComponent("Card");
        project.save(library.projects().resolve("shop"));
        EditorSettings.forget(library.settingsFile());
    }

    @AfterEach
    void tearDown() {
        EditorSettings.forget(library.settingsFile());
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

    /** Открывает проект, как команда; настройки читаются с диска заново. */
    private EditorApp open() {
        EditorSettings.forget(library.settingsFile());
        EditorApp app = new EditorApp(library, List.of(), null, () -> { });
        assertTrue(app.open("shop"));
        UiEditor.openFirst(app.editor());
        return app;
    }

    private static ContentBrowser content(EditorApp app) {
        return app.editor().context().require(ContentBrowser.class);
    }

    private static String openPath(EditorApp app) {
        return app.editor().context().document().map(document -> ((ProjectDocument) document).path()).orElse("");
    }

    private static List<String> tabs(EditorApp app) {
        return app.editor().context().documents().open().stream().map(document -> ((ProjectDocument) document).path())
                .toList();
    }

    private void close(EditorApp app) {
        ((dev.sixik.unigui.widgets.interaction.Button) find(app.root(), "app.close")).click();
    }

    @Test
    void theBrowserTabsAndModeComeBack() {
        EditorApp first = open();
        ((Slider) find(first.root(), "content.size")).value(0.8f);
        content(first).show("components/");
        content(first).open("components/card.xaml");
        content(first).open("screens/cart.xaml");
        first.editor().context().require(DocumentModes.class).show(DocumentModes.Mode.GRAPH);
        close(first);

        UiSettings disk = UiSettings.load(library.settingsFile());
        assertEquals("components/", disk.get("editor.content.folder.shop", ""));
        assertTrue(disk.get("editor.layout.Graph", "").startsWith("DLS1|"), disk.all().toString());
        assertTrue(disk.get("editor.view.shop:screens/cart.xaml", "").contains("mode=GRAPH"), disk.all().toString());

        EditorApp second = open();
        assertEquals(0.8f, ((Slider) find(second.root(), "content.size")).value(), 0.001f);
        assertEquals("components/", content(second).shownFolder());
        assertTrue(tabs(second).containsAll(List.of("components/card.xaml", "screens/cart.xaml")), tabs(second).toString());
        assertEquals("screens/cart.xaml", openPath(second), "the active tab is the same");
        assertEquals(DocumentModes.Mode.GRAPH, second.editor().context().require(DocumentModes.class).current());
    }

    @Test
    void changesAreWrittenAfterAShortDelayWithoutClosing() throws Exception {
        EditorApp app = open();
        EditorSettings settings = app.editor().context().require(EditorSettings.class);
        ((Slider) find(app.root(), "content.size")).value(0.1f);
        assertTrue(settings.unsaved());
        for (int i = 0; i < 100 && settings.unsaved(); i++) Thread.sleep(50);
        assertFalse(settings.unsaved());
        assertEquals("0.1", UiSettings.load(library.settingsFile()).get("editor.content.size", ""));
    }

    @Test
    void aBrokenFileOrStaleValuesDoNotStopTheEditor() throws Exception {
        Files.writeString(library.settingsFile(), "<Settings><Setting Key=");
        EditorApp app = open();
        assertNotNull(app.editor());
        close(app);

        UiSettings stale = UiSettings.load(library.settingsFile());
        stale.set("editor.tabs.shop", "screens/gone.xaml|screens/cart.xaml");
        stale.set("editor.content.folder.shop", "nowhere/");
        stale.set("editor.layout.Designer", "DLS1|garbage");
        stale.set("editor.view.shop:screens/cart.xaml", "mode=NOPE|zoom=x|cam.=1,2");
        stale.save();
        EditorApp again = open();
        assertEquals(List.of("screens/cart.xaml"), tabs(again), "a file that is gone is skipped");
        assertNotEquals("nowhere/", content(again).shownFolder());
    }

    @Test
    void viewsOfClosedDocumentsAreForgotten() {
        EditorApp app = open();
        content(app).open("components/card.xaml");
        EditorDocument card = app.editor().context().document().orElseThrow();
        content(app).open("screens/cart.xaml");
        app.editor().context().documents().close(card);
        close(app);
        var keys = UiSettings.load(library.settingsFile()).all().keySet();
        assertTrue(keys.contains("editor.view.shop:screens/cart.xaml"), keys.toString());
        assertFalse(keys.contains("editor.view.shop:components/card.xaml"), keys.toString());
    }
}

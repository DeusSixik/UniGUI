package dev.sixik.unigui.demo;

import dev.sixik.unigui.api.render.UiRenderPolicy;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.demo.ui.editor.UiEditorScreen;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.docking.DockingRoot;
import dev.sixik.unigui.widgets.interaction.Slider;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.component.Args;
import dev.sixik.unigui.xaml.component.ComponentHost;
import dev.sixik.unigui.xaml.load.DocumentValidator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiEditorScreenTest {
    /** Папка настроек: тесты не должны ни читать, ни писать настоящую. */
    @org.junit.jupiter.api.io.TempDir
    java.nio.file.Path config;

    @Test
    void theSampleDocumentIsValidAndLoadsStrictly() {
        DocumentValidator.Result result = new DocumentValidator(Xaml.defaultSchema()).validate(UiEditorScreen.SAMPLE);
        assertTrue(result.valid(), result.diagnostics().toString());
        assertNotNull(Xaml.load(UiEditorScreen.SAMPLE));
    }

    @Test
    void theScreenShowsThePreviewOfTheSampleInsideTheDock() {
        var screen = UiEditorScreen.createScreen();
        assertEquals(UiRenderPolicy.Mode.ON_DIRTY, screen.renderPolicy().mode());
        Widget root = screen.root();
        DockingRoot dock = find(root, DockingRoot.class);
        assertNotNull(dock, "the editor window has a dock area");
        assertNotNull(dock.findPane("viewport"));
        Widget preview = dock.findPane("viewport").content();
        applyAll(preview);
        assertTrue(contains(preview, Slider.class), "the live preview contains the sample slider");
    }

    @Test
    void theComponentSampleIsValidAndItsGraphRunsInThePreview() {
        DocumentValidator.Result result = new DocumentValidator(Xaml.defaultSchema())
                .validate(UiEditorScreen.COMPONENT_SAMPLE);
        assertTrue(result.valid(), result.diagnostics().toString());

        Widget root = UiEditorScreen.createComponentScreen().root();
        DockingRoot dock = find(root, DockingRoot.class);
        Widget preview = dock.findPane("viewport").content();
        applyAll(preview);
        ComponentHost host = find(preview, ComponentHost.class);
        assertNotNull(host, "the live preview contains the component instance");
        assertEquals("Iron Sword", host.instance().get("Title"));

        host.instance().send("Refresh", Args.empty());
        host.instance().flush();
        assertEquals("Refreshed", host.instance().get("Title"), "the graph reacts to the incoming event");
    }

    @Test
    void theProjectDemoIsCleanAndOpensItsFirstDocument() {
        dev.sixik.unigui.xaml.project.Project project = UiEditorScreen.sampleProject();
        assertEquals(java.util.List.of(), project.check());
        assertEquals(8, project.entries().size());

        Widget root = UiEditorScreen.createProjectScreen(config).root();
        DockingRoot dock = find(root, DockingRoot.class);
        assertNotNull(dock.findPane("content"), "the project's files are visible");
        assertNotNull(dock.findPane("viewport"), "a document is open in Designer");
    }

    private static String shown(Widget root, String folder) {
        ((dev.sixik.unigui.widgets.interaction.Button) byId(root, "content.folder." + folder)).click();
        return ((dev.sixik.unigui.widgets.display.Label) byId(root, "content.count")).text();
    }

    private static Widget byId(Widget widget, String id) {
        if (id.equals(widget.id())) return widget;
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        for (Widget child : widget.children()) {
            Widget found = byId(child, id);
            if (found != null) return found;
        }
        return null;
    }

    /** Сохранённый проект открывается с диска, а не собирается из примера заново. */
    @Test
    void theProjectDemoOpensWhatWasSaved() throws java.io.IOException {
        var folder = config.resolve("projects/demo");
        var project = UiEditorScreen.sampleProject();
        project.createScreen("mine");
        project.save(folder);
        Widget root = UiEditorScreen.createProjectScreen(config).root();
        assertEquals("4 items", shown(root, "screens/"));

        // Пример — обычный проект библиотеки: удалённый файл не возвращается сам.
        java.nio.file.Files.delete(folder.resolve("structs/item.xaml"));
        root = UiEditorScreen.createProjectScreen(config).root();
        assertEquals("1 item", shown(root, "structs/"));
        root.dispose();
        assertTrue(java.nio.file.Files.notExists(config.resolve("projects/demo.autosave.zip")), "opening is not an edit");
    }

    /** Окно проявляется при открытии, уходит по Close, а кнопка отвечает на наведение. */
    @Test
    void theWindowPlaysItsAnimations() {
        var project = UiEditorScreen.sampleProject();
        var preview = new dev.sixik.unigui.xaml.preview.ComponentPreview(project.schema(), null);
        var shown = preview.show(project.session("screens/window.xaml").document());
        assertTrue(shown.shown(), shown.message());
        Widget screen = preview.host().orElseThrow();
        var window = (dev.sixik.unigui.impl.widget.WidgetBase) Xaml.find(screen, "window").orElseThrow();
        var open = (dev.sixik.unigui.impl.widget.WidgetBase) Xaml.find(screen, "open").orElseThrow();
        assertEquals(0.0f, window.opacity());
        preview.advance(0.6f);
        assertEquals(1.0f, window.opacity());
        assertEquals(1.0f, window.transform().scale().x(), 0.001f);
        open.handle(new dev.sixik.unigui.api.event.PointerEnteredEvent(open, 0, 0, 0, 0, 0));
        preview.advance(0.2f);
        assertEquals(1.08f, open.transform().scale().x(), 0.001f);
        ((dev.sixik.unigui.widgets.interaction.Button) Xaml.find(screen, "close").orElseThrow()).click();
        preview.advance(0.6f);
        assertEquals(0.0f, window.opacity(), 0.001f);
        assertEquals("Opened again", label(screen, "title"));
        preview.close();
    }

    /** Те же кнопки, что нажимает игрок: покупка меняет баланс, дорогое выключается, поиск сужает список. */
    @Test
    void theShopSellsUntilTheMoneyRunsOut() {
        var project = UiEditorScreen.sampleProject();
        var preview = new dev.sixik.unigui.xaml.preview.ComponentPreview(project.schema(), null);
        var shown = preview.show(project.session("screens/shop.xaml").document());
        assertTrue(shown.shown(), shown.message());
        Widget shop = preview.host().orElseThrow();
        assertEquals("100 coins", label(shop, "balance"));
        assertEquals(java.util.List.of("Iron Sword 60 coins on", "Wooden Sword 15 coins on", "Shield 45 coins on"), cards(shop));
        buy(shop, 0);
        preview.advance(0.05f);
        assertEquals("40 coins", label(shop, "balance"));
        assertEquals(java.util.List.of("Iron Sword 60 coins off", "Wooden Sword 15 coins on", "Shield 45 coins off"), cards(shop));
        ((dev.sixik.unigui.widgets.interaction.TextField) Xaml.find(shop, "search").orElseThrow()).text("WOOD");
        preview.advance(0.05f);
        assertEquals(java.util.List.of("Wooden Sword 15 coins on"), cards(shop));
        buy(shop, 0);
        preview.advance(0.05f);
        buy(shop, 0);
        preview.advance(0.05f);
        assertEquals("10 coins", label(shop, "balance"));
        assertEquals(java.util.List.of("Wooden Sword 15 coins off"), cards(shop));
        preview.close();
    }

    private static void buy(Widget shop, int index) {
        ChildContainer cards = (ChildContainer) Xaml.find(shop, "cards").orElseThrow();
        assertTrue(Xaml.find(cards.children().get(index), "buy").orElseThrow().enabled(), "the button can be pressed");
        ((dev.sixik.unigui.widgets.interaction.Button) Xaml.find(cards.children().get(index), "buy").orElseThrow()).click();
    }

    private static String label(Widget root, String id) {
        return ((dev.sixik.unigui.widgets.display.Label) Xaml.find(root, id).orElseThrow()).text();
    }

    private static java.util.List<String> cards(Widget shop) {
        ChildContainer cards = (ChildContainer) Xaml.find(shop, "cards").orElseThrow();
        cards.applyQueuedMutations();
        return cards.children().stream().map(card -> label(card, "title") + " " + label(card, "price")
                + (Xaml.find(card, "buy").orElseThrow().enabled() ? " on" : " off")).toList();
    }

    private static void applyAll(Widget widget) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        for (Widget child : widget.children()) applyAll(child);
    }

    private static boolean contains(Widget widget, Class<?> type) {
        if (type.isInstance(widget)) return true;
        for (Widget child : widget.children()) if (contains(child, type)) return true;
        return false;
    }

    private static <T extends Widget> T find(Widget widget, Class<T> type) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        if (type.isInstance(widget)) return type.cast(widget);
        for (Widget child : widget.children()) {
            T found = find(child, type);
            if (found != null) return found;
        }
        return null;
    }
}

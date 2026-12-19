package dev.sixik.unigui.demo;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.screen.UniScreen;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.demo.ui.DemoScaffold;
import dev.sixik.unigui.demo.ui.DockingWindowsDemoScreen;
import dev.sixik.unigui.demo.ui.DominionScreen;
import dev.sixik.unigui.demo.ui.PlugSocketMinigameScreen;
import dev.sixik.unigui.demo.ui.PostProcessingLayerTestScreen;
import dev.sixik.unigui.demo.ui.RetroTerminalScreen;
import dev.sixik.unigui.demo.ui.RibbonRoadsDemoScreen;
import dev.sixik.unigui.demo.ui.TutorialScreen;
import dev.sixik.unigui.demo.ui.WrenchNutMinigameScreen;
import dev.sixik.unigui.demo.ui.ForkInSocketMinigameScreen;
import dev.sixik.unigui.demo.ui.SpannerRhythmMinigameScreen;
import dev.sixik.unigui.demo.ui.SyncBatteryMinigameScreen;
import dev.sixik.unigui.demo.ui.WireConnectionMinigameScreen;
import dev.sixik.unigui.demo.ui.unity.UnityInspectorScreen;
import dev.sixik.unigui.demo.ui.terrain.TerrainEditorScreen;
import dev.sixik.unigui.demo.ui_tests.TestWidgetsScreen;
import dev.sixik.unigui.demo.basic.main_demo.UniGuiDemo;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.docking.DockingRoot;
import dev.sixik.unigui.widgets.feedback.WindowWidget;
import dev.sixik.unigui.widgets.interaction.Button;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortableDemoScreensTest {
    @Test
    void dockingLabelsFitTheirPanelsAtDoubleGuiScale() {
        Widget root = DockingWindowsDemoScreen.createScreen().root();
        try {
            root.measure(new LayoutContext(640, 400));
            root.arrange(new MutableRect(0, 0, 640, 400));
            var labels = find(root, Label.class).toList();
            assertTrue(labels.size() >= 6, "Expected three pane labels and three sidebar labels");
            labels.forEach(LabelAssertions::assertFits);
        } finally {
            root.dispose();
        }
    }

    @Test
    void spawnedWindowsStayOverTheDockingWorkspace() {
        Widget root = DockingWindowsDemoScreen.createScreen().root();
        try {
            var context = new LayoutContext(640, 400);
            var bounds = new MutableRect(0, 0, 640, 400);
            root.measure(context);
            root.arrange(bounds);
            var spawn = find(root, Button.class).filter(button -> button.text().equals("Spawn window"))
                    .findFirst().orElseThrow();
            var dock = find(root, DockingRoot.class).findFirst().orElseThrow();
            for (int i = 1; i <= 3; i++) {
                spawn.click();
                root.measure(context);
                root.arrange(bounds);
                var windows = find(root, WindowWidget.class).toList();
                assertEquals(i, windows.size());
                var area = dock.layoutBounds();
                var window = windows.get(i - 1).layoutBounds();
                assertTrue(window.width() > 0 && window.height() > 0);
                assertTrue(window.x() >= area.x() && window.right() <= area.right());
                assertTrue(window.y() >= area.y() && window.bottom() <= area.bottom());
            }
        } finally {
            root.dispose();
        }
    }

    private static <T extends Widget> Stream<T> find(Widget root, Class<T> type) {
        return Stream.concat(Stream.of(root).filter(type::isInstance).map(type::cast),
                root.children().stream().flatMap(child -> find(child, type)));
    }

    @Test
    void demoRuntimeClasspath_withoutMinecraft_keepsMinecraftClassesAbsent() {
        assertThrows(ClassNotFoundException.class,
                () -> Class.forName("net.minecraft.client.Minecraft"));
    }

    @Test
    void demoResources_textureFontAndShaders_areAvailableOnClasspath() {
        ClassLoader classLoader = PortableDemoScreensTest.class.getClassLoader();

        assertNotNull(classLoader.getResource("assets/unigui_testmod/textures/gui/cables/cable_blue.png"));
        assertNotNull(classLoader.getResource("assets/fonts/Neue Haas Grotesk Display Pro 55 Roman.otf"));
        assertNotNull(classLoader.getResource("assets/unigui_testmod/shaders/retro_terminal.fsh"));
    }

    @Test
    void screenFactories_withoutInstalledBackend_createCompleteDescriptions() {
        List<Supplier<UniScreen>> factories = List.of(
                TestWidgetsScreen::createScreen,
                DockingWindowsDemoScreen::createScreen,
                DominionScreen::createScreen,
                PlugSocketMinigameScreen::createScreen,
                PostProcessingLayerTestScreen::createScreen,
                RetroTerminalScreen::createScreen,
                RibbonRoadsDemoScreen::createScreen,
                TutorialScreen::createScreen,
                WrenchNutMinigameScreen::createScreen,
                ForkInSocketMinigameScreen::createScreen,
                SpannerRhythmMinigameScreen::createScreen,
                SyncBatteryMinigameScreen::createScreen,
                WireConnectionMinigameScreen::createScreen,
                UnityInspectorScreen::createScreen,
                TerrainEditorScreen::createScreen,
                UniGuiDemo::createScreen);

        for (Supplier<UniScreen> factory : factories) {
            UniScreen screen = factory.get();
            assertNotNull(screen);
            assertNotNull(screen.root());
            assertNotNull(screen.context());
        }
    }

    @Test
    void demoScaffold_builder_createsScreenWithoutOpeningPlatformWindow() {
        UniScreen screen = DemoScaffold.create(
                "Portable Demo",
                "PANEL",
                "Hint",
                shell -> shell.content(new Box()));

        assertNotNull(screen.root());
        assertNotNull(screen.context());
    }
}

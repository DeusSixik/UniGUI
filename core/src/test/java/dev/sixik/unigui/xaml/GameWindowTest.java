package dev.sixik.unigui.xaml;

import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.preview.ComponentPreview;
import dev.sixik.unigui.xaml.preview.GameWindow;
import dev.sixik.unigui.xaml.preview.Preview;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class GameWindowTest {
    private static GameWindow.Size size(String screen, int guiScale) {
        try (Preview preview = new Preview(Xaml.defaultSchema(), LoadOptions.DEFAULT)) {
            assertTrue(preview.show(XamlFormat.INSTANCE.read(screen)).shown(), preview.error());
            return new GameWindow(1920, 1080, guiScale).size(preview.screen().orElseThrow());
        }
    }

    @Test
    void autoIsTheLargestScaleThatLeavesEnoughRoom() {
        assertEquals(1, new GameWindow(640, 360, GameWindow.AUTO).effectiveScale());
        assertEquals(2, new GameWindow(854, 480, GameWindow.AUTO).effectiveScale());
        assertEquals(3, new GameWindow(1280, 720, GameWindow.AUTO).effectiveScale());
        assertEquals(4, new GameWindow(1920, 1080, GameWindow.AUTO).effectiveScale());
        assertEquals(6, new GameWindow(2560, 1440, GameWindow.AUTO).effectiveScale());
    }

    @Test
    void aScaleThatDoesNotFitIsReduced() {
        assertEquals(2, new GameWindow(1920, 1080, 2).effectiveScale());
        assertEquals(4, new GameWindow(1920, 1080, 6).effectiveScale());
        assertEquals(1, new GameWindow(200, 100, 3).effectiveScale());
    }

    @Test
    void theInterfaceGetsTheWindowDividedByTheScaleRoundedUp() {
        assertEquals(new GameWindow.Size(480, 270), new GameWindow(1920, 1080, 4).size(null));
        assertEquals(new GameWindow.Size(427, 240), new GameWindow(854, 480, 2).size(null));
        assertEquals(new GameWindow.Size(427, 240), new GameWindow(1280, 720, 3).size(null));
    }

    @Test
    void theScreenMayHaveItsOwnScale() {
        assertEquals(new GameWindow.Size(480, 270), size("<VBox/>", 4));
        assertEquals(new GameWindow.Size(240, 135), size("<Screen uiScale=\"2\"><VBox/></Screen>", 4));
        assertEquals(new GameWindow.Size(960, 540), size("<Screen uiScale=\"2\" scaleWithMinecraftGui=\"false\"><VBox/></Screen>", 4));
        assertEquals(new GameWindow.Size(960, 540), size("<Screen uiScale=\"2\" scaleWithMinecraftGui=\"false\"><VBox/></Screen>", 1),
                "it does not depend on GUI Scale");
        assertEquals(new GameWindow.Size(960, 540), size(
                "<Screen scaleProvider=\"unity\" referenceResolution=\"960x540\" independentScale=\"true\"><VBox/></Screen>", 3));
    }

    @Test
    void simulatedUiScaleReplacesOnlyTheDocumentScale() {
        var window = new GameWindow(1920, 1080, 3);
        try (Preview preview = new Preview(Xaml.defaultSchema(), LoadOptions.DEFAULT)) {
            assertTrue(preview.show(XamlFormat.INSTANCE.read(
                    "<Screen uiScale='2' independentScale='true'><VBox/></Screen>")).shown());
            var screen = preview.screen().orElseThrow();
            assertEquals(new GameWindow.Size(1280, 720), window.size(screen, 1.5f));
            assertEquals(new GameWindow.Size(960, 540), window.size(screen));
            assertEquals(new GameWindow.Size(512, 288), window.size(null, 1.25f));
        }
    }

    @Test
    void aWidgetWithAGraphKeepsTheScaleOfItsScreen() {
        try (ComponentPreview preview = new ComponentPreview(Xaml.defaultSchema(), LoadOptions.DEFAULT)) {
            assertTrue(preview.show(XamlFormat.INSTANCE.read("<Component x:Name=\"Shop\" xmlns:x=\"https://unigui.dev/xaml\">"
                    + "<Screen uiScale=\"2\"><VBox/></Screen></Component>")).shown(), preview.error());
            assertEquals(new GameWindow.Size(240, 135), new GameWindow(1920, 1080, 4).size(preview.screen().orElseThrow()));
        }
    }
}

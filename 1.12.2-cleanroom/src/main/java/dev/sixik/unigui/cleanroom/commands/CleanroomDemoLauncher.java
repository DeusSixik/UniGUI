package dev.sixik.unigui.cleanroom.commands;

import dev.sixik.unigui.api.scene.BlockNode;
import dev.sixik.unigui.backend.shared.LegacySceneDemo;
import dev.sixik.unigui.demo.ui.*;
import dev.sixik.unigui.demo.ui.unity.UnityInspectorScreen;
import dev.sixik.unigui.demo.ui_tests.TestWidgetsScreen;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.Locale;

/**
 * Opens the version-neutral demo screens on the Cleanroom client thread.
 */
public final class CleanroomDemoLauncher {
    private static final List<String> NAMES = List.of(
            "widgets", "docking", "dominion", "retro", "ribbon", "tutorial", "unity", "overlay",
            "plug", "wrench", "wire", "sync", "spanner", "fork", "postprocess", "culling", "scaling",
            "scene", "furnace");

    private CleanroomDemoLauncher() {
    }

    public static List<String> names() {
        return NAMES;
    }

    public static boolean supported(String name) {
        return name != null && NAMES.contains(name.toLowerCase(Locale.ROOT));
    }

    public static boolean open(String name) {
        if (!supported(name)) return false;
        String normalized = name.toLowerCase(Locale.ROOT);
        Minecraft.getMinecraft().addScheduledTask(() -> openClient(normalized));
        return true;
    }

    private static void openClient(String name) {
        switch (name) {
            case "widgets" -> TestWidgetsScreen.openGui();
            case "docking" -> DockingWindowsDemoScreen.open();
            case "dominion" -> DominionScreen.openGui();
            case "retro" -> RetroTerminalScreen.open();
            case "ribbon" -> RibbonRoadsDemoScreen.open();
            case "tutorial" -> TutorialScreen.open();
            case "unity" -> UnityInspectorScreen.open();
            case "overlay" -> OverlayRenderDemo.register();
            case "plug" -> PlugSocketMinigameScreen.open();
            case "wrench" -> WrenchNutMinigameScreen.open();
            case "wire" -> WireConnectionMinigameScreen.open();
            case "sync" -> SyncBatteryMinigameScreen.open();
            case "spanner" -> SpannerRhythmMinigameScreen.open();
            case "fork" -> ForkInSocketMinigameScreen.open();
            case "postprocess" -> PostProcessingLayerTestScreen.open();
            case "culling" -> MarkerCullingDemoScreen.open();
            case "scaling" -> MarkerScalingDemoScreen.open();
            case "scene" -> LegacySceneDemo.open(() -> new BlockNode("minecraft:furnace[facing=south]"));
            case "furnace" -> CleanroomFurnaceDemo.open();
            default -> throw new IllegalArgumentException("Unknown UniGUI demo: " + name);
        }
    }

}

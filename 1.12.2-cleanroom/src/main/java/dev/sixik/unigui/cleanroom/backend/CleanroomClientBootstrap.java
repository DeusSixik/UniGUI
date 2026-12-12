package dev.sixik.unigui.cleanroom.backend;

import dev.sixik.unigui.api.backend.UniGuiRuntime;
import dev.sixik.unigui.api.scene.ScenePlatform;
import dev.sixik.unigui.cleanroom.commands.CommandUniGUI;
import dev.sixik.unigui.cleanroom.demo.CleanroomMinecraftDemoHost;
import dev.sixik.unigui.demo.ui.DemoAssets;
import dev.sixik.unigui.xaml.edit.GameAssets;
import dev.sixik.unigui.demo.ui.minecraft.DemoMinecraft;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Installs the Minecraft 1.12.2 client runtime bridge.
 */
@SideOnly(Side.CLIENT)
public final class CleanroomClientBootstrap {
    private static volatile CleanroomUiRuntimeBackend backend;

    private CleanroomClientBootstrap() {
    }

    public static void install() {
        CleanroomUiRuntimeBackend current = backend;
        if (current != null) return;
        current = new CleanroomUiRuntimeBackend();
        backend = current;
        // Fonts.defaultFace() stays the system face (DefaultFontRegistry.registerSystem), as in the modern backend.
        // The vanilla font is opt-in: MinecraftFonts.defaultFace() / MinecraftFonts.useVanillaAsDefault().
        // Screens without an explicit default font still fall back to the vanilla face.
        DemoAssets.provider(CleanroomDemoAssets::load);
        DemoMinecraft.host(new CleanroomMinecraftDemoHost());
        GameAssets.install(new CleanroomGameAssets()); // Game Assets section and asset fields of the UI editor
        UniGuiRuntime.install(current);
        dev.sixik.unigui.xaml.pack.UiPacks.useDefaultLibrary(); // packs from config/unigui/packs, the editor exports there
        java.util.List<java.nio.file.Path> modRoots = new java.util.ArrayList<>(); // packs from the uipacks/ folder of every mod
        for (net.minecraftforge.fml.common.ModContainer mod : net.minecraftforge.fml.common.Loader.instance().getModList()) {
            if (mod.getSource() != null) modRoots.add(mod.getSource().toPath());
        }
        dev.sixik.unigui.xaml.pack.UiPacks.useModPacks(modRoots);
        ScenePlatform.install(CleanroomScene.PLATFORM);
        MinecraftForge.EVENT_BUS.register(new CleanroomClientEvents());
        ClientCommandHandler.instance.registerCommand(new CommandUniGUI());
    }

    public static CleanroomUiRuntimeBackend backend() {
        CleanroomUiRuntimeBackend current = backend;
        if (current == null) throw new IllegalStateException("Cleanroom client backend is not installed");
        return current;
    }
}

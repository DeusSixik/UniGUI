package dev.sixik.unigui.neoforge;

import dev.sixik.unigui.api.backend.UniGuiRuntime;
import dev.sixik.unigui.backend.minecraft_impl.MinecraftUiRuntimeBackend;
import dev.sixik.unigui.backend.minecraft_impl.custom_renders.MinecraftRendererPlatformHook;
import dev.sixik.unigui.neoforge.custom_renders.NeoForgeMinecraftRendererPlatformHook;

public final class UniGuiNeoForgeClient {
    private UniGuiNeoForgeClient() {
    }

    public static void init() {
        UniGuiRuntime.install(new MinecraftUiRuntimeBackend());
        MinecraftRendererPlatformHook.set(new NeoForgeMinecraftRendererPlatformHook());
        // Паки из папок uipacks/ всех модов (рядом с assets/).
        java.util.List<java.nio.file.Path> roots = new java.util.ArrayList<>();
        net.neoforged.fml.ModList.get().forEachModFile(file -> roots.add(file.getFilePath()));
        dev.sixik.unigui.xaml.pack.UiPacks.useModPacks(roots);
    }
}

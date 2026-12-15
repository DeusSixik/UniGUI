package dev.sixik.unigui.fabric.client;

import dev.sixik.unigui.api.backend.UniGuiRuntime;
import dev.sixik.unigui.backend.minecraft_impl.MinecraftUiRuntimeBackend;
import net.fabricmc.api.ClientModInitializer;

public final class UniGuiFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        UniGuiRuntime.install(new MinecraftUiRuntimeBackend());
        // Паки из папок uipacks/ всех модов (рядом с assets/).
        java.util.List<java.nio.file.Path> roots = new java.util.ArrayList<>();
        for (net.fabricmc.loader.api.ModContainer mod : net.fabricmc.loader.api.FabricLoader.getInstance().getAllMods()) {
            roots.addAll(mod.getRootPaths());
        }
        dev.sixik.unigui.xaml.pack.UiPacks.useModPacks(roots);
    }
}

package dev.sixik.unigui.xaml;

import dev.sixik.unigui.api.render.SimpleTextureHandle;
import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.widgets.display.ImageView;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.xaml.component.Components;
import dev.sixik.unigui.xaml.format.Baml;
import dev.sixik.unigui.xaml.load.LoadedScreen;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.pack.AssetPack;
import dev.sixik.unigui.xaml.pack.AssetPackWriter;
import dev.sixik.unigui.xaml.pack.PackInstallation;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.pack.UiPacks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Паки с пространствами имён: вложенные папки, ссылки между паками, BAML, открытие экранов по имени. */
final class PackNamespacesTest {
    private final List<PackInstallation> installations = new ArrayList<>();
    private final List<String> decoded = new ArrayList<>();

    @BeforeEach
    void decoder() {
        UiPacks.textureDecoder((id, data, width, height, options) -> {
            decoded.add(id);
            return new SimpleTextureHandle(id, width, height, null, options);
        });
    }

    @AfterEach
    void cleanUp() {
        for (int i = installations.size() - 1; i >= 0; i--) installations.get(i).close();
        UiPacks.textureDecoder(null);
    }

    private PackInstallation install(byte[] archive) {
        PackInstallation installation = AssetPack.read(archive).install();
        installations.add(installation);
        return installation;
    }

    /** Общий пак: компонент и иконка, которыми пользуются другие. */
    private static byte[] common() {
        return new AssetPackWriter(new PackManifest("ui_common", "1.0", "Common", ""))
                .add("components/cards/badge.xaml", """
                        <Component x:Name="NsBadge" xmlns:x="https://unigui.dev/xaml">
                          <Component.Contract><Param Name="Caption" Type="string" Default="-"/></Component.Contract>
                          <Label id="caption" text="{Param Caption}"/>
                        </Component>""")
                .add("textures/icons/coin.png", new byte[]{1})
                .toBytes();
    }

    /** Пак магазина: экран во вложенной папке берёт компонент и иконку общего пака. */
    private static byte[] shop() {
        return new AssetPackWriter(new PackManifest("shop", "2.0", "Shop", ""))
                .addFolder("screens/empty/")
                .add("screens/menus/main.xaml", """
                        <VBox>
                          <NsBadge id="badge" Caption="Sale"/>
                          <ImageView id="own" texture="icons/sword.png"/>
                          <ImageView id="other" texture="ui_common:icons/coin.png"/>
                          <ImageView id="game" texture="minecraft:textures/item/apple.png"/>
                        </VBox>""")
                .add("textures/icons/sword.png", new byte[]{2})
                .toBytes();
    }

    @Test
    void screensOpenByNamespaceAndUseOtherPacks() {
        install(common());
        install(shop());
        assertEquals(List.of("ui_common", "shop"), UiPacks.namespaces());
        assertEquals(List.of("shop:menus/main"), UiPacks.screens());
        assertTrue(UiPacks.hasScreen("shop:menus/main"));
        assertFalse(UiPacks.hasScreen("shop:main"));
        assertTrue(Components.find("ui_common/cards/badge").isPresent(), "nested components keep their folder in the id");

        try (LoadedScreen<?> screen = UiPacks.load("shop:menus/main")) {
            assertEquals("Sale", Xaml.get(screen.root(), "caption", Label.class).text());
            assertEquals("shop:icons/sword.png", texture(screen, "own").id());
            assertEquals("ui_common:icons/coin.png", texture(screen, "other").id());
            assertEquals("minecraft:textures/item/apple.png", texture(screen, "game").id(), "unknown namespaces are game assets");
        }
        assertEquals(List.of("shop:icons/sword.png", "ui_common:icons/coin.png"), decoded);
        assertTrue(AssetPack.read(shop()).folders().contains("screens/empty/"), "empty folders stay in the archive");
    }

    private static TextureHandle texture(LoadedScreen<?> screen, String id) {
        return Xaml.get(screen.root(), id, ImageView.class).texture();
    }

    @Test
    void badIdsExplainThemselves() {
        install(shop());
        assertTrue(assertThrows(XamlLoadException.class, () -> UiPacks.load("main")).getMessage()
                .contains("namespace:name"));
        assertTrue(assertThrows(XamlLoadException.class, () -> UiPacks.load("nope:main")).getMessage()
                .contains("[shop]"));
        assertTrue(assertThrows(XamlLoadException.class, () -> UiPacks.load("shop:nope")).getMessage()
                .contains("menus/main"));
    }

    @Test
    void theLastInstalledPackOfANamespaceWinsUntilItIsRemoved() {
        PackInstallation first = install(new AssetPackWriter(new PackManifest("dup", "1", "", ""))
                .add("screens/main.xaml", "<Label id=\"v\" text=\"one\"/>").toBytes());
        PackInstallation second = install(new AssetPackWriter(new PackManifest("dup", "2", "", ""))
                .add("screens/main.xaml", "<Label id=\"v\" text=\"two\"/>").toBytes());
        assertEquals("two", ((Label) UiPacks.load("dup:main").root()).text());
        second.close();
        assertEquals("one", ((Label) UiPacks.load("dup:main").root()).text());
        first.close();
        assertTrue(UiPacks.pack("dup").isEmpty());
    }

    @Test
    void theLibraryFolderIsInstalledAndReloaded(@org.junit.jupiter.api.io.TempDir java.nio.file.Path temp)
            throws java.io.IOException {
        dev.sixik.unigui.xaml.pack.PackLibrary library = dev.sixik.unigui.xaml.pack.PackLibrary.open(temp);
        dev.sixik.unigui.xaml.project.Project project = dev.sixik.unigui.xaml.project.Project.create(
                new PackManifest("exported", "1", "Exported", ""));
        project.createScreen("main");
        project.session("screens/main.xaml").replaceText("<Label id=\"v\" text=\"first\"/>");
        library.export(project);
        try {
            UiPacks.useLibrary(library);
            assertEquals("first", ((Label) UiPacks.load("exported:main").root()).text());
            project.session("screens/main.xaml").replaceText("<Label id=\"v\" text=\"second\"/>");
            library.export(project);
            assertTrue(UiPacks.reload());
            assertEquals("second", ((Label) UiPacks.load("exported:main").root()).text(), "a new export is picked up");
        } finally {
            UiPacks.useLibrary(null);
        }
        assertTrue(UiPacks.pack("exported").isEmpty(), "switching the library off removes its packs");
    }

    @Test
    void modsShipPacksInAnUipacksFolderNextToAssets(@org.junit.jupiter.api.io.TempDir java.nio.file.Path temp)
            throws java.io.IOException {
        // Мод в среде разработки: папка ресурсов, пак распакованной папкой и пак архивом.
        java.nio.file.Path resources = temp.resolve("mymod/resources");
        java.nio.file.Path shop = resources.resolve("uipacks/shop");
        java.nio.file.Files.createDirectories(shop.resolve("screens/menus"));
        java.nio.file.Files.createDirectories(resources.resolve("assets/mymod"));
        java.nio.file.Files.writeString(shop.resolve("pack.xaml"), "<Pack Id=\"shop\" Version=\"1\" Name=\"Shop\"/>");
        java.nio.file.Files.writeString(shop.resolve("screens/menus/main.xaml"), "<Label id=\"v\" text=\"from mod\"/>");
        java.nio.file.Files.write(resources.resolve("uipacks/common.zip"), common());
        java.nio.file.Files.writeString(resources.resolve("uipacks/notes.txt"), "not a pack");
        java.nio.file.Files.createDirectories(resources.resolve("uipacks/broken"));
        java.nio.file.Files.writeString(resources.resolve("uipacks/broken/pack.xaml"), "<Pack Id=\"Bad:Id\"/>");
        // Другой мод — jar-файл с паком внутри.
        java.nio.file.Path jar = temp.resolve("other.jar");
        try (var zip = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(jar))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("uipacks/"));
            zip.putNextEntry(new java.util.zip.ZipEntry("uipacks/hud/pack.xaml"));
            zip.write("<Pack Id=\"hud\" Version=\"1\"/>".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zip.putNextEntry(new java.util.zip.ZipEntry("uipacks/hud/screens/bar.xaml"));
            zip.write("<Label id=\"v\" text=\"hud\"/>".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }

        List<String> problems = new ArrayList<>();
        var found = dev.sixik.unigui.xaml.pack.ModPacks.scan(List.of(resources, jar, resources), problems);
        assertEquals(List.of("ui_common", "shop", "hud"), found.stream().map(pack -> pack.pack().namespace()).toList());
        assertEquals(List.of("resources/uipacks/common.zip", "resources/uipacks/shop", "other.jar/uipacks/hud"),
                found.stream().map(dev.sixik.unigui.xaml.pack.ModPacks.Found::source).toList());
        assertEquals(1, problems.size(), problems.toString());
        assertTrue(problems.get(0).startsWith("resources/uipacks/broken"), problems.toString());

        dev.sixik.unigui.xaml.pack.PackLibrary library = dev.sixik.unigui.xaml.pack.PackLibrary.open(temp.resolve("config"));
        try {
            UiPacks.useLibrary(library);
            UiPacks.useModPacks(List.of(resources, jar));
            assertEquals("from mod", ((Label) UiPacks.load("shop:menus/main").root()).text());
            assertEquals("hud", ((Label) UiPacks.load("hud:bar").root()).text());

            // Пак с тем же пространством имён в config/unigui/packs заменяет пак мода, как ресурспак.
            dev.sixik.unigui.xaml.project.Project override = dev.sixik.unigui.xaml.project.Project.create(
                    new PackManifest("shop", "2", "Shop", ""));
            override.createScreenIn("screens/", "main");
            override.createFolder("screens/", "menus");
            override.move("screens/main.xaml", "screens/menus/");
            override.session("screens/menus/main.xaml").replaceText("<Label id=\"v\" text=\"from config\"/>");
            library.export(override);
            UiPacks.reload();
            assertEquals("from config", ((Label) UiPacks.load("shop:menus/main").root()).text());
        } finally {
            UiPacks.useLibrary(null);
            UiPacks.useModPacks(List.of());
        }
        assertTrue(UiPacks.pack("shop").isEmpty());
        assertTrue(UiPacks.pack("hud").isEmpty());
    }

    @Test
    void aBinaryPackWorksLikeTheTextOne() {
        byte[] binary = AssetPack.read(common()).toBinary();
        AssetPack pack = AssetPack.read(binary);
        assertTrue(pack.has("components/cards/badge.baml"));
        assertFalse(pack.has("components/cards/badge.xaml"));
        assertTrue(Baml.isBaml(pack.bytes("components/cards/badge.baml").orElseThrow()));
        install(binary);
        install(AssetPack.read(shop()).toBinary());
        try (LoadedScreen<?> screen = UiPacks.load("shop:menus/main")) {
            assertEquals("Sale", Xaml.get(screen.root(), "caption", Label.class).text());
        }
    }
}

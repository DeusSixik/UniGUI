package dev.sixik.unigui.xaml.pack;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.xaml.component.Components;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Пак игрока лежит поверх пака мода по файлам: заменённые экраны и виджеты из него, остальное из мода. */
final class PackLayersTest {
    private final List<PackInstallation> installed = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        for (int i = installed.size() - 1; i >= 0; i--) installed.get(i).close();
    }

    private PackInstallation install(AssetPackWriter writer) {
        PackInstallation installation = AssetPack.read(writer.toBytes()).install();
        installed.add(installation);
        return installation;
    }

    private static String card(String caption) {
        return """
                <Component x:Name="LayerCard" xmlns:x="https://unigui.dev/xaml">
                  <Label id="caption" text="%s"/>
                </Component>""".formatted(caption);
    }

    private static AssetPackWriter mod() {
        return new AssetPackWriter(new PackManifest("layered", "1", "Mod", ""))
                .add("screens/main.xaml", "<VBox><Label id=\"text\" text=\"mod main\"/></VBox>")
                .add("screens/shop.xaml", "<VBox><Label id=\"text\" text=\"mod shop\"/></VBox>")
                .add("components/card.xaml", card("mod card"));
    }

    private static String text(String screen) {
        try (var loaded = UiPacks.load(screen)) {
            return ((Label) find(loaded.root(), "text")).text();
        }
    }

    private static Widget find(Widget widget, String id) {
        if (id.equals(widget.id())) return widget;
        for (Widget child : widget.children()) {
            Widget found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }

    private static String cardCaption() {
        var body = Components.find("layered/card").orElseThrow().body();
        return body.attributeText("text", "");
    }

    @Test
    void thePlayerPackReplacesOnlyTheFilesItHas() {
        install(mod());
        PackInstallation player = install(new AssetPackWriter(new PackManifest("layered", "2", "Player", ""))
                .add("screens/shop.xaml", "<VBox><Label id=\"text\" text=\"player shop\"/></VBox>")
                .add("components/card.xaml", card("player card")));
        assertEquals("mod main", text("layered:main"), "a file the player did not change comes from the mod");
        assertEquals("player shop", text("layered:shop"));
        assertEquals(List.of("main", "shop"), UiPacks.pack("layered").orElseThrow().screens());
        assertEquals("player card", cardCaption());
        assertEquals(2, UiPacks.layers("layered").size());

        player.close();
        assertEquals("mod shop", text("layered:shop"));
        assertEquals("mod card", cardCaption(), "removing the player pack brings the mod's widget back");
    }

    @Test
    void aBinaryScreenHidesTheTextOneBelow() {
        install(mod());
        install(new AssetPackWriter(new PackManifest("layered", "2", "Player", ""))
                .add("screens/main.xaml", "<VBox><Label id=\"text\" text=\"player main\"/></VBox>"));
        AssetPack binary = AssetPack.read(new AssetPackWriter(new PackManifest("layered", "3", "Binary", ""))
                .add("screens/main.xaml", "<VBox><Label id=\"text\" text=\"binary main\"/></VBox>").toBytes());
        installed.add(AssetPack.read(binary.toBinary()).install());
        assertEquals("binary main", text("layered:main"));
        assertEquals(List.of("main", "shop"), UiPacks.pack("layered").orElseThrow().screens());
    }

    @Test
    void aCustomizedProjectExportsOnlyItsChanges(@org.junit.jupiter.api.io.TempDir java.nio.file.Path config)
            throws java.io.IOException {
        AssetPack modPack = AssetPack.read(mod().add("textures/icon.png", new byte[]{1, 2, 3}).toBytes());
        install(mod());
        PackLibrary library = PackLibrary.open(config);
        var project = library.customize(modPack);
        assertEquals(dev.sixik.unigui.xaml.project.Project.Origin.DEFAULT, project.origin("screens/shop.xaml"));
        assertEquals(dev.sixik.unigui.xaml.project.Project.Origin.DEFAULT, project.origin("textures/icon.png"));

        project.session("screens/shop.xaml").replaceText(
                "<VBox><Label id=\"text\" text=\"player shop\"/></VBox>");
        project.createScreen("extra");
        assertEquals(dev.sixik.unigui.xaml.project.Project.Origin.MODIFIED, project.origin("screens/shop.xaml"));
        assertEquals(dev.sixik.unigui.xaml.project.Project.Origin.OWN, project.origin("screens/extra.xaml"));

        AssetPack exported = AssetPack.open(library.export(project));
        assertEquals(List.of("extra", "shop"), exported.screens(), "unchanged files stay in the mod");
        assertFalse(exported.has("textures/icon.png"));
        installed.add(exported.install());
        assertEquals("player shop", text("layered:shop"));
        assertEquals("mod main", text("layered:main"));

        assertEquals(1, project.resetToDefault(List.of("screens/shop.xaml", "screens/main.xaml", "screens/extra.xaml")));
        assertEquals(dev.sixik.unigui.xaml.project.Project.Origin.DEFAULT, project.origin("screens/shop.xaml"));
        assertTrue(project.session("screens/shop.xaml").text().contains("mod shop"));
        project.undo();
        assertEquals(dev.sixik.unigui.xaml.project.Project.Origin.MODIFIED, project.origin("screens/shop.xaml"));
    }
}

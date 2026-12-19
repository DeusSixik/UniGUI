package dev.sixik.unigui.xaml.pack;

import dev.sixik.unigui.xaml.component.Args;
import dev.sixik.unigui.xaml.component.Components;
import dev.sixik.unigui.xaml.component.UiContract;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.struct.StructType;
import dev.sixik.unigui.xaml.struct.Structs;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

final class LatePackComponentsTest {
    private static final String CARD = """
            <Component xmlns:x="https://unigui.dev/xaml" x:Name="TestCard">
              <Component.Contract><Param Name="Item" Type="struct:TestItem"/></Component.Contract>
              <Label text="Card"/>
            </Component>""";
    private static final String SCREEN = """
            <Component xmlns:x="https://unigui.dev/xaml" x:Name="TestShop">
              <VBox/>
              <Component.Graph>
                <Node Id="createN" Type="Component.Create" Component="TestCard"/>
              </Component.Graph>
            </Component>""";
    private static final String ID = "latepack/card";
    private static final String MAIN = "latepack:main";

    @TempDir Path temp;

    private Path mod() throws IOException {
        Path root = temp.resolve("resources");
        Path folder = root.resolve("uipacks/latepack");
        Files.createDirectories(folder.resolve("components"));
        Files.createDirectories(folder.resolve("screens"));
        Files.writeString(folder.resolve("pack.xaml"), "<Pack Id='latepack' Version='1'/>");
        Files.writeString(folder.resolve("components/card.xaml"), CARD);
        Files.writeString(folder.resolve("screens/main.xaml"), SCREEN);
        return root;
    }

    private static AssetPackWriter writer() {
        return new AssetPackWriter(new PackManifest("latepack", "1", "Late", ""))
                .add("components/card.xaml", CARD).add("screens/main.xaml", SCREEN);
    }

    private static AutoCloseable registerItem() {
        return Structs.register(StructType.parse("<Struct Name='TestItem'><Field Name='id' Type='string'/></Struct>"));
    }

    @Test
    void modPackLoadsAfterClientSetupAndIsRemovedWithItsComponents() throws Exception {
        try {
            UiPacks.useModPacks(List.of(mod()));
            assertTrue(Components.find(ID).isEmpty());
            try (var item = registerItem(); var screen = UiPacks.load(MAIN)) {
                assertNotNull(screen.root());
                assertSame(Components.find(ID).orElseThrow(), Components.find("TestCard").orElseThrow());
            }
        } finally {
            UiPacks.useModPacks(List.of());
        }
        assertTrue(Components.find(ID).isEmpty());
    }

    @Test
    void modScreenUsesTheSameRetryWhenItsContractProvidesTheStruct() throws Exception {
        try (var install = AssetPack.read(writer().toBytes()).install();
             var contract = UiMods.register(UiContract.screen(MAIN)
                     .struct("TestItem", type -> type.field("id", "string")).build())) {
            var screen = UiMods.screen(MAIN, Args.empty());
            try {
                assertNotNull(screen.root());
                assertTrue(install.clean(), install.problems().toString());
                assertEquals(List.of(ID), install.components());
            } finally {
                // Окно не открывалось, поэтому закрываем привязки без обращения к игровому бэкенду.
                screen.screen().closeCallback().run();
                screen.root().dispose();
            }
        }
        assertTrue(Components.find(ID).isEmpty());
    }

    @Test
    void explicitRetryOnlyClearsRecoveredFilesAndCloseRemovesTheRecoveredComponent() throws Exception {
        var pack = AssetPack.read(writer()
                .add("components/broken.xaml", "<Nope/>")
                .add("components/ready.xaml", "<Component Name='LateReady'><Label/></Component>")
                .toBytes());
        try (var install = pack.install()) {
            var ready = Components.find("LateReady").orElseThrow();
            assertEquals(2, install.problems().size());
            assertEquals(0, install.retryPending());
            assertEquals(2, install.problems().size());
            try (var item = registerItem()) {
                assertEquals(1, UiPacks.retryPending());
                assertEquals(0, UiPacks.retryPending());
                assertEquals(0, install.retryPending());
                assertSame(ready, Components.find("LateReady").orElseThrow());
                assertEquals(List.of("latepack/ready", ID), install.components());
                assertEquals(1, install.problems().size());
                assertTrue(install.problems().get(0).startsWith("components/broken.xaml:"));
                assertTrue(UiPacks.componentProblem("TestCard").isEmpty());
            }
        }
        assertTrue(Components.find(ID).isEmpty());
        assertTrue(Components.find("LateReady").isEmpty());
    }

    @Test
    void anExternalRegistrationIsNeitherReplacedNorRemoved() throws Exception {
        var pack = AssetPack.read(writer().toBytes());
        try {
            try (var install = pack.install(); var item = registerItem()) {
                var external = Components.register(ID, "<Component Name='TestCard'><Label text='external'/></Component>");
                assertEquals(0, install.retryPending());
                assertTrue(install.components().isEmpty());
                assertSame(external, Components.find(ID).orElseThrow());
            }
            assertEquals("external", Components.find(ID).orElseThrow().body().attributeText("text", ""));
        } finally {
            Components.unregister(ID);
        }
    }

    @Test
    void unloadedPackCannotComeBackOrSupplyAStaleDiagnostic() throws Exception {
        var install = AssetPack.read(writer().toBytes()).install();
        install.close();
        try (var item = registerItem()) {
            assertEquals(0, install.retryPending());
            assertEquals(0, UiPacks.retryPending());
            assertTrue(UiPacks.componentProblem("TestCard").isEmpty());
            assertTrue(Components.find(ID).isEmpty());
        }
    }

    @Test
    void retryHonoursPackOrderAndRestoresTheDeferredLowerLayer() throws Exception {
        try (var lower = AssetPack.read(writer().toBytes()).install()) {
            var upperPack = new AssetPackWriter(new PackManifest("latepack", "2", "Player", ""))
                    .add("components/card.xaml", CARD.replace("text=\"Card\"", "text=\"Override\""));
            try (var upper = AssetPack.read(upperPack.toBytes()).install(); var item = registerItem()) {
                assertEquals(1, UiPacks.retryPending());
                assertTrue(upper.clean());
                assertTrue(lower.components().isEmpty());
                assertEquals("Override", Components.find(ID).orElseThrow().body().attributeText("text", ""));
                upper.close();
                assertTrue(lower.clean(), lower.problems().toString());
                assertEquals(List.of(ID), lower.components());
                assertEquals("Card", Components.find(ID).orElseThrow().body().attributeText("text", ""));
            }
        }
        assertTrue(Components.find(ID).isEmpty());
    }

    @Test
    void libraryReportReflectsRecoveryOfABinaryComponent() throws Exception {
        var library = PackLibrary.open(temp.resolve("config"));
        Files.createDirectories(library.packs());
        new AssetPackWriter(new PackManifest("latepack", "1", "Late", ""))
                .add("components/card.baml", dev.sixik.unigui.xaml.format.Baml.compile(CARD))
                .write(library.packs().resolve("late.zip"));
        try (var installed = library.install(); var item = registerItem()) {
            assertFalse(installed.clean());
            assertTrue(installed.problems().get(0).startsWith("late.zip: components/card.baml:"));
            assertEquals(1, UiPacks.retryPending());
            assertTrue(installed.clean(), installed.problems().toString());
            assertTrue(installed.problems().isEmpty());
        }
        assertTrue(Components.find(ID).isEmpty());
    }

    @Test
    void failedCreationIncludesTheComponentFileAndOriginalCauseByTagAndId() {
        try (var install = AssetPack.read(writer().add("screens/byid.xaml", SCREEN.replace("TestCard", ID))
                .toBytes()).install()) {
            for (String screen : List.of(MAIN, "latepack:byid")) {
                var error = assertThrows(XamlLoadException.class, () -> UiPacks.load(screen));
                assertTrue(error.getMessage().contains("createN"), error.getMessage());
                assertTrue(error.getMessage().contains("not registered"), error.getMessage());
                assertTrue(error.getMessage().contains("components/card.xaml:"), error.getMessage());
                assertTrue(error.getMessage().contains("TestItem"), error.getMessage());
                assertEquals(1, install.problems().size());
            }
        }
    }

    @Test
    void malformedComponentIsReportedByIdEvenWithoutAReadableTag() {
        var writer = new AssetPackWriter(new PackManifest("latepack", "1", "Late", ""))
                .add("components/card.xaml", "<Component")
                .add("screens/main.xaml", SCREEN.replace("TestCard", ID));
        try (var install = AssetPack.read(writer.toBytes()).install()) {
            assertEquals(1, install.problems().size());
            String problem = install.problems().get(0);
            assertTrue(problem.startsWith("components/card.xaml:"), problem);
            assertEquals(0, install.retryPending());
            var error = assertThrows(XamlLoadException.class, () -> UiPacks.load(MAIN));
            assertTrue(error.getMessage().contains(problem), error.getMessage());
        }
        assertTrue(UiPacks.componentProblem(ID).isEmpty());
    }

    @Test
    void bothModAndConfigWarningsIncludeTheirSource() throws IOException {
        var messages = new ArrayList<String>();
        Logger logger = Logger.getLogger(UiPacks.class.getName());
        Handler capture = new Handler() {
            @Override public void publish(LogRecord record) {
                if (record.getLevel() == Level.WARNING) messages.add(record.getMessage());
            }
            @Override public void flush() {}
            @Override public void close() {}
        };
        logger.addHandler(capture);
        try {
            UiPacks.useModPacks(List.of(mod()));
            var library = PackLibrary.open(temp.resolve("config"));
            Files.createDirectories(library.packs());
            writer().write(library.packs().resolve("custom.zip"));
            UiPacks.useLibrary(library);
            for (String source : List.of("resources/uipacks/latepack", "custom.zip")) {
                assertTrue(messages.stream().anyMatch(message ->
                        message.startsWith("UI pack: " + source + ": components/card.xaml:")
                                && message.contains("TestItem")), messages.toString());
            }
        } finally {
            logger.removeHandler(capture);
            UiPacks.useLibrary(null);
            UiPacks.useModPacks(List.of());
        }
    }
}

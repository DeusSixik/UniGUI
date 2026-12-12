package dev.sixik.unigui.xaml;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.xaml.format.Baml;
import dev.sixik.unigui.xaml.format.UiFormat;
import dev.sixik.unigui.xaml.format.XamlFormat;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/** BAML: двоичный вид документа и сохранение живых виджетов в XAML и BAML. */
final class BamlTest {
    private static final String SAMPLE = """
            <!-- prolog -->
            <VBox id="root" spacing="4" xmlns:x="https://unigui.dev/xaml">
                <!-- inside -->
                <Label id="title" text="Привет, мир" />
                <Button id="buy" text="{Binding shop.label, Mode=OneWay}" />
                <GridBox gridTemplateColumns="100 1fr">
                    <Label Grid.Column="1" text="second" />
                </GridBox>
                <Label>
                    <Label.text>long text</Label.text>
                </Label>
            </VBox>
            """;

    @Test
    void theDocumentSurvivesTheTrip() {
        UiDocument document = XamlFormat.INSTANCE.read(SAMPLE);
        UiDocument exact = Baml.read(Baml.write(document, Baml.Options.EXACT));
        assertTrue(document.sameStructure(exact));
        assertEquals(XamlFormat.INSTANCE.write(document), XamlFormat.INSTANCE.write(exact),
                "the exact form keeps comments too");
        assertEquals(document.root().children().get(0).location(), exact.root().children().get(0).location(),
                "positions point into the original XAML");

        UiDocument compact = Baml.read(Baml.write(document));
        assertFalse(XamlFormat.INSTANCE.write(compact).contains("inside"), "the compact form drops comments");
        assertEquals(SourceLocation.UNKNOWN, compact.root().location());
        Label title = Xaml.get(Xaml.load(Baml.write(document)), "title", Label.class);
        assertEquals("Привет, мир", title.text());
    }

    @Test
    void itIsShorterThanTheText() {
        StringBuilder many = new StringBuilder("<VBox>");
        for (int i = 0; i < 200; i++) many.append("<Label text=\"Item\" spacing=\"4\" padding=\"2\" />");
        many.append("</VBox>");
        byte[] text = many.toString().getBytes(StandardCharsets.UTF_8);
        byte[] binary = Baml.compile(many);
        assertTrue(binary.length * 3 < text.length, binary.length + " vs " + text.length);
        assertTrue(Baml.isBaml(binary));
        assertFalse(Baml.isBaml(text));
        assertEquals(XamlFormat.INSTANCE.write(XamlFormat.INSTANCE.read(many)), Baml.decompile(binary));
    }

    @Test
    void loadingAcceptsBothForms() {
        Widget fromText = Xaml.load(SAMPLE.getBytes(StandardCharsets.UTF_8));
        Widget fromBinary = Xaml.load(Baml.compile(SAMPLE));
        assertEquals(Xaml.save(fromText), Xaml.save(fromBinary));
    }

    @Test
    void damagedDataIsRejectedWithoutCrashing() {
        byte[] good = Baml.compile(SAMPLE);
        assertThrows(UiParseException.class, () -> Baml.read(new byte[]{'B', 'A', 'M', 'L'}));
        assertThrows(UiParseException.class, () -> Baml.read("<VBox/>".getBytes(StandardCharsets.UTF_8)));
        byte[] version = good.clone();
        version[4] = 9;
        assertTrue(assertThrows(UiParseException.class, () -> Baml.read(version)).getMessage().contains("version"));
        // Каждый обрезанный и каждый испорченный вариант: либо читается, либо UiParseException, но не другое.
        for (int length = 0; length < good.length; length++) {
            byte[] cut = Arrays.copyOf(good, length);
            assertThrows(UiParseException.class, () -> Baml.read(cut), "cut at " + length);
        }
        java.util.Random random = new java.util.Random(7);
        for (int i = 0; i < 2000; i++) {
            byte[] broken = good.clone();
            broken[6 + random.nextInt(broken.length - 6)] = (byte) random.nextInt(256);
            try {
                Baml.read(broken);
            } catch (UiParseException expected) {
                // ок
            }
        }
        byte[] huge = {'B', 'A', 'M', 'L', 1, 0, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, 0x07};
        assertTrue(assertThrows(UiParseException.class, () -> Baml.read(huge)).getMessage().contains("larger"),
                "a huge count does not allocate");
    }

    @Test
    void deepNestingIsLimited() {
        StringBuilder deep = new StringBuilder();
        for (int i = 0; i < 40; i++) deep.append("<VBox>");
        for (int i = 0; i < 40; i++) deep.append("</VBox>");
        byte[] binary = Baml.compile(deep);
        assertThrows(UiParseException.class, () -> Baml.read(binary, new UiFormat.ReadOptions(10)));
        assertNotNull(Baml.read(binary, new UiFormat.ReadOptions(64)));
    }

    @Test
    void aLiveWidgetIsSavedAndComesBack() {
        VBox root = new VBox();
        root.id("root");
        root.spacing(7);
        Label label = new Label("Hello");
        label.id("hello");
        Button button = new Button("Press");
        button.id("press");
        root.addChild(label);
        root.addChild(button);

        String text = Xaml.save(root);
        assertTrue(text.contains("spacing=\"7\"") && text.contains("hello"), text);
        VBox again = Xaml.load(text, VBox.class);
        assertEquals("Hello", Xaml.get(again, "hello", Label.class).text());
        assertEquals("Press", Xaml.get(again, "press", Button.class).text());
        assertEquals(text, Xaml.save(again), "saving is a fixed point");

        byte[] binary = Xaml.saveBaml(root);
        assertTrue(Baml.isBaml(binary));
        assertEquals(text, Xaml.save(Xaml.load(binary)));
        assertTrue(Xaml.snapshot(root).clean(), Xaml.snapshot(root).diagnostics().toString());
    }
}

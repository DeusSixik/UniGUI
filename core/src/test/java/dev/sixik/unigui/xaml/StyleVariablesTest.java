package dev.sixik.unigui.xaml;

import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.interaction.Slider;
import dev.sixik.unigui.xaml.load.DocumentValidator;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.sixik.unigui.api.style.StyleKeys.*;
import static dev.sixik.unigui.api.style.WidgetState.*;
import static org.junit.jupiter.api.Assertions.*;

class StyleVariablesTest {
    private static final String PACK = """
            <StylePack id="shop" xmlns:x="https://unigui.dev/xaml">
              <Style id="slider" target="Slider">
                <Part name="Thumb">
                  <Setter property="color" value="{StaticResource Ink}"/>
                  <State name="HOVERED"><Setter property="color" value="{StaticResource Accent}"/></State>
                </Part>
                <Setter property="radius" value="{StaticResource Corner}"/>
                <Setter property="background.texture" value="{StaticResource Paper}"/>
              </Style>
              <StylePack.Resources>
                <x:Color x:Key="Ink">{StaticResource Accent}</x:Color>
                <x:Color x:Key="Accent">#123456</x:Color>
                <x:Size x:Key="Corner">{StaticResource Theme.shapes.radiusMd}</x:Size>
                <x:Resource x:Key="Paper">test:paper</x:Resource>
              </StylePack.Resources>
              <ControlTemplate Target="Slider">
                <StackPanel>
                  <Box Part="Track" background="{StaticResource Ink}" height="6"/>
                  <Box Part="Thumb" background="{StaticResource Accent}" width="{StaticResource Corner}"/>
                </StackPanel>
              </ControlTemplate>
            </StylePack>""";

    private static String color(StylePack pack, WidgetState state) {
        return new MutableColor().set(pack.styleFor("Slider").get(THUMB_COLOR, state, null)).toHexString(false);
    }

    @Test
    void editsUpdateStateRulesAndMountedTemplateAndKeepReferencesOnExport() {
        var pack = StylePack.from(PACK);
        assertEquals("test:paper", pack.styleFor("Slider").get(BACKGROUND_TEXTURE, NORMAL, null).id());
        var slider = new Slider();
        slider.setUiContextInternal(new DefaultUIContext().theme(pack));
        var bounds = new MutableRect(0, 0, 160, 32);
        slider.arrange(bounds);
        assertEquals("#123456", color(pack, NORMAL));
        var first = slider.children().get(0);
        pack.variable("Accent", "#00AA88").tokens(ThemeTokens.builder().shapes(b -> b.radiusMd(11)).build());
        slider.arrange(bounds);
        var root = slider.children().get(0);
        assertNotSame(first, root);
        assertEquals(11f, root.children().get(1).layoutBounds().width());
        assertEquals(11f, pack.styleFor("Slider").get(RADIUS, NORMAL, null));
        for (var child : root.children()) {
            assertEquals("#00AA88", new MutableColor().set(((Box) child).background()).toHexString(false));
        }
        var copy = pack.copy().variable("Accent", "#224466");
        assertEquals("#00AA88", color(pack, NORMAL));
        String xml = StylePackXml.toXmlString(copy);
        assertTrue(xml.contains("{StaticResource Ink}"), xml);
        assertTrue(xml.contains("{StaticResource Theme.shapes.radiusMd}"), xml);
        var reopened = StylePack.from(xml).variable("Accent", "#557799");
        assertEquals("#557799", color(reopened, NORMAL));
        assertEquals("#557799", color(reopened, HOVERED));
        var style = (MutableStyle) reopened.styles().get("slider").style();
        style.put(THUMB_COLOR, MutableColor.fromHex("#000000"));
        reopened.variable("Accent", "#FFFFFF");
        assertEquals("#000000", color(reopened, NORMAL));
        assertEquals("#FFFFFF", color(reopened, HOVERED));
        assertEquals("#000000", color(StylePack.from(StylePackXml.toXmlString(reopened)), NORMAL));
    }

    @Test
    void templateLocalResourcesOverrideThePackAfterExport() {
        String local = PACK.replace("<StackPanel>", """
                <StackPanel>
                  <StackPanel.Resources>
                    <x:Color x:Key="Accent">#FF1122</x:Color>
                  </StackPanel.Resources>""");
        var pack = StylePack.from(StylePackXml.toXmlString(StylePack.from(local)));
        pack.variable("Accent", "#2266FF");
        var slider = new Slider();
        slider.setUiContextInternal(new DefaultUIContext().theme(pack));
        slider.arrange(new MutableRect(0, 0, 120, 30));
        var children = slider.children().get(0).children();
        // Ink определён в пакете и видит Accent из пакета, Thumb видит ближайший Accent.
        assertEquals("#2266FF", new MutableColor().set(((Box) children.get(0)).background()).toHexString(false));
        assertEquals("#FF1122", new MutableColor().set(((Box) children.get(1)).background()).toHexString(false));
    }

    @Test
    void invalidTemplateUseRollsBackAlreadyParsedStyleSetters() {
        var pack = StylePack.from(PACK.replace("<x:Color x:Key=\"Accent\">#123456</x:Color>",
                "<x:String x:Key=\"Accent\">123456</x:String>")
                .replace("width=\"{StaticResource Corner}\"", "width=\"{StaticResource Accent}\""));
        var version = pack.version();
        assertThrows(XamlLoadException.class, () -> pack.variable("Accent", "#FFFFFF"));
        assertEquals(version, pack.version());
        assertEquals("#123456", color(pack, NORMAL));
        assertEquals("#123456", color(pack, HOVERED));
    }

    @Test
    void invalidButtonVariableKeepsBothTemplatesAndTheRules() {
        var xml = PACK.replace("<x:Color x:Key=\"Accent\">#123456</x:Color>",
                "<x:String x:Key='Accent'>123456</x:String>").replace("</StylePack>", """
                <ControlTemplate Target="Button">
                  <StackPanel><Box width="{StaticResource Accent}"/></StackPanel>
                </ControlTemplate>
                </StylePack>""");
        var pack = StylePack.from(xml);
        var slider = pack.sliderTemplate();
        var button = pack.buttonTemplate();
        assertThrows(XamlLoadException.class, () -> pack.variable("Accent", "#FFFFFF"));
        assertSame(slider, pack.sliderTemplate());
        assertSame(button, pack.buttonTemplate());
        assertEquals("#123456", color(pack, NORMAL));
        pack.variable("Accent", "123457");
        assertNotSame(button, pack.buttonTemplate());
        assertNotSame(slider, pack.sliderTemplate());
    }

    @Test
    void failedUpdateDoesNotPartiallyChangeTheTheme() {
        var pack = StylePack.from(PACK);
        long version = pack.version();
        var template = pack.sliderTemplate();
        for (String bad : List.of("{StaticResource Ink}", "{StaticResource Corner}", "#XYZ", "{StaticResource Unknown}")) {
            assertThrows(IllegalArgumentException.class, () -> pack.variable("Accent", bad));
            assertEquals(version, pack.version());
            assertSame(template, pack.sliderTemplate());
            assertEquals("#123456", color(pack, HOVERED));
        }
    }

    @Test
    void lexicalResourcesSurviveSnapshotAndBaml() {
        String xml = """
                <Box xmlns:x="https://unigui.dev/xaml" radius="{StaticResource Round}">
                  <Box.Resources>
                    <x:Color x:Key="Accent">#ABCDEF</x:Color>
                    <x:Size x:Key="Round">{StaticResource Missing, Fallback=5}</x:Size>
                  </Box.Resources>
                  <Box background="{StaticResource Accent}" radius="{StaticResource Round}"/>
                  <Box background="{StaticResource Accent}">
                    <Box.Resources><x:Color x:Key="Accent">#884422</x:Color></Box.Resources>
                  </Box>
                </Box>""";
        var root = Xaml.load(xml, Box.class);
        String saved = Xaml.save(root);
        assertTrue(saved.contains("{StaticResource Accent}"), saved);
        assertTrue(saved.contains("Fallback=5"), saved);
        for (var box : List.of(Xaml.load(saved, Box.class), (Box) Xaml.load(Xaml.saveBaml(root)))) {
            assertEquals(5f, box.radius());
            box.arrange(new MutableRect(0, 0, 100, 100));
            var first = (Box) box.children().get(0);
            assertEquals(5f, first.radius());
            assertEquals("#ABCDEF", new MutableColor().set(first.background()).toHexString(false));
            assertEquals("#884422", new MutableColor().set(((Box) box.children().get(1)).background()).toHexString(false));
        }
    }

    @Test
    void externalPackIsBelowLocalResourcesAndAboveTokens() {
        var tokens = ThemeTokens.builder().colors(c -> c.accent(MutableColor.fromHex("#DEADBE"))).build();
        var pack = StylePack.from(PACK).tokens(tokens).variable("Accent", "{StaticResource Theme.colors.accent}");
        var options = LoadOptions.strict().resources(pack.resources()).maxDepth(40);
        var validator = new DocumentValidator(Xaml.defaultSchema(), options);
        String xml = """
                <Box xmlns:x="https://unigui.dev/xaml" background="{StaticResource Ink}"
                     backgroundTexture="{StaticResource Paper}" radius="{StaticResource Corner}">
                  <Box.Resources><x:Size x:Key="Corner">9</x:Size></Box.Resources>
                </Box>""";
        assertTrue(validator.validate(xml).valid(), validator.validate(xml).diagnostics().toString());
        var box = Xaml.load(xml, Box.class, options);
        assertEquals(9f, box.radius());
        assertEquals("test:paper", box.backgroundTexture().id());
        assertEquals("#DEADBE", new MutableColor().set(box.background()).toHexString(false));
        assertEquals("#DEADBE", color(pack, NORMAL));
        String mismatch = xml.replace("StaticResource Ink", "StaticResource Corner, Fallback=#FFFFFF");
        assertFalse(validator.validate(mismatch).valid());
        assertThrows(XamlLoadException.class, () -> Xaml.load(mismatch, options));
    }

    @Test
    void invalidReferencesHaveActionableDiagnosticsEvenInUnusedDeclarations() {
        for (String value : List.of("{StaticResource Ink}", "{StaticResource Unknown}", "{StaticResource Corner}")) {
            var result = StylePackXml.parseEditor(PACK.replace("#123456", value));
            assertFalse(result.valid());
            assertTrue(result.diagnosticMessages().get(0).contains(value.contains("Ink") ? "cycle" :
                    value.contains("Unknown") ? "Unknown" : "Size"), result.diagnosticMessages().toString());
        }
        String cycle = """
                <Box xmlns:x="https://unigui.dev/xaml"><Box.Resources>
                    <x:Size x:Key="A">{StaticResource B}</x:Size>
                    <x:Size x:Key="B">{StaticResource A}</x:Size>
                </Box.Resources></Box>""";
        var errors = new DocumentValidator(Xaml.defaultSchema()).validate(cycle).diagnostics();
        assertTrue(errors.toString().contains("A -> B -> A"), errors.toString());
        assertThrows(XamlLoadException.class, () -> Xaml.load(cycle));
    }
}

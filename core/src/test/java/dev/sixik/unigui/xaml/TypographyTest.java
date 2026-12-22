package dev.sixik.unigui.xaml;

import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.impl.text.DefaultFontRegistry;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TypographyTest {
    @Test
    void fontIsIndependentOfAttributeOrderAndSurvivesTextChanges() {
        try (var registry = new DefaultFontRegistry()) {
            var face = registry.registerSystem("demo:title", "Serif");
            var options = LoadOptions.strict().fontResolver(registry::find).maxDepth(32).print(line -> {});
            for (var attributes : new String[]{"font='demo:title' fontSize='19' text='Title'",
                    "text='Title' fontSize='19' font='demo:title'"}) {
                var label = Xaml.load("<Label " + attributes + "/>", Label.class, options);
                label.text("New title");
                assertSame(face, label.renderedRichText().textRuns().get(0).font());
                assertEquals(19, label.renderedRichText().textRuns().get(0).pixelSize());
                var button = Xaml.load("<Button " + attributes + "/>", Button.class, options);
                button.text("New title");
                assertSame(face, button.renderedRichText().textRuns().get(0).font());
                assertEquals(19, button.renderedRichText().textRuns().get(0).pixelSize());
                var field = Xaml.load("<TextField " + attributes + " textColor='#123456'/>", TextField.class, options);
                assertSame(face, field.fontFace());
                assertEquals(19, field.fontSize());
                assertEquals(0x12 / 255f, field.textColor().r(), 0.0001f);
                assertEquals("demo:title", Xaml.snapshot(label).document().root().attributeText("font", ""));
            }
        }
    }

    @Test
    void changingTheBaseFontPreservesExplicitRichTextFaces() {
        try (var registry = new DefaultFontRegistry()) {
            var title = registry.registerSystem("title", "Serif");
            var code = registry.registerSystem("code", "Monospaced");
            var text = RichText.builder().append("Value: ").font(code).append("42").build();
            var label = new Label();
            label.richText(text);
            label.fontFace(title);
            assertSame(title, label.richText().textRuns().get(0).font());
            assertSame(code, label.richText().textRuns().get(1).font());
            label.fontFace(null);
            assertEquals(text, label.richText());
            var button = new Button();
            button.fontFace(title);
            button.richText(text);
            assertSame(code, button.renderedRichText().textRuns().get(1).font());
        }
    }

    @Test
    void missingFontNamesTheResource() {
        var error = assertThrows(XamlLoadException.class, () -> Xaml.load("<Label font='missing-font.ttf'/>"));
        assertTrue(error.getMessage().contains("missing-font.ttf"), error::getMessage);
    }
}

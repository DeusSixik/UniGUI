package dev.sixik.unigui.demo.snapshot;

import dev.sixik.unigui.api.core.UIScaleProvider;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.PointerReleasedEvent;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.text.*;
import dev.sixik.unigui.impl.text.DefaultFontRegistry;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.TextArea;
import dev.sixik.unigui.widgets.interaction.TextField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.nio.file.Path;
import java.util.List;

import static dev.sixik.unigui.api.style.StyleKeys.TEXT_TRACKING;
import static org.junit.jupiter.api.Assertions.*;

class TypographyScaleTest {
    @Test
    void mixedTextAndCaretStayInLogicalCoordinates(@TempDir Path directory) throws Exception {
        var previous = Fonts.defaultFace();
        try (var fonts = new DefaultFontRegistry();
             var stream = getClass().getResourceAsStream("/assets/unigui/fonts/Cuprum-Bold.ttf")) {
            var title = fonts.register("title", stream);
            var digits = fonts.registerSystem("digits", "Monospaced");
            var field = new TextField("Шi😀150");
            field.textPaddingX(0);
            field.font(title, 16);
            field.style(s -> s.put(TEXT_TRACKING, 0.125f));
            var first = new TextRun("Цена", title, 16, MutableColor.fromHex("#FFFFFF"), 0.125f);
            var second = new TextRun("150", digits, 20, MutableColor.fromHex("#FF0000"), 0.2f);
            var label = new Label();
            label.richText(RichText.ofSpans(List.of(first, second)));
            float expected = TextEngine.measureLineWidth(RichText.ofSpans(List.of(first))) + 4;
            for (float scale : new float[]{1, 1.25f, 1.5f, 2, 3, 4}) {
                var path = directory.resolve("mixed-" + scale + ".png");
                new SnapshotRenderer(label, 180, 40, scale).write(path);
                var image = ImageIO.read(path.toFile());
                int left = image.getWidth();
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < left; x++) {
                        int rgb = image.getRGB(x, y);
                        if (((rgb >> 16) & 255) > 128 && (rgb & 255) < 64) left = x;
                    }
                }
                // У единицы есть собственный левый отступ, одинаковый для всех масштабов.
                assertTrue(left < image.getWidth());
                float normalized = left / scale;
                assertTrue(normalized >= expected - 1 && normalized <= expected + 5,
                        "scale=" + scale + ", x=" + normalized + ", expected=" + expected);

                var renderer = new SnapshotRenderer(field, 180, 40, scale);
                var ui = UIScaleProvider.fixed(scale);
                renderer.context().scaleProvider(ui);
                renderer.settle(2);
                for (int i : new int[]{0, 1, 2, 4, 5, 6, 7}) {
                    var prefix = new TextRun(field.text().substring(0, i), title, 16, null, 0.125f);
                    float width = TextEngine.measureLineWidth(RichText.ofSpans(List.of(prefix)));
                    float x = ui.toLogicalPixels(Math.round(ui.toBackendPixels(width)));
                    field.handle(new PointerPressedEvent(field, x, 14, x, 14, 1, PointerButton.PRIMARY));
                    field.handle(new PointerReleasedEvent(field, x, 14, x, 14, 1, PointerButton.PRIMARY));
                    assertEquals(i, field.cursorIndex(), "scale=" + scale);
                }
            }
        } finally {
            Fonts.global().defaultFace(previous);
        }
    }

    @Test
    void multilineCaretTracksTabsAndFontChanges() {
        var previous = Fonts.defaultFace();
        try (var fonts = new DefaultFontRegistry()) {
            class Area extends TextArea {
                void checkPosition(int index, UIScaleProvider scale) {
                    float x = scale.toLogicalPixels(Math.round(scale.toBackendPixels(textIndexX(index))));
                    float y = scale.toLogicalPixels(Math.round(scale.toBackendPixels(textIndexY(index) + effectiveLineHeight() / 2)));
                    assertEquals(index, indexAtLocal(x, y));
                }
            }
            var area = new Area();
            String value = "А\t😀xyz\n\nMiШ\tW";
            area.text(value);
            area.style(s -> s.put(TEXT_TRACKING, 0.12f));
            for (float scale : new float[]{1, 1.25f, 1.5f, 2, 3, 4}) {
                var renderer = new SnapshotRenderer(area, 220, 140, scale);
                var ui = UIScaleProvider.fixed(scale);
                renderer.context().scaleProvider(ui);
                for (var family : List.of("Monospaced", "SansSerif")) {
                    area.font(fonts.registerSystem(family, family), 16);
                    renderer.settle(2);
                    for (int i = 0; ; i += Character.charCount(value.codePointAt(i))) {
                        area.checkPosition(i, ui);
                        if (i == value.length()) break;
                    }
                }
            }
        } finally {
            Fonts.global().defaultFace(previous);
        }
    }
}

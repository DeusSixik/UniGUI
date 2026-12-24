package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawCommand;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.text.TextRun;
import dev.sixik.unigui.impl.text.DefaultFontRegistry;
import dev.sixik.unigui.impl.text.TextEngine;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Проверяем подготовку команд смешанной строки до отправки в атлас и графический контекст. */
class MixedTypographyTest {
    @Test
    void trackingContinuesAcrossFacesAndResetsAfterNewline() {
        try (var fonts = new DefaultFontRegistry()) {
            var body = fonts.registerSystem("body", "SansSerif");
            var digits = fonts.registerSystem("digits", "Monospaced");
            var text = RichText.ofSpans(List.of(new TextRun("Цена ", body, 15),
                    new TextRun("150\n2", digits, 20, null, 0.15f),
                    new TextRun(" шт.", body, 12, null, 0.05f)));
            var command = DrawCommand.text(text.plainText(), new MutableRect(7, 3, 200, 60),
                    Paint.fill(new MutableColor(1, 1, 1, 1))).richText(text);
            var renderer = new MinecraftMixedTextRenderer(null, null);
            for (float scale : new float[]{1, 1.25f, 1.5f, 2, 3, 4}) {
                var pending = new ObjectArrayList<DrawCommand>();
                renderer.renderCommand(null, command, text, pending, false, scale);
                assertEquals(4, pending.size());
                var price = pending.get(1).bounds();
                assertEquals(7 + TextEngine.measureLineWidth(text.slice(0, 8)), price.x() + price.width(), 0.001);
                var next = pending.get(2).bounds();
                assertEquals(7, next.x(), 0.001);
                assertEquals(next.x() + next.width() + 0.6f, pending.get(3).bounds().x(), 0.001);
            }
        }
    }
}

package dev.sixik.unigui.impl.text;

import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.PointerReleasedEvent;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.*;
import dev.sixik.unigui.api.text.*;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.interaction.TextField;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.sixik.unigui.api.style.StyleKeys.*;
import static org.junit.jupiter.api.Assertions.*;

class TypographyLayoutTest {
    @Test
    void measuredAndDrawnEdgesAgreeAcrossRunsAndIcons() {
        try (var fonts = new DefaultFontRegistry()) {
            var face = fonts.registerSystem("title", "Serif");
            var price = fonts.registerSystem("price", "Monospaced");
            var title = new TextRun("Цена", face, 14, null, 0.05f);
            var number = new TextRun("15", price, 20, null, 0.15f);
            var icon = InlineContentSpan.of("coin", 13, 13, InlineContentRenderer.NOOP).withMargins(2, 1);
            var suffix = new TextRun("шт", face, 12, null, 0.25f);
            var text = RichText.ofSpans(List.of(title, number, icon, suffix));
            var context = new DefaultRenderContext(new DrawList());
            TextEngine.drawInline(new DrawScope(context, null), text, 11, 7, 500, 30, new Paint());
            var commands = context.drawList().commands().stream().filter(c -> c.type() == DrawCommandType.TEXT).toList();
            assertEquals(3, commands.size());
            var first = commands.get(0).bounds();
            var middle = commands.get(1).bounds();
            var last = commands.get(2).bounds();
            assertEquals(first.x() + first.width() + 3, middle.x(), 0.001);
            assertEquals(middle.x() + middle.width() + icon.advance() + 3, last.x(), 0.001);
            assertEquals(TextEngine.measureLineWidth(text), last.x() + last.width() - first.x(), 0.001);
        }
    }

    @Test
    void minimumWidthUsesStyledWordsAndNotTheLengthOfAnIconDescription() {
        try (var fonts = new DefaultFontRegistry()) {
            var font = fonts.registerSystem("wide", "Serif");
            var first = new TextRun("Ш", font, 24);
            var last = new TextRun("W", font, 18, null, 0.1f);
            var word = RichText.ofSpans(List.of(first, last));
            var icon = new InlineContentSpan("coin", "[gold coin description]", 12, InlineContentRenderer.NOOP);
            var text = RichText.ofSpans(List.of(first, last, new TextRun(" ", font, 24), icon));
            var block = new dev.sixik.unigui.widgets.display.TextBlock(text);
            assertEquals(TextEngine.measureLineWidth(word), block.minContentSize().width(), 0.001);
            assertEquals(12, TextEngine.minContentWidth(RichText.ofSpans(List.of(icon))), 0.001);
        }
    }

    @Test
    void oversizedIconWithAccessibleFallbackRemainsOneObject() {
        var icon = new InlineContentSpan("coin", "[gold coin]", 24, InlineContentRenderer.NOOP);
        var text = RichText.ofSpans(List.of(new TextRun("A", null, 9), icon, new TextRun("Б", null, 9)));
        var lines = TextEngine.wrapLines(text, 10);
        assertEquals(List.of("A", "[gold coin]", "Б"), lines.stream().map(RichText::plainText).toList());
        assertSame(icon, lines.get(1).spans().get(0));
        assertEquals(24, TextEngine.measureLineWidth(lines.get(1)));
    }

    @Test
    void wrappingPreservesDistinctFacesExplicitSizeAndSurrogatePairs() {
        try (var fonts = new DefaultFontRegistry()) {
            var face = fonts.registerSystem("body", "SansSerif");
            var accent = fonts.registerSystem("accent", "Monospaced");
            var first = new TextRun("Купить ", face, 12);
            var second = new TextRun("Я😀ЯЯЯЯЯЯЯЯЯЯЯЯЯЯЯЯ", accent, 17, null, null, 0.08f, null, true);
            var text = RichText.ofSpans(List.of(first, second));
            float width = TextEngine.measureLineWidth(RichText.of("Купить", face, 12)) + 0.01f;
            var lines = TextEngine.wrapLines(text, width);
            assertEquals("Купить", lines.get(0).plainText());
            assertSame(face, lines.get(0).textRuns().get(0).font());
            var restored = new StringBuilder();
            for (var line : lines.subList(1, lines.size())) {
                assertTrue(TextEngine.measureLineWidth(line) <= width + 0.001f);
                assertFalse(Character.isLowSurrogate(line.plainText().charAt(0)));
                var run = line.inheritTextStyle(31f, null, null).textRuns().get(0);
                assertSame(accent, run.font());
                assertEquals(17, run.pixelSize());
                restored.append(run.text());
            }
            assertEquals(second.text(), restored.toString());
        }
    }

    private static final class Field extends TextField {
        float prefix(int offset) { return prefixWidth(offset); }
    }

    @Test
    void caretAndHitTestingFollowTheSameAdvancesAfterFontAndCaseChanges() {
        try (var fonts = new DefaultFontRegistry()) {
            var field = new Field();
            field.textPaddingX(0);
            field.style(s -> s.put(TEXT_TRACKING, 0.09f));
            for (var face : List.of(fonts.registerSystem("body", "SansSerif"), fonts.registerSystem("price", "Monospaced"))) {
                field.font(face, 16);
                for (var transform : TextTransform.values()) {
                    field.style(s -> s.put(TEXT_TRANSFORM, transform));
                    for (String value : List.of("Шi😀ßЖ", "Wi аа", "🇪🇺", "a".repeat(256), "")) {
                        field.text(value);
                        field.measure(new LayoutContext(4500, 40));
                        field.arrange(new MutableRect(0, 0, 4500, 40));
                        field.render(new DefaultRenderContext(new DrawList()));
                        for (int i = 0; i <= value.length(); ) {
                            var run = new TextRun(value.substring(0, i), face, 16, null, 0.09f, transform);
                            float expected = TextEngine.measureLineWidth(RichText.ofSpans(List.of(run)));
                            assertEquals(expected, field.prefix(i), 0.001, value);
                            field.handle(new PointerPressedEvent(field, expected, 10, expected, 10, 1, PointerButton.PRIMARY));
                            field.handle(new PointerReleasedEvent(field, expected, 10, expected, 10, 1, PointerButton.PRIMARY));
                            assertEquals(i, field.cursorIndex(), value);
                            if (i == value.length()) break;
                            i += Character.charCount(value.codePointAt(i));
                        }
                    }
                }
            }
        }
    }
}

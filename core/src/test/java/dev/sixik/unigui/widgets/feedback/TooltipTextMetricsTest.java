package dev.sixik.unigui.widgets.feedback;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.event.PointerEnteredEvent;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawCommandType;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.render.RenderBackend;
import dev.sixik.unigui.api.render.RenderTarget;
import dev.sixik.unigui.api.text.FontFace;
import dev.sixik.unigui.api.text.FontMetrics;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.widgets.containers.Box;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tooltip text must survive the difference between layout-time estimates and the font the backend really draws with.
 */
class TooltipTextMetricsTest {
    private static final float EPS = 0.001f;
    private static final float VERTICAL_PADDING = 8.0f;

    @Test
    void defaultText_matchesVanillaMetrics() {
        RichText text = RichText.plain("abcd");

        assertEquals(9.0f, TextEngine.lineHeight(text), EPS);
        assertEquals(24.0f, TextEngine.measureLineWidth(text), EPS);
        assertEquals(24.0f, TextEngine.measureLineWidth(text, VANILLA_FACE), EPS, "default text is drawn at scale 1");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "hint",
            "Drag the node by its header to move it across the canvas, hold shift to snap",
            "iiii llll iiii llll iiii llll iiii llll iiii llll iiii llll iiii llll iiii llll",
            "Wide @@@@@@ ~~~~~~ @@@@@@ ~~~~~~ @@@@@@ ~~~~~~ @@@@@@ ~~~~~~ @@@@@@ ~~~~~~ end",
            "漢字漢字漢字漢字漢字漢字漢字漢字漢字漢字漢字漢字漢字漢字漢字漢字漢字漢字漢字漢字漢字漢字漢字漢字漢字漢字"
    })
    void everyWrappedLine_isDrawnInsideTheTooltip(String text) {
        Box anchor = new Box();
        Tooltip tooltip = new Tooltip(anchor, text);
        OverlayLayer root = new OverlayLayer(new Box()).addOverlay(tooltip);
        root.applyQueuedMutations();
        root.measure(new LayoutContext(400.0f, 300.0f));
        root.arrange(new MutableRect(0.0f, 0.0f, 400.0f, 300.0f));
        anchor.handle(new PointerEnteredEvent(anchor, 1.0f, 1.0f, 1.0f, 1.0f, 0));

        assertDrawsWholeText(root, tooltip, text);

        // The next layout pass must keep the real font instead of falling back to the estimate.
        root.measure(new LayoutContext(400.0f, 300.0f));
        root.arrange(new MutableRect(0.0f, 0.0f, 400.0f, 300.0f));
        assertDrawsWholeText(root, tooltip, text);
    }

    private static void assertDrawsWholeText(OverlayLayer root, Tooltip tooltip, String text) {
        DrawList drawList = new DrawList();
        root.render(new DefaultRenderContext(drawList).backend(new VanillaBackend()));
        var lines = drawList.commands().stream()
                .filter(command -> command.type() == DrawCommandType.TEXT)
                .toList();

        String drawn = lines.stream().map(command -> command.richText().plainText()).collect(Collectors.joining());
        assertEquals(text.replace(" ", ""), drawn.replace(" ", ""));
        assertEquals(lines.size() * 9.0f + VERTICAL_PADDING, tooltip.layoutBounds().height(), EPS);
        float right = tooltip.layoutBounds().x() + tooltip.layoutBounds().width();
        for (var line : lines) {
            float width = TextEngine.measureLineWidth(line.richText(), VANILLA_FACE);
            assertTrue(line.bounds().x() + width <= right, "line must not stick out of the tooltip");
        }
    }

    /** Advances of the vanilla bitmap font at its native nine-pixel size. */
    private static final FontFace VANILLA_FACE = new FontFace() {
        @Override
        public String id() {
            return "vanilla-like";
        }

        @Override
        public FontMetrics metrics(float pixelSize) {
            float unit = pixelSize / 9.0f;
            return new FontMetrics(8.0f * unit, unit, 0.0f, 9.0f * unit);
        }

        @Override
        public float advance(int codePoint, float pixelSize) {
            float advance = switch (codePoint) {
                case 'i' -> 2.0f;
                case 'l' -> 3.0f;
                case ' ' -> 4.0f;
                case '@', '~' -> 7.0f;
                default -> codePoint > 0x2E80 ? 9.0f : 6.0f;
            };
            return advance / 9.0f * pixelSize;
        }
    };

    private static final class VanillaBackend implements RenderBackend {
        @Override
        public FontFace defaultTextFace() {
            return VANILLA_FACE;
        }

        @Override
        public float measureTextWidth(RichText text) {
            return TextEngine.measureLineWidth(text, VANILLA_FACE);
        }

        @Override
        public void beginFrame(FrameContext frame) {
        }

        @Override
        public void render(DrawList drawList, RenderTarget target) {
        }

        @Override
        public void endFrame() {
        }
    }
}

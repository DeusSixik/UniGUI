package dev.sixik.unigui.demo;

import dev.sixik.unigui.api.render.DrawCommandType;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.widgets.display.Label;

import static org.junit.jupiter.api.Assertions.assertTrue;

public final class LabelAssertions {
    private LabelAssertions() {
    }

    public static void assertFits(Label label) {
        var list = new DrawList();
        label.renderCached(new DefaultRenderContext(list));
        var bounds = label.layoutBounds();
        int lines = 0;
        for (var command : list.commands()) {
            if (command.type() != DrawCommandType.TEXT) continue;
            float width = command.richText() == null ? TextEngine.measureLineWidth(command.text())
                    : TextEngine.measureLineWidth(command.richText());
            assertTrue(command.bounds().x() + width <= bounds.right() + 0.01f, label.text());
            assertTrue(command.bounds().bottom() <= bounds.bottom() + 0.01f, label.text());
            lines++;
        }
        assertTrue(lines > 0, label.text());
    }
}

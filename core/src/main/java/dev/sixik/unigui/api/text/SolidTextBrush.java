package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.math.ColorView;

/**
 * Solid single-color text brush.
 *
 * <p>Useful where an API accepts a general {@link TextBrush}. For ordinary text it is usually
 * simpler to leave {@link TextRun#color()} or the widget paint color.</p>
 *
 * @param color immutable snapshot of the brush color
 */
@AiDoc(
        summary = "Solid single-color implementation of TextBrush.",
        purpose = "Fills text runs with a uniform color.",
        useWhen = {"Supplying a solid color brush to RichText."},
        related = {"TextBrush", "RichText"}
)
public record SolidTextBrush(ColorView color) implements TextBrush {
    public SolidTextBrush {
        color = TextBrush.snapshotOrWhite(color);
    }

    @Override
    public TextBrush copy() {
        return new SolidTextBrush(color);
    }
}
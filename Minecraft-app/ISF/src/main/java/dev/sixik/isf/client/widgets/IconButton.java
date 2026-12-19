package dev.sixik.isf.client.widgets;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.interaction.CompositeButton;

/** Кнопка каталога с одной иконкой или подписью-заглушкой. */
public final class IconButton extends CompositeButton {
    public IconButton() {
        super("");
    }

    public void icon(Widget icon) {
        replacePart(children().isEmpty() ? null : children().get(0), icon);
    }
}

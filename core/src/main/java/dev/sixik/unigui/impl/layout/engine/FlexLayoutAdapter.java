package dev.sixik.unigui.impl.layout.engine;

import dev.sixik.unigui.api.layout.*;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.layout.FlexLayoutEngine;

import java.util.List;

/**
 * Производственный адаптер для мигрированных flex-контейнеров.
 *
 * <p>Нейтральный к бэкенду путь LayoutNode/Taffy по-прежнему покрыт LayoutEngineSelfTest, но живой
 * путь виджетов использует специализированный flex-решатель, чтобы не перестраивать деревья узлов, карты и объекты
 * вывода на каждый кадр Minecraft.</p>
 */
public final class FlexLayoutAdapter {
    private FlexLayoutAdapter() {
    }

    public static LayoutSize measure(List<Widget> children,
                                     LayoutContext context,
                                     FlexDirection direction,
                                     FlexWrap wrap,
                                     float rowGap,
                                     float columnGap,
                                     LayoutStyle containerStyle) {
        return FlexLayoutEngine.measure(children, context, direction, wrap, rowGap, columnGap, containerStyle);
    }

    public static void arrange(List<Widget> children,
                               RectView bounds,
                               FlexDirection direction,
                               FlexWrap wrap,
                               float rowGap,
                               float columnGap,
                               LayoutStyle containerStyle,
                               float scale) {
        FlexLayoutEngine.arrange(children, bounds, direction, wrap, rowGap, columnGap, containerStyle, scale);
    }
}

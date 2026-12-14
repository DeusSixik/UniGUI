package dev.sixik.unigui.widgets.containers;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.layout.FlexDirection;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.layout.LayoutSize;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.impl.layout.engine.FlexLayoutAdapter;
import dev.sixik.unigui.xaml.XamlWidget;

/**
 * Flex-контейнер, настраиваемый через {@link dev.sixik.unigui.api.layout.LayoutStyle},
 * аналог CSS {@code display: flex}.
 *
 * <p>Направление по умолчанию — {@link FlexDirection#ROW}. В отличие от
 * {@link LinearBox} и {@link WrapPanel}, контейнер не хранит отдельные состояния
 * ориентации и spacing. Настраивайте {@code flexDirection}, {@code flexWrap},
 * {@code gap} и свойства выравнивания прямо через {@code layoutStyle()}.</p>
 */
@AiDoc(
        summary = "Flex container configured directly via LayoutStyle, equivalent to CSS display: flex.",
        purpose = "Provides full unconstrained flexbox layout without helper abstractions. Direction defaults to ROW.",
        useWhen = {
                "Require advanced flexbox properties (justifyContent, alignItems, alignContent, wrap) together.",
                "Build responsive adaptive layouts mimicking CSS flexbox specifications."
        },
        criticalRules = {
                "Direction defaults to FlexDirection.ROW.",
                "Configure spacing and flow directly through layoutStyle()."
        },
        related = {"LinearBox", "WrapPanel", "LayoutStyle"},
        examples = @AiDoc.Example(
                title = "Flex container setup",
                code = "FlexBox flex = new FlexBox();\nflex.layout(s -> s.justifyContent(Justify.SPACE_BETWEEN));"))
@WikiPage(
        title = "<key:flex.box.title>",
        slug = "flex-box",
        category = "<key:flex.box.category>",
        summary = "<key:flex.box.summary>",
        order = 70)
@WikiSection(title = "<key:flex.box.section.overview.title>",
        markdown = "<key:flex.box.section.overview.body>", order = 10)
@WikiExample(title = "<key:flex.box.example.advanced.title>",
        code = "<key:flex.box.example.advanced.code>", order = 10)
@WikiLink(label = "LayoutStyle", target = "page:layout-style")
@WikiLink(label = "LinearBox", target = "page:linear-box")
@XamlWidget("FlexBox")
public final class FlexBox extends PanelWidget {
    public static final String STYLE_TYPE = dev.sixik.unigui.api.style.StyleIds.Widget.FLEX_BOX;
    private float measuredScale = 1.0f;

    @WikiMethod(order = 10, title = "<key:flex.box.method.ctor.title>", summary = "<key:flex.box.method.ctor.summary>")
    @AiDoc(section = "Lifecycle", sectionOrder = 10, order = 10, summary = "Creates an unconstrained FlexBox with ROW direction.")
    public FlexBox() {
        layoutStyle().flexDirection(FlexDirection.ROW);
    }

    @Override
    public void measure(LayoutContext context) {
        if (visibility() == Visibility.COLLAPSED) {
            setDesiredSize(LayoutSize.ZERO);
            return;
        }
        applyQueuedMutations();
        measuredScale = context == null ? 1.0f : context.scale();
        var style = layoutStyle();
        LayoutSize measured = FlexLayoutAdapter.measure(children(), context,
                style.flexDirection(), style.flexWrap(), style.rowGap(), style.columnGap(), style);
        setDesiredSize(resolveDesiredSize(context, measured.width(), measured.height()));
    }

    @Override
    public void arrange(RectView bounds) {
        mutableLayoutBounds().set(bounds);
        if (visibility() == Visibility.COLLAPSED) return;
        applyQueuedMutations();
        var style = layoutStyle();
        FlexLayoutAdapter.arrange(children(), bounds,
                style.flexDirection(), style.flexWrap(), style.rowGap(), style.columnGap(), style, measuredScale);
    }
}

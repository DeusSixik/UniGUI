package dev.sixik.unigui.widgets.containers;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.style.StyleAnimationIds;
import dev.sixik.unigui.api.style.StyleIds;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.api.widget.visual.BackgroundKind;
import dev.sixik.unigui.api.widget.visual.Surface;
import dev.sixik.unigui.xaml.XamlWidget;

/**
 * Визуальный контейнер с фоном, текстурой, шейдером, рамкой, радиусом и дочерними виджетами.
 *
 * <p>Контейнер на базе {@link SurfacePanel}. Поверхность (фон, рамка, радиус,
 * theme/style pipeline) реализована в базовом классе через композируемый
 * {@link Surface}. Источник фона выбирается через {@link BackgroundKind} и может
 * переключаться стилем ({@code background.kind}), кодом или XML без смены
 * renderer-класса.</p>
 *
 * <p>Собственный {@link WidgetRender} заменяет поверхность и содержимое.
 * Затем общий проход рисует детей.</p>
 *
 * <pre>{@code
 * Box card = new Box()
 *         .backgroundVisible(true)
 *         .borderVisible(true)
 *         .radius(4.0f);
 * card.background(ColorView.ofHex("#14171C"));
 * card.addChild(content);
 * }</pre>
 *
 * @see Surface
 * @see BackgroundKind
 * @see WidgetRender
 * @see SurfaceWidget
 */
@AiDoc(
        summary = "Standard styled container combining background, texture, shader, border, radius, and child layout.",
        purpose = "Primary concrete component for rectangular visual surfaces (cards, panels, containers) in UniGUI.",
        useWhen = {
                "Wrap elements with a visual background, border, or corner radius.",
                "Build cards, dialog backgrounds, and decorated containers."
        },
        criticalRules = {
                "Inherits all SurfaceWidget chrome capabilities with surface rendering enabled by default.",
                "Children layout behaves as stack/overlay unless a specific layout is configured."
        },
        related = {"SurfaceWidget", "PanelWidget", "Border", "VBox"},
        examples = @AiDoc.Example(
                title = "Create a card",
                code = "Box card = new Box()\n        .background(ColorView.ofHex(\"#2F3136\"))\n        .radius(4.0f);"))
@WikiPage(
        title = "<key:box.title>",
        slug = "box",
        category = "<key:box.category>",
        summary = "<key:box.summary>",
        order = 30)
@WikiSection(title = "<key:box.section.overview.title>",
        markdown = "<key:box.section.overview.body>", order = 10)
@WikiExample(title = "<key:box.example.card.title>",
        code = "<key:box.example.card.code>", order = 10)
@WikiLink(label = "SurfaceWidget", target = "page:surface-widget")
@WikiLink(label = "Border", target = "page:border")
@XamlWidget("Box")
public class Box extends SurfacePanel<Box> implements ChildContainer {
    /**
     * Style type id для StylePack selector/binding.
     */
    public static final String STYLE_TYPE = StyleIds.Widget.BOX;

    /**
     * Создаёт пустой box с композируемой поверхностью.
     */
    @WikiMethod(order = 10, title = "<key:box.method.ctor.title>", summary = "<key:box.method.ctor.summary>")
    @AiDoc(section = "Lifecycle", sectionOrder = 10, order = 10, summary = "Creates an empty Box container with visual surface enabled.")
    public Box() {
    }

    @Override
    public void addChild(Widget child) {
        parts.add(child);
    }

    @Override
    public void insertChild(int index, Widget child) {
        parts.insert(index, child);
    }

    @Override
    public void removeChild(Widget child) {
        parts.remove(child);
    }

    @Override
    public void clearChildren() {
        parts.clear();
    }

    /**
     * Style property id, используемые поверхностью Box.
     */
    public static final class StyleProperties {
        public static final String BACKGROUND_KIND = StyleIds.Key.BACKGROUND_KIND;
        public static final String BACKGROUND_COLOR = StyleIds.Key.BACKGROUND_COLOR;
        public static final String BACKGROUND_TEXTURE = StyleIds.Key.BACKGROUND_TEXTURE;
        public static final String BACKGROUND_TEXTURE_TINT = StyleIds.Key.BACKGROUND_TEXTURE_TINT;
        public static final String BACKGROUND_TEXTURE_FIT = StyleIds.Key.BACKGROUND_TEXTURE_FIT;
        public static final String BACKGROUND_SHADER = StyleIds.Key.BACKGROUND_SHADER;
        public static final String BORDER_COLOR = StyleIds.Key.BORDER_COLOR;
        public static final String BORDER_WIDTH = StyleIds.Key.BORDER_WIDTH;
        public static final String RADIUS = StyleIds.Key.RADIUS;
        public static final String TRANSITION_DURATION = StyleIds.Key.TRANSITION_DURATION;
        public static final String TRANSITION_EASING = StyleIds.Key.TRANSITION_EASING;

        private StyleProperties() {
        }
    }

    /**
     * Animation property id для Box и его визуальной подложки.
     */
    public static final class AnimationProperties {
        public static final String BACKGROUND_COLOR = StyleAnimationIds.Property.BACKGROUND_COLOR;
        public static final String BACKGROUND_TEXTURE_TINT = StyleAnimationIds.Property.BACKGROUND_TEXTURE_TINT;
        public static final String BORDER_COLOR = StyleAnimationIds.Property.BORDER_COLOR;
        public static final String BORDER_WIDTH = StyleAnimationIds.Property.BORDER_WIDTH;
        public static final String RADIUS = StyleAnimationIds.Property.RADIUS;
        public static final String OPACITY = StyleAnimationIds.Property.OPACITY;
        public static final String SCALE = StyleAnimationIds.Property.SCALE;
        public static final String ROTATION_DEGREES = StyleAnimationIds.Property.ROTATION_DEGREES;
        public static final java.util.List<String> ALL = StyleAnimationIds.Property.BOX;

        private AnimationProperties() {
        }
    }
}

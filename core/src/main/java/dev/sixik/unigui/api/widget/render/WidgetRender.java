package dev.sixik.unigui.api.widget.render;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.widget.Widget;

import java.util.Objects;
import java.util.function.BiConsumer;

/**
 * Unified procedural renderer contract for a widget.
 *
 * <p>Replaces the entire family of typed renderer interfaces ({@code ButtonRenderer},
 * {@code CheckboxRenderer}, {@code SliderRenderer}, etc.): one interface and one method implemented
 * by all renderers. Instead of receiving a prebuilt state snapshot, the renderer receives the
 * widget itself and reads the needed data through its public getters; {@link DrawScope} provides
 * the transform, bounds binding, and {@link dev.sixik.unigui.api.render.RenderContext} (e.g., for
 * text measurement).</p>
 *
 * <p>Slot semantics are uniform across all widgets: a custom {@code WidgetRender} completely
 * replaces the widget's standard visuals (background + content). Child widgets are still rendered
 * by the framework after the renderer runs. If you want a custom background with standard content,
 * draw the chrome manually since all required data is public. Recipe for surfaces:</p>
 *
 * <pre>{@code
 * WidgetRender customChrome = (draw, widget) -> {
 *     SurfaceWidget<?> surface = (SurfaceWidget<?>) widget;
 *     SurfacePlans.defaultPlan(surface.surface().snapshot(surface.layoutBounds())).render(draw);
 *     WidgetsRender.button().render(draw, widget); // or custom content
 * };
 * }</pre>
 *
 * @see WidgetRenderRegistry
 * @see WidgetRole
 */
@AiDoc(
        summary = "Unified procedural renderer interface drawing any Widget into a DrawScope.",
        purpose = "Replaces legacy per-widget renderer interfaces with a single functional contract that reads public widget getters directly.",
        useWhen = {
                "Implementing custom widget visuals or registering renderers in WidgetRenderRegistry.",
                "Wrapping typed rendering safely via WidgetRender.of(Class, BiConsumer)."
        },
        criticalRules = {
                "Do not mutate layout, widget tree, or global UI state inside render(); only emit draw commands.",
                "A custom WidgetRender replaces the widget's entire visual output (background + content); child widgets still render afterwards."
        },
        related = {"WidgetRenderRegistry", "WidgetRole", "Widget", "DrawScope"}
)
@WikiPage(
        title = "WidgetRender",
        slug = "widget-render",
        category = "<key:widget.base.category>",
        summary = "<key:widget.render.summary>",
        order = 30)
@WikiSection(title = "<key:widget.render.section.overview.title>", markdown = "<key:widget.render.section.overview.body>", order = 10)
@WikiExample(title = "<key:widget.render.example.basic.title>", code = "<key:widget.render.example.basic.code>", order = 10)
@WikiLink(label = "WidgetRenderRegistry", target = "page:widget-render-registry")
@WikiLink(label = "DrawScope", target = "page:draw-scope")
@WikiLink(label = "WidgetBase", target = "page:widget-base")
@FunctionalInterface
public interface WidgetRender {
    /**
     * Creates a renderer that safely operates only on widgets of the specified type.
     *
     * <p>Replaces the static Java types of the removed {@code XxxRenderer} interfaces: an unrelated
     * widget is silently ignored instead of throwing {@link ClassCastException}. Use this helper
     * for all built-in and custom renderers.</p>
     *
     * @param type expected widget class
     * @param body drawing routine for the typed widget
     * @param <T>  widget type
     * @return type-checked renderer
     */
    static <T extends Widget> WidgetRender of(Class<T> type, BiConsumer<DrawScope, T> body) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(body, "body");
        return (draw, widget) -> {
            if (type.isInstance(widget)) {
                body.accept(draw, type.cast(widget));
            }
        };
    }

    /**
     * Draws the widget.
     *
     * <p>The renderer must not modify layout, the widget tree, or global UI state. Its sole task
     * is to emit draw commands into the scope. Read the widget; do not mutate it.</p>
     *
     * @param draw   current widget's draw scope
     * @param widget widget to draw
     */
    void render(DrawScope draw, Widget widget);

    /**
     * Returns the semantic role of this renderer for registry validation.
     *
     * @return widget role this renderer is intended for
     */
    default WidgetRole role() {
        return WidgetRole.UNSPECIFIED;
    }
}

package dev.sixik.unigui.api.widget;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.event.Event;
import dev.sixik.unigui.api.event.EventEmitter;
import dev.sixik.unigui.api.input.MouseCursor;
import dev.sixik.unigui.api.layout.LayoutConstraints;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.layout.LayoutSize;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.math.Transform;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.schema.WidgetSchema;
import dev.sixik.unigui.api.style.MutableStyle;
import dev.sixik.unigui.api.style.Style;
import dev.sixik.unigui.widgets.rendering.RenderToTexture;
import dev.sixik.unigui.xaml.UiDiagnostic;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.function.Consumer;

/**
 * Base contract for any element in the UI tree.
 *
 * <p>A widget participates simultaneously in several pipelines: layout, input, focus, style
 * resolution, animation/tick, and rendering. The interface intentionally does not dictate a
 * specific state storage implementation, but fixes the entry points invoked by the runtime each
 * frame.</p>
 *
 * <p>A typical lifecycle runs as follows:</p>
 *
 * <ul>
 *     <li>{@link #measure(LayoutContext)} computes the desired size;</li>
 *     <li>{@link #arrange(RectView)} stores the final bounds;</li>
 *     <li>{@link #handle(Event)} receives routed/direct input events;</li>
 *     <li>{@link #tick(FrameContext)} updates state, transitions, and timers;</li>
 *     <li>{@link #render(RenderContext)} emits draw commands.</li>
 * </ul>
 *
 * <p>State changes must mark the appropriate {@link InvalidationFlags}, allowing the runtime to
 * avoid recomputing layout or render caches unnecessarily.</p>
 */
@AiDoc(
        summary = "Root interface for all UI tree elements: defines the lifecycle, layout, input, style, and render contracts.",
        purpose = "Defines the pipeline entry points (measure -> arrange -> handle -> tick -> render) that the runtime calls each frame for every widget.",
        useWhen = {
                "Implement a new visual element by extending WidgetBase and overriding pipeline hooks.",
                "Traverse or inspect the UI tree via parent() and children().",
                "Subscribe to routed events through the inherited EventEmitter API.",
                "Programmatically invalidate layout or render state after a property change."
        },
        criticalRules = {
                "State changes must mark InvalidationFlags; the runtime skips recalculation of clean subtrees.",
                "measure() sets desiredSize(); arrange() applies final bounds; calling order matters.",
                "parent() returns null for root or not-yet-attached widgets.",
                "children() order defines layout/render order and hit-testing sequence.",
                "dispose() must release only resources the widget itself owns."
        },
        related = {"WidgetBase", "EventEmitter", "LayoutContext", "RenderContext", "FrameContext", "InvalidationFlags"},
        examples = {
                @AiDoc.Example(
                        title = "Subscribe to a click event",
                        order = 10,
                        code = "Widget button = ...;\nbutton.on(ButtonClickEvent.TYPE, e -> {\n    System.out.println(\"Clicked: \" + e.target().id());\n});"),
                @AiDoc.Example(
                        title = "Custom widget skeleton",
                        order = 20,
                        code = "public class MyWidget extends WidgetBase {\n    @Override\n    public void measure(LayoutContext ctx) {\n        setDesiredSize(100, 50);\n    }\n\n    @Override\n    public void render(RenderContext ctx) {\n        ctx.fillRect(layoutBounds(), 0xFFAABBCC);\n    }\n}")
        })
@WikiPage(
        title = "<key:widget.title>",
        slug = "widget",
        category = "<key:widget.category>",
        summary = "<key:widget.summary>",
        order = 10)
@WikiSection(title = "<key:widget.section.overview.title>", markdown = "<key:widget.section.overview.body>", order = 10)
@WikiSection(title = "<key:widget.section.lifecycle.title>", markdown = "<key:widget.section.lifecycle.body>", order = 20)
@WikiSection(title = "<key:widget.section.tree.title>", markdown = "<key:widget.section.tree.body>", order = 30)
@WikiSection(title = "<key:widget.section.style.title>", markdown = "<key:widget.section.style.body>", order = 40)
@WikiSection(title = "<key:widget.section.focus.title>", markdown = "<key:widget.section.focus.body>", order = 50)
@WikiSection(title = "<key:widget.section.invalidation.title>", markdown = "<key:widget.section.invalidation.body>", order = 60)
@WikiExample(title = "<key:widget.example.events.title>", code = "<key:widget.example.events.code>", order = 10)
@WikiExample(title = "<key:widget.example.skeleton.title>", code = "<key:widget.example.skeleton.code>", order = 20)
@WikiLink(label = "WidgetBase", target = "page:widget-base")
@WikiLink(label = "EventEmitter", target = "page:event-emitter")
@WikiLink(label = "LayoutStyle", target = "page:layout-style")
public interface Widget extends EventEmitter {
    /**
     * Returns the runtime context attached to this widget.
     *
     * @return UI context with dispatcher, input, theme, and debug services
     */
    @WikiMethod(section = "<key:widget.base.api.section.lifecycle>", sectionOrder = 60, order = 10,
            title = "<key:widget.method.ui_context.title>", summary = "<key:widget.method.ui_context.summary>")
    @WikiReturn("<key:widget.method.ui_context.return>")
    @AiDoc(section = "Hierarchy", sectionOrder = 10, order = 10, summary = "Returns runtime UIContext with dispatcher, theme, and input subsystems.")
    UIContext uiContext();

    /**
     * Returns the parent widget in the UI tree.
     *
     * @return parent, or {@code null} if the widget is the root or not yet attached to a tree
     */
    @WikiMethod(section = "<key:widget.base.api.section.lifecycle>", sectionOrder = 60, order = 20,
            title = "<key:widget.method.parent.title>", summary = "<key:widget.method.parent.summary>")
    @WikiReturn("<key:widget.method.parent.return>")
    @AiDoc(section = "Hierarchy", sectionOrder = 10, order = 20, summary = "Returns parent widget in UI tree, or null if root/detached.")
    Widget parent();

    /**
     * Returns the child widgets.
     *
     * <p>The list order typically matches the layout/render order and is used by the input pipeline
     * for hit testing. The returned list is not required to be mutable.</p>
     *
     * @return children of this widget in traversal order
     */
    @WikiMethod(section = "<key:widget.base.api.section.lifecycle>", sectionOrder = 60, order = 30,
            title = "<key:widget.method.children.title>", summary = "<key:widget.method.children.summary>")
    @WikiReturn("<key:widget.method.children.return>")
    @AiDoc(section = "Hierarchy", sectionOrder = 10, order = 30, summary = "Returns child widgets in layout/traversal order.")
    List<Widget> children();

    /**
     * Returns the runtime/editor id of the widget within the UI tree.
     *
     * @return id, or an empty string if no id is set
     */
    @WikiMethod(section = "<key:widget.base.api.section.identity>", sectionOrder = 10, order = 12,
            title = "<key:widget.method.get_id.title>", summary = "<key:widget.method.get_id.summary>")
    @WikiReturn("<key:widget.method.get_id.return>")
    @AiDoc(section = "Identity", sectionOrder = 10, order = 12, summary = "Returns widget identifier string.")
    default String id() {
        return "";
    }

    /**
     * Sets the runtime/editor id of the widget within the UI tree.
     *
     * @param id new id; implementations may normalize {@code null} to an empty string
     * @return this widget for fluent chaining
     */
    @WikiMethod(section = "<key:widget.base.api.section.identity>", sectionOrder = 10, order = 10,
            title = "<key:widget.method.id.title>", summary = "<key:widget.method.id.summary>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Identity", sectionOrder = 10, order = 10, summary = "Sets runtime identifier for hierarchy lookups and debugging.")
    default Widget id(@WikiParameter(description = "<key:widget.method.id.param.id>") String id) {
        return this;
    }

    /**
     * Returns the explicit style id assigned to the widget via the {@code style} attribute.
     *
     * @return style id, or an empty string
     */
    @WikiMethod(section = "<key:widget.base.api.section.identity>", sectionOrder = 10, order = 22,
            title = "<key:widget.method.get_style_id.title>", summary = "<key:widget.method.get_style_id.summary>")
    @WikiReturn("<key:widget.method.get_style_id.return>")
    @AiDoc(section = "Styling", sectionOrder = 20, order = 22, summary = "Returns style pack id assigned to this widget.")
    default String styleId() {
        return "";
    }

    /**
     * Sets the explicit style id assigned to the widget via the {@code style} attribute.
     *
     * @param styleId style id from Theme/StylePack
     * @return this widget for fluent chaining
     */
    @WikiMethod(section = "<key:widget.base.api.section.identity>", sectionOrder = 10, order = 20,
            title = "<key:widget.method.style_id.title>", summary = "<key:widget.method.style_id.summary>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Styling", sectionOrder = 20, order = 20, summary = "Sets style pack id for Theme resolution.")
    default Widget styleId(@WikiParameter(description = "<key:widget.method.style_id.param.style_id>") String styleId) {
        return this;
    }

    /**
     * Returns the widget's style classes in assignment order.
     *
     * @return read-only or snapshot list of classes
     */
    @WikiMethod(section = "<key:widget.base.api.section.identity>", sectionOrder = 10, order = 32,
            title = "<key:widget.method.get_style_classes.title>", summary = "<key:widget.method.get_style_classes.summary>")
    @WikiReturn("<key:widget.method.get_style_classes.return>")
    @AiDoc(section = "Styling", sectionOrder = 20, order = 32, summary = "Returns list of assigned style classes.")
    default List<String> styleClasses() {
        return List.of();
    }

    /**
     * Sets style classes using a single string separated by spaces or commas.
     *
     * @param styleClasses class string, e.g. {@code "primary compact"}
     * @return this widget for fluent chaining
     */
    @WikiMethod(section = "<key:widget.base.api.section.identity>", sectionOrder = 10, order = 30,
            title = "<key:widget.method.style_class.title>", summary = "<key:widget.method.style_class.summary>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Styling", sectionOrder = 20, order = 30, summary = "Sets space/comma separated style classes.")
    default Widget styleClass(@WikiParameter(description = "<key:widget.method.style_class.param.style_classes>") String styleClasses) {
        return this;
    }

    /**
     * Alias for {@link #styleClass(String)} where the plural name reads more naturally.
     *
     * @param styleClasses space- or comma-separated class string
     * @return this widget for fluent chaining
     */
    default Widget styleClasses(String styleClasses) {
        return styleClass(styleClasses);
    }

    /**
     * Adds a single style class.
     *
     * @param styleClass class id to add
     * @return this widget for fluent chaining
     */
    @WikiMethod(section = "<key:widget.base.api.section.identity>", sectionOrder = 10, order = 34,
            title = "<key:widget.method.add_style_class.title>", summary = "<key:widget.method.add_style_class.summary>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Styling", sectionOrder = 20, order = 34, summary = "Adds a style class.")
    default Widget addStyleClass(@WikiParameter(description = "<key:widget.method.add_style_class.param.style_class>") String styleClass) {
        return this;
    }

    /**
     * Removes a single style class.
     *
     * @param styleClass class id to remove
     * @return this widget for fluent chaining
     */
    @WikiMethod(section = "<key:widget.base.api.section.identity>", sectionOrder = 10, order = 36,
            title = "<key:widget.method.remove_style_class.title>", summary = "<key:widget.method.remove_style_class.summary>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Styling", sectionOrder = 20, order = 36, summary = "Removes a style class.")
    default Widget removeStyleClass(@WikiParameter(description = "<key:widget.method.remove_style_class.param.style_class>") String styleClass) {
        return this;
    }

    /**
     * Checks whether a style class is present.
     *
     * @param styleClass class id to check
     * @return {@code true} if the class is assigned to the widget
     */
    default boolean hasStyleClass(String styleClass) {
        return false;
    }

    /**
     * Appends inline visual style declarations to this widget.
     *
     * <p>Declarations are merged with any existing inline style and take precedence over theme
     * values. A string without a colon is treated as a reference to {@link #styleId(String)} for
     * compatibility with shorthand style references.</p>
     *
     * @param declarations style declarations, e.g. {@code "background: #7a1f1f; radius: 8;"}
     * @return this widget
     */
    default Widget style(String declarations) {
        return this;
    }

    /**
     * Mutates the same inline style set with compile-time checked typed keys.
     *
     * @param update style configuration callback
     * @return this widget
     */
    default Widget style(Consumer<MutableStyle> update) {
        return this;
    }

    /**
     * Clears inline declarations added via {@link #style(String)} and {@link #style(Consumer)}.
     * The global theme, component defaults, and parent-assigned local styles remain active.
     *
     * @return this widget
     */
    default Widget styleClear() {
        return this;
    }

    /**
     * @return diagnostics collected while parsing inline style declarations
     */
    default List<UiDiagnostic> styleDiagnostics() {
        return List.of();
    }

    /**
     * Returns the current widget bounds after layout.
     *
     * @return arranged bounds in the parent/root coordinate space used by the implementation
     */
    @WikiMethod(section = "<key:widget.base.api.section.layout>", sectionOrder = 20, order = 10,
            title = "<key:widget.method.layout_bounds.title>", summary = "<key:widget.method.layout_bounds.summary>")
    @WikiReturn("<key:widget.base.method.layout_bounds.return>")
    @AiDoc(section = "Layout", sectionOrder = 30, order = 10, summary = "Returns arranged layout bounds rectangle.")
    RectView layoutBounds();

    /**
     * Returns the size the widget requested from the layout system during the last measure pass.
     *
     * @return desired size, or {@link LayoutSize#ZERO} if the widget has not been measured yet
     */
    @WikiMethod(section = "<key:widget.base.api.section.layout>", sectionOrder = 20, order = 20,
            title = "<key:widget.method.desired_size.title>", summary = "<key:widget.method.desired_size.summary>")
    @WikiReturn("<key:widget.base.method.desired_size.return>")
    @AiDoc(section = "Layout", sectionOrder = 30, order = 20, summary = "Returns desired size from most recent measure pass.")
    default LayoutSize desiredSize() {
        return LayoutSize.ZERO;
    }

    /**
     * Measures the minimum content size (collapsed as tightly as possible without loss).
     *
     * <p>The default implementation measures the widget with zero available space on the main axis.
     * Widgets with non-trivial content (such as text) override this more accurately. Calling this
     * overwrites {@link #desiredSize()}, so a regular {@code measure} pass is required afterwards.</p>
     *
     * @return minimum content size
     */
    default LayoutSize minContentSize() {
        measure(new LayoutContext(0.0f, Float.POSITIVE_INFINITY));
        return desiredSize();
    }

    /**
     * Measures minimum content size with the platform scale from the current layout pass.
     *
     * @param context layout constraints and platform scale
     * @return minimum content size
     */
    default LayoutSize minContentSize(LayoutContext context) {
        float scale = context == null ? 1.0f : context.scale();
        measure(new LayoutContext(0.0f, Float.POSITIVE_INFINITY, scale));
        return desiredSize();
    }

    /**
     * Measures the maximum content size (without line wrapping or shrinking).
     *
     * <p>Calling this overwrites {@link #desiredSize()}, so a regular {@code measure} pass is
     * required afterwards.</p>
     *
     * @return maximum content size
     */
    default LayoutSize maxContentSize() {
        measure(new LayoutContext(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY));
        return desiredSize();
    }

    /**
     * Measures maximum content size with the platform scale from the current layout pass.
     *
     * @param context layout constraints and platform scale
     * @return maximum content size
     */
    default LayoutSize maxContentSize(LayoutContext context) {
        float scale = context == null ? 1.0f : context.scale();
        measure(new LayoutContext(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, scale));
        return desiredSize();
    }

    /**
     * Returns the content baseline for baseline alignment.
     *
     * <p>Distance from the cross-start edge of the border box to the baseline of the first line.
     * {@code NaN} indicates no baseline (excluded from baseline alignment). In the current version
     * this is considered only in row directions where the cross axis is vertical.</p>
     *
     * @return baseline in pixels, or {@code NaN}
     */
    default float contentBaseline() {
        return Float.NaN;
    }

    /**
     * Returns the transform applied during rendering and hit testing.
     *
     * @return current widget transform
     */
    Transform transform();

    /**
     * Returns the invalidation flags of the widget itself.
     *
     * @return bitmask of {@link InvalidationFlags}
     */
    @WikiMethod(section = "<key:widget.base.api.section.lifecycle>", sectionOrder = 60, order = 40,
            title = "<key:widget.method.invalidation_flags.title>", summary = "<key:widget.method.invalidation_flags.summary>")
    @WikiReturn("<key:widget.base.method.invalidation_flags.return>")
    @AiDoc(section = "Lifecycle", sectionOrder = 50, order = 40, summary = "Returns active bitmask of dirty invalidation flags.")
    int invalidationFlags();

    /**
     * Returns the widget's legacy layout constraints.
     *
     * @return constraints, or {@link LayoutConstraints#DEFAULT}
     */
    default LayoutConstraints layoutConstraints() {
        return LayoutConstraints.DEFAULT;
    }

    /**
     * Returns the widget's visibility mode.
     *
     * @return visibility mode
     */
    @WikiMethod(section = "<key:widget.base.api.section.state>", sectionOrder = 40, order = 10,
            title = "<key:widget.method.get_visibility.title>", summary = "<key:widget.method.get_visibility.summary>")
    @WikiReturn("<key:widget.base.method.get_visibility.return>")
    @AiDoc(section = "State", sectionOrder = 40, order = 10, summary = "Returns current Visibility mode (VISIBLE, HIDDEN, COLLAPSED).")
    default Visibility visibility() {
        return Visibility.VISIBLE;
    }

    /**
     * Checks whether the widget should be rendered and participate in input.
     *
     * @return {@code true} only for {@link Visibility#VISIBLE}
     */
    @WikiMethod(section = "<key:widget.base.api.section.state>", sectionOrder = 40, order = 12,
            title = "<key:widget.method.visible.title>", summary = "<key:widget.method.visible.summary>")
    @WikiReturn("<key:widget.base.method.get_visible.return>")
    @AiDoc(section = "State", sectionOrder = 40, order = 12, summary = "Checks if widget is VISIBLE.")
    default boolean visible() {
        return visibility() == Visibility.VISIBLE;
    }

    /**
     * Checks whether the widget is available for user interaction.
     *
     * @return {@code true} if input/focus events should not be ignored due to a disabled state
     */
    @WikiMethod(section = "<key:widget.base.api.section.state>", sectionOrder = 40, order = 14,
            title = "<key:widget.method.enabled.title>", summary = "<key:widget.method.enabled.summary>")
    @WikiReturn("<key:widget.base.method.get_enabled.return>")
    @AiDoc(section = "State", sectionOrder = 40, order = 14, summary = "Checks if widget is enabled for interaction.")
    default boolean enabled() {
        return true;
    }

    /**
     * Checks whether the pointer is currently over the widget.
     *
     * @return {@code true} if the hover manager treats this widget as the active hover target
     */
    @WikiMethod(section = "<key:widget.base.api.section.state>", sectionOrder = 40, order = 16,
            title = "<key:widget.method.hovered.title>", summary = "<key:widget.method.hovered.summary>")
    @WikiReturn("<key:widget.base.method.hovered.return>")
    @AiDoc(section = "State", sectionOrder = 40, order = 16, summary = "Checks if pointer is hovering over this widget.")
    default boolean hovered() {
        return false;
    }

    /**
     * Returns the mouse cursor to display at the specified local point within the widget.
     *
     * @param localX X in widget-local coordinates
     * @param localY Y in widget-local coordinates
     * @return cursor for the given point
     */
    default MouseCursor mouseCursorAt(float localX, float localY) {
        return MouseCursor.DEFAULT;
    }

    /**
     * Cursor that the widget forces onto child widgets under the pointer.
     *
     * <p>{@link #mouseCursorAt} is queried only on the deepest widget under the cursor, so a
     * container whose "frame" is covered by children (a window edge beneath a docking area, or a
     * resize handle beneath content) cannot show its own cursor otherwise. This hook lets it do so:
     * the ancestor closest to the widget under the cursor returning a non-null cursor wins.</p>
     *
     * @param rootX pointer X in root coordinates
     * @param rootY pointer Y in root coordinates
     * @return cursor override, or {@code null} if the widget does not impose one
     */
    default MouseCursor mouseCursorOverrideAt(float rootX, float rootY) {
        return null;
    }

    /**
     * Checks whether the widget can receive keyboard focus.
     *
     * @return {@code true} if the focus manager may select this widget
     */
    @WikiMethod(section = "<key:widget.base.api.section.state>", sectionOrder = 40, order = 20,
            title = "<key:widget.method.focusable.title>", summary = "<key:widget.method.focusable.summary>")
    @WikiReturn("<key:widget.base.method.get_focusable.return>")
    @AiDoc(section = "State", sectionOrder = 40, order = 20, summary = "Checks if widget can receive keyboard focus.")
    default boolean focusable() {
        return false;
    }

    /**
     * Checks whether the widget establishes a separate focus scope.
     *
     * @return {@code true} if descendants should be traversed as a distinct focus scope
     */
    default boolean focusScope() {
        return false;
    }

    /**
     * Returns the focus traversal order.
     *
     * @return numeric priority; lower values typically come first
     */
    default int focusOrder() {
        return 0;
    }

    /**
     * Checks whether the widget limits the scope of local styles.
     *
     * @return {@code true} if local styles should not leak outside this subtree
     */
    default boolean styleScope() {
        return false;
    }

    /**
     * Returns the local style for the specified widget type.
     *
     * <p>Local styles allow a container to override the visual preset of descendants without
     * mutating the global Theme. If no style is found, {@link Style#EMPTY} should be returned.</p>
     *
     * @param widgetType widget style type, e.g. {@code Button.STYLE_TYPE}
     * @return local style, or {@link Style#EMPTY}
     */
    default Style localStyle(String widgetType) {
        return Style.EMPTY;
    }

    /**
     * Returns the widget's own inline style (set via {@code style(...)}).
     *
     * <p>Unlike {@link #localStyle(String)}, an inline style <b>does not cascade</b> to
     * descendants: it applies only to this widget and has the highest priority among style layers.
     * To change descendants' styles, use {@code localStyle(widgetType, style)}.</p>
     *
     * @return inline style, or {@link Style#EMPTY}
     */
    default Style inlineStyle() {
        return Style.EMPTY;
    }

    /**
     * Returns the aggregated invalidation flags of this widget and its descendants.
     *
     * @return bitmask of the current subtree
     */
    default int subtreeInvalidationFlags() {
        int flags = invalidationFlags();
        for (Widget child : children()) {
            flags |= child.subtreeInvalidationFlags();
        }
        return flags;
    }

    /**
     * Marks part of the widget's state as requiring recalculation or redraw.
     *
     * @param flags bitmask of {@link InvalidationFlags}
     */
    @WikiMethod(section = "<key:widget.base.api.section.lifecycle>", sectionOrder = 60, order = 42,
            title = "<key:widget.method.invalidate.title>", summary = "<key:widget.method.invalidate.summary>")
    @AiDoc(section = "Lifecycle", sectionOrder = 50, order = 42, summary = "Marks invalidation flags (VISUAL, LAYOUT, HIERARCHY, etc.).")
    void invalidate(@WikiParameter(description = "<key:widget.method.invalidate.param.flags>") int flags);

    /**
     * Clears the specified invalidation flags after a successful update.
     *
     * @param flags bitmask that has been processed by the runtime
     */
    @WikiMethod(section = "<key:widget.base.api.section.lifecycle>", sectionOrder = 60, order = 44,
            title = "<key:widget.method.clear_invalidation.title>", summary = "<key:widget.method.clear_invalidation.summary>")
    @AiDoc(section = "Lifecycle", sectionOrder = 50, order = 44, summary = "Clears processed invalidation flags.")
    void clearInvalidation(@WikiParameter(description = "<key:widget.method.clear_invalidation.param.flags>") int flags);

    /**
     * Measures the widget's desired size under the given layout context.
     *
     * @param context constraints, scale, and metadata of the layout pass
     */
    @WikiMethod(section = "<key:widget.base.api.section.layout>", sectionOrder = 20, order = 30,
            title = "<key:widget.method.measure.title>", summary = "<key:widget.method.measure.summary>")
    @AiDoc(section = "Layout", sectionOrder = 30, order = 30, summary = "Measures widget desired size under given layout constraints.")
    void measure(@WikiParameter(description = "<key:widget.method.measure.param.context>") LayoutContext context);

    /**
     * Measures the widget while skipping repeated calls on a clean subtree.
     *
     * <p>The default implementation keeps the standard behavior. {@code WidgetBase} overrides this
     * method and skips re-measuring if the subtree is clean and the context matches the last
     * measurement.</p>
     *
     * @param context constraints, scale, and metadata of the layout pass
     */
    default void measureCached(LayoutContext context) {
        measure(context);
    }

    /**
     * Positions the widget within the computed bounds and updates layout state.
     *
     * @param bounds final rectangle for the widget
     */
    @WikiMethod(section = "<key:widget.base.api.section.layout>", sectionOrder = 20, order = 40,
            title = "<key:widget.method.arrange.title>", summary = "<key:widget.method.arrange.summary>")
    @AiDoc(section = "Layout", sectionOrder = 30, order = 40, summary = "Positions and dimensions widget in assigned layout rectangle.")
    void arrange(@WikiParameter(description = "<key:widget.method.arrange.param.bounds>") RectView bounds);

    /**
     * Draws the widget into the current render context.
     *
     * @param context frame render context
     */
    @WikiMethod(section = "<key:widget.base.api.section.render>", sectionOrder = 50, order = 10,
            title = "<key:widget.method.render.title>", summary = "<key:widget.method.render.summary>")
    @AiDoc(section = "Render", sectionOrder = 60, order = 10, summary = "Draws widget into active render context.")
    void render(@WikiParameter(description = "<key:widget.method.render.param.context>") RenderContext context);

    /**
     * Renders the widget via a retained fragment if the implementation supports such caching.
     *
     * <p>The default implementation keeps the standard behavior. {@code WidgetBase} overrides this
     * method and reuses commands for a stable widget.</p>
     *
     * @param context render context for the current frame
     */
    default void renderCached(RenderContext context) {
        render(context);
    }

    /**
     * Processes an incoming UI event.
     *
     * @param event event from the input/runtime pipeline
     */
    @WikiMethod(section = "<key:widget.base.api.section.lifecycle>", sectionOrder = 60, order = 50,
            title = "<key:widget.method.handle.title>", summary = "<key:widget.method.handle.summary>")
    @AiDoc(section = "Events", sectionOrder = 70, order = 10, summary = "Dispatches or consumes incoming UI event.")
    void handle(@WikiParameter(description = "<key:widget.method.handle.param.event>") Event event);

    /**
     * Updates the widget's state on each frame.
     *
     * @param frame snapshot of the current frame
     */
    @WikiMethod(section = "<key:widget.base.api.section.lifecycle>", sectionOrder = 60, order = 60,
            title = "<key:widget.method.tick.title>", summary = "<key:widget.method.tick.summary>")
    @AiDoc(section = "Lifecycle", sectionOrder = 50, order = 60, summary = "Updates per-frame state, timers, and animations.")
    default void tick(@WikiParameter(description = "<key:widget.method.tick.param.frame>") FrameContext frame) {
    }

    /**
     * Releases widget resources before removal from the UI tree.
     *
     * <p>This method must release only resources owned by the widget itself. Global renderers,
     * shared texture/font caches, and registries are cleaned up by their own owners.</p>
     */
    @WikiMethod(section = "<key:widget.base.api.section.lifecycle>", sectionOrder = 60, order = 70,
            title = "<key:widget.method.dispose.title>", summary = "<key:widget.method.dispose.summary>")
    @AiDoc(section = "Lifecycle", sectionOrder = 50, order = 70, summary = "Releases widget-owned resources prior to removal.")
    default void dispose() {
    }

    /**
     * {@link dev.sixik.unigui.api.schema.WidgetSchemaTypes}
     */
    default @NotNull WidgetSchema.ResultData saveWidget(@NotNull WidgetSchema schema) {
        return schema.save(this);
    }

    /**
     * {@link dev.sixik.unigui.api.schema.WidgetSchemaTypes}
     */
    static @NotNull Widget loadWidget(@NotNull Object input, @NotNull WidgetSchema schema) {
        return schema.load(input);
    }

    default RenderToTexture renderToTexture() {
        return new RenderToTexture(this);
    }
}

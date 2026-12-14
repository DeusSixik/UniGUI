package dev.sixik.unigui.api.layout;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.widgets.core.Orientation;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Set of rules used by a parent to compute a widget's size and position.
 *
 * <p>Layout is the automatic placement of UI elements. Instead of manually assigning
 * screen coordinates to every widget, you describe relationships between a widget and
 * its parent: desired size, spacing, ability to claim free space, and alignment. When
 * content or the parent size changes, layout recalculates child bounds.</p>
 *
 * <p>Styles are typically configured directly on a widget:</p>
 *
 * <pre>{@code
 * button.layout(style -> style
 *         .width(120.0f)       // width of 120 UI pixels
 *         .height(32.0f)       // height of 32 UI pixels
 *         .flexNone());        // do not grow or shrink via flex rules
 * }</pre>
 *
 * <p>A few basic concepts are helpful when reading the remaining examples:</p>
 * <ul>
 *     <li><b>Parent</b> — the container that arranges a widget; <b>child</b> —
 *         a widget inside the container.</li>
 *     <li><b>Preferred size</b> — the size a widget requests from layout.
 *         It is not always the final size: parent constraints, flex distribution,
 *         and min/max bounds can change it.</li>
 *     <li><b>{@code auto}</b> — asks layout to determine the size from content
 *         or available space. It is not synonymous with 100%.</li>
 *     <li><b>Flex container</b> — a container that places children sequentially in a row
 *         or column. Its direction defines the main axis: width for {@link FlexDirection#ROW},
 *         height for {@link FlexDirection#COLUMN}. The perpendicular direction is the cross axis.</li>
 *     <li><b>Free space</b> — the portion of the parent's size remaining after
 *         placing children's base sizes and gaps. {@code flexGrow} divides this space
 *         among children as a weight, while {@code flexShrink} defines who yields
 *         space when there is not enough of it.</li>
 * </ul>
 *
 * <p>Outer {@link #margin(EdgeInsets) margin} separates a widget from its siblings.
 * Inner {@link #padding(EdgeInsets) padding} offsets a widget's content from its edges.
 * These insets affect placement inside the container, but do not move the parent container itself.</p>
 *
 * <p>Example: a header preserves its height while the content area claims the remaining
 * column height and scrolls on overflow:</p>
 *
 * <pre>{@code
 * VBox root = new VBox();
 * header.layout(style -> style.height(24.0f).flexNone());
 * body.layout(style -> style.expand().overflowY(Overflow.AUTO));
 * root.addChild(header);
 * root.addChild(body);
 * }</pre>
 *
 * <p>Commonly used shortcuts: {@link #fixed(float, float)} sets a size that flex does not alter;
 * {@link #fill()} requests 100% width and height; {@link #expand()} claims free space only along
 * the parent's main axis; {@link #center()} centers a container's children. These methods are not interchangeable.</p>
 *
 * <p>The API uses familiar CSS concepts, but does not promise full CSS compatibility.
 * Differences and limitations of specific properties are documented next to their methods.</p>
 *
 * @see SizeValue
 * @see FlexDirection
 * @see Align
 * @see Justify
 * @see PositionType
 */
@AiDoc(
        summary = "Fluent rules used by the layout system to measure and place a widget.",
        purpose = "Defines size requests, spacing, flex/grid layout, positioning, and overflow without manually calculating screen coordinates.",
        useWhen = {
                "Configure a widget through `widget.layout(style -> ...)`.",
                "Implement a custom container or update several layout properties as one batch."
        },
        criticalRules = {
                "`width` and `height` are requested sizes, not guaranteed final sizes: the parent, flex/grid rules, and min/max constraints may change them.",
                "`fill()` requests 100% width and height; `expand()` takes remaining space only on the flex parent's main axis.",
                "`margin` is outside the widget and separates it from siblings; `padding` is inside and reduces content space.",
                "Grow/shrink are flex-distribution weights, not percentages or standalone dimensions.",
                "`justifyContent` works on the main axis, `alignItems` on the cross axis; `alignContent` matters only when wrapping creates multiple lines.",
                "Grid track placement coordinates are 1-based (`gridColumn(1, 1)`); non-positive values (`0` or less) trigger automatic placement.",
                "`PositionType.ABSOLUTE` removes the widget from flex/grid flow; position it using `left`, `top`, `right`, `bottom`, or `inset`.",
                "In this implementation `PositionType.FIXED` is relative to the nearest layout host, not the screen or window.",
                "`update(style -> ...)` batches multiple property changes to emit a single notification upon completion.",
                "The CSS-like properties are a UniGUI layout subset and do not promise full CSS compatibility."
        },
        related = {"WidgetBase", "SizeValue", "EdgeInsets", "GridTrack", "FlexDirection", "PositionType"},
        examples = {
                @AiDoc.Example(
                        title = "Fixed header and expanding content",
                        order = 10,
                        code = """
                                VBox root = new VBox();
                                Label header = new Label("Files");
                                VBox content = new VBox();
                                
                                header.layout(style -> style.height(24.0f).flexNone());
                                content.layout(style -> style.expand().padding(12.0f));
                                root.addChild(header);
                                root.addChild(content);
                                """),
                @AiDoc.Example(
                        title = "Grid with fixed and flexible columns",
                        order = 20,
                        code = """
                                LayoutStyle grid = new LayoutStyle()
                                        .gridTemplateColumns(GridTrack.px(96.0f), GridTrack.fr(1.0f))
                                        .gridAutoRowsOf(GridTrack.auto())
                                        .gap(8.0f, 12.0f);
                                """)
        })
@WikiPage(
        title = "<key:layout.style.title>",
        slug = "layout-style",
        category = "<key:layout.style.category>",
        summary = "<key:layout.style.summary>",
        order = 20)
@WikiSection(
        title = "<key:layout.style.section.overview.title>",
        markdown = "<key:layout.style.section.overview.body>",
        order = 10)
@WikiSection(
        title = "<key:layout.style.section.size.title>",
        markdown = "<key:layout.style.section.size.body>",
        order = 20)
@WikiSection(
        title = "<key:layout.style.section.spacing.title>",
        markdown = "<key:layout.style.section.spacing.body>",
        order = 30)
@WikiSection(
        title = "<key:layout.style.section.flex.title>",
        markdown = "<key:layout.style.section.flex.body>",
        order = 40)
@WikiSection(
        title = "<key:layout.style.section.grid.title>",
        markdown = "<key:layout.style.section.grid.body>",
        order = 50)
@WikiSection(
        title = "<key:layout.style.section.update.title>",
        markdown = "<key:layout.style.section.update.body>",
        order = 60)
@WikiExample(
        title = "<key:layout.style.example.panel.title>",
        code = "<key:layout.style.example.panel.code>",
        order = 10)
@WikiExample(
        title = "<key:layout.style.example.grid.title>",
        code = "<key:layout.style.example.grid.code>",
        order = 20)
public final class LayoutStyle {
    /**
     * Callback that notifies the owner when layout rules change.
     */
    private Runnable onChanged;
    /**
     * Nesting depth of batched updates.
     */
    private int updateDepth;
    /**
     * Flag for a deferred notification until the batched update completes.
     */
    private boolean pendingChange;

    /**
     * Widget participation mode in the layout flow.
     */
    private PositionType position = PositionType.RELATIVE;
    /**
     * Desired width; {@code auto} means sized by content or parent.
     */
    private SizeValue width = SizeValue.auto();
    /**
     * Desired height; {@code auto} means sized by content or parent.
     */
    private SizeValue height = SizeValue.auto();
    /**
     * Minimum width; defaults to no constraint other than zero.
     */
    private SizeValue minWidth = SizeValue.px(0.0f);
    /**
     * Minimum height; defaults to no constraint other than zero.
     */
    private SizeValue minHeight = SizeValue.px(0.0f);
    /**
     * Maximum width; {@code auto} means no upper bound.
     */
    private SizeValue maxWidth = SizeValue.auto();
    /**
     * Maximum height; {@code auto} means no upper bound.
     */
    private SizeValue maxHeight = SizeValue.auto();
    /**
     * Fixed outer margins around the widget in UI pixels.
     */
    private EdgeInsets margin = EdgeInsets.ZERO;
    /**
     * Margin sides allowed to absorb free space.
     */
    private AutoMargins marginAuto = AutoMargins.NONE;
    /**
     * Inner padding between container edges and content in UI pixels.
     */
    private EdgeInsets padding = EdgeInsets.ZERO;
    /**
     * Rule for handling content overflowing the left or right edge.
     */
    private Overflow overflowX = Overflow.VISIBLE;
    /**
     * Rule for handling content overflowing the top or bottom edge.
     */
    private Overflow overflowY = Overflow.VISIBLE;
    /**
     * Main axis direction of the flex container.
     */
    private FlexDirection flexDirection = FlexDirection.COLUMN;
    /**
     * Controls whether flex container children wrap onto additional rows or columns.
     */
    private FlexWrap flexWrap = FlexWrap.NOWRAP;
    /**
     * Spacing between rows/lines in UI pixels.
     */
    private float rowGap;
    /**
     * Spacing between columns/items in a row in UI pixels.
     */
    private float columnGap;
    /**
     * Weight for claiming free space along the main axis; not a percentage.
     */
    private float flexGrow;
    /**
     * Weight for yielding space when main-axis space is insufficient.
     */
    private float flexShrink;
    /**
     * Base size before applying flexGrow/flexShrink.
     */
    private SizeValue flexBasis = SizeValue.auto();
    /**
     * Additional ordering among siblings; lower values are placed earlier.
     */
    private int order;
    /**
     * Desired width-to-height ratio, or {@code NaN} if unset.
     */
    private float aspectRatio = Float.NaN;
    /**
     * Explicit grid column track template.
     */
    private List<GridTrack> gridTemplateColumns = List.of();
    /**
     * Explicit grid row track template.
     */
    private List<GridTrack> gridTemplateRows = List.of();
    /**
     * Track templates for columns created automatically by the grid.
     */
    private List<GridTrack> gridAutoColumns = List.of();
    /**
     * Track templates for rows created automatically by the grid.
     */
    private List<GridTrack> gridAutoRows = List.of();
    /**
     * Direction for auto-placing grid children.
     */
    private GridAutoFlow gridAutoFlow = GridAutoFlow.ROW;
    /**
     * Starting grid column for a child; non-positive values mean automatic placement.
     */
    private int gridColumnStart;
    /**
     * Number of grid columns spanned by a child.
     */
    private int gridColumnSpan = 1;
    /**
     * Starting grid row for a child; non-positive values mean automatic placement.
     */
    private int gridRowStart;
    /**
     * Number of grid rows spanned by a child.
     */
    private int gridRowSpan = 1;
    /**
     * Draw and hit-test order relative to siblings.
     */
    private int zIndex;
    /**
     * Cross-axis alignment of flex container children.
     */
    private Align alignItems = Align.STRETCH;
    /**
     * Alignment override for a single child within its parent.
     */
    private Align alignSelf = Align.AUTO;
    /**
     * Distribution of multiple flex lines along the cross axis.
     */
    private AlignContent alignContent = AlignContent.STRETCH;
    /**
     * Legacy horizontal slot alignment.
     */
    private Alignment horizontalAlignment = Alignment.STRETCH;
    /**
     * Legacy vertical slot alignment.
     */
    private Alignment verticalAlignment = Alignment.STRETCH;
    /**
     * Distribution of flex container children along the main axis.
     */
    private Justify justifyContent = Justify.START;
    /**
     * Offset from the parent's left edge for absolute/relative positioning.
     */
    private SizeValue left = SizeValue.auto();
    /**
     * Offset from the parent's top edge for absolute/relative positioning.
     */
    private SizeValue top = SizeValue.auto();
    /**
     * Offset from the parent's right edge for absolute/relative positioning.
     */
    private SizeValue right = SizeValue.auto();
    /**
     * Offset from the parent's bottom edge for absolute/relative positioning.
     */
    private SizeValue bottom = SizeValue.auto();

    /**
     * Creates a style with initial layout rules.
     *
     * <p>By default, a widget remains in normal child flow, requests {@code auto} size,
     * does not grow or shrink automatically, and flex container children stretch across the main axis.</p>
     */
    public LayoutStyle() {
    }

    /**
     * Creates a style and sets the callback invoked when layout properties change.
     *
     * @param onChanged layout invalidation callback; may be {@code null}
     */
    public LayoutStyle(Runnable onChanged) {
        this.onChanged = onChanged;
    }

    private static SizeValue fromLayoutFloat(float value) {
        return LayoutConstraints.isAuto(value) ? SizeValue.auto() : SizeValue.px(value);
    }

    private static SizeValue fromMaximumLayoutFloat(float value) {
        return Float.isFinite(value) ? SizeValue.px(value) : SizeValue.auto();
    }

    private static Align commonAlignment(Alignment horizontal, Alignment vertical) {
        if (horizontal != vertical) return Align.AUTO;
        return switch (horizontal == null ? Alignment.STRETCH : horizontal) {
            case START -> Align.START;
            case CENTER -> Align.CENTER;
            case END -> Align.END;
            case BASELINE -> Align.BASELINE;
            case STRETCH -> Align.AUTO;
        };
    }

    private static Alignment toLegacyAlignment(Align align) {
        return switch (align == null ? Align.AUTO : align) {
            case START -> Alignment.START;
            case CENTER -> Alignment.CENTER;
            case END -> Alignment.END;
            case BASELINE -> Alignment.BASELINE;
            case AUTO, STRETCH -> Alignment.STRETCH;
        };
    }

    private static float sanitize(float value) {
        return Float.isFinite(value) ? Math.max(0.0f, value) : 0.0f;
    }

    /**
     * Replaces the callback notified when the style changes.
     *
     * <p>Usually the widget assigns this callback itself: after a change, it marks
     * layout as dirty so it recalculates before the next render. When used manually,
     * the callback is invoked after every actual change, or once at the end of a group
     * inside {@link #update(Consumer)}.</p>
     *
     * @param onChanged new change callback; may be {@code null}
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.onchanged.title>",
            summary = "<key:layout.style.method.onchanged.summary>",
            section = "<key:layout.style.api.section.update>",
            sectionOrder = 50,
            order = 40)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle onChanged(Runnable onChanged) {
        this.onChanged = onChanged;
        return this;
    }

    /**
     * Applies multiple changes and sends a single notification at the end.
     *
     * <p>For example, changing both width and height will not ask the parent
     * to recompute layout twice. Nested calls are safely supported: notification
     * occurs once the outermost block exits.</p>
     *
     * @param update change block
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.update.title>",
            summary = "<key:layout.style.method.update.summary>",
            markdown = "<key:layout.style.method.update.markdown>",
            section = "<key:layout.style.api.section.update>",
            sectionOrder = 50,
            order = 10)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    @AiDoc(section = "Batching & Copies", sectionOrder = 10, order = 10,
            summary = "Applies several changes and invokes the change callback at most once after the outer block completes.")
    public LayoutStyle update(
            @WikiParameter(name = "update", description = "<key:layout.style.method.update.parameter>")
            Consumer<LayoutStyle> update) {
        if (update == null) return this;
        updateDepth++;
        try {
            update.accept(this);
        } finally {
            updateDepth--;
            if (updateDepth == 0 && pendingChange) {
                pendingChange = false;
                notifyChanged();
            }
        }
        return this;
    }

    /**
     * Creates an independent copy of the current layout settings.
     *
     * @return new {@code LayoutStyle} with the same values, without the change callback
     */
    @AiDoc(section = "Batching & Copies", sectionOrder = 10, order = 20,
            summary = "Returns an independent copy of the settings without the owner's change callback.")
    @WikiMethod(
            title = "<key:layout.style.method.copy.title>",
            summary = "<key:layout.style.method.copy.summary>",
            section = "<key:layout.style.api.section.update>",
            sectionOrder = 50,
            order = 20)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle copy() {
        return new LayoutStyle().copyFrom(this);
    }

    /**
     * Copies all layout properties from another object into this object.
     *
     * <p>The current instance remains the same, so the owning widget and its callback
     * are preserved. Changes emit at most one notification. If {@code other == null},
     * defaults matching a new style are applied.</p>
     *
     * @param other source settings
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Batching & Copies", sectionOrder = 10, order = 30,
            summary = "Copies all layout properties from another style while preserving this object's callback.")
    @WikiMethod(
            title = "<key:layout.style.method.copyfrom.title>",
            summary = "<key:layout.style.method.copyfrom.summary>",
            section = "<key:layout.style.api.section.update>",
            sectionOrder = 50,
            order = 30)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle copyFrom(LayoutStyle other) {
        LayoutStyle source = other == null ? new LayoutStyle() : other;
        return update(style -> {
            style.position(source.position);
            style.width(source.width);
            style.height(source.height);
            style.minWidth(source.minWidth);
            style.minHeight(source.minHeight);
            style.maxWidth(source.maxWidth);
            style.maxHeight(source.maxHeight);
            style.margin(source.margin);
            style.marginAuto(source.marginAuto);
            style.padding(source.padding);
            style.overflowX(source.overflowX);
            style.overflowY(source.overflowY);
            style.flexDirection(source.flexDirection);
            style.flexWrap(source.flexWrap);
            style.rowGap(source.rowGap);
            style.columnGap(source.columnGap);
            style.flexGrow(source.flexGrow);
            style.flexShrink(source.flexShrink);
            style.flexBasis(source.flexBasis);
            style.order(source.order);
            style.aspectRatio(source.aspectRatio);
            style.gridTemplateColumns(source.gridTemplateColumns);
            style.gridTemplateRows(source.gridTemplateRows);
            style.gridAutoColumns(source.gridAutoColumns);
            style.gridAutoRows(source.gridAutoRows);
            style.gridAutoFlow(source.gridAutoFlow);
            style.gridColumn(source.gridColumnStart, source.gridColumnSpan);
            style.gridRow(source.gridRowStart, source.gridRowSpan);
            style.zIndex(source.zIndex);
            style.alignItems(source.alignItems);
            style.alignSelf(source.alignSelf);
            style.alignContent(source.alignContent);
            style.horizontalAlignment = source.horizontalAlignment;
            style.verticalAlignment = source.verticalAlignment;
            style.justifyContent(source.justifyContent);
            style.left(source.left);
            style.top(source.top);
            style.right(source.right);
            style.bottom(source.bottom);
        });
    }

    /**
     * Returns how the parent positions the widget relative to its siblings.
     *
     * @return current mode; typically {@link PositionType#RELATIVE}
     */
    public PositionType position() {
        return position;
    }

    /**
     * Chooses whether the widget occupies space in the normal child order.
     *
     * <p>With {@link PositionType#RELATIVE}, the parent first places the widget alongside
     * other children, then shifts it via insets if needed. With {@link PositionType#ABSOLUTE},
     * coordinates are relative to the parent and sibling children behave as if this widget
     * were absent. In the current version, {@link PositionType#FIXED} has no screen anchoring
     * and behaves like absolute relative to the nearest layout host.</p>
     *
     * <p>Example of an absolute badge inside a panel:</p>
     * <pre>{@code
     * badge.layout(style -> style
     *         .position(PositionType.ABSOLUTE)
     *         .right(4.0f)
     *         .top(4.0f));
     * }</pre>
     *
     * @param position positioning mode; {@code null} normalizes to {@link PositionType#RELATIVE}
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Size & Position", sectionOrder = 20, order = 10,
            summary = "Selects normal-flow participation (`RELATIVE`/`STATIC`) or out-of-flow positioning (`ABSOLUTE`/`FIXED`).")
    @WikiMethod(
            title = "<key:layout.style.method.position.title>",
            summary = "<key:layout.style.method.position.summary>",
            section = "<key:layout.style.api.section.size>",
            sectionOrder = 10,
            order = 10)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle position(PositionType position) {
        PositionType normalized = position == null ? PositionType.RELATIVE : position;
        if (this.position == normalized) return this;
        this.position = normalized;
        changed();
        return this;
    }

    /**
     * Returns the width requested by the widget from its parent.
     *
     * <p>This is a request, not a guarantee of the final size: the parent may clamp
     * the width via min/max or alter it via flex/grid rules.</p>
     *
     * @return width in pixels, percent, or a special value such as {@code auto}
     */
    public SizeValue width() {
        return width;
    }

    /**
     * Sets the desired width of the widget.
     *
     * <p>For example, a fixed value works well for a button. {@code auto} asks the parent
     * to derive the size from content and available space. A percentage specifies a fraction
     * of the parent's width when determinable. If the parent constrains available space,
     * the final size may differ from the request.</p>
     *
     * @param width new width; {@code null} normalizes to {@code auto}
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.width.sizevalue.title>",
            summary = "<key:layout.style.method.width.sizevalue.summary>",
            section = "<key:layout.style.api.section.size>",
            sectionOrder = 10,
            order = 20)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle width(SizeValue width) {
        return setSize(this.width, width, value -> this.width = value);
    }

    /**
     * Sets the desired width in UI pixels.
     *
     * <p>Passing {@link LayoutConstraints#AUTO} from the legacy API also means
     * {@code auto}. Other invalid/negative values are normalized via
     * {@link SizeValue#px(float)}.</p>
     *
     * @param pixels width in pixels or {@link LayoutConstraints#AUTO}
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.width.pixels.title>",
            summary = "<key:layout.style.method.width.pixels.summary>",
            section = "<key:layout.style.api.section.size>",
            sectionOrder = 10,
            order = 25)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle width(float pixels) {
        return width(fromLayoutFloat(pixels));
    }

    /**
     * Sets the width as a percentage of the parent's available width.
     *
     * <p>For example, {@code 50} requests half the parent's width, and {@code 100} requests
     * the full available width. If the parent's width is not yet known, the engine may
     * defer or otherwise resolve the percentage value.</p>
     *
     * @param percent percentage of parent width; {@code 100.0f} means 100%
     * @return this style for fluent configuration
     */
    public LayoutStyle widthPercent(float percent) {
        return width(SizeValue.percent(percent));
    }

    /**
     * Sets desired width and height in a single operation.
     *
     * <p>{@link SizeValue#auto()}, pixels, and percentages can be mixed.
     * For example, a fixed width combined with automatic height allows the height
     * to adapt to text content.</p>
     *
     * @param width  desired width; {@code null} means {@code auto}
     * @param height desired height; {@code null} means {@code auto}
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Size & Position", sectionOrder = 20, order = 20,
            summary = "Sets width and height as `auto`, pixels, percentages, or intrinsic `SizeValue` values.")
    @WikiMethod(
            title = "<key:layout.style.method.size.sizevalue.title>",
            summary = "<key:layout.style.method.size.sizevalue.summary>",
            section = "<key:layout.style.api.section.size>",
            sectionOrder = 10,
            order = 40)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle size(SizeValue width, SizeValue height) {
        return update(style -> {
            style.width(width);
            style.height(height);
        });
    }

    /**
     * Sets width and height in UI pixels in a single operation.
     *
     * @param width  width in pixels or {@link LayoutConstraints#AUTO}
     * @param height height in pixels or {@link LayoutConstraints#AUTO}
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.size.title>",
            summary = "<key:layout.style.method.size.summary>",
            markdown = "<key:layout.style.method.size.markdown>",
            section = "<key:layout.style.api.section.size>",
            sectionOrder = 10,
            order = 45)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    @AiDoc(section = "Size & Position", sectionOrder = 20, order = 30,
            summary = "Sets width and height in UI pixels; legacy `AUTO` is converted to `auto`.")
    public LayoutStyle size(
            @WikiParameter(name = "width", description = "<key:layout.style.method.size.width>") float width,
            @WikiParameter(name = "height", description = "<key:layout.style.method.size.height>") float height) {
        return update(style -> {
            style.width(width);
            style.height(height);
        });
    }

    /**
     * Sets fractions of the parent's available width and height.
     *
     * @param widthPercent  width in percent
     * @param heightPercent height in percent
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Size & Position", sectionOrder = 20, order = 40,
            summary = "Sets width and height as percentages of the parent's available size.")
    @WikiMethod(
            title = "<key:layout.style.method.sizepercent.title>",
            summary = "<key:layout.style.method.sizepercent.summary>",
            section = "<key:layout.style.api.section.size>",
            sectionOrder = 10,
            order = 50)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle sizePercent(float widthPercent, float heightPercent) {
        return size(SizeValue.percent(widthPercent), SizeValue.percent(heightPercent));
    }

    /**
     * Sets fixed width and height that flex will not change.
     *
     * <p>Unlike {@link #size(float, float)}, this helper also disables automatic
     * growth and shrinking along the main axis. For instance, a fixed header will not
     * yield part of its height to a growing content area.</p>
     *
     * @param width  width in pixels
     * @param height height in pixels
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Size & Position", sectionOrder = 20, order = 50,
            summary = "Sets the size and disables flex growth and shrink for a fixed element.")
    @WikiMethod(
            title = "<key:layout.style.method.fixed.title>",
            summary = "<key:layout.style.method.fixed.summary>",
            section = "<key:layout.style.api.section.size>",
            sectionOrder = 10,
            order = 60)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle fixed(float width, float height) {
        return update(style -> {
            style.size(width, height);
            style.flexBasis(SizeValue.auto());
            style.flexGrow(0.0f);
            style.flexShrink(0.0f);
        });
    }

    /**
     * Requests 100% of the parent's available width and 100% of its available height.
     *
     * <p>This is a percentage request on both axes. By itself it does not mean
     * "take whatever space remains after siblings"; for that in a flex container,
     * use {@link #expand()}.</p>
     *
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Size & Position", sectionOrder = 20, order = 60,
            summary = "Requests 100% of the available width and height; this is not the same as `expand()`.")
    @WikiMethod(
            title = "<key:layout.style.method.fill.title>",
            summary = "<key:layout.style.method.fill.summary>",
            section = "<key:layout.style.api.section.size>",
            sectionOrder = 10,
            order = 70)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle fill() {
        return sizePercent(100.0f, 100.0f);
    }

    /**
     * Returns the height requested by the widget from its parent.
     *
     * @return height: {@code auto}, pixels, or percent
     */
    public SizeValue height() {
        return height;
    }

    /**
     * Sets the desired height of the widget.
     *
     * <p>The final height may be constrained by the parent, min/max bounds, or free-space
     * distribution rules. {@code auto} leaves the choice to layout.</p>
     *
     * @param height new height; {@code null} normalizes to {@code auto}
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.height.sizevalue.title>",
            summary = "<key:layout.style.method.height.sizevalue.summary>",
            section = "<key:layout.style.api.section.size>",
            sectionOrder = 10,
            order = 30)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle height(SizeValue height) {
        return setSize(this.height, height, value -> this.height = value);
    }

    /**
     * Sets the desired height in UI pixels.
     *
     * @param pixels height in pixels or {@link LayoutConstraints#AUTO} from the legacy API
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.height.pixels.title>",
            summary = "<key:layout.style.method.height.pixels.summary>",
            section = "<key:layout.style.api.section.size>",
            sectionOrder = 10,
            order = 35)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle height(float pixels) {
        return height(fromLayoutFloat(pixels));
    }

    /**
     * Sets the height as a fraction of the parent's available height.
     *
     * @param percent percentage of parent height; {@code 100.0f} means 100%
     * @return this style for fluent configuration
     */
    public LayoutStyle heightPercent(float percent) {
        return height(SizeValue.percent(percent));
    }

    /**
     * Returns the lower bound for width.
     *
     * @return minimum allowed width
     */
    public SizeValue minWidth() {
        return minWidth;
    }

    /**
     * Prevents the widget from becoming narrower than the specified value.
     *
     * <p>A parent may try to shrink a child to fit siblings. The minimum sets a floor
     * for such shrinking. If the minimum exceeds available space, the widget may overflow
     * the container bounds.</p>
     *
     * @param minWidth minimum width; {@code null} normalizes to {@code auto}
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.minwidth.title>",
            summary = "<key:layout.style.method.minwidth.summary>",
            section = "<key:layout.style.api.section.size>",
            sectionOrder = 10,
            order = 80)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle minWidth(SizeValue minWidth) {
        return setSize(this.minWidth, minWidth, value -> this.minWidth = value);
    }

    /**
     * Sets minimum width in UI pixels.
     *
     * @param pixels minimum width
     * @return this style for fluent configuration
     */
    public LayoutStyle minWidth(float pixels) {
        return minWidth(SizeValue.px(pixels));
    }

    /**
     * Sets minimum width as a fraction of the parent's width.
     *
     * @param percent minimum width in percent
     * @return this style for fluent configuration
     */
    public LayoutStyle minWidthPercent(float percent) {
        return minWidth(SizeValue.percent(percent));
    }

    /**
     * Returns the lower bound for height.
     *
     * @return lower bound for height
     */
    public SizeValue minHeight() {
        return minHeight;
    }

    /**
     * Prevents the widget from becoming shorter than the specified value.
     *
     * @param minHeight minimum height; {@code null} normalizes to {@code auto}
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.minheight.title>",
            summary = "<key:layout.style.method.minheight.summary>",
            section = "<key:layout.style.api.section.size>",
            sectionOrder = 10,
            order = 90)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle minHeight(SizeValue minHeight) {
        return setSize(this.minHeight, minHeight, value -> this.minHeight = value);
    }

    /**
     * Sets minimum height in UI pixels.
     *
     * @param pixels minimum height
     * @return this style for fluent configuration
     */
    public LayoutStyle minHeight(float pixels) {
        return minHeight(SizeValue.px(pixels));
    }

    /**
     * Sets minimum height as a fraction of the parent's height.
     *
     * @param percent minimum height in percent
     * @return this style for fluent configuration
     */
    public LayoutStyle minHeightPercent(float percent) {
        return minHeight(SizeValue.percent(percent));
    }

    /**
     * Sets minimum width and height bounds in a single operation.
     *
     * @param width  minimum width
     * @param height minimum height
     * @return this style for fluent configuration
     */
    public LayoutStyle minSize(SizeValue width, SizeValue height) {
        return update(style -> {
            style.minWidth(width);
            style.minHeight(height);
        });
    }

    /**
     * Sets minimum width and height in UI pixels.
     *
     * @param width  minimum width
     * @param height minimum height
     * @return this style for fluent configuration
     */
    public LayoutStyle minSize(float width, float height) {
        return minSize(SizeValue.px(width), SizeValue.px(height));
    }

    /**
     * Returns the upper bound for width.
     *
     * @return upper bound for width, or {@code auto} if unconstrained
     */
    public SizeValue maxWidth() {
        return maxWidth;
    }

    /**
     * Prevents the widget from becoming wider than the specified value.
     *
     * <p>A parent may distribute free space among growing children. The maximum
     * caps this widget's growth. {@code auto} removes the upper limit.</p>
     *
     * @param maxWidth maximum width; {@code null} normalizes to {@code auto}
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.maxwidth.title>",
            summary = "<key:layout.style.method.maxwidth.summary>",
            section = "<key:layout.style.api.section.size>",
            sectionOrder = 10,
            order = 85)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle maxWidth(SizeValue maxWidth) {
        return setSize(this.maxWidth, maxWidth, value -> this.maxWidth = value);
    }

    /**
     * Sets maximum width in UI pixels.
     *
     * <p>Infinity or NaN are treated as {@code auto}, meaning no explicit maximum.</p>
     *
     * @param pixels maximum width
     * @return this style for fluent configuration
     */
    public LayoutStyle maxWidth(float pixels) {
        return maxWidth(fromMaximumLayoutFloat(pixels));
    }

    /**
     * Sets maximum width as a fraction of the parent's width.
     *
     * @param percent maximum width in percent
     * @return this style for fluent configuration
     */
    public LayoutStyle maxWidthPercent(float percent) {
        return maxWidth(SizeValue.percent(percent));
    }

    /**
     * Returns the upper bound for height.
     *
     * @return upper bound for height, or {@code auto} if unconstrained
     */
    public SizeValue maxHeight() {
        return maxHeight;
    }

    /**
     * Prevents the widget from becoming taller than the specified value.
     *
     * @param maxHeight maximum height; {@code null} normalizes to {@code auto}
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.maxheight.title>",
            summary = "<key:layout.style.method.maxheight.summary>",
            section = "<key:layout.style.api.section.size>",
            sectionOrder = 10,
            order = 95)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle maxHeight(SizeValue maxHeight) {
        return setSize(this.maxHeight, maxHeight, value -> this.maxHeight = value);
    }

    /**
     * Sets maximum height in UI pixels.
     *
     * <p>Infinity or NaN are treated as {@code auto}, meaning no explicit maximum.</p>
     *
     * @param pixels maximum height
     * @return this style for fluent configuration
     */
    public LayoutStyle maxHeight(float pixels) {
        return maxHeight(fromMaximumLayoutFloat(pixels));
    }

    /**
     * Sets maximum height as a fraction of the parent's height.
     *
     * @param percent maximum height in percent
     * @return this style for fluent configuration
     */
    public LayoutStyle maxHeightPercent(float percent) {
        return maxHeight(SizeValue.percent(percent));
    }

    /**
     * Sets maximum width and height bounds in a single operation.
     *
     * @param width  maximum width
     * @param height maximum height
     * @return this style for fluent configuration
     */
    public LayoutStyle maxSize(SizeValue width, SizeValue height) {
        return update(style -> {
            style.maxWidth(width);
            style.maxHeight(height);
        });
    }

    /**
     * Sets maximum width and height in UI pixels.
     *
     * @param width  maximum width
     * @param height maximum height
     * @return this style for fluent configuration
     */
    public LayoutStyle maxSize(float width, float height) {
        return update(style -> {
            style.maxWidth(width);
            style.maxHeight(height);
        });
    }

    /**
     * Sets maximum width and height as fractions of the parent's dimensions.
     *
     * @param widthPercent  maximum width in percent
     * @param heightPercent maximum height in percent
     * @return this style for fluent configuration
     */
    public LayoutStyle maxSizePercent(float widthPercent, float heightPercent) {
        return maxSize(SizeValue.percent(widthPercent), SizeValue.percent(heightPercent));
    }

    /**
     * Returns the outer margin of the widget.
     *
     * @return margin around the widget
     */
    public EdgeInsets margin() {
        return margin;
    }

    /**
     * Sets the outer margin of the widget.
     *
     * <p>Margin is empty space outside the widget's bounds. It separates the widget
     * from siblings and is accounted for when calculating space occupied by children
     * in a parent. Margin does not inset the widget's own content — use
     * {@link #padding(EdgeInsets) padding} for that.</p>
     *
     * @param margin outer margin; {@code null} normalizes to {@link EdgeInsets#ZERO}
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Spacing & Overflow", sectionOrder = 30, order = 10,
            summary = "Sets outer spacing that separates the widget from siblings without moving its inner content.")
    @WikiMethod(
            title = "<key:layout.style.method.margin.insets.title>",
            summary = "<key:layout.style.method.margin.insets.summary>",
            section = "<key:layout.style.api.section.spacing>",
            sectionOrder = 20,
            order = 10)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle margin(EdgeInsets margin) {
        EdgeInsets normalized = margin == null ? EdgeInsets.ZERO : margin;
        if (this.margin.equals(normalized)) return this;
        this.margin = normalized;
        changed();
        return this;
    }

    /**
     * Sets a uniform outer margin on all four sides.
     *
     * <p>For example, {@code margin(4)} leaves 4 UI pixels between the widget
     * and its neighbors on the top, right, bottom, and left.</p>
     *
     * @param all margin on the left, top, right, and bottom
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.margin.uniform.title>",
            summary = "<key:layout.style.method.margin.uniform.summary>",
            section = "<key:layout.style.api.section.spacing>",
            sectionOrder = 20,
            order = 15)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle margin(float all) {
        return margin(EdgeInsets.all(all));
    }

    /**
     * Sets outer margins separately for horizontal and vertical sides.
     *
     * @param horizontal left and right margin
     * @param vertical   top and bottom margin
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.margin.axes.title>",
            summary = "<key:layout.style.method.margin.axes.summary>",
            section = "<key:layout.style.api.section.spacing>",
            sectionOrder = 20,
            order = 20)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle margin(float horizontal, float vertical) {
        return margin(EdgeInsets.symmetric(horizontal, vertical));
    }

    /**
     * Sets the outer margin independently for each side.
     *
     * @param left   left margin
     * @param top    top margin
     * @param right  right margin
     * @param bottom bottom margin
     * @return this style for fluent configuration
     */
    public LayoutStyle margin(float left, float top, float right, float bottom) {
        return margin(new EdgeInsets(left, top, right, bottom));
    }

    /**
     * Returns the sides whose outer margin distributes free space.
     *
     * @return automatic margin flags, never {@code null}
     */
    public AutoMargins marginAuto() {
        return marginAuto;
    }

    /**
     * Sets automatic margins.
     *
     * <p>An automatic margin absorbs free space instead of applying a fixed offset:
     * on the main axis it shares free space with other auto margins and overrides
     * {@code justify-content}; on the cross axis a pair centers the widget while a single
     * auto margin pushes it to the opposite edge. Pixel margins from {@link #margin()}
     * on auto sides are ignored in layout math.</p>
     *
     * @param marginAuto flags; {@code null} normalizes to {@link AutoMargins#NONE}
     * @return this style for fluent configuration
     */
    public LayoutStyle marginAuto(AutoMargins marginAuto) {
        AutoMargins normalized = marginAuto == null ? AutoMargins.NONE : marginAuto;
        if (this.marginAuto.equals(normalized)) return this;
        this.marginAuto = normalized;
        changed();
        return this;
    }

    /**
     * Enables automatic margins on the left and right sides.
     *
     * <p>In a horizontal container, a pair of such margins typically centers the widget,
     * while a single automatic margin can push it to one edge. The exact outcome depends
     * on the parent's main axis direction.</p>
     *
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.margin.autoh.title>",
            summary = "<key:layout.style.method.margin.autoh.summary>",
            section = "<key:layout.style.api.section.spacing>",
            sectionOrder = 20,
            order = 25)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle marginAutoHorizontal() {
        return marginAuto(AutoMargins.of(true, marginAuto.top(), true, marginAuto.bottom()));
    }

    /**
     * Enables automatic margins on the top and bottom sides. In a vertical container,
     * they distribute free height around the widget.
     *
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.margin.autov.title>",
            summary = "<key:layout.style.method.margin.autov.summary>",
            section = "<key:layout.style.api.section.spacing>",
            sectionOrder = 20,
            order = 30)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle marginAutoVertical() {
        return marginAuto(AutoMargins.of(marginAuto.left(), true, marginAuto.right(), true));
    }

    /**
     * Returns the inner padding from the widget's edges to its content.
     *
     * @return padding inside the widget
     */
    public EdgeInsets padding() {
        return padding;
    }

    /**
     * Sets the inner padding of the container.
     *
     * <p>Padding is space inside the container's bounds. For example, top padding
     * pushes child widgets away from the top edge. More padding leaves less room
     * for content. Unlike {@link #margin()}, this spacing does not separate the
     * container from its siblings.</p>
     *
     * @param padding inner padding; {@code null} normalizes to {@link EdgeInsets#ZERO}
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Spacing & Overflow", sectionOrder = 30, order = 20,
            summary = "Sets inner spacing between the container bounds and its content.")
    @WikiMethod(
            title = "<key:layout.style.method.padding.insets.title>",
            summary = "<key:layout.style.method.padding.insets.summary>",
            section = "<key:layout.style.api.section.spacing>",
            sectionOrder = 20,
            order = 35)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle padding(EdgeInsets padding) {
        EdgeInsets normalized = padding == null ? EdgeInsets.ZERO : padding;
        if (this.padding.equals(normalized)) return this;
        this.padding = normalized;
        changed();
        return this;
    }

    /**
     * Sets uniform inner padding on all four sides.
     *
     * @param all padding on the left, top, right, and bottom
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.padding.title>",
            summary = "<key:layout.style.method.padding.summary>",
            section = "<key:layout.style.api.section.spacing>",
            sectionOrder = 20,
            order = 40)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle padding(
            @WikiParameter(name = "all", description = "<key:layout.style.method.padding.parameter>") float all) {
        return padding(EdgeInsets.all(all));
    }

    /**
     * Sets inner padding separately for horizontal and vertical sides.
     *
     * @param horizontal left and right padding
     * @param vertical   top and bottom padding
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.padding.axes.title>",
            summary = "<key:layout.style.method.padding.axes.summary>",
            section = "<key:layout.style.api.section.spacing>",
            sectionOrder = 20,
            order = 45)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle padding(float horizontal, float vertical) {
        return padding(EdgeInsets.symmetric(horizontal, vertical));
    }

    /**
     * Sets inner padding independently for each side.
     *
     * @param left   left padding
     * @param top    top padding
     * @param right  right padding
     * @param bottom bottom padding
     * @return this style for fluent configuration
     */
    public LayoutStyle padding(float left, float top, float right, float bottom) {
        return padding(new EdgeInsets(left, top, right, bottom));
    }

    /**
     * Returns the rule for content overflowing the left or right edge.
     *
     * @return overflow mode along X
     */
    public Overflow overflowX() {
        return overflowX;
    }

    /**
     * Sets what happens to content wider than the widget.
     *
     * <p>Depending on {@link Overflow}, content may remain visible, be clipped at the
     * boundary, or scroll. Scrolling along this axis is handled by {@code ScrollView}.</p>
     *
     * @param overflowX overflow mode; {@code null} normalizes to {@link Overflow#VISIBLE}
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Spacing & Overflow", sectionOrder = 30, order = 30,
            summary = "Controls content that exceeds the width (`VISIBLE`, `HIDDEN`, or `AUTO`).")
    @WikiMethod(
            title = "<key:layout.style.method.overflowx.title>",
            summary = "<key:layout.style.method.overflowx.summary>",
            section = "<key:layout.style.api.section.spacing>",
            sectionOrder = 20,
            order = 50)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle overflowX(Overflow overflowX) {
        Overflow normalized = overflowX == null ? Overflow.VISIBLE : overflowX;
        if (this.overflowX == normalized) return this;
        this.overflowX = normalized;
        changed();
        return this;
    }

    /**
     * Returns the rule for content overflowing the top or bottom edge.
     *
     * @return overflow mode along Y
     */
    public Overflow overflowY() {
        return overflowY;
    }

    /**
     * Sets what happens to content taller than the widget.
     *
     * <p>For example, {@link Overflow#AUTO} enables scrolling when content does not
     * fit vertically. Scrolling is handled by {@code ScrollView}.</p>
     *
     * @param overflowY overflow mode; {@code null} normalizes to {@link Overflow#VISIBLE}
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Spacing & Overflow", sectionOrder = 30, order = 40,
            summary = "Controls content that exceeds the height; scrolling is implemented by `ScrollView`.")
    @WikiMethod(
            title = "<key:layout.style.method.overflowy.title>",
            summary = "<key:layout.style.method.overflowy.summary>",
            section = "<key:layout.style.api.section.spacing>",
            sectionOrder = 20,
            order = 55)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle overflowY(Overflow overflowY) {
        Overflow normalized = overflowY == null ? Overflow.VISIBLE : overflowY;
        if (this.overflowY == normalized) return this;
        this.overflowY = normalized;
        changed();
        return this;
    }

    /**
     * Sets the same overflow rule for both width and height.
     *
     * @param overflow overflow mode for both axes
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Spacing & Overflow", sectionOrder = 30, order = 50,
            summary = "Sets overflow behavior for both axes at once.")
    @WikiMethod(
            title = "<key:layout.style.method.overflow.title>",
            summary = "<key:layout.style.method.overflow.summary>",
            section = "<key:layout.style.api.section.spacing>",
            sectionOrder = 20,
            order = 60)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle overflow(Overflow overflow) {
        return update(style -> {
            style.overflowX(overflow);
            style.overflowY(overflow);
        });
    }

    /**
     * Returns the main axis direction of the flex container.
     *
     * @return {@link FlexDirection#ROW} for a horizontal row or {@link FlexDirection#COLUMN} for a vertical column
     */
    public FlexDirection flexDirection() {
        return flexDirection;
    }

    /**
     * Sets the main axis direction of the flex container.
     *
     * <p>On a container, this defines how its children are laid out. On a child widget,
     * it affects the layout of its own children if it is also a container.</p>
     *
     * @param flexDirection direction; {@code null} normalizes to {@link FlexDirection#COLUMN}
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.flexdirection.title>",
            summary = "<key:layout.style.method.flexdirection.summary>",
            section = "<key:layout.style.api.section.flex>",
            sectionOrder = 30,
            order = 10)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle flexDirection(FlexDirection flexDirection) {
        FlexDirection normalized = flexDirection == null ? FlexDirection.COLUMN : flexDirection;
        if (this.flexDirection == normalized) return this;
        this.flexDirection = normalized;
        changed();
        return this;
    }

    /**
     * Returns the wrapping rule for children when they do not fit on a single line.
     *
     * @return current wrap mode
     */
    public FlexWrap flexWrap() {
        return flexWrap;
    }

    /**
     * Sets whether children wrap onto additional rows or columns when space on a single
     * line is exhausted.
     *
     * <p>With {@link FlexWrap#NOWRAP}, all children stay on one line; with
     * {@link FlexWrap#WRAP}, overflowing children move to the next line. Line direction
     * depends on {@link #flexDirection()}.</p>
     *
     * @param flexWrap wrap mode; {@code null} normalizes to {@link FlexWrap#NOWRAP}
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.flexwrap.title>",
            summary = "<key:layout.style.method.flexwrap.summary>",
            section = "<key:layout.style.api.section.flex>",
            sectionOrder = 30,
            order = 20)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle flexWrap(FlexWrap flexWrap) {
        FlexWrap normalized = flexWrap == null ? FlexWrap.NOWRAP : flexWrap;
        if (this.flexWrap == normalized) return this;
        this.flexWrap = normalized;
        changed();
        return this;
    }

    /**
     * Returns the vertical spacing between item rows.
     *
     * @return row gap in pixels
     */
    public float rowGap() {
        return rowGap;
    }

    /**
     * Sets the top-to-bottom spacing between item rows.
     *
     * <p>Rows appear, for example, when wrapping is enabled or in a grid layout.
     * For spacing between items in a horizontal row, use {@link #columnGap(float)}.</p>
     *
     * @param rowGap gap in pixels; negative/NaN values become 0
     * @return this style for fluent configuration
     */
    public LayoutStyle rowGap(float rowGap) {
        float normalized = sanitize(rowGap);
        if (this.rowGap == normalized) return this;
        this.rowGap = normalized;
        changed();
        return this;
    }

    /**
     * Returns the horizontal spacing between item columns.
     *
     * @return column gap in pixels
     */
    public float columnGap() {
        return columnGap;
    }

    /**
     * Sets the left-to-right spacing between items in a row or between grid columns.
     *
     * @param columnGap gap in pixels; negative/NaN values become 0
     * @return this style for fluent configuration
     */
    public LayoutStyle columnGap(float columnGap) {
        float normalized = sanitize(columnGap);
        if (this.columnGap == normalized) return this;
        this.columnGap = normalized;
        changed();
        return this;
    }

    /**
     * Sets the same spacing between adjacent rows and columns.
     *
     * @param gap spacing in pixels
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Flex Layout", sectionOrder = 40, order = 20,
            summary = "Sets the same gap between rows and columns.")
    @WikiMethod(
            title = "<key:layout.style.method.gap.uniform.title>",
            summary = "<key:layout.style.method.gap.uniform.summary>",
            section = "<key:layout.style.api.section.flex>",
            sectionOrder = 30,
            order = 30)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle gap(float gap) {
        return update(style -> {
            style.rowGap(gap);
            style.columnGap(gap);
        });
    }

    /**
     * Sets spacing between siblings along the main axis and resets the cross-axis gap.
     *
     * <p>{@link Orientation#HORIZONTAL} sets {@code columnGap}, and
     * {@link Orientation#VERTICAL} sets {@code rowGap}. This method does not alter
     * flex direction or wrap mode.</p>
     *
     * @param orientation main axis orientation; {@code null} is treated as {@link Orientation#VERTICAL}
     * @param spacing     spacing in logical pixels; negative and non-finite values normalize to zero
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Flex Layout", sectionOrder = 40, order = 30,
            summary = "Sets spacing along the selected orientation and clears the cross-axis gap.")
    public LayoutStyle spacing(Orientation orientation, float spacing) {
        Orientation resolved = orientation == null ? Orientation.VERTICAL : orientation;
        return update(style -> {
            style.rowGap(resolved == Orientation.VERTICAL ? spacing : 0.0f);
            style.columnGap(resolved == Orientation.HORIZONTAL ? spacing : 0.0f);
        });
    }

    /**
     * Sets vertical and horizontal spacing between items.
     *
     * <p>The first value applies to spacing between rows (top to bottom); the second
     * applies between columns or siblings in a row (left to right).</p>
     *
     * @param rowGap    spacing between flex rows or wrapped lines
     * @param columnGap spacing between flex columns or row items
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Flex Layout", sectionOrder = 40, order = 40,
            summary = "Sets row and column gaps independently.")
    @WikiMethod(
            title = "<key:layout.style.method.gap.axes.title>",
            summary = "<key:layout.style.method.gap.axes.summary>",
            section = "<key:layout.style.api.section.flex>",
            sectionOrder = 30,
            order = 35)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle gap(float rowGap, float columnGap) {
        return update(style -> {
            style.rowGap(rowGap);
            style.columnGap(columnGap);
        });
    }

    /**
     * Returns the grow weight of the widget along its parent's main axis.
     *
     * @return grow weight; 0 means "do not claim free space"
     */
    public float flexGrow() {
        return flexGrow;
    }

    /**
     * Sets how a child widget claims free space inside a flex parent.
     *
     * <p>{@code flexGrow} applies only when the parent has remaining free space along
     * the main axis after placing base sizes. The value is a weight, not a percentage:</p>
     *
     * <ul>
     *     <li>{@code 0} — do not grow;</li>
     *     <li>{@code 1} — share free space equally with other children that have {@code grow = 1};</li>
     *     <li>{@code 2} — receive twice as much free space as a sibling with {@code grow = 1}.</li>
     * </ul>
     *
     * <p>For {@link FlexDirection#COLUMN} the main axis is height; for {@link FlexDirection#ROW}
     * the main axis is width.</p>
     *
     * @param flexGrow grow weight; negative/NaN values become 0
     * @return this style for fluent configuration
     */
    public LayoutStyle flexGrow(float flexGrow) {
        float normalized = sanitize(flexGrow);
        if (this.flexGrow == normalized) return this;
        this.flexGrow = normalized;
        changed();
        return this;
    }

    /**
     * Returns the shrink weight of the widget along its parent's main axis.
     *
     * <p>Defaults to {@code 0} (do not shrink): an intentional difference from CSS, where
     * the default is {@code 1}. Game UIs typically specify explicit sizes, and automatic
     * shrinking causes unexpected squishing. For web-like behavior, set {@code 1} explicitly.</p>
     *
     * @return shrink weight; 0 means "do not shrink when space is tight"
     */
    public float flexShrink() {
        return flexShrink;
    }

    /**
     * Sets how a child widget yields space when a flex parent runs out of room.
     *
     * <p>{@code flexShrink = 0} is the default: the widget does not shrink. {@code 1} is useful
     * when the widget is allowed to yield space to siblings.</p>
     *
     * @param flexShrink shrink weight; negative/NaN values become 0
     * @return this style for fluent configuration
     */
    public LayoutStyle flexShrink(float flexShrink) {
        float normalized = sanitize(flexShrink);
        if (this.flexShrink == normalized) return this;
        this.flexShrink = normalized;
        changed();
        return this;
    }

    /**
     * Returns the widget's base size along the main axis before grow/shrink is applied.
     *
     * @return flex basis: {@code auto}, pixels, or percent
     */
    public SizeValue flexBasis() {
        return flexBasis;
    }

    /**
     * Sets the initial size of a child along the main axis before free-space distribution.
     *
     * <p>{@code auto} usually means using {@code width/height} along the main axis
     * or the measured content size.</p>
     *
     * @param flexBasis base size; {@code null} normalizes to {@code auto}
     * @return this style for fluent configuration
     */
    public LayoutStyle flexBasis(SizeValue flexBasis) {
        return setSize(this.flexBasis, flexBasis, value -> this.flexBasis = value);
    }

    /**
     * Sets flex basis in pixels.
     *
     * @param pixels base size in pixels or {@link LayoutConstraints#AUTO} from the legacy API
     * @return this style for fluent configuration
     */
    public LayoutStyle flexBasis(float pixels) {
        return flexBasis(fromLayoutFloat(pixels));
    }

    /**
     * Returns the layout order of the widget among children of the same parent.
     *
     * @return order; defaults to 0, lower values are placed first
     */
    public int order() {
        return order;
    }

    /**
     * Sets the layout order of the widget among children of the same parent.
     *
     * <p>Children are sorted in ascending order before layout; equal values preserve
     * their original order in the parent. Negative values are allowed.</p>
     *
     * @param order layout order
     * @return this style for fluent configuration
     */
    public LayoutStyle order(int order) {
        if (this.order == order) return this;
        this.order = order;
        changed();
        return this;
    }

    /**
     * Sets {@code flexGrow}, {@code flexShrink}, and {@code flexBasis} in a single operation.
     *
     * <p>Equivalent to the CSS shorthand {@code flex: grow shrink basis}.</p>
     *
     * @param grow   grow weight
     * @param shrink shrink weight
     * @param basis  base size along the main axis
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.flex.title>",
            summary = "<key:layout.style.method.flex.summary>",
            markdown = "<key:layout.style.method.flex.markdown>",
            section = "<key:layout.style.api.section.flex>",
            sectionOrder = 30,
            order = 40)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    @AiDoc(section = "Flex Layout", sectionOrder = 40, order = 50,
            summary = "Sets flex grow/shrink and the base size before free-space distribution.",
            criticalRules = "Grow and shrink are weights; `basis` is not the final width or height.")
    public LayoutStyle flex(
            @WikiParameter(name = "grow", description = "<key:layout.style.method.flex.grow>") float grow,
            @WikiParameter(name = "shrink", description = "<key:layout.style.method.flex.shrink>") float shrink,
            @WikiParameter(name = "basis", description = "<key:layout.style.method.flex.basis>") SizeValue basis) {
        return update(style -> {
            style.flexGrow(grow);
            style.flexShrink(shrink);
            style.flexBasis(basis);
        });
    }

    /**
     * Sets {@code flexGrow}, {@code flexShrink}, and a pixel {@code flexBasis} in a single operation.
     *
     * @param grow        grow weight
     * @param shrink      shrink weight
     * @param basisPixels base size along the main axis in pixels
     * @return this style for fluent configuration
     */
    public LayoutStyle flex(float grow, float shrink, float basisPixels) {
        return flex(grow, shrink, SizeValue.px(basisPixels));
    }

    /**
     * Returns the preferred aspect ratio (width / height).
     *
     * @return ratio or {@code NaN} if unset
     */
    public float aspectRatio() {
        return aspectRatio;
    }

    /**
     * Sets the preferred aspect ratio (width / height).
     *
     * <p>When exactly one axis is {@code auto}, it is derived from the other via the ratio:
     * {@code width = height * ratio}, {@code height = width / ratio}.
     * Explicit sizes, {@code flex-basis}, and {@code min/max} take precedence and may
     * override the ratio, as on the web. Invalid ({@code NaN}, <= 0, infinite) values
     * mean no ratio is set.</p>
     *
     * @param ratio width-to-height ratio, e.g. {@code 16.0f / 9.0f}
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Grid & Alignment", sectionOrder = 50, order = 10,
            summary = "Sets a positive width-to-height ratio when one axis remains `auto`.")
    @WikiMethod(
            title = "<key:layout.style.method.aspectratio.title>",
            summary = "<key:layout.style.method.aspectratio.summary>",
            section = "<key:layout.style.api.section.grid>",
            sectionOrder = 40,
            order = 60)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle aspectRatio(float ratio) {
        float normalized = Float.isFinite(ratio) && ratio > 0.0f ? ratio : Float.NaN;
        if (Float.compare(this.aspectRatio, normalized) == 0) return this;
        this.aspectRatio = normalized;
        changed();
        return this;
    }

    /**
     * Returns the configured sequence of grid columns.
     *
     * <p>Each {@link GridTrack} describes the width of one column: for example,
     * a fixed width, a share of free space, or content-sized. If the template is empty,
     * the grid determines columns automatically.</p>
     *
     * @return unmodifiable list of tracks, empty if unset
     */
    public List<GridTrack> gridTemplateColumns() {
        return gridTemplateColumns;
    }

    /**
     * Sets the grid columns and the width of each column.
     *
     * <p>For example, {@code gridTemplateColumns(GridTrack.px(80), GridTrack.fr(1))}
     * creates a narrow 80-pixel column and a second column that takes the remaining space.
     * One {@link GridTrack} describes one column.</p>
     *
     * @param tracks tracks; {@code null} means an empty template
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.grid.columns.title>",
            summary = "<key:layout.style.method.grid.columns.summary>",
            markdown = "<key:layout.style.method.grid.columns.markdown>",
            section = "<key:layout.style.api.section.grid>",
            sectionOrder = 40,
            order = 10)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    @AiDoc(section = "Grid & Alignment", sectionOrder = 50, order = 20,
            summary = "Sets an explicit column template from `GridTrack`; an empty list keeps automatic sizing.")
    public LayoutStyle gridTemplateColumns(
            @WikiParameter(name = "tracks", description = "<key:layout.style.method.grid.tracks>")
            List<GridTrack> tracks) {
        List<GridTrack> normalized = tracks == null ? List.of() : List.copyOf(tracks);
        if (this.gridTemplateColumns.equals(normalized)) return this;
        this.gridTemplateColumns = normalized;
        changed();
        return this;
    }

    /**
     * Sets the grid columns and the width of each column.
     *
     * @param tracks tracks
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.grid.columns.varargs.title>",
            summary = "<key:layout.style.method.grid.columns.varargs.summary>",
            section = "<key:layout.style.api.section.grid>",
            sectionOrder = 40,
            order = 15)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle gridTemplateColumns(GridTrack... tracks) {
        return gridTemplateColumns(tracks == null ? List.of() : List.of(tracks));
    }

    /**
     * Returns the configured sequence of grid rows.
     *
     * <p>Each {@link GridTrack} describes the height of one row. An empty template
     * lets the grid create rows as needed.</p>
     *
     * @return unmodifiable list of tracks, empty if unset
     */
    public List<GridTrack> gridTemplateRows() {
        return gridTemplateRows;
    }

    /**
     * Sets the grid rows and the height of each row.
     *
     * <p>For example, {@code GridTrack.px(32)} gives a row a constant height of 32 pixels.
     * One {@link GridTrack} describes one row.</p>
     *
     * @param tracks tracks; {@code null} means an empty template
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Grid & Alignment", sectionOrder = 50, order = 30,
            summary = "Sets an explicit row template from `GridTrack`.")
    @WikiMethod(
            title = "<key:layout.style.method.grid.rows.title>",
            summary = "<key:layout.style.method.grid.rows.summary>",
            section = "<key:layout.style.api.section.grid>",
            sectionOrder = 40,
            order = 20)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle gridTemplateRows(List<GridTrack> tracks) {
        List<GridTrack> normalized = tracks == null ? List.of() : List.copyOf(tracks);
        if (this.gridTemplateRows.equals(normalized)) return this;
        this.gridTemplateRows = normalized;
        changed();
        return this;
    }

    /**
     * Sets the grid rows and the height of each row.
     *
     * @param tracks tracks
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.grid.rows.varargs.title>",
            summary = "<key:layout.style.method.grid.rows.varargs.summary>",
            section = "<key:layout.style.api.section.grid>",
            sectionOrder = 40,
            order = 25)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle gridTemplateRows(GridTrack... tracks) {
        return gridTemplateRows(tracks == null ? List.of() : List.of(tracks));
    }

    /**
     * Returns the sizes of columns created automatically by the grid.
     *
     * @return unmodifiable list of tracks
     */
    public List<GridTrack> gridAutoColumns() {
        return gridAutoColumns;
    }

    /**
     * Sets the sizes of automatically created grid columns.
     *
     * <p>Explicit columns are defined via {@link #gridTemplateColumns(GridTrack...)}.
     * If there are more children than slots in the explicit template, the grid creates
     * additional columns using this template.</p>
     *
     * @param tracks tracks; {@code null} means an empty list
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Grid & Alignment", sectionOrder = 50, order = 40,
            summary = "Sets sizes for automatically created columns when explicit columns are exhausted.")
    @WikiMethod(
            title = "<key:layout.style.method.grid.autocolumns.title>",
            summary = "<key:layout.style.method.grid.autocolumns.summary>",
            section = "<key:layout.style.api.section.grid>",
            sectionOrder = 40,
            order = 30)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle gridAutoColumns(List<GridTrack> tracks) {
        List<GridTrack> normalized = tracks == null ? List.of() : List.copyOf(tracks);
        if (this.gridAutoColumns.equals(normalized)) return this;
        this.gridAutoColumns = normalized;
        changed();
        return this;
    }

    /**
     * Sets the sizes of automatically created grid columns.
     *
     * @param tracks tracks; {@code null} means an empty list
     * @return this style for fluent configuration
     */
    public LayoutStyle gridAutoColumnsOf(GridTrack... tracks) {
        return gridAutoColumns(tracks == null ? List.of() : List.of(tracks));
    }

    /**
     * Returns the sizes of rows created automatically by the grid.
     *
     * @return unmodifiable list of tracks
     */
    public List<GridTrack> gridAutoRows() {
        return gridAutoRows;
    }

    /**
     * Sets the sizes of automatically created grid rows.
     *
     * <p>Explicit rows are defined via {@link #gridTemplateRows(GridTrack...)}.
     * If there are not enough explicit rows to place all children, additional rows
     * take their sizes from this template.</p>
     *
     * @param tracks tracks; {@code null} means an empty list
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Grid & Alignment", sectionOrder = 50, order = 50,
            summary = "Sets sizes for automatically created rows when explicit rows are exhausted.")
    @WikiMethod(
            title = "<key:layout.style.method.grid.autorows.title>",
            summary = "<key:layout.style.method.grid.autorows.summary>",
            section = "<key:layout.style.api.section.grid>",
            sectionOrder = 40,
            order = 35)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle gridAutoRows(List<GridTrack> tracks) {
        List<GridTrack> normalized = tracks == null ? List.of() : List.copyOf(tracks);
        if (this.gridAutoRows.equals(normalized)) return this;
        this.gridAutoRows = normalized;
        changed();
        return this;
    }

    /**
     * Sets the sizes of automatically created grid rows.
     *
     * @param tracks tracks; {@code null} means an empty list
     * @return this style for fluent configuration
     */
    public LayoutStyle gridAutoRowsOf(GridTrack... tracks) {
        return gridAutoRows(tracks == null ? List.of() : List.of(tracks));
    }

    /**
     * Returns the grid auto-placement direction.
     *
     * @return current auto-flow
     */
    public GridAutoFlow gridAutoFlow() {
        return gridAutoFlow;
    }

    /**
     * Sets the direction in which the grid searches for free cells automatically.
     *
     * <p>A cell is the intersection of one row and one column. For example,
     * {@link GridAutoFlow#ROW} fills the current row from left to right first,
     * then moves to the next row.</p>
     *
     * @param flow direction; {@code null} normalizes to {@link GridAutoFlow#ROW}
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Grid & Alignment", sectionOrder = 50, order = 60,
            summary = "Selects the direction used to find free cells during auto-placement.")
    @WikiMethod(
            title = "<key:layout.style.method.grid.autoflow.title>",
            summary = "<key:layout.style.method.grid.autoflow.summary>",
            section = "<key:layout.style.api.section.grid>",
            sectionOrder = 40,
            order = 40)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle gridAutoFlow(GridAutoFlow flow) {
        GridAutoFlow normalized = flow == null ? GridAutoFlow.ROW : flow;
        if (this.gridAutoFlow == normalized) return this;
        this.gridAutoFlow = normalized;
        changed();
        return this;
    }

    /**
     * Returns the grid column line at which the child starts occupying columns.
     *
     * @return starting line, or non-positive for auto
     */
    public int gridColumnStart() {
        return gridColumnStart;
    }

    /**
     * Returns the number of grid columns occupied by the child.
     *
     * @return span, minimum 1
     */
    public int gridColumnSpan() {
        return gridColumnSpan;
    }

    /**
     * Returns the grid row line at which the child starts occupying rows.
     *
     * @return starting line, or non-positive for auto
     */
    public int gridRowStart() {
        return gridRowStart;
    }

    /**
     * Returns the number of grid rows occupied by the child.
     *
     * @return span, minimum 1
     */
    public int gridRowSpan() {
        return gridRowSpan;
    }

    /**
     * Sets the starting column and column span of a child in the grid.
     *
     * <p>Lines are 1-based: {@code start = 1} means the first column.
     * {@code start <= 0} lets the grid pick a slot automatically. {@code span}
     * specifies how many consecutive columns the child occupies.</p>
     *
     * @param start 1-based starting line; {@code <= 0} means auto
     * @param span  span; values below 1 normalize to 1
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Grid & Alignment", sectionOrder = 50, order = 70,
            summary = "Pins a child to a grid column and sets its span; `start <= 0` means auto-placement.")
    @WikiMethod(
            title = "<key:layout.style.method.grid.column.title>",
            summary = "<key:layout.style.method.grid.column.summary>",
            section = "<key:layout.style.api.section.grid>",
            sectionOrder = 40,
            order = 50)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle gridColumn(int start, int span) {
        return update(style -> {
            if (style.gridColumnStart != start) {
                style.gridColumnStart = start;
                style.changed();
            }
            int normalizedSpan = Math.max(1, span);
            if (style.gridColumnSpan != normalizedSpan) {
                style.gridColumnSpan = normalizedSpan;
                style.changed();
            }
        });
    }

    /**
     * Sets the starting row and row span of a child in the grid.
     *
     * <p>Lines are 1-based: {@code start = 1} means the first row.
     * {@code start <= 0} lets the grid pick a slot automatically. {@code span}
     * specifies how many consecutive rows the child occupies.</p>
     *
     * @param start 1-based starting line; {@code <= 0} means auto
     * @param span  span; values below 1 normalize to 1
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Grid & Alignment", sectionOrder = 50, order = 80,
            summary = "Pins a child to a grid row and sets its span; `start <= 0` means auto-placement.")
    @WikiMethod(
            title = "<key:layout.style.method.grid.row.title>",
            summary = "<key:layout.style.method.grid.row.summary>",
            section = "<key:layout.style.api.section.grid>",
            sectionOrder = 40,
            order = 55)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle gridRow(int start, int span) {
        return update(style -> {
            if (style.gridRowStart != start) {
                style.gridRowStart = start;
                style.changed();
            }
            int normalizedSpan = Math.max(1, span);
            if (style.gridRowSpan != normalizedSpan) {
                style.gridRowSpan = normalizedSpan;
                style.changed();
            }
        });
    }

    /**
     * Returns the draw order of the widget relative to its siblings.
     *
     * @return z-index, defaults to 0
     */
    public int zIndex() {
        return zIndex;
    }

    /**
     * Sets the draw order of the widget relative to its siblings.
     *
     * <p>Children are drawn from lower to higher values; equal values preserve
     * parent child order. Hit-testing for cursor or click checks runs in reverse
     * order: widgets drawn on top are tested first. A negative value draws the
     * widget before other children of its parent. Nested containers do not isolate
     * their children's draw order into a separate stacking context.</p>
     *
     * @param zIndex z-index
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Grid & Alignment", sectionOrder = 50, order = 90,
            summary = "Sets draw order among siblings; lower values are drawn earlier.")
    @WikiMethod(
            title = "<key:layout.style.method.zindex.title>",
            summary = "<key:layout.style.method.zindex.summary>",
            section = "<key:layout.style.api.section.grid>",
            sectionOrder = 40,
            order = 70)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle zIndex(int zIndex) {
        if (this.zIndex == zIndex) return this;
        this.zIndex = zIndex;
        changed();
        return this;
    }

    /**
     * Sets both child layout direction and wrapping rule together.
     *
     * @param direction main axis direction
     * @param wrap      wrapping mode
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Flex Layout", sectionOrder = 40, order = 10,
            summary = "Sets the flex container's main axis and wrapping mode together.")
    @WikiMethod(
            title = "<key:layout.style.method.flexflow.title>",
            summary = "<key:layout.style.method.flexflow.summary>",
            section = "<key:layout.style.api.section.flex>",
            sectionOrder = 30,
            order = 25)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle flexFlow(FlexDirection direction, FlexWrap wrap) {
        return update(style -> {
            style.flexDirection(direction);
            style.flexWrap(wrap);
        });
    }

    /**
     * Sets the shorthand flex configuration with the specified grow weight.
     *
     * <p>Equivalent to {@code flex(grow, 1, 0%)}: the child can grow and shrink,
     * with an initial main-axis size of zero.</p>
     */
    public LayoutStyle flex(float grow) {
        return flex(grow, 1.0f, SizeValue.percent(0.0f));
    }

    /**
     * Allows the widget to grow and shrink starting from its configured or content size
     * (equivalent to {@code grow = 1, shrink = 1, basis = auto}).
     */
    @AiDoc(section = "Flex Layout", sectionOrder = 40, order = 60,
            summary = "Enables `grow = 1`, `shrink = 1`, and `basis = auto`.")
    @WikiMethod(
            title = "<key:layout.style.method.flexauto.title>",
            summary = "<key:layout.style.method.flexauto.summary>",
            section = "<key:layout.style.api.section.flex>",
            sectionOrder = 30,
            order = 55)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle flexAuto() {
        return flex(1.0f, 1.0f, SizeValue.auto());
    }

    /**
     * Keeps the configured or content size, forbids growth, and allows shrinking
     * when space is tight (equivalent to {@code 0 1 auto}).
     */
    @AiDoc(section = "Flex Layout", sectionOrder = 40, order = 70,
            summary = "Keeps the base size and allows only flex shrink (`0 1 auto`).")
    @WikiMethod(
            title = "<key:layout.style.method.flexinitial.title>",
            summary = "<key:layout.style.method.flexinitial.summary>",
            section = "<key:layout.style.api.section.flex>",
            sectionOrder = 30,
            order = 60)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle flexInitial() {
        return flex(0.0f, 1.0f, SizeValue.auto());
    }

    /**
     * Keeps the configured or content size and disables both flex growth
     * and flex shrink (equivalent to {@code 0 0 auto}).
     */
    @AiDoc(section = "Flex Layout", sectionOrder = 40, order = 80,
            summary = "Disables flex growth and shrink (`0 0 auto`).")
    @WikiMethod(
            title = "<key:layout.style.method.flexnone.title>",
            summary = "<key:layout.style.method.flexnone.summary>",
            section = "<key:layout.style.api.section.flex>",
            sectionOrder = 30,
            order = 45)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle flexNone() {
        return flex(0.0f, 0.0f, SizeValue.auto());
    }

    /**
     * Claims remaining free space along the flex container's main axis.
     *
     * <p>Equivalent to {@code flex(1, 1, 0)}. In {@link FlexDirection#COLUMN}
     * this is remaining height; in {@link FlexDirection#ROW} this is remaining width.</p>
     *
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Flex Layout", sectionOrder = 40, order = 90,
            summary = "Takes remaining free space on the main axis (`1 1 0px`).")
    @WikiMethod(
            title = "<key:layout.style.method.expand.title>",
            summary = "<key:layout.style.method.expand.summary>",
            section = "<key:layout.style.api.section.flex>",
            sectionOrder = 30,
            order = 50)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle expand() {
        return flex(1.0f, 1.0f, SizeValue.px(0.0f));
    }

    /**
     * Prevents the widget from yielding part of its size when a flex parent
     * runs out of space on the main axis.
     *
     * @return this style for fluent configuration
     */
    public LayoutStyle noShrink() {
        return flexShrink(0.0f);
    }

    /**
     * Returns how the container aligns children perpendicular to their row/column direction.
     *
     * @return current align-items of the container
     */
    public Align alignItems() {
        return alignItems;
    }

    /**
     * Sets cross-axis alignment for children of the container.
     *
     * <p>For {@link FlexDirection#ROW} the cross axis is vertical; for
     * {@link FlexDirection#COLUMN} it is horizontal. For example, {@link Align#CENTER}
     * centers children perpendicular to the layout direction.</p>
     *
     * @param alignItems child alignment; {@code null} normalizes to {@link Align#STRETCH}
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Grid & Alignment", sectionOrder = 50, order = 100,
            summary = "Aligns a container's children on the cross axis.")
    @WikiMethod(
            title = "<key:layout.style.method.alignitems.title>",
            summary = "<key:layout.style.method.alignitems.summary>",
            section = "<key:layout.style.api.section.flex>",
            sectionOrder = 30,
            order = 80)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle alignItems(Align alignItems) {
        Align normalized = alignItems == null ? Align.STRETCH : alignItems;
        if (this.alignItems == normalized) return this;
        this.alignItems = normalized;
        changed();
        return this;
    }

    /**
     * Returns the alignment override for this child.
     *
     * @return align-self of the child widget
     */
    public Align alignSelf() {
        return alignSelf;
    }

    /**
     * Sets individual alignment of this widget inside its parent.
     *
     * <p>Used by a child widget to override the parent's {@link #alignItems()}.
     * {@link Align#AUTO} means "use default behavior". This method also synchronizes
     * the legacy {@link #horizontalAlignment()} and {@link #verticalAlignment()} fields.</p>
     *
     * @param alignSelf widget alignment; {@code null} normalizes to {@link Align#AUTO}
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Grid & Alignment", sectionOrder = 50, order = 110,
            summary = "Overrides the parent's cross-axis alignment for this child.")
    @WikiMethod(
            title = "<key:layout.style.method.alignself.title>",
            summary = "<key:layout.style.method.alignself.summary>",
            section = "<key:layout.style.api.section.flex>",
            sectionOrder = 30,
            order = 85)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle alignSelf(Align alignSelf) {
        Align normalized = alignSelf == null ? Align.AUTO : alignSelf;
        Alignment nextHorizontal;
        Alignment nextVertical;
        if (normalized == Align.AUTO) {
            nextHorizontal = Alignment.STRETCH;
            nextVertical = Alignment.STRETCH;
        } else {
            nextHorizontal = toLegacyAlignment(normalized);
            nextVertical = nextHorizontal;
        }
        if (this.alignSelf == normalized
                && horizontalAlignment == nextHorizontal
                && verticalAlignment == nextVertical) return this;
        this.alignSelf = normalized;
        horizontalAlignment = nextHorizontal;
        verticalAlignment = nextVertical;
        changed();
        return this;
    }

    /**
     * Returns how the container distributes multiple wrapped child lines.
     *
     * @return current align-content of the container
     */
    public AlignContent alignContent() {
        return alignContent;
    }

    /**
     * Sets distribution of the container's wrapped lines along the cross axis.
     *
     * <p>Applies only when the container wraps children onto multiple lines
     * ({@link FlexWrap#WRAP}). A single line always follows {@link #alignItems()}.</p>
     *
     * @param alignContent line distribution; {@code null} normalizes to {@link AlignContent#STRETCH}
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Grid & Alignment", sectionOrder = 50, order = 120,
            summary = "Distributes multiple wrapped lines on the cross axis.",
            criticalRules = "Has no visible effect when wrapping produces only one line.")
    @WikiMethod(
            title = "<key:layout.style.method.aligncontent.title>",
            summary = "<key:layout.style.method.aligncontent.summary>",
            section = "<key:layout.style.api.section.flex>",
            sectionOrder = 30,
            order = 90)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle alignContent(AlignContent alignContent) {
        AlignContent normalized = alignContent == null ? AlignContent.STRETCH : alignContent;
        if (this.alignContent == normalized) return this;
        this.alignContent = normalized;
        changed();
        return this;
    }

    /**
     * Returns how the container places the group of children along the row/column direction.
     *
     * @return current justify-content of the container
     */
    public Justify justifyContent() {
        return justifyContent;
    }

    /**
     * Sets distribution of the container's children along the main axis.
     *
     * <p>For example, {@link Justify#CENTER} centers the entire group of children, while
     * {@link Justify#SPACE_BETWEEN} distributes free space between them.</p>
     *
     * @param justifyContent distribution; {@code null} normalizes to {@link Justify#START}
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Grid & Alignment", sectionOrder = 50, order = 130,
            summary = "Distributes a container's children on the main axis.")
    @WikiMethod(
            title = "<key:layout.style.method.justifycontent.title>",
            summary = "<key:layout.style.method.justifycontent.summary>",
            section = "<key:layout.style.api.section.flex>",
            sectionOrder = 30,
            order = 70)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle justifyContent(Justify justifyContent) {
        Justify normalized = justifyContent == null ? Justify.START : justifyContent;
        if (this.justifyContent == normalized) return this;
        this.justifyContent = normalized;
        changed();
        return this;
    }

    /**
     * Centers the container's children along both main and cross axes.
     *
     * <p>Typically called on a {@code VBox}, {@code HBox}, or other flex container.</p>
     *
     * @return this style for fluent configuration
     */
    @WikiMethod(
            title = "<key:layout.style.method.center.title>",
            summary = "<key:layout.style.method.center.summary>",
            section = "<key:layout.style.api.section.grid>",
            sectionOrder = 40,
            order = 80)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    @AiDoc(section = "Grid & Alignment", sectionOrder = 50, order = 140,
            summary = "Centers a container's children on both the main and cross axes.")
    public LayoutStyle center() {
        return update(style -> {
            style.alignItems(Align.CENTER);
            style.justifyContent(Justify.CENTER);
        });
    }

    /**
     * Centers a specific flex item along its parent's cross axis.
     *
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Grid & Alignment", sectionOrder = 50, order = 150,
            summary = "Centers this flex item on its parent's cross axis.")
    @WikiMethod(
            title = "<key:layout.style.method.centerself.title>",
            summary = "<key:layout.style.method.centerself.summary>",
            section = "<key:layout.style.api.section.grid>",
            sectionOrder = 40,
            order = 85)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle centerSelf() {
        return alignSelf(Align.CENTER);
    }

    /**
     * Returns the distance from the parent's left edge to the widget's left edge.
     *
     * @return left inset
     */
    public SizeValue left() {
        return left;
    }

    /**
     * Sets the distance from the parent's left edge to the widget's left edge.
     *
     * <p>Typically used together with {@link #position(PositionType)} = {@link PositionType#ABSOLUTE}.</p>
     *
     * @param left left inset; {@code null} normalizes to {@code auto}
     * @return this style for fluent configuration
     */
    public LayoutStyle left(SizeValue left) {
        return setSize(this.left, left, value -> this.left = value);
    }

    /**
     * Sets the left inset in pixels.
     *
     * @param pixels left inset
     * @return this style for fluent configuration
     */
    public LayoutStyle left(float pixels) {
        return left(SizeValue.px(pixels));
    }

    /**
     * Returns the distance from the parent's top edge to the widget's top edge.
     *
     * @return top inset
     */
    public SizeValue top() {
        return top;
    }

    /**
     * Sets the distance from the parent's top edge to the widget's top edge.
     *
     * @param top top inset; {@code null} normalizes to {@code auto}
     * @return this style for fluent configuration
     */
    public LayoutStyle top(SizeValue top) {
        return setSize(this.top, top, value -> this.top = value);
    }

    /**
     * Sets the top inset in pixels.
     *
     * @param pixels top inset
     * @return this style for fluent configuration
     */
    public LayoutStyle top(float pixels) {
        return top(SizeValue.px(pixels));
    }

    /**
     * Returns the distance from the parent's right edge to the widget's right edge.
     *
     * @return right inset
     */
    public SizeValue right() {
        return right;
    }

    /**
     * Sets the distance from the parent's right edge to the widget's right edge.
     *
     * @param right right inset; {@code null} normalizes to {@code auto}
     * @return this style for fluent configuration
     */
    public LayoutStyle right(SizeValue right) {
        return setSize(this.right, right, value -> this.right = value);
    }

    /**
     * Sets the right inset in pixels.
     *
     * @param pixels right inset
     * @return this style for fluent configuration
     */
    public LayoutStyle right(float pixels) {
        return right(SizeValue.px(pixels));
    }

    /**
     * Returns the distance from the parent's bottom edge to the widget's bottom edge.
     *
     * @return bottom inset
     */
    public SizeValue bottom() {
        return bottom;
    }

    /**
     * Sets the distance from the parent's bottom edge to the widget's bottom edge.
     *
     * @param bottom bottom inset; {@code null} normalizes to {@code auto}
     * @return this style for fluent configuration
     */
    public LayoutStyle bottom(SizeValue bottom) {
        return setSize(this.bottom, bottom, value -> this.bottom = value);
    }

    /**
     * Sets the bottom inset in pixels.
     *
     * @param pixels bottom inset
     * @return this style for fluent configuration
     */
    public LayoutStyle bottom(float pixels) {
        return bottom(SizeValue.px(pixels));
    }

    /**
     * Sets distances to all four parent edges in a single operation.
     *
     * <p>These values are called insets. They are typically used with {@link PositionType#ABSOLUTE}:
     * for instance, {@code inset(0)} anchors the widget to all edges of its parent. When
     * opposite sides are specified simultaneously, they can also determine the widget's size
     * between those sides.</p>
     *
     * @param left   left inset
     * @param top    top inset
     * @param right  right inset
     * @param bottom bottom inset
     * @return this style for fluent configuration
     */
    @AiDoc(section = "Size & Position", sectionOrder = 20, order = 70,
            summary = "Sets distances to all parent edges, typically for `ABSOLUTE` positioning.")
    @WikiMethod(
            title = "<key:layout.style.method.inset.title>",
            summary = "<key:layout.style.method.inset.summary>",
            section = "<key:layout.style.api.section.size>",
            sectionOrder = 10,
            order = 100)
    @WikiReturn("<key:layout.style.method.fluent.return>")
    public LayoutStyle inset(SizeValue left, SizeValue top, SizeValue right, SizeValue bottom) {
        return update(style -> {
            style.left(left);
            style.top(top);
            style.right(right);
            style.bottom(bottom);
        });
    }

    /**
     * Sets a uniform distance to all four parent edges.
     *
     * @param all left, top, right, and bottom inset
     * @return this style for fluent configuration
     */
    public LayoutStyle inset(float all) {
        return inset(all, all, all, all);
    }

    /**
     * Sets uniform horizontal and vertical edge distances.
     *
     * @param horizontal left and right inset
     * @param vertical   top and bottom inset
     * @return this style for fluent configuration
     */
    public LayoutStyle inset(float horizontal, float vertical) {
        return inset(horizontal, vertical, horizontal, vertical);
    }

    /**
     * Sets the distance to each parent edge in UI pixels.
     *
     * @param left   left inset
     * @param top    top inset
     * @param right  right inset
     * @param bottom bottom inset
     * @return this style for fluent configuration
     */
    public LayoutStyle inset(float left, float top, float right, float bottom) {
        return inset(
                SizeValue.px(left), SizeValue.px(top),
                SizeValue.px(right), SizeValue.px(bottom));
    }

    private LayoutStyle setSize(SizeValue current, SizeValue next, Consumer<SizeValue> setter) {
        SizeValue normalized = next == null ? SizeValue.auto() : next;
        if (Objects.equals(current, normalized)) return this;
        setter.accept(normalized);
        changed();
        return this;
    }

    private void changed() {
        if (updateDepth > 0) {
            pendingChange = true;
            return;
        }
        notifyChanged();
    }

    private void notifyChanged() {
        if (onChanged != null) {
            onChanged.run();
        }
    }

    void setLegacyAlignmentInternal(Alignment horizontal, Alignment vertical) {
        horizontalAlignment = horizontal == null ? Alignment.STRETCH : horizontal;
        verticalAlignment = vertical == null ? Alignment.STRETCH : vertical;
        alignSelf = commonAlignment(horizontalAlignment, verticalAlignment);
    }

    Alignment legacyHorizontalAlignmentInternal() {
        return horizontalAlignment;
    }

    Alignment legacyVerticalAlignmentInternal() {
        return verticalAlignment;
    }

    // -------------------------------------------------------------------------
    // Legacy compatibility API
    // -------------------------------------------------------------------------

    /**
     * Transfers legacy {@link LayoutConstraints} into this {@code LayoutStyle}.
     *
     * <p>Copies preferred and bounding sizes, margin, grow, and alignment from the
     * legacy API. If constraints are absent, {@link LayoutConstraints#DEFAULT} is used.</p>
     *
     * @param constraints legacy API constraints or {@code null}
     * @return this style for fluent configuration
     * @deprecated use {@code LayoutStyle} directly; kept for the transition layer
     * and legacy integrations
     */
    @Deprecated(forRemoval = false)
    public LayoutStyle applyLegacyConstraints(LayoutConstraints constraints) {
        return copyFrom(LayoutStyleLegacyAdapter.fromConstraints(constraints));
    }

    /**
     * Converts the current style into the legacy {@link LayoutConstraints} format.
     *
     * <p>Percentages have no direct equivalent in legacy constraints, so values from
     * {@code fallback} are used for them. {@code auto} for preferred sizes becomes
     * {@link LayoutConstraints#AUTO}, and {@code auto} for max sizes becomes
     * {@link Float#POSITIVE_INFINITY}.</p>
     *
     * @param fallback values for unsupported and percentage fields
     * @return legacy representation of the current layout style
     * @deprecated use {@code LayoutStyle} or immutable layout snapshots directly;
     * kept for backward compatibility
     */
    @Deprecated(forRemoval = false)
    public LayoutConstraints toLegacyConstraints(LayoutConstraints fallback) {
        return LayoutStyleLegacyAdapter.toConstraints(this, fallback);
    }

    /**
     * Returns the legacy horizontal alignment.
     *
     * @return horizontal alignment
     * @deprecated use {@link #alignItems(Align)} or {@link #alignSelf(Align)} for flex alignment
     */
    @Deprecated(forRemoval = false)
    public Alignment horizontalAlignment() {
        return horizontalAlignment;
    }

    /**
     * Sets the legacy horizontal slot alignment of the widget.
     *
     * <p>Retained for code written before flex alignment. In new code, configure
     * {@link #alignItems(Align)} on the parent or {@link #alignSelf(Align)} on the child.</p>
     *
     * @param horizontal horizontal alignment
     * @return this style for fluent configuration
     */
    public LayoutStyle horizontalAlignment(Alignment horizontal) {
        Alignment normalized = horizontal == null ? Alignment.STRETCH : horizontal;
        if (horizontalAlignment == normalized) return this;
        horizontalAlignment = normalized;
        alignSelf = commonAlignment(normalized, verticalAlignment);
        changed();
        return this;
    }

    /**
     * Returns the legacy vertical alignment.
     *
     * @return vertical alignment
     * @deprecated use {@link #alignItems(Align)} or {@link #alignSelf(Align)} for flex alignment
     */
    @Deprecated(forRemoval = false)
    public Alignment verticalAlignment() {
        return verticalAlignment;
    }

    /**
     * Sets the legacy vertical slot alignment of the widget.
     *
     * <p>Retained for compatibility. In a flex container, alignment depends on the
     * main axis direction, so it is usually clearer to apply {@link #alignItems(Align)}
     * on the parent or {@link #alignSelf(Align)} on the child.</p>
     *
     * @param vertical vertical alignment
     * @return this style for fluent configuration
     */
    public LayoutStyle verticalAlignment(Alignment vertical) {
        Alignment normalized = vertical == null ? Alignment.STRETCH : vertical;
        if (verticalAlignment == normalized) return this;
        verticalAlignment = normalized;
        alignSelf = commonAlignment(horizontalAlignment, normalized);
        changed();
        return this;
    }

    /**
     * Sets legacy horizontal and vertical alignment.
     *
     * @param horizontal horizontal alignment; {@code null} normalizes to {@link Alignment#STRETCH}
     * @param vertical   vertical alignment; {@code null} normalizes to {@link Alignment#STRETCH}
     * @return this style for fluent configuration
     * @deprecated for flex containers, use {@link #alignItems(Align)} on the parent
     * and {@link #alignSelf(Align)} on the child widget
     */
    @Deprecated(forRemoval = false)
    public LayoutStyle align(Alignment horizontal, Alignment vertical) {
        Alignment normalizedHorizontal = horizontal == null ? Alignment.STRETCH : horizontal;
        Alignment normalizedVertical = vertical == null ? Alignment.STRETCH : vertical;
        if (horizontalAlignment == normalizedHorizontal && verticalAlignment == normalizedVertical) return this;
        horizontalAlignment = normalizedHorizontal;
        verticalAlignment = normalizedVertical;
        alignSelf = commonAlignment(normalizedHorizontal, normalizedVertical);
        changed();
        return this;
    }
}

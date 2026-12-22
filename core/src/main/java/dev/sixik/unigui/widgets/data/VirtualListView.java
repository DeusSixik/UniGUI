package dev.sixik.unigui.widgets.data;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.input.HitTestChildren;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.EdgeInsets;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.layout.LayoutStyle;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.selection.IndexSelectionModel;
import dev.sixik.unigui.api.selection.SelectionMode;
import dev.sixik.unigui.api.style.MutableStyle;
import dev.sixik.unigui.api.style.StyleKey;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.StylePart;
import dev.sixik.unigui.api.style.VirtualListViewMode;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.virtualization.FixedRowVirtualizer;
import dev.sixik.unigui.api.virtualization.VirtualRange;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.impl.widget.ChildSlot;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.StackPanel;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.ScrollBar;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;

import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectIterator;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntFunction;

/**
 * Виртуализированное представление большого набора элементов в виде списка или сетки.
 *
 * <p>Геометрия и поведение могут задаваться общим {@code StylePack} через ключи
 * {@link StyleKeys#VIRTUAL_LIST_VIEW_MODE}, {@link StyleKeys#VIRTUAL_LIST_GRID_CELL_WIDTH},
 * {@link StyleKeys#VIRTUAL_LIST_GRID_CELL_HEIGHT} и остальные
 * {@code VIRTUAL_LIST_*} свойства. Fluent-методы записывают те же ключи в inline-style
 * конкретного экземпляра и поэтому имеют приоритет над темой.</p>
 *
 * <pre>{@code
 * StylePack pack = StylePack.create("files")
 *         .putStyle(VirtualListView.STYLE_TYPE, new MutableStyle()
 *                 .put(StyleKeys.VIRTUAL_LIST_VIEW_MODE, VirtualListViewMode.GRID)
 *                 .put(StyleKeys.VIRTUAL_LIST_GRID_CELL_WIDTH, 120.0f)
 *                 .put(StyleKeys.VIRTUAL_LIST_GRID_CELL_HEIGHT, 140.0f)
 *                 .put(StyleKeys.VIRTUAL_LIST_COLUMN_GAP, 8.0f));
 * }</pre>
 */
@XamlWidget("VirtualListView")
@WikiPage(
        title = "VirtualListView",
        slug = "virtual-list-view",
        category = "<key:virtual.list.view.category>",
        summary = "<key:virtual.list.view.summary>",
        order = 10)
@WikiSection(
        title = "<key:virtual.list.view.section.when.title>",
        order = 10,
        markdown = "<key:virtual.list.view.section.when.body>")
@WikiSection(
        title = "<key:virtual.list.view.section.style.title>",
        order = 20,
        markdown = "<key:virtual.list.view.section.style.body>")
@WikiExample(
        title = "<key:virtual.list.view.example.grid.title>",
        order = 10,
        code = """
                VirtualListView view = new VirtualListView()
                        .viewMode(VirtualListView.ViewMode.GRID)
                        .gridCellWidth(120.0f)
                        .gridCellHeight(144.0f)
                        .itemCount(entries.size())
                        .itemFactory(index -> createEntryCard(entries.get(index)));
                
                view.layout(style -> style
                        .padding(12.0f)
                        .columnGap(8.0f)
                        .rowGap(12.0f));
                """)
@AiDoc(
        summary = "Virtualizes a large data set with switchable GRID and LIST presentation modes.",
        purpose = "Displays only the visible portion of a model while preserving stable model indices in list and grid modes.",
        useWhen = {"The collection contains many similar records.", "The UI must switch between a list and responsive grid without changing the data model."},
        criticalRules = {
                "`itemFactory` receives the absolute data-item index, not a grid-row index.",
                "Do not add children manually: content is created through `itemFactory` and managed by the virtualizer.",
                "Keep `itemCount` current; count and mode changes invalidate layout and visual state automatically.",
                "The offscreen cache retains widgets for the same index and does not reuse an instance for a different index."
        },
        related = {"VirtualTableView", "GridBox", "ScrollView"},
        examples = @AiDoc.Example(
                title = "Responsive grid",
                order = 10,
                code = """
                        VirtualListView view = new VirtualListView()
                                .viewMode(VirtualListView.ViewMode.GRID)
                                .gridCellWidth(120.0f)
                                .gridCellHeight(144.0f)
                                .itemCount(entries.size())
                                .itemFactory(index -> createEntryCard(entries.get(index)));
                        
                        view.layout(style -> style
                                .padding(12.0f)
                                .columnGap(8.0f)
                                .rowGap(12.0f));
                        """))
public class VirtualListView extends VirtualView<VirtualListView> implements HitTestChildren {
    public static final String STYLE_TYPE = dev.sixik.unigui.api.style.StyleIds.Widget.VIRTUAL_LIST_VIEW;
    private static final float SCROLLBAR_WIDTH = ScrollBar.DEFAULT_SIZE;
    private static final float SCROLLBAR_GAP = ScrollBar.DEFAULT_GAP;
    private static final MutableColor SELECTED_ROW_COLOR = new MutableColor(0.18f, 0.45f, 0.75f, 0.35f);
    private static final MutableColor ACTIVE_ROW_COLOR = new MutableColor(1.0f, 1.0f, 1.0f, 0.70f);
    private final ScrollBar verticalScrollBar = new ScrollBar().orientation(Orientation.VERTICAL);
    private final FixedRowVirtualizer virtualizer = new FixedRowVirtualizer();
    private final IndexSelectionModel selection = new IndexSelectionModel();
    private final Int2ObjectLinkedOpenHashMap<Widget> realized = new Int2ObjectLinkedOpenHashMap<>();
    private final Int2ObjectLinkedOpenHashMap<Widget> recycled = new Int2ObjectLinkedOpenHashMap<>();
    private int[] realizedIndexSnapshot = new int[0];
    private Widget[] realizedWidgetSnapshot = new Widget[0];
    private boolean realizedSnapshotDirty = true;
    private List<Widget> childrenView = Collections.emptyList();
    private boolean childrenViewDirty = true;
    private boolean childrenViewIncludesVerticalScrollBar;
    private IntFunction<? extends Widget> itemFactory = index -> new Label(String.valueOf(index));
    private WidgetRender backgroundRenderer;
    private WidgetRender foregroundRenderer;
    private int gridColumns = 1;
    private int activeIndex = -1;
    private float savedScroll;
    private int pendingActiveIndex = -1;
    private int itemCount;
    /**
     * Место из последнего замера: элементы, созданные при раскладке, замеряются с ним же.
     */
    private LayoutContext measuredWith;

    public VirtualListView() {
        super(StylePart.VIRTUAL_LIST);
        focusable(true);
        verticalScrollBar.setParentInternal(this);
        verticalScrollBar.onValueChanged(event -> scrollTo(event.newValue()));
    }

    private static float sanitizePositive(Float value, float fallback) {
        return value != null && Float.isFinite(value) ? Math.max(1.0f, value) : fallback;
    }

    private static float sanitizeNonNegative(Float value, float fallback) {
        return value != null && Float.isFinite(value) ? Math.max(0.0f, value) : fallback;
    }

    @Override
    protected String styleType() {
        return STYLE_TYPE;
    }

    @Override
    public VirtualListView layout(Consumer<LayoutStyle> update) {
        super.layout(update);
        return this;
    }

    @Override
    public VirtualListView style(String declarations) {
        super.style(declarations);
        syncVirtualizerConfiguration();
        trimRecycled();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    @Override
    public VirtualListView style(Consumer<MutableStyle> update) {
        super.style(update);
        syncVirtualizerConfiguration();
        trimRecycled();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    @Override
    public VirtualListView styleClear() {
        super.styleClear();
        syncVirtualizerConfiguration();
        trimRecycled();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    public ViewMode viewMode() {
        return effectiveViewMode() == VirtualListViewMode.GRID ? ViewMode.GRID : ViewMode.LIST;
    }

    @AiDoc(section = "Core Configuration & Builder Methods", sectionOrder = 10, order = 10,
            summary = "Switches virtual items between `LIST` and `GRID` presentation.")
    @XamlProperty(value = "viewMode", category = "Layout", defaultValue = "list", description = "Virtual item presentation mode: list or grid.")
    public VirtualListView viewMode(ViewMode viewMode) {
        ViewMode normalized = viewMode == null ? ViewMode.LIST : viewMode;
        style(value -> value.put(StyleKeys.VIRTUAL_LIST_VIEW_MODE,
                normalized == ViewMode.GRID ? VirtualListViewMode.GRID : VirtualListViewMode.LIST));
        return this;
    }

    @AiDoc(section = "Core Configuration & Builder Methods", sectionOrder = 10, order = 20,
            summary = "Convenience toggle: `true` enables `GRID`, while `false` selects `LIST`.")
    public VirtualListView grid(boolean grid) {
        return viewMode(grid ? ViewMode.GRID : ViewMode.LIST);
    }

    public float gridCellWidth() {
        return sanitizePositive(styleValue(StyleKeys.VIRTUAL_LIST_GRID_CELL_WIDTH, 96.0f), 96.0f);
    }

    @AiDoc(section = "Core Configuration & Builder Methods", sectionOrder = 10, order = 50,
            summary = "Sets preferred cell width used to calculate the responsive column count.")
    @XamlProperty(value = "gridCellWidth", category = "Layout", defaultValue = "96", description = "Preferred grid cell width used for responsive column auto-fit.")
    public VirtualListView gridCellWidth(float width) {
        float normalized = Float.isFinite(width) ? Math.max(1.0f, width) : 96.0f;
        style(value -> value.put(StyleKeys.VIRTUAL_LIST_GRID_CELL_WIDTH, normalized));
        return this;
    }

    public float gridCellHeight() {
        return sanitizePositive(styleValue(StyleKeys.VIRTUAL_LIST_GRID_CELL_HEIGHT, 96.0f), 96.0f);
    }

    @AiDoc(section = "Core Configuration & Builder Methods", sectionOrder = 10, order = 60,
            summary = "Sets the fixed grid-row height in UI pixels.")
    @XamlProperty(value = "gridCellHeight", category = "Layout", defaultValue = "96", description = "Fixed height of a virtual grid row.")
    public VirtualListView gridCellHeight(float height) {
        float normalized = Float.isFinite(height) ? Math.max(1.0f, height) : 96.0f;
        style(value -> value.put(StyleKeys.VIRTUAL_LIST_GRID_CELL_HEIGHT, normalized));
        return this;
    }

    /**
     * Sets a fixed column count; zero restores width-based auto-fit.
     */
    @AiDoc(section = "Core Configuration & Builder Methods", sectionOrder = 10, order = 70,
            summary = "Sets a fixed column count; `0` enables responsive fitting to the available width.")
    @XamlProperty(value = "gridColumns", category = "Layout", defaultValue = "0", description = "Fixed grid column count; zero fits columns to available width.")
    public VirtualListView gridColumns(int columns) {
        int normalized = Math.max(0, columns);
        style(value -> value.put(StyleKeys.VIRTUAL_LIST_GRID_COLUMNS, normalized));
        return this;
    }

    public int gridColumns() {
        return viewMode() == ViewMode.GRID ? gridColumns : 1;
    }

    /**
     * Returns the configured fixed count, or zero while responsive auto-fit is enabled.
     */
    public int configuredGridColumns() {
        return Math.max(0, styleValue(StyleKeys.VIRTUAL_LIST_GRID_COLUMNS, 0));
    }

    public int itemCount() {
        return itemCount;
    }

    @AiDoc(section = "Core Configuration & Builder Methods", sectionOrder = 10, order = 30,
            summary = "Sets the total number of model items; `0` keeps the view empty.")
    @XamlProperty(value = "itemCount", category = "Data", defaultValue = "0", description = "Number of virtual items exposed by the view.")
    public VirtualListView itemCount(int itemCount) {
        int normalizedCount = Math.max(0, itemCount);
        if (this.itemCount == normalizedCount) return this;
        List<Integer> oldSelection = selection.selectedIndices();
        if (previewIndex() >= normalizedCount) clearPartPreview();
        this.itemCount = normalizedCount;
        syncVirtualizerConfiguration();
        activeIndex = clampIndexOrNone(pendingActiveIndex >= 0 ? pendingActiveIndex : activeIndex);
        pruneRealized();
        pruneRecycled();
        emitSelectionChangeIfChanged(oldSelection, selection.retainWithin(this.itemCount));
        updateScrollOffset(virtualizer.scrollOffset());
        if (pendingActiveIndex >= 0 && activeIndex >= 0) ensureActiveVisible();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    private void syncVirtualizerConfiguration() {
        virtualizer.overscan(overscan());
        if (viewMode() == ViewMode.GRID) {
            int configuredColumns = configuredGridColumns();
            gridColumns = configuredColumns > 0 ? configuredColumns : calculateGridColumns();
            virtualizer.itemExtent(gridCellHeight() + effectiveRowGap());
            virtualizer.itemCount(itemCount == 0 ? 0 : (itemCount - 1) / gridColumns + 1);
        } else {
            gridColumns = 1;
            virtualizer.itemExtent(itemHeight() + effectiveRowGap());
            virtualizer.itemCount(itemCount);
        }
    }

    private VirtualListViewMode effectiveViewMode() {
        return styleValue(StyleKeys.VIRTUAL_LIST_VIEW_MODE, VirtualListViewMode.LIST);
    }

    private float effectiveRowGap() {
        return sanitizeNonNegative(styleValue(
                StyleKeys.VIRTUAL_LIST_ROW_GAP, layoutStyle().rowGap()), layoutStyle().rowGap());
    }

    private float effectiveColumnGap() {
        return sanitizeNonNegative(styleValue(
                StyleKeys.VIRTUAL_LIST_COLUMN_GAP, layoutStyle().columnGap()), layoutStyle().columnGap());
    }

    private EdgeInsets effectivePadding() {
        return styleValue(StyleKeys.VIRTUAL_LIST_PADDING, layoutStyle().padding());
    }

    private int rowCount() {
        return virtualizer.itemCount();
    }

    private float rowExtent() {
        return (viewMode() == ViewMode.GRID ? gridCellHeight() : itemHeight()) + effectiveRowGap();
    }

    private int calculateGridColumns() {
        EdgeInsets padding = effectivePadding();
        float width = Math.max(0.0f, layoutBounds().width() - padding.horizontal());
        float height = Math.max(0.0f, layoutBounds().height() - padding.vertical());
        float gap = effectiveColumnGap();
        float stride = gridCellWidth() + gap;
        int columns = Math.max(1, (int) Math.floor((width + gap) / stride));
        int rows = itemCount == 0 ? 0 : (itemCount - 1) / columns + 1;
        float rowGap = effectiveRowGap();
        if (rows * (gridCellHeight() + rowGap) - rowGap <= height) return columns;
        return Math.max(1, (int) Math.floor((width - SCROLLBAR_WIDTH - SCROLLBAR_GAP + gap) / stride));
    }

    public float itemHeight() {
        return sanitizePositive(styleValue(StyleKeys.VIRTUAL_LIST_ITEM_HEIGHT, 18.0f), 18.0f);
    }

    @AiDoc(section = "Core Configuration & Builder Methods", sectionOrder = 10, order = 80,
            summary = "Sets the fixed list-row height in UI pixels.")
    @XamlProperty(value = "itemHeight", category = "Layout", defaultValue = "18", description = "Fixed row height used by virtualization.")
    public VirtualListView itemHeight(float itemHeight) {
        float normalized = Float.isFinite(itemHeight) ? Math.max(1.0f, itemHeight) : 18.0f;
        style(value -> value.put(StyleKeys.VIRTUAL_LIST_ITEM_HEIGHT, normalized));
        return this;
    }

    public int overscan() {
        return Math.max(0, styleValue(StyleKeys.VIRTUAL_LIST_OVERSCAN, 1));
    }

    @AiDoc(section = "Core Configuration & Builder Methods", sectionOrder = 10, order = 90,
            summary = "Sets the number of extra rows realized before and after the visible viewport.")
    @XamlProperty(value = "overscan", category = "Behavior", defaultValue = "1", description = "Extra rows realized above and below the viewport.")
    public VirtualListView overscan(int overscan) {
        style(value -> value.put(StyleKeys.VIRTUAL_LIST_OVERSCAN, Math.max(0, overscan)));
        return this;
    }

    @AiDoc(
            summary = "Creates a widget for the specified data index.",
            purpose = "Keeps the data model separate from temporarily realized UI items.",
            constraints = "In GRID mode the index identifies an item, not a grid row; null restores the index-based Label factory.",
            section = "Core Configuration & Builder Methods",
            sectionOrder = 10,
            order = 40)
    @WikiMethod(
            title = "<key:virtual.list.view.item.factory.title>",
            summary = "<key:virtual.list.view.item.factory.summary>",
            order = 20)
    @WikiReturn("<key:virtual.list.view.item.factory.return>")
    @WikiExample(
            title = "<key:virtual.list.view.item.factory.example.title>",
            code = "view.itemFactory(index -> createCard(entries.get(index)));",
            order = 10)
    public VirtualListView itemFactory(
            @WikiParameter(name = "itemFactory", description = "<key:virtual.list.view.item.factory.parameter>")
            IntFunction<? extends Widget> itemFactory) {
        clearPartPreview();
        this.itemFactory = itemFactory == null ? index -> new Label(String.valueOf(index)) : itemFactory;
        clearRealized();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    public int offscreenCacheSize() {
        return Math.max(0, styleValue(StyleKeys.VIRTUAL_LIST_OFFSCREEN_CACHE_SIZE, 0));
    }

    @AiDoc(section = "Core Configuration & Builder Methods", sectionOrder = 10, order = 100,
            summary = "Limits offscreen widgets retained for the same index; `0` disables caching.")
    @XamlProperty(value = "offscreenCacheSize", category = "Behavior", defaultValue = "0", description = "Maximum number of recycled offscreen row widgets retained.")
    public VirtualListView offscreenCacheSize(int offscreenCacheSize) {
        int normalized = Math.max(0, offscreenCacheSize);
        style(value -> value.put(StyleKeys.VIRTUAL_LIST_OFFSCREEN_CACHE_SIZE, normalized));
        return this;
    }

    @AiDoc(section = "Scrolling & Position", sectionOrder = 30, order = 10,
            summary = "Returns the current vertical scroll position in UI pixels.")
    public float scrollY() {
        return virtualizer.scrollOffset();
    }

    @AiDoc(section = "Scrolling & Position", sectionOrder = 30, order = 50,
            summary = "Sets vertical scrolling in UI pixels per wheel/page delta unit.")
    @XamlProperty(value = "scrollStep", category = "Behavior", defaultValue = "16", description = "UI pixels scrolled per wheel/page delta unit.")
    public VirtualListView scrollStep(float scrollStep) {
        float normalized = Float.isFinite(scrollStep) ? Math.max(1.0f, scrollStep) : 16.0f;
        style(value -> value.put(StyleKeys.VIRTUAL_LIST_SCROLL_STEP, normalized));
        return this;
    }

    @AiDoc(section = "Scrolling & Position", sectionOrder = 30, order = 60,
            summary = "Returns the configured scroll step in UI pixels.")
    public float scrollStep() {
        return sanitizePositive(styleValue(StyleKeys.VIRTUAL_LIST_SCROLL_STEP, 16.0f), 16.0f);
    }

    public boolean consumeWheelAtScrollBounds() {
        return styleValue(StyleKeys.VIRTUAL_LIST_CONSUME_WHEEL_AT_BOUNDS, true);
    }

    @XamlProperty(value = "consumeWheelAtScrollBounds", category = "Behavior", defaultValue = "true", description = "Whether wheel events are consumed at scroll range boundaries.")
    public VirtualListView consumeWheelAtScrollBounds(boolean consumeWheelAtScrollBounds) {
        style(value -> value.put(StyleKeys.VIRTUAL_LIST_CONSUME_WHEEL_AT_BOUNDS, consumeWheelAtScrollBounds));
        return this;
    }

    public float contentHeight() {
        syncVirtualizerConfiguration();
        int rows = rowCount();
        return Math.max(0.0f, rows * virtualizer.itemExtent() - (rows > 0 ? effectiveRowGap() : 0.0f));
    }

    public float maxScrollY() {
        EdgeInsets padding = effectivePadding();
        return Math.max(0.0f, contentHeight() - Math.max(0.0f, layoutBounds().height() - padding.vertical()));
    }

    public int firstVisibleIndex() {
        return realizedRange().firstIndex();
    }

    public int lastVisibleIndexExclusive() {
        return realizedRange().lastIndexExclusive();
    }

    public VirtualRange realizedRange() {
        syncVirtualizerConfiguration();
        VirtualRange rows = virtualizer.visibleRange();
        if (viewMode() != ViewMode.GRID) return rows;
        return new VirtualRange(Math.min(itemCount, rows.firstIndex() * gridColumns),
                Math.min(itemCount, rows.lastIndexExclusive() * gridColumns));
    }

    public int realizedCount() {
        return realizedRange().count();
    }

    public SelectionMode selectionMode() {
        return selection.mode();
    }

    @AiDoc(section = "Selection & Navigation", sectionOrder = 20, order = 10,
            summary = "Sets `SINGLE` or `MULTIPLE` selection mode.")
    @XamlProperty(value = "selectionMode", category = "Behavior", defaultValue = "single", description = "Selection mode used by list rows.")
    public VirtualListView selectionMode(SelectionMode mode) {
        List<Integer> oldSelection = selection.selectedIndices();
        selection.mode(mode);
        emitSelectionChangeIfChanged(oldSelection, !oldSelection.equals(selection.selectedIndices()));
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(section = "Selection & Navigation", sectionOrder = 20, order = 20,
            summary = "Returns the selected index, or `-1` when no item is selected.")
    public int selectedIndex() {
        return selection.selectedIndex();
    }

    @AiDoc(section = "Selection & Navigation", sectionOrder = 20, order = 30,
            summary = "Returns the selected model indices.")
    public List<Integer> selectedIndices() {
        return selection.selectedIndices();
    }

    public boolean isSelectedIndex(int index) {
        return selection.isSelected(index);
    }

    @AiDoc(section = "Selection & Navigation", sectionOrder = 20, order = 70,
            summary = "Returns the keyboard-navigation active index, or `-1`.")
    public int activeIndex() {
        return activeIndex;
    }

    @AiDoc(section = "Selection & Navigation", sectionOrder = 20, order = 80,
            summary = "Sets the keyboard-navigation active index and scrolls it into view.")
    @XamlProperty(value = "activeIndex", category = "Behavior", defaultValue = "-1", description = "Initial keyboard/navigation active row index.")
    public VirtualListView activeIndex(int index) {
        if (index >= 0 && itemCount <= 0) {
            pendingActiveIndex = index;
        } else {
            pendingActiveIndex = -1;
        }
        int normalized = clampIndexOrNone(index);
        if (activeIndex == normalized) {
            ensureActiveVisible();
            return this;
        }
        activeIndex = normalized;
        ensureActiveVisible();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(section = "Selection & Navigation", sectionOrder = 20, order = 40,
            summary = "Selects an index and makes it active for navigation.")
    public VirtualListView selectIndex(int index) {
        List<Integer> oldSelection = selection.selectedIndices();
        pendingActiveIndex = -1;
        activeIndex = clampIndexOrNone(index);
        emitSelectionChangeIfChanged(oldSelection, selection.select(index));
        ensureActiveVisible();
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(section = "Selection & Navigation", sectionOrder = 20, order = 50,
            summary = "Toggles selection for the specified index.")
    public VirtualListView toggleIndex(int index) {
        List<Integer> oldSelection = selection.selectedIndices();
        emitSelectionChangeIfChanged(oldSelection, selection.toggle(index));
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(section = "Selection & Navigation", sectionOrder = 20, order = 60,
            summary = "Clears all selected indices.")
    public VirtualListView clearSelection() {
        List<Integer> oldSelection = selection.selectedIndices();
        emitSelectionChangeIfChanged(oldSelection, selection.clear());
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(section = "Selection & Navigation", sectionOrder = 20, order = 90,
            summary = "Registers a selection-change listener and returns a subscription used to unsubscribe.")
    public EventSubscription onSelectionChanged(EventListener<? super SelectionChangedEvent> listener) {
        return on(SelectionChangedEvent.TYPE, listener);
    }

    public ScrollBar verticalScrollBar() {
        return verticalScrollBar;
    }

    /** Overrides selection painting below the realized rows, inside the viewport. */
    public VirtualListView backgroundRenderer(WidgetRender renderer) {
        if (backgroundRenderer != renderer) {
            backgroundRenderer = renderer;
            invalidate(InvalidationFlags.VISUAL);
        }
        return this;
    }

    /** Overrides focus painting above the realized rows, inside the viewport. */
    public VirtualListView foregroundRenderer(WidgetRender renderer) {
        if (foregroundRenderer != renderer) {
            foregroundRenderer = renderer;
            invalidate(InvalidationFlags.VISUAL);
        }
        return this;
    }

    @AiDoc(section = "Scrolling & Position", sectionOrder = 30, order = 20,
            summary = "Sets vertical scroll offset, clamped to the available range.")
    public VirtualListView scrollTo(float y) {
        if (activeIndex >= 0) pendingActiveIndex = -1;
        return updateScrollOffset(y);
    }

    private VirtualListView updateScrollOffset(float y) {
        syncVirtualizerConfiguration();
        updateVirtualizerViewport();
        float before = virtualizer.scrollOffset();
        virtualizer.scrollOffset(Math.min(y, maxScrollY()));
        if (before == virtualizer.scrollOffset()) return this;
        syncScrollBar();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    @AiDoc(section = "Scrolling & Position", sectionOrder = 30, order = 30,
            summary = "Changes vertical scroll offset relative to the current position.")
    public VirtualListView scrollBy(float dy) {
        return scrollTo(virtualizer.scrollOffset() + dy);
    }

    @Override
    public void setUiContextInternal(UIContext uiContext) {
        super.setUiContextInternal(uiContext);
        syncVirtualizerConfiguration();
        trimRecycled();
        verticalScrollBar.setParentInternal(this);
        verticalScrollBar.setUiContextInternal(uiContext);
        for (Widget item : realized.values()) {
            if (item instanceof WidgetBase base) base.setUiContextInternal(uiContext);
        }
    }

    @Override
    public List<Widget> children() {
        boolean includeScrollBar = hasVerticalScrollBar();
        if (childrenViewDirty || childrenViewIncludesVerticalScrollBar != includeScrollBar) {
            Widget[] items = realizedWidgetSnapshot();
            if (items.length == 0 && !includeScrollBar) {
                childrenView = Collections.emptyList();
            } else {
                List<Widget> children = new ObjectArrayList<>(items.length + (includeScrollBar ? 1 : 0));
                Collections.addAll(children, items);
                if (includeScrollBar) {
                    children.add(verticalScrollBar);
                }
                childrenView = Collections.unmodifiableList(children);
            }
            childrenViewIncludesVerticalScrollBar = includeScrollBar;
            childrenViewDirty = false;
        }
        return childrenView;
    }

    @Override
    public void measure(LayoutContext context) {
        if (visibility() == Visibility.COLLAPSED) {
            setDesiredSize(0.0f, 0.0f);
            return;
        }
        syncVirtualizerConfiguration();
        measuredWith = context;
        float desiredWidth = 0.0f;
        for (Widget item : realizedWidgetSnapshot()) {
            item.measure(context);
            desiredWidth = Math.max(desiredWidth, StackPanel.preferredWidth(item, 0.0f));
        }
        EdgeInsets padding = effectivePadding();
        float desiredHeight = Math.min(contentHeight(), Math.max(0.0f, virtualizer.itemExtent() * 8.0f));
        setDesiredSize(resolveDesiredSize(context,
                desiredWidth + padding.horizontal(), desiredHeight + padding.vertical()));
    }

    @Override
    public void arrange(RectView bounds) {
        super.arrange(bounds);
        if (visibility() == Visibility.COLLAPSED) return;
        syncVirtualizerConfiguration();
        updateVirtualizerViewport();
        virtualizer.scrollOffset(Math.min(virtualizer.scrollOffset(), maxScrollY()));
        if (pendingActiveIndex >= 0 && activeIndex >= 0) ensureActiveVisible();
        arrangePreview();
        updateRealizedWindow();
        arrangeItems();
        arrangeScrollBar();
    }

    @Override
    public void tick(FrameContext frame) {
        if (visibility() != Visibility.VISIBLE) return;
        super.tick(frame);
        for (Widget item : realizedWidgetSnapshot()) {
            if (item.visibility() == Visibility.VISIBLE) {
                item.tick(frame);
            }
        }
        if (hasVerticalScrollBar()) {
            verticalScrollBar.tick(frame);
        }
    }

    @Override
    public List<Widget> hitTestChildren(float x, float y) {
        EdgeInsets padding = effectivePadding();
        float start = layoutBounds().x() + padding.left();
        if (x >= start && x < start + viewportWidth()
                && y >= layoutBounds().y() + padding.top()
                && y < layoutBounds().y() + layoutBounds().height() - padding.bottom()) return children();
        return hasVerticalScrollBar() ? List.of(verticalScrollBar) : List.of();
    }

    @Override
    protected void paintChildren(DrawScope draw, boolean custom) {
        RenderContext context = draw.context();
        EdgeInsets padding = effectivePadding();
        draw.pushClip(layoutBounds().x() + padding.left(), layoutBounds().y() + padding.top(),
                viewportWidth(), Math.max(0.0f, layoutBounds().height() - padding.vertical()));
        try {
            if (backgroundRenderer != null) backgroundRenderer.render(draw, this);
            else if (!custom) paintRowHighlights(draw, false);

            context.pushTextPixelSnap(false);
            try {
                for (Widget item : realizedWidgetSnapshot()) renderChildWithInheritedTransform(context, item);
            } finally {
                context.popTextPixelSnap();
            }

            if (foregroundRenderer != null) foregroundRenderer.render(draw, this);
            else if (!custom) paintRowHighlights(draw, true);
        } finally {
            draw.popClip();
        }
    }

    @Override
    protected void paintForeground(DrawScope draw, boolean custom) {
        if (hasVerticalScrollBar()) renderChildWithInheritedTransform(draw.context(), verticalScrollBar);
    }

    @Override
    public int partCount(StylePart part) {
        return StylePart.VIRTUAL_LIST.contains(part) ? itemCount : 0;
    }

    @Override
    public WidgetState partState(StylePart part, int index, int column) {
        return rowState(index, realized.get(index), isFocused());
    }

    private WidgetState rowState(int index, Widget item, boolean focused) {
        WidgetState forced = previewState(index);
        if (forced != null) return forced;
        WidgetState state = enabled() && (item == null || item.enabled()) ? WidgetState.NORMAL : WidgetState.DISABLED;
        if (selection.isSelected(index)) state = state.and(WidgetState.SELECTED);
        if (item != null && item.hovered()) state = state.and(WidgetState.HOVERED);
        if (focused && index == activeIndex) state = state.and(WidgetState.FOCUSED);
        return state;
    }

    @Override
    protected void saveScroll() {
        savedScroll = scrollY();
    }

    @Override
    protected void restoreScroll() {
        updateScrollOffset(savedScroll);
    }

    @Override
    protected void revealPart(StylePart part, int index, int column) {
        revealItem(index, layoutBounds().height() - effectivePadding().vertical());
    }

    @Override
    protected StyleSource explainStyleFallback(StyleKey<?> key, WidgetState state) {
        if (key.equals(StyleKeys.ACCENT_COLOR)) return new StyleSource("Default", this, null, SELECTED_ROW_COLOR);
        if (key.equals(StyleKeys.FOCUS_RING_COLOR)) return new StyleSource("Default", this, null, ACTIVE_ROW_COLOR);
        return super.explainStyleFallback(key, state);
    }

    private void paintRowHighlights(DrawScope draw, boolean foreground) {
        boolean focused = isFocused();
        if (foreground && !focused && !previewingPart()) return;
        ensureRealizedSnapshot();
        WidgetState base = enabled() ? WidgetState.NORMAL : WidgetState.DISABLED;
        ColorView background = foreground ? null : styleValue(StyleKeys.VIRTUAL_LIST_ROW_COLOR, base, null);
        for (int i = 0; i < realizedWidgetSnapshot.length; i++) {
            int index = realizedIndexSnapshot[i];
            Widget item = realizedWidgetSnapshot[i];
            if (item.visibility() != Visibility.VISIBLE) continue;
            WidgetState state = rowState(index, item, focused);
            var bounds = item.layoutBounds();
            if (foreground) {
                if (state.contains(WidgetState.FOCUSED)) {
                    ColorView color = styleValue(StyleKeys.FOCUS_RING_COLOR, state, ACTIVE_ROW_COLOR);
                    draw.rect(bounds.x(), bounds.y(), bounds.width(), bounds.height(), Paint.stroke(color, 1.0f));
                }
                continue;
            }
            ColorView fill = state == base ? background : styleValue(StyleKeys.VIRTUAL_LIST_ROW_COLOR, state, null);
            if (fill != null && fill.a() > 0) {
                draw.rectFilled(bounds.x(), bounds.y(), bounds.width(), bounds.height(), fill);
            }
            if (state.contains(WidgetState.SELECTED)) {
                ColorView color = styleValue(StyleKeys.ACCENT_COLOR, state, SELECTED_ROW_COLOR);
                draw.rectFilled(bounds.x(), bounds.y(), bounds.width(), bounds.height(), color);
            }
        }
    }

    @Override
    public void handle(Event event) {
        super.handle(event);
        if (event.isCancelled() || !enabled() || !visible()) return;
        if (event instanceof ScrollEvent scroll && scroll.phase() != EventPhase.CAPTURE) {
            float before = virtualizer.scrollOffset();
            scrollBy(-scroll.deltaY() * scrollStep());
            if (before != virtualizer.scrollOffset()) {
                event.cancel();
            } else if (consumeWheelAtScrollBounds() && scroll.deltaY() != 0.0f && maxScrollY() > 0.0f) {
                event.cancel();
            }
        } else if (event instanceof KeyPressedEvent key && key.phase() != EventPhase.CAPTURE) {
            if (handleKey(key.keyCode(), key.modifiers())) {
                event.cancel();
            }
        } else if (event instanceof PointerPressedEvent pointer
                && pointer.phase() != EventPhase.CAPTURE
                && pointer.button() == PointerButton.PRIMARY
                && localX(pointer) >= effectivePadding().left()
                && localX(pointer) < effectivePadding().left() + viewportWidth()
                && localY(pointer) >= effectivePadding().top()
                && localY(pointer) < layoutBounds().height() - effectivePadding().bottom()) {
            int index = indexAt(localX(pointer), localY(pointer));
            if (index >= 0) {
                requestFocus();
                pendingActiveIndex = -1;
                activeIndex = index;
                selectFromPointer(index, 0);
                event.cancel();
            }
        }
    }

    @Override
    public void dispose() {
        clearRealized();
        ChildSlot.detach(verticalScrollBar);
        verticalScrollBar.dispose();
        super.dispose();
    }

    private void updateRealizedWindow() {
        updateVirtualizerViewport();
        VirtualRange range = virtualizer.visibleRange();
        int first = viewMode() == ViewMode.GRID ? range.firstIndex() * gridColumns : range.firstIndex();
        int last = viewMode() == ViewMode.GRID
                ? Math.min(itemCount, range.lastIndexExclusive() * gridColumns)
                : range.lastIndexExclusive();
        ObjectIterator<Int2ObjectMap.Entry<Widget>> iterator = realized.int2ObjectEntrySet().iterator();
        while (iterator.hasNext()) {
            Int2ObjectMap.Entry<Widget> entry = iterator.next();
            int index = entry.getIntKey();
            if (index < first || index >= last) {
                ChildSlot.detach(entry.getValue());
                recycleItem(index, entry.getValue());
                iterator.remove();
                markRealizedSnapshotDirty();
            }
        }

        for (int index = first; index < last; index++) {
            if (!realized.containsKey(index)) {
                Widget item = realizeItem(index);
                // Замер списка уже прошёл: без своего замера элемент разложился бы с нулевым размером.
                try {
                    if (measuredWith != null) item.measure(measuredWith);
                } catch (RuntimeException | Error failure) {
                    ChildSlot.detach(item);
                    item.dispose();
                    throw failure;
                }
                realized.put(index, item);
                markRealizedSnapshotDirty();
            }
        }
    }

    private Widget realizeItem(int index) {
        Widget item = recycled.remove(index);
        if (item == null || item.parent() != null) item = itemFactory.apply(index);
        if (item == null) item = new Label(String.valueOf(index));
        if (item.parent() != null) throw new IllegalArgumentException("Row factory returned an attached widget for index " + index);
        ChildSlot.validate(this, item);
        ChildSlot.attach(this, item);
        return item;
    }

    private static void disposeRecycled(Widget row) {
        // An offscreen row may have joined another container since it was detached.
        if (row.parent() == null) row.dispose();
    }

    private void recycleItem(int index, Widget item) {
        if (offscreenCacheSize() <= 0 || index < 0 || index >= itemCount) {
            item.dispose();
            return;
        }
        Widget previous = recycled.put(index, item);
        if (previous != null && previous != item) {
            disposeRecycled(previous);
        }
        trimRecycled();
    }

    private void arrangeItems() {
        EdgeInsets padding = effectivePadding();
        float x = layoutBounds().x() + padding.left();
        float width = viewportWidth();
        boolean grid = viewMode() == ViewMode.GRID;
        int columns = grid ? gridColumns : 1;
        float gap = grid ? effectiveColumnGap() : 0.0f;
        float cellWidth = Math.max(0.0f, (width - (columns - 1) * gap) / columns);
        float height = grid ? gridCellHeight() : itemHeight();
        ensureRealizedSnapshot();
        for (int i = 0; i < realizedWidgetSnapshot.length; i++) {
            int index = realizedIndexSnapshot[i];
            int row = grid ? index / columns : index;
            int column = grid ? index % columns : 0;
            float y = layoutBounds().y() + padding.top() + virtualizer.itemOffset(row);
            StackPanel.arrangeChild(realizedWidgetSnapshot[i], x + column * (cellWidth + gap), y, cellWidth, height);
        }
    }

    private void arrangeScrollBar() {
        if (!hasVerticalScrollBar()) return;
        EdgeInsets padding = effectivePadding();
        verticalScrollBar.arrange(new MutableRect(
                layoutBounds().x() + layoutBounds().width() - padding.right() - SCROLLBAR_WIDTH,
                layoutBounds().y() + padding.top(),
                SCROLLBAR_WIDTH,
                Math.max(0.0f, layoutBounds().height() - padding.vertical())));
        syncScrollBar();
    }

    private void syncScrollBar() {
        EdgeInsets padding = effectivePadding();
        verticalScrollBar
                .range(0.0f, maxScrollY())
                .pageSize(Math.max(1.0f, layoutBounds().height() - padding.vertical()))
                .step(scrollStep())
                .silentValue(virtualizer.scrollOffset());
    }

    private boolean hasVerticalScrollBar() {
        return maxScrollY() > 0.0f;
    }

    private float viewportWidth() {
        EdgeInsets padding = effectivePadding();
        return Math.max(0.0f, layoutBounds().width() - padding.horizontal()
                - (hasVerticalScrollBar() ? SCROLLBAR_WIDTH + SCROLLBAR_GAP : 0.0f));
    }

    private void pruneRealized() {
        boolean changed = false;
        ObjectIterator<Int2ObjectMap.Entry<Widget>> iterator = realized.int2ObjectEntrySet().iterator();
        while (iterator.hasNext()) {
            Int2ObjectMap.Entry<Widget> entry = iterator.next();
            if (entry.getIntKey() >= itemCount) {
                ChildSlot.detach(entry.getValue());
                entry.getValue().dispose();
                iterator.remove();
                changed = true;
            }
        }
        if (changed) {
            markRealizedSnapshotDirty();
        }
    }

    private void pruneRecycled() {
        ObjectIterator<Int2ObjectMap.Entry<Widget>> iterator = recycled.int2ObjectEntrySet().iterator();
        while (iterator.hasNext()) {
            Int2ObjectMap.Entry<Widget> entry = iterator.next();
            if (entry.getIntKey() >= itemCount) {
                disposeRecycled(entry.getValue());
                iterator.remove();
            }
        }
        trimRecycled();
    }

    private void trimRecycled() {
        int cacheSize = offscreenCacheSize();
        if (cacheSize <= 0) {
            clearRecycled();
            return;
        }
        ObjectIterator<Int2ObjectMap.Entry<Widget>> iterator = recycled.int2ObjectEntrySet().iterator();
        while (recycled.size() > cacheSize && iterator.hasNext()) {
            Int2ObjectMap.Entry<Widget> entry = iterator.next();
            disposeRecycled(entry.getValue());
            iterator.remove();
        }
    }

    private void clearRealized() {
        for (Widget item : realized.values()) {
            ChildSlot.detach(item);
            item.dispose();
        }
        realized.clear();
        markRealizedSnapshotDirty();
        clearRecycled();
    }

    private void clearRecycled() {
        for (Widget item : recycled.values()) {
            disposeRecycled(item);
        }
        recycled.clear();
    }

    private Widget[] realizedWidgetSnapshot() {
        ensureRealizedSnapshot();
        return realizedWidgetSnapshot;
    }

    private void ensureRealizedSnapshot() {
        if (!realizedSnapshotDirty) return;
        int[] sortedIndices = realized.keySet().toIntArray();
        Arrays.sort(sortedIndices);
        int size = sortedIndices.length;
        if (realizedIndexSnapshot.length != size) {
            realizedIndexSnapshot = new int[size];
        }
        if (realizedWidgetSnapshot.length != size) {
            realizedWidgetSnapshot = new Widget[size];
        }
        int i = 0;
        for (int index : sortedIndices) {
            realizedIndexSnapshot[i] = index;
            realizedWidgetSnapshot[i] = realized.get(index);
            i++;
        }
        realizedSnapshotDirty = false;
    }

    private void markRealizedSnapshotDirty() {
        realizedSnapshotDirty = true;
        childrenViewDirty = true;
    }

    private void updateVirtualizerViewport() {
        virtualizer.itemExtent(rowExtent());
        virtualizer.viewportExtent(Math.max(0.0f, layoutBounds().height() - effectivePadding().vertical()));
    }

    private int indexAt(float localX, float localY) {
        EdgeInsets padding = effectivePadding();
        float contentY = localY - padding.top();
        if (contentY < 0.0f) return -1;
        int row = (int) Math.floor((contentY + virtualizer.scrollOffset()) / rowExtent());
        float rowPosition = (contentY + virtualizer.scrollOffset()) - row * rowExtent();
        float itemExtent = viewMode() == ViewMode.GRID ? gridCellHeight() : itemHeight();
        if (rowPosition < 0.0f || rowPosition >= itemExtent) return -1;
        if (viewMode() != ViewMode.GRID) return row >= 0 && row < itemCount ? row : -1;
        float contentX = localX - padding.left();
        float gap = effectiveColumnGap();
        float cellWidth = Math.max(1.0f, (viewportWidth() - Math.max(0, gridColumns - 1) * gap) / gridColumns);
        int column = (int) Math.floor(contentX / (cellWidth + gap));
        if (contentX < 0.0f || column < 0 || column >= gridColumns
                || contentX - column * (cellWidth + gap) >= cellWidth) return -1;
        int index = row * gridColumns + column;
        return index >= 0 && index < itemCount ? index : -1;
    }

    private float localX(PointerPressedEvent pointer) {
        return pointer.rootX() - layoutBounds().x();
    }

    private float localY(PointerPressedEvent pointer) {
        return pointer.rootY() - layoutBounds().y();
    }

    private void selectFromPointer(int index, int modifiers) {
        List<Integer> oldSelection = selection.selectedIndices();
        boolean changed;
        if (KeyModifiers.has(modifiers, KeyModifiers.SHIFT)) {
            changed = selection.selectRange(index);
        } else if (KeyModifiers.has(modifiers, KeyModifiers.CONTROL)) {
            changed = selection.toggle(index);
        } else {
            changed = selection.select(index);
        }
        emitSelectionChangeIfChanged(oldSelection, changed);
        invalidate(InvalidationFlags.VISUAL);
    }

    private boolean handleKey(int keyCode, int modifiers) {
        if (itemCount <= 0) return false;
        int target = switch (keyCode) {
            case KeyCodes.UP -> navigationBaseIndex() - (viewMode() == ViewMode.GRID ? gridColumns : 1);
            case KeyCodes.DOWN -> navigationBaseIndex() + (viewMode() == ViewMode.GRID ? gridColumns : 1);
            case KeyCodes.LEFT -> navigationBaseIndex() - 1;
            case KeyCodes.RIGHT -> navigationBaseIndex() + 1;
            case KeyCodes.HOME -> 0;
            case KeyCodes.END -> itemCount - 1;
            case KeyCodes.PAGE_UP -> navigationBaseIndex() - pageItemCount();
            case KeyCodes.PAGE_DOWN -> navigationBaseIndex() + pageItemCount();
            case KeyCodes.SPACE, KeyCodes.ENTER, KeyCodes.KEYPAD_ENTER -> {
                selectActive(KeyModifiers.has(modifiers, KeyModifiers.CONTROL), KeyModifiers.has(modifiers, KeyModifiers.SHIFT));
                yield activeIndex;
            }
            default -> Integer.MIN_VALUE;
        };
        if (target == Integer.MIN_VALUE) return false;
        if (target != activeIndex) {
            moveActive(target, modifiers);
        }
        return true;
    }

    private void moveActive(int index, int modifiers) {
        int target = clampIndexOrNone(index);
        if (target < 0) return;
        activeIndex = target;
        ensureActiveVisible();
        if (!KeyModifiers.has(modifiers, KeyModifiers.CONTROL)) {
            List<Integer> oldSelection = selection.selectedIndices();
            boolean changed = KeyModifiers.has(modifiers, KeyModifiers.SHIFT)
                    ? selection.selectRange(target)
                    : selection.select(target);
            emitSelectionChangeIfChanged(oldSelection, changed);
        }
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    private void selectActive(boolean toggle, boolean range) {
        if (activeIndex < 0) {
            activeIndex = navigationBaseIndex();
        }
        if (activeIndex < 0) return;
        List<Integer> oldSelection = selection.selectedIndices();
        boolean changed = range ? selection.selectRange(activeIndex) : (toggle ? selection.toggle(activeIndex) : selection.select(activeIndex));
        emitSelectionChangeIfChanged(oldSelection, changed);
        ensureActiveVisible();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    private int navigationBaseIndex() {
        if (activeIndex >= 0 && activeIndex < itemCount) return activeIndex;
        int selected = selection.selectedIndex();
        if (selected >= 0 && selected < itemCount) return selected;
        return Math.min(Math.max(0, firstVisibleIndex()), Math.max(0, itemCount - 1));
    }

    private int pageItemCount() {
        float extent = Math.max(1.0f, rowExtent());
        int rows = Math.max(1, (int) Math.floor(Math.max(extent,
                layoutBounds().height() - effectivePadding().vertical()) / extent));
        return rows * (viewMode() == ViewMode.GRID ? gridColumns : 1);
    }

    private void ensureActiveVisible() {
        if (activeIndex < 0) return;
        // XAML assigns activeIndex before itemCount, viewMode and the first usable viewport.
        float height = layoutBounds().height() - effectivePadding().vertical();
        if (height <= 0) {
            pendingActiveIndex = activeIndex;
            return;
        }
        pendingActiveIndex = -1;
        syncVirtualizerConfiguration();
        updateVirtualizerViewport();
        revealItem(activeIndex, height);
    }

    private void revealItem(int index, float height) {
        int row = viewMode() == ViewMode.GRID ? index / gridColumns : index;
        float itemTop = row * rowExtent();
        float itemBottom = itemTop + rowExtent() - effectiveRowGap();
        float viewportTop = virtualizer.scrollOffset();
        float viewportBottom = viewportTop + height;
        if (itemTop < viewportTop) {
            updateScrollOffset(itemTop);
        } else if (itemBottom > viewportBottom) {
            updateScrollOffset(itemBottom - height);
        }
    }

    private int clampIndexOrNone(int index) {
        return index >= 0 && index < itemCount ? index : -1;
    }

    private void requestFocus() {
        UIContext context = uiContext();
        if (context != null) {
            context.focusManager().requestFocus(this);
        }
    }

    private boolean isFocused() {
        UIContext context = uiContext();
        return context != null && context.focusManager().isFocused(this);
    }

    private void emitSelectionChangeIfChanged(List<Integer> oldSelection, boolean changed) {
        if (changed) {
            emit(new SelectionChangedEvent(this, oldSelection, selection.selectedIndices()));
        }
    }

    public enum ViewMode {
        GRID,
        LIST
    }
}

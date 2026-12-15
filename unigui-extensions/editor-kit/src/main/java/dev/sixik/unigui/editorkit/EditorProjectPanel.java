package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.*;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.Slider;
import dev.sixik.unigui.widgets.interaction.TextInput;
import dev.sixik.unigui.widgets.navigation.TreeView;

/**
 * Shared Unity-style Project layout. Use {@link EditorProject} for a model-backed browser
 * or extend this panel to supply a custom folder tree and browser content.
 */
public class EditorProjectPanel extends LinearBox {
    /**
     * Normal project label and icon color.
     */
    protected static final ColorView TEXT = MutableColor.fromArgb(0xFFDCDCDC);
    /**
     * Active labels on selected rows and breadcrumbs.
     */
    protected static final ColorView BRIGHT_TEXT = MutableColor.fromArgb(0xFFECECEC);
    /**
     * Status text, icons and slider details.
     */
    private static final ColorView MUTED = MutableColor.fromArgb(0xFF888888);
    /**
     * Track and splitter background.
     */
    private static final ColorView BORDER = MutableColor.fromArgb(0xFF222222);
    /**
     * Slider track and splitter handle.
     */
    private static final ColorView SUBTLE = MutableColor.fromArgb(0xFF2C2C2C);
    /**
     * Icon sizes used by the project grid, in UI units.
     */
    private static final float MIN_ICON_SIZE = 32, MAX_ICON_SIZE = 96;
    /**
     * Slider range at the left edge reserved for list mode, in normalized slider units.
     */
    private static final float LIST_THRESHOLD = 0.04f;
    /**
     * Horizontal controls for navigating the current folder's path.
     */
    protected final HBox breadcrumbsBar = new HBox();
    /**
     * Filter for the current folder.
     */
    protected final TextInput searchInput = new TextInput("");
    /**
     * Folder navigation tree in the left pane.
     */
    protected final TreeView folderTreeView = new TreeView();
    /**
     * Scrollable content of the right pane.
     */
    protected final VBox assetContent = new VBox();
    /**
     * Area receiving pointer input outside the asset rows or tiles.
     */
    protected final ScrollView gridScroll = new ScrollView(assetContent);
    /**
     * Item count or status message in the footer.
     */
    protected final Label statusLabel = new Label("");
    /**
     * Display mode and thumbnail size, normalized to the range [0, 1].
     */
    protected final Slider sizeSlider = new Slider();
    /**
     * Additional actions before the breadcrumbs.
     */
    private final HBox toolbarActions = new HBox();

    /**
     * Assembles the browser frame while leaving its content and actions to the subclass.
     */
    protected EditorProjectPanel() {
        super(Orientation.VERTICAL);
        EditorTheme theme = EditorTheme.unity();
        spacing(0);
        focusable(true);
        layout(style -> style.sizePercent(100, 100).flexGrow(1).flexShrink(1));

        HBox header = bar(24);
        toolbarActions.spacing(6);
        toolbarActions.layout(style -> style.alignItems(Align.CENTER).flexShrink(0));
        header.addChild(toolbarActions);
        breadcrumbsBar.layout(style -> style.height(20).alignItems(Align.CENTER).flexShrink(1));
        header.addChild(breadcrumbsBar);
        header.addChild(spacer());
        styleProjectInput(searchInput);
        searchInput.placeholder("Search...");
        searchInput.layout(style -> style.width(140).minWidth(60));
        header.addChild(searchInput);
        addChild(header);
        addChild(theme.separator());

        HierarchyPane.styleTree(folderTreeView);
        folderTreeView.style(style -> style.put(StyleKeys.TREE_FOLDER_FILL_ENABLED, true));
        folderTreeView.layout(style -> style.widthPercent(100));

        assetContent.spacing(0);
        assetContent.layout(style -> style.widthPercent(100).flexGrow(0).flexShrink(0));
        gridScroll.scrollStep(24);
        gridScroll.scrollbarGap(2);
        gridScroll.scrollbarTrackColor().set(BORDER);
        gridScroll.scrollbarThumbColor().set(MUTED);
        gridScroll.verticalScrollBar().thumbHoverColor().set(TEXT);
        gridScroll.overlayScrollBars(false);
        gridScroll.layout(style -> style.sizePercent(100, 100));
        ScrollView folderScroll = new ScrollView(folderTreeView);
        folderScroll.overlayScrollBars(false);
        folderScroll.layout(style -> style.sizePercent(100, 100));

        SplitPanel split = new SplitPanel(folderScroll, gridScroll);
        split.orientation(Orientation.HORIZONTAL);
        split.splitRatio(0.24f);
        split.minFirstSize(80);
        split.minSecondSize(120);
        split.splitterThickness(4);
        split.layout(style -> style.widthPercent(100).flexGrow(1).flexShrink(1));
        split.splitter().backgroundVisible(true);
        split.splitter().background().set(BORDER);
        split.splitter().handleColor().set(SUBTLE);
        addChild(split);
        addChild(theme.separator());

        HBox footer = bar(18);
        statusLabel.color(MUTED);
        statusLabel.layout(style -> style.height(18));
        footer.addChild(statusLabel);
        footer.addChild(spacer());
        sizeSlider.themeEnabled(false);
        sizeSlider.min(0);
        sizeSlider.max(1);
        sizeSlider.value(0.45f);
        sizeSlider.trackColor().set(SUBTLE);
        sizeSlider.fillColor().set(SUBTLE);
        sizeSlider.knobColor().set(MUTED);
        sizeSlider.layout(style -> style.width(72).height(14).flexShrink(0));
        footer.addChild(sizeSlider);
        addChild(footer);
    }

    /**
     * Applies the compact Project text input style.
     *
     * @param input filter or rename field to style
     */
    protected static void styleProjectInput(TextInput input) {
        input.themeEnabled(false).backgroundVisible(true).borderVisible(true).borderWidth(1).radius(2);
        input.background().setArgb(0xFF2A2A2A);
        input.borderColor().setArgb(0xFF202020);
        input.textColor().set(TEXT);
        input.textPaddingX(4);
        input.layout(style -> style.height(20));
    }

    /**
     * Creates the row layout used by the toolbar and footer.
     *
     * @param height fixed height in UI units
     * @return empty horizontal bar
     */
    private static HBox bar(float height) {
        HBox bar = new HBox();
        bar.spacing(6);
        bar.layout(style -> style.widthPercent(100).height(height).padding(6, 0)
                .alignItems(Align.CENTER).flexGrow(0).flexShrink(0));
        return bar;
    }

    /**
     * Creates a flexible gap for right-aligned controls.
     *
     * @return expanding invisible box
     */
    private static Box spacer() {
        Box gap = new Box();
        gap.themeEnabled(false);
        gap.layout(style -> style.flexGrow(1).height(1));
        return gap;
    }

    /**
     * Adds a button or widget to the left of the breadcrumbs.
     *
     * @param widget control to mount in the Project toolbar
     */
    public void addToolbarWidget(Widget widget) {
        toolbarActions.addChild(widget);
    }

    /**
     * Checks the display mode selected by the thumbnail slider.
     *
     * @return whether the right pane should show a list
     */
    protected final boolean listMode() {
        return sizeSlider.value() <= LIST_THRESHOLD;
    }

    /**
     * Interpolates between the minimum and maximum grid icon sizes.
     *
     * @return current icon size in UI units
     */
    protected final float iconSize() {
        return MIN_ICON_SIZE + (MAX_ICON_SIZE - MIN_ICON_SIZE) * sizeSlider.value();
    }
}

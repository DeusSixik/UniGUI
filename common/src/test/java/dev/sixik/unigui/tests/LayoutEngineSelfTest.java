package dev.sixik.unigui.tests;

import dev.sixik.unigui.api.layout.*;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.layout.engine.*;
import dev.sixik.unigui.widgets.caching.CachedSubtreeWidget;
import dev.sixik.unigui.widgets.containers.*;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.data.VirtualListView;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.Popup;
import dev.sixik.unigui.widgets.graph.NodeGraph;
import dev.sixik.unigui.widgets.graph.NodeGraphItem;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.widgets.interaction.DropDownBox;
import dev.sixik.unigui.widgets.minecraft.MinecraftZLayer;

import java.util.concurrent.atomic.AtomicInteger;

public final class LayoutEngineSelfTest {
    public static void main(String[] args) {
        new LayoutEngineSelfTest().run();
    }

    private static HBox buildRow() {
        HBox row = new HBox();
        row.spacing(10.0f);
        row.layout(style -> style.padding(5.0f).alignItems(Align.CENTER));
        Box fixed = new Box();
        fixed.layout(style -> style.width(40.0f).height(10.0f).flexShrink(0.0f));
        Box grow = new Box();
        grow.layout(style -> style.height(12.0f).flexGrow(1.0f).flexShrink(1.0f));
        row.addChild(fixed);
        row.addChild(grow);
        row.applyQueuedMutations();
        return row;
    }

    private static VBox buildColumn() {
        VBox column = new VBox();
        column.spacing(4.0f);
        column.layout(style -> style.padding(3.0f).alignItems(Align.STRETCH));
        Box top = new Box();
        top.layout(style -> style.width(30.0f).height(20.0f).flexShrink(0.0f));
        Box grow = new Box();
        grow.layout(style -> style.height(10.0f).flexGrow(1.0f).flexShrink(1.0f));
        column.addChild(top);
        column.addChild(grow);
        column.applyQueuedMutations();
        return column;
    }

    private static HBox buildPercentMinMaxRow() {
        HBox row = new HBox();
        row.layout(style -> style.padding(4.0f).alignItems(Align.STRETCH));
        Box percent = new Box();
        percent.layout(style -> style
                .widthPercent(50.0f)
                .heightPercent(50.0f)
                .minWidth(60.0f)
                .maxWidth(80.0f)
                .minHeight(10.0f)
                .maxHeight(20.0f)
                .flexShrink(0.0f));
        Box fixed = new Box();
        fixed.layout(style -> style.width(30.0f).height(10.0f).flexShrink(0.0f));
        row.addChild(percent);
        row.addChild(fixed);
        row.applyQueuedMutations();
        return row;
    }

    private static HBox buildMarginPaddingJustifyRow() {
        HBox row = new HBox();
        row.spacing(4.0f);
        row.layout(style -> style
                .padding(5.0f)
                .justifyContent(Justify.SPACE_BETWEEN)
                .alignItems(Align.END));
        Box left = new Box();
        left.layout(style -> style.width(20.0f).height(10.0f).flexShrink(0.0f).margin(2.0f, 1.0f, 3.0f, 4.0f));
        Box right = new Box();
        right.layout(style -> style.width(30.0f).height(12.0f).flexShrink(0.0f).margin(1.0f, 2.0f, 2.0f, 3.0f));
        row.addChild(left);
        row.addChild(right);
        row.applyQueuedMutations();
        return row;
    }

    private static HBox buildCollapsedRow() {
        HBox row = new HBox();
        row.spacing(5.0f);
        Box first = new Box();
        first.layout(style -> style.width(20.0f).height(10.0f).flexShrink(0.0f));
        Box collapsed = new Box();
        collapsed.layout(style -> style.width(80.0f).height(20.0f).flexShrink(0.0f));
        collapsed.visibility(Visibility.COLLAPSED);
        Box last = new Box();
        last.layout(style -> style.width(25.0f).height(12.0f).flexShrink(0.0f));
        row.addChild(first);
        row.addChild(collapsed);
        row.addChild(last);
        row.applyQueuedMutations();
        return row;
    }

    private static HBox buildAbsoluteRow() {
        HBox row = new HBox();
        row.layout(style -> style.padding(5.0f).alignItems(Align.START));
        Box normal = new Box();
        normal.layout(style -> style.width(20.0f).height(10.0f).flexShrink(0.0f));
        Box absolute = new Box();
        absolute.layout(style -> style
                .position(PositionType.ABSOLUTE)
                .width(30.0f)
                .height(12.0f)
                .left(40.0f)
                .top(8.0f)
                .margin(2.0f));
        row.addChild(normal);
        row.addChild(absolute);
        row.applyQueuedMutations();
        return row;
    }

    private static HBox buildLegacyMixedRowAlignment() {
        HBox row = new HBox();
        row.layout(style -> style.alignItems(Align.START));
        Box child = new Box();
        child.layout(style -> style.size(20.0f, 10.0f).align(Alignment.END, Alignment.CENTER));
        row.addChild(child);
        row.applyQueuedMutations();
        return row;
    }

    private static VBox buildLegacyMixedColumnAlignment() {
        VBox column = new VBox();
        column.layout(style -> style.alignItems(Align.START));
        Box child = new Box();
        child.layout(style -> style.size(20.0f, 10.0f).align(Alignment.CENTER, Alignment.END));
        column.addChild(child);
        column.applyQueuedMutations();
        return column;
    }

    private static WrapPanel buildHorizontalWrap() {
        WrapPanel wrap = new WrapPanel();
        wrap.spacing(10.0f).lineSpacing(4.0f);
        wrap.layout(style -> style.padding(5.0f));
        for (int i = 0; i < 3; i++) {
            Box child = new Box();
            child.layout(style -> style.width(40.0f).height(10.0f).flexShrink(0.0f));
            wrap.addChild(child);
        }
        wrap.applyQueuedMutations();
        return wrap;
    }

    private static StackPanel buildStackStretchAndAlignment() {
        StackPanel stack = new StackPanel();
        stack.layout(style -> style.padding(5.0f));
        Box stretch = new Box();
        Box aligned = new Box();
        aligned.layout(style -> style.size(20.0f, 10.0f).margin(2.0f, 3.0f, 4.0f, 5.0f).align(Alignment.END, Alignment.CENTER));
        stack.addChild(stretch);
        stack.addChild(aligned);
        stack.applyQueuedMutations();
        return stack;
    }

    private static StackPanel buildStackAbsoluteChild() {
        StackPanel stack = new StackPanel();
        stack.layout(style -> style.padding(4.0f));
        Box normal = new Box();
        normal.layout(style -> style.size(20.0f, 10.0f));
        Box absolute = new Box();
        absolute.layout(style -> style
                .position(PositionType.ABSOLUTE)
                .width(30.0f)
                .height(12.0f)
                .left(40.0f)
                .top(8.0f)
                .margin(2.0f));
        stack.addChild(normal);
        stack.addChild(absolute);
        stack.applyQueuedMutations();
        return stack;
    }

    private static SplitPanel buildSplitPanel(Orientation orientation,
                                              float splitRatio,
                                              float splitterThickness,
                                              float minFirstSize,
                                              float minSecondSize) {
        Box first = new Box();
        first.backgroundVisible(true);
        Box second = new Box();
        second.backgroundVisible(true);
        SplitPanel split = new SplitPanel(first, second)
                .orientation(orientation)
                .splitterThickness(splitterThickness)
                .minFirstSize(minFirstSize)
                .minSecondSize(minSecondSize)
                .splitRatio(splitRatio);
        split.applyQueuedMutations();
        return split;
    }

    private static DockPanelFixture buildDockPanelFixture(boolean lastChildFill, boolean fixedCenter) {
        DockPanel dock = new DockPanel();
        dock.layout(style -> style.padding(4.0f));
        dock.lastChildFill(lastChildFill);

        Box top = new Box();
        top.layout(style -> style.size(LayoutConstraints.AUTO, 20.0f).flexGrow(0).flexShrink(0.0f));
        Box left = new Box();
        left.layout(style -> style.size(30.0f, LayoutConstraints.AUTO).flexGrow(0).flexShrink(0.0f));
        Box right = new Box();
        right.layout(style -> style.size(40.0f, LayoutConstraints.AUTO).flexGrow(0).flexShrink(0.0f));
        Box bottom = new Box();
        bottom.layout(style -> style.size(LayoutConstraints.AUTO, 16.0f).flexGrow(0).flexShrink(0.0f));
        Box center = new Box();
        if (fixedCenter) {
            center.layout(style -> style.size(35.0f, 40.0f).flexGrow(0).flexShrink(0.0f));
        }
        Box absolute = new Box();
        absolute.layout(style -> style
                .position(PositionType.ABSOLUTE)
                .left(10.0f)
                .top(8.0f)
                .width(24.0f)
                .height(12.0f));

        dock.addChild(top, DockSide.TOP);
        dock.addChild(left, DockSide.LEFT);
        dock.addChild(right, DockSide.RIGHT);
        dock.addChild(bottom, DockSide.BOTTOM);
        dock.addChild(center, DockSide.LEFT);
        dock.addChild(absolute, DockSide.RIGHT);
        dock.applyQueuedMutations();
        return new DockPanelFixture(dock, top, left, right, bottom, center, absolute);
    }

    private static GridBoxFixture buildGridBoxFixture() {
        GridBox grid = new GridBox();
        grid.columns(3)
                .horizontalSpacing(2.0f)
                .verticalSpacing(4.0f);
        grid.layout(style -> style.padding(3.0f));

        Box first = new Box();
        first.layout(style -> style.size(20.0f, 10.0f).flexGrow(0).flexShrink(0.0f));
        Box second = new Box();
        Box third = new Box();
        third.layout(style -> style.size(18.0f, 12.0f).align(Alignment.END, Alignment.CENTER).flexGrow(0).flexShrink(0.0f));
        Box collapsed = new Box();
        collapsed.layout(style -> style.size(90.0f, 90.0f).flexGrow(0).flexShrink(0.0f));
        collapsed.visibility(Visibility.COLLAPSED);
        Box fourth = new Box();
        fourth.layout(style -> style.size(LayoutConstraints.AUTO, 9.0f).margin(1.0f, 2.0f, 3.0f, 4.0f).flexGrow(0).flexShrink(0.0f));
        Box absolute = new Box();
        absolute.layout(style -> style
                .position(PositionType.ABSOLUTE)
                .left(9.0f)
                .top(7.0f)
                .width(11.0f)
                .height(13.0f));

        grid.addChild(first);
        grid.addChild(second);
        grid.addChild(third);
        grid.addChild(collapsed);
        grid.addChild(fourth);
        grid.addChild(absolute);
        grid.applyQueuedMutations();
        return new GridBoxFixture(grid, first, second, third, collapsed, fourth, absolute);
    }

    private static WrapPanel buildVerticalWrap() {
        WrapPanel wrap = new WrapPanel();
        wrap.orientation(Orientation.VERTICAL).spacing(6.0f).lineSpacing(8.0f);
        wrap.layout(style -> style.padding(3.0f));
        for (int i = 0; i < 4; i++) {
            Box child = new Box();
            child.layout(style -> style.width(16.0f).height(20.0f).flexShrink(0.0f));
            wrap.addChild(child);
        }
        wrap.applyQueuedMutations();
        return wrap;
    }

    private static WrapPanel buildPercentMinMaxWrap() {
        WrapPanel wrap = new WrapPanel();
        wrap.spacing(4.0f).lineSpacing(3.0f);
        wrap.layout(style -> style.padding(4.0f));
        Box percent = new Box();
        percent.layout(style -> style
                .widthPercent(50.0f)
                .heightPercent(50.0f)
                .minWidth(30.0f)
                .maxWidth(45.0f)
                .minHeight(10.0f)
                .maxHeight(20.0f)
                .flexShrink(0.0f));
        Box fixed = new Box();
        fixed.layout(style -> style.width(35.0f).height(12.0f).flexShrink(0.0f));
        wrap.addChild(percent);
        wrap.addChild(fixed);
        wrap.applyQueuedMutations();
        return wrap;
    }

    private static WrapPanel buildGrowShrinkWrap() {
        WrapPanel wrap = new WrapPanel();
        wrap.spacing(5.0f).lineSpacing(4.0f);
        wrap.layout(style -> style.padding(3.0f));
        Box growA = new Box();
        growA.layout(style -> style.height(10.0f).flexGrow(1.0f).flexShrink(1.0f).flexBasis(SizeValue.px(20.0f)));
        Box growB = new Box();
        growB.layout(style -> style.height(12.0f).flexGrow(2.0f).flexShrink(1.0f).flexBasis(SizeValue.px(20.0f)));
        Box nextLine = new Box();
        nextLine.layout(style -> style.width(90.0f).height(8.0f).flexShrink(0.0f));
        wrap.addChild(growA);
        wrap.addChild(growB);
        wrap.addChild(nextLine);
        wrap.applyQueuedMutations();
        return wrap;
    }

    private static WrapPanel buildOversizedWrap() {
        WrapPanel wrap = new WrapPanel();
        wrap.spacing(4.0f).lineSpacing(2.0f);
        wrap.layout(style -> style.padding(5.0f));
        Box oversized = new Box();
        oversized.layout(style -> style.width(120.0f).height(10.0f).flexShrink(0.0f));
        Box normal = new Box();
        normal.layout(style -> style.width(20.0f).height(8.0f).flexShrink(0.0f));
        wrap.addChild(oversized);
        wrap.addChild(normal);
        wrap.applyQueuedMutations();
        return wrap;
    }

    private static WrapPanel buildCollapsedWrap() {
        WrapPanel wrap = new WrapPanel();
        wrap.spacing(5.0f).lineSpacing(3.0f);
        Box first = new Box();
        first.layout(style -> style.width(30.0f).height(10.0f).flexShrink(0.0f));
        Box collapsed = new Box();
        collapsed.layout(style -> style.width(80.0f).height(20.0f).flexShrink(0.0f));
        collapsed.visibility(Visibility.COLLAPSED);
        Box last = new Box();
        last.layout(style -> style.width(35.0f).height(12.0f).flexShrink(0.0f));
        wrap.addChild(first);
        wrap.addChild(collapsed);
        wrap.addChild(last);
        wrap.applyQueuedMutations();
        return wrap;
    }

    private static OverlayLayer buildOverlaySnapshotLayer() {
        Box content = new Box();
        content.layout(style -> style.size(80.0f, 40.0f).flexGrow(0).flexShrink(0.0f));
        Box overlay = new Box();
        overlay.layout(style -> style
                .position(PositionType.ABSOLUTE)
                .left(10.0f)
                .top(12.0f)
                .width(30.0f)
                .height(16.0f));
        OverlayLayer layer = new OverlayLayer(content);
        layer.addOverlay(overlay);
        layer.applyQueuedMutations();
        return layer;
    }

    private static PopupFixture buildEdgePopupFixture() {
        Button anchor = new Button("Anchor");
        anchor.layout(style -> style.size(40.0f, 20.0f));
        Box content = new Box();
        content.layout(style -> style.size(70.0f, 24.0f));
        Popup popup = new Popup(anchor, content)
                .padding(EdgeInsets.all(0.0f))
                .offset(0.0f, 4.0f)
                .open();
        return new PopupFixture(anchor, content, popup);
    }

    private static void arrangePopupFixture(PopupFixture fixture) {
        fixture.anchor().measure(new dev.sixik.unigui.api.layout.LayoutContext(100.0f, 80.0f));
        fixture.anchor().arrange(new MutableRect(70.0f, 58.0f, 40.0f, 20.0f));
        fixture.popup().measure(new dev.sixik.unigui.api.layout.LayoutContext(100.0f, 80.0f));
        fixture.popup().arrangeInHost(new MutableRect(0.0f, 0.0f, 100.0f, 80.0f));
    }

    private static ScrollViewFixture buildScrollViewFixture() {
        VBox content = new VBox();
        content.spacing(4.0f);
        Box top = new Box();
        top.backgroundVisible(true);
        top.layout(style -> style.size(80.0f, 30.0f).flexGrow(0).flexShrink(0.0f));
        Box bottom = new Box();
        bottom.backgroundVisible(true);
        bottom.layout(style -> style.size(80.0f, 48.0f).flexGrow(0).flexShrink(0.0f));
        content.addChild(top);
        content.addChild(bottom);
        content.applyQueuedMutations();

        ScrollView scroll = new ScrollView(content);
        scroll.layout(style -> style.size(100.0f, 40.0f).flexGrow(0).flexShrink(0.0f));
        return new ScrollViewFixture(scroll, content);
    }

    private static ScrollViewFixture buildHorizontalScrollViewFixture() {
        HBox content = new HBox();
        content.spacing(4.0f);
        Box left = new Box();
        left.backgroundVisible(true);
        left.layout(style -> style.size(74.0f, 24.0f).flexGrow(0).flexShrink(0.0f));
        Box right = new Box();
        right.backgroundVisible(true);
        right.layout(style -> style.size(86.0f, 24.0f).flexGrow(0).flexShrink(0.0f));
        content.addChild(left);
        content.addChild(right);
        content.applyQueuedMutations();

        ScrollView scroll = new ScrollView(content);
        scroll.layout(style -> style.overflowX(Overflow.AUTO).overflowY(Overflow.HIDDEN));
        scroll.layout(style -> style.size(90.0f, 44.0f).flexGrow(0).flexShrink(0.0f));
        return new ScrollViewFixture(scroll, content);
    }

    private static ScrollViewFixture buildBothAxisScrollViewFixture() {
        VBox content = new VBox();
        content.spacing(4.0f);
        Box top = new Box();
        top.backgroundVisible(true);
        top.layout(style -> style.size(150.0f, 34.0f).flexGrow(0).flexShrink(0.0f));
        Box bottom = new Box();
        bottom.backgroundVisible(true);
        bottom.layout(style -> style.size(130.0f, 46.0f).flexGrow(0).flexShrink(0.0f));
        content.addChild(top);
        content.addChild(bottom);
        content.applyQueuedMutations();

        ScrollView scroll = new ScrollView(content);
        scroll.layout(style -> style.overflowX(Overflow.AUTO).overflowY(Overflow.AUTO));
        scroll.layout(style -> style.size(100.0f, 42.0f).flexGrow(0).flexShrink(0.0f));
        return new ScrollViewFixture(scroll, content);
    }

    private static void assertScrollViewEngineMatchesLegacy(ScrollViewFixture legacy,
                                                    ScrollViewFixture engine,
                                                    float width,
                                                    float height,
                                                    boolean expectVertical,
                                                    boolean expectHorizontal,
                                                    String label) {
        legacy.scroll().measure(new dev.sixik.unigui.api.layout.LayoutContext(width, height));
        legacy.scroll().arrange(new MutableRect(0.0f, 0.0f, width, height));
        try {
            engine.scroll().measure(new dev.sixik.unigui.api.layout.LayoutContext(width, height));
            engine.scroll().arrange(new MutableRect(0.0f, 0.0f, width, height));
        } finally {
        }

        expect(near(legacy.scroll().desiredSize().width(), engine.scroll().desiredSize().width())
                        && near(legacy.scroll().desiredSize().height(), engine.scroll().desiredSize().height())
                        && near(legacy.scroll().maxScrollX(), engine.scroll().maxScrollX())
                        && near(legacy.scroll().maxScrollY(), engine.scroll().maxScrollY())
                        && (engine.scroll().children().contains(engine.scroll().horizontalScrollBar()) == expectHorizontal)
                        && (engine.scroll().children().contains(engine.scroll().verticalScrollBar()) == expectVertical),
                "ScrollView Engine opt-in should match Legacy desired size, scrollbars and extent for " + label);

        float v2MaxX = legacy.scroll().maxScrollX();
        float v2MaxY = legacy.scroll().maxScrollY();
        float v3MaxX = engine.scroll().maxScrollX();
        float v3MaxY = engine.scroll().maxScrollY();
        legacy.scroll().scrollTo(10_000.0f, 10_000.0f);
        engine.scroll().scrollTo(10_000.0f, 10_000.0f);
        legacy.scroll().arrange(new MutableRect(0.0f, 0.0f, width, height));
        try {
            engine.scroll().arrange(new MutableRect(0.0f, 0.0f, width, height));
        } finally {
        }

        expect(near(legacy.scroll().scrollX(), v2MaxX)
                        && near(legacy.scroll().scrollY(), v2MaxY)
                        && near(engine.scroll().scrollX(), v3MaxX)
                        && near(engine.scroll().scrollY(), v3MaxY)
                        && near(legacy.content().layoutBounds().x(), engine.content().layoutBounds().x())
                        && near(legacy.content().layoutBounds().y(), engine.content().layoutBounds().y())
                        && near(legacy.content().layoutBounds().width(), engine.content().layoutBounds().width())
                        && near(legacy.content().layoutBounds().height(), engine.content().layoutBounds().height()),
                "ScrollView Engine opt-in should match Legacy scroll clamp and arranged content extent for " + label);
    }

    private static void assertScrollOverflowMode(Overflow overflowX,
                                                 Overflow overflowY,
                                                 boolean expectHorizontal,
                                                 boolean expectVertical,
                                                 boolean expectClip,
                                                 String label) {
        ScrollView legacy = buildModeScrollView(overflowX, overflowY);
        ScrollView engine = buildModeScrollView(overflowX, overflowY);
        legacy.measure(new dev.sixik.unigui.api.layout.LayoutContext(80.0f, 50.0f));
        legacy.arrange(new MutableRect(0.0f, 0.0f, 80.0f, 50.0f));
        try {
            engine.measure(new dev.sixik.unigui.api.layout.LayoutContext(80.0f, 50.0f));
            engine.arrange(new MutableRect(0.0f, 0.0f, 80.0f, 50.0f));
        } finally {
        }

        expect(near(legacy.maxScrollX(), engine.maxScrollX())
                        && near(legacy.maxScrollY(), engine.maxScrollY())
                        && (engine.children().contains(engine.horizontalScrollBar()) == expectHorizontal)
                        && (engine.children().contains(engine.verticalScrollBar()) == expectVertical),
                "ScrollView Engine overflow mode should match scrollbar policy: " + label);

        boolean v2Clipped = scrollViewRendersClip(legacy);
        boolean v3Clipped = scrollViewRendersClip(engine);
        expect(v2Clipped == expectClip && v3Clipped == expectClip,
                "ScrollView Engine overflow mode should match clip policy: " + label);
    }

    private static void assertVerticalScrollBarReservesLayoutSlot(ScrollView scroll,
                                                                  dev.sixik.unigui.api.widget.Widget content,
                                                                  String label) {
        float reservation = dev.sixik.unigui.widgets.interaction.ScrollBar.DEFAULT_SIZE + scroll.scrollbarGap();
        float viewportWidth = scroll.layoutBounds().width() - reservation;
        expect(scroll.children().contains(scroll.verticalScrollBar())
                        && !scroll.children().contains(scroll.horizontalScrollBar()),
                label + " should show only the vertical scrollbar for vertical overflow fixture");
        expect(near(content.layoutBounds().x(), scroll.layoutBounds().x())
                        && near(content.layoutBounds().y(), scroll.layoutBounds().y())
                        && near(content.layoutBounds().width(), viewportWidth)
                        && near(content.layoutBounds().height() - scroll.layoutBounds().height(), scroll.maxScrollY()),
                label + " should reserve layout width for vertical scrollbar before arranging content");
        expect(near(scroll.verticalScrollBar().layoutBounds().x(),
                        scroll.layoutBounds().x() + viewportWidth + scroll.scrollbarGap())
                        && near(scroll.verticalScrollBar().layoutBounds().y(), scroll.layoutBounds().y())
                        && near(scroll.verticalScrollBar().layoutBounds().width(),
                        dev.sixik.unigui.widgets.interaction.ScrollBar.DEFAULT_SIZE)
                        && near(scroll.verticalScrollBar().layoutBounds().height(), scroll.layoutBounds().height()),
                label + " should arrange vertical scrollbar in the reserved right-side slot");
    }

    private static ScrollView buildModeScrollView(Overflow overflowX, Overflow overflowY) {
        ScrollView scroll = new ScrollView(new Box());
        scroll.contentSize(140.0f, 90.0f);
        scroll.layout(style -> style.overflowX(overflowX).overflowY(overflowY));
        scroll.layout(style -> style.size(80.0f, 50.0f).flexGrow(0).flexShrink(0.0f));
        return scroll;
    }

    private static boolean scrollViewRendersClip(ScrollView scroll) {
        dev.sixik.unigui.api.render.DrawList drawList = new dev.sixik.unigui.api.render.DrawList();
        scroll.render(new dev.sixik.unigui.impl.render.DefaultRenderContext(drawList));
        for (dev.sixik.unigui.api.render.DrawCommand command : drawList.commands()) {
            if (command.type() == dev.sixik.unigui.api.render.DrawCommandType.PUSH_CLIP) {
                return true;
            }
        }
        return false;
    }

    private static boolean popupRendersOutsideScrollClip(dev.sixik.unigui.api.render.DrawList drawList,
                                                         RectView scrollBounds,
                                                         RectView popupBounds) {
        boolean sawScrollClip = false;
        boolean popupRenderedOutsideClip = false;
        int activeScrollClips = 0;
        java.util.ArrayDeque<Boolean> clipStack = new java.util.ArrayDeque<>();
        for (dev.sixik.unigui.api.render.DrawCommand command : drawList.commands()) {
            if (command.type() == dev.sixik.unigui.api.render.DrawCommandType.PUSH_CLIP) {
                boolean scrollClip = near(command.bounds().x(), scrollBounds.x())
                        && near(command.bounds().y(), scrollBounds.y())
                        && command.bounds().width() <= scrollBounds.width()
                        && command.bounds().height() <= scrollBounds.height();
                if (scrollClip) {
                    sawScrollClip = true;
                    activeScrollClips++;
                }
                clipStack.push(scrollClip);
            } else if (command.type() == dev.sixik.unigui.api.render.DrawCommandType.POP_CLIP) {
                if (!clipStack.isEmpty() && clipStack.pop()) {
                    activeScrollClips = Math.max(0, activeScrollClips - 1);
                }
            } else if (command.type() == dev.sixik.unigui.api.render.DrawCommandType.ROUNDED_RECT
                    && sameBounds(command.bounds(), popupBounds)) {
                popupRenderedOutsideClip = activeScrollClips == 0;
            }
        }
        return sawScrollClip && popupRenderedOutsideClip;
    }

    private static Button alignedButton(float width,
                                        float height,
                                        Alignment horizontal,
                                        Alignment vertical) {
        Button button = new Button("aligned");
        button.layout(style -> style
                .size(width, height)
                .align(horizontal, vertical)
                .flexGrow(0.0f)
                .flexShrink(0.0f));
        return button;
    }

    private static void assertSameBounds(dev.sixik.unigui.api.widget.Widget expected,
                                         dev.sixik.unigui.api.widget.Widget actual,
                                         String label) {
        expect(near(expected.layoutBounds().x(), actual.layoutBounds().x())
                        && near(expected.layoutBounds().y(), actual.layoutBounds().y())
                        && near(expected.layoutBounds().width(), actual.layoutBounds().width())
                        && near(expected.layoutBounds().height(), actual.layoutBounds().height()),
                "Layout engine adapter should match Legacy bounds for " + label);
    }

    private static void assertBounds(Widget widget,
                                     float x,
                                     float y,
                                     float width,
                                     float height,
                                     String label) {
        expect(near(widget.layoutBounds().x(), x)
                        && near(widget.layoutBounds().y(), y)
                        && near(widget.layoutBounds().width(), width)
                        && near(widget.layoutBounds().height(), height),
                label + " expected "
                        + x + "," + y + " "
                        + width + "x" + height
                        + " but was "
                        + widget.layoutBounds().x() + "," + widget.layoutBounds().y() + " "
                        + widget.layoutBounds().width() + "x" + widget.layoutBounds().height());
    }

    private static boolean sameBounds(RectView expected, RectView actual) {
        return near(expected.x(), actual.x())
                && near(expected.y(), actual.y())
                && near(expected.width(), actual.width())
                && near(expected.height(), actual.height());
    }

    private static void appendSnapshot(StringBuilder out,
                                       String label,
                                       Widget widget,
                                       float availableWidth,
                                       float availableHeight) {
        widget.measure(new LayoutContext(availableWidth, availableHeight));
        widget.arrange(new MutableRect(0.0f, 0.0f, availableWidth, availableHeight));
        appendArrangedSnapshot(out, label, widget);
    }

    private static void appendArrangedSnapshot(StringBuilder out, String label, Widget widget) {
        if (out.length() > 0) {
            out.append("\n");
        }
        out.append(label).append("\n");
        appendWidgetSnapshot(out, widget, 0);
    }

    private static void appendWidgetSnapshot(StringBuilder out, Widget widget, int depth) {
        out.append("  ".repeat(depth))
                .append(widget.getClass().getSimpleName())
                .append(" desired ")
                .append(formatSize(widget.desiredSize().width(), widget.desiredSize().height()))
                .append(" bounds ")
                .append(formatBounds(widget.layoutBounds()))
                .append("\n");
        for (int i = 0; i < widget.children().size(); i++) {
            Widget child = widget.children().get(i);
            out.append("  ".repeat(depth + 1)).append('#').append(i).append(' ');
            appendWidgetSnapshot(out, child, depth + 1);
        }
    }

    private static String formatSize(float width, float height) {
        return formatFloat(width) + "x" + formatFloat(height);
    }

    private static String formatBounds(RectView bounds) {
        return formatFloat(bounds.x()) + "," + formatFloat(bounds.y())
                + " " + formatSize(bounds.width(), bounds.height());
    }

    private static String formatFloat(float value) {
        float normalized = Math.abs(value) < 0.0005f ? 0.0f : value;
        if (near(normalized, Math.round(normalized))) {
            return String.valueOf(Math.round(normalized));
        }
        String formatted = String.format(java.util.Locale.ROOT, "%.3f", normalized);
        while (formatted.endsWith("0")) {
            formatted = formatted.substring(0, formatted.length() - 1);
        }
        if (formatted.endsWith(".")) {
            formatted = formatted.substring(0, formatted.length() - 1);
        }
        return formatted;
    }

    private static void assertLinearBoxMatches(dev.sixik.unigui.widgets.containers.LinearBox legacy,
                                               dev.sixik.unigui.widgets.containers.LinearBox engine,
                                               MutableRect bounds,
                                               String label) {
        legacy.measure(new dev.sixik.unigui.api.layout.LayoutContext(bounds.width(), bounds.height()));
        legacy.arrange(bounds);
        try {
            engine.measure(new dev.sixik.unigui.api.layout.LayoutContext(bounds.width(), bounds.height()));
            engine.arrange(bounds);
        } finally {
        }
        expect(near(legacy.desiredSize().width(), engine.desiredSize().width())
                        && near(legacy.desiredSize().height(), engine.desiredSize().height()),
                "LinearBox Engine opt-in should match Legacy desired size for " + label);
        for (int i = 0; i < legacy.children().size(); i++) {
            assertSameBounds(legacy.children().get(i), engine.children().get(i), label + " child " + i);
        }
    }

    private static void assertWrapPanelMatches(WrapPanel legacy, WrapPanel engine, MutableRect bounds, String label) {
        legacy.measure(new dev.sixik.unigui.api.layout.LayoutContext(bounds.width(), bounds.height()));
        legacy.arrange(bounds);
        try {
            engine.measure(new dev.sixik.unigui.api.layout.LayoutContext(bounds.width(), bounds.height()));
            engine.arrange(bounds);
        } finally {
        }
        expect(near(legacy.desiredSize().width(), engine.desiredSize().width())
                        && near(legacy.desiredSize().height(), engine.desiredSize().height()),
                "WrapPanel Engine opt-in should match Legacy desired size for " + label);
        for (int i = 0; i < legacy.children().size(); i++) {
            assertSameBounds(legacy.children().get(i), engine.children().get(i), label + " child " + i);
        }
    }

    private static void assertStackPanelMatches(StackPanel legacy, StackPanel engine, MutableRect bounds, String label) {
        legacy.measure(new dev.sixik.unigui.api.layout.LayoutContext(bounds.width(), bounds.height()));
        legacy.arrange(bounds);
        try {
            engine.measure(new dev.sixik.unigui.api.layout.LayoutContext(bounds.width(), bounds.height()));
            engine.arrange(bounds);
        } finally {
        }
        expect(near(legacy.desiredSize().width(), engine.desiredSize().width())
                        && near(legacy.desiredSize().height(), engine.desiredSize().height()),
                "StackPanel Engine opt-in should match Legacy desired size for " + label);
        for (int i = 0; i < legacy.children().size(); i++) {
            assertSameBounds(legacy.children().get(i), engine.children().get(i), label + " child " + i);
        }
    }

    private static void assertSplitPanelMatches(SplitPanel legacy, SplitPanel engine, MutableRect bounds, String label) {
        legacy.measure(new dev.sixik.unigui.api.layout.LayoutContext(bounds.width(), bounds.height()));
        legacy.arrange(bounds);
        try {
            engine.measure(new dev.sixik.unigui.api.layout.LayoutContext(bounds.width(), bounds.height()));
            engine.arrange(bounds);
        } finally {
        }
        expect(near(legacy.desiredSize().width(), engine.desiredSize().width())
                        && near(legacy.desiredSize().height(), engine.desiredSize().height()),
                "SplitPanel Engine opt-in should match Legacy desired size for " + label);
        assertSameBounds(legacy.first(), engine.first(), label + " first pane");
        assertSameBounds(legacy.second(), engine.second(), label + " second pane");
        assertSameBounds(legacy.splitter(), engine.splitter(), label + " splitter");
        assertSplitPanelFillsBounds(legacy, "SplitPanel Legacy " + label);
        assertSplitPanelFillsBounds(engine, "SplitPanel Engine " + label);
    }

    private static void assertSplitPanelFillsBounds(SplitPanel split, String label) {
        RectView first = split.first().layoutBounds();
        RectView splitter = split.splitter().layoutBounds();
        RectView second = split.second().layoutBounds();
        RectView bounds = split.layoutBounds();
        if (split.orientation() == Orientation.HORIZONTAL) {
            expect(near(first.x(), bounds.x())
                            && near(splitter.x(), first.x() + first.width())
                            && near(second.x(), splitter.x() + splitter.width())
                            && near(second.x() + second.width(), bounds.x() + bounds.width())
                            && near(first.height(), bounds.height())
                            && near(splitter.height(), bounds.height())
                            && near(second.height(), bounds.height()),
                    label + " should fill horizontal bounds exactly");
        } else {
            expect(near(first.y(), bounds.y())
                            && near(splitter.y(), first.y() + first.height())
                            && near(second.y(), splitter.y() + splitter.height())
                            && near(second.y() + second.height(), bounds.y() + bounds.height())
                            && near(first.width(), bounds.width())
                            && near(splitter.width(), bounds.width())
                            && near(second.width(), bounds.width()),
                    label + " should fill vertical bounds exactly");
        }
    }

    private static void assertDockPanelMatches(DockPanelFixture legacy,
                                               DockPanelFixture engine,
                                               MutableRect bounds,
                                               String label) {
        legacy.panel().measure(new dev.sixik.unigui.api.layout.LayoutContext(bounds.width(), bounds.height()));
        legacy.panel().arrange(bounds);
        try {
            engine.panel().measure(new dev.sixik.unigui.api.layout.LayoutContext(bounds.width(), bounds.height()));
            engine.panel().arrange(bounds);
        } finally {
        }
        expect(near(legacy.panel().desiredSize().width(), engine.panel().desiredSize().width())
                        && near(legacy.panel().desiredSize().height(), engine.panel().desiredSize().height()),
                "DockPanel Engine opt-in should match Legacy desired size for " + label);
        assertSameBounds(legacy.top(), engine.top(), label + " top");
        assertSameBounds(legacy.left(), engine.left(), label + " left");
        assertSameBounds(legacy.right(), engine.right(), label + " right");
        assertSameBounds(legacy.bottom(), engine.bottom(), label + " bottom");
        assertSameBounds(legacy.center(), engine.center(), label + " center");
        assertSameBounds(legacy.absolute(), engine.absolute(), label + " absolute");
    }

    private static void assertGridBoxMatches(GridBoxFixture legacy,
                                             GridBoxFixture engine,
                                             MutableRect bounds,
                                             String label) {
        legacy.grid().measure(new dev.sixik.unigui.api.layout.LayoutContext(bounds.width(), bounds.height()));
        legacy.grid().arrange(bounds);
        try {
            engine.grid().measure(new dev.sixik.unigui.api.layout.LayoutContext(bounds.width(), bounds.height()));
            engine.grid().arrange(bounds);
        } finally {
        }
        expect(near(legacy.grid().desiredSize().width(), engine.grid().desiredSize().width())
                        && near(legacy.grid().desiredSize().height(), engine.grid().desiredSize().height()),
                "GridBox Engine opt-in should match Legacy desired size for " + label);
        assertSameBounds(legacy.first(), engine.first(), label + " first");
        assertSameBounds(legacy.second(), engine.second(), label + " second");
        assertSameBounds(legacy.third(), engine.third(), label + " third");
        assertSameBounds(legacy.collapsed(), engine.collapsed(), label + " collapsed");
        assertSameBounds(legacy.fourth(), engine.fourth(), label + " fourth");
        assertSameBounds(legacy.absolute(), engine.absolute(), label + " absolute");
    }

    private static void expect(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static boolean near(float actual, float expected) {
        return Math.abs(actual - expected) < 0.001f;
    }

    private void run() {
        testLayoutStyleSnapshotMapping();
        testLayoutStyleHelpers();
        testLegacyConstraintMapping();
        testLayoutCacheKeysAndInvalidation();
        testNodeSnapshotsStyle();
        testLayoutTreeRejectsDuplicateIds();
        testFlexRowComputation();
        testAbsoluteChildDoesNotAffectFlow();
        testAbsoluteChildRespectsMarginsAndOppositeInsets();
        testLayoutResultReportsOverflowExtent();
        testNestedLayoutOverflowExtent();
        testMeasureFunctionRunsOncePerPass();
        testLayoutInputScaleReachesMeasureCallback();
        testFlexBasisContentUsesMeasuredSize();
        testNestedAutoContainerMeasurementAndDump();
        testLayoutTreeBuilderKeepsStablePathsAcrossCollapsedChildren();
        testLinearBoxAdapterMatchesLegacyRows();
        testLinearBoxAdapterMatchesLegacyColumns();
        testLinearBoxAdapterMatchesLegacyLegacyMixedRowAlignment();
        testLinearBoxAdapterMatchesLegacyLegacyMixedColumnAlignment();
        testLinearBoxAdapterMatchesLegacyPercentAndMinMax();
        testLinearBoxAdapterMatchesLegacyMarginPaddingAndJustify();
        testLinearBoxAdapterMatchesLegacyCollapsedChildren();
        testLinearBoxAdapterMatchesLegacyAbsoluteChildren();
        testWrapPanelAdapterMatchesLegacyHorizontalWrap();
        testWrapPanelAdapterMatchesLegacyVerticalWrap();
        testWrapPanelAdapterMatchesLegacyPercentAndMinMax();
        testWrapPanelAdapterMatchesLegacyGrowShrinkPerLine();
        testWrapPanelAdapterMatchesLegacyOversizedClamp();
        testWrapPanelAdapterMatchesLegacyCollapsedChildren();
        testStackPanelLegacyBaselineStretchAndAlignment();
        testStackPanelLegacyBaselineAbsoluteChildDoesNotAffectDesiredSize();
        testStackPanelAdapterMatchesLegacyStretchAndAlignment();
        testStackPanelAdapterMatchesLegacyAbsoluteChild();
        testSlotBackedWidgetsRespectExplicitChildAlignment();
        testSplitPanelLegacyBaselineHorizontalAndVertical();
        testSplitPanelLegacyBaselineRatioUpdatePreservesTotalSize();
        testSplitPanelAdapterMatchesLegacyHorizontalAndVertical();
        testSplitPanelAdapterMatchesLegacyMinClampAndRatioUpdate();
        testDockPanelLegacyBaselineSequentialDockAndFill();
        testDockPanelAdapterMatchesLegacySequentialDockAndAbsoluteChild();
        testDockPanelAdapterMatchesLegacyLastChildFillDisabled();
        testGridBoxFrTemplateBaseline();
        testGridExplicitTracks();
        testGridSpan();
        testGridMinMax();
        testGridExplicitPlacement();
        testGridColumnFlow();
        testGridSparseLeavesHoles();
        testGridDenseBackfillsHoles();
        testGridJustifyCenter();
        testGridJustifySpaceBetween();
        testGridSparseRowKeepsTemplateColumns();
        testGridAlignEnd();
        testGridAlignStretch();
        testZIndexHitOrder();
        testGridBoxAdapterMatchesLegacyEqualCellsAndCollapsedChildren();
        testOverlayLayerLegacyBaselineIgnoresOverlayDesiredSize();
        testMinecraftZLayerPreservesAbsoluteContentBounds();
        testOverlayLayerRuntimeOrderKeepsContentBelowOverlays();
        testOverlayLayerCloseOnOutsideClickContract();
        testPopupLegacyBaselineAnchorsAndFlipsInsideHost();
        testPopupOverlayAdapterMatchesLegacyPlacement();
        testComboBoxOverlayLegacyBaselineDoesNotExpandNormalLayout();
        testDropDownBoxOverlayLegacyBaselineUsesContentHost();
        testComboBoxOverlayEngineInsideScrollParentUsesRootOverlayResolver();
        testComboBoxOverlayEngineRenderPathEscapesScrollViewClip();
        testComboBoxOverlayEngineNestedInScrollEngineContentUsesRootPortal();
        testDropDownBoxOverlayAdapterUsesContentHost();
        testScrollViewLegacyBaselineOverflowScrollbarsAndClamp();
        testScrollViewLegacyBaselineRenderClip();
        testScrollViewAdapterMatchesLegacyOverflowAndClamp();
        testScrollViewAdapterMatchesLegacyHorizontalOverflowAndClamp();
        testScrollViewAdapterMatchesLegacyBothAxisOverflowAndClamp();
        testScrollViewEngineScrollbarReservationPolicyMatchesLegacy();
        testScrollViewAdapterMatchesLegacyOverflowModes();
        testOverlayLayoutResolverPlacesPortalLikePopup();
        testOverlayLayoutResolverHostLookupOrderingAndPortalIds();
        testOverlayLayoutResolverAllowsOutsideScreenPolicy();
        System.out.println("LayoutEngineSelfTest passed");
    }

    private void testLayoutStyleSnapshotMapping() {
        LayoutStyle style = new LayoutStyle()
                .sizePercent(50.0f, 25.0f)
                .minSize(20.0f, 10.0f)
                .maxSizePercent(100.0f, 80.0f)
                .margin(1.0f, 2.0f, 3.0f, 4.0f)
                .padding(5.0f)
                .flexDirection(FlexDirection.ROW)
                .columnGap(6.0f)
                .flex(2.0f, 0.5f, SizeValue.px(40.0f))
                .alignItems(Align.CENTER)
                .justifyContent(Justify.SPACE_BETWEEN)
                .position(PositionType.ABSOLUTE)
                .inset(7.0f, 8.0f, 9.0f, 10.0f);

        LayoutStyleSnapshot snapshot = LayoutStyleMapper.from(style);
        expect(snapshot.width().equals(SizeValue.percent(50.0f))
                        && snapshot.height().equals(SizeValue.percent(25.0f))
                        && snapshot.minWidth().equals(SizeValue.px(20.0f))
                        && snapshot.maxHeight().equals(SizeValue.percent(80.0f)),
                "Engine mapper should preserve size values");
        expect(snapshot.margin().equals(new EdgeInsets(1.0f, 2.0f, 3.0f, 4.0f))
                        && snapshot.padding().equals(EdgeInsets.all(5.0f))
                        && snapshot.flexDirection() == FlexDirection.ROW
                        && near(snapshot.columnGap(), 6.0f)
                        && near(snapshot.flexGrow(), 2.0f)
                        && near(snapshot.flexShrink(), 0.5f)
                        && snapshot.flexBasis().equals(SizeValue.px(40.0f)),
                "Engine mapper should preserve box and flex values");
        expect(snapshot.alignItems() == Align.CENTER
                        && snapshot.justifyContent() == Justify.SPACE_BETWEEN
                        && snapshot.position() == PositionType.ABSOLUTE
                        && snapshot.left().equals(SizeValue.px(7.0f))
                        && snapshot.bottom().equals(SizeValue.px(10.0f)),
                "Engine mapper should preserve alignment and absolute inset values");
    }

    private void testLayoutStyleHelpers() {
        LayoutStyle fixed = new LayoutStyle().fixed(100.0f, 20.0f);
        expect(fixed.width().equals(SizeValue.px(100.0f))
                        && fixed.height().equals(SizeValue.px(20.0f))
                        && near(fixed.flexGrow(), 0.0f)
                        && near(fixed.flexShrink(), 0.0f)
                        && fixed.flexBasis().isAuto(),
                "Помощник fixed должен задать размеры и отключить flex-изменения");

        LayoutStyle fill = new LayoutStyle().fill();
        expect(fill.width().equals(SizeValue.percent(100.0f))
                        && fill.height().equals(SizeValue.percent(100.0f)),
                "Помощник fill должен задать 100 процентов для обоих размеров");

        LayoutStyle expand = new LayoutStyle().expand();
        expect(near(expand.flexGrow(), 1.0f)
                        && near(expand.flexShrink(), 1.0f)
                        && expand.flexBasis().equals(SizeValue.px(0.0f)),
                "Помощник expand должен занимать оставшееся место на главной оси");

        LayoutStyle centered = new LayoutStyle().center();
        expect(centered.alignItems() == Align.CENTER
                        && centered.justifyContent() == Justify.CENTER,
                "Помощник center должен центрировать детей контейнера по обеим осям");

        LayoutStyle rowSpacing = new LayoutStyle()
                .flexDirection(FlexDirection.ROW)
                .flexWrap(FlexWrap.WRAP)
                .rowGap(12.0f)
                .spacing(Orientation.HORIZONTAL, 7.0f);
        expect(near(rowSpacing.rowGap(), 0.0f) && near(rowSpacing.columnGap(), 7.0f)
                        && rowSpacing.flexDirection() == FlexDirection.ROW
                        && rowSpacing.flexWrap() == FlexWrap.WRAP,
                "Horizontal spacing should set only the main-axis gap without changing flex configuration");

        LayoutStyle columnSpacing = new LayoutStyle()
                .columnGap(12.0f)
                .spacing(Orientation.VERTICAL, 5.0f);
        expect(near(columnSpacing.rowGap(), 5.0f) && near(columnSpacing.columnGap(), 0.0f),
                "Vertical spacing should set row gap and clear the cross-axis gap");

        LayoutStyle nullOrientationSpacing = new LayoutStyle().spacing(null, Float.NaN);
        expect(near(nullOrientationSpacing.rowGap(), 0.0f)
                        && near(nullOrientationSpacing.columnGap(), 0.0f),
                "Null orientation should default to vertical and invalid spacing should normalize to zero");

        LayoutStyle centeredSelf = new LayoutStyle().centerSelf();
        expect(centeredSelf.alignSelf() == Align.CENTER,
                "Помощник centerSelf должен центрировать flex-элемент на поперечной оси");

        LayoutStyle cssFlex = new LayoutStyle().flex(2.0f);
        expect(near(cssFlex.flexGrow(), 2.0f)
                        && near(cssFlex.flexShrink(), 1.0f)
                        && cssFlex.flexBasis().equals(SizeValue.percent(0.0f)),
                "Однозначный помощник flex должен следовать семантике числового CSS flex");

        expect(EdgeInsets.css(1.0f, 2.0f, 3.0f, 4.0f).equals(new EdgeInsets(4.0f, 1.0f, 2.0f, 3.0f))
                        && EdgeInsets.css(1.0f, 2.0f).equals(new EdgeInsets(2.0f, 1.0f, 2.0f, 1.0f)),
                "Сокращение EdgeInsets.css должно использовать порядок CSS top/right/bottom/left");

        LayoutStyle implicitTracks = new LayoutStyle()
                .gridAutoColumnsOf(GridTrack.px(24.0f), GridTrack.fr(1.0f))
                .gridAutoRowsOf(GridTrack.auto(), GridTrack.minmax(GridTrack.px(12.0f), GridTrack.fr(1.0f)));
        expect(implicitTracks.gridAutoColumns().equals(java.util.List.of(GridTrack.px(24.0f), GridTrack.fr(1.0f)))
                        && implicitTracks.gridAutoRows().size() == 2,
                "Varargs-помощники должны настраивать неявные треки так же, как явные шаблоны");

        expect(new FlexBox().layoutStyle().flexDirection() == FlexDirection.ROW,
                "FlexBox по умолчанию должен использовать направление CSS row");
    }

    private void testLegacyConstraintMapping() {
        LayoutConstraints constraints = LayoutConstraints.DEFAULT
                .preferredSize(120.0f, LayoutConstraints.AUTO)
                .minSize(20.0f, 10.0f)
                .maxSize(160.0f, 80.0f)
                .margin(EdgeInsets.symmetric(3.0f, 4.0f))
                .grow(2.0f);

        LayoutStyleSnapshot snapshot = LayoutStyleMapper.from(constraints);
        expect(snapshot.width().equals(SizeValue.px(120.0f))
                        && snapshot.height().isAuto()
                        && snapshot.minWidth().equals(SizeValue.px(20.0f))
                        && snapshot.maxHeight().equals(SizeValue.px(80.0f)),
                "Engine mapper should project legacy constraints into snapshot sizes");

        LayoutStyle adapted = LayoutStyleLegacyAdapter.fromConstraints(constraints);
        expect(adapted.width().equals(SizeValue.px(120.0f))
                        && adapted.height().isAuto()
                        && near(adapted.flexGrow(), 2.0f),
                "Legacy-адаптер должен переносить constraints в текущий стиль");

        LayoutConstraints roundTrip = LayoutStyleLegacyAdapter.toConstraints(adapted, LayoutConstraints.DEFAULT);
        expect(near(roundTrip.preferredWidth(), 120.0f)
                        && LayoutConstraints.isAuto(roundTrip.preferredHeight())
                        && near(roundTrip.grow(), 2.0f),
                "Legacy-адаптер должен переносить текущий стиль обратно в constraints");
        expect(snapshot.margin().equals(EdgeInsets.symmetric(3.0f, 4.0f))
                        && near(snapshot.flexGrow(), 2.0f)
                        && near(snapshot.flexShrink(), 1.0f),
                "Engine mapper should project legacy margin and grow");
    }

    private void testLayoutCacheKeysAndInvalidation() {
        LayoutNode root = LayoutNode.builder("root")
                .style(new LayoutStyle().width(10.0f).height(5.0f))
                .build();
        LayoutOutput output = DefaultLayoutEngine.INSTANCE.compute(root, LayoutInput.of(10.0f, 5.0f));
        LayoutCache cache = new LayoutCache(1);
        LayoutCache.Key key = LayoutCache.Key.of(root.id(), 10.0f, 5.0f, 1.0f, 1L, 1L, 1L, 1L);
        LayoutCache.Key changedContent = LayoutCache.Key.of(root.id(), 10.0f, 5.0f, 1.0f, 1L, 1L, 2L, 1L);

        cache.put(key, output);
        expect(cache.get(key) == output && cache.get(changedContent) == null,
                "LayoutCache key should include constraints and invalidation versions");

        LayoutNode other = LayoutNode.builder("other").build();
        LayoutOutput otherOutput = DefaultLayoutEngine.INSTANCE.compute(other, LayoutInput.of(1.0f, 1.0f));
        LayoutCache.Key otherKey = LayoutCache.Key.of(other.id(), 1.0f, 1.0f, 1.0f, 0L, 0L, 0L, 0L);
        cache.put(otherKey, otherOutput);
        expect(cache.size() == 1 && cache.get(key) == null && cache.get(otherKey) == otherOutput,
                "LayoutCache should evict least-recently-used outputs past its entry limit");

        cache.invalidateRoot(other.id());
        expect(cache.size() == 0, "LayoutCache should invalidate all outputs for a root id");
    }

    private void testNodeSnapshotsStyle() {
        LayoutStyle source = new LayoutStyle().width(40.0f).height(10.0f);
        LayoutNode node = LayoutNode.builder("stable")
                .style(source)
                .measure(context -> LayoutSize.of(1.0f, 1.0f))
                .build();
        source.width(90.0f);
        expect(node.style().width().equals(SizeValue.px(40.0f)),
                "LayoutNode should keep an immutable style snapshot");
    }

    private void testLayoutTreeRejectsDuplicateIds() {
        boolean duplicateSiblingRejected = false;
        try {
            LayoutNode.builder("root")
                    .child(LayoutNode.builder("same").build())
                    .child(LayoutNode.builder("same").build())
                    .build();
        } catch (IllegalArgumentException expected) {
            duplicateSiblingRejected = expected.getMessage().contains("Duplicate child layout node id");
        }
        expect(duplicateSiblingRejected, "A layout node should reject sibling nodes with duplicate identifiers");

        LayoutNode root = LayoutNode.builder("root")
                .child(LayoutNode.builder("first")
                        .child(LayoutNode.builder("shared").build())
                        .build())
                .child(LayoutNode.builder("second")
                        .child(LayoutNode.builder("shared").build())
                        .build())
                .build();
        boolean duplicateDescendantRejected = false;
        try {
            DefaultLayoutEngine.INSTANCE.compute(root, LayoutInput.of(100.0f, 50.0f));
        } catch (IllegalArgumentException expected) {
            duplicateDescendantRejected = expected.getMessage().contains("Duplicate layout node id");
        }
        expect(duplicateDescendantRejected, "A layout pass should reject duplicate identifiers anywhere in the tree");
    }

    private void testFlexRowComputation() {
        LayoutNode fixed = LayoutNode.builder("fixed")
                .style(new LayoutStyle().width(40.0f).height(10.0f).flexShrink(0.0f))
                .build();
        LayoutNode grow = LayoutNode.builder("grow")
                .style(new LayoutStyle().height(10.0f).flexGrow(1.0f).flexShrink(1.0f))
                .build();
        LayoutNode root = LayoutNode.builder("root")
                .style(new LayoutStyle()
                        .flexDirection(FlexDirection.ROW)
                        .padding(5.0f)
                        .columnGap(10.0f)
                        .alignItems(Align.CENTER))
                .child(fixed)
                .child(grow)
                .build();

        LayoutOutput output = DefaultLayoutEngine.INSTANCE.compute(root, LayoutInput.of(120.0f, 30.0f));
        LayoutResult fixedResult = output.result(fixed.id());
        LayoutResult growResult = output.result(grow.id());
        expect(near(fixedResult.x(), 5.0f) && near(fixedResult.y(), 10.0f)
                        && near(fixedResult.width(), 40.0f) && near(fixedResult.height(), 10.0f),
                "Engine flex row should place fixed child inside padding and center it on cross axis");
        expect(near(growResult.x(), 55.0f) && near(growResult.y(), 10.0f)
                        && near(growResult.width(), 60.0f) && near(growResult.height(), 10.0f),
                "Engine flex row should assign remaining main-axis space to flexGrow child");
    }

    private void testAbsoluteChildDoesNotAffectFlow() {
        LayoutNode normal = LayoutNode.builder("normal")
                .style(new LayoutStyle().width(50.0f).height(20.0f).flexShrink(0.0f))
                .build();
        LayoutNode overlay = LayoutNode.builder("overlay")
                .style(new LayoutStyle()
                        .position(PositionType.ABSOLUTE)
                        .width(30.0f)
                        .height(12.0f)
                        .left(80.0f)
                        .top(4.0f))
                .build();
        LayoutNode root = LayoutNode.builder("root")
                .style(new LayoutStyle().flexDirection(FlexDirection.ROW))
                .child(normal)
                .child(overlay)
                .build();

        LayoutOutput output = DefaultLayoutEngine.INSTANCE.compute(root, LayoutInput.of(120.0f, 40.0f));
        expect(near(output.result(normal.id()).x(), 0.0f)
                        && near(output.result(normal.id()).width(), 50.0f),
                "Absolute children should not consume normal flex flow space");
        expect(near(output.result(overlay.id()).x(), 80.0f)
                        && near(output.result(overlay.id()).y(), 4.0f)
                        && near(output.result(overlay.id()).width(), 30.0f),
                "Absolute child should be positioned by inset inside parent content box");
        expect(LayoutDebugDumper.dump(output).contains("overlay 80,4 30x12"),
                "Engine debug dump should expose stable snapshot-friendly bounds");
    }

    private void testAbsoluteChildRespectsMarginsAndOppositeInsets() {
        LayoutNode anchored = LayoutNode.builder("anchored")
                .style(new LayoutStyle()
                        .position(PositionType.ABSOLUTE)
                        .width(20.0f)
                        .height(10.0f)
                        .left(5.0f)
                        .top(6.0f)
                        .margin(2.0f, 3.0f, 4.0f, 5.0f))
                .build();
        LayoutNode stretched = LayoutNode.builder("stretched")
                .style(new LayoutStyle()
                        .position(PositionType.ABSOLUTE)
                        .height(8.0f)
                        .left(10.0f)
                        .right(15.0f)
                        .bottom(7.0f)
                        .margin(1.0f, 2.0f, 3.0f, 4.0f))
                .build();
        LayoutNode root = LayoutNode.builder("root")
                .style(new LayoutStyle()
                        .padding(10.0f)
                        .flexDirection(FlexDirection.ROW))
                .child(anchored)
                .child(stretched)
                .build();

        LayoutOutput output = DefaultLayoutEngine.INSTANCE.compute(root, LayoutInput.of(100.0f, 60.0f));
        LayoutResult anchoredResult = output.result(anchored.id());
        LayoutResult stretchedResult = output.result(stretched.id());
        expect(near(anchoredResult.x(), 17.0f)
                        && near(anchoredResult.y(), 19.0f)
                        && near(anchoredResult.width(), 20.0f)
                        && near(anchoredResult.height(), 10.0f),
                "Absolute child should offset leading insets by margins inside parent content");
        expect(near(stretchedResult.x(), 21.0f)
                        && near(stretchedResult.y(), 31.0f)
                        && near(stretchedResult.width(), 51.0f)
                        && near(stretchedResult.height(), 8.0f),
                "Absolute child should subtract margins when stretching between left/right or using trailing inset");
    }

    private void testLayoutResultReportsOverflowExtent() {
        LayoutNode child = LayoutNode.builder("overflow")
                .style(new LayoutStyle()
                        .position(PositionType.ABSOLUTE)
                        .width(40.0f)
                        .height(12.0f)
                        .left(75.0f)
                        .top(20.0f))
                .build();
        LayoutNode root = LayoutNode.builder("root")
                .style(new LayoutStyle().padding(5.0f))
                .child(child)
                .build();

        LayoutOutput output = DefaultLayoutEngine.INSTANCE.compute(root, LayoutInput.of(100.0f, 40.0f));
        LayoutResult rootResult = output.rootResult();
        expect(near(rootResult.contentWidth(), 90.0f)
                        && near(rootResult.contentHeight(), 30.0f),
                "Layout engine result should keep viewport content size separate from overflow");
        expect(near(rootResult.overflowWidth(), 115.0f)
                        && near(rootResult.overflowHeight(), 32.0f),
                "Layout engine result should expose child overflow extent relative to content box");
    }

    private void testNestedLayoutOverflowExtent() {
        LayoutNode overflowingChild = LayoutNode.builder("overflowingChild")
                .style(new LayoutStyle()
                        .position(PositionType.ABSOLUTE)
                        .width(20.0f)
                        .height(20.0f)
                        .left(10.0f)
                        .top(5.0f))
                .child(LayoutNode.builder("deepOverflow")
                        .style(new LayoutStyle()
                                .position(PositionType.ABSOLUTE)
                                .width(40.0f)
                                .height(20.0f)
                                .left(100.0f)
                                .top(80.0f))
                        .build())
                .build();
        LayoutNode root = LayoutNode.builder("root")
                .style(new LayoutStyle().width(100.0f).height(50.0f))
                .child(overflowingChild)
                .build();

        LayoutResult rootResult = DefaultLayoutEngine.INSTANCE.compute(root, LayoutInput.of(100.0f, 50.0f))
                .rootResult();
        expect(near(rootResult.overflowWidth(), 150.0f)
                        && near(rootResult.overflowHeight(), 105.0f),
                "A parent layout result should include overflow from its nested descendants");

        LayoutNode clippedChild = LayoutNode.builder("clippedChild")
                .style(new LayoutStyle()
                        .position(PositionType.ABSOLUTE)
                        .width(20.0f)
                        .height(20.0f)
                        .left(10.0f)
                        .top(5.0f)
                        .overflow(Overflow.HIDDEN))
                .child(LayoutNode.builder("clippedOverflow")
                        .style(new LayoutStyle()
                                .position(PositionType.ABSOLUTE)
                                .width(40.0f)
                                .height(20.0f)
                                .left(100.0f)
                                .top(80.0f))
                        .build())
                .build();
        LayoutNode clippedRoot = LayoutNode.builder("clippedRoot")
                .style(new LayoutStyle().width(100.0f).height(50.0f))
                .child(clippedChild)
                .build();
        LayoutResult clippedRootResult = DefaultLayoutEngine.INSTANCE
                .compute(clippedRoot, LayoutInput.of(100.0f, 50.0f))
                .rootResult();
        expect(near(clippedRootResult.overflowWidth(), 100.0f)
                        && near(clippedRootResult.overflowHeight(), 50.0f),
                "A parent should not inherit descendant overflow through a child that clips it");
    }

    private void testMeasureFunctionRunsOncePerPass() {
        AtomicInteger measures = new AtomicInteger();
        LayoutNode leaf = LayoutNode.builder("leaf")
                .style(new LayoutStyle().height(10.0f))
                .measure(context -> {
                    measures.incrementAndGet();
                    return LayoutSize.of(20.0f, 10.0f);
                })
                .build();
        LayoutNode root = LayoutNode.builder("root")
                .style(new LayoutStyle()
                        .flexDirection(FlexDirection.ROW)
                        .alignItems(Align.CENTER))
                .child(leaf)
                .build();

        DefaultLayoutEngine.INSTANCE.compute(root, LayoutInput.of(100.0f, 40.0f));
        expect(measures.get() == 1,
                "Layout engine should cache leaf measurement within one compute pass");
    }

    private void testLayoutInputScaleReachesMeasureCallback() {
        AtomicInteger measureCount = new AtomicInteger();
        float[] measuredScale = {0.0f};
        LayoutNode root = LayoutNode.builder("scale")
                .measure(context -> {
                    measureCount.incrementAndGet();
                    measuredScale[0] = context.scale();
                    return LayoutSize.of(20.0f, 10.0f);
                })
                .build();

        DefaultLayoutEngine.INSTANCE.compute(root, LayoutInput.of(100.0f, 50.0f, 2.5f));
        expect(measureCount.get() == 1 && near(measuredScale[0], 2.5f),
                "The layout input scale should reach content measurement callbacks");
        expect(near(new LayoutInput(100.0f, 50.0f, 0.0f).toContext().scale(), 1.0f),
                "Invalid layout input scales should normalize to the default scale");
    }

    private void testFlexBasisContentUsesMeasuredSize() {
        LayoutNode sized = LayoutNode.builder("sized")
                .style(new LayoutStyle().width(200.0f).height(10.0f).flexShrink(0.0f))
                .measure(context -> LayoutSize.of(50.0f, 10.0f))
                .build();
        LayoutNode sizedRoot = LayoutNode.builder("root")
                .style(new LayoutStyle().flexDirection(FlexDirection.ROW))
                .child(sized)
                .build();
        LayoutOutput sizedOutput = DefaultLayoutEngine.INSTANCE.compute(sizedRoot, LayoutInput.of(300.0f, 30.0f));
        expect(near(sizedOutput.result(sized.id()).width(), 200.0f),
                "Explicit width should win over measured content without content basis");

        LayoutNode content = LayoutNode.builder("content")
                .style(new LayoutStyle()
                        .width(200.0f)
                        .height(10.0f)
                        .flexShrink(0.0f)
                        .flexBasis(SizeValue.content()))
                .measure(context -> LayoutSize.of(50.0f, 10.0f))
                .build();
        LayoutNode contentRoot = LayoutNode.builder("root")
                .style(new LayoutStyle().flexDirection(FlexDirection.ROW))
                .child(content)
                .build();
        LayoutOutput contentOutput = DefaultLayoutEngine.INSTANCE.compute(contentRoot, LayoutInput.of(300.0f, 30.0f));
        expect(near(contentOutput.result(content.id()).width(), 50.0f),
                "flex-basis: content should size from measured content ignoring explicit width");
    }

    private void testNestedAutoContainerMeasurementAndDump() {
        LayoutNode a = LayoutNode.builder("a")
                .style(new LayoutStyle().width(20.0f).height(10.0f).flexShrink(0.0f))
                .build();
        LayoutNode b = LayoutNode.builder("b")
                .style(new LayoutStyle().width(30.0f).height(12.0f).flexShrink(0.0f))
                .build();
        LayoutNode row = LayoutNode.builder("row")
                .style(new LayoutStyle()
                        .flexDirection(FlexDirection.ROW)
                        .columnGap(5.0f)
                        .alignItems(Align.START))
                .child(a)
                .child(b)
                .build();
        LayoutNode root = LayoutNode.builder("root")
                .style(new LayoutStyle()
                        .flexDirection(FlexDirection.COLUMN)
                        .padding(2.0f))
                .child(row)
                .build();

        LayoutSize measured = DefaultLayoutEngine.INSTANCE.measure(
                root, LayoutInput.of(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY));
        expect(near(measured.width(), 59.0f) && near(measured.height(), 16.0f),
                "Layout engine should recursively measure nested auto flex containers");

        LayoutOutput output = DefaultLayoutEngine.INSTANCE.compute(root, LayoutInput.of(100.0f, 50.0f));
        String dump = LayoutDebugDumper.dump(root, output);
        expect(dump.equals("""
                        root 0,0 100x50
                          row 2,2 96x12
                            a 2,2 20x10
                            b 27,2 30x12"""),
                "Layout engine tree dump should preserve stable nested snapshot bounds");
    }

    private void testLayoutTreeBuilderKeepsStablePathsAcrossCollapsedChildren() {
        HBox root = new HBox();
        Box collapsed = new Box();
        collapsed.visibility(Visibility.COLLAPSED);
        Box visible = new Box();
        root.addChild(collapsed);
        root.addChild(visible);
        root.applyQueuedMutations();

        LayoutNode node = new LayoutTreeBuilder().build(root);
        expect(node.children().size() == 1 && node.children().get(0).id().value().equals("root/1"),
                "LayoutTreeBuilder should keep original child indices in stable node ids");
    }

    private void testLinearBoxAdapterMatchesLegacyRows() {
        HBox legacy = buildRow();
        HBox engine = buildRow();
        legacy.arrange(new MutableRect(0.0f, 0.0f, 150.0f, 30.0f));
        try {
            engine.arrange(new MutableRect(0.0f, 0.0f, 150.0f, 30.0f));
        } finally {
        }
        assertSameBounds(legacy.children().get(0), engine.children().get(0), "fixed row child");
        assertSameBounds(legacy.children().get(1), engine.children().get(1), "flex row child");
    }

    private void testLinearBoxAdapterMatchesLegacyColumns() {
        VBox legacy = buildColumn();
        VBox engine = buildColumn();
        legacy.measure(new dev.sixik.unigui.api.layout.LayoutContext(90.0f, 120.0f));
        legacy.arrange(new MutableRect(0.0f, 0.0f, 90.0f, 120.0f));
        try {
            engine.measure(new dev.sixik.unigui.api.layout.LayoutContext(90.0f, 120.0f));
            engine.arrange(new MutableRect(0.0f, 0.0f, 90.0f, 120.0f));
        } finally {
        }
        expect(near(legacy.desiredSize().width(), engine.desiredSize().width())
                        && near(legacy.desiredSize().height(), engine.desiredSize().height()),
                "LinearBox Engine opt-in should match Legacy desired size for column");
        assertSameBounds(legacy.children().get(0), engine.children().get(0), "top column child");
        assertSameBounds(legacy.children().get(1), engine.children().get(1), "grow column child");
    }

    private void testLinearBoxAdapterMatchesLegacyLegacyMixedRowAlignment() {
        HBox legacy = buildLegacyMixedRowAlignment();
        HBox engine = buildLegacyMixedRowAlignment();
        legacy.arrange(new MutableRect(0.0f, 0.0f, 80.0f, 40.0f));
        try {
            engine.arrange(new MutableRect(0.0f, 0.0f, 80.0f, 40.0f));
        } finally {
        }
        assertSameBounds(legacy.children().get(0), engine.children().get(0), "legacy mixed row alignment child");
    }

    private void testLinearBoxAdapterMatchesLegacyLegacyMixedColumnAlignment() {
        VBox legacy = buildLegacyMixedColumnAlignment();
        VBox engine = buildLegacyMixedColumnAlignment();
        legacy.arrange(new MutableRect(0.0f, 0.0f, 80.0f, 40.0f));
        try {
            engine.arrange(new MutableRect(0.0f, 0.0f, 80.0f, 40.0f));
        } finally {
        }
        assertSameBounds(legacy.children().get(0), engine.children().get(0), "legacy mixed column alignment child");
    }

    private void testLinearBoxAdapterMatchesLegacyPercentAndMinMax() {
        HBox legacy = buildPercentMinMaxRow();
        HBox engine = buildPercentMinMaxRow();
        assertLinearBoxMatches(legacy, engine, new MutableRect(0.0f, 0.0f, 200.0f, 50.0f),
                "percent/min/max row");
    }

    private void testLinearBoxAdapterMatchesLegacyMarginPaddingAndJustify() {
        HBox legacy = buildMarginPaddingJustifyRow();
        HBox engine = buildMarginPaddingJustifyRow();
        assertLinearBoxMatches(legacy, engine, new MutableRect(0.0f, 0.0f, 140.0f, 50.0f),
                "margin/padding/justify row");
    }

    private void testLinearBoxAdapterMatchesLegacyCollapsedChildren() {
        HBox legacy = buildCollapsedRow();
        HBox engine = buildCollapsedRow();
        assertLinearBoxMatches(legacy, engine, new MutableRect(0.0f, 0.0f, 100.0f, 30.0f),
                "collapsed child row");
        expect(near(engine.children().get(1).layoutBounds().width(), 0.0f)
                        && near(engine.children().get(1).layoutBounds().height(), 0.0f),
                "Collapsed child should remain unarranged in Engine opt-in path");
    }

    private void testLinearBoxAdapterMatchesLegacyAbsoluteChildren() {
        HBox legacy = buildAbsoluteRow();
        HBox engine = buildAbsoluteRow();
        assertLinearBoxMatches(legacy, engine, new MutableRect(0.0f, 0.0f, 120.0f, 50.0f),
                "absolute child row");
    }

    private void testWrapPanelAdapterMatchesLegacyHorizontalWrap() {
        WrapPanel legacy = buildHorizontalWrap();
        WrapPanel engine = buildHorizontalWrap();
        legacy.measure(new dev.sixik.unigui.api.layout.LayoutContext(100.0f, 100.0f));
        legacy.arrange(new MutableRect(0.0f, 0.0f, 100.0f, 60.0f));
        try {
            engine.measure(new dev.sixik.unigui.api.layout.LayoutContext(100.0f, 100.0f));
            engine.arrange(new MutableRect(0.0f, 0.0f, 100.0f, 60.0f));
        } finally {
        }
        expect(near(legacy.desiredSize().width(), engine.desiredSize().width())
                        && near(legacy.desiredSize().height(), engine.desiredSize().height()),
                "WrapPanel Engine opt-in should match Legacy desired size for horizontal wrap");
        for (int i = 0; i < legacy.children().size(); i++) {
            assertSameBounds(legacy.children().get(i), engine.children().get(i), "horizontal wrap child " + i);
        }
    }

    private void testWrapPanelAdapterMatchesLegacyVerticalWrap() {
        WrapPanel legacy = buildVerticalWrap();
        WrapPanel engine = buildVerticalWrap();
        legacy.measure(new dev.sixik.unigui.api.layout.LayoutContext(100.0f, 58.0f));
        legacy.arrange(new MutableRect(0.0f, 0.0f, 100.0f, 58.0f));
        try {
            engine.measure(new dev.sixik.unigui.api.layout.LayoutContext(100.0f, 58.0f));
            engine.arrange(new MutableRect(0.0f, 0.0f, 100.0f, 58.0f));
        } finally {
        }
        expect(near(legacy.desiredSize().width(), engine.desiredSize().width())
                        && near(legacy.desiredSize().height(), engine.desiredSize().height()),
                "WrapPanel Engine opt-in should match Legacy desired size for vertical wrap");
        for (int i = 0; i < legacy.children().size(); i++) {
            assertSameBounds(legacy.children().get(i), engine.children().get(i), "vertical wrap child " + i);
        }
    }

    private void testWrapPanelAdapterMatchesLegacyPercentAndMinMax() {
        WrapPanel legacy = buildPercentMinMaxWrap();
        WrapPanel engine = buildPercentMinMaxWrap();
        assertWrapPanelMatches(legacy, engine, new MutableRect(0.0f, 0.0f, 120.0f, 60.0f),
                "percent/min/max wrap");
    }

    private void testWrapPanelAdapterMatchesLegacyGrowShrinkPerLine() {
        WrapPanel legacy = buildGrowShrinkWrap();
        WrapPanel engine = buildGrowShrinkWrap();
        assertWrapPanelMatches(legacy, engine, new MutableRect(0.0f, 0.0f, 110.0f, 60.0f),
                "grow/shrink per wrapped line");
    }

    private void testWrapPanelAdapterMatchesLegacyOversizedClamp() {
        WrapPanel legacy = buildOversizedWrap();
        WrapPanel engine = buildOversizedWrap();
        assertWrapPanelMatches(legacy, engine, new MutableRect(0.0f, 0.0f, 80.0f, 40.0f),
                "oversized wrap item clamp");
    }

    private void testWrapPanelAdapterMatchesLegacyCollapsedChildren() {
        WrapPanel legacy = buildCollapsedWrap();
        WrapPanel engine = buildCollapsedWrap();
        assertWrapPanelMatches(legacy, engine, new MutableRect(0.0f, 0.0f, 100.0f, 50.0f),
                "collapsed wrap child");
        expect(near(engine.children().get(1).layoutBounds().width(), 0.0f)
                        && near(engine.children().get(1).layoutBounds().height(), 0.0f),
                "Collapsed WrapPanel child should remain unarranged in Engine opt-in path");
    }

    private void testStackPanelLegacyBaselineStretchAndAlignment() {
        StackPanel stack = new StackPanel();
        stack.layout(style -> style.padding(5.0f));
        Box stretch = new Box();
        Box aligned = new Box();
        aligned.layout(style -> style.size(20.0f, 10.0f).margin(2.0f, 3.0f, 4.0f, 5.0f).align(Alignment.END, Alignment.CENTER));
        stack.addChild(stretch);
        stack.addChild(aligned);
        stack.applyQueuedMutations();

        stack.measure(new dev.sixik.unigui.api.layout.LayoutContext(100.0f, 50.0f));
        stack.arrange(new MutableRect(0.0f, 0.0f, 100.0f, 50.0f));

        expect(near(stack.desiredSize().width(), 36.0f)
                        && near(stack.desiredSize().height(), 28.0f),
                "StackPanel Legacy baseline should measure max non-absolute outer child size plus padding");
        expect(near(stretch.layoutBounds().x(), 5.0f)
                        && near(stretch.layoutBounds().y(), 5.0f)
                        && near(stretch.layoutBounds().width(), 90.0f)
                        && near(stretch.layoutBounds().height(), 40.0f),
                "StackPanel Legacy baseline should stretch default children over content bounds");
        expect(near(aligned.layoutBounds().x(), 71.0f)
                        && near(aligned.layoutBounds().y(), 19.0f)
                        && near(aligned.layoutBounds().width(), 20.0f)
                        && near(aligned.layoutBounds().height(), 10.0f),
                "StackPanel Legacy baseline should honor margin, preferred size and alignment");
    }

    private void testStackPanelLegacyBaselineAbsoluteChildDoesNotAffectDesiredSize() {
        StackPanel stack = new StackPanel();
        stack.layout(style -> style.padding(4.0f));
        Box normal = new Box();
        normal.layout(style -> style.size(20.0f, 10.0f));
        Box absolute = new Box();
        absolute.layout(style -> style
                .position(PositionType.ABSOLUTE)
                .width(30.0f)
                .height(12.0f)
                .left(40.0f)
                .top(8.0f)
                .margin(2.0f));
        stack.addChild(normal);
        stack.addChild(absolute);
        stack.applyQueuedMutations();

        stack.measure(new dev.sixik.unigui.api.layout.LayoutContext(100.0f, 50.0f));
        stack.arrange(new MutableRect(0.0f, 0.0f, 100.0f, 50.0f));

        expect(near(stack.desiredSize().width(), 28.0f)
                        && near(stack.desiredSize().height(), 18.0f),
                "StackPanel Legacy baseline should exclude absolute children from desired size");
        expect(near(absolute.layoutBounds().x(), 46.0f)
                        && near(absolute.layoutBounds().y(), 14.0f)
                        && near(absolute.layoutBounds().width(), 30.0f)
                        && near(absolute.layoutBounds().height(), 12.0f),
                "StackPanel Legacy baseline should arrange absolute children inside content bounds with margins");
    }

    private void testStackPanelAdapterMatchesLegacyStretchAndAlignment() {
        StackPanel legacy = buildStackStretchAndAlignment();
        StackPanel engine = buildStackStretchAndAlignment();
        assertStackPanelMatches(legacy, engine, new MutableRect(0.0f, 0.0f, 100.0f, 50.0f),
                "stretch/alignment stack");
    }

    private void testStackPanelAdapterMatchesLegacyAbsoluteChild() {
        StackPanel legacy = buildStackAbsoluteChild();
        StackPanel engine = buildStackAbsoluteChild();
        assertStackPanelMatches(legacy, engine, new MutableRect(0.0f, 0.0f, 100.0f, 50.0f),
                "absolute child stack");
    }

    private void testSlotBackedWidgetsRespectExplicitChildAlignment() {
        Box panel = new Box();
        Button panelChild = alignedButton(20.0f, 10.0f, Alignment.END, Alignment.CENTER);
        panelChild.layout(style -> style.margin(2.0f, 3.0f, 4.0f, 5.0f));
        panel.addChild(panelChild);
        panel.measure(new LayoutContext(100.0f, 50.0f));
        panel.arrange(new MutableRect(0.0f, 0.0f, 100.0f, 50.0f));
        assertBounds(panelChild, 76.0f, 19.0f, 20.0f, 10.0f,
                "PanelWidget/Box should align relative children inside its content slot");

        Button cachedContent = alignedButton(20.0f, 10.0f, Alignment.CENTER, Alignment.END);
        CachedSubtreeWidget cached = new CachedSubtreeWidget(cachedContent);
        cached.measure(new LayoutContext(100.0f, 50.0f));
        cached.arrange(new MutableRect(0.0f, 0.0f, 100.0f, 50.0f));
        assertBounds(cachedContent, 40.0f, 40.0f, 20.0f, 10.0f,
                "CachedSubtreeWidget should align wrapped content inside cache bounds");

        Button anchor = new Button("anchor");
        anchor.layout(style -> style.size(20.0f, 10.0f));
        anchor.measure(new LayoutContext(200.0f, 120.0f));
        anchor.arrange(new MutableRect(0.0f, 0.0f, 20.0f, 10.0f));
        Button popupContent = alignedButton(20.0f, 10.0f, Alignment.END, Alignment.CENTER);
        Popup popup = new Popup(anchor, popupContent)
                .padding(EdgeInsets.ZERO)
                .open();
        popup.layout(style -> style.size(80.0f, 50.0f));
        popup.measure(new LayoutContext(200.0f, 120.0f));
        popup.arrange(new MutableRect(0.0f, 0.0f, 200.0f, 120.0f));
        assertBounds(popupContent,
                popup.layoutBounds().x() + 60.0f,
                popup.layoutBounds().y() + 20.0f,
                20.0f,
                10.0f,
                "Popup should align content inside the placed popup body");

        ScrollView scroll = new ScrollView();
        Button scrollContent = alignedButton(20.0f, 10.0f, Alignment.END, Alignment.CENTER);
        scroll.content(scrollContent);
        scroll.measure(new LayoutContext(100.0f, 50.0f));
        scroll.arrange(new MutableRect(0.0f, 0.0f, 100.0f, 50.0f));
        assertBounds(scrollContent, 80.0f, 20.0f, 20.0f, 10.0f,
                "ScrollView should align content when the viewport is larger than content");

        Button firstPane = alignedButton(20.0f, 10.0f, Alignment.END, Alignment.CENTER);
        Button secondPane = new Button("second");
        SplitPanel split = new SplitPanel(firstPane, secondPane)
                .orientation(Orientation.HORIZONTAL)
                .splitterThickness(5.0f)
                .minFirstSize(0.0f)
                .minSecondSize(0.0f);
        split.measure(new LayoutContext(100.0f, 40.0f));
        split.arrange(new MutableRect(0.0f, 0.0f, 100.0f, 40.0f));
        assertBounds(firstPane, 27.5f, 15.0f, 20.0f, 10.0f,
                "SplitPanel should align pane content inside its fixed split slot");

        Button nodeContent = alignedButton(20.0f, 10.0f, Alignment.CENTER, Alignment.END);
        NodeGraph graph = new NodeGraph().itemContentPadding(0.0f);
        graph.addItem(new NodeGraphItem("node", nodeContent, 0.0f, 0.0f).size(80.0f, 50.0f));
        graph.measure(new LayoutContext(200.0f, 100.0f));
        graph.arrange(new MutableRect(0.0f, 0.0f, 200.0f, 100.0f));
        assertBounds(nodeContent, 30.0f, 40.0f, 20.0f, 10.0f,
                "NodeGraph should align item content inside node content bounds");

        VirtualListView list = new VirtualListView()
                .itemCount(1)
                .itemHeight(30.0f)
                .itemFactory(index -> alignedButton(20.0f, 10.0f, Alignment.END, Alignment.CENTER));
        list.measure(new LayoutContext(100.0f, 30.0f));
        list.arrange(new MutableRect(0.0f, 0.0f, 100.0f, 30.0f));
        Widget row = list.children().get(0);
        assertBounds(row, 80.0f, 10.0f, 20.0f, 10.0f,
                "VirtualListView should align realized row widgets inside their row slot");
    }

    private void testSplitPanelLegacyBaselineHorizontalAndVertical() {
        SplitPanel horizontal = buildSplitPanel(Orientation.HORIZONTAL, 0.25f, 6.0f, 20.0f, 30.0f);
        horizontal.measure(new dev.sixik.unigui.api.layout.LayoutContext(200.0f, 80.0f));
        horizontal.arrange(new MutableRect(0.0f, 0.0f, 200.0f, 80.0f));

        expect(near(horizontal.desiredSize().width(), 200.0f)
                        && near(horizontal.desiredSize().height(), 80.0f)
                        && near(horizontal.first().layoutBounds().width(), 48.5f)
                        && near(horizontal.splitter().layoutBounds().x(), 48.5f)
                        && near(horizontal.splitter().layoutBounds().width(), 6.0f)
                        && near(horizontal.second().layoutBounds().x(), 54.5f)
                        && near(horizontal.second().layoutBounds().width(), 145.5f),
                "SplitPanel Legacy horizontal baseline should split panes around the managed splitter");

        SplitPanel vertical = buildSplitPanel(Orientation.VERTICAL, 0.60f, 8.0f, 24.0f, 28.0f);
        vertical.measure(new dev.sixik.unigui.api.layout.LayoutContext(120.0f, 120.0f));
        vertical.arrange(new MutableRect(0.0f, 0.0f, 120.0f, 120.0f));

        expect(near(vertical.first().layoutBounds().height(), 67.2f)
                        && near(vertical.splitter().layoutBounds().y(), 67.2f)
                        && near(vertical.splitter().layoutBounds().height(), 8.0f)
                        && near(vertical.second().layoutBounds().y(), 75.2f)
                        && near(vertical.second().layoutBounds().height(), 44.8f),
                "SplitPanel Legacy vertical baseline should split panes around the managed splitter");
    }

    private void testSplitPanelLegacyBaselineRatioUpdatePreservesTotalSize() {
        SplitPanel split = buildSplitPanel(Orientation.HORIZONTAL, 0.90f, 5.0f, 24.0f, 30.0f);
        split.measure(new dev.sixik.unigui.api.layout.LayoutContext(100.0f, 40.0f));
        split.arrange(new MutableRect(0.0f, 0.0f, 100.0f, 40.0f));
        expect(near(split.first().layoutBounds().width(), 65.0f)
                        && near(split.second().layoutBounds().width(), 30.0f),
                "SplitPanel Legacy baseline should clamp first pane to leave min second size");
        assertSplitPanelFillsBounds(split, "SplitPanel Legacy max-ratio clamp");

        split.splitRatio(0.20f);
        split.arrange(new MutableRect(0.0f, 0.0f, 100.0f, 40.0f));
        expect(near(split.first().layoutBounds().width(), 24.0f)
                        && near(split.second().layoutBounds().width(), 71.0f),
                "SplitPanel Legacy baseline should update pane sizes after ratio changes and honor min first size");
        assertSplitPanelFillsBounds(split, "SplitPanel Legacy min-ratio clamp");
    }

    private void testSplitPanelAdapterMatchesLegacyHorizontalAndVertical() {
        assertSplitPanelMatches(
                buildSplitPanel(Orientation.HORIZONTAL, 0.35f, 7.0f, 22.0f, 28.0f),
                buildSplitPanel(Orientation.HORIZONTAL, 0.35f, 7.0f, 22.0f, 28.0f),
                new MutableRect(0.0f, 0.0f, 180.0f, 70.0f),
                "horizontal split");
        assertSplitPanelMatches(
                buildSplitPanel(Orientation.VERTICAL, 0.62f, 6.0f, 20.0f, 24.0f),
                buildSplitPanel(Orientation.VERTICAL, 0.62f, 6.0f, 20.0f, 24.0f),
                new MutableRect(0.0f, 0.0f, 110.0f, 140.0f),
                "vertical split");
    }

    private void testSplitPanelAdapterMatchesLegacyMinClampAndRatioUpdate() {
        SplitPanel legacy = buildSplitPanel(Orientation.HORIZONTAL, 0.90f, 5.0f, 24.0f, 30.0f);
        SplitPanel engine = buildSplitPanel(Orientation.HORIZONTAL, 0.90f, 5.0f, 24.0f, 30.0f);
        MutableRect bounds = new MutableRect(0.0f, 0.0f, 100.0f, 40.0f);
        assertSplitPanelMatches(legacy, engine, bounds, "max-ratio clamp");

        legacy.splitRatio(0.20f);
        engine.splitRatio(0.20f);
        assertSplitPanelMatches(legacy, engine, bounds, "min-ratio clamp after ratio update");
        expect(near(engine.first().layoutBounds().width(), 24.0f)
                        && near(engine.second().layoutBounds().width(), 71.0f),
                "SplitPanel Engine opt-in should update pane sizes after ratio changes without breaking total size");
    }

    private void testDockPanelLegacyBaselineSequentialDockAndFill() {
        DockPanelFixture fixture = buildDockPanelFixture(true, false);
        DockPanel dock = fixture.panel();

        dock.measure(new dev.sixik.unigui.api.layout.LayoutContext(200.0f, 100.0f));
        dock.arrange(new MutableRect(0.0f, 0.0f, 200.0f, 100.0f));

        expect(near(dock.desiredSize().width(), 78.0f)
                        && near(dock.desiredSize().height(), 44.0f),
                "DockPanel Legacy baseline should measure sequential docked outer sizes plus padding");
        expect(sameBounds(fixture.top().layoutBounds(), new MutableRect(4.0f, 4.0f, 192.0f, 20.0f))
                        && sameBounds(fixture.left().layoutBounds(), new MutableRect(4.0f, 24.0f, 30.0f, 72.0f))
                        && sameBounds(fixture.right().layoutBounds(), new MutableRect(156.0f, 24.0f, 40.0f, 72.0f))
                        && sameBounds(fixture.bottom().layoutBounds(), new MutableRect(34.0f, 80.0f, 122.0f, 16.0f))
                        && sameBounds(fixture.center().layoutBounds(), new MutableRect(34.0f, 24.0f, 122.0f, 56.0f))
                        && sameBounds(fixture.absolute().layoutBounds(), new MutableRect(14.0f, 12.0f, 24.0f, 12.0f)),
                "DockPanel Legacy baseline should dock edges in insertion order, fill the last normal child and arrange absolute children in content bounds");
    }

    private void testDockPanelAdapterMatchesLegacySequentialDockAndAbsoluteChild() {
        assertDockPanelMatches(
                buildDockPanelFixture(true, false),
                buildDockPanelFixture(true, false),
                new MutableRect(0.0f, 0.0f, 200.0f, 100.0f),
                "sequential dock/fill with absolute child");
    }

    private void testDockPanelAdapterMatchesLegacyLastChildFillDisabled() {
        DockPanelFixture legacy = buildDockPanelFixture(false, true);
        DockPanelFixture engine = buildDockPanelFixture(false, true);
        assertDockPanelMatches(legacy, engine, new MutableRect(0.0f, 0.0f, 160.0f, 80.0f),
                "lastChildFill disabled");
        expect(near(engine.center().layoutBounds().width(), 35.0f)
                        && near(engine.center().layoutBounds().height(), 36.0f),
                "DockPanel Engine opt-in should respect lastChildFill(false) and dock the final normal child");
    }

    private void testGridBoxFrTemplateBaseline() {
        GridBoxFixture fixture = buildGridBoxFixture();
        GridBox grid = fixture.grid();

        grid.measure(new dev.sixik.unigui.api.layout.LayoutContext(123.0f, 60.0f));
        grid.arrange(new MutableRect(0.0f, 0.0f, 123.0f, 60.0f));

        float cellWidth = 113.0f / 3.0f;
        expect(near(grid.desiredSize().width(), 48.0f)
                        && near(grid.desiredSize().height(), 37.0f),
                "GridBox should measure per-track content minimums plus spacing and padding");
        expect(sameBounds(fixture.first().layoutBounds(), new MutableRect(3.0f, 3.0f, 20.0f, 10.0f))
                        && sameBounds(fixture.second().layoutBounds(), new MutableRect(3.0f + cellWidth + 2.0f, 3.0f, cellWidth, 23.5f))
                        && sameBounds(fixture.third().layoutBounds(), new MutableRect(102.0f, 8.75f, 18.0f, 12.0f))
                        && sameBounds(fixture.fourth().layoutBounds(), new MutableRect(4.0f, 32.5f, cellWidth - 4.0f, 9.0f))
                        && sameBounds(fixture.absolute().layoutBounds(), new MutableRect(12.0f, 10.0f, 11.0f, 13.0f)),
                "GridBox should split fr columns equally, stretch implicit rows by align-content, skip collapsed normal children and arrange absolute children in content bounds");
    }

    private void testGridExplicitTracks() {
        GridBox grid = new GridBox();
        grid.gridColumns(GridTrack.px(100.0f), GridTrack.fr(1.0f), GridTrack.auto());
        Box first = new Box();
        first.layout(style -> style.size(10.0f, 10.0f).flexShrink(0.0f));
        Box second = new Box();
        second.layout(style -> style.size(10.0f, 10.0f).flexShrink(0.0f));
        Box third = new Box();
        third.layout(style -> style.size(40.0f, 10.0f).flexShrink(0.0f));
        grid.addChild(first);
        grid.addChild(second);
        grid.addChild(third);
        grid.applyQueuedMutations();

        grid.measure(new dev.sixik.unigui.api.layout.LayoutContext(300.0f, 60.0f));
        grid.arrange(new MutableRect(0.0f, 0.0f, 300.0f, 60.0f));

        expect(near(grid.desiredSize().width(), 150.0f)
                        && near(grid.desiredSize().height(), 10.0f),
                "Grid should measure fixed tracks plus content minimums for fr and auto tracks");
        expect(sameBounds(first.layoutBounds(), new MutableRect(0.0f, 0.0f, 10.0f, 10.0f))
                        && sameBounds(second.layoutBounds(), new MutableRect(100.0f, 0.0f, 10.0f, 10.0f))
                        && sameBounds(third.layoutBounds(), new MutableRect(260.0f, 0.0f, 40.0f, 10.0f)),
                "Grid should resolve px tracks, split free space to fr and size auto from content");
    }

    private void testGridSpan() {
        GridBox grid = new GridBox();
        grid.columns(2);
        Box wide = new Box();
        wide.layout(style -> style.size(10.0f, 10.0f).flexShrink(0.0f).gridColumn(1, 2));
        Box next = new Box();
        next.layout(style -> style.size(10.0f, 10.0f).flexShrink(0.0f));
        grid.addChild(wide);
        grid.addChild(next);
        grid.applyQueuedMutations();

        grid.measure(new dev.sixik.unigui.api.layout.LayoutContext(200.0f, 60.0f));
        grid.arrange(new MutableRect(0.0f, 0.0f, 200.0f, 60.0f));

        expect(sameBounds(wide.layoutBounds(), new MutableRect(0.0f, 0.0f, 10.0f, 10.0f))
                        && sameBounds(next.layoutBounds(), new MutableRect(0.0f, 30.0f, 10.0f, 10.0f)),
                "Spanning item should occupy its columns while the next auto item wraps to a stretched new row");
    }

    private void testGridMinMax() {
        GridBox grid = new GridBox();
        grid.gridColumns(GridTrack.minmax(GridTrack.px(100.0f), GridTrack.fr(1.0f)), GridTrack.auto());
        Box first = new Box();
        first.layout(style -> style.size(10.0f, 10.0f).flexShrink(0.0f));
        Box second = new Box();
        second.layout(style -> style.size(50.0f, 10.0f).flexShrink(0.0f));
        grid.addChild(first);
        grid.addChild(second);
        grid.applyQueuedMutations();

        grid.measure(new dev.sixik.unigui.api.layout.LayoutContext(300.0f, 60.0f));
        grid.arrange(new MutableRect(0.0f, 0.0f, 300.0f, 60.0f));

        expect(near(grid.desiredSize().width(), 150.0f),
                "Grid should measure minmax tracks at their minimum plus auto content");
        expect(sameBounds(first.layoutBounds(), new MutableRect(0.0f, 0.0f, 10.0f, 10.0f))
                        && sameBounds(second.layoutBounds(), new MutableRect(150.0f, 0.0f, 50.0f, 10.0f)),
                "Minmax track should keep its floor and take the fr share of free space");
    }

    private void testGridExplicitPlacement() {
        GridBox grid = new GridBox();
        grid.columns(2);
        Box placed = new Box();
        placed.layout(style -> style.size(10.0f, 10.0f).flexShrink(0.0f).gridColumn(2, 1));
        Box auto = new Box();
        auto.layout(style -> style.size(10.0f, 10.0f).flexShrink(0.0f));
        grid.addChild(placed);
        grid.addChild(auto);
        grid.applyQueuedMutations();

        grid.measure(new dev.sixik.unigui.api.layout.LayoutContext(200.0f, 60.0f));
        grid.arrange(new MutableRect(0.0f, 0.0f, 200.0f, 60.0f));

        expect(sameBounds(placed.layoutBounds(), new MutableRect(100.0f, 0.0f, 10.0f, 10.0f))
                        && sameBounds(auto.layoutBounds(), new MutableRect(0.0f, 0.0f, 10.0f, 10.0f)),
                "Explicitly placed item should keep its cell while auto items fill from the start");
    }

    private void testGridColumnFlow() {
        GridBox grid = new GridBox();
        grid.gridRows(GridTrack.px(30.0f), GridTrack.px(30.0f));
        grid.layout(style -> style.gridAutoFlow(GridAutoFlow.COLUMN));
        for (int index = 0; index < 3; index++) {
            Box child = new Box();
            child.layout(style -> style.size(10.0f, 10.0f).flexShrink(0.0f));
            grid.addChild(child);
        }
        grid.applyQueuedMutations();

        grid.measure(new dev.sixik.unigui.api.layout.LayoutContext(200.0f, 60.0f));
        grid.arrange(new MutableRect(0.0f, 0.0f, 200.0f, 60.0f));

        expect(sameBounds(grid.children().get(0).layoutBounds(), new MutableRect(0.0f, 0.0f, 10.0f, 10.0f))
                        && sameBounds(grid.children().get(1).layoutBounds(), new MutableRect(0.0f, 30.0f, 10.0f, 10.0f))
                        && sameBounds(grid.children().get(2).layoutBounds(), new MutableRect(10.0f, 0.0f, 10.0f, 10.0f)),
                "Column flow should fill rows first inside implicit auto columns");
    }

    private void testGridSparseLeavesHoles() {
        GridBoxFixtureSparse fixture = buildSparseGrid(GridAutoFlow.ROW);
        expect(sameBounds(fixture.items().get(0).layoutBounds(), new MutableRect(0.0f, 0.0f, 10.0f, 10.0f))
                        && sameBounds(fixture.locked().layoutBounds(), new MutableRect(0.0f, 20.0f, 10.0f, 10.0f))
                        && sameBounds(fixture.items().get(1).layoutBounds(), new MutableRect(0.0f, 30.0f, 10.0f, 10.0f)),
                "Sparse flow should lock the cursor past definite rows and leave holes behind");
    }

    private void testGridDenseBackfillsHoles() {
        GridBoxFixtureSparse fixture = buildSparseGrid(GridAutoFlow.ROW_DENSE);
        expect(sameBounds(fixture.items().get(0).layoutBounds(), new MutableRect(0.0f, 0.0f, 10.0f, 10.0f))
                        && sameBounds(fixture.locked().layoutBounds(), new MutableRect(0.0f, 20.0f, 10.0f, 10.0f))
                        && sameBounds(fixture.items().get(1).layoutBounds(), new MutableRect(10.0f, 0.0f, 10.0f, 10.0f)),
                "Dense flow should backfill holes left behind the cursor");
    }

    private void testGridJustifyCenter() {
        GridBox grid = buildFixedTrackGrid(Justify.CENTER, AlignContent.START);
        expect(sameBounds(grid.children().get(0).layoutBounds(), new MutableRect(50.0f, 0.0f, 10.0f, 10.0f))
                        && sameBounds(grid.children().get(1).layoutBounds(), new MutableRect(150.0f, 0.0f, 10.0f, 10.0f)),
                "Grid justify-center should center fixed tracks inside free content space");
    }

    private void testGridJustifySpaceBetween() {
        GridBox grid = buildFixedTrackGrid(Justify.SPACE_BETWEEN, AlignContent.START);
        expect(sameBounds(grid.children().get(0).layoutBounds(), new MutableRect(0.0f, 0.0f, 10.0f, 10.0f))
                        && sameBounds(grid.children().get(1).layoutBounds(), new MutableRect(200.0f, 0.0f, 10.0f, 10.0f)),
                "Grid justify space-between should push fixed tracks to content edges");
    }

    private void testGridAlignEnd() {
        GridBox grid = buildFixedTrackGrid(Justify.START, AlignContent.END);
        expect(sameBounds(grid.children().get(0).layoutBounds(), new MutableRect(0.0f, 80.0f, 10.0f, 10.0f))
                        && sameBounds(grid.children().get(1).layoutBounds(), new MutableRect(100.0f, 80.0f, 10.0f, 10.0f)),
                "Grid align-content end should pack fixed rows at the content bottom");
    }

    private void testGridAlignStretch() {
        GridBox grid = new GridBox();
        grid.gridColumns(GridTrack.auto(), GridTrack.auto());
        grid.layout(style -> style.alignContent(AlignContent.STRETCH));
        for (int index = 0; index < 4; index++) {
            Box child = new Box();
            child.layout(style -> style.size(10.0f, 10.0f).flexShrink(0.0f));
            grid.addChild(child);
        }
        grid.applyQueuedMutations();

        grid.measure(new dev.sixik.unigui.api.layout.LayoutContext(20.0f, 100.0f));
        grid.arrange(new MutableRect(0.0f, 0.0f, 20.0f, 100.0f));

        expect(sameBounds(grid.children().get(0).layoutBounds(), new MutableRect(0.0f, 0.0f, 10.0f, 10.0f))
                        && sameBounds(grid.children().get(2).layoutBounds(), new MutableRect(0.0f, 50.0f, 10.0f, 10.0f)),
                "Grid align-content stretch should grow auto rows to fill content height");
    }

    private GridBox buildFixedTrackGrid(Justify justify, AlignContent alignContent) {
        GridBox grid = new GridBox();
        grid.gridColumns(GridTrack.px(100.0f), GridTrack.px(100.0f));
        grid.gridRows(GridTrack.px(20.0f));
        grid.layout(style -> style.justifyContent(justify).alignContent(alignContent));
        for (int index = 0; index < 2; index++) {
            Box child = new Box();
            child.layout(style -> style.size(10.0f, 10.0f).flexShrink(0.0f));
            grid.addChild(child);
        }
        grid.applyQueuedMutations();

        grid.measure(new dev.sixik.unigui.api.layout.LayoutContext(300.0f, 100.0f));
        grid.arrange(new MutableRect(0.0f, 0.0f, 300.0f, 100.0f));
        return grid;
    }

    private void testZIndexHitOrder() {
        Box host = new Box();
        host.layout(style -> style.width(100.0f).height(100.0f));
        Box bottom = new Box();
        bottom.layout(style -> style
                .position(PositionType.ABSOLUTE)
                .left(0.0f)
                .top(0.0f)
                .width(50.0f)
                .height(50.0f)
                .zIndex(5));
        Box top = new Box();
        top.layout(style -> style
                .position(PositionType.ABSOLUTE)
                .left(0.0f)
                .top(0.0f)
                .width(50.0f)
                .height(50.0f));
        host.addChild(bottom);
        host.addChild(top);
        host.applyQueuedMutations();

        host.measure(new LayoutContext(100.0f, 100.0f));
        host.arrange(new MutableRect(0.0f, 0.0f, 100.0f, 100.0f));
        Widget hit = new dev.sixik.unigui.impl.input.TransformHitTester()
                .hitTest(host, 10.0f, 10.0f).orElseThrow().widget();
        expect(hit == bottom,
                "Higher z-index should win hit-test regardless of tree order");

        bottom.layout(style -> style.zIndex(0));
        host.arrange(new MutableRect(0.0f, 0.0f, 100.0f, 100.0f));
        Widget fallback = new dev.sixik.unigui.impl.input.TransformHitTester()
                .hitTest(host, 10.0f, 10.0f).orElseThrow().widget();
        expect(fallback == top,
                "Without z-index the later sibling should win hit-test");
    }

    private GridBoxFixtureSparse buildSparseGrid(GridAutoFlow flow) {
        GridBox grid = new GridBox();
        grid.columns(3);
        grid.gridRows(GridTrack.px(10.0f), GridTrack.px(10.0f), GridTrack.px(10.0f), GridTrack.px(10.0f));
        grid.layout(style -> style.gridAutoFlow(flow));
        Box first = new Box();
        first.layout(style -> style.size(10.0f, 10.0f).flexShrink(0.0f));
        Box locked = new Box();
        locked.layout(style -> style.size(10.0f, 10.0f).flexShrink(0.0f).gridRow(3, 1));
        Box second = new Box();
        second.layout(style -> style.size(10.0f, 10.0f).flexShrink(0.0f));
        grid.addChild(first);
        grid.addChild(locked);
        grid.addChild(second);
        grid.applyQueuedMutations();

        grid.measure(new dev.sixik.unigui.api.layout.LayoutContext(300.0f, 300.0f));
        grid.arrange(new MutableRect(0.0f, 0.0f, 300.0f, 300.0f));
        return new GridBoxFixtureSparse(java.util.List.of(first, second), locked);
    }

    private void testGridSparseRowKeepsTemplateColumns() {
        GridBox grid = new GridBox();
        grid.columns(4);
        for (int index = 0; index < 2; index++) {
            Box child = new Box();
            child.layout(style -> style.size(10.0f, 10.0f).flexShrink(0.0f));
            grid.addChild(child);
        }
        grid.applyQueuedMutations();

        grid.measure(new dev.sixik.unigui.api.layout.LayoutContext(400.0f, 60.0f));
        grid.arrange(new MutableRect(0.0f, 0.0f, 400.0f, 60.0f));

        // 2 ребёнка при columns(4): каждый в своей 100px fr-колонке,
        // а не делят ширину пополам по занятым ячейкам.
        expect(sameBounds(grid.children().get(0).layoutBounds(), new MutableRect(0.0f, 0.0f, 10.0f, 10.0f))
                        && sameBounds(grid.children().get(1).layoutBounds(), new MutableRect(100.0f, 0.0f, 10.0f, 10.0f)),
                "Sparse grid row should keep template column widths instead of stretching over occupied cells");
    }

    private void testGridBoxAdapterMatchesLegacyEqualCellsAndCollapsedChildren() {
        assertGridBoxMatches(
                buildGridBoxFixture(),
                buildGridBoxFixture(),
                new MutableRect(0.0f, 0.0f, 123.0f, 60.0f),
                "equal-cell grid with collapsed and absolute children");
    }

    private void testOverlayLayerLegacyBaselineIgnoresOverlayDesiredSize() {
        Box content = new Box();
        content.layout(style -> style.size(80.0f, 30.0f));
        Box overlay = new Box();
        overlay.layout(style -> style
                .position(PositionType.ABSOLUTE)
                .width(200.0f)
                .height(120.0f)
                .left(10.0f)
                .top(12.0f));
        OverlayLayer layer = new OverlayLayer(content);
        layer.addOverlay(overlay);
        layer.applyQueuedMutations();

        layer.measure(new dev.sixik.unigui.api.layout.LayoutContext(300.0f, 200.0f));
        layer.arrange(new MutableRect(0.0f, 0.0f, 300.0f, 200.0f));

        expect(near(layer.desiredSize().width(), 80.0f)
                        && near(layer.desiredSize().height(), 30.0f),
                "OverlayLayer Legacy baseline should ignore overlay desired size");
        expect(near(content.layoutBounds().x(), 0.0f)
                        && near(content.layoutBounds().y(), 0.0f)
                        && near(content.layoutBounds().width(), 80.0f)
                        && near(content.layoutBounds().height(), 30.0f),
                "OverlayLayer Legacy baseline should arrange fixed-size content through StackPanel slot rules");
        expect(near(overlay.layoutBounds().x(), 10.0f)
                        && near(overlay.layoutBounds().y(), 12.0f)
                        && near(overlay.layoutBounds().width(), 200.0f)
                        && near(overlay.layoutBounds().height(), 120.0f),
                "OverlayLayer Legacy baseline should arrange absolute overlays in host coordinates");
    }

    private void testMinecraftZLayerPreservesAbsoluteContentBounds() {
        Box dialog = new Box();
        dialog.layout(style -> style
                .position(PositionType.ABSOLUTE)
                .left(30.0f)
                .top(20.0f)
                .size(140.0f, 90.0f));
        Button navigation = new Button(">");
        navigation.layout(style -> style
                .position(PositionType.ABSOLUTE)
                .left(6.0f)
                .top(8.0f)
                .size(20.0f, 16.0f));
        dialog.addChild(navigation);
        MinecraftZLayer zLayer = new MinecraftZLayer(dialog, 300.0f);

        zLayer.measure(new LayoutContext(320.0f, 180.0f));
        zLayer.arrangeInHost(new MutableRect(0.0f, 0.0f, 320.0f, 180.0f));

        expect(sameBounds(dialog.layoutBounds(), new MutableRect(30.0f, 20.0f, 140.0f, 90.0f)),
                "MinecraftZLayer should preserve absolute overlay position and size");
        Widget hit = new dev.sixik.unigui.impl.input.TransformHitTester()
                .hitTest(zLayer, 37.0f, 29.0f).orElseThrow().widget();
        expect(hit == navigation,
                "MinecraftZLayer should keep nested navigation buttons in hit-test");
        expect(new dev.sixik.unigui.impl.input.TransformHitTester()
                        .hitTest(zLayer, 250.0f, 140.0f).isEmpty(),
                "MinecraftZLayer should be hit-test transparent outside its children");
    }

    private void testOverlayLayerRuntimeOrderKeepsContentBelowOverlays() {
        OverlayLayer layer = new OverlayLayer();
        Box firstOverlay = new Box();
        firstOverlay.layout(style -> style
                .position(PositionType.ABSOLUTE)
                .left(0.0f)
                .top(0.0f)
                .width(80.0f)
                .height(60.0f));
        Box secondOverlay = new Box();
        secondOverlay.layout(style -> style
                .position(PositionType.ABSOLUTE)
                .left(0.0f)
                .top(0.0f)
                .width(80.0f)
                .height(60.0f));
        Box content = new Box();
        content.layout(style -> style.size(120.0f, 80.0f));

        layer.addOverlay(firstOverlay);
        layer.addOverlay(secondOverlay);
        layer.content(content);
        layer.applyQueuedMutations();

        expect(layer.children().size() == 3
                        && layer.children().get(0) == content
                        && layer.children().get(1) == firstOverlay
                        && layer.children().get(2) == secondOverlay,
                "OverlayLayer runtime policy should keep normal content below overlays even when content is assigned last");

        layer.measure(new dev.sixik.unigui.api.layout.LayoutContext(120.0f, 80.0f));
        layer.arrange(new MutableRect(0.0f, 0.0f, 120.0f, 80.0f));
        java.util.Optional<dev.sixik.unigui.api.input.HitTestResult> hit =
                new dev.sixik.unigui.impl.input.TransformHitTester().hitTest(layer, 10.0f, 10.0f);
        expect(hit.isPresent() && hit.get().widget() == secondOverlay,
                "OverlayLayer runtime policy should hit-test topmost overlay before content");
    }

    private void testOverlayLayerCloseOnOutsideClickContract() {
        dev.sixik.unigui.impl.core.DefaultUIContext context = new dev.sixik.unigui.impl.core.DefaultUIContext();
        Button anchor = new Button("Anchor");
        anchor.layout(style -> style.size(60.0f, 20.0f).flexGrow(0).flexShrink(0.0f));
        Button popupContent = new Button("Popup action");
        popupContent.layout(style -> style.size(80.0f, 20.0f).flexGrow(0).flexShrink(0.0f));
        Box outside = new Box();
        outside.layout(style -> style.size(120.0f, 32.0f).flexGrow(0).flexShrink(0.0f));
        VBox content = new VBox();
        content.addChild(anchor);
        content.addChild(outside);
        Popup popup = new Popup(anchor, popupContent).open();
        OverlayLayer layer = new OverlayLayer(content).addOverlay(popup);
        layer.setUiContextInternal(context);
        layer.applyQueuedMutations();
        content.applyQueuedMutations();
        layer.measure(new dev.sixik.unigui.api.layout.LayoutContext(160.0f, 100.0f));
        layer.arrange(new MutableRect(0.0f, 0.0f, 160.0f, 100.0f));

        context.routedEvents().dispatch(new dev.sixik.unigui.api.event.PointerPressedEvent(
                anchor,
                anchor.layoutBounds().x() + 2.0f,
                anchor.layoutBounds().y() + 2.0f,
                2.0f,
                2.0f,
                0,
                dev.sixik.unigui.api.input.PointerButton.PRIMARY));
        expect(popup.opened(), "OverlayLayer should keep Popup open when the anchor is pressed");

        context.routedEvents().dispatch(new dev.sixik.unigui.api.event.PointerPressedEvent(
                outside,
                outside.layoutBounds().x() + 2.0f,
                outside.layoutBounds().y() + 2.0f,
                2.0f,
                2.0f,
                0,
                dev.sixik.unigui.api.input.PointerButton.PRIMARY));
        expect(!popup.opened(), "OverlayLayer should close Popup on outside primary click");
    }

    private void testPopupLegacyBaselineAnchorsAndFlipsInsideHost() {
        Button anchor = new Button("Anchor");
        anchor.layout(style -> style.size(40.0f, 20.0f));
        Box content = new Box();
        content.layout(style -> style.size(70.0f, 24.0f));
        Popup popup = new Popup(anchor, content)
                .padding(EdgeInsets.all(0.0f))
                .offset(0.0f, 4.0f)
                .open();

        anchor.measure(new dev.sixik.unigui.api.layout.LayoutContext(100.0f, 80.0f));
        anchor.arrange(new MutableRect(70.0f, 58.0f, 40.0f, 20.0f));
        popup.measure(new dev.sixik.unigui.api.layout.LayoutContext(100.0f, 80.0f));
        popup.arrangeInHost(new MutableRect(0.0f, 0.0f, 100.0f, 80.0f));

        expect(near(popup.desiredSize().width(), 70.0f)
                        && near(popup.desiredSize().height(), 24.0f),
                "Popup Legacy baseline should size to content plus padding");
        expect(near(popup.layoutBounds().x(), 30.0f)
                        && near(popup.layoutBounds().y(), 30.0f)
                        && near(popup.layoutBounds().width(), 70.0f)
                        && near(popup.layoutBounds().height(), 24.0f),
                "Popup Legacy baseline should flip near host edges and constrain to host");
    }

    private void testPopupOverlayAdapterMatchesLegacyPlacement() {
        PopupFixture legacy = buildEdgePopupFixture();
        PopupFixture engine = buildEdgePopupFixture();
        arrangePopupFixture(legacy);
        try {
            arrangePopupFixture(engine);
        } finally {
        }

        assertSameBounds(legacy.popup(), engine.popup(), "Popup Engine resolver opt-in");
        assertSameBounds(legacy.content(), engine.content(), "Popup Engine resolver opt-in content");
    }

    private void testComboBoxOverlayLegacyBaselineDoesNotExpandNormalLayout() {
        OverlayLayer layer = new OverlayLayer();
        VBox page = new VBox();
        ComboBox combo = new ComboBox()
                .items(java.util.List.of("One", "Two", "Three"))
                .silentSelectedIndex(0)
                .useOverlay(layer);
        combo.layout(style -> style.size(100.0f, LayoutConstraints.AUTO).flexGrow(0).flexShrink(0.0f));
        Box after = new Box();
        after.layout(style -> style.size(80.0f, 12.0f).flexGrow(0).flexShrink(0.0f));
        page.addChild(combo);
        page.addChild(after);
        layer.content(page);
        layer.applyQueuedMutations();
        page.applyQueuedMutations();

        layer.measure(new dev.sixik.unigui.api.layout.LayoutContext(160.0f, 140.0f));
        layer.arrange(new MutableRect(0.0f, 0.0f, 160.0f, 140.0f));
        float closedHeight = combo.desiredSize().height();
        float afterClosedY = after.layoutBounds().y();

        combo.open();
        layer.applyQueuedMutations();
        page.applyQueuedMutations();
        layer.measure(new dev.sixik.unigui.api.layout.LayoutContext(160.0f, 140.0f));
        layer.arrange(new MutableRect(0.0f, 0.0f, 160.0f, 140.0f));

        expect(near(combo.desiredSize().height(), closedHeight)
                        && near(after.layoutBounds().y(), afterClosedY),
                "ComboBox overlay Legacy baseline should not expand normal layout when opened");
        expect(combo.dropDownPopup().opened()
                        && combo.dropDownPopup().layoutBounds().height() > 0.0f,
                "ComboBox overlay Legacy baseline should open a positioned popup in the overlay layer");
    }

    private void testDropDownBoxOverlayLegacyBaselineUsesContentHost() {
        OverlayLayer layer = new OverlayLayer();
        VBox page = new VBox();
        DropDownBox dropDown = new DropDownBox();
        dropDown.headerText("Menu")
                .content(new Label("Content"))
                .useOverlay(layer);
        dropDown.layout(style -> style.size(90.0f, LayoutConstraints.AUTO).flexGrow(0).flexShrink(0.0f));
        Box after = new Box();
        after.layout(style -> style.size(80.0f, 12.0f).flexGrow(0).flexShrink(0.0f));
        page.addChild(dropDown);
        page.addChild(after);
        layer.content(page);
        layer.applyQueuedMutations();
        page.applyQueuedMutations();

        layer.measure(new dev.sixik.unigui.api.layout.LayoutContext(160.0f, 140.0f));
        layer.arrange(new MutableRect(0.0f, 0.0f, 160.0f, 140.0f));
        float closedHeight = dropDown.desiredSize().height();
        float afterClosedY = after.layoutBounds().y();

        dropDown.open();
        layer.applyQueuedMutations();
        page.applyQueuedMutations();
        layer.measure(new dev.sixik.unigui.api.layout.LayoutContext(160.0f, 140.0f));
        layer.arrange(new MutableRect(0.0f, 0.0f, 160.0f, 140.0f));

        expect(dropDown.dropDownMode() == ComboBox.DropDownMode.OVERLAY
                        && near(dropDown.desiredSize().height(), closedHeight)
                        && near(after.layoutBounds().y(), afterClosedY),
                "DropDownBox Legacy baseline should keep overlay content layout-independent");
        expect(dropDown.dropDownPopup().opened()
                        && dropDown.dropDownPopup().layoutBounds().height() > 0.0f,
                "DropDownBox Legacy baseline should open arbitrary content through OverlayLayer");
    }

    private void testComboBoxOverlayEngineInsideScrollParentUsesRootOverlayResolver() {
        OverlayLayer root = new OverlayLayer();
        VBox page = new VBox();
        VBox scrollContent = new VBox();
        ComboBox combo = new ComboBox()
                .items(java.util.List.of("Root portal", "Scroll clipped", "Still visible", "Resolver"))
                .silentSelectedIndex(0)
                .useOverlay();
        combo.layout(style -> style.size(110.0f, LayoutConstraints.AUTO).flexGrow(0).flexShrink(0.0f));
        Box filler = new Box();
        filler.layout(style -> style.size(80.0f, 48.0f).flexGrow(0).flexShrink(0.0f));
        scrollContent.addChild(combo);
        scrollContent.addChild(filler);

        ScrollView scroll = new ScrollView(scrollContent);
        scroll.layout(style -> style.size(126.0f, 38.0f).flexGrow(0).flexShrink(0.0f));
        Box after = new Box();
        after.layout(style -> style.size(80.0f, 12.0f).flexGrow(0).flexShrink(0.0f));
        page.addChild(scroll);
        page.addChild(after);
        root.content(page);
        root.applyQueuedMutations();
        page.applyQueuedMutations();
        scrollContent.applyQueuedMutations();
        root.measure(new dev.sixik.unigui.api.layout.LayoutContext(160.0f, 90.0f));
        root.arrange(new MutableRect(0.0f, 0.0f, 160.0f, 90.0f));
        float afterClosedY = after.layoutBounds().y();
        float scrollBottom = scroll.layoutBounds().y() + scroll.layoutBounds().height();

        try {
            combo.open();
            root.applyQueuedMutations();
            page.applyQueuedMutations();
            scrollContent.applyQueuedMutations();
            root.measure(new dev.sixik.unigui.api.layout.LayoutContext(160.0f, 90.0f));
            root.arrange(new MutableRect(0.0f, 0.0f, 160.0f, 90.0f));
        } finally {
        }

        expect(combo.attachedOverlayLayer() == root
                        && combo.dropDownPopup().opened()
                        && combo.dropDownPopup().parent() == root,
                "ComboBox Engine overlay should portal dropdown popup to the root OverlayLayer from inside ScrollView");
        expect(near(after.layoutBounds().y(), afterClosedY),
                "ComboBox Engine overlay should not move normal layout when opened inside ScrollView");
        expect(combo.dropDownPopup().layoutBounds().y() + combo.dropDownPopup().layoutBounds().height() > scrollBottom,
                "ComboBox Engine overlay popup should be able to extend beyond the ScrollView viewport bounds");
    }

    private void testComboBoxOverlayEngineRenderPathEscapesScrollViewClip() {
        OverlayLayer root = new OverlayLayer();
        VBox page = new VBox();
        VBox scrollContent = new VBox();
        ComboBox combo = new ComboBox()
                .items(java.util.List.of("Root portal", "Escapes clip", "Render path"))
                .silentSelectedIndex(0)
                .useOverlay();
        combo.layout(style -> style.size(110.0f, LayoutConstraints.AUTO).flexGrow(0).flexShrink(0.0f));
        Box filler = new Box();
        filler.layout(style -> style.size(80.0f, 48.0f).flexGrow(0).flexShrink(0.0f));
        scrollContent.addChild(combo);
        scrollContent.addChild(filler);

        ScrollView scroll = new ScrollView(scrollContent);
        scroll.layout(style -> style.size(126.0f, 38.0f).flexGrow(0).flexShrink(0.0f));
        page.addChild(scroll);
        root.content(page);
        root.applyQueuedMutations();
        page.applyQueuedMutations();
        scrollContent.applyQueuedMutations();

        try {
            combo.open();
            root.applyQueuedMutations();
            page.applyQueuedMutations();
            scrollContent.applyQueuedMutations();
            root.measure(new dev.sixik.unigui.api.layout.LayoutContext(160.0f, 90.0f));
            root.arrange(new MutableRect(0.0f, 0.0f, 160.0f, 90.0f));
        } finally {
        }

        dev.sixik.unigui.api.render.DrawList drawList = new dev.sixik.unigui.api.render.DrawList();
        root.render(new dev.sixik.unigui.impl.render.DefaultRenderContext(drawList));

        boolean sawScrollClip = false;
        boolean popupRenderedOutsideClip = false;
        int activeScrollClips = 0;
        java.util.ArrayDeque<Boolean> clipStack = new java.util.ArrayDeque<>();
        RectView popupBounds = combo.dropDownPopup().layoutBounds();
        RectView scrollBounds = scroll.layoutBounds();
        for (dev.sixik.unigui.api.render.DrawCommand command : drawList.commands()) {
            if (command.type() == dev.sixik.unigui.api.render.DrawCommandType.PUSH_CLIP) {
                boolean scrollClip = near(command.bounds().x(), scrollBounds.x())
                        && near(command.bounds().y(), scrollBounds.y())
                        && command.bounds().width() <= scrollBounds.width()
                        && command.bounds().height() <= scrollBounds.height();
                if (scrollClip) {
                    sawScrollClip = true;
                    activeScrollClips++;
                }
                clipStack.push(scrollClip);
            } else if (command.type() == dev.sixik.unigui.api.render.DrawCommandType.POP_CLIP) {
                if (!clipStack.isEmpty() && clipStack.pop()) {
                    activeScrollClips = Math.max(0, activeScrollClips - 1);
                }
            } else if (command.type() == dev.sixik.unigui.api.render.DrawCommandType.ROUNDED_RECT
                    && sameBounds(command.bounds(), popupBounds)) {
                popupRenderedOutsideClip = activeScrollClips == 0;
            }
        }

        expect(sawScrollClip, "ScrollView render path should push a viewport clip for clipped content");
        expect(popupRenderedOutsideClip,
                "ComboBox Engine overlay popup should render after the ScrollView clip has been popped");
    }

    private void testComboBoxOverlayEngineNestedInScrollEngineContentUsesRootPortal() {
        OverlayLayer root = new OverlayLayer();
        VBox page = new VBox();
        VBox scrollContent = new VBox();
        VBox nested = new VBox();
        Box topSpacer = new Box();
        topSpacer.layout(style -> style.size(80.0f, 14.0f).flexGrow(0).flexShrink(0.0f));
        ComboBox combo = new ComboBox()
                .items(java.util.List.of("Nested portal", "Scroll Engine", "Overlay Engine", "Still above clip"))
                .silentSelectedIndex(0)
                .useOverlay();
        combo.layout(style -> style.size(112.0f, LayoutConstraints.AUTO).flexGrow(0).flexShrink(0.0f));
        Box bottomFiller = new Box();
        bottomFiller.layout(style -> style.size(84.0f, 58.0f).flexGrow(0).flexShrink(0.0f));
        nested.addChild(topSpacer);
        nested.addChild(combo);
        nested.addChild(bottomFiller);
        scrollContent.addChild(nested);

        ScrollView scroll = new ScrollView(scrollContent);
        scroll.layout(style -> style.size(126.0f, 44.0f).flexGrow(0).flexShrink(0.0f));
        Box after = new Box();
        after.layout(style -> style.size(80.0f, 12.0f).flexGrow(0).flexShrink(0.0f));
        page.addChild(scroll);
        page.addChild(after);
        root.content(page);
        root.applyQueuedMutations();
        page.applyQueuedMutations();
        scrollContent.applyQueuedMutations();
        nested.applyQueuedMutations();

        try {
            root.measure(new dev.sixik.unigui.api.layout.LayoutContext(160.0f, 92.0f));
            root.arrange(new MutableRect(0.0f, 0.0f, 160.0f, 92.0f));
            float afterClosedY = after.layoutBounds().y();
            float maxScrollY = scroll.maxScrollY();
            float scrollBottom = scroll.layoutBounds().y() + scroll.layoutBounds().height();

            combo.open();
            root.applyQueuedMutations();
            page.applyQueuedMutations();
            scrollContent.applyQueuedMutations();
            nested.applyQueuedMutations();
            root.measure(new dev.sixik.unigui.api.layout.LayoutContext(160.0f, 92.0f));
            root.arrange(new MutableRect(0.0f, 0.0f, 160.0f, 92.0f));

            expect(combo.attachedOverlayLayer() == root
                            && combo.dropDownPopup().opened()
                            && combo.dropDownPopup().parent() == root,
                    "Nested ComboBox under ScrollView Engine should portal overlay popup to root OverlayLayer");
            expect(near(after.layoutBounds().y(), afterClosedY)
                            && near(scroll.maxScrollY(), maxScrollY)
                            && scroll.maxScrollY() > 0.0f,
                    "Nested ComboBox overlay should not mutate ScrollView Engine normal flow or overflow extent");
            expect(combo.dropDownPopup().layoutBounds().y() + combo.dropDownPopup().layoutBounds().height() > scrollBottom,
                    "Nested ComboBox overlay popup should extend beyond the ScrollView Engine viewport");

            dev.sixik.unigui.api.render.DrawList drawList = new dev.sixik.unigui.api.render.DrawList();
            root.render(new dev.sixik.unigui.impl.render.DefaultRenderContext(drawList));
            expect(popupRendersOutsideScrollClip(drawList, scroll.layoutBounds(), combo.dropDownPopup().layoutBounds()),
                    "Nested ComboBox overlay popup should render outside ScrollView Engine clip");
        } finally {
        }
    }

    private void testDropDownBoxOverlayAdapterUsesContentHost() {
        OverlayLayer layer = new OverlayLayer();
        VBox page = new VBox();
        DropDownBox dropDown = new DropDownBox();
        dropDown.headerText("Menu")
                .content(new Label("Overlay content"))
                .useOverlay(layer);
        dropDown.layout(style -> style.size(90.0f, LayoutConstraints.AUTO).flexGrow(0).flexShrink(0.0f));
        Box after = new Box();
        after.layout(style -> style.size(80.0f, 12.0f).flexGrow(0).flexShrink(0.0f));
        page.addChild(dropDown);
        page.addChild(after);
        layer.content(page);
        layer.applyQueuedMutations();
        page.applyQueuedMutations();

        layer.measure(new dev.sixik.unigui.api.layout.LayoutContext(160.0f, 140.0f));
        layer.arrange(new MutableRect(0.0f, 0.0f, 160.0f, 140.0f));
        float afterClosedY = after.layoutBounds().y();

        try {
            dropDown.open();
            layer.applyQueuedMutations();
            page.applyQueuedMutations();
            layer.measure(new dev.sixik.unigui.api.layout.LayoutContext(160.0f, 140.0f));
            layer.arrange(new MutableRect(0.0f, 0.0f, 160.0f, 140.0f));
        } finally {
        }

        expect(dropDown.attachedOverlayLayer() == layer
                        && dropDown.dropDownPopup().opened()
                        && near(after.layoutBounds().y(), afterClosedY),
                "DropDownBox Engine overlay opt-in should preserve overlay content behavior");
    }

    private void testScrollViewLegacyBaselineOverflowScrollbarsAndClamp() {
        ScrollViewFixture fixture = buildScrollViewFixture();
        ScrollView scroll = fixture.scroll();
        dev.sixik.unigui.api.widget.Widget content = fixture.content();

        scroll.measure(new dev.sixik.unigui.api.layout.LayoutContext(100.0f, 40.0f));
        scroll.arrange(new MutableRect(0.0f, 0.0f, 100.0f, 40.0f));

        expect(near(scroll.desiredSize().width(), 100.0f)
                        && near(scroll.desiredSize().height(), 40.0f)
                        && scroll.maxScrollY() > 0.0f
                        && scroll.children().contains(scroll.verticalScrollBar()),
                "ScrollView Legacy baseline should expose vertical overflow and scrollbar inside fixed viewport");
        float maxScrollY = scroll.maxScrollY();
        scroll.scrollTo(0.0f, 10_000.0f);
        scroll.arrange(new MutableRect(0.0f, 0.0f, 100.0f, 40.0f));

        expect(near(scroll.scrollY(), maxScrollY)
                        && near(content.layoutBounds().y(), -maxScrollY)
                        && content.layoutBounds().height() > scroll.layoutBounds().height(),
                "ScrollView Legacy baseline should clamp scrollY and offset arranged content upward");
    }

    private void testScrollViewLegacyBaselineRenderClip() {
        ScrollViewFixture fixture = buildScrollViewFixture();
        ScrollView scroll = fixture.scroll();
        scroll.measure(new dev.sixik.unigui.api.layout.LayoutContext(100.0f, 40.0f));
        scroll.arrange(new MutableRect(0.0f, 0.0f, 100.0f, 40.0f));

        dev.sixik.unigui.api.render.DrawList drawList = new dev.sixik.unigui.api.render.DrawList();
        scroll.render(new dev.sixik.unigui.impl.render.DefaultRenderContext(drawList));

        int pushClipCount = 0;
        int popClipCount = 0;
        for (dev.sixik.unigui.api.render.DrawCommand command : drawList.commands()) {
            if (command.type() == dev.sixik.unigui.api.render.DrawCommandType.PUSH_CLIP) {
                pushClipCount++;
            } else if (command.type() == dev.sixik.unigui.api.render.DrawCommandType.POP_CLIP) {
                popClipCount++;
            }
        }

        expect(pushClipCount == 1 && popClipCount == 1,
                "ScrollView Legacy baseline should wrap content render in exactly one viewport clip");
    }

    private void testScrollViewAdapterMatchesLegacyOverflowAndClamp() {
        ScrollViewFixture legacy = buildScrollViewFixture();
        ScrollViewFixture engine = buildScrollViewFixture();
        assertScrollViewEngineMatchesLegacy(legacy, engine, 100.0f, 40.0f,
                true, false, "vertical overflow");
    }

    private void testScrollViewAdapterMatchesLegacyHorizontalOverflowAndClamp() {
        ScrollViewFixture legacy = buildHorizontalScrollViewFixture();
        ScrollViewFixture engine = buildHorizontalScrollViewFixture();
        assertScrollViewEngineMatchesLegacy(legacy, engine, 90.0f, 44.0f,
                false, true, "horizontal overflow");
    }

    private void testScrollViewAdapterMatchesLegacyBothAxisOverflowAndClamp() {
        ScrollViewFixture legacy = buildBothAxisScrollViewFixture();
        ScrollViewFixture engine = buildBothAxisScrollViewFixture();
        assertScrollViewEngineMatchesLegacy(legacy, engine, 100.0f, 42.0f,
                true, true, "both-axis overflow");
    }

    private void testScrollViewEngineScrollbarReservationPolicyMatchesLegacy() {
        ScrollViewFixture legacy = buildScrollViewFixture();
        ScrollViewFixture engine = buildScrollViewFixture();
        legacy.scroll().overlayScrollBars(false);
        engine.scroll().overlayScrollBars(false);
        legacy.scroll().measure(new dev.sixik.unigui.api.layout.LayoutContext(100.0f, 40.0f));
        legacy.scroll().arrange(new MutableRect(0.0f, 0.0f, 100.0f, 40.0f));
        try {
            engine.scroll().measure(new dev.sixik.unigui.api.layout.LayoutContext(100.0f, 40.0f));
            engine.scroll().arrange(new MutableRect(0.0f, 0.0f, 100.0f, 40.0f));
        } finally {
        }

        assertVerticalScrollBarReservesLayoutSlot(legacy.scroll(), legacy.content(), "Legacy baseline");
        assertVerticalScrollBarReservesLayoutSlot(engine.scroll(), engine.content(), "Engine opt-in");
        expect(near(legacy.scroll().verticalScrollBar().layoutBounds().x(), engine.scroll().verticalScrollBar().layoutBounds().x())
                        && near(legacy.content().layoutBounds().width(), engine.content().layoutBounds().width())
                        && near(legacy.scroll().maxScrollY(), engine.scroll().maxScrollY()),
                "ScrollView Engine scrollbar reservation policy should match Legacy baseline");
    }

    private void testScrollViewAdapterMatchesLegacyOverflowModes() {
        assertScrollOverflowMode(Overflow.VISIBLE, Overflow.VISIBLE, false, false, false,
                "visible overflow should not scroll or clip");
        assertScrollOverflowMode(Overflow.HIDDEN, Overflow.HIDDEN, false, false, true,
                "hidden overflow should clip without scrollbars");
        assertScrollOverflowMode(Overflow.AUTO, Overflow.AUTO, true, true, true,
                "auto overflow should show needed scrollbars");
        assertScrollOverflowMode(Overflow.SCROLL, Overflow.SCROLL, true, true, true,
                "scroll overflow should reserve scrollbars even without overflow");
        assertScrollOverflowMode(Overflow.VISIBLE, Overflow.HIDDEN, true, false, true,
                "visible horizontal with hidden vertical should compute to auto and scroll");
        assertScrollOverflowMode(Overflow.HIDDEN, Overflow.VISIBLE, false, true, true,
                "hidden horizontal with visible vertical should compute to auto and scroll");
    }

    private void testOverlayLayoutResolverPlacesPortalLikePopup() {
        OverlayLayoutResolver resolver = new OverlayLayoutResolver();
        OverlayLayoutResolver.Host host = new OverlayLayoutResolver.Host(
                LayoutNodeId.of("rootOverlay"),
                new MutableRect(0.0f, 0.0f, 100.0f, 80.0f));
        OverlayLayoutResolver.Request request = OverlayLayoutResolver.Request.below(
                        LayoutNodeId.of("popup"),
                        LayoutNodeId.of("anchor"),
                        new MutableRect(70.0f, 58.0f, 40.0f, 20.0f),
                        70.0f,
                        24.0f)
                .offset(0.0f, 4.0f);

        OverlayLayoutResolver.ResolvedOverlay resolved = resolver.resolve(host, request, 0);

        expect(resolved.portalId().equals(LayoutNodeId.of("rootOverlay/portal/popup"))
                        && resolved.overlayId().equals(LayoutNodeId.of("popup"))
                        && resolved.anchorId().equals(LayoutNodeId.of("anchor")),
                "OverlayLayoutResolver should create stable synthetic portal ids");
        expect(near(resolved.x(), 30.0f)
                        && near(resolved.y(), 30.0f)
                        && near(resolved.width(), 70.0f)
                        && near(resolved.height(), 24.0f),
                "OverlayLayoutResolver should match current Popup flip/constrain placement");
        expect(resolved.clippingPolicy() == OverlayLayoutResolver.ClippingPolicy.CLIP_TO_ROOT,
                "OverlayLayoutResolver should default to CLIP_TO_ROOT policy");
    }

    private void testOverlayLayoutResolverHostLookupOrderingAndPortalIds() {
        OverlayLayoutResolver resolver = new OverlayLayoutResolver();
        OverlayLayoutResolver.Host root = new OverlayLayoutResolver.Host(
                LayoutNodeId.of("root"),
                new MutableRect(0.0f, 0.0f, 200.0f, 120.0f));
        OverlayLayoutResolver.Host ignored = new OverlayLayoutResolver.Host(
                LayoutNodeId.of("ignored"),
                new MutableRect(0.0f, 0.0f, 200.0f, 120.0f),
                false,
                20_000,
                20_000);
        OverlayLayoutResolver.Host nested = new OverlayLayoutResolver.Host(
                LayoutNodeId.of("nested"),
                new MutableRect(10.0f, 10.0f, 100.0f, 80.0f),
                true,
                30_000,
                40_000);

        OverlayLayoutResolver.Host resolvedHost = resolver.resolveHost(java.util.List.of(root, ignored, nested), root);
        expect(resolvedHost == nested, "OverlayLayoutResolver should select the topmost portal-capable host");

        OverlayLayoutResolver.Request first = OverlayLayoutResolver.Request.below(
                LayoutNodeId.of("first"),
                LayoutNodeId.of("anchor"),
                new MutableRect(20.0f, 20.0f, 10.0f, 10.0f),
                20.0f,
                10.0f);
        OverlayLayoutResolver.Request second = OverlayLayoutResolver.Request.below(
                        LayoutNodeId.of("second"),
                        LayoutNodeId.of("anchor"),
                        new MutableRect(20.0f, 20.0f, 10.0f, 10.0f),
                        20.0f,
                        10.0f)
                .orderOffset(5, 7);

        java.util.List<OverlayLayoutResolver.ResolvedOverlay> overlays =
                resolver.resolve(resolvedHost, java.util.List.of(first, second));
        expect(overlays.size() == 2
                        && overlays.get(0).drawOrder() == 30_000
                        && overlays.get(1).drawOrder() == 30_006
                        && overlays.get(0).hitTestPriority() == 40_000
                        && overlays.get(1).hitTestPriority() == 40_008,
                "OverlayLayoutResolver should keep deterministic draw and hit-test ordering");
    }

    private void testOverlayLayoutResolverAllowsOutsideScreenPolicy() {
        OverlayLayoutResolver resolver = new OverlayLayoutResolver();
        OverlayLayoutResolver.Host host = new OverlayLayoutResolver.Host(
                LayoutNodeId.of("root"),
                new MutableRect(0.0f, 0.0f, 100.0f, 80.0f));
        MutableRect rootAnchor = OverlayLayoutResolver.translateToRoot(
                new MutableRect(10.0f, 10.0f, 20.0f, 10.0f),
                80.0f,
                60.0f);

        OverlayLayoutResolver.Request clipped = OverlayLayoutResolver.Request.below(
                        LayoutNodeId.of("clipped"),
                        LayoutNodeId.of("anchor"),
                        rootAnchor,
                        50.0f,
                        20.0f)
                .flip(false, false);
        OverlayLayoutResolver.Request outside = OverlayLayoutResolver.Request.below(
                        LayoutNodeId.of("outside"),
                        LayoutNodeId.of("anchor"),
                        rootAnchor,
                        50.0f,
                        20.0f)
                .flip(false, false)
                .clippingPolicy(OverlayLayoutResolver.ClippingPolicy.ALLOW_OUTSIDE_SCREEN);

        OverlayLayoutResolver.ResolvedOverlay clippedResult = resolver.resolve(host, clipped, 0);
        OverlayLayoutResolver.ResolvedOverlay outsideResult = resolver.resolve(host, outside, 0);

        expect(near(rootAnchor.x(), 90.0f) && near(rootAnchor.y(), 70.0f),
                "OverlayLayoutResolver should translate anchors into root coordinates");
        expect(near(clippedResult.x(), 50.0f) && near(clippedResult.y(), 60.0f),
                "OverlayLayoutResolver default policy should constrain overlays to root bounds");
        expect(near(outsideResult.x(), 90.0f)
                        && near(outsideResult.y(), 80.0f)
                        && near(outsideResult.width(), 50.0f)
                        && near(outsideResult.height(), 20.0f),
                "OverlayLayoutResolver ALLOW_OUTSIDE_SCREEN should keep unconstrained overlay bounds");
    }

    private record GridBoxFixtureSparse(java.util.List<Widget> items, Widget locked) {
    }

    private record DockPanelFixture(DockPanel panel,
                                    Box top,
                                    Box left,
                                    Box right,
                                    Box bottom,
                                    Box center,
                                    Box absolute) {
    }

    private record GridBoxFixture(GridBox grid,
                                  Box first,
                                  Box second,
                                  Box third,
                                  Box collapsed,
                                  Box fourth,
                                  Box absolute) {
    }

    private record PopupFixture(Button anchor, Box content, Popup popup) {
    }

    private record ScrollViewFixture(ScrollView scroll, dev.sixik.unigui.api.widget.Widget content) {
    }
}

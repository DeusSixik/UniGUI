package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.MouseCursor;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.editorkit.EditorWorkspace;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.StackPanel;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.CanvasWidget;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.dnd.DropController;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.xaml.UiDocument;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.component.WidgetRoot;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.Resizing;
import dev.sixik.unigui.xaml.edit.SessionChange;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.load.LoadedScreen;
import dev.sixik.unigui.xaml.preview.ComponentPreview;
import dev.sixik.unigui.xaml.preview.GameWindow;
import dev.sixik.unigui.xaml.preview.Preview;

import java.util.List;
import java.util.Optional;

/**
 * Живой предпросмотр документа. Загрузку, «последнее удачное дерево» и соответствие узел↔виджет ведёт
 * {@link Preview} из ядра (для документа компонента — {@link ComponentPreview}); панель только показывает его,
 * рисует рамку вокруг выбранного узла и превращает щелчок в выбор узла.
 */
final class ViewportPanel extends SessionPanel {
    private static final MutableColor OUTLINE = EditorStyles.TAB_ACCENT;
    private static final MutableColor HOVER_OUTLINE = MutableColor.rgba255(120, 170, 255, 170);
    private static final MutableColor ERROR = EditorStyles.ERROR_RED;
    private static final float GRID_STEP = 18.0f;
    private static final float HANDLE = 5.0f;
    /**
     * С какого расстояния на экране прилипает сторона.
     */
    private static final float SNAP_REACH = 4.0f;
    /**
     * Пока указатель не ушёл дальше, виджет не прилипает: щелчок с дрожанием руки не должен его сдвинуть.
     */
    private static final float SNAP_START = 3.0f;
    private static final MutableColor GUIDE = MutableColor.rgba255(255, 92, 158, 255);
    private static final float STAGE_MARGIN = 18.0f;
    private static final MutableColor SHEET_SHADOW = MutableColor.rgba255(0, 0, 0, 46);
    /**
     * Размеры окна игры в пикселях монитора; место под интерфейс получается делением на GUI Scale.
     */
    private static final List<String> SCREENS = List.of("Free", "640x360", "854x480", "1280x720", "1920x1080", "2560x1440",
            "3840x2160");
    private static final List<String> ZOOMS = List.of("Fit", "50%", "100%", "200%");
    private static final MutableColor MARQUEE = MutableColor.rgba255(77, 139, 255, 40);
    private static final MutableColor FRAME_BORDER = EditorStyles.BORDER_BUTTON;
    private static final MutableColor STAGE = EditorStyles.BG_STAGE;
    private final LoadOptions previewOptions;
    private final ComponentView componentView;
    private final StackPanel holder = new StackPanel();
    private final Label status = new Label("");
    private final Box frame = new Box();
    private final StackPanel frameContent = new StackPanel();
    private final VBox frameColumn = new VBox();
    private final Label info = new Label("");
    /**
     * Какой кадр анимации показан вместо обычного вида; нажатие возвращает обычный вид.
     */
    private final ToolButton frameBadge = new ToolButton(EditorIcons.ANIMATION, "", ToolButton.Variant.SOLID);
    private final ToolButton play = new ToolButton(EditorIcons.PLAY, "Play", ToolButton.Variant.RUN);
    private final ComboBox screenChoice = new ComboBox();
    private final ComboBox guiChoice = new ComboBox();
    private final ComboBox zoomChoice = new ComboBox();
    private final ToolButton snapButton = new ToolButton(EditorIcons.MAGNET, "Snap to the edges and centers of other widgets. Hold Ctrl to move freely");
    private final StackPanel playHolder = new StackPanel();    private final Box stage = new Box() {
        @Override
        public void tick(dev.sixik.unigui.api.core.FrameContext frame) {
            super.tick(frame);
            if (outlineLayer != null) followLayout();
        }
    };
    /**
     * Переносимые виджеты и их копии с отступами, какими они были в начале.
     */
    private final java.util.Map<UiNode, UiNode> origins = new java.util.LinkedHashMap<>();
    private String previewError = "";
    private boolean playFailed;
    private Shown preview;
    private Widget shown;
    private CanvasWidget outlineLayer;
    private CanvasWidget backdrop;
    /**
     * Места, по которым нарисованы рамки; см. {@link #followLayout()}.
     */
    private List<Float> drawnAt = List.of();
    private Object playCopy;
    private Widget playRootWidget;
    /**
     * Выбранное окно игры; {@code null} — предпросмотр занимает всю панель.
     */
    private GameWindow window;
    /**
     * Место под интерфейс в этом окне.
     */
    private float screenWidth;
    private float screenHeight;
    /**
     * 0 — вписать в панель; иначе фиксированный масштаб.
     */
    private float zoom;
    private boolean playing;
    /**
     * Контекст окна: через него выбор окна и масштаба попадает в настройки игрока.
     */
    private EditorContext settingsContext;
    private Resizing resizing;
    private float resizeX;
    private float resizeY;
    private Marquee marquee;
    /**
     * Нажатый узел из нескольких выбранных: если его отпустят, не сдвинув, останется выбран он один.
     */
    private UiNode alone;
    private boolean moving;
    private float moveX;
    private float moveY;
    private float movedX;
    private float movedY;
    /**
     * Метка переноса: весь он отменяется одним шагом.
     */
    private Object gesture = new Object();
    /**
     * Линии соседей на время жеста; {@code null}, если прилипать не к чему.
     */
    private dev.sixik.unigui.xaml.edit.Snapping snapping;
    private RectView snapBox;
    private List<UiNode> snapNodes = List.of();
    /**
     * Жест сдвинулся достаточно, чтобы прилипать.
     */
    private boolean snapStarted;
    private boolean snapActive;
    private Handle resized;
    private Recorded recorded;

    ViewportPanel(LoadOptions previewOptions, ComponentView componentView) {
        this.previewOptions = previewOptions;
        this.componentView = componentView;
    }

    private static String tagOf(UiNode node) {
        String id = node.attributeText("id").orElse("");
        return id.isBlank() ? node.type().local() : node.type().local() + " #" + id;
    }

    private static boolean squeezed(UiNode node, String property, float actual) {
        try {
            return Float.parseFloat(node.attributeText(property, "0").trim().replace("px", "")) > actual + 0.5f;
        } catch (NumberFormatException notPixels) {
            return false;
        }
    }

    /**
     * Первый пункт списка — «вписать в панель», остальные — проценты.
     */
    private static float zoomAt(int index) {
        return index == 0 ? 0.0f : Float.parseFloat(ZOOMS.get(index).replace("%", "")) / 100.0f;
    }

    private static int zoomIndex(float value) {
        for (int i = 1; i < ZOOMS.size(); i++) if (zoomAt(i) == value) return i;
        return 0;
    }

    /**
     * Имя виджета, а у документа без имени — имя файла.
     */
    private static String sourceName(EditorSession session) {
        return dev.sixik.unigui.xaml.component.WidgetRoot.name(session.document().root())
                .map(dev.sixik.unigui.xaml.UiName::local).orElse(session.title());
    }

    private static UiNode parentOf(EditorSession session, UiNode node) {
        return dev.sixik.unigui.xaml.edit.Hierarchy.parentOf(session.document(), node).orElse(null);
    }

    private static boolean stretched(EditorSession session, UiNode node, boolean horizontal) {
        String size = node.attributeText(horizontal ? "width" : "height", "").trim();
        return (size.isEmpty() || size.equalsIgnoreCase("auto"))
                && dev.sixik.unigui.xaml.edit.Anchoring.alignment(session, node, horizontal).equals("stretch");
    }

    private static boolean isComponent(UiDocument document) {
        return WidgetRoot.isComponent(document.root());
    }

    @Override
    public String id() {
        return UiEditor.VIEWPORT;
    }

    @Override
    public String title() {
        return "Viewport";
    }

    @Override
    public dev.sixik.unigui.api.render.UiIcon icon() {
        return dev.sixik.unigui.editor.style.EditorIcons.VIEWPORT;
    }

    @Override
    public EditorWorkspace.Slot slot() {
        return EditorWorkspace.Slot.CENTER;
    }

    private void touchSettings() {
        if (settingsContext != null) settingsContext.service(EditorSettings.class).ifPresent(EditorSettings::touch);
    }

    @Override
    protected Widget build(EditorContext context) {
        settingsContext = context;
        VBox root = new VBox();
        root.layout(style -> style.sizePercent(100.0f, 100.0f));
        holder.layout(style -> style.sizePercent(100.0f, 100.0f));

        CanvasWidget outline = new CanvasWidget();
        outlineLayer = outline;
        outline.id("viewport.surface");
        outline.layout(style -> style.sizePercent(100.0f, 100.0f));
        // Слой выбора лежит над предпросмотром и принимает все щелчки: предпросмотр остаётся «чертежом», а выбор
        // узла идёт по месту щелчка. В режиме Play слой скрыт, и щелчки доходят до живого интерфейса.
        outline.focusable(true); // щелчок по предпросмотру даёт окну редактора фокус, и горячие клавиши работают
        outline.on(PointerPressedEvent.TYPE, event -> {
            if (event.button() == dev.sixik.unigui.api.input.PointerButton.SECONDARY)
                menu(event.rootX(), event.rootY());
            else press(event.rootX(), event.rootY(), held(KeyCodes.LEFT_CONTROL, KeyCodes.RIGHT_CONTROL,
                    KeyCodes.LEFT_SHIFT, KeyCodes.RIGHT_SHIFT));
        });
        outline.on(dev.sixik.unigui.api.event.PointerReleasedEvent.TYPE, event -> release());
        outline.on(dev.sixik.unigui.api.event.PointerMovedEvent.TYPE, event -> drag(event.rootX(), event.rootY(),
                held(KeyCodes.LEFT_SHIFT, KeyCodes.RIGHT_SHIFT)));
        outline.on(dev.sixik.unigui.api.event.PointerExitedEvent.TYPE, event -> hover().set(null));
        hover().subscribe(outline::redraw);
        outline.onDraw(draw -> {
            RectView border = onScreen(frame.layoutBounds());
            draw.addRect(border.x(), border.y(), border.width(), border.height(), FRAME_BORDER, 1.0f);
            Widget hovered = hoveredWidget();
            if (hovered != null && hovered != selectedWidget()) {
                RectView box = onScreen(hovered.layoutBounds());
                draw.addRect(box.x(), box.y(), box.width(), box.height(), HOVER_OUTLINE, 1.0f);
            }
            Widget target = selectedWidget();
            session().ifPresent(session -> {
                for (UiNode node : session.selection()) {
                    Widget widget = preview == null ? null : preview.widgetOf(node).orElse(null);
                    if (widget == null || widget == target) continue;
                    RectView box = onScreen(widget.layoutBounds());
                    draw.addRect(box.x(), box.y(), box.width(), box.height(), OUTLINE, 1.0f);
                }
            });
            if (target != null) drawSelection(EditorStyles.scope(draw, outline), onScreen(target.layoutBounds()));
            for (dev.sixik.unigui.xaml.edit.Snapping.Guide guide : guides()) {
                float length = guide.to() - guide.from();
                RectView line = onScreen(guide.vertical() ? new dev.sixik.unigui.api.math.MutableRect(guide.at(), guide.from(), 0.0f, length)
                        : new dev.sixik.unigui.api.math.MutableRect(guide.from(), guide.at(), length, 0.0f));
                draw.addRectFilled(line.x() - 0.5f, line.y() - 0.5f, line.width() + 1.0f, line.height() + 1.0f, GUIDE);
            }
            if (marquee != null && marquee.moved) {
                RectView area = marquee.area();
                draw.addRectFilled(area.x(), area.y(), area.width(), area.height(), MARQUEE);
                draw.addRect(area.x(), area.y(), area.width(), area.height(), OUTLINE, 1.0f);
            }
        });

        // Сюда бросают типы из палитры и узлы из иерархии: цель — самый глубокий узел под указателем.
        DropController.attach(outline).accepts(DropActions.ACCEPTED).onDrop(event -> dropAt(event.payload(), event.rootX(), event.rootY()));

        status.color(ERROR);
        status.id("viewport.error");
        status.layout(style -> style.flexGrow(0.0f).horizontalAlignment(dev.sixik.unigui.api.layout.Alignment.CENTER)
                .verticalAlignment(dev.sixik.unigui.api.layout.Alignment.CENTER));
        status.visibility(Visibility.COLLAPSED);

        // Рамка экрана фиксированного размера; предпросмотр лежит внутри неё и раскладывается по её размеру.
        frame.themeEnabled(false);
        frame.borderVisible(false);
        frame.backgroundVisible(true);
        frame.background().set(EditorStyles.BG_WINDOW);
        frameContent.layout(style -> style.sizePercent(100.0f, 100.0f));
        playHolder.layout(style -> style.sizePercent(100.0f, 100.0f));
        playHolder.visibility(Visibility.COLLAPSED);
        frameContent.addChild(holder);
        frameContent.addChild(playHolder);
        frameContent.addChild(status);
        frameContent.applyQueuedMutations();
        frame.addChild(frameContent);
        frame.applyQueuedMutations();
        stage.themeEnabled(false);
        stage.borderVisible(false);
        stage.backgroundVisible(true);
        stage.background().set(STAGE);
        stage.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f).flexShrink(1.0f)
                .overflow(dev.sixik.unigui.api.layout.Overflow.HIDDEN));
        StackPanel stageContent = new StackPanel();
        stageContent.layout(style -> style.sizePercent(100.0f, 100.0f));
        // Рамка лежит в строке flex: стек растягивает детей по своему размеру, а строка уважает фиксированную ширину.
        HBox frameRow = new HBox();
        frameRow.layout(style -> style.sizePercent(100.0f, 100.0f).alignItems(dev.sixik.unigui.api.layout.Align.START)
                .padding(STAGE_MARGIN, STAGE_MARGIN + 4.0f, STAGE_MARGIN, STAGE_MARGIN));
        // Фиксированная высота держится в колонке (главная ось), фиксированная ширина — в строке: поперёк оси flex
        // ребёнка ужимает до контейнера, вдоль оси размер сохраняется.
        frameColumn.layout(style -> style.sizePercent(100.0f, 100.0f).flexShrink(0.0f));
        frameColumn.addChild(frame);
        frameColumn.applyQueuedMutations();
        frameRow.addChild(frameColumn);
        frameRow.applyQueuedMutations();
        // Точечная сетка и тень лежат под рамкой экрана: рамка читается как лист на рабочем столе.
        backdrop = new CanvasWidget();
        backdrop.layout(style -> style.sizePercent(100.0f, 100.0f));
        backdrop.onDraw(draw -> drawBackdrop(EditorStyles.scope(draw, backdrop)));
        stageContent.addChild(backdrop);
        stageContent.addChild(frameRow);
        // Порядок важен для щелчков: самым верхним должен быть слой выбора.
        stageContent.addChild(outline);
        stageContent.applyQueuedMutations();
        stage.addChild(stageContent);
        stage.applyQueuedMutations();
        applyScreen();

        root.addChild(toolbar());
        root.addChild(stage);
        root.applyQueuedMutations();
        return root;
    }

    /**
     * Панель над предпросмотром: запуск, формат экрана, масштаб и состояние.
     */
    private Widget toolbar() {
        HBox bar = new HBox();
        bar.spacing(6.0f);
        bar.layout(style -> style.widthPercent(100.0f).height(26.0f).flexShrink(0.0f).padding(4.0f, 3.0f, 6.0f, 3.0f)
                .alignItems(dev.sixik.unigui.api.layout.Align.CENTER));
        play.id("viewport.play");
        play.layout(style -> style.width(60.0f));
        play.onClick(click -> playing(!playing));

        screenChoice.id("viewport.screen");
        screenChoice.items(SCREENS);
        screenChoice.silentSelectedIndex(0);
        EditorStyles.restyle(screenChoice);
        screenChoice.layout(style -> style.width(84.0f).flexShrink(0.0f));
        screenChoice.onSelectionChanged(event -> {
            if (screenChoice.selectedIndex() >= 0) screen(SCREENS.get(screenChoice.selectedIndex()));
            touchSettings();
        });
        guiChoice.id("viewport.guiScale");
        EditorStyles.restyle(guiChoice);
        guiChoice.layout(style -> style.width(84.0f).flexShrink(0.0f));
        guiChoice.onSelectionChanged(event -> {
            if (guiChoice.selectedIndex() >= 0) guiScale(guiChoice.selectedIndex());
            touchSettings();
        });
        showGuiScales();
        zoomChoice.id("viewport.zoom");
        zoomChoice.items(ZOOMS);
        zoomChoice.silentSelectedIndex(0);
        EditorStyles.restyle(zoomChoice);
        zoomChoice.layout(style -> style.width(62.0f).flexShrink(0.0f));
        zoomChoice.onSelectionChanged(event -> {
            int index = zoomChoice.selectedIndex();
            if (index >= 0) zoom(zoomAt(index));
            touchSettings();
        });

        snapButton.id("viewport.snap");
        snapButton.active(true);
        snapButton.onClick(click -> snapButton.active(!snapButton.active()));

        frameBadge.id("viewport.animation");
        frameBadge.onClick(click -> componentView.animation().select(""));
        componentView.animation().subscribe(this::animation);
        showBadge();

        info.color(EditorStyles.TEXT_MUTED);
        info.textAlignment(dev.sixik.unigui.api.layout.Alignment.END);
        info.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).height(EditorStyles.ROW_HEIGHT));
        bar.addChild(play);
        bar.addChild(EditorChrome.divider());
        bar.addChild(screenChoice);
        bar.addChild(guiChoice);
        bar.addChild(zoomChoice);
        bar.addChild(snapButton);
        bar.addChild(frameBadge);
        bar.addChild(info);
        bar.applyQueuedMutations();
        return bar;
    }

    /**
     * Другой момент той же анимации ставится на месте, а другая анимация начинается с обычного вида.
     */
    private void animation(AnimationView.Change change) {
        if (change == AnimationView.Change.ANIMATION) reload();
        else if (change == AnimationView.Change.TIME)
            componentView.preview().ifPresent(componentView.animation()::pose);
        showBadge();
        if (outlineLayer != null) outlineLayer.redraw();
    }

    private void showBadge() {
        AnimationView animation = componentView.animation();
        boolean shown = animation.active() && !playing;
        frameBadge.visibility(shown ? Visibility.VISIBLE : Visibility.COLLAPSED);
        if (!shown) return;
        frameBadge.text(animation.name() + "  " + dev.sixik.unigui.xaml.animation.AnimationEdits.number(animation.time()) + " s");
        frameBadge.icon(animation.recording() ? EditorIcons.BREAKPOINT : EditorIcons.ANIMATION);
        frameBadge.iconColor(animation.recording() ? EditorStyles.ERROR_RED : EditorStyles.INFO_BLUE);
    }

    /**
     * Холсты хранят готовый рисунок, а раскладка догоняет документ и размер окна на кадр позже. Когда экран или
     * выбранный виджет оказались на новом месте, рамки рисуются заново.
     */
    private void followLayout() {
        applyView();
        Widget selected = selectedWidget();
        List<Float> places = new java.util.ArrayList<>();
        for (RectView box : new RectView[]{stage.layoutBounds(), onScreen(frame.layoutBounds()),
                selected == null ? stage.layoutBounds() : onScreen(selected.layoutBounds())}) {
            java.util.Collections.addAll(places, box.x(), box.y(), box.width(), box.height());
        }
        if (places.equals(drawnAt)) return;
        drawnAt = places;
        outlineLayer.redraw();
        backdrop.redraw();
    }

    /**
     * Точечная сетка рабочего стола и мягкая тень под рамкой экрана.
     */
    private void drawBackdrop(dev.sixik.unigui.api.render.DrawScope draw) {
        RectView area = stage.layoutBounds();
        for (float y = area.y() + GRID_STEP * 0.5f; y < area.y() + area.height(); y += GRID_STEP) {
            for (float x = area.x() + GRID_STEP * 0.5f; x < area.x() + area.width(); x += GRID_STEP) {
                draw.addRectFilled(x, y, 1.0f, 1.0f, EditorStyles.GRID_DOT);
            }
        }
        RectView sheet = onScreen(frame.layoutBounds());
        if (sheet.width() <= 0.0f) return;
        for (float spread = 6.0f; spread >= 2.0f; spread -= 2.0f) {
            draw.addRectFilled(sheet.x() - spread, sheet.y() - spread + 2.0f, sheet.width() + spread * 2.0f,
                    sheet.height() + spread * 2.0f, spread + 2.0f, SHEET_SHADOW);
        }
    }

    /**
     * Рамка выбора: контур, восемь маркеров и ярлык с типом узла над виджетом.
     */
    private void drawSelection(dev.sixik.unigui.api.render.DrawScope draw, RectView bounds) {
        float x = bounds.x();
        float y = bounds.y();
        float w = bounds.width();
        float h = bounds.height();
        draw.addRect(x, y, w, h, OUTLINE, 1.5f);
        for (Handle handle : handles(bounds)) {
            float cx = handle.x(bounds) - HANDLE * 0.5f;
            float cy = handle.y(bounds) - HANDLE * 0.5f;
            draw.addRectFilled(cx, cy, HANDLE, HANDLE, EditorStyles.TEXT_BOLD);
            draw.addRect(cx, cy, HANDLE, HANDLE, OUTLINE, 1.0f);
        }
        int count = session().map(session -> session.selection().size()).orElse(0);
        String tag = resizing != null ? Math.round(resizing.width()) + " x " + Math.round(resizing.height())
                : count > 1 ? count + " widgets"
                : session().flatMap(EditorSession::selected).map(ViewportPanel::tagOf).orElse("");
        if (tag.isEmpty()) return;
        dev.sixik.unigui.api.text.RichText text = dev.sixik.unigui.api.text.RichText.plain(tag);
        float width = dev.sixik.unigui.impl.text.TextEngine.measureLineWidth(draw.context(), text) + 10.0f;
        float height = 14.0f;
        float textHeight = dev.sixik.unigui.impl.text.TextEngine.measureTextHeight(draw.context(), text);
        float tagY = y - height - 3.0f;
        if (tagY < stage.layoutBounds().y()) tagY = y + 4.0f;
        draw.addRectFilled(x, tagY, width, height, 2.0f, OUTLINE);
        draw.text(text, x + 5.0f, tagY + (height - textHeight) * 0.5f, width, textHeight,
                dev.sixik.unigui.api.render.Paint.fill(EditorStyles.TEXT_BOLD));
    }

    /**
     * Выбирает формат экрана.
     *
     * @param name {@code Free} или {@code ШxВ}
     */
    void screen(String name) {
        documentView().screen = name;
        resizeWindow();
    }

    /**
     * Задаёт GUI Scale предпросмотра. Как и в игре, слишком большой для этого окна масштаб уменьшается.
     *
     * @param value масштаб; {@code 0} — Auto
     */
    void guiScale(int value) {
        documentView().guiScale = value;
        resizeWindow();
    }

    private void resizeWindow() {
        String[] parts = documentView().screen.split("x");
        window = parts.length < 2 ? null
                : new GameWindow(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), documentView().guiScale);
        showGuiScales();
        measureScreen();
        applyScreen();
    }

    // ------------------------------------------------------------------ мышь на предпросмотре

    /**
     * Масштабы, которые игра даст выбрать в таком окне; без окна выбирать нечего.
     */
    private void showGuiScales() {
        List<String> scales = new java.util.ArrayList<>();
        int largest = window == null ? 0 : window.largestScale();
        scales.add(window == null ? "GUI Scale" : "GUI Auto: " + largest);
        for (int scale = 1; scale <= largest; scale++) scales.add("GUI " + scale);
        guiChoice.items(scales);
        guiChoice.silentSelectedIndex(window == null ? 0 : Math.min(window.guiScale(), largest));
        guiChoice.enabled(window != null);
    }

    /**
     * @return {@code true}, если места под интерфейс стало больше или меньше
     */
    private boolean measureScreen() {
        GameWindow.Size size = window == null ? new GameWindow.Size(0.0f, 0.0f)
                : window.size(preview == null ? null : preview.screen().orElse(null));
        boolean changed = size.width() != screenWidth || size.height() != screenHeight;
        screenWidth = size.width();
        screenHeight = size.height();
        return changed;
    }

    /**
     * Первый видимый виджет, которому не хватило места: он выходит за край экрана или раскладка сделала его меньше
     * заданного размера. Содержимое прокрутки не считается.
     */
    private Optional<UiNode> unfit() {
        EditorSession session = session().orElse(null);
        UiNode body = session == null || preview == null ? null : WidgetRoot.body(session.document().root()).orElse(null);
        return body == null ? Optional.empty() : unfit(body, holder.layoutBounds());
    }

    private Optional<UiNode> unfit(UiNode node, RectView screen) {
        Widget widget = preview.widgetOf(node).orElse(null);
        if (widget != null) {
            if (widget.visibility() != Visibility.VISIBLE) return Optional.empty();
            RectView box = widget.layoutBounds();
            if (box.x() < screen.x() - 0.5f || box.y() < screen.y() - 0.5f
                    || box.x() + box.width() > screen.x() + screen.width() + 0.5f
                    || box.y() + box.height() > screen.y() + screen.height() + 0.5f
                    || squeezed(node, "width", box.width()) || squeezed(node, "height", box.height()))
                return Optional.of(node);
            if (widget instanceof dev.sixik.unigui.widgets.containers.ScrollView
                    || widget instanceof dev.sixik.unigui.impl.widget.WidgetBase base
                    && (base.layoutStyle().overflowX() != dev.sixik.unigui.api.layout.Overflow.VISIBLE
                    || base.layoutStyle().overflowY() != dev.sixik.unigui.api.layout.Overflow.VISIBLE))
                return Optional.empty();
        }
        for (UiNode child : node.children()) {
            Optional<UiNode> found = unfit(child, screen);
            if (found.isPresent()) return found;
        }
        return Optional.empty();
    }

    /**
     * Задаёт масштаб предпросмотра.
     *
     * @param value {@code 0} — вписать в панель, иначе множитель
     */
    void zoom(float value) {
        documentView().zoom = value;
        zoom = value;
        applyView();
    }

    /**
     * Включает режим запуска: интерфейс живёт (кнопки нажимаются, граф исполняется), выбор и рамки скрыты.
     *
     * @param value {@code true} — Play
     */
    void playing(boolean value) {
        if (value == playing) return;
        playing = value;
        play.text(value ? "Stop" : "Play");
        play.icon(value ? EditorIcons.STOP : EditorIcons.PLAY);
        play.variant(value ? ToolButton.Variant.SOLID : ToolButton.Variant.RUN);
        if (outlineLayer != null) outlineLayer.visibility(value ? Visibility.COLLAPSED : Visibility.VISIBLE);
        hover().set(null);
        playFailed = false;
        if (value) startPlayCopy();
        else stopPlayCopy();
        showStatus();
        holder.visibility(value ? Visibility.COLLAPSED : Visibility.VISIBLE);
        playHolder.visibility(value ? Visibility.VISIBLE : Visibility.COLLAPSED);
        info.color(EditorStyles.TEXT_MUTED);
        info.text(value ? "Playing (a copy: your document is not affected)" : "");
        showBadge();
        if (value && context() != null) {
            // Отправлять события есть куда, только если компонент их принимает; журнал нужен всегда и стоит впереди.
            if (acceptsEvents()) context().commands().run(DocumentEditor.OPEN_PANEL + RunPanel.ID, context());
            context().commands().run(DocumentEditor.OPEN_PANEL + OutputLogPanel.ID, context());
        }
    }

    private boolean acceptsEvents() {
        return componentView.running().flatMap(ComponentPreview::definition).filter(definition -> definition.contract()
                .events().stream().anyMatch(event -> event.direction()
                        == dev.sixik.unigui.xaml.component.Contract.Direction.IN)).isPresent();
    }

    /**
     * Создаёт отдельный экземпляр интерфейса из текущего текста документа. Копия живёт сама по себе: клики, события и
     * граф работают в ней, редактируемый предпросмотр и документ не меняются, а правки документа в копию не попадают,
     * пока Play не перезапустят.
     */
    private void startPlayCopy() {
        stopPlayCopy();
        EditorSession session = session().orElse(null);
        if (session == null) return;
        OutputLog log = componentView.log();
        String source = sourceName(session);
        log.add(OutputLog.Kind.PLAY, source, "Play started", "");
        if (isComponent(session.document())) {
            // Копия делит с предпросмотром точки останова и примерные значения, но живёт своим экземпляром.
            ComponentPreview design = componentView.preview().orElse(null);
            ComponentPreview copy = design == null ? new ComponentPreview(session.schema(), previewOptions)
                    : new ComponentPreview(session.schema(), previewOptions, design.debugger());
            if (design != null) design.samples().forEach(copy::sample);
            copy.onEvent(line -> componentView.changed());
            copy.onLog(entry -> log.add(source, entry));
            copy.trace().onChange(componentView::changed);
            Preview.Result result = copy.show(session.document());
            playCopy = copy;
            playRootWidget = copy.root().orElse(null);
            if (!result.shown()) failed(log, source, result.message());
            componentView.running(copy);
        } else {
            Preview copy = new Preview(session.schema(), previewOptions.print(
                    line -> log.add(OutputLog.Kind.PRINT, source, line, "")));
            Preview.Result result = copy.show(session.document());
            playCopy = copy;
            playRootWidget = copy.root().orElse(null);
            if (!result.shown()) failed(log, source, result.message());
        }
        if (playRootWidget != null) {
            playHolder.addChild(playRootWidget);
            playHolder.applyQueuedMutations();
        }
    }

    private void failed(OutputLog log, String source, String message) {
        playFailed = true;
        log.add(OutputLog.Kind.ERROR, source, message, "");
        showStatus();
    }

    /**
     * На экране только отметка об ошибке: причина бывает длинной и целиком лежит в журнале.
     */
    private void showStatus() {
        boolean failed = playing ? playFailed : !previewError.isEmpty();
        status.text(failed ? "ERROR: see Output Log" : "");
        // Пустая подпись лежала бы поверх предпросмотра и перехватывала щелчки в режиме Play.
        status.visibility(failed ? Visibility.VISIBLE : Visibility.COLLAPSED);
    }

    private void stopPlayCopy() {
        if (playCopy != null) componentView.log().add(OutputLog.Kind.PLAY, "", "Play stopped", "");
        if (playCopy instanceof Preview screen) {
            screen.close();
        } else if (playCopy instanceof ComponentPreview component) {
            // Остановленный на точке запуск не должен ждать продолжения от закрытой копии.
            if (component.debugger().paused().isPresent()) component.debugger().resume();
            component.close();
            componentView.running(null);
        }
        playCopy = null;
        playRootWidget = null;
        playHolder.clearChildren();
        playHolder.applyQueuedMutations();
    }

    /**
     * @return корень интерфейса копии, запущенной по Play, или {@code null}; нужно тестам
     */
    Widget playRoot() {
        return playRootWidget;
    }

    /**
     * @return {@code true} в режиме Play
     */
    boolean playing() {
        return playing;
    }

    private void applyScreen() {
        if (screenWidth <= 0.0f) {
            frame.layout(style -> style.sizePercent(100.0f, 100.0f).minSize(0.0f, 0.0f).flexShrink(1.0f));
            frameContent.layout(style -> style.sizePercent(100.0f, 100.0f));
            holder.layout(style -> style.sizePercent(100.0f, 100.0f));
            frameColumn.layout(style -> style.sizePercent(100.0f, 100.0f).minWidth(0.0f).flexShrink(1.0f));
        } else {
            float w = screenWidth;
            float h = screenHeight;
            // Проценты внутри рамки считаются от размера содержимого, поэтому внутренним слоям размер задан явно.
            frameColumn.layout(style -> style.width(w).minWidth(w).heightPercent(100.0f).flexShrink(0.0f)
                    .flexGrow(0.0f));
            frameContent.layout(style -> style.width(w).height(h));
            holder.layout(style -> style.width(w).height(h));
            frame.layout(style -> style.width(w).height(h).minSize(w, h).flexShrink(0.0f).flexGrow(0.0f)
                    .alignSelf(dev.sixik.unigui.api.layout.Align.START));
        }
        applyView();
    }

    /**
     * Ставит рамку экрана по центру панели с нужным масштабом; в режиме Free масштаб единичный.
     */
    void applyView() {
        if (screenWidth <= 0.0f) {
            frame.transform().scale().set(1.0f, 1.0f);
            frame.transform().position().set(0.0f, 0.0f);
            if (!playing) info.text("");
            info.color(EditorStyles.TEXT_MUTED);
            return;
        }
        RectView area = stage.layoutBounds();
        RectView at = frame.layoutBounds();
        float z = zoom > 0.0f ? zoom
                : Math.max(0.1f, Math.min(4.0f, Math.min((area.width() - 24.0f) / screenWidth,
                (area.height() - 24.0f) / screenHeight)));
        if (area.width() <= 0.0f) z = zoom > 0.0f ? zoom : 1.0f;
        frame.transform().scale().set(z, z);
        frame.transform().position().set(area.x() + (area.width() - screenWidth * z) / 2.0f - at.x(),
                area.y() + (area.height() - screenHeight * z) / 2.0f - at.y());
        if (playing) return;
        UiNode lost = unfit().orElse(null);
        info.color(lost == null ? EditorStyles.TEXT_MUTED : EditorStyles.WARNING_YELLOW);
        info.text((lost == null ? "" : tagOf(lost) + " does not fit, ") + Math.round(screenWidth) + "x"
                + Math.round(screenHeight) + " @ " + Math.round(z * 100.0f) + "%");
    }

    /**
     * Точка окна → точка в раскладке предпросмотра (с учётом масштаба и сдвига рамки).
     */
    private dev.sixik.unigui.api.math.TransformGeometry.Point toLayout(float x, float y) {
        return dev.sixik.unigui.api.math.TransformGeometry.inverseTransformPoint(x, y, frame.layoutBounds(),
                frame.transform());
    }

    // ------------------------------------------------------------------ свободное перемещение

    /**
     * Прямоугольник раскладки → прямоугольник на экране окна.
     */
    RectView onScreen(RectView bounds) {
        return dev.sixik.unigui.api.math.TransformGeometry.transformedBounds(bounds, frame.layoutBounds(),
                frame.transform());
    }

    @Override
    protected void leaving(DocumentView previous) {
        session().ifPresent(EditorSession::clearLayoutPreview);
    }

    @Override
    protected void bound(EditorSession next) {
        playing(false); // запущенная копия принадлежала прежнему документу
        String screen = documentView().screen;
        float zoom = documentView().zoom;
        screenChoice.silentSelectedIndex(Math.max(0, SCREENS.indexOf(screen)));
        screen(screen);
        zoomChoice.silentSelectedIndex(zoomIndex(zoom));
        zoom(zoom);
        closePreview();
        shown = null;
        holder.clearChildren();
        holder.applyQueuedMutations();
        reload();
    }

    @Override
    protected void changed(EditorSession current, SessionChange change) {
        switch (change.kind()) {
            case DOCUMENT_CHANGED, REVERTED -> reload();
            case SELECTION_CHANGED -> {
                // Рамка выбора рисуется колбэком холста; без явного запроса холст перерисуется только от чужого события.
                if (outlineLayer != null) outlineLayer.redraw();
            }
            default -> {
            }
        }
    }

    /**
     * Бросок на предпросмотр: в узел под указателем, а если там пусто, в корень документа.
     */
    void dropAt(dev.sixik.unigui.widgets.dnd.DragPayload payload, float x, float y) {
        EditorSession session = session().orElse(null);
        if (session == null || preview == null) return;
        var at = toLayout(x, y);
        UiNode target = preview.pick(session.document(), at.x(), at.y()).orElse(session.document().root());
        DropActions.drop(session, payload, target);
    }

    private boolean held(int... keys) {
        return outlineLayer != null && outlineLayer.uiContext() != null && outlineLayer.uiContext().keyboard().isAnyDown(keys);
    }

    /**
     * Маркеры есть у одного выбранного виджета, у которого задаётся размер; при записи анимации их нет.
     */
    private List<Handle> handles(RectView bounds) {
        EditorSession session = session().orElse(null);
        UiNode node = session == null ? null : session.selected().orElse(null);
        if (node == null || session.selection().size() != 1 || componentView.animation().recording()
                || UiEdits.isComponentRoot(session.document().root(), node) || !Resizing.supported(session, node))
            return List.of();
        List<Handle> handles = new java.util.ArrayList<>();
        for (int vertical = -1; vertical <= 1; vertical++) {
            for (int horizontal = -1; horizontal <= 1; horizontal++) {
                if (horizontal == 0 && vertical == 0) continue;
                // У низкого и узкого виджета маркеры сторон слиплись бы с угловыми.
                if (vertical == 0 && bounds.height() < HANDLE * 4.0f) continue;
                if (horizontal == 0 && bounds.width() < HANDLE * 4.0f) continue;
                handles.add(new Handle(horizontal, vertical));
            }
        }
        return handles;
    }

    private Handle handleAt(float x, float y) {
        Widget widget = selectedWidget();
        if (widget == null) return null;
        RectView bounds = onScreen(widget.layoutBounds());
        float reach = HANDLE * 0.5f + 1.5f;
        for (Handle handle : handles(bounds)) {
            if (Math.abs(x - handle.x(bounds)) <= reach && Math.abs(y - handle.y(bounds)) <= reach) return handle;
        }
        return null;
    }

    /**
     * Нажатие левой кнопки. Маркер меняет размер, виджет выбирается и переносится, а с пустого места начинается рамка.
     *
     * @param x        X в окне
     * @param y        Y в окне
     * @param additive зажат Ctrl или Shift: узел добавляется к выбору или уходит из него
     */
    void press(float x, float y, boolean additive) {
        release();
        EditorSession session = session().orElse(null);
        if (session == null || preview == null) return;
        var at = toLayout(x, y);
        Handle handle = additive ? null : handleAt(x, y);
        if (handle != null) {
            RectView bounds = selectedWidget().layoutBounds();
            resizing = Resizing.begin(session, session.selected().orElseThrow(), handle.horizontal(), handle.vertical(),
                    bounds.width(), bounds.height()).orElse(null);
            resizeX = at.x();
            resizeY = at.y();
            resized = handle;
            if (resizing != null) beginSnapping(session, List.of(session.selected().orElseThrow()), true);
            return;
        }
        UiNode node = preview.pick(session.document(), at.x(), at.y()).orElse(null);
        UiNode root = session.document().root();
        boolean background = node == null || node == root
                || node == dev.sixik.unigui.xaml.component.WidgetRoot.body(root).orElse(null);
        if (background) {
            marquee = new Marquee(x, y, additive ? UiEdits.movable(session) : List.of());
            if (!additive && node != null) session.select(node);
        } else if (additive) {
            // Корневой виджет выбран просто потому, что щёлкнули по фону: в набор он не нужен.
            if (UiEdits.movable(session).isEmpty()) session.select(node);
            else session.toggleSelection(node);
        } else {
            if (session.selection().size() > 1 && session.selection().contains(node)) alone = node;
            else session.select(node);
            beginMove(x, y);
        }
    }

    // ------------------------------------------------------------------ прилипание

    /**
     * Движение указателя: продолжает начатый жест, а без него подсвечивает виджет под указателем.
     *
     * @param x            X в окне
     * @param y            Y в окне
     * @param proportional сохранить отношение сторон при изменении размера
     */
    void drag(float x, float y, boolean proportional) {
        if (resizing != null) {
            var at = toLayout(x, y);
            float dx = at.x() - resizeX;
            float dy = at.y() - resizeY;
            // При сохранении пропорций обе стороны связаны: прилипание одной увело бы другую.
            if (!proportional && snaps(dx, dy)) {
                var snapped = snapping.resize(snapBox, resized.horizontal(), resized.vertical(), dx, dy, snapReach());
                dx = snapped.dx();
                dy = snapped.dy();
            }
            resizing.to(dx, dy, proportional);
            outlineLayer.redraw();
        } else if (marquee != null) {
            marquee.x = x;
            marquee.y = y;
            if (Math.abs(x - marquee.startX) + Math.abs(y - marquee.startY) > 4.0f) marquee.moved = true;
            if (marquee.moved) selectInside();
            outlineLayer.redraw();
        } else if (moving) {
            moveTo(x, y);
        } else {
            Handle handle = handleAt(x, y);
            outlineLayer.mouseCursor(handle == null ? MouseCursor.DEFAULT : handle.cursor());
            hoverAt(x, y);
        }
    }

    /**
     * Отпускание кнопки заканчивает любой жест.
     */
    void release() {
        boolean marked = marquee != null || snapping != null || resizing != null;
        marquee = null;
        resizing = null;
        resized = null;
        if (alone != null) {
            UiNode node = alone;
            alone = null;
            session().ifPresent(session -> session.select(node));
        }
        endMove();
        if (marked && outlineLayer != null) outlineLayer.redraw();
    }

    /**
     * Выбирает виджеты, целиком попавшие в рамку; вложенные в них отдельно не выбираются.
     */
    private void selectInside() {
        EditorSession session = session().orElse(null);
        UiNode body = session == null ? null
                : dev.sixik.unigui.xaml.component.WidgetRoot.body(session.document().root()).orElse(null);
        if (body == null) return;
        List<UiNode> found = new java.util.ArrayList<>(marquee.kept);
        collectInside(body, marquee.area(), found);
        session.selectAll(found);
    }

    private void collectInside(UiNode parent, RectView area, List<UiNode> found) {
        for (UiNode child : parent.children()) {
            Widget widget = preview.widgetOf(child).orElse(null);
            if (widget == null) continue;
            RectView box = onScreen(widget.layoutBounds());
            boolean inside = box.x() >= area.x() && box.y() >= area.y() && box.x() + box.width() <= area.x() + area.width()
                    && box.y() + box.height() <= area.y() + area.height();
            if (inside) found.add(child);
            else collectInside(child, area, found);
        }
    }

    /**
     * Меню по правой кнопке: то же, что в иерархии.
     */
    private void menu(float x, float y) {
        EditorSession session = session().orElse(null);
        if (session == null || preview == null) return;
        release();
        var at = toLayout(x, y);
        preview.pick(session.document(), at.x(), at.y()).filter(node -> !session.selection().contains(node))
                .ifPresent(session::select);
        dev.sixik.unigui.editor.ContextMenus.open(context(), x, y, WidgetMenu.entries(context(), componentView, session));
    }

    /**
     * Нажатие на выбранный виджет в StackPanel начинает перемещение: меняются только отступы, якорь остаётся.
     */
    void beginMove(float x, float y) {
        EditorSession session = session().orElse(null);
        UiNode node = session == null ? null : session.selected().orElse(null);
        recorded = null;
        gesture = new Object();
        if (node != null && session.selection().size() == 1 && componentView.animation().recording()) {
            recorded = Recorded.start(session, componentView, node, selectedWidget());
        }
        origins.clear();
        if (node != null && recorded == null) {
            for (UiNode moved : UiEdits.movable(session))
                if (Anchors.supported(session, moved)) origins.put(moved, moved.copy());
        }
        moving = recorded != null || !origins.isEmpty();
        if (!moving) return;
        var at = toLayout(x, y);
        moveX = at.x();
        moveY = at.y();
        movedX = 0.0f;
        movedY = 0.0f;
        if (recorded == null) beginSnapping(session, List.copyOf(origins.keySet()), false);
    }

    /**
     * Запоминает, где стоят соседи. Прилипают виджеты с одним родителем: у разных родителей общих линий нет.
     *
     * @param resize меняется размер, а не место
     */
    private void beginSnapping(EditorSession session, List<UiNode> nodes, boolean resize) {
        endSnapping();
        UiNode parent = nodes.isEmpty() ? null : parentOf(session, nodes.get(0));
        Widget container = parent == null ? null : preview.widgetOf(parent).orElse(null);
        if (container == null || nodes.stream().anyMatch(node -> parentOf(session, node) != parent)) return;
        RectView box = boundsOf(nodes);
        if (box == null) return;
        UiNode first = nodes.get(0);
        var mode = dev.sixik.unigui.xaml.edit.Anchoring.mode(session, first);
        List<RectView> neighbours = new java.util.ArrayList<>();
        for (UiNode neighbour : parent.children()) {
            if (nodes.contains(neighbour)) {
                // В потоке виджеты после него сдвинутся вместе с его стороной, и их прежние линии ничего не значат.
                if (resize && mode == dev.sixik.unigui.xaml.edit.Anchoring.Mode.NONE) break;
                continue;
            }
            preview.widgetOf(neighbour).filter(widget -> widget.visibility() == Visibility.VISIBLE)
                    .ifPresent(widget -> neighbours.add(widget.layoutBounds()));
        }
        if (!resize && nodes.size() == 1 && mode == dev.sixik.unigui.xaml.edit.Anchoring.Mode.SLOT) {
            // У растянутого виджета вслед за указателем идёт только левая или верхняя сторона.
            box = new dev.sixik.unigui.api.math.MutableRect(box.x(), box.y(), stretched(session, first, true) ? 0.0f : box.width(),
                    stretched(session, first, false) ? 0.0f : box.height());
        }
        snapping = new dev.sixik.unigui.xaml.edit.Snapping(
                dev.sixik.unigui.impl.layout.AbsoluteLayoutEngine.contentBounds(container, container.layoutBounds()), neighbours);
        snapBox = box;
        snapNodes = nodes;
    }

    private void endSnapping() {
        snapping = null;
        snapNodes = List.of();
        snapStarted = false;
        snapActive = false;
    }

    /**
     * Общий прямоугольник виджетов в раскладке предпросмотра; {@code null}, если кого-то из них на экране нет.
     */
    private RectView boundsOf(List<UiNode> nodes) {
        float left = Float.POSITIVE_INFINITY;
        float top = Float.POSITIVE_INFINITY;
        float right = Float.NEGATIVE_INFINITY;
        float bottom = Float.NEGATIVE_INFINITY;
        for (UiNode node : nodes) {
            Widget widget = preview == null ? null : preview.widgetOf(node).orElse(null);
            if (widget == null) return null;
            RectView box = widget.layoutBounds();
            left = Math.min(left, box.x());
            top = Math.min(top, box.y());
            right = Math.max(right, box.x() + box.width());
            bottom = Math.max(bottom, box.y() + box.height());
        }
        return nodes.isEmpty() ? null : new dev.sixik.unigui.api.math.MutableRect(left, top, right - left, bottom - top);
    }

    private float snapReach() {
        return SNAP_REACH / frame.transform().scale().x();
    }

    /**
     * Прилипать ли на этом шаге жеста: Ctrl и кнопка с магнитом это отключают.
     */
    private boolean snaps(float dx, float dy) {
        snapStarted |= (Math.abs(dx) + Math.abs(dy)) * frame.transform().scale().x() >= SNAP_START;
        snapActive = snapping != null && snapStarted && snapButton.active()
                && !held(KeyCodes.LEFT_CONTROL, KeyCodes.RIGHT_CONTROL);
        return snapActive;
    }

    /**
     * Линии считаются по настоящему месту виджета: если край его не пустил, ложной линии не будет.
     */
    List<dev.sixik.unigui.xaml.edit.Snapping.Guide> guides() {
        RectView box = snapActive ? boundsOf(snapNodes) : null;
        if (box == null) return List.of();
        return resized == null ? snapping.guides(box) : snapping.guides(box, resized.horizontal(), resized.vertical());
    }

    /**
     * Двигает выбранные виджеты вслед за указателем; сдвиг считается от начала, поэтому дробные доли не теряются.
     */
    void moveTo(float x, float y) {
        EditorSession session = session().orElse(null);
        UiNode node = session == null ? null : session.selected().orElse(null);
        if (node == null) {
            moving = false;
            return;
        }
        var at = toLayout(x, y);
        if (recorded != null) {
            recorded.to(at.x() - moveX, at.y() - moveY);
            outlineLayer.redraw();
            return;
        }
        float dx = Math.round(at.x() - moveX);
        float dy = Math.round(at.y() - moveY);
        if (snaps(dx, dy)) {
            var snapped = snapping.move(snapBox, at.x() - moveX, at.y() - moveY, snapReach());
            dx = snapped.dx();
            dy = snapped.dy();
        }
        outlineLayer.redraw();
        if (dx == movedX && dy == movedY) return;
        movedX = dx;
        movedY = dy;
        alone = null;
        List<dev.sixik.unigui.xaml.edit.Edit> edits = new java.util.ArrayList<>();
        origins.forEach((moved, origin) ->
                edits.addAll(dev.sixik.unigui.xaml.edit.Anchoring.moveEdits(session, moved, origin, movedX, movedY)));
        if (!edits.isEmpty()) session.apply(dev.sixik.unigui.xaml.edit.Edits.group("Move", edits), gesture);
    }

    void endMove() {
        moving = false;
        endSnapping();
        Recorded done = recorded;
        recorded = null;
        if (done != null) done.commit();
    }

    private void hoverAt(float x, float y) {
        EditorSession session = session().orElse(null);
        if (session == null || preview == null) return;
        var at = toLayout(x, y);
        hover().set(preview.pick(session.document(), at.x(), at.y()).orElse(null));
    }

    /**
     * @return виджет предпросмотра под наведённым узлом (из любой панели) или {@code null}
     */
    Widget hoveredWidget() {
        UiNode node = hover().node();
        return preview == null || node == null ? null : preview.widgetOf(node).orElse(null);
    }

    /**
     * Выбирает узел под точкой щелчка.
     */
    void pick(float x, float y) {
        EditorSession session = session().orElse(null);
        if (session == null || preview == null) return;
        var at = toLayout(x, y);
        preview.pick(session.document(), at.x(), at.y()).ifPresent(session::select);
    }

    /**
     * @return виджет предпросмотра, созданный из выбранного узла, или {@code null}
     */
    Widget selectedWidget() {
        if (preview == null) return null;
        return session().flatMap(EditorSession::selected).flatMap(preview::widgetOf).orElse(null);
    }

    /**
     * @return текущий корень предпросмотра или {@code null}
     */
    Widget previewRoot() {
        return preview == null ? null : preview.root();
    }

    private void closePreview() {
        if (preview != null) preview.close();
        preview = null;
        componentView.preview(null);
    }

    /**
     * Предпросмотр нужного вида для документа; прежний закрывается, если вид сменился.
     */
    private void ensurePreview(EditorSession session) {
        boolean wantsComponent = isComponent(session.document());
        if (preview != null && preview.component() == wantsComponent) return;
        closePreview();
        shown = null;
        holder.clearChildren();
        holder.applyQueuedMutations();
        if (wantsComponent) {
            ComponentPreview component = new ComponentPreview(session.schema(), previewOptions).still();
            component.onEvent(line -> componentView.changed());
            component.trace().onChange(componentView::changed);
            component.debugger().onChange(componentView::changed);
            preview = new Shown() {
                @Override
                public Preview.Result show(UiDocument document) {
                    return component.show(document);
                }

                @Override
                public Widget root() {
                    return component.root().orElse(null);
                }

                @Override
                public Optional<Widget> widgetOf(UiNode node) {
                    return component.widgetOf(node);
                }

                @Override
                public Optional<UiNode> pick(UiDocument document, float x, float y) {
                    return component.pick(document, x, y);
                }

                @Override
                public boolean component() {
                    return true;
                }

                @Override
                public Optional<LoadedScreen<Widget>> screen() {
                    return component.screen();
                }

                @Override
                public void close() {
                    component.close();
                }
            };
            componentView.preview(component);
        } else {
            // Чертёж пересобирается на каждой правке: печать его графов засоряла бы лог игры.
            Preview screen = new Preview(session.schema(), previewOptions.print(line -> {
            }));
            preview = new Shown() {
                @Override
                public Preview.Result show(UiDocument document) {
                    return screen.show(document);
                }

                @Override
                public Widget root() {
                    return screen.root().orElse(null);
                }

                @Override
                public Optional<Widget> widgetOf(UiNode node) {
                    return screen.widgetOf(node);
                }

                @Override
                public Optional<UiNode> pick(UiDocument document, float x, float y) {
                    return screen.pick(document, x, y);
                }

                @Override
                public boolean component() {
                    return false;
                }

                @Override
                public Optional<LoadedScreen<Widget>> screen() {
                    return screen.screen();
                }

                @Override
                public void close() {
                    screen.close();
                }
            };
        }
    }

    private void reload() {
        EditorSession session = session().orElse(null);
        if (session == null) {
            previewError = "";
            showStatus();
            return;
        }
        ensurePreview(session);
        Preview.Result result = preview.show(session.document());
        if (result.shown()) {
            Shown current = preview;
            session.layoutPreview(node -> current.widgetOf(node).orElse(null), previewOptions.bindingContext());
        } else session.clearLayoutPreview();
        String error = result.shown() ? "" : result.message();
        // Предпросмотр пересобирается на каждую правку: одна и та же ошибка пишется один раз.
        if (!error.isEmpty() && !error.equals(previewError)) {
            componentView.log().add(OutputLog.Kind.ERROR, sourceName(session), error, "");
        }
        previewError = error;
        if (measureScreen()) applyScreen(); // у экрана сменился собственный масштаб
        showStatus();
        // Кадр переживает пересборку: иначе после каждой записанной правки виджет прыгал бы в обычный вид.
        componentView.preview().ifPresent(componentView.animation()::pose);
        Widget root = preview.root();
        if (root != shown) {
            holder.clearChildren();
            if (root != null) holder.addChild(root);
            holder.applyQueuedMutations();
            shown = root;
        }
        componentView.changed();
    }

    /**
     * Что именно показывает панель: экран или компонент. Различие скрыто за одним набором операций.
     */
    private interface Shown extends AutoCloseable {
        Preview.Result show(UiDocument document);

        Widget root();

        Optional<Widget> widgetOf(UiNode node);

        Optional<UiNode> pick(UiDocument document, float x, float y);

        boolean component();

        /**
         * Экран с его собственными настройками масштаба.
         */
        Optional<LoadedScreen<Widget>> screen();

        @Override
        void close();
    }

    /**
     * Маркер рамки выбора.
     *
     * @param horizontal {@code -1} левая сторона, {@code 1} правая, {@code 0} середина
     * @param vertical   {@code -1} верхняя сторона, {@code 1} нижняя, {@code 0} середина
     */
    private record Handle(int horizontal, int vertical) {
        private float x(RectView bounds) {
            return bounds.x() + bounds.width() * (horizontal + 1) * 0.5f;
        }

        private float y(RectView bounds) {
            return bounds.y() + bounds.height() * (vertical + 1) * 0.5f;
        }

        private MouseCursor cursor() {
            if (horizontal == 0) return MouseCursor.RESIZE_VERTICAL;
            if (vertical == 0) return MouseCursor.RESIZE_HORIZONTAL;
            return horizontal == vertical ? MouseCursor.RESIZE_NWSE : MouseCursor.RESIZE_NESW;
        }
    }

    /**
     * Рамка, которой обводят несколько виджетов; выбранное до неё остаётся, если её начали с Ctrl или Shift.
     */
    private static final class Marquee {
        private final float startX;
        private final float startY;
        private final List<UiNode> kept;
        private float x;
        private float y;
        private boolean moved;

        private Marquee(float x, float y, List<UiNode> kept) {
            this.startX = this.x = x;
            this.startY = this.y = y;
            this.kept = kept;
        }

        private RectView area() {
            return new dev.sixik.unigui.api.math.MutableRect(Math.min(startX, x), Math.min(startY, y),
                    Math.abs(x - startX), Math.abs(y - startY));
        }
    }

    /**
     * Перенос виджета при записи: показывается сразу, а ключи X и Y ставятся одним шагом, когда виджет отпустят.
     */
    private static final class Recorded {
        private final AnimationRecorder recorder;
        private final UiNode node;
        private final dev.sixik.unigui.impl.widget.WidgetBase widget;
        private final float startX;
        private final float startY;
        private float x;
        private float y;

        private Recorded(AnimationRecorder recorder, UiNode node, dev.sixik.unigui.impl.widget.WidgetBase widget) {
            this.recorder = recorder;
            this.node = node;
            this.widget = widget;
            this.startX = x = widget.transform().position().x();
            this.startY = y = widget.transform().position().y();
        }

        private static Recorded start(EditorSession session, ComponentView view, UiNode node, Widget widget) {
            AnimationRecorder recorder = new AnimationRecorder(session, view.animation());
            return widget instanceof dev.sixik.unigui.impl.widget.WidgetBase base && recorder.property(node, "x").isPresent()
                    && recorder.property(node, "y").isPresent() ? new Recorded(recorder, node, base) : null;
        }

        private void to(float dx, float dy) {
            x = startX + Math.round(dx);
            y = startY + Math.round(dy);
            widget.transform().position().set(x, y);
        }

        private void commit() {
            java.util.Map<String, String> values = new java.util.LinkedHashMap<>();
            if (x != startX) values.put("x", dev.sixik.unigui.xaml.animation.AnimationEdits.number(x));
            if (y != startY) values.put("y", dev.sixik.unigui.xaml.animation.AnimationEdits.number(y));
            if (!values.isEmpty()) recorder.record(node, values);
        }
    }


}

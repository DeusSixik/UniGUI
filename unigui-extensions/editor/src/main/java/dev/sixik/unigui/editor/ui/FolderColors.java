package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.layout.Justify;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editor.style.FlatField;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.LinearBox;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.WindowWidget;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.xaml.edit.ValueEditing;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Окно цвета папки, как «Set Color» в Unreal: щелчок по готовому цвету сразу красит папку, свой цвет набирается
 * записью {@code #RRGGBB} или берётся из палитры, «Clear» возвращает обычный цвет.
 *
 * <p>Идентификаторы {@code folderColor}, {@code folderColor.preset.<n>}, {@code folderColor.hex},
 * {@code folderColor.pick}, {@code folderColor.clear}, {@code folderColor.cancel}, {@code folderColor.accept}
 * стабильны для тестов.</p>
 */
final class FolderColors extends LinearBox {
    /**
     * Готовые цвета: насыщенные, но не кричащие на тёмном фоне.
     */
    static final List<String> PRESETS = List.of("#E5534B", "#E8833A", "#D9B43B", "#3FB950", "#2EA39A", "#39A5DC",
            "#4C7FE0", "#A371F7", "#DB61A2", "#A0785A", "#8B949E", "#E6EDF3");
    private static final float WIDTH = 286.0f;
    private static final float HEIGHT = 124.0f;
    private static final float SWATCH = 18.0f;

    private final EditorContext context;
    private final Consumer<String> applier;
    private final FlatField hex;
    private final ToolButton accept;
    private final WindowWidget window;

    /**
     * @param title   что красится
     * @param current нынешний цвет или {@code null}
     * @param applier получает {@code #RRGGBB} или {@code null} — обычный цвет
     */
    private FolderColors(EditorContext context, String title, String current, Consumer<String> applier) {
        super(Orientation.VERTICAL);
        this.context = context;
        this.applier = applier;
        spacing(6.0f);
        layout(style -> style.sizePercent(100.0f, 100.0f));

        HBox presets = new HBox();
        presets.spacing(4.0f);
        presets.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).flexWrap(dev.sixik.unigui.api.layout.FlexWrap.WRAP)
                .rowGap(4.0f));
        for (int i = 0; i < PRESETS.size(); i++) {
            String color = PRESETS.get(i);
            Button swatch = swatch(color, color.equalsIgnoreCase(current));
            swatch.id("folderColor.preset." + i);
            swatch.onClick(click -> apply(color));
            presets.addChild(swatch);
        }
        presets.applyQueuedMutations();

        hex = new FlatField(current == null ? "" : current, next -> {
        }).boxed();
        hex.id("folderColor.hex");
        hex.layout(style -> style.width(90.0f).flexShrink(0.0f));
        hex.on(KeyPressedEvent.TYPE, event -> {
            if (event.keyCode() == KeyCodes.ENTER || event.keyCode() == KeyCodes.KEYPAD_ENTER) applyTyped();
            if (event.keyCode() == KeyCodes.ESCAPE) close();
        });
        HBox custom = new HBox();
        custom.spacing(4.0f);
        custom.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).alignItems(Align.CENTER));
        Label customLabel = EditorStyles.label("Custom");
        customLabel.layout(style -> style.width(50.0f).flexShrink(0.0f));
        custom.addChild(customLabel);
        custom.addChild(hex);
        custom.addChild(new ColorSwatch("folderColor.pick", hex, current).widget());
        custom.applyQueuedMutations();

        accept = new ToolButton(null, "Apply", ToolButton.Variant.SOLID);
        accept.id("folderColor.accept");
        accept.onClick(click -> applyTyped());
        accept.availableWhen(() -> opaque(hex.text().trim()) != null);
        ToolButton clear = new ToolButton(null, "Clear", ToolButton.Variant.GHOST);
        clear.id("folderColor.clear");
        clear.onClick(click -> apply(null));
        ToolButton cancel = new ToolButton(null, "Cancel", ToolButton.Variant.GHOST);
        cancel.id("folderColor.cancel");
        cancel.onClick(click -> close());
        HBox buttons = new HBox();
        buttons.spacing(6.0f);
        buttons.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).alignItems(Align.CENTER)
                .justifyContent(Justify.END));
        buttons.addChild(clear);
        buttons.addChild(cancel);
        buttons.addChild(accept);
        buttons.applyQueuedMutations();

        Label spacer = new Label("");
        spacer.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f));
        addChild(presets);
        addChild(custom);
        addChild(spacer);
        addChild(buttons);
        applyQueuedMutations();

        window = new WindowWidget(title, this).dockable(false).fixedModal(true).resizable(false)
                .closeButtonVisible(false);
        window.id("folderColor");
        window.layout(style -> style.size(WIDTH, HEIGHT));
        window.background().set(EditorStyles.BG_WINDOW);
    }

    /**
     * Открывает окно поверх редактора.
     *
     * @param context контекст редактора
     * @param title   заголовок: какие папки красятся
     * @param current нынешний цвет или {@code null}
     * @param applier получает {@code #RRGGBB} или {@code null}
     */
    static void open(EditorContext context, String title, String current, Consumer<String> applier) {
        FolderColors colors = new FolderColors(context, title, current, applier);
        OverlayLayer overlay = context.require(OverlayLayer.class);
        overlay.addOverlay(colors.window);
        overlay.applyQueuedMutations();
        colors.window.openModal();
        colors.center();
    }

    /**
     * @param hex {@code #RRGGBB}
     * @return цвет
     */
    static MutableColor color(String hex) {
        int rgb = Integer.parseInt(hex.substring(1), 16);
        return MutableColor.rgba255((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, 255);
    }

    /**
     * Квадрат с цветом; выбранный обведён.
     */
    private static Button swatch(String hex, boolean current) {
        ColorView fill = color(hex);
        Button swatch = new Button("");
        swatch.themeEnabled(false);
        swatch.focusRingVisible(false);
        swatch.focusable(false);
        swatch.layout(style -> style.size(SWATCH, SWATCH).flexShrink(0.0f));
        swatch.renderer(WidgetRender.of(Button.class, (draw, button) -> {
            RectView b = button.layoutBounds();
            draw.roundedRectFilled(b.x(), b.y(), b.width(), b.height(), 3.0f, fill);
            if (current || button.hovered()) {
                draw.roundedRectStroke(b.x() - 1.0f, b.y() - 1.0f, b.width() + 2.0f, b.height() + 2.0f, 4.0f,
                        EditorStyles.TEXT_BOLD, 1.0f);
            }
        }));
        return swatch;
    }

    /**
     * Запись из палитры может прийти с прозрачностью: у папки её нет.
     */
    static String opaque(String text) {
        if (text == null || text.isBlank()) return null;
        try {
            ValueEditing.ColorValue value = ValueEditing.ColorValue.parse(text);
            return String.format("#%02X%02X%02X", value.red(), value.green(), value.blue());
        } catch (IllegalArgumentException notAColor) {
            return null;
        }
    }

    @Override
    public void tick(FrameContext frame) {
        super.tick(frame);
        if (window.opened()) center();
    }

    private void center() {
        RectView area = context.require(OverlayLayer.class).layoutBounds();
        window.position(Math.max(0.0f, (area.width() - WIDTH) * 0.5f), Math.max(0.0f, (area.height() - HEIGHT) * 0.4f));
    }

    private void applyTyped() {
        String color = opaque(hex.text().trim());
        if (color != null) apply(color);
    }

    private void apply(String color) {
        close();
        applier.accept(color == null ? null : color.toUpperCase(Locale.ROOT));
    }

    private void close() {
        window.close();
        context.require(OverlayLayer.class).removeOverlay(window);
    }
}

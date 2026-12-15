package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.layout.Justify;
import dev.sixik.unigui.api.math.RectView;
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
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;

/**
 * Настройки пака: пространство имён, имя, версия, описание. Пространство имён — идентификатор пака: экраны открываются
 * как {@code пространство:экран}, другие паки берут его текстуры как {@code пространство:путь}. Смена записывается одной
 * правкой проекта, её отменяет Undo в Content Browser.
 *
 * <p>Идентификаторы {@code pack.namespace}, {@code pack.name}, {@code pack.version}, {@code pack.description},
 * {@code pack.problem}, {@code pack.accept}, {@code pack.cancel} стабильны для тестов.</p>
 */
final class PackSettings extends LinearBox {
    private static final float WIDTH = 340.0f;
    private static final float HEIGHT = 250.0f;

    private final EditorContext context;
    /**
     * Применяет паспорт; возвращает причину отказа или пустую строку.
     */
    private final java.util.function.Function<PackManifest, String> applier;
    private final FlatField namespace;
    private final FlatField name;
    private final FlatField version;
    private final FlatField description;
    private final Label problem = EditorStyles.caption("");
    private final ToolButton accept;
    private final WindowWidget window;

    private PackSettings(EditorContext context, String title, String action, PackManifest manifest,
                         java.util.function.Function<PackManifest, String> applier) {
        super(Orientation.VERTICAL);
        this.context = context;
        this.applier = applier;
        accept = new ToolButton(null, action, ToolButton.Variant.SOLID);
        spacing(4.0f);
        layout(style -> style.sizePercent(100.0f, 100.0f));
        namespace = field("pack.namespace", manifest.id());
        name = field("pack.name", manifest.name());
        version = field("pack.version", manifest.version());
        description = field("pack.description", manifest.description());
        problem.id("pack.problem");
        problem.color(EditorStyles.ERROR_RED);
        problem.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f));

        HBox buttons = new HBox();
        buttons.spacing(6.0f);
        buttons.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).alignItems(Align.CENTER)
                .justifyContent(Justify.END));
        ToolButton cancel = new ToolButton(null, "Cancel", ToolButton.Variant.GHOST);
        cancel.id("pack.cancel");
        cancel.onClick(click -> close());
        accept.id("pack.accept");
        accept.onClick(click -> apply());
        buttons.addChild(cancel);
        buttons.addChild(accept);

        addChild(EditorStyles.label("Namespace (pack id): screens open as namespace:screen"));
        addChild(namespace);
        addChild(EditorStyles.label("Name"));
        addChild(name);
        addChild(EditorStyles.label("Version"));
        addChild(version);
        addChild(EditorStyles.label("Description"));
        addChild(description);
        addChild(problem);
        addChild(buttons);
        applyQueuedMutations();

        window = new WindowWidget(title, this).dockable(false).fixedModal(true).resizable(false)
                .closeButtonVisible(false);
        window.id("pack");
        window.layout(style -> style.size(WIDTH, HEIGHT));
        window.background().set(EditorStyles.BG_WINDOW);
        check();
    }

    /**
     * Открывает настройки пака поверх редактора.
     *
     * @param context контекст редактора
     * @param project проект
     */
    static void open(EditorContext context, Project project) {
        open(context, "Pack Settings", "Apply", project.manifest(), next -> {
            if (!next.equals(project.manifest())) project.manifest(next);
            return "";
        });
    }

    /**
     * Открывает окно паспорта пака с своим действием: так же спрашивается паспорт нового проекта.
     *
     * @param context  контекст редактора
     * @param title    заголовок окна
     * @param action   надпись кнопки
     * @param manifest начальные значения
     * @param applier  применяет паспорт; возвращает причину отказа или пустую строку, и тогда окно закрывается
     */
    static void open(EditorContext context, String title, String action, PackManifest manifest,
                     java.util.function.Function<PackManifest, String> applier) {
        PackSettings settings = new PackSettings(context, title, action, manifest, applier);
        OverlayLayer overlay = context.require(OverlayLayer.class);
        overlay.addOverlay(settings.window);
        overlay.applyQueuedMutations();
        settings.window.openModal();
        settings.namespace.beginEdit();
        settings.namespace.selectAll();
        settings.center();
    }

    private FlatField field(String id, String text) {
        FlatField field = new FlatField(text, next -> {
        }).boxed();
        field.id(id);
        field.layout(style -> style.widthPercent(100.0f).flexGrow(0.0f).flexShrink(0.0f));
        field.onTextChanged(event -> check());
        field.on(KeyPressedEvent.TYPE, event -> {
            if (event.keyCode() == KeyCodes.ENTER || event.keyCode() == KeyCodes.KEYPAD_ENTER) apply();
            if (event.keyCode() == KeyCodes.ESCAPE) close();
        });
        return field;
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

    /**
     * @return причина, по которой применить нельзя, или пустая строка
     */
    private String reason() {
        String id = namespace.text().trim();
        if (!PackManifest.validId(id)) {
            return "The namespace uses lowercase letters, digits and _ . - and starts with a letter or digit.";
        }
        if (version.text().isBlank()) return "The version must not be empty.";
        return "";
    }

    private void check() {
        String reason = reason();
        problem.text(reason);
        accept.enabled(reason.isEmpty());
    }

    private void apply() {
        if (!reason().isEmpty()) return;
        PackManifest next = new PackManifest(namespace.text().trim(), version.text().trim(), name.text().trim(),
                description.text().trim());
        String reason = applier.apply(next);
        if (reason.isEmpty()) close();
        else problem.text(reason);
    }

    private void close() {
        window.close();
        context.require(OverlayLayer.class).removeOverlay(window);
    }
}

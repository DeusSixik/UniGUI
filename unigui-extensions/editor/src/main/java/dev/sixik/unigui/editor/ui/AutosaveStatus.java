package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.layout.Justify;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.LinearBox;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.WindowWidget;
import dev.sixik.unigui.xaml.project.ProjectAutosave;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Подпись в строке состояния: когда записана резервная копия. Виджет есть в окне всегда, поэтому он же ведёт
 * автосохранение по кадрам, дописывает копию при закрытии окна и спрашивает о копии прошлого сеанса.
 */
final class AutosaveStatus extends LinearBox {
    private static final float WIDTH = 320.0f;
    private static final float HEIGHT = 132.0f;
    /**
     * Больше имён файлов вопрос не перечисляет.
     */
    private static final int SHOWN = 3;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ENGLISH);

    private final EditorContext context;
    private final ProjectAutosave autosave;
    private final Runnable restored;
    private final Label label = EditorStyles.caption("");
    private WindowWidget question;
    private Instant shownTime;
    private String shownFailure = "";

    /**
     * @param context  контекст редактора
     * @param autosave автосохранение проекта
     * @param restored вызывается, когда в проект вернули правки из копии
     */
    AutosaveStatus(EditorContext context, ProjectAutosave autosave, Runnable restored) {
        super(Orientation.HORIZONTAL);
        this.context = context;
        this.autosave = autosave;
        this.restored = restored;
        label.id("status.autosave");
        layout(style -> style.flexShrink(0.0f).alignItems(Align.CENTER));
        addChild(label);
    }

    private static String files(List<String> names) {
        if (names.isEmpty()) return "Project settings changed.";
        String shown = String.join(", ", names.subList(0, Math.min(SHOWN, names.size())));
        return "Changed: " + shown + (names.size() > SHOWN ? " and " + (names.size() - SHOWN) + " more" : "") + ".";
    }

    private static String format(Instant time) {
        ZonedDateTime local = time.atZone(ZoneId.systemDefault());
        return local.toLocalDate().equals(LocalDate.now()) ? "at " + TIME.format(local) : "on " + DATE.format(local);
    }

    @Override
    public void tick(FrameContext frame) {
        super.tick(frame);
        if (question == null && autosave.recovery().isPresent()) ask(autosave.recovery().get());
        if (question != null && question.opened()) center();
        autosave.tick(frame.deltaSeconds());
        Instant time = autosave.written().orElse(null);
        String failure = autosave.failure();
        if (Objects.equals(time, shownTime) && failure.equals(shownFailure)) return;
        shownTime = time;
        shownFailure = failure;
        label.color(failure.isEmpty() ? EditorStyles.TEXT_MUTED : EditorStyles.ERROR_RED);
        label.text(!failure.isEmpty() ? failure : time == null ? "" : "Backup " + format(time));
    }

    @Override
    public void dispose() {
        autosave.flush();
        super.dispose();
    }

    private void ask(ProjectAutosave.Recovery recovery) {
        VBox body = new VBox();
        body.spacing(6.0f);
        body.layout(style -> style.sizePercent(100.0f, 100.0f));
        Label text = EditorStyles.label("The editor was closed with unsaved changes. The backup was made "
                + format(recovery.time()) + ".");
        text.wrap(true);
        text.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f));
        Label files = EditorStyles.caption(files(recovery.files()));
        files.id("recovery.files");
        files.wrap(true);
        files.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f));
        HBox buttons = new HBox();
        buttons.spacing(6.0f);
        buttons.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).alignItems(Align.CENTER)
                .justifyContent(Justify.END));
        buttons.addChild(answer("recovery.discard", "Discard", ToolButton.Variant.GHOST, autosave::discard));
        buttons.addChild(answer("recovery.restore", "Restore", ToolButton.Variant.SOLID, () -> {
            autosave.restore();
            restored.run();
        }));
        body.addChild(text);
        body.addChild(files);
        body.addChild(buttons);
        body.applyQueuedMutations();

        OverlayLayer overlay = context.require(OverlayLayer.class);
        question = new WindowWidget("Restore Unsaved Changes", body).dockable(false).fixedModal(true).resizable(false)
                .closeButtonVisible(false);
        question.id("recovery");
        question.layout(style -> style.size(WIDTH, HEIGHT));
        question.background().set(EditorStyles.BG_WINDOW);
        overlay.addOverlay(question);
        overlay.applyQueuedMutations();
        question.openModal();
    }

    /**
     * На первом кадре размер окна ещё не известен, а потом его могут изменить.
     */
    private void center() {
        RectView window = context.require(OverlayLayer.class).layoutBounds();
        question.position(Math.max(0.0f, (window.width() - WIDTH) * 0.5f), Math.max(0.0f, (window.height() - HEIGHT) * 0.4f));
    }

    private ToolButton answer(String id, String title, ToolButton.Variant variant, Runnable action) {
        ToolButton button = new ToolButton(null, title, variant);
        button.id(id);
        button.onClick(click -> {
            question.close();
            context.require(OverlayLayer.class).removeOverlay(question);
            action.run();
        });
        return button;
    }
}

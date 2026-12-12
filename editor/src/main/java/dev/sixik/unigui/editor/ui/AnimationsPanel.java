package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editor.style.FlatField;
import dev.sixik.unigui.editor.style.SectionHeader;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.editorkit.EditorWorkspace;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.ScrollView;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.animation.AnimationDefinition;
import dev.sixik.unigui.xaml.animation.AnimationEdits;
import dev.sixik.unigui.xaml.animation.Curves;
import dev.sixik.unigui.xaml.component.Renames;
import dev.sixik.unigui.xaml.component.WidgetRoot;
import dev.sixik.unigui.xaml.component.WidgetVariables;
import dev.sixik.unigui.xaml.edit.Edit;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.SessionChange;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Панель анимаций: слева список, справа шкала времени выбранной анимации с дорожками и ключами. При включённой записи
 * правка свойства в инспекторе и перенос виджета в предпросмотре ставят ключ в том месте, где стоит бегунок.
 */
final class AnimationsPanel extends SessionPanel {
    static final String ID = "animations";
    /** Свойства, которыми чаще всего оживляют интерфейс; остальным ключ ставят прямо из строки инспектора. */
    private static final List<String> COMMON = List.of("opacity", "x", "y", "scale", "rotation", "width", "height",
            "margin", "background", "color", "visibility");

    private final ComponentView componentView;
    private final AnimationView view;
    private final VBox list = new VBox();
    private final VBox editor = new VBox();
    private final HBox keyBar = new HBox();
    private final Label hint = EditorStyles.caption("");
    private final Label length = EditorStyles.caption("");
    private final Label problem = new Label("");
    private final ToolButton play = new ToolButton(EditorIcons.PLAY, "Play");
    private final ToolButton back = new ToolButton(EditorIcons.PLAY_BACK, "Play backwards");
    private final ToolButton loop = new ToolButton(EditorIcons.LOOP, "Loop");
    private final ToolButton record = new ToolButton(EditorIcons.BREAKPOINT, "Record", ToolButton.Variant.SOLID);
    private final FlatField moment = new FlatField("0", this::typedTime).boxed();
    private AnimationTimeline timeline;
    private HBox toolbar;
    private String renaming = "";
    /** Куда идёт время: {@code 1}, {@code -1} или {@code 0}, если стоит. */
    private int direction;
    private boolean looping;
    /** Точное время проигрывания: шкала хранит миллисекунды, а кадр бывает короче. */
    private float position;

    AnimationsPanel(ComponentView componentView) {
        this.componentView = componentView;
        this.view = componentView.animation();
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String title() {
        return "Animations";
    }

    @Override
    public UiIcon icon() {
        return EditorIcons.ANIMATION;
    }

    @Override
    public EditorWorkspace.Slot slot() {
        return EditorWorkspace.Slot.BOTTOM;
    }

    /** Ведёт время анимации вместе с кадрами окна. */
    private final class Clock extends WidgetBase {
        private Clock() {
            layout(style -> style.size(0.0f, 0.0f).flexShrink(0.0f));
        }

        @Override
        public void tick(FrameContext frame) {
            super.tick(frame);
            advance(frame.deltaSeconds());
        }
    }

    @Override
    protected Widget build(EditorContext editorContext) {
        timeline = new AnimationTimeline(view, new TimelineActions());

        VBox left = new VBox();
        left.layout(style -> style.width(150.0f).heightPercent(100.0f).flexShrink(0.0f));
        HBox header = new HBox();
        header.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).margin(0.0f, 0.0f, 0.0f, 1.0f));
        SectionHeader title = new SectionHeader("ANIMATIONS").banner();
        title.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f));
        ToolButton add = new ToolButton(EditorIcons.PLUS, "Add").variant(ToolButton.Variant.BANNER);
        add.id("animations.add");
        add.onClick(click -> add());
        header.addChild(title);
        header.addChild(add);
        header.applyQueuedMutations();
        list.layout(style -> style.widthPercent(100.0f));
        ScrollView scroll = new ScrollView(list);
        EditorStyles.styleScroll(scroll);
        scroll.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f).flexShrink(1.0f));
        left.addChild(header);
        left.addChild(scroll);
        left.applyQueuedMutations();

        editor.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f).heightPercent(100.0f)
                .margin(1.0f, 0.0f, 0.0f, 0.0f));
        hint.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).margin(10.0f, 6.0f));
        problem.color(EditorStyles.ERROR_RED);
        problem.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).margin(10.0f, 2.0f));
        toolbar = toolbar();
        editor.addChild(toolbar);
        editor.addChild(timeline.widget());
        editor.addChild(hint);
        editor.addChild(problem);
        editor.applyQueuedMutations();

        HBox root = new HBox();
        root.layout(style -> style.sizePercent(100.0f, 100.0f));
        root.addChild(left);
        root.addChild(editor);
        root.addChild(new Clock());
        root.applyQueuedMutations();
        view.subscribe(this::animation);
        return root;
    }

    private HBox toolbar() {
        HBox bar = new HBox();
        bar.spacing(3.0f);
        bar.layout(style -> style.widthPercent(100.0f).height(24.0f).flexShrink(0.0f).padding(4.0f, 2.0f)
                .alignItems(Align.CENTER));
        ToolButton start = new ToolButton(EditorIcons.TO_START, "To start");
        start.id("animations.start");
        start.onClick(click -> seek(0.0f));
        back.id("animations.back");
        back.onClick(click -> play(-1));
        play.id("animations.play");
        play.onClick(click -> play(1));
        loop.id("animations.loop");
        loop.onClick(click -> {
            looping = !looping;
            loop.active(looping);
        });
        record.id("animations.record");
        record.onClick(click -> {
            stop();
            view.recording(!view.recording());
        });
        moment.id("animations.time");
        moment.layout(style -> style.width(40.0f).flexGrow(0.0f).flexShrink(0.0f));
        length.layout(style -> style.flexShrink(0.0f).margin(0.0f, 0.0f, 2.0f, 0.0f));
        ToolButton track = new ToolButton(EditorIcons.PLUS, "Add a track for the selected widget");
        track.id("animations.track");
        track.availableWhen(() -> !trackMenu().isEmpty());
        track.onClick(click -> {
            var bounds = track.layoutBounds();
            ContextMenus.open(context(), bounds.x(), bounds.y() + bounds.height() + 2.0f, trackMenu());
        });
        keyBar.spacing(3.0f);
        keyBar.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f).alignItems(Align.CENTER));
        for (Widget item : List.of(start, back, play, loop, record, moment, length, track, keyBar)) {
            bar.addChild(item);
        }
        bar.applyQueuedMutations();
        return bar;
    }

    // ------------------------------------------------------------------ документ → панель

    @Override
    protected void bound(EditorSession next) {
        direction = 0;
        renaming = "";
        refresh();
    }

    @Override
    protected void changed(EditorSession current, SessionChange change) {
        switch (change.kind()) {
            case DOCUMENT_CHANGED, REVERTED -> {
                if (view.active() && shown().isEmpty()) view.select(""); // удалили или отменили добавление
                refresh();
            }
            case SELECTION_CHANGED -> refreshHint();
            default -> { }
        }
    }

    private void animation(AnimationView.Change change) {
        if (change == AnimationView.Change.ANIMATION) {
            direction = 0;
            timeline.selected(null);
            refresh();
            return;
        }
        refreshTime();
        if (change == AnimationView.Change.MODE) refreshHint();
    }

    /** Правимая анимация, пока она есть в документе. */
    private Optional<AnimationDefinition> shown() {
        return session().flatMap(session -> AnimationEdits.find(session.document().root(), view.name()));
    }

    private void refresh() {
        EditorSession session = session().orElse(null);
        List<AnimationDefinition> all = session == null ? List.of() : AnimationEdits.all(session.document().root());
        list.clearChildren();
        for (AnimationDefinition animation : all) list.addChild(row(session, animation));
        list.applyQueuedMutations();
        shown().ifPresent(timeline::show);
        refreshKey();
        refreshTime();
        refreshHint();
    }

    private Widget row(EditorSession session, AnimationDefinition animation) {
        String name = animation.name();
        if (name.equals(renaming)) {
            FlatField field = new FlatField(name, next -> renamed(session, name, next)).boxed().reportUnchanged();
            field.id("animations.name");
            field.layout(style -> style.widthPercent(100.0f).height(ContractRow.HEIGHT).flexShrink(0.0f)
                    .margin(10.0f, 0.0f, 4.0f, 0.0f));
            field.beginEdit();
            return field;
        }
        ContractRow row = new ContractRow(name, EditorIcons.ANIMATION, AnimationEdits.number(animation.duration()) + " s", null);
        row.id("animations.item." + name);
        row.selected(name.equals(view.name()));
        row.onClick(click -> view.select(name.equals(view.name()) ? "" : name));
        ContextMenus.onSecondaryClick(row, context(), () -> menu(name));
        return row;
    }

    private void refreshTime() {
        boolean moving = view.moving();
        if (!moving) {
            // Поле могло остаться в фокусе: повторная запись того же времени ничего не меняет.
            moment.text(AnimationEdits.number(view.time()));
        }
        play.icon(direction > 0 ? EditorIcons.STOP : EditorIcons.PLAY);
        back.icon(direction < 0 ? EditorIcons.STOP : EditorIcons.PLAY_BACK);
        record.iconColor(view.recording() ? EditorStyles.TEXT_BOLD : EditorStyles.ERROR_RED);
        record.variant(view.recording() ? ToolButton.Variant.ACCENT : ToolButton.Variant.SOLID);
        timeline.redraw();
    }

    private void refreshHint() {
        AnimationDefinition animation = shown().orElse(null);
        show(toolbar, animation != null);
        show((WidgetBase) timeline.widget(), animation != null && !animation.tracks().isEmpty());
        length.text(animation == null ? "" : "/ " + AnimationEdits.number(animation.duration()) + " s");
        String text = "";
        if (session().isEmpty()) {
            text = "No document";
        } else if (animation == null) {
            text = AnimationEdits.all(session().get().document().root()).isEmpty()
                    ? "Press + to add an animation: a window that fades in, a button that reacts to the cursor."
                    : "Select an animation to edit it.";
        } else if (animation.tracks().isEmpty()) {
            text = view.recording() ? "Select a widget and change a property in the Inspector: the change becomes a key."
                    : "Press Record and change a property in the Inspector, or add a track for the selected widget.";
        }
        hint.text(text);
        show(hint, !text.isEmpty());
    }

    private static void show(WidgetBase widget, boolean value) {
        widget.visibility(value ? Visibility.VISIBLE : Visibility.COLLAPSED);
    }

    /** Значение и кривая выбранного ключа. */
    private void refreshKey() {
        keyBar.clearChildren();
        AnimationTimeline.KeyRef ref = timeline.selected();
        AnimationDefinition.Key key = ref == null ? null : shown().flatMap(found -> found.track(ref.target(), ref.property()))
                .flatMap(track -> track.key(ref.time())).orElse(null);
        show(keyBar, key != null);
        if (key != null) {
            FlatField value = new FlatField(key.value(), next -> apply(AnimationEdits.setKey(root(), view.name(), ref.target(),
                    ref.property(), ref.time(), next))).boxed();
            value.id("animations.key.value");
            value.layout(style -> style.width(30.0f).flexGrow(1.0f).flexShrink(1.0f).maxWidth(120.0f));
            List<String> names = new ArrayList<>(Curves.names());
            if (!names.contains(key.easing())) names.add(key.easing());
            ComboBox easing = new ComboBox();
            easing.id("animations.key.easing");
            easing.items(names);
            easing.silentSelectedIndex(names.indexOf(key.easing()));
            EditorStyles.restyle(easing);
            easing.layout(style -> style.width(92.0f).flexShrink(0.0f));
            easing.onSelectionChanged(event -> {
                int index = easing.selectedIndex();
                if (index >= 0) apply(AnimationEdits.setEasing(root(), view.name(), ref.target(), ref.property(), ref.time(),
                        names.get(index)));
            });
            ToolButton delete = new ToolButton(EditorIcons.CLEAR, "Delete key");
            delete.id("animations.key.delete");
            delete.onClick(click -> deleteKey());
            keyBar.addChild(value);
            keyBar.addChild(easing);
            keyBar.addChild(delete);
        }
        keyBar.applyQueuedMutations();
    }

    // ------------------------------------------------------------------ список анимаций

    private UiNode root() {
        return session().orElseThrow().document().root();
    }

    /** Добавляет пустую анимацию и сразу просит для неё имя. */
    void add() {
        EditorSession session = session().orElse(null);
        if (session == null || !WidgetRoot.canHaveGraph(root())) return;
        String name = AnimationEdits.freshName(root(), "Animation");
        Edit edit = AnimationEdits.add(root(), name);
        // У обычного дерева раздел анимаций появляется вместе с обёрткой виджета, одним шагом отмены.
        boolean done = WidgetRoot.ensure(session, edit.label(), () -> session.apply(AnimationEdits.add(root(), name)));
        report(done);
        if (!done) return;
        renaming = name;
        view.select(name);
        refresh();
    }

    /**
     * @param name имя анимации
     * @return пункты меню её строки
     */
    List<ContextMenus.Entry> menu(String name) {
        return List.of(ContextMenus.Entry.of("Rename", () -> {
            renaming = name;
            refresh();
        }), ContextMenus.Entry.of("Duplicate", () -> {
            String copy = AnimationEdits.freshName(root(), name);
            if (apply(AnimationEdits.duplicate(root(), name, copy))) view.select(copy);
        }), ContextMenus.Entry.separator(), ContextMenus.Entry.of("Delete", () -> apply(AnimationEdits.remove(root(), name))));
    }

    private void renamed(EditorSession session, String name, String next) {
        renaming = "";
        report(rename(session, view, name, next));
        refresh();
    }

    /**
     * Переименовывает анимацию вместе с нодами графа. Правимая анимация остаётся на шкале в том же моменте.
     *
     * @param session сессия
     * @param view    правимая анимация
     * @param name    прежнее имя
     * @param next    новое имя
     * @return {@code true}, если переименована
     */
    static boolean rename(EditorSession session, AnimationView view, String name, String next) {
        boolean active = view.name().equals(name);
        float time = view.time();
        if (!Renames.animation(session, name, next)) return false;
        if (active && !name.equals(next)) view.show(next, time);
        return true;
    }

    private boolean apply(Edit edit) {
        boolean done = session().orElseThrow().apply(edit);
        report(done);
        return done;
    }

    private void report(boolean done) {
        String reason = "";
        if (!done) {
            var found = session().orElseThrow().diagnostics(EditorSession.Channel.EDIT);
            reason = found.isEmpty() ? "The edit was rejected" : found.get(0).message();
        }
        problem.text(reason);
        show(problem, !reason.isEmpty());
    }

    // ------------------------------------------------------------------ время

    private void typedTime(String text) {
        try {
            seek(Float.parseFloat(text.replace(',', '.')));
        } catch (NumberFormatException notANumber) {
            // поле вернётся к показанному моменту
        }
        refreshTime();
    }

    private void seek(float seconds) {
        stop();
        if (Float.isFinite(seconds)) view.time(seconds);
    }

    /**
     * Проигрывает анимацию в предпросмотре; повторное нажатие останавливает.
     *
     * @param next {@code 1} — вперёд, {@code -1} — назад
     */
    void play(int next) {
        float duration = shown().map(AnimationDefinition::duration).orElse(0.0f);
        boolean same = direction == next;
        stop();
        if (same || duration <= 0.0f) return;
        if (next > 0 && view.time() >= duration) view.time(0.0f);
        if (next < 0 && (view.time() <= 0.0f || view.time() > duration)) view.time(duration);
        position = view.time();
        direction = next;
        view.moving(true);
        refreshTime();
    }

    private void stop() {
        if (direction == 0) return;
        direction = 0;
        view.moving(false);
    }

    /**
     * Ведёт проигрывание предпросмотра.
     *
     * @param seconds прошедшее время
     */
    void advance(float seconds) {
        if (direction == 0) return;
        float duration = shown().map(AnimationDefinition::duration).orElse(0.0f);
        position += direction * seconds;
        boolean over = direction > 0 ? position >= duration : position <= 0.0f;
        if (over && looping && duration > 0.0f) {
            position = direction > 0 ? position % duration : duration - (-position % duration);
            over = false;
        }
        view.time(Math.min(duration, position));
        if (over) stop();
    }

    // ------------------------------------------------------------------ дорожки и ключи

    /** @return свойства выбранного виджета, которые можно добавить дорожкой */
    List<ContextMenus.Entry> trackMenu() {
        EditorSession session = session().orElse(null);
        UiNode node = session == null ? null : session.selected().orElse(null);
        return node == null ? List.of() : trackMenu(new AnimationRecorder(session, view), node);
    }

    private List<ContextMenus.Entry> trackMenu(AnimationRecorder recorder, UiNode node) {
        List<ContextMenus.Entry> entries = new ArrayList<>();
        for (String property : COMMON) {
            if (recorder.property(node, property).isEmpty() || recorder.track(node, property).isPresent()
                    || recorder.value(node, property).isEmpty()) continue;
            entries.add(ContextMenus.Entry.of(property, () -> report(recorder.toggle(node, property))));
        }
        return entries;
    }

    /**
     * Выбирает ключ: бегунок встаёт на него, а его виджет показывается в инспекторе.
     *
     * @param key ключ
     */
    void selectKey(AnimationTimeline.KeyRef key) {
        stop();
        timeline.selected(key);
        selectWidget(key.target());
        view.time(key.time());
        refreshKey();
    }

    /**
     * @param key ключ
     * @param to  новое время
     */
    void moveKey(AnimationTimeline.KeyRef key, float to) {
        if (!apply(AnimationEdits.moveKey(root(), view.name(), key.target(), key.property(), key.time(), to))) return;
        selectKey(new AnimationTimeline.KeyRef(key.target(), key.property(), AnimationEdits.round(to)));
    }

    /** Убирает выбранный ключ. */
    void deleteKey() {
        AnimationTimeline.KeyRef key = timeline.selected();
        if (key != null) apply(AnimationEdits.removeKey(root(), view.name(), key.target(), key.property(), key.time()));
    }

    private void selectWidget(String target) {
        session().ifPresent(session -> WidgetVariables.find(session.document().root(), target).ifPresent(session::select));
    }

    private final class TimelineActions implements AnimationTimeline.Actions {
        @Override
        public void scrubbing(boolean value) {
            stop();
            view.moving(value);
        }

        @Override
        public void seek(float seconds) {
            view.time(seconds);
        }

        @Override
        public void select(AnimationTimeline.KeyRef key) {
            selectKey(key);
        }

        @Override
        public void move(AnimationTimeline.KeyRef key, float to) {
            moveKey(key, to);
        }

        @Override
        public void delete() {
            deleteKey();
        }

        @Override
        public void row(String target, String property) {
            selectWidget(target);
        }

        @Override
        public void menu(String target, String property, AnimationTimeline.KeyRef key, float seconds, float x, float y) {
            if (key != null) selectKey(key);
            else selectWidget(target);
            ContextMenus.open(context(), x, y, timelineMenu(target, property, key, seconds));
        }
    }

    /**
     * @param target   имя виджета
     * @param property свойство или {@code null} у строки виджета
     * @param key      ключ под указателем или {@code null}
     * @param seconds  время под указателем
     * @return пункты меню шкалы
     */
    List<ContextMenus.Entry> timelineMenu(String target, String property, AnimationTimeline.KeyRef key, float seconds) {
        EditorSession session = session().orElseThrow();
        UiNode node = WidgetVariables.find(root(), target).orElse(null);
        AnimationRecorder recorder = new AnimationRecorder(session, view);
        List<ContextMenus.Entry> entries = new ArrayList<>();
        if (property == null) {
            if (node != null) {
                for (ContextMenus.Entry entry : trackMenu(recorder, node)) {
                    entries.add(ContextMenus.Entry.of("Add " + entry.title(), entry.action()));
                }
            }
            if (!entries.isEmpty()) entries.add(ContextMenus.Entry.separator());
            entries.add(ContextMenus.Entry.of("Delete Tracks of " + target, () -> session.transaction("Delete tracks", () -> {
                for (AnimationDefinition.Track track : shown().orElseThrow().tracks()) {
                    if (track.target().equals(target) && !session.apply(AnimationEdits.removeTrack(root(), view.name(), target,
                            track.property()))) return false;
                }
                return true;
            })));
            return entries;
        }
        if (key != null) entries.add(ContextMenus.Entry.of("Delete Key", AnimationsPanel.this::deleteKey));
        else if (node != null) entries.add(ContextMenus.Entry.of("Add Key at " + AnimationEdits.number(seconds) + " s", () -> {
            view.time(seconds);
            report(recorder.toggle(node, property));
        }));
        entries.add(ContextMenus.Entry.of("Delete Track", () -> apply(AnimationEdits.removeTrack(root(), view.name(), target, property))));
        return entries;
    }
}

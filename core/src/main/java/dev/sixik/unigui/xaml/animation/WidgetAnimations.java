package dev.sixik.unigui.xaml.animation;

import dev.sixik.unigui.api.animation.PropertyAccessor;
import dev.sixik.unigui.api.animation.PropertyTrack;
import dev.sixik.unigui.api.animation.Storyboard;
import dev.sixik.unigui.api.animation.StoryboardPlayer;
import dev.sixik.unigui.api.event.EventSubscription;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.schema.LoadContext;
import dev.sixik.unigui.xaml.schema.PropertyInfo;
import dev.sixik.unigui.xaml.schema.Schema;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Анимации одного экземпляра виджета: проигрывание вперёд и назад, остановка и событие о конце. Время идёт вместе с
 * кадрами экземпляра.
 *
 * <p>Ход можно развернуть с полпути: {@link #play} у анимации, идущей назад, и {@link #reverse} у идущей вперёд
 * продолжают с того места, где она сейчас. Так отклик на наведение остаётся плавным, даже если курсор дёргается.
 * Если две анимации меняют одно свойство, побеждает запущенная позже.</p>
 *
 * <p>Дорожка, чей виджет удалили из дерева, при проигрывании пропускается: об этом говорит проверка документа.</p>
 */
public final class WidgetAnimations {
    private final Widget root;
    private final UiNode body;
    private final Schema schema;
    private final LoadContext context;
    private final Map<String, Playback> playbacks = new LinkedHashMap<>();
    private final Map<String, List<Consumer<Boolean>>> listeners = new HashMap<>();
    private final List<Playback> running = new ArrayList<>();
    private boolean held;

    /**
     * @param animations анимации виджета
     * @param body       дерево виджетов, по которому написаны дорожки
     * @param root       собранный виджет
     * @param schema     схема
     * @param context    контекст загрузки
     */
    public WidgetAnimations(List<AnimationDefinition> animations, UiNode body, Widget root, Schema schema,
                            LoadContext context) {
        this.body = body;
        this.root = root;
        this.schema = schema;
        this.context = context;
        for (AnimationDefinition animation : animations) playbacks.put(animation.name(), new Playback(animation));
    }

    /**
     * Проигрывает анимацию один раз с обычной скоростью.
     *
     * @param name имя
     */
    public void play(String name) {
        play(name, 1.0f, 1);
    }

    /**
     * Проигрывает анимацию вперёд: сначала, а если она шла назад — с текущего места.
     *
     * @param name  имя
     * @param speed скорость; ноль и меньше значат обычную
     * @param loops сколько раз проиграть; ноль — пока не остановят
     */
    public void play(String name, float speed, int loops) {
        Playback playback = require(name);
        if (held) return;
        boolean turning = playback.reversed && running.contains(playback);
        playback.loops = Math.max(0, loops);
        start(playback, speed, false, turning ? playback.position : 0.0f);
    }

    /**
     * Проигрывает анимацию назад, к её началу: с текущего места, а если её ещё не запускали — с конца.
     *
     * @param name  имя
     * @param speed скорость; ноль и меньше значат обычную
     */
    public void reverse(String name, float speed) {
        Playback playback = require(name);
        if (held) return;
        start(playback, speed, true, playback.played ? playback.position : playback.definition.duration());
    }

    private void start(Playback playback, float speed, boolean reversed, float from) {
        playback.speed = speed > 0.0f && Float.isFinite(speed) ? speed : 1.0f;
        playback.reversed = reversed;
        playback.played = true;
        running.remove(playback);
        running.add(playback);
        playback.seek(from);
    }

    /**
     * Останавливает анимацию там, где она сейчас. Событие о конце не приходит.
     *
     * @param name имя
     */
    public void stop(String name) {
        running.remove(require(name));
    }

    /**
     * @param name имя
     * @return {@code true}, пока анимация идёт
     */
    public boolean playing(String name) {
        return running.contains(require(name));
    }

    /**
     * @param name имя
     * @return текущее время в секундах от начала анимации
     */
    public float time(String name) {
        return require(name).position;
    }

    /**
     * Подписывает на конец анимации.
     *
     * @param name     имя
     * @param listener получает {@code true}, если анимация шла назад
     * @return подписка
     */
    public EventSubscription onFinished(String name, Consumer<Boolean> listener) {
        require(name);
        if (listener == null) throw new IllegalArgumentException("listener must not be null");
        listeners.computeIfAbsent(name, key -> new ArrayList<>()).add(listener);
        return () -> listeners.get(name).remove(listener);
    }

    /**
     * Останавливает время: запуски из графа больше ничего не меняют. Нужно редактору, где виджет — чертёж.
     */
    public void freeze() {
        held = true;
        running.clear();
    }

    /**
     * Показывает кадр анимации и замирает: пока кадр держат, запуски из графа ничего не меняют. Нужно редактору.
     *
     * @param name    имя
     * @param seconds время
     */
    public void hold(String name, float seconds) {
        Playback playback = require(name);
        freeze();
        playback.seek(seconds);
    }

    /**
     * Продвигает идущие анимации.
     *
     * @param seconds прошедшее время
     */
    public void advance(float seconds) {
        for (Playback playback : List.copyOf(running)) {
            // Обработчик конца одной анимации мог остановить другую.
            if (!running.contains(playback) || !playback.advance(seconds)) continue;
            running.remove(playback);
            List<Consumer<Boolean>> found = listeners.get(playback.definition.name());
            boolean reversed = playback.reversed;
            if (found != null) for (Consumer<Boolean> listener : List.copyOf(found)) listener.accept(reversed);
        }
    }

    private Playback require(String name) {
        Playback playback = playbacks.get(name);
        if (playback == null) {
            throw new IllegalArgumentException("No animation '" + name + "'. Declared: " + playbacks.keySet() + ".");
        }
        return playback;
    }

    private final class Playback {
        private final AnimationDefinition definition;
        private StoryboardPlayer player;
        private float position;
        private float speed = 1.0f;
        private int loops = 1;
        private boolean reversed;
        private boolean played;

        private Playback(AnimationDefinition definition) {
            this.definition = definition;
        }

        private void seek(float seconds) {
            position = Math.max(0.0f, Math.min(definition.duration(), seconds));
            if (player == null) player = compile();
            player.seek(position);
        }

        /**
         * @return {@code true}, если анимация дошла до конца
         */
        private boolean advance(float seconds) {
            float duration = definition.duration();
            float next = position + seconds * speed * (reversed ? -1.0f : 1.0f);
            if (reversed) {
                seek(next);
                return next <= 0.0f;
            }
            if (duration <= 0.0f) return loops != 0; // без длительности круги не считаются, а вечный просто стоит
            while (next >= duration && loops != 1) {
                next -= duration;
                if (loops > 0) loops--;
            }
            seek(next);
            return next >= duration;
        }

        private StoryboardPlayer compile() {
            List<PropertyTrack<?>> tracks = new ArrayList<>();
            Map<String, Widget> targets = new HashMap<>();
            Map<PropertyTrack<?>, PropertyAccessor<?>> writers = new java.util.IdentityHashMap<>();
            for (AnimationDefinition.Track track : definition.tracks()) {
                Widget widget = Xaml.find(root, track.target()).orElse(null);
                PropertyInfo<?, ?> property = AnimationTracks.property(body, schema, track).orElse(null);
                if (widget == null || property == null || track.keys().isEmpty()) continue;
                PropertyTrack<?> compiled;
                try {
                    compiled = AnimationTracks.compile(track, property, context);
                } catch (RuntimeException invalidValue) {
                    continue; // о значении, которое не читается, говорит проверка документа
                }
                tracks.add(compiled);
                targets.put(track.target(), widget);
                writers.put(compiled, AnimationTracks.writer(property, context));
            }
            return new StoryboardPlayer(new Storyboard(tracks), targets::get, (track, widget) -> writers.get(track));
        }
    }
}

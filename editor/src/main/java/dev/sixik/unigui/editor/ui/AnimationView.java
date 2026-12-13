package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.xaml.animation.AnimationEdits;
import dev.sixik.unigui.xaml.preview.ComponentPreview;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Какую анимацию сейчас правят и в какой её момент смотрят. Общее состояние панели анимаций, предпросмотра, который
 * показывает кадр, и инспектора, который пишет в этот кадр ключи.
 */
final class AnimationView {
    private final List<Consumer<Change>> listeners = new ArrayList<>();
    private String name = "";
    private float time;
    private boolean recording;
    private boolean moving;

    /**
     * @return имя правимой анимации или пустая строка
     */
    String name() {
        return name;
    }

    /**
     * @return {@code true}, если анимация выбрана
     */
    boolean active() {
        return !name.isEmpty();
    }

    /**
     * Выбирает анимацию; показ начинается с её начала, запись выключается.
     *
     * @param next имя или пустая строка: тогда предпросмотр снова показывает обычный вид виджета
     */
    void select(String next) {
        if (name.equals(next)) return;
        show(next, 0.0f);
    }

    /**
     * Показывает анимацию в нужный момент.
     *
     * @param next    имя или пустая строка
     * @param seconds время
     */
    void show(String next, float seconds) {
        name = next;
        time = AnimationEdits.round(Math.max(0.0f, seconds));
        recording = false;
        moving = false;
        fire(Change.ANIMATION);
    }

    /**
     * @return показанный момент в секундах
     */
    float time() {
        return time;
    }

    /**
     * Переходит к другому моменту.
     *
     * @param seconds время
     */
    void time(float seconds) {
        float next = AnimationEdits.round(Math.max(0.0f, seconds));
        if (next == time) return;
        time = next;
        fire(Change.TIME);
    }

    /**
     * @return {@code true}, если правки свойств становятся ключами
     */
    boolean recording() {
        return recording && active();
    }

    /**
     * Включает или выключает запись.
     *
     * @param value {@code true} — правки свойств становятся ключами в показанный момент
     */
    void recording(boolean value) {
        if (recording == value) return;
        recording = value;
        fire(Change.MODE);
    }

    /**
     * @return {@code true}, пока время идёт само или его тянут: тяжёлые панели ждут остановки
     */
    boolean moving() {
        return moving;
    }

    /**
     * @param value {@code true} — время начало двигаться, {@code false} — остановилось
     */
    void moving(boolean value) {
        if (moving == value) return;
        moving = value;
        if (!value) fire(Change.MODE);
    }

    /**
     * Ставит предпросмотр в показанный момент.
     *
     * @param preview предпросмотр, только что собранный или уже стоящий в другом моменте той же анимации
     */
    void pose(ComponentPreview preview) {
        if (!active()) return;
        preview.host().filter(host -> host.definition().contract().animation(name).isPresent())
                .ifPresent(host -> host.instance().animations().hold(name, time));
    }

    /**
     * @param listener вызывается при каждом изменении
     */
    void subscribe(Consumer<Change> listener) {
        listeners.add(listener);
    }

    private void fire(Change change) {
        for (Consumer<Change> listener : List.copyOf(listeners)) listener.accept(change);
    }

    /**
     * Что изменилось.
     */
    enum Change {
        /**
         * Выбрана другая анимация или ни одной.
         */
        ANIMATION,
        /**
         * Сдвинулся показанный момент.
         */
        TIME,
        /**
         * Включилась или выключилась запись, время остановилось.
         */
        MODE
    }
}

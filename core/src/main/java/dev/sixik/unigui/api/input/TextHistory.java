package dev.sixik.unigui.api.input;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * История правок текстового поля для Undo/Redo.
 *
 * <p>Одна запись — одно действие пользователя: ввод, удаление, вставка, перенос строки, комментирование.
 * Действие может состоять из нескольких {@link TextChange}; отмена откатывает их в обратном порядке и
 * восстанавливает выделение до действия. Подряд идущий ввод (и подряд идущее удаление) склеивается в одну
 * запись, пока каретка не уходила в сторону, а пауза между нажатиями не дольше {@link #mergeWindowNanos()}.</p>
 *
 * <p>Поле сообщает о действии так: {@link #begin} до него, {@link #record} на каждую правку модели и
 * {@link #end} после. Правки вне действия (программная замена текста) не записываются; поле в этом случае
 * очищает историю, потому что старые записи перестают соответствовать тексту.</p>
 */
public final class TextHistory {
    /**
     * Пауза, после которой ввод начинает новую запись.
     */
    public static final long DEFAULT_MERGE_WINDOW_NANOS = 1_000_000_000L;
    /**
     * Наибольшее число записей отмены.
     */
    public static final int DEFAULT_LIMIT = 500;
    private final ArrayList<Group> undo = new ArrayList<>();
    private final ArrayList<Group> redo = new ArrayList<>();
    private final LongSupplier clock;
    private long mergeWindowNanos = DEFAULT_MERGE_WINDOW_NANOS;
    private int limit = DEFAULT_LIMIT;
    private Group open;
    private boolean openIsNew;

    /**
     * Создаёт историю с системными часами.
     */
    public TextHistory() {
        this(System::nanoTime);
    }

    /**
     * @param clock источник времени в наносекундах (для тестов)
     */
    public TextHistory(LongSupplier clock) {
        this.clock = clock;
    }

    /**
     * @return пауза склейки ввода в наносекундах
     */
    public long mergeWindowNanos() {
        return mergeWindowNanos;
    }

    /**
     * @param mergeWindowNanos пауза склейки ввода; 0 выключает склейку
     * @return эта история
     */
    public TextHistory mergeWindowNanos(long mergeWindowNanos) {
        this.mergeWindowNanos = Math.max(0L, mergeWindowNanos);
        return this;
    }

    /**
     * @param limit наибольшее число записей отмены, не меньше 1
     * @return эта история
     */
    public TextHistory limit(int limit) {
        this.limit = Math.max(1, limit);
        trim();
        return this;
    }

    /**
     * Начинает действие. Если оно продолжает предыдущее (тот же вид ввода или удаления, каретка там же,
     * где кончилось предыдущее, и пауза в пределах окна), правки допишутся в ту же запись.
     *
     * @param kind   вид действия
     * @param anchor начало выделения перед действием
     * @param focus  каретка перед действием
     */
    public void begin(EditKind kind, int anchor, int focus) {
        long now = clock.getAsLong();
        Group last = undo.isEmpty() ? null : undo.get(undo.size() - 1);
        if (last != null
                && kind != EditKind.OTHER
                && last.kind == kind
                && !last.sealed
                && redo.isEmpty()
                && anchor == focus
                && last.anchorAfter == anchor
                && last.focusAfter == focus
                && now - last.lastTime <= mergeWindowNanos) {
            open = last;
            openIsNew = false;
        } else {
            open = new Group(kind, anchor, focus, now);
            openIsNew = true;
        }
    }

    /**
     * Записывает правку текущего действия.
     *
     * @param change правка модели
     * @return {@code false}, если действие не начато и правка не записана
     */
    public boolean record(TextChange change) {
        if (open == null) return false;
        open.edits.add(new Edit(change.offset(), change.removedText(), change.insertedText()));
        return true;
    }

    /**
     * Завершает действие. Пустое действие не оставляет записи.
     *
     * @param anchor начало выделения после действия
     * @param focus  каретка после действия
     */
    public void end(int anchor, int focus) {
        Group group = open;
        open = null;
        if (group == null || group.edits.isEmpty()) return;
        group.anchorAfter = anchor;
        group.focusAfter = focus;
        group.lastTime = clock.getAsLong();
        if (group.kind == EditKind.OTHER) group.sealed = true;
        if (openIsNew) {
            undo.add(group);
            trim();
        }
        redo.clear();
    }

    /**
     * @return {@code true}, пока действие начато и не завершено
     */
    public boolean recording() {
        return open != null;
    }

    /**
     * Запрещает следующему действию дописываться в последнюю запись (каретка ушла, поле потеряло фокус).
     */
    public void seal() {
        if (!undo.isEmpty()) undo.get(undo.size() - 1).sealed = true;
    }

    /**
     * Удаляет все записи.
     */
    public void clear() {
        undo.clear();
        redo.clear();
        open = null;
    }

    /**
     * @return есть ли что отменить
     */
    public boolean canUndo() {
        return !undo.isEmpty();
    }

    /**
     * @return есть ли что вернуть
     */
    public boolean canRedo() {
        return !redo.isEmpty();
    }

    /**
     * Снимает последнюю запись для отмены и переносит её в стек повтора.
     *
     * @return запись или {@code null}, если отменять нечего
     */
    public Group popUndo() {
        if (undo.isEmpty()) return null;
        Group group = undo.remove(undo.size() - 1);
        group.sealed = true;
        redo.add(group);
        return group;
    }

    /**
     * Снимает последнюю отменённую запись для повтора и возвращает её в стек отмены.
     *
     * @return запись или {@code null}, если повторять нечего
     */
    public Group popRedo() {
        if (redo.isEmpty()) return null;
        Group group = redo.remove(redo.size() - 1);
        undo.add(group);
        return group;
    }

    private void trim() {
        while (undo.size() > limit) undo.remove(0);
    }

    /**
     * Вид действия; определяет, можно ли склеить его с предыдущим.
     */
    public enum EditKind {
        /**
         * Ввод символов: склеивается с предыдущим вводом.
         */
        TYPING,
        /**
         * Удаление Backspace/Delete: склеивается с предыдущим удалением.
         */
        DELETE,
        /**
         * Любое другое действие: всегда отдельная запись.
         */
        OTHER
    }

    /**
     * Обратимая правка.
     *
     * @param offset   начало правки
     * @param removed  удалённый текст
     * @param inserted вставленный текст
     */
    public record Edit(int offset, String removed, String inserted) {
    }

    /**
     * Запись истории: правки одного действия и выделение до и после него.
     */
    public static final class Group {
        private final EditKind kind;
        private final List<Edit> edits = new ArrayList<>();
        private final int anchorBefore;
        private final int focusBefore;
        private int anchorAfter;
        private int focusAfter;
        private long lastTime;
        private boolean sealed;

        private Group(EditKind kind, int anchorBefore, int focusBefore, long time) {
            this.kind = kind;
            this.anchorBefore = anchorBefore;
            this.focusBefore = focusBefore;
            this.anchorAfter = anchorBefore;
            this.focusAfter = focusBefore;
            this.lastTime = time;
        }

        /**
         * @return вид действия
         */
        public EditKind kind() {
            return kind;
        }

        /**
         * @return правки в порядке применения
         */
        public List<Edit> edits() {
            return List.copyOf(edits);
        }

        /**
         * @return начало выделения до действия
         */
        public int anchorBefore() {
            return anchorBefore;
        }

        /**
         * @return каретка до действия
         */
        public int focusBefore() {
            return focusBefore;
        }

        /**
         * @return начало выделения после действия
         */
        public int anchorAfter() {
            return anchorAfter;
        }

        /**
         * @return каретка после действия
         */
        public int focusAfter() {
            return focusAfter;
        }
    }
}

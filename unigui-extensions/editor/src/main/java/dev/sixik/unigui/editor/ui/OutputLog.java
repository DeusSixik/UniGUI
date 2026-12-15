package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.xaml.preview.ComponentPreview;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Журнал редактора, как Output Log в Unreal Engine: события, строки Print и ошибки графа со всех запусков. Журнал один
 * на окно и переживает остановку Play и смену документа; очищает его только автор.
 */
final class OutputLog {
    /**
     * Сколько строк остаётся, когда журнал переполнен: старые уходят первыми, сразу пачкой.
     */
    static final int LIMIT = 2000;
    private static final int SPARE = 200;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
    private final List<Line> lines = new ArrayList<>();
    private final List<Runnable> listeners = new ArrayList<>();
    private long added;

    /**
     * @param kind   вид
     * @param source имя документа
     * @param text   текст
     * @param node   нода или пустая строка
     */
    void add(Kind kind, String source, String text, String node) {
        lines.add(new Line(LocalTime.now(), kind, source, text, node));
        added++;
        if (lines.size() > LIMIT + SPARE) lines.subList(0, lines.size() - LIMIT).clear();
        announce();
    }

    /**
     * @param source имя документа
     * @param entry  запись запущенного компонента
     */
    void add(String source, ComponentPreview.LogEntry entry) {
        add(switch (entry.kind()) {
            case EVENT -> Kind.EVENT;
            case PRINT -> Kind.PRINT;
            case ERROR -> Kind.ERROR;
        }, source, entry.text(), entry.node());
    }

    /**
     * @return строки от старых к новым
     */
    List<Line> lines() {
        return List.copyOf(lines);
    }

    /**
     * @return сколько строк добавлено за всё время; вместе с {@link #lines} показывает, что изменилось
     */
    long added() {
        return added;
    }

    /**
     * Убирает все строки.
     */
    void clear() {
        lines.clear();
        announce();
    }

    private void announce() {
        for (Runnable listener : List.copyOf(listeners)) listener.run();
    }

    /**
     * @param listener вызывается при каждой новой строке и очистке
     */
    void subscribe(Runnable listener) {
        listeners.add(listener);
    }

    /**
     * Вид строки; по видам журнал фильтруется.
     */
    enum Kind {
        /**
         * Запуск и остановка Play.
         */
        PLAY("Play"),
        /**
         * Событие, отправленное компонентом или компоненту.
         */
        EVENT("Event"),
        /**
         * Нода Print.
         */
        PRINT("Print"),
        /**
         * Ошибка графа.
         */
        ERROR("Error");

        private final String title;

        Kind(String title) {
            this.title = title;
        }

        /**
         * @return название для автора
         */
        String title() {
            return title;
        }
    }

    /**
     * Строка журнала.
     *
     * @param time   время
     * @param kind   вид
     * @param source имя документа, который писал
     * @param text   текст
     * @param node   нода графа, к которой относится строка, или пустая строка
     */
    record Line(LocalTime time, Kind kind, String source, String text, String node) {
        /**
         * @return время с миллисекундами
         */
        String clock() {
            return TIME.format(time);
        }

        /**
         * @return строка целиком, как она копируется
         */
        String plain() {
            return "[" + clock() + "] " + kind.title() + (source.isEmpty() ? "" : ": " + source) + ": " + text;
        }
    }
}

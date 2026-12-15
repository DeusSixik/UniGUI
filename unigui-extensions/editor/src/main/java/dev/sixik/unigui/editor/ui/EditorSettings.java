package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.backend.UniGuiRuntime;
import dev.sixik.unigui.xaml.pack.UiSettings;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Настройки редактора игрока: ключи {@code editor.*} в {@code config/unigui/settings.xaml} (размер плиток, раскрытые
 * папки, открытые вкладки, раскладки панелей, вид документов). Они относятся к игроку, а не к проекту.
 *
 * <p>Панели не пишут на каждое движение: они регистрируют сборщики ({@link #onCollect}), а при заметном событии зовут
 * {@link #touch()}. Сборщики выполняются сразу в потоке интерфейса, а файл пишется через секунду в фоне и ещё раз при
 * закрытии ({@link #flush()}) или выходе из игры. Битый файл не мешает: настройки считаются пустыми.</p>
 */
public final class EditorSettings {
    /**
     * Задержка записи после последнего изменения.
     */
    static final long DELAY_MILLIS = 1000L;
    private static final Map<Path, EditorSettings> OPEN = new HashMap<>();
    private static ScheduledExecutorService writer;

    private final UiSettings values;
    private final boolean persistent;
    private final Map<Object, List<Runnable>> collectors = new java.util.LinkedHashMap<>();
    private final Map<Object, List<Runnable>> releasers = new java.util.LinkedHashMap<>();
    private boolean dirty;
    private boolean abandoned;
    private ScheduledFuture<?> pending;

    private EditorSettings(UiSettings values, boolean persistent) {
        this.values = values;
        this.persistent = persistent;
    }

    /**
     * Настройки из файла; на один файл — один объект, общий для всех окон редактора.
     *
     * @param file файл настроек
     * @return настройки
     */
    public static synchronized EditorSettings open(Path file) {
        return OPEN.computeIfAbsent(file.toAbsolutePath().normalize(), key -> {
            UiSettings loaded = UiSettings.load(key);
            if (!loaded.problem().isEmpty()) {
                UniGuiRuntime.logger(EditorSettings.class).warn("Editor settings ignored: {}", loaded.problem());
            }
            EditorSettings settings = new EditorSettings(loaded, true);
            // При выходе дописывается отложенное; папку, которой уже нет (временная), не создаём заново.
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                if (key.getParent() == null || java.nio.file.Files.isDirectory(key.getParent())) settings.write();
            }, "UniGUI editor settings"));
            return settings;
        });
    }

    /**
     * Забывает объект файла: следующий {@link #open} прочтёт файл заново. Нужен тестам, которые проверяют диск.
     *
     * @param file файл настроек
     */
    public static synchronized void forget(Path file) {
        EditorSettings gone = OPEN.remove(file.toAbsolutePath().normalize());
        if (gone != null) gone.abandon();
    }

    /**
     * @return настройки, которые живут только в памяти: для редактора без библиотеки и тестов
     */
    public static EditorSettings memory() {
        return new EditorSettings(UiSettings.load(Path.of("unigui-memory-settings.xaml.none")), false);
    }

    // ------------------------------------------------------------------ значения

    private static synchronized ScheduledExecutorService executor() {
        if (writer == null) {
            writer = Executors.newSingleThreadScheduledExecutor(task -> {
                Thread thread = new Thread(task, "UniGUI editor settings");
                thread.setDaemon(true);
                return thread;
            });
        }
        return writer;
    }

    /**
     * @param key      ключ
     * @param fallback значение, если ключа нет
     * @return значение
     */
    public synchronized String get(String key, String fallback) {
        return values.get(key, fallback);
    }

    /**
     * @param key      ключ
     * @param fallback значение, если ключа нет или он не число
     * @return число
     */
    public synchronized float getFloat(String key, float fallback) {
        return values.getFloat(key, fallback);
    }

    /**
     * Задаёт значение; запись на диск отложена.
     *
     * @param key   ключ
     * @param value значение; {@code null} или пустая строка убирают ключ
     */
    public synchronized void set(String key, String value) {
        String before = values.get(key, null);
        String next = value == null || value.isEmpty() ? null : value;
        if (java.util.Objects.equals(before, next)) return;
        values.set(key, next);
        dirty = true;
        schedule();
    }

    /**
     * Убирает все ключи с этим началом, кроме перечисленных: так исчезают записи о закрытых документах.
     *
     * @param prefix начало ключей
     * @param keep   ключи, которые остаются
     */
    public synchronized void retain(String prefix, java.util.Set<String> keep) {
        for (String key : List.copyOf(values.all().keySet())) {
            if (key.startsWith(prefix) && !keep.contains(key)) set(key, null);
        }
    }

    // ------------------------------------------------------------------ сборщики

    /**
     * @return все ключи и значения; нужен тестам
     */
    public synchronized Map<String, String> all() {
        return values.all();
    }

    /**
     * Регистрирует сборщик: он переносит состояние окна в настройки при {@link #touch()} и {@link #flush()}.
     *
     * @param owner     владелец (контекст окна); {@link #release(Object)} снимает все его сборщики
     * @param collector сборщик
     */
    public void onCollect(Object owner, Runnable collector) {
        collectors.computeIfAbsent(owner, key -> new ArrayList<>()).add(collector);
    }

    /**
     * Собирает состояние и снимает сборщики окна, которое закрывается.
     *
     * @param owner владелец
     */
    public void release(Object owner) {
        List<Runnable> own = collectors.remove(owner);
        if (own != null) for (Runnable collector : own) collector.run();
        List<Runnable> last = releasers.remove(owner);
        if (last != null) for (Runnable releaser : last) releaser.run();
    }

    /**
     * Регистрирует действие при закрытии окна: после последнего сбора (например, убрать записи о закрытых документах,
     * которые во время работы ещё могут открыться).
     *
     * @param owner    владелец
     * @param releaser действие
     */
    public void onRelease(Object owner, Runnable releaser) {
        releasers.computeIfAbsent(owner, key -> new ArrayList<>()).add(releaser);
    }

    /**
     * Собирает состояние окна сейчас; запись на диск отложена.
     */
    public void touch() {
        for (List<Runnable> own : List.copyOf(collectors.values())) {
            for (Runnable collector : List.copyOf(own)) {
                try {
                    collector.run();
                } catch (RuntimeException failure) {
                    UniGuiRuntime.logger(EditorSettings.class).warn("Editor settings: cannot collect", failure);
                }
            }
        }
    }

    /**
     * Собирает состояние и пишет файл сразу.
     */
    public void flush() {
        touch();
        write();
    }

    /**
     * Забытый объект больше не пишет: иначе отложенная запись легла бы поверх нового файла.
     */
    private synchronized void abandon() {
        if (pending != null) pending.cancel(false);
        dirty = false;
        abandoned = true;
    }

    private void schedule() {
        if (!persistent) return;
        if (pending != null) pending.cancel(false);
        pending = executor().schedule(this::write, DELAY_MILLIS, TimeUnit.MILLISECONDS);
    }

    private synchronized void write() {
        if (!persistent || !dirty || abandoned) return;
        try {
            values.save();
            dirty = false;
        } catch (IOException failure) {
            UniGuiRuntime.logger(EditorSettings.class).warn("Cannot write the editor settings", failure);
        }
    }

    /**
     * @return {@code true}, если есть значения, ещё не записанные на диск; нужен тестам
     */
    synchronized boolean unsaved() {
        return dirty;
    }
}

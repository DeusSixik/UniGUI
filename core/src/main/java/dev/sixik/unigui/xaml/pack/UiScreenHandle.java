package dev.sixik.unigui.xaml.pack;

import dev.sixik.unigui.api.event.EventSubscription;
import dev.sixik.unigui.api.screen.UniScreen;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.xaml.component.Args;
import dev.sixik.unigui.xaml.component.ComponentHost;
import dev.sixik.unigui.xaml.component.ComponentInstance;
import dev.sixik.unigui.xaml.component.UiContract;

import java.util.Map;
import java.util.function.Consumer;

/**
 * Открытый экран мода: Java задаёт ему данные, слушает его события и реализует его функции.
 *
 * <p>Все методы — для потока интерфейса, как и сами виджеты.</p>
 */
public final class UiScreenHandle implements AutoCloseable {
    private final String id;
    private final Widget root;
    private final ComponentInstance instance;
    private final UniScreen screen;
    private final Runnable closer;

    UiScreenHandle(String id, Widget root, UniScreen screen, Runnable closer) {
        if (!(root instanceof ComponentHost host)) {
            throw new IllegalStateException("Screen " + id + " did not load as a widget with a contract");
        }
        this.id = id;
        this.root = root;
        this.instance = host.instance();
        this.screen = screen;
        this.closer = closer;
    }

    /**
     * @return идентификатор экрана
     */
    public String id() {
        return id;
    }

    /**
     * @return корневой виджет экрана
     */
    public Widget root() {
        return root;
    }

    /**
     * @return экземпляр виджета экрана: полный доступ к контракту
     */
    public ComponentInstance instance() {
        return instance;
    }

    /**
     * @return окно или {@code null}, если экран загружен без окна ({@link UiMods#load})
     */
    public UniScreen screen() {
        return screen;
    }

    /**
     * Открывает окно экрана.
     *
     * @return этот экран
     * @throws IllegalStateException если экран загружен без окна
     */
    public UiScreenHandle openGui() {
        if (screen == null) throw new IllegalStateException("Screen " + id + " was loaded without a window");
        screen.openGui();
        return this;
    }

    /**
     * Задаёт параметр или переменную графа.
     *
     * @param name  имя из контракта
     * @param value значение
     * @return этот экран
     */
    public UiScreenHandle set(String name, Object value) {
        if (instance.definition().contract().param(name).isPresent()) instance.set(name, value);
        else instance.variable(name, value);
        return this;
    }

    /**
     * @param name имя параметра или переменной графа
     * @return значение
     */
    public Object get(String name) {
        if (instance.definition().contract().param(name).isPresent()) return instance.get(name);
        return instance.variable(name);
    }

    /**
     * Отправляет экрану входящее событие.
     *
     * @param name имя события с направлением In
     * @param args аргументы
     * @return этот экран
     */
    public UiScreenHandle send(String name, Args args) {
        instance.send(name, args == null ? Args.empty() : args);
        return this;
    }

    /**
     * Слушает исходящее событие экрана.
     *
     * @param name    имя события с направлением Out
     * @param handler получает аргументы
     * @return подписка
     */
    public EventSubscription on(String name, Consumer<Args> handler) {
        return instance.onEvent(name, handler);
    }

    /**
     * Реализует функцию мода для этого экрана.
     *
     * @param name имя функции
     * @param body реализация
     * @return этот экран
     */
    public UiScreenHandle implement(String name, UiContract.Body body) {
        instance.implement(name, body);
        return this;
    }

    /**
     * Вызывает функцию мода так, как граф: замена из документа главнее Java.
     *
     * @param name имя функции
     * @param args входы
     * @return выходы по именам
     */
    public Map<String, Object> call(String name, Args args) {
        return instance.call(name, args == null ? Args.empty() : args);
    }

    /**
     * Закрывает окно (или освобождает экран без окна) и останавливает граф.
     */
    @Override
    public void close() {
        closer.run();
    }
}

package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.xaml.preview.ComponentPreview;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Общая точка между панелью предпросмотра и панелью контракта: первая создаёт и пересоздаёт
 * {@link ComponentPreview} вместе со сменой документа, вторая показывает его параметры и журнал событий и пишет в него
 * примерные значения. Связывающего объекта не пересоздают, поэтому панели не зависят от порядка своего создания.
 */
final class ComponentView {
    /**
     * Вид записи пользовательского события; остальные совпадают с именами элементов контракта.
     */
    static final String CUSTOM = "Custom";
    /**
     * Вид записи именованного виджета; сам виджет показывает инспектор, как обычный выбранный узел.
     */
    static final String WIDGET = "Widget";
    /**
     * Вид записи функции графа.
     */
    static final String FUNCTION = "Function";
    /**
     * Вид записи анимации.
     */
    static final String ANIMATION = "Animation";
    /**
     * Вид записи локальной переменной открытой функции.
     */
    static final String LOCAL = "Local";
    /**
     * Вид записи: функция, которую реализует мод.
     */
    static final String NATIVE = "Native";
    private final List<Runnable> listeners = new ArrayList<>();
    private final List<Runnable> entryListeners = new ArrayList<>();
    private final List<Runnable> revealListeners = new ArrayList<>();
    private final List<Runnable> graphListeners = new ArrayList<>();
    private final AnimationView animation = new AnimationView();
    private final OutputLog log = new OutputLog();
    private String revealing;
    private String graph = "";
    private Entry entry;
    private String problem = "";
    private ComponentPreview preview;
    private ComponentPreview running;

    /**
     * @return правимая анимация и показанный её момент
     */
    AnimationView animation() {
        return animation;
    }

    /**
     * @return журнал запусков; один на всё окно
     */
    OutputLog log() {
        return log;
    }

    /**
     * @return предпросмотр компонента или пусто, если открыт не компонент
     */
    Optional<ComponentPreview> preview() {
        return Optional.ofNullable(preview);
    }

    /**
     * Заменяет предпросмотр и сообщает подписчикам.
     *
     * @param next новый предпросмотр или {@code null}
     */
    void preview(ComponentPreview next) {
        this.preview = next;
        changed();
    }

    /**
     * @return запись контракта, показанная в инспекторе
     */
    Optional<Entry> entry() {
        return Optional.ofNullable(entry);
    }

    /**
     * Выбирает запись контракта; прежняя причина отказа забывается.
     *
     * @param next запись или {@code null}
     */
    void entry(Entry next) {
        this.entry = next;
        this.problem = "";
        for (Runnable listener : List.copyOf(entryListeners)) listener.run();
    }

    /**
     * @return причина последней отклонённой правки контракта или пустая строка
     */
    String problem() {
        return problem;
    }

    /**
     * Показывает причину отказа в панели контракта.
     *
     * @param reason причина
     */
    void problem(String reason) {
        this.problem = reason == null ? "" : reason;
        for (Runnable listener : List.copyOf(entryListeners)) listener.run();
    }

    /**
     * @param listener вызывается при смене выбранной записи
     */
    void onEntry(Runnable listener) {
        entryListeners.add(listener);
    }

    /**
     * @return показанный граф: имя функции или пустая строка для графа событий
     */
    String graph() {
        return graph;
    }

    /**
     * Переключает полотно на другой граф документа.
     *
     * @param name имя функции или пустая строка
     */
    void graph(String name) {
        if (graph.equals(name)) return;
        this.graph = name;
        for (Runnable listener : List.copyOf(graphListeners)) listener.run();
    }

    /**
     * @param listener вызывается при смене показанного графа
     */
    void onGraph(Runnable listener) {
        graphListeners.add(listener);
    }

    /**
     * Просит показать ноду в графе функции или событий.
     *
     * @param graphName имя функции или пустая строка
     * @param nodeId    идентификатор ноды
     */
    void reveal(String graphName, String nodeId) {
        graph(graphName);
        reveal(nodeId);
    }

    /**
     * Просит граф показать ноду. Полотно может быть ещё не построено или скрыто: просьба ждёт, пока его покажут.
     *
     * @param nodeId идентификатор ноды
     */
    void reveal(String nodeId) {
        this.revealing = nodeId;
        for (Runnable listener : List.copyOf(revealListeners)) listener.run();
    }

    /**
     * @return нода, которую граф ещё не показал
     */
    Optional<String> revealing() {
        return Optional.ofNullable(revealing);
    }

    /**
     * Граф показал ноду.
     */
    void revealed() {
        this.revealing = null;
    }

    /**
     * @param listener вызывается, когда просят показать ноду
     */
    void onReveal(Runnable listener) {
        revealListeners.add(listener);
    }

    /**
     * @return копия, запущенная по Play, или пусто: только в неё отправляются события
     */
    Optional<ComponentPreview> running() {
        return Optional.ofNullable(running);
    }

    /**
     * Запоминает копию, запущенную по Play.
     *
     * @param next копия или {@code null}, когда запуск остановлен
     */
    void running(ComponentPreview next) {
        this.running = next;
        changed();
    }

    /**
     * @return то, что сейчас исполняется: запущенная копия, а без неё предпросмотр
     */
    Optional<ComponentPreview> active() {
        return running != null ? running() : preview();
    }

    /**
     * Сообщает подписчикам, что предпросмотр показал другое состояние или журнал событий вырос.
     */
    void changed() {
        for (Runnable listener : List.copyOf(listeners)) listener.run();
    }

    /**
     * @param listener вызывается при каждом {@link #changed()}
     */
    void subscribe(Runnable listener) {
        listeners.add(listener);
    }

    /**
     * Запись панели контракта.
     *
     * @param kind {@code Param}, {@code Var}, {@code Event}, {@link #CUSTOM}, {@link #WIDGET}, {@link #FUNCTION},
     *             {@link #LOCAL} или {@link #ANIMATION}
     * @param name имя
     */
    record Entry(String kind, String name) {
    }
}

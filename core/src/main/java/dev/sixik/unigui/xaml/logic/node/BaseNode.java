package dev.sixik.unigui.xaml.logic.node;

import dev.sixik.unigui.widgets.graph.runtime.NodeContext;
import dev.sixik.unigui.xaml.component.ParamType;
import dev.sixik.unigui.xaml.logic.GraphRuntime;

import java.util.Map;

/**
 * Общая часть нод графа. Экземпляр создаётся на каждый запуск ноды, поэтому поля можно свободно менять. Наследуйте
 * {@link PureNode} или {@link FlowNode}, а не этот класс.
 */
public abstract class BaseNode {
    private NodeContext context;
    private NodeScope scope;
    private GraphRuntime runtime;
    private NodeType.Resolved resolved;

    /**
     * Наследуйте {@link PureNode}, {@link FlowNode} или базовый класс ноды другого редактора.
     */
    protected BaseNode() {
    }

    void bind(NodeContext context, GraphRuntime runtime, NodeType.Resolved resolved) {
        this.context = context;
        this.runtime = runtime;
        this.resolved = resolved;
    }

    /**
     * Добавляет пины, которые зависят от настроек ({@link NodeAttribute}): у {@code Flow.Sequence} число выходов
     * задаёт {@code Count}. Пины полей уже в списке. Читать такие пины — {@link #input(String)}, писать —
     * {@link #output(String, Object)}.
     *
     * @param ports пины ноды
     */
    protected void ports(NodePorts ports) {
    }

    /**
     * Добавляет ноду в палитру. По умолчанию — одна запись с заголовком и группой из {@link GraphNode}; нода,
     * зависящая от документа, добавляет запись на каждый параметр, событие или анимацию.
     *
     * @param palette палитра
     */
    protected void palette(NodePalette palette) {
        palette.addSelf();
    }

    /**
     * Документ, в котором описывается нода. Доступен только в {@link #ports(NodePorts)}: то, что нужно при запуске,
     * сохраните в поля — они переходят в каждый запуск.
     *
     * @return документ
     */
    protected final NodeScope scope() {
        if (scope == null) throw new IllegalStateException("The document is known only while the node is described");
        return scope;
    }

    void scope(NodeScope scope) {
        this.scope = scope;
    }

    /**
     * @return исполнитель графа: переменные, печать в журнал; {@code null}, пока граф только проверяют
     */
    protected final GraphRuntime runtime() {
        return runtime;
    }

    /**
     * @return контекст текущего запуска
     */
    protected final NodeContext context() {
        if (context == null) throw new IllegalStateException("The node is not running");
        return context;
    }

    /**
     * @param pin имя входа
     * @return значение входа как есть; {@code null}, если его нет
     */
    protected final Object input(String pin) {
        return context().input(pin);
    }

    /**
     * @param pin имя входа
     * @return число; {@code 0}, если значения нет
     */
    protected final double number(String pin) {
        return context().number(pin);
    }

    /**
     * @param pin имя входа
     * @return значение, приведённое к типу пина ({@link #pinType(String)})
     */
    protected final Object typed(String pin) {
        Object value = input(pin);
        String type = pinType(pin);
        if (type.equals(PinTypes.ANY)) return value;
        ParamType param = ParamType.parse(PinTypes.declared(type));
        return value == null ? param.defaultValue() : GraphRuntime.convert(param, value);
    }

    /**
     * @param pin   имя выхода
     * @param value значение
     */
    protected final void output(String pin, Object value) {
        context().output(pin, value);
    }

    /**
     * Переходит по выходу потока, имя которого известно только при запуске ({@code then0}, {@code then1}…).
     *
     * @param pin имя выхода потока
     */
    protected final void fire(String pin) {
        flush();
        context().continueWith(pin);
    }

    /**
     * @param pin имя пина
     * @return тип пина в этом графе: переменные типа уже заменены типами подключённых проводов
     */
    protected final String pinType(String pin) {
        return resolved == null ? PinTypes.ANY : resolved.type(pin);
    }

    /**
     * @return значения настроек ноды по именам атрибутов
     */
    protected final Map<String, Object> attributes() {
        return resolved == null ? Map.of() : resolved.attributeValues();
    }

    /**
     * Отправляет выходы данных из полей.
     */
    final void flush() {
        if (resolved != null && context != null) resolved.flush(this, context);
    }
}

package dev.sixik.unigui.xaml.logic;

import dev.sixik.unigui.api.event.EventSubscription;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.graph.runtime.GraphExecutor;
import dev.sixik.unigui.widgets.graph.runtime.GraphModel;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.component.*;
import dev.sixik.unigui.xaml.schema.LoadContext;
import dev.sixik.unigui.xaml.schema.PropertyInfo;
import dev.sixik.unigui.xaml.schema.Schema;
import dev.sixik.unigui.xaml.schema.TypeInfo;

import java.util.*;

/**
 * Исполнение графа в одном экземпляре компонента: события компонента запускают ноды-входы, а ноды читают и меняют
 * параметры и переменные, вызывают функции Java, посылают исходящие события, создают другие компоненты и
 * подписываются на их события.
 *
 * <p>Запуск синхронный и укладывается в обработку события: входящее событие ждёт очереди кадра ({@code send} →
 * {@code flush}), а граф отрабатывает целиком внутри {@code flush}. Задержка ({@code Flow.Delay}) прерывает цепочку и
 * продолжает её позже, когда хост сообщит о ходе времени ({@link ComponentInstance#advance}).</p>
 *
 * <p>Важное следствие задержки: после неё выходы исполняемых нод, выполненных до задержки, недоступны (продолжение
 * начинается заново). Значения, которые нужны после паузы, хранятся в переменных графа. Аргументы события, запустившего
 * цепочку, при продолжении сохраняются.</p>
 */
public final class GraphRuntime {
    /**
     * Предел вложенности вызовов пользовательских событий: защита от события, которое вызывает само себя.
     */
    private static final int MAX_CALL_DEPTH = 64;
    /**
     * Циклы делают больше шагов, чем обычная цепочка, но бесконечный граф всё равно останавливается.
     */
    private static final int MAX_STEPS = 200_000;
    private static final dev.sixik.unigui.api.backend.UniGuiLogger LOGGER =
            dev.sixik.unigui.api.backend.UniGuiRuntime.logger(GraphRuntime.class);
    private final ComponentInstance instance;
    private final Schema schema;
    private final LoadContext loadContext;
    private final GraphProgram program;
    private final GraphExecutor executor;
    private final Map<String, Object> variables = new LinkedHashMap<>();
    private final Map<String, Pending> pending = new LinkedHashMap<>();
    private final List<Binding> bindings = new ArrayList<>();
    private final List<ComponentInstance> created = new ArrayList<>();
    private final List<Widget> createdWidgets = new ArrayList<>();
    private final java.util.ArrayDeque<Fire> queued = new java.util.ArrayDeque<>();
    private final java.util.ArrayDeque<Frame> frames = new java.util.ArrayDeque<>();
    private final Map<String, GraphExecutor> functionExecutors = new LinkedHashMap<>();
    /**
     * Запуск, нода которого сейчас исполняется: из него задержка берёт уже посчитанные значения.
     */
    private GraphExecutor.Run active;
    private Args eventArgs = Args.empty();
    private Object sender;
    private int depth;
    private GraphTrace trace;
    private Paused paused;
    private boolean running;
    private GraphDebugger debugger;

    private GraphRuntime(ComponentInstance instance, GraphProgram program, Schema schema, LoadContext loadContext) {
        this.instance = instance;
        this.schema = schema;
        this.loadContext = loadContext;
        this.program = program;
        for (Contract.Param variable : instance.definition().contract().vars()) {
            variables.put(variable.name(), variable.value());
        }
        this.executor = program.executor(this).maxSteps(MAX_STEPS);
    }

    /**
     * Подключает граф к экземпляру: на каждый вход графа подписывается обработчик события, а ход времени двигает
     * отложенные продолжения.
     *
     * @param instance    экземпляр компонента
     * @param program     скомпилированный граф
     * @param schema      схема, по которой находятся свойства виджетов
     * @param loadContext контекст загрузки для значений-текстур и команд
     * @return среда исполнения
     */
    public static GraphRuntime attach(ComponentInstance instance, GraphProgram program, Schema schema,
                                      LoadContext loadContext) {
        GraphRuntime runtime = new GraphRuntime(instance, program, schema, loadContext);
        for (GraphProgram.Entry entry : program.entries()) {
            if (entry.event().startsWith(GraphProgram.FINISHED)) {
                instance.animations().onFinished(entry.event().substring(GraphProgram.FINISHED.length()), reversed ->
                        runtime.fire(entry.nodeId(), Args.of(Map.of("reversed", reversed)), null));
                continue;
            }
            // Исходящее событие тоже можно обработать в графе: нода On срабатывает, когда компонент его поднимает.
            boolean outgoing = instance.definition().contract().event(entry.event())
                    .filter(event -> event.direction() == Contract.Direction.OUT).isPresent();
            if (outgoing)
                instance.onEvent(entry.event(), args -> runtime.fireGuarded(entry.nodeId(), entry.event(), args));
            else instance.handle(entry.event(), args -> runtime.fire(entry.nodeId(), args, null));
        }
        instance.onTick(seconds -> runtime.advance(seconds));
        // Последним: к моменту Destruct графа его собственные ноды уже отработали.
        instance.handle(Contract.DESTRUCT, args -> runtime.dispose());
        return runtime;
    }

    private static String typeOf(GraphModel.Node node) {
        String key = node.typeId();
        int hash = key.indexOf('#');
        return hash < 0 ? key : key.substring(0, hash);
    }

    static ComponentInstance asInstance(Object reference, String what) {
        if (reference instanceof ComponentInstance found) return found;
        throw new IllegalStateException(what + " needs a component reference, got "
                + (reference == null ? "nothing" : reference.getClass().getSimpleName()));
    }

    /**
     * Значение для человека: у виджета тип и идентификатор, у компонента имя, содержимое коллекций по одному.
     */
    private static String printed(Object value) {
        if (value == null) return "None";
        if (value instanceof ComponentInstance made) return made.definition().id();
        if (value instanceof Widget widget) {
            String id = widget.id();
            return widget.getClass().getSimpleName() + (id == null || id.isEmpty() ? "" : "#" + id);
        }
        if (value instanceof java.util.Collection<?> items) {
            return items.stream().map(GraphRuntime::printed).collect(java.util.stream.Collectors.joining(", ", "[", "]"));
        }
        if (value instanceof Map<?, ?> map) {
            return map.entrySet().stream().map(entry -> printed(entry.getKey()) + ": " + printed(entry.getValue()))
                    .collect(java.util.stream.Collectors.joining(", ", "{", "}"));
        }
        return ParamType.text(value);
    }

    /**
     * Приводит значение из провода к типу: запись числа читается, число печатается, дробное без остатка становится целым.
     *
     * @param type  тип
     * @param value значение
     * @return значение этого типа
     */
    public static Object convert(ParamType type, Object value) {
        Object converted = value;
        if (value instanceof String text && type.textual() && type != ParamType.STRING) {
            converted = type.parse(text, LoadContext.DEFAULT);
        } else if (value != null && type == ParamType.STRING) {
            converted = ParamType.text(value);
        }
        return type.coerce(converted);
    }

    private static Object filled(Contract.Arg arg, Object value) {
        return value == null ? arg.type().defaultValue() : convert(arg.type(), value);
    }

    /**
     * Виджет, на который указывает значение провода.
     */
    private static Widget asWidget(Object reference, String what) {
        if (reference instanceof Widget found) return found;
        if (reference instanceof ComponentInstance made) return made.widget();
        throw new IllegalStateException(what + " needs a widget reference, got "
                + (reference == null ? "nothing" : reference.getClass().getSimpleName()));
    }

    private static ChildContainer container(Widget found) {
        if (found instanceof ChildContainer panel) return panel;
        String name = found.id() == null ? "" : "'" + found.id() + "' ";
        throw new IllegalStateException("Widget " + name + "(" + found.getClass().getSimpleName()
                + ") cannot hold child widgets");
    }

    /**
     * @return компонент, граф которого выполняется: его параметры, события и анимации
     */
    public ComponentInstance instance() {
        return instance;
    }

    Args eventArgs() {
        return eventArgs;
    }

    /**
     * @return отправитель события, которое запустило пользовательское событие: источник подписки или пусто
     */
    Object sender() {
        return sender;
    }

    /**
     * Печатает значение ноды {@code Debug.Print}: в журнал запуска редактора, а в игре в её лог с именем компонента.
     */
    public void print(Object value) {
        String text = printed(value);
        if (loadContext != null && loadContext.print() != null) loadContext.print().accept(text);
        else LOGGER.info("[{}] {}", instance.definition().id(), text);
    }

    Object variable(String name) {
        return variables.get(name);
    }

    Object local(String name) {
        return frames.peek().locals.get(name);
    }

    void setLocal(Contract.Param variable, Object value) {
        frames.peek().locals.put(variable.name(), convert(variable.type(), value));
    }

    void returns(Map<String, Object> results) {
        frames.peek().results = results;
    }

    /**
     * Вызывает функцию автора. Она исполняется целиком внутри шага вызвавшей её ноды, поэтому отладчик в ней не
     * останавливается.
     *
     * @param function функция
     * @param inputs   значения входов; недостающие получают значение типа по умолчанию
     * @return значения всех выходов
     */
    Map<String, Object> callFunction(FunctionDefinition function, Map<String, Object> inputs) {
        GraphProgram body = program.functions().get(function.name());
        if (frames.size() >= MAX_CALL_DEPTH) {
            throw new IllegalStateException("Functions call each other more than " + MAX_CALL_DEPTH
                    + " levels deep at '" + function.name() + "'; does the function call itself without an exit?");
        }
        Map<String, Object> arguments = new LinkedHashMap<>();
        for (Contract.Arg input : function.inputs())
            arguments.put(input.name(), filled(input, inputs.get(input.name())));
        Frame frame = new Frame();
        for (Contract.Param local : function.locals()) frame.locals.put(local.name(), local.value());
        String entry = body.model().nodes().stream()
                .filter(node -> typeOf(node).equals(FunctionDefinition.ENTRY)).findFirst().orElseThrow().id();
        Args previousArgs = eventArgs;
        eventArgs = Args.of(arguments);
        frames.push(frame);
        try {
            GraphExecutor functionExecutor = functionExecutors.get(function.name());
            if (functionExecutor == null) {
                functionExecutor = body.executor(this).maxSteps(MAX_STEPS);
                functionExecutors.put(function.name(), functionExecutor);
            }
            functionExecutor.fire(body.model(), entry);
        } finally {
            frames.pop();
            eventArgs = previousArgs;
        }
        Map<String, Object> results = new LinkedHashMap<>();
        for (Contract.Arg output : function.outputs()) {
            results.put(output.name(), filled(output, frame.results.get(output.name())));
        }
        return results;
    }

    /**
     * Вычисляет функцию без входов, к которой привязано свойство.
     *
     * @param name имя функции
     * @return значение её единственного выхода
     */
    public Object evaluate(String name) {
        FunctionDefinition function = instance.definition().contract().function(name).orElseThrow();
        return callFunction(function, Map.of()).get(function.outputs().get(0).name());
    }

    /**
     * Ссылка на виджет дерева: у виджета с контрактом это его экземпляр, у остальных — сам виджет.
     */
    Object reference(String widgetId) {
        Widget found = widget(widgetId);
        return found instanceof dev.sixik.unigui.xaml.component.ComponentHost host ? host.instance() : found;
    }

    /**
     * Виджет ноды: названный атрибутом {@code Target} или пришедший по проводу.
     */
    Widget target(String widgetId, Object reference, String what) {
        return widgetId == null ? asWidget(reference, what) : widget(widgetId);
    }

    void setVariable(String name, Object value) {
        Contract.Param declared = instance.definition().contract().var(name).orElseThrow();
        Object stored = convert(declared.type(), value);
        variables.put(name, stored);
        instance.publishVariable(name, stored);
    }

    /**
     * Задаёт переменную графа из Java.
     *
     * @param name  имя переменной контракта
     * @param value значение
     */
    public void variableValue(String name, Object value) {
        setVariable(name, value);
    }

    /**
     * Вызывает функцию документа из Java.
     *
     * @param name   имя функции
     * @param inputs значения входов
     * @return значения выходов
     * @throws IllegalArgumentException если функции нет
     */
    public Map<String, Object> call(String name, Map<String, Object> inputs) {
        FunctionDefinition function = instance.definition().contract().function(name).orElseThrow(
                () -> new IllegalArgumentException("No function '" + name + "' in " + instance.definition().id()));
        return callFunction(function, inputs);
    }

    /**
     * @return значение переменной графа; нужно тестам и отладке
     */
    public Object variableValue(String name) {
        return variables.get(name);
    }

    /**
     * Подключает отладчик: он получает остановки и управляет ими. Без отладчика запуски идут до конца без пауз.
     *
     * @param value отладчик или {@code null}
     */
    public void debugger(GraphDebugger value) {
        this.debugger = value;
        if (value != null) {
            value.bind(new GraphDebugger.Control() {
                @Override
                public void resume() {
                    continuePaused(false);
                }

                @Override
                public void step() {
                    continuePaused(true);
                }
            });
        }
    }

    private void fire(String nodeId, Args args, Object eventSender) {
        fire(new Fire(nodeId, args, eventSender, Map.of()));
    }

    private void fire(Fire request) {
        if (running) {
            // Вложенный запуск (пользовательское событие из ноды) идёт тут же и без остановок.
            runNested(request);
            return;
        }
        if (paused != null) {
            queued.add(request); // запуск стоит: новые события ждут его конца
            return;
        }
        start(request);
    }

    private void runNested(Fire request) {
        Args previousArgs = eventArgs;
        Object previousSender = sender;
        eventArgs = request.args();
        sender = request.sender();
        if (trace != null) trace.begin(request.nodeId());
        String error = null;
        GraphExecutor.Run outer = active;
        try {
            active = executor.begin(program.model(), request.nodeId()).restore(request.outputs());
            active.resume(node -> false, false);
        } catch (RuntimeException failure) {
            error = failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
            throw failure;
        } finally {
            active = outer;
            eventArgs = previousArgs;
            sender = previousSender;
            if (trace != null) trace.end(error);
        }
    }

    private void start(Fire request) {
        GraphExecutor.Run run = executor.begin(program.model(), request.nodeId()).restore(request.outputs());
        if (trace != null) trace.begin(request.nodeId());
        drive(run, request, true, false);
    }

    /**
     * Ведёт запуск до остановки или конца. Данные события выставляются на время хода и возвращаются после: пока запуск
     * стоит, они не должны подменять данные других вызовов.
     */
    private void drive(GraphExecutor.Run run, Fire request, boolean checkFirst, boolean singleStep) {
        Args previousArgs = eventArgs;
        Object previousSender = sender;
        eventArgs = request.args();
        sender = request.sender();
        running = true;
        active = run;
        String error = null;
        boolean stopped = false;
        try {
            if (singleStep) {
                run.step();
                stopped = !run.finished();
            } else {
                run.resume(node -> debugger != null && debugger.isBreakpoint(node.id()), checkFirst);
                stopped = !run.finished();
            }
        } catch (RuntimeException failure) {
            error = failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
            throw failure;
        } finally {
            running = false;
            active = null;
            eventArgs = previousArgs;
            sender = previousSender;
            if (stopped) {
                paused = new Paused(run, request);
                GraphModel.Node next = run.next();
                if (debugger != null) {
                    debugger.paused(new GraphDebugger.Pause(next.id(), request.nodeId(), typeOf(next)));
                }
            } else {
                paused = null;
                if (debugger != null) debugger.resumed();
                if (trace != null) trace.end(error);
            }
        }
        if (!stopped) drainQueue();
    }

    private void continuePaused(boolean singleStep) {
        Paused current = paused;
        if (current == null) return;
        paused = null;
        if (debugger != null) debugger.resumed();
        drive(current.run(), current.fire(), false, singleStep);
    }

    private void drainQueue() {
        while (paused == null && !running && !queued.isEmpty()) start(queued.poll());
    }

    /**
     * Включает запись хода графа для отладчика.
     *
     * @param value запись или {@code null}, чтобы выключить
     */
    public void trace(GraphTrace value) {
        this.trace = value;
        executor.trace(value);
    }

    /**
     * Запуск от синхронного события: нода, которая поднимает своё же событие, не должна уйти в бесконечную рекурсию.
     */
    private void fireGuarded(String nodeId, String event, Args args) {
        if (++depth > MAX_CALL_DEPTH) {
            depth = 0;
            throw new IllegalStateException("Event '" + event + "' raises itself more than " + MAX_CALL_DEPTH
                    + " levels deep; does its On node lead back to Raise?");
        }
        try {
            fire(nodeId, args, null);
        } finally {
            if (depth > 0) depth--;
        }
    }

    void callCustom(String name, Args args, Object eventSender) {
        GraphProgram.CustomEvent event = program.customEvents().get(name);
        if (event == null) throw new IllegalStateException("No custom event '" + name + "'");
        if (++depth > MAX_CALL_DEPTH) {
            depth = 0;
            throw new IllegalStateException("Custom events call each other more than " + MAX_CALL_DEPTH
                    + " levels deep at '" + name + "'; is a custom event calling itself?");
        }
        try {
            fire(event.nodeId(), args, eventSender);
        } finally {
            if (depth > 0) depth--;
        }
    }

    /**
     * Откладывает продолжение цепочки после ноды-задержки. Повторный запуск той же ноды пока она ждёт заменяет
     * прежнее ожидание (задержка «перезапускаемая»), а не складывает их.
     */
    void schedule(String nodeId, double seconds) {
        pending.put(nodeId, new Pending(Math.max(0.0, seconds),
                new Fire(nodeId, eventArgs, sender, active == null ? Map.of() : active.outputs())));
    }

    void cancel(String nodeId) {
        pending.remove(nodeId);
    }

    private void advance(float seconds) {
        if (pending.isEmpty() || paused != null) return; // пока запуск стоит, время графа заморожено
        List<Map.Entry<String, Pending>> due = new ArrayList<>();
        for (Iterator<Map.Entry<String, Pending>> it = pending.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, Pending> entry = it.next();
            double left = entry.getValue().remaining() - seconds;
            if (left <= 0.0) {
                due.add(Map.entry(entry.getKey(), entry.getValue()));
                it.remove();
            } else {
                entry.setValue(new Pending(left, entry.getValue().fire()));
            }
        }
        for (Map.Entry<String, Pending> entry : due) {
            for (GraphModel.Wire wire : program.model().outgoing(entry.getKey(), "then")) {
                Fire from = entry.getValue().fire();
                fire(new Fire(wire.toNode(), from.args(), from.sender(), from.outputs()));
            }
        }
    }

    ComponentInstance create(String componentId, Args args) {
        dev.sixik.unigui.xaml.component.ComponentDefinition definition = dev.sixik.unigui.xaml.component.Library.in(
                instance.definition().contract().library(), () -> Components.find(componentId)).orElseThrow(
                () -> new IllegalStateException("No widget '" + componentId + "' to create"));
        dev.sixik.unigui.xaml.component.ComponentHost host =
                new dev.sixik.unigui.xaml.component.ComponentHost(definition, schema);
        host.instance().set(args);
        host.build(loadContext);
        ComponentInstance made = host.instance();
        created.add(made);
        return made;
    }

    Widget createWidget(String widgetType) {
        TypeInfo<?> type = schema.types().stream()
                .filter(candidate -> WidgetMembers.tagOf(candidate.name()).equals(widgetType))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No widget type '" + widgetType + "' is registered"));
        Widget made = type.create();
        createdWidgets.add(made);
        return made;
    }

    void addChild(Widget target, Object child) {
        Widget made = asWidget(child, "Widget.AddChild");
        ChildContainer panel = container(target);
        panel.addChild(made);
        panel.applyQueuedMutations();
    }

    void clearChildren(Widget target) {
        ChildContainer panel = container(target);
        created.removeIf(made -> {
            boolean inside = made.widget().parent() == panel;
            if (inside) made.widget().dispose();
            return inside;
        });
        createdWidgets.removeIf(made -> {
            boolean inside = made.parent() == panel;
            if (inside) made.dispose();
            return inside;
        });
        panel.clearChildren();
        panel.applyQueuedMutations();
    }

    /**
     * Подписывает пользовательское событие на исходящее событие другого компонента. Аргументы события передаются
     * обработчику по именам; недостающие остаются пустыми, а {@code sender} — ссылка на компонент-источник.
     *
     * @param captured значения, заданные при подписке: обработчик получает их вместе с аргументами события
     */
    void bind(Object target, String event, String handler, Map<String, Object> captured) {
        ComponentInstance source = asInstance(target, "Dispatcher.Bind");
        GraphProgram.CustomEvent custom = program.customEvents().get(handler);
        EventSubscription subscription = source.onEvent(event, args -> {
            Map<String, Object> values = new LinkedHashMap<>();
            for (Contract.Arg arg : custom.args())
                if (args.has(arg.name())) values.put(arg.name(), args.get(arg.name()));
            values.putAll(captured);
            callCustom(handler, Args.of(values), source);
        });
        bindings.add(new Binding(source, event, subscription));
    }

    void unbind(Object target, String event) {
        ComponentInstance source = asInstance(target, "Dispatcher.Unbind");
        bindings.removeIf(binding -> {
            boolean match = binding.target() == source && binding.event().equals(event);
            if (match) binding.subscription().unsubscribe();
            return match;
        });
    }

    private void dispose() {
        pending.clear();
        for (Binding binding : bindings) binding.subscription().unsubscribe();
        bindings.clear();
        for (ComponentInstance made : created) made.widget().dispose();
        created.clear();
        for (Widget made : createdWidgets) made.dispose();
        createdWidgets.clear();
    }

    /**
     * Задаёт свойство виджета внутри компонента. Строка разбирается конвертером свойства (так же, как в
     * документе), остальные значения подставляются по типу.
     *
     * @param widget   виджет
     * @param property имя свойства
     * @param value    значение
     * @throws IllegalStateException если виджета или свойства нет
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    void setWidgetProperty(Widget widget, String property, Object value) {
        PropertyInfo info = propertyOf(widget, property);
        if (value instanceof String text) {
            info.apply(widget, text, loadContext);
        } else {
            info.set(widget, ParamType.adapt(value, info.valueType()), loadContext);
        }
    }

    /**
     * Читает свойство виджета внутри компонента. Значения без своего типа в графе (перечисления, размеры, отступы)
     * отдаются текстом, который примет та же нода записи.
     *
     * @param widget   виджет
     * @param property имя свойства
     * @return значение или {@code null}
     * @throws IllegalStateException если виджета нет или свойство не читается
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    Object widgetProperty(Widget widget, String property) {
        PropertyInfo info = propertyOf(widget, property);
        if (!info.readable()) {
            throw new IllegalStateException(widget.getClass().getSimpleName() + "." + property + " cannot be read");
        }
        return ParamType.needsText(info.valueType()) ? info.readText(widget) : info.get(widget);
    }

    private Widget widget(String widgetId) {
        return Xaml.find(instance.widget(), widgetId).orElseThrow(() -> new IllegalStateException(
                "Component " + instance.definition().tag().local() + " has no widget with id '" + widgetId + "'"));
    }

    private PropertyInfo<?, ?> propertyOf(Widget widget, String property) {
        TypeInfo<?> type = schema.typeOf(widget.getClass()).orElseThrow(() -> new IllegalStateException(
                "No XAML type is registered for " + widget.getClass().getSimpleName()));
        return type.property(property).orElseThrow(() -> new IllegalStateException(
                widget.getClass().getSimpleName() + " has no property '" + property + "'"));
    }

    /**
     * Один вызов функции: её локальные переменные и то, что она вернула.
     */
    private static final class Frame {
        private final Map<String, Object> locals = new LinkedHashMap<>();
        private Map<String, Object> results = Map.of();
    }

    private record Pending(double remaining, Fire fire) {
    }

    private record Binding(ComponentInstance target, String event, EventSubscription subscription) {
    }

    /**
     * Запуск графа с входа: что выполнять и с какими данными события.
     */
    private record Fire(String nodeId, Args args, Object sender, Map<String, Map<String, Object>> outputs) {
    }

    /**
     * Остановленный запуск: ждёт продолжения, данные события нужны, пока он не закончится.
     */
    private record Paused(GraphExecutor.Run run, Fire fire) {
    }
}

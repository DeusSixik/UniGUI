package dev.sixik.unigui.xaml.component;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.layout.LayoutSize;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.layout.engine.StackLayoutAdapter;
import dev.sixik.unigui.widgets.containers.PanelWidget;
import dev.sixik.unigui.xaml.UiDocument;
import dev.sixik.unigui.xaml.UiValue;
import dev.sixik.unigui.xaml.bind.XamlBindingSession;
import dev.sixik.unigui.xaml.bind.XamlCommandRegistry;
import dev.sixik.unigui.xaml.load.*;
import dev.sixik.unigui.xaml.logic.GraphDebugger;
import dev.sixik.unigui.xaml.logic.GraphRuntime;
import dev.sixik.unigui.xaml.logic.GraphTrace;
import dev.sixik.unigui.xaml.schema.LoadContext;
import dev.sixik.unigui.xaml.schema.PropertyInfo;
import dev.sixik.unigui.xaml.schema.Schema;
import dev.sixik.unigui.xaml.schema.TypeInfo;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Виджет, в котором живёт один экземпляр компонента.
 *
 * <p>Хост — обычный контейнер с единственным ребёнком (телом компонента), поэтому его можно положить в любой
 * контейнер, задать ему размер и найти по {@code id}. Тело строится не в конструкторе, а когда загрузчик закончил
 * применять свойства-параметры ({@link #build(LoadContext)}), чтобы у тела уже были значения параметров, команды и
 * резолвер текстур вызывающего документа.</p>
 */
public final class ComponentHost extends PanelWidget {
    /**
     * Предел вложенности компонентов друг в друга; защита от компонента, который содержит сам себя.
     */
    private static final int MAX_NESTING = 32;
    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);
    /**
     * Префикс служебных команд, через которые {@code {Raise}} доходит до события экземпляра.
     */
    private static final String RAISE_PREFIX = "@raise:";

    private final ComponentDefinition definition;
    private final Schema schema;
    private final ComponentInstance instance;
    private final java.util.List<Computed> computed = new java.util.ArrayList<>();
    private LoadedScreen<Widget> body;
    private String key = "";
    private LoadOptions.NodeObserver observer;
    private GraphTrace trace;
    private LoadOptions base = LoadOptions.DEFAULT;
    private GraphDebugger debugger;
    private boolean still;
    /**
     * Значения экрана до {@code Construct}: параметры и переменные по именам.
     */
    private Args arguments;

    /**
     * Создаёт хост без тела.
     *
     * @param definition определение компонента
     * @param schema     схема, по которой загружается тело (в ней же ищутся вложенные компоненты)
     */
    public ComponentHost(ComponentDefinition definition, Schema schema) {
        if (definition == null || schema == null)
            throw new IllegalArgumentException("definition and schema are required");
        this.definition = definition;
        this.schema = schema;
        this.instance = new ComponentInstance(definition, this);
    }

    /**
     * Проверяет совместимость типов и возвращает запись значения в свойство.
     */
    private static Consumer<Object> binder(Contract.Param declared, PropertyTarget target, String what) {
        Class<?> wanted = target.valueType();
        if (declared.type() == ParamType.STRING && ParamType.needsText(wanted)) {
            return value -> applyText(declared, target, what, value);
        }
        if (!declared.type().fits(wanted)) {
            throw new IllegalArgumentException(what + " '" + declared.name() + "' is "
                    + declared.type().name() + " but '" + target.name() + "' expects "
                    + wanted.getSimpleName());
        }
        return value -> {
            if (value != null) target.setValue(ParamType.adapt(value, wanted));
        };
    }

    /**
     * Значение-текст разбирает конвертер свойства; пустая строка значит «не задано» и оставляет значение свойства.
     */
    private static void applyText(Contract.Param declared, PropertyTarget target, String what,
                                  Object value) {
        String text = value == null ? "" : String.valueOf(value);
        if (text.isEmpty()) return;
        try {
            target.setText(text);
        } catch (RuntimeException failure) {
            throw new IllegalArgumentException(what + " '" + declared.name() + "': '" + text + "' is not a valid value of '"
                    + target.name() + "': " + failure.getMessage(), failure);
        }
    }

    private static void requireOnlyName(UiValue.Extension use, String extension) {
        if (use.positional().size() > 1 || !use.named().isEmpty()) {
            throw new IllegalArgumentException(extension + " takes a single name, for example {"
                    + extension + " Name}");
        }
    }

    private static String literal(UiValue value) {
        if (value == null) return null;
        if (value instanceof UiValue.Literal matchedLiteral1) return matchedLiteral1.text();
        throw new IllegalArgumentException("The name must be plain text, not a nested expression");
    }

    /**
     * Загружает документ {@code <Component>} как целый экран (см. {@link #asScreen}): контракт берёт значения по
     * умолчанию, граф работает, а масштаб берётся из {@code <Screen>}, если он стоит корнем тела.
     *
     * @param definition определение
     * @param schema     схема типов
     * @param options    настройки загрузки экрана
     * @return экран; корень — хост компонента, закрытие экрана останавливает граф
     */
    public static LoadedScreen<Widget> screen(ComponentDefinition definition, Schema schema, LoadOptions options) {
        ComponentHost host = new ComponentHost(definition, schema).asScreen(options)
                .observe(options.nodeObserver());
        // Экран мода в редакторе: самого мода нет, поэтому показываются образцы данных из его контракта.
        host.arguments = options.arguments() != null ? options.arguments()
                : options.contract() == null ? samples(definition.contract()) : null;
        host.build(new LoadContext(options.textureResolver(), options.commands(), options.print(), options.fontResolver()));
        XamlBindingSession session = new XamlBindingSession().onClose(() -> {
            host.instance.dispose();
            host.body.close();
        });
        return new LoadedScreen<>(host, host.body.scaleProvider(), host.body.scaleWithMinecraftGui(), session);
    }

    /**
     * Образцы данных мода, которые подходят контракту: значение не того типа пропускается, а не ломает предпросмотр.
     *
     * @param contract контракт экрана
     * @return значения по именам; пусто, если экран не принадлежит моду
     */
    public static Args samples(Contract contract) {
        UiContract mod = contract.provided().orElse(null);
        if (mod == null || mod.samples().isEmpty()) return Args.empty();
        java.util.Map<String, Object> usable = new java.util.LinkedHashMap<>();
        mod.samples().forEach((name, value) -> {
            Contract.Param declared = contract.param(name).or(() -> contract.var(name)).orElse(null);
            if (declared == null) return;
            try {
                usable.put(name, declared.type().coerce(value));
            } catch (IllegalArgumentException wrongType) {
                // образец устарел относительно типа: предпросмотр обходится без него
            }
        });
        return Args.of(usable);
    }

    /**
     * Ключ экземпляра: стабильный идентификатор записи, которую он показывает (например, id товара). По ключу
     * экземпляр находит {@link Components#byKey(Widget, String)}, поэтому обновить одну карточку каталога можно, не
     * перебирая остальные.
     *
     * @return ключ или пустая строка
     */
    public String key() {
        return key;
    }

    /**
     * Задаёт ключ экземпляра.
     *
     * @param value ключ; {@code null} означает пустой
     * @return этот хост
     */
    public ComponentHost key(String value) {
        this.key = value == null ? "" : value;
        return this;
    }

    /**
     * Подписывает наблюдателя на создание виджетов тела: предпросмотр редактора по нему сопоставляет узлы документа
     * компонента с виджетами. Вызывается до {@link #build}.
     *
     * @param value наблюдатель или {@code null}
     * @return этот хост
     */
    public ComponentHost observe(LoadOptions.NodeObserver value) {
        this.observer = value;
        return this;
    }

    /**
     * Включает запись хода графа. Вызывается до {@link #build}, чтобы в записи оказался и запуск от {@code Construct}.
     *
     * @param value запись или {@code null}
     * @return этот хост
     */
    public ComponentHost traceTo(GraphTrace value) {
        this.trace = value;
        return this;
    }

    /**
     * Замораживает анимации: виджет показывает обычный вид, даже если граф запускает их при создании. Вызывается до
     * {@link #build}.
     *
     * @return этот хост
     */
    public ComponentHost still() {
        this.still = true;
        return this;
    }

    /**
     * Подключает отладчик графа. Вызывается до {@link #build}.
     *
     * @param value отладчик или {@code null}
     * @return этот хост
     */
    public ComponentHost debugTo(GraphDebugger value) {
        this.debugger = value;
        return this;
    }

    /**
     * @return экземпляр: параметры и события
     */
    public ComponentInstance instance() {
        return instance;
    }

    /**
     * @return определение компонента
     */
    public ComponentDefinition definition() {
        return definition;
    }

    /**
     * @return построенное тело вместе с настройками масштаба его {@code <Screen>}; пусто до {@link #build}
     */
    public java.util.Optional<LoadedScreen<Widget>> screen() {
        return java.util.Optional.ofNullable(body);
    }

    /**
     * @return {@code true}, если тело уже построено
     */
    public boolean built() {
        return body != null;
    }

    /**
     * Строит тело из документа компонента. Повторный вызов ничего не делает.
     *
     * @param context текстуры и команды документа, в который вставлен компонент
     * @throws XamlLoadException     если тело не загружается; сообщение содержит имя компонента
     * @throws IllegalStateException если компоненты вложены глубже {@value #MAX_NESTING} уровней
     */
    public void build(LoadContext context) {
        build(context, base);
    }

    /**
     * Делает хост целым экраном, а не вставкой в чужой документ: тело видит источники привязок, расширения разметки
     * и строгость из настроек загрузки, а сам хост занимает всё отведённое место. Вызывается до {@link #build}.
     *
     * @param options настройки загрузки экрана
     * @return этот хост
     */
    public ComponentHost asScreen(LoadOptions options) {
        this.base = options;
        layout(style -> style.sizePercent(100.0f, 100.0f));
        return this;
    }

    /**
     * Задаёт значения параметров и переменных, которые применяются при сборке до события {@code Construct}.
     *
     * @param values значения по именам или {@code null}
     * @return этот хост
     */
    public ComponentHost arguments(Args values) {
        this.arguments = values;
        return this;
    }

    private void applyArguments(Args values) {
        for (var entry : values.asMap().entrySet()) {
            String name = entry.getKey();
            if (definition.contract().param(name).isPresent()) instance.set(name, entry.getValue());
            else if (definition.contract().var(name).isPresent()) instance.variable(name, entry.getValue());
            else
                throw new IllegalArgumentException("Screen " + definition.tag().local() + " has no parameter or variable '"
                        + name + "'. Parameters: " + definition.contract().paramNames() + ".");
        }
    }

    private void build(LoadContext context, LoadOptions base) {
        if (body != null) return;
        int[] depth = DEPTH.get();
        if (depth[0] >= MAX_NESTING) {
            throw new IllegalStateException("Components are nested more than " + MAX_NESTING
                    + " levels deep at '" + definition.id() + "'; a component probably contains itself.");
        }
        depth[0]++;
        LoadedScreen<Widget> loaded;
        try {
            MarkupExtensionRegistry extensions = base.extensions().copy()
                    .replace("Param", paramExtension())
                    .replace("Var", varExtension())
                    .replace("Function", functionExtension())
                    .replace("Raise", raiseExtension());
            LoadOptions options = base
                    .textureResolver(context.textures())
                    .fontResolver(context.fontResolver())
                    .commands(commandsFor(context.commands()))
                    .extensions(extensions)
                    .print(context.print())
                    .nodeObserver(observer)
                    // Контракт мода относится к самому экрану, а не к виджетам внутри него.
                    .contract(null)
                    .arguments(null);
            loaded = new XamlLoader(schema, options).loadScreen(UiDocument.of(definition.body()));
        } catch (XamlLoadException failure) {
            var location = failure.diagnostics().isEmpty()
                    ? definition.location() : failure.diagnostics().get(0).location();
            throw new XamlLoadException("In component '" + definition.id() + "': " + failure.getMessage(),
                    location, failure);
        } finally {
            depth[0]--;
        }
        body = loaded;
        addChild(loaded.root());
        applyQueuedMutations();
        instance.animations(new dev.sixik.unigui.xaml.animation.WidgetAnimations(definition.contract().animations(),
                definition.body(), loaded.root(), schema, context));
        if (still) instance.animations().freeze();
        definition.applyBehaviors(instance);
        GraphRuntime runtime = null;
        if (!definition.graph().isEmpty() || !definition.contract().functions().isEmpty()
                || definition.contract().provided().isPresent()) {
            runtime = GraphRuntime.attach(instance, definition.program(), schema, context);
            instance.runtime(runtime);
            if (trace != null) runtime.trace(trace);
            if (debugger != null) runtime.debugger(debugger);
        }
        if (arguments != null) applyArguments(arguments);
        instance.construct();
        if (runtime != null && !computed.isEmpty()) {
            GraphRuntime source = runtime;
            refreshComputed(source);
            instance.onTick(seconds -> refreshComputed(source));
        }
    }

    /**
     * Пересчитывает привязки к функциям. Упавшая функция отключается, чтобы ошибка не повторялась каждый кадр.
     */
    private void refreshComputed(GraphRuntime runtime) {
        for (java.util.Iterator<Computed> it = computed.iterator(); it.hasNext(); ) {
            Computed binding = it.next();
            try {
                Object value = runtime.evaluate(binding.function);
                if (binding.known && java.util.Objects.equals(binding.last, value)) continue;
                binding.last = value;
                binding.known = true;
                binding.apply.accept(value);
            } catch (RuntimeException failure) {
                it.remove();
                throw failure;
            }
        }
    }

    /**
     * {@code {Function Name}}: свойство показывает результат чистой функции графа и пересчитывается каждый кадр.
     */
    private MarkupExtension functionExtension() {
        return (context, use, target) -> {
            requireOnlyName(use, "Function");
            String name = literal(use.argument("Name", 0));
            var function = definition.contract().function(name == null ? "" : name.trim()).orElseThrow(
                    () -> new IllegalArgumentException("Component " + definition.tag().local()
                            + " has no function '" + name + "'."));
            if (!function.bindable()) {
                throw new IllegalArgumentException("Function '" + function.name() + "' cannot be bound: it must be pure, "
                        + "without inputs and with exactly one output");
            }
            Contract.Arg output = function.outputs().get(0);
            Contract.Param declared = new Contract.Param(function.name(), output.type(), null,
                    output.type().defaultValue(), "", function.location());
            computed.add(new Computed(function.name(), binder(declared, target, "Function")));
        };
    }

    /**
     * {@code {Param Name}}: подставляет значение параметра и следит за его изменениями.
     */
    private MarkupExtension paramExtension() {
        return (context, use, target) -> {
            requireOnlyName(use, "Param");
            String name = literal(use.argument("Name", 0));
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("Param requires a parameter name, for example {Param Title}");
            }
            Contract.Param declared = definition.contract().param(name.trim()).orElseThrow(
                    () -> new IllegalArgumentException("Component " + definition.tag().local()
                            + " has no parameter '" + name.trim() + "'. Declared: "
                            + definition.contract().paramNames() + "."));
            Consumer<Object> apply = binder(declared, target, "Parameter");
            apply.accept(instance.get(declared.name()));
            instance.onParamChanged(declared.name(), apply);
        };
    }

    /**
     * {@code {Var Name}}: подставляет значение переменной графа и следит за её изменениями.
     */
    private MarkupExtension varExtension() {
        return (context, use, target) -> {
            requireOnlyName(use, "Var");
            String name = literal(use.argument("Name", 0));
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("Var requires a variable name, for example {Var Count}");
            }
            Contract.Param declared = definition.contract().var(name.trim()).orElseThrow(
                    () -> new IllegalArgumentException("Component " + definition.tag().local()
                            + " has no variable '" + name.trim() + "'."));
            Consumer<Object> apply = binder(declared, target, "Variable");
            apply.accept(declared.value());
            instance.onVariableChanged(declared.name(), apply);
        };
    }

    /**
     * {@code {Raise Event}}: превращает действие свойства (например, клик) в исходящее событие компонента.
     */
    private MarkupExtension raiseExtension() {
        return (context, use, target) -> {
            requireOnlyName(use, "Raise");
            String name = literal(use.argument("Name", 0));
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("Raise requires an event name, for example {Raise Buy}");
            }
            Contract.Event event = definition.contract().event(name.trim()).orElseThrow(
                    () -> new IllegalArgumentException("Component " + definition.tag().local()
                            + " has no event '" + name.trim() + "'. Declared: "
                            + definition.contract().eventNames() + "."));
            if (event.direction() != Contract.Direction.OUT) {
                throw new IllegalArgumentException("Event '" + event.name() + "' is incoming and cannot be raised "
                        + "from the component body");
            }
            target.setText(RAISE_PREFIX + event.name());
        };
    }

    /**
     * Команды тела: все команды документа-владельца плюс служебные команды {@code @raise:Событие}. Аргументы
     * события приходят от источника: от события вложенного компонента или из изменившегося значения виджета; остальные
     * берутся из параметров с теми же именами.
     */
    private XamlCommandRegistry commandsFor(XamlCommandRegistry outer) {
        XamlCommandRegistry registry = XamlCommandRegistry.empty();
        // Оригинальные объекты, а не обёртки: иначе параметризованная команда перестала бы быть параметризованной.
        for (String name : outer.names()) outer.command(name).ifPresent(command -> registry.register(name, command));
        for (Contract.Event event : definition.contract().events()) {
            if (event.direction() != Contract.Direction.OUT) continue;
            registry.register(RAISE_PREFIX + event.name(), (source, cause) -> {
                // Пока тело собирается, значения приходят из документа, а не от пользователя.
                if (body != null) instance.emit(event.name(), argsFor(event, source, cause));
            });
        }
        return registry;
    }

    private Args argsFor(Contract.Event event, Widget source, dev.sixik.unigui.api.event.Event cause) {
        Map<String, Object> carried = carried(source, cause);
        Map<String, Object> values = new LinkedHashMap<>();
        for (Contract.Arg arg : event.args()) {
            Object value;
            if (carried.containsKey(arg.name())) value = carried.get(arg.name());
            else if (definition.contract().param(arg.name()).isPresent()) value = instance.get(arg.name());
            else continue;
            try {
                values.put(arg.name(), arg.type().coerce(value));
            } catch (IllegalArgumentException mismatch) {
                // значение с таким именем другого типа: аргумент остаётся пустым, а не ломает клик
            }
        }
        return Args.of(values);
    }

    /**
     * Данные, которые принёс источник: аргументы события компонента или значения из {@code payload} действий виджета.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private Map<String, Object> carried(Widget source, dev.sixik.unigui.api.event.Event cause) {
        if (cause instanceof ComponentEvent component) return component.args().asMap();
        Map<String, Object> values = new LinkedHashMap<>();
        TypeInfo<?> type = source == null ? null : schema.typeOf(source.getClass()).orElse(null);
        if (type == null) return values;
        for (PropertyInfo<?, ?> action : type.properties()) {
            if (!action.action() || action.payload().isEmpty()) continue;
            String name = action.payload().substring(0, action.payload().indexOf(':'));
            PropertyInfo value = type.property(name).orElse(null);
            if (value != null && value.readable()) values.put(name, value.get(source));
        }
        return values;
    }

    @Override
    public void measure(LayoutContext context) {
        if (visibility() == Visibility.COLLAPSED) {
            setDesiredSize(LayoutSize.ZERO);
            return;
        }
        applyQueuedMutations();
        LayoutSize measured = StackLayoutAdapter.measure(children(), context, layoutStyle());
        setDesiredSize(resolveDesiredSize(context, measured.width(), measured.height()));
    }

    @Override
    public void arrange(RectView bounds) {
        commitLayoutBounds(bounds);
        if (visibility() == Visibility.COLLAPSED) return;
        applyQueuedMutations();
        StackLayoutAdapter.arrange(children(), bounds, layoutStyle());
    }

    @Override
    public void tick(FrameContext frame) {
        instance.flush();
        instance.advance(frame.deltaSeconds());
        super.tick(frame);
    }

    @Override
    public void dispose() {
        instance.dispose();
        if (body != null) body.close();
        super.dispose();
    }

    /**
     * Свойство, привязанное к функции: последнее значение хранится, чтобы не трогать виджет каждый кадр.
     */
    private static final class Computed {
        private final String function;
        private final Consumer<Object> apply;
        private Object last;
        private boolean known;

        private Computed(String function, Consumer<Object> apply) {
            this.function = function;
            this.apply = apply;
        }
    }
}

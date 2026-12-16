package dev.sixik.unigui.xaml.component;

import dev.sixik.unigui.xaml.SourceLocation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Что компонент показывает снаружи: параметры, которые ему задают, и события, которыми он обменивается с
 * внешним миром.
 *
 * <p>Контракт описывает только форму. Он одинаково проверяет документ, Java-вызов и (позже) граф нод, поэтому
 * опечатка в имени параметра или несовпадение типа находятся сразу и с позицией в документе.</p>
 */
public final class Contract {
    /**
     * Имя события жизненного цикла: компонент построен, значения параметров применены.
     */
    public static final String CONSTRUCT = "Construct";
    /**
     * Имя события жизненного цикла: компонент освобождается.
     */
    public static final String DESTRUCT = "Destruct";
    private final Map<String, Param> params = new LinkedHashMap<>();
    private final Map<String, Param> vars = new LinkedHashMap<>();
    private final Map<String, Event> events = new LinkedHashMap<>();
    /**
     * Проект, в котором прочитан контракт: по нему же разбирается граф.
     */
    private final Library library = Library.current();
    private final Map<String, String> widgets = new LinkedHashMap<>();
    private final Map<String, dev.sixik.unigui.xaml.logic.FunctionDefinition> functions = new LinkedHashMap<>();
    private final Map<String, dev.sixik.unigui.xaml.animation.AnimationDefinition> animations = new LinkedHashMap<>();
    private final Map<String, Native> natives = new LinkedHashMap<>();
    private UiContract provided;

    Contract(List<Param> params, List<Event> events) {
        this(params, List.of(), events);
    }

    Contract(List<Param> params, List<Param> vars, List<Event> events) {
        for (Param param : params) this.params.put(param.name(), param);
        for (Param variable : vars) this.vars.put(variable.name(), variable);
        for (Event event : events) this.events.put(event.name(), event);
    }

    private static String taken(UiContract mod, String name, String kind) {
        return "The " + kind + " '" + name + "' of " + mod.namespace() + " has the name of another member of the document.";
    }

    private static List<Arg> args(List<UiContract.Pin> pins) {
        List<Arg> args = new java.util.ArrayList<>();
        for (UiContract.Pin pin : pins) args.add(new Arg(pin.name(), type(pin.type(), "'" + pin.name() + "'")));
        return args;
    }

    private static ParamType type(String text, String owner) {
        try {
            return ParamType.parse(text);
        } catch (IllegalArgumentException failure) {
            throw new IllegalArgumentException(owner + ": " + failure.getMessage(), failure);
        }
    }

    /**
     * Типы сравниваются по записи: у составных типов ({@code list:int}) нет общего экземпляра.
     */
    private static boolean same(List<Arg> a, List<Arg> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            if (!a.get(i).name().equals(b.get(i).name()) || !a.get(i).type().name().equals(b.get(i).type().name()))
                return false;
        }
        return true;
    }

    private static String describe(List<Arg> args) {
        if (args.isEmpty()) return "()";
        StringBuilder text = new StringBuilder("(");
        for (int i = 0; i < args.size(); i++) {
            if (i > 0) text.append(", ");
            text.append(args.get(i).name()).append(':').append(args.get(i).type().name());
        }
        return text.append(')').toString();
    }

    /**
     * @return пустой контракт
     */
    public static Contract empty() {
        return new Contract(List.of(), List.of());
    }

    Contract widgets(Map<String, String> value) {
        widgets.putAll(value);
        return this;
    }

    /**
     * Тип виджета, на который граф ссылается по имени.
     *
     * @param name {@code id} виджета в теле
     * @return тег виджета; пусто, если такого виджета нет
     */
    public Optional<String> widget(String name) {
        return Optional.ofNullable(widgets.get(name));
    }

    Contract functions(List<dev.sixik.unigui.xaml.logic.FunctionDefinition> value) {
        for (var function : value) functions.put(function.name(), function);
        return this;
    }

    /**
     * @return функции, собранные автором в графе, по порядку объявления
     */
    public List<dev.sixik.unigui.xaml.logic.FunctionDefinition> functions() {
        return List.copyOf(functions.values());
    }

    /**
     * @param name имя функции
     * @return функция или пусто
     */
    public Optional<dev.sixik.unigui.xaml.logic.FunctionDefinition> function(String name) {
        return Optional.ofNullable(functions.get(name));
    }

    Contract animations(List<dev.sixik.unigui.xaml.animation.AnimationDefinition> value) {
        for (var animation : value) animations.put(animation.name(), animation);
        return this;
    }

    /**
     * @return анимации виджета по порядку объявления
     */
    public List<dev.sixik.unigui.xaml.animation.AnimationDefinition> animations() {
        return List.copyOf(animations.values());
    }

    /**
     * @param name имя анимации
     * @return анимация или пусто
     */
    public Optional<dev.sixik.unigui.xaml.animation.AnimationDefinition> animation(String name) {
        return Optional.ofNullable(animations.get(name));
    }

    /**
     * @return библиотека проекта, в котором прочитан контракт, или {@code null}
     */
    public Library library() {
        return library;
    }

    /**
     * Контракт мода, члены которого подмешаны в этот контракт.
     *
     * @return контракт мода или пусто, если экран не принадлежит моду
     */
    public Optional<UiContract> provided() {
        return Optional.ofNullable(provided);
    }

    /**
     * Член из Java нельзя удалить, переименовать и сменить ему тип; значение по умолчанию и описание менять можно.
     *
     * @param name имя параметра, переменной, события или функции
     * @return {@code true}, если член объявлен модом
     */
    public boolean isProvided(String name) {
        return provided != null && provided.declares(name);
    }

    /**
     * @return функции, реализованные в Java, по порядку объявления
     */
    public List<Native> natives() {
        return List.copyOf(natives.values());
    }

    /**
     * @param name имя функции
     * @return функция Java или пусто
     */
    public Optional<Native> nativeFunction(String name) {
        return Optional.ofNullable(natives.get(name));
    }

    /**
     * Подмешивает члены контракта мода: недостающие добавляются, объявленные в документе сверяются по типу.
     *
     * @param mod контракт мода
     * @return пусто или причина, по которой документ не подходит моду
     */
    Optional<String> provide(UiContract mod) {
        provided = mod;
        for (UiContract.Member member : mod.params()) {
            Optional<String> problem = merge(member, params, "Param");
            if (problem.isPresent()) return problem;
        }
        for (UiContract.Member member : mod.vars()) {
            Optional<String> problem = merge(member, vars, "Var");
            if (problem.isPresent()) return problem;
        }
        for (UiContract.EventSpec spec : mod.events()) {
            if (params.containsKey(spec.name()) || vars.containsKey(spec.name())) {
                return Optional.of(taken(mod, spec.name(), "event"));
            }
            List<Arg> args = args(spec.args());
            Event own = events.get(spec.name());
            if (own == null) {
                events.put(spec.name(), new Event(spec.name(), spec.direction(), args, false, SourceLocation.UNKNOWN));
            } else if (own.direction() != spec.direction() || !same(own.args(), args)) {
                return Optional.of("Event '" + spec.name() + "' is provided by " + mod.namespace() + " as "
                        + spec.direction() + " " + describe(args) + ", the document declares " + own.direction() + " "
                        + describe(own.args()) + ".");
            }
        }
        for (UiContract.Function function : mod.functions()) {
            if (params.containsKey(function.name()) || vars.containsKey(function.name())
                    || events.containsKey(function.name())) {
                return Optional.of(taken(mod, function.name(), "function"));
            }
            natives.put(function.name(), new Native(function.name(), args(function.inputs()), args(function.outputs()),
                    function.pure(), function.overridable(), function.description(), mod.namespace(), function.body()));
        }
        return Optional.empty();
    }

    /**
     * Функция документа с именем функции Java заменяет её: это можно только у заменяемой и только с той же формой.
     *
     * @return пусто или причина
     */
    Optional<String> checkOverrides() {
        for (var function : functions.values()) {
            Native replaced = natives.get(function.name());
            if (replaced == null) continue;
            if (!replaced.overridable()) {
                return Optional.of("Function '" + function.name() + "' is provided by " + replaced.provider()
                        + " and cannot be replaced. Call it with Native.Call or rename the document's function.");
            }
            if (!same(function.inputs(), replaced.inputs()) || !same(function.outputs(), replaced.outputs())
                    || function.pure() != replaced.pure()) {
                return Optional.of("Function '" + function.name() + "' replaces the one of " + replaced.provider()
                        + " and must keep its shape: inputs " + describe(replaced.inputs()) + ", outputs "
                        + describe(replaced.outputs()) + (replaced.pure() ? ", pure" : "") + ".");
            }
        }
        return Optional.empty();
    }

    private Optional<String> merge(UiContract.Member member, Map<String, Param> into, String kind) {
        String name = member.name();
        Map<String, Param> other = into == params ? vars : params;
        if (other.containsKey(name) || events.containsKey(name)) {
            return Optional.of(taken(provided, name, kind.toLowerCase(java.util.Locale.ROOT)));
        }
        ParamType type = type(member.type(), kind + " '" + name + "'");
        Param own = into.get(name);
        if (own != null) {
            if (!own.type().name().equals(type.name())) {
                return Optional.of(kind + " '" + name + "' is provided by " + provided.namespace() + " as "
                        + type.name() + ", the document declares " + own.type().name() + ".");
            }
            return Optional.empty();
        }
        Object value = type.defaultValue();
        if (member.defaultValue() != null) {
            try {
                value = type.parse(member.defaultValue(), dev.sixik.unigui.xaml.schema.LoadContext.DEFAULT);
            } catch (RuntimeException failure) {
                throw new IllegalArgumentException(kind + " '" + name + "' of " + provided.id() + " has a default '"
                        + member.defaultValue() + "' that is not a valid " + type.name() + ": " + failure.getMessage(), failure);
            }
        }
        into.put(name, new Param(name, type, member.defaultValue(), value, member.description(), SourceLocation.UNKNOWN));
        return Optional.empty();
    }

    /**
     * @return параметры по порядку объявления
     */
    public List<Param> params() {
        return List.copyOf(params.values());
    }

    /**
     * Переменные состояния графа: внутренние значения компонента, которые не видны снаружи и не являются свойствами
     * тега (счётчик нажатий, признак «идёт загрузка»).
     *
     * @return переменные по порядку объявления
     */
    public List<Param> vars() {
        return List.copyOf(vars.values());
    }

    /**
     * @param name имя переменной
     * @return переменная или пусто
     */
    public Optional<Param> var(String name) {
        return Optional.ofNullable(vars.get(name));
    }

    /**
     * @return события по порядку объявления
     */
    public List<Event> events() {
        return List.copyOf(events.values());
    }

    /**
     * @param name имя параметра
     * @return параметр или пусто
     */
    public Optional<Param> param(String name) {
        return Optional.ofNullable(params.get(name));
    }

    /**
     * @param name имя события
     * @return событие или пусто
     */
    public Optional<Event> event(String name) {
        return Optional.ofNullable(events.get(name));
    }

    /**
     * @return имена параметров через запятую, для сообщений об ошибках
     */
    public String paramNames() {
        return params.isEmpty() ? "none" : String.join(", ", params.keySet());
    }

    /**
     * @return имена событий через запятую, для сообщений об ошибках
     */
    public String eventNames() {
        return events.isEmpty() ? "none" : String.join(", ", events.keySet());
    }

    /**
     * Направление события относительно компонента.
     */
    public enum Direction {
        /**
         * Событие приходит в компонент (Java или внешний граф вызывает {@code send}).
         */
        IN,
        /**
         * Компонент сам сообщает наружу (кнопка нажата, товар куплен).
         */
        OUT
    }

    /**
     * Параметр.
     *
     * @param name        имя; совпадает с именем свойства при использовании компонента как тега
     * @param type        тип
     * @param defaultText значение по умолчанию текстом или {@code null}, если задан тип по умолчанию
     * @param value       значение по умолчанию после разбора
     * @param description подсказка для редактора
     * @param location    позиция в документе
     */
    public record Param(String name, ParamType type, String defaultText, Object value, String description,
                        SourceLocation location) {
    }

    /**
     * Функция, реализованная в Java ({@link UiContract.Function}), в типах контракта.
     *
     * @param name        имя
     * @param inputs      входы
     * @param outputs     выходы
     * @param pure        чистая
     * @param overridable документ может заменить её своей функцией
     * @param description подсказка
     * @param provider    пространство имён мода
     * @param body        реализация для всех экранов или {@code null}
     */
    public record Native(String name, List<Arg> inputs, List<Arg> outputs, boolean pure, boolean overridable,
                         String description, String provider, UiContract.Body body) {
        public Native {
            inputs = List.copyOf(inputs);
            outputs = List.copyOf(outputs);
        }
    }

    /**
     * Аргумент события.
     *
     * @param name имя
     * @param type тип
     */
    public record Arg(String name, ParamType type) {
    }

    /**
     * Событие.
     *
     * @param name      имя
     * @param direction направление
     * @param args      аргументы по порядку объявления
     * @param coalesce  {@code true}: несколько входящих событий за кадр сливаются в последнее
     * @param location  позиция в документе
     */
    public record Event(String name, Direction direction, List<Arg> args, boolean coalesce,
                        SourceLocation location) {
        public Event {
            args = List.copyOf(args);
        }

        /**
         * @param argument имя аргумента
         * @return аргумент или пусто
         */
        public Optional<Arg> arg(String argument) {
            for (Arg arg : args) if (arg.name().equals(argument)) return Optional.of(arg);
            return Optional.empty();
        }
    }
}

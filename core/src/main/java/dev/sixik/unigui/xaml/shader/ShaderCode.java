package dev.sixik.unigui.xaml.shader;

import java.util.*;

/**
 * Шейдер, который пишет генератор: тело {@code main}, вспомогательные функции, юниформы и встроенные значения цели.
 * Ноды пишут через него код, не думая о версии GLSL: {@link #texture} сам выберет {@code texture} или
 * {@code texture2D}.
 */
public final class ShaderCode {
    private final ShaderTarget target;
    private final int version;
    private final List<String> body = new ArrayList<>();
    private final Map<String, String> functions = new LinkedHashMap<>();
    private final Map<String, String> uniforms = new LinkedHashMap<>();
    private final Set<String> builtins = new LinkedHashSet<>();
    private final Map<String, ShaderValue> results = new LinkedHashMap<>();
    private final Set<String> names = new HashSet<>();
    private String node = "n";
    private int counter;

    ShaderCode(ShaderTarget target, int version) {
        this.target = target;
        this.version = version;
    }

    private static String format(String template, Object... args) {
        Object[] texts = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            texts[i] = args[i] instanceof ShaderValue value ? value.operand() : String.valueOf(args[i]);
        }
        return String.format(java.util.Locale.ROOT, template, texts);
    }

    /**
     * @return цель шейдера
     */
    public ShaderTarget target() {
        return target;
    }

    /**
     * @return версия GLSL
     */
    public int version() {
        return version;
    }

    /**
     * @return {@code true}, если есть функции GLSL 130: {@code round}, {@code texture}, целые операции
     */
    public boolean modern() {
        return version >= 130;
    }

    /**
     * Записывает значение в новую переменную. {@code %s} в шаблоне заменяются аргументами: {@link ShaderValue}
     * подставляется так, чтобы рядом с оператором не поменялся смысл, остальное — как текст.
     *
     * @param type     тип результата
     * @param template выражение GLSL
     * @param args     значения
     * @return переменная
     */
    public ShaderValue value(String type, String template, Object... args) {
        String name = fresh();
        body.add(ShaderTypes.glsl(type) + " " + name + " = " + format(template, args) + ";");
        return new ShaderValue(name, type);
    }

    /**
     * Значение без переменной: константа или встроенное значение, которое дёшево повторять.
     *
     * @param type     тип
     * @param template выражение GLSL
     * @param args     значения
     * @return значение
     */
    public ShaderValue inline(String type, String template, Object... args) {
        return new ShaderValue(format(template, args), type);
    }

    /**
     * Добавляет строку в тело как есть: для ветвлений и циклов внутри ноды.
     *
     * @param template строка GLSL
     * @param args     значения
     */
    public void line(String template, Object... args) {
        body.add(format(template, args));
    }

    /**
     * @param value значение
     * @param type  нужный тип
     * @return то же значение нужного типа: число растягивается, вектор обрезается
     */
    public ShaderValue convert(ShaderValue value, String type) {
        if (!ShaderTypes.assignable(value.type(), type)) {
            throw new IllegalArgumentException(value.type() + " cannot become " + type + ".");
        }
        return new ShaderValue(ShaderTypes.convert(value.code(), value.type(), type), type);
    }

    /**
     * Добавляет вспомогательную функцию один раз на шейдер.
     *
     * @param name   имя функции; начинайте с {@code sg_}, чтобы не задеть имена автора
     * @param source полный текст функции
     * @return имя функции
     */
    public String function(String name, String source) {
        String existing = functions.putIfAbsent(name, source.strip());
        if (existing != null && !existing.equals(source.strip())) {
            throw new IllegalStateException("Two different functions are named " + name);
        }
        return name;
    }

    /**
     * @param id встроенное значение цели ({@code UV})
     * @return его выражение
     */
    public ShaderValue builtin(String id) {
        ShaderTarget.Builtin builtin = target.input(id)
                .orElseThrow(() -> new IllegalArgumentException(target.id() + " has no input '" + id + "'."));
        builtins.add(builtin.id());
        return new ShaderValue(builtin.expression(), builtin.type());
    }

    /**
     * Объявляет юниформу один раз на шейдер.
     *
     * @param name имя
     * @param type тип
     * @return значение юниформы
     */
    public ShaderValue uniform(String name, String type) {
        String declaration = "uniform " + ShaderTypes.glsl(type) + " " + name + ";";
        String existing = uniforms.putIfAbsent(name, declaration);
        if (existing != null && !existing.equals(declaration)) {
            throw new IllegalStateException("Uniform " + name + " is declared with two types");
        }
        return new ShaderValue(name, type);
    }

    /**
     * @param sampler текстура
     * @param uv      координаты 0–1
     * @return цвет текстуры ({@code color})
     */
    public ShaderValue texture(ShaderValue sampler, ShaderValue uv) {
        return value(ShaderTypes.COLOR, (modern() ? "texture" : "texture2D") + "(%s, %s)", sampler, uv);
    }

    /**
     * Записывает выход шейдера: так делает нода {@code Output}.
     *
     * @param output имя выхода цели
     * @param value  значение
     */
    public void result(String output, ShaderValue value) {
        results.put(output, value);
    }

    void at(String nodeId) {
        this.node = nodeId;
        this.counter = 0;
    }

    private String fresh() {
        String name;
        do {
            name = "n_" + node + "_" + counter++;
        } while (!names.add(name));
        return name;
    }

    /**
     * @return строки тела {@code main} по порядку
     */
    public List<String> body() {
        return Collections.unmodifiableList(body);
    }

    /**
     * @return вспомогательные функции по порядку добавления
     */
    public List<String> functions() {
        return List.copyOf(functions.values());
    }

    /**
     * @return объявления юниформ параметров
     */
    public List<String> uniforms() {
        return List.copyOf(uniforms.values());
    }

    /**
     * @return встроенные значения цели, которые использованы
     */
    public Set<String> builtins() {
        return Collections.unmodifiableSet(builtins);
    }

    /**
     * @return выходы шейдера по именам выходов цели
     */
    public Map<String, ShaderValue> results() {
        return Collections.unmodifiableMap(results);
    }
}

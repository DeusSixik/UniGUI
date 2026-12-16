package dev.sixik.unigui.xaml.schema;

import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.widgets.containers.SurfaceWidget;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Параметры шейдера фона как свойства виджета: {@code <Border backgroundShader="glow" Shader.Tint="#FF8800"
 * Shader.Speed="{Binding speed}"/>}. Имя после {@code Shader.} — имя юниформы. Свойство есть у каждого виджета с
 * фоном ({@link SurfaceWidget}) и создаётся по первому обращению, поэтому значение можно записать, привязать и
 * анимировать, как любое другое.
 *
 * <p>Текст значения: число — {@code float}; {@code #RRGGBB[AA]} — цвет ({@code vec4}); 2–4 числа через запятую —
 * вектор; {@code true}/{@code false} — 1 и 0; остальное — имя текстуры для sampler-параметра. Числа и цвета в
 * анимации меняются плавно.</p>
 */
public final class ShaderParameterProperties {
    /**
     * Владелец записи {@code Shader.<имя>}.
     */
    public static final String OWNER = "Shader";
    /**
     * Начало имени свойства.
     */
    public static final String PREFIX = OWNER + ".";

    /**
     * Значение параметра: текст разбирается по виду, текстура — позже, когда известен контекст загрузки.
     */
    public static final ValueConverter<Object> VALUE = ValueConverter.of(Object.class, ValueKind.STRING,
            ShaderParameterProperties::parse, ShaderParameterProperties::format);

    private static final Map<String, PropertyInfo<?, ?>> CACHE = new ConcurrentHashMap<>();

    private ShaderParameterProperties() {
    }

    /**
     * @param javaType класс виджета
     * @param name     имя свойства вида {@code Shader.Tint}
     * @return свойство или пусто, если имя не параметр шейдера или у виджета нет фона
     */
    public static Optional<PropertyInfo<?, ?>> property(Class<?> javaType, String name) {
        if (name == null || !name.startsWith(PREFIX) || !SurfaceWidget.class.isAssignableFrom(javaType))
            return Optional.empty();
        String parameter = name.substring(PREFIX.length());
        if (!parameter.matches("[A-Za-z][A-Za-z0-9_]*")) return Optional.empty();
        return Optional.of(CACHE.computeIfAbsent(parameter, ShaderParameterProperties::create));
    }

    /**
     * @param name имя свойства
     * @return {@code true}, если это параметр шейдера
     */
    public static boolean isParameter(String name) {
        return name != null && name.startsWith(PREFIX);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static PropertyInfo<?, ?> create(String parameter) {
        PropertySetter setter = (target, value, context) -> {
            Object parsed = value instanceof String text ? parse(text) : value;
            if (parsed instanceof String id) {
                parsed = id.isEmpty() ? null : Converters.TEXTURE.convert(id, context == null ? LoadContext.DEFAULT : context);
            }
            ((SurfaceWidget<?>) target).shaderParameter(parameter, parsed);
        };
        return new PropertyInfo(PREFIX + parameter, VALUE, setter,
                (java.util.function.Function<SurfaceWidget<?>, Object>) widget -> widget.shaderParameter(parameter),
                Object.class, Meta.category("Shader").description("Value of the shader parameter '" + parameter + "'."));
    }

    /**
     * @param text запись значения
     * @return {@code Float}, {@code Boolean}, {@link MutableColor}, {@code float[]} или текст (имя текстуры)
     */
    public static Object parse(String text) {
        String value = text == null ? "" : text.trim();
        if (value.startsWith("#")) return MutableColor.fromHex(value);
        if (value.equalsIgnoreCase("true") || value.equalsIgnoreCase("false")) return Boolean.parseBoolean(value);
        String[] parts = value.split("\\s*,\\s*|\\s+");
        if (!value.isEmpty() && parts.length <= 4) {
            try {
                float[] numbers = new float[parts.length];
                for (int i = 0; i < parts.length; i++) numbers[i] = Float.parseFloat(parts[i]);
                return numbers.length == 1 ? (Object) numbers[0] : numbers;
            } catch (NumberFormatException notNumbers) {
                // имя текстуры
            }
        }
        return value;
    }

    /**
     * @param value значение
     * @return запись, которую {@link #parse} прочтёт обратно
     */
    public static String format(Object value) {
        if (value instanceof Float || value instanceof Double) return number(((Number) value).floatValue());
        if (value instanceof ColorView color) return Converters.COLOR.format(color);
        if (value instanceof float[] numbers) {
            StringBuilder text = new StringBuilder();
            for (float number : numbers) text.append(text.length() == 0 ? "" : ", ").append(number(number));
            return text.toString();
        }
        if (value instanceof TextureHandle texture) return texture.id();
        return String.valueOf(value);
    }

    /**
     * Проверяет значение параметра шейдера, записанное на виджете, по типу параметра в графе.
     *
     * @param type  тип параметра ({@code float}, {@code vec2}, {@code color}…)
     * @param value запись значения или {@code null}
     * @return что не так или {@code null}; выражения привязки и текстуры не проверяются
     */
    public static String problem(String type, String value) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty() || text.startsWith("{") || type.equals(dev.sixik.unigui.xaml.shader.ShaderTypes.TEXTURE))
            return null;
        if (type.equals(dev.sixik.unigui.xaml.shader.ShaderTypes.MAT3) || type.equals(dev.sixik.unigui.xaml.shader.ShaderTypes.MAT4)) {
            return "A " + type + " parameter cannot be set on a widget yet.";
        }
        // #RRGGBB на виджете становится vec4: юниформе vec3 нужны три числа.
        if (text.startsWith("#") && !type.equals(dev.sixik.unigui.xaml.shader.ShaderTypes.COLOR) && !type.equals(dev.sixik.unigui.xaml.shader.ShaderTypes.VEC4)) {
            return "A " + type + " needs " + dev.sixik.unigui.xaml.shader.ShaderTypes.size(type) + " numbers: 1, 0.5" + (dev.sixik.unigui.xaml.shader.ShaderTypes.size(type) > 2 ? ", 0" : "") + ".";
        }
        if (dev.sixik.unigui.xaml.pack.PackShaders.numbers(type, text) == null || (!text.startsWith("#") && count(text) != dev.sixik.unigui.xaml.shader.ShaderTypes.size(type))) {
            int size = dev.sixik.unigui.xaml.shader.ShaderTypes.size(type);
            return size == 1 ? "'" + text + "' is not a number." : "A " + type + " needs " + size + " numbers.";
        }
        return null;
    }

    private static int count(String text) {
        return text.split("\\s*,\\s*|\\s+").length;
    }

    private static String number(float value) {
        return value == Math.rint(value) && Math.abs(value) < 1.0e9f ? Long.toString((long) value) : Float.toString(value);
    }

    /**
     * Тип значения в графе виджета для параметра шейдера: число, цвет и текстура — свои, вектор пишется текстом
     * ({@code 1, 0.5}).
     *
     * @param type тип параметра в графе шейдера
     * @return тип пина графа виджета; {@code null}, если такой параметр с виджета не задаётся (матрицы)
     */
    public static dev.sixik.unigui.xaml.component.ParamType contractType(String type) {
        return switch (type) {
            case "float" -> dev.sixik.unigui.xaml.component.ParamType.FLOAT;
            case "color" -> dev.sixik.unigui.xaml.component.ParamType.COLOR;
            case "texture" -> dev.sixik.unigui.xaml.component.ParamType.TEXTURE;
            case "vec2", "vec3", "vec4" -> dev.sixik.unigui.xaml.component.ParamType.STRING;
            default -> null;
        };
    }
}

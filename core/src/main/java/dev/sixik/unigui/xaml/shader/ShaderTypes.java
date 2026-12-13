package dev.sixik.unigui.xaml.shader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Типы пинов графа шейдера и их перевод в GLSL.
 *
 * <ul>
 *   <li>{@code float}, {@code vec2}, {@code vec3}, {@code vec4} — числа и векторы;</li>
 *   <li>{@code color} — {@code vec4} с другим видом в редакторе (RGBA, прямая альфа);</li>
 *   <li>{@code mat3}, {@code mat4} — матрицы (пригодятся 3D-целям);</li>
 *   <li>{@code texture} — {@code sampler2D}.</li>
 * </ul>
 *
 * <p>Как в Unity: число растягивается до любого вектора ({@code 0.5} → {@code vec3(0.5)}), длинный вектор
 * обрезается до короткого ({@code vec4} → {@code .xyz}). Короткий вектор в длинный сам не превращается: для этого
 * {@code Combine}. Исключение — {@code vec3} в {@code color}: RGB становится цветом с альфой 1.</p>
 */
public final class ShaderTypes {
    public static final String FLOAT = "float";
    public static final String VEC2 = "vec2";
    public static final String VEC3 = "vec3";
    public static final String VEC4 = "vec4";
    public static final String COLOR = "color";
    public static final String MAT3 = "mat3";
    public static final String MAT4 = "mat4";
    public static final String TEXTURE = "texture";
    /**
     * Тип, который нода выводит по проводам: самый широкий из подключённых векторов.
     */
    public static final String GENERIC = "T";
    /**
     * Все типы в порядке показа.
     */
    public static final List<String> ALL = List.of(FLOAT, VEC2, VEC3, VEC4, COLOR, MAT3, MAT4, TEXTURE);

    private ShaderTypes() {
    }

    /**
     * @param type тип пина
     * @return число компонент вектора: 1 у {@code float}, 4 у {@code color}; 0 у матриц и текстур
     */
    public static int size(String type) {
        return switch (type) {
            case FLOAT -> 1;
            case VEC2 -> 2;
            case VEC3 -> 3;
            case VEC4, COLOR -> 4;
            default -> 0;
        };
    }

    /**
     * @param size 1–4
     * @return {@code float} или {@code vecN}
     */
    public static String ofSize(int size) {
        return switch (size) {
            case 1 -> FLOAT;
            case 2 -> VEC2;
            case 3 -> VEC3;
            case 4 -> VEC4;
            default -> throw new IllegalArgumentException("No vector of size " + size);
        };
    }

    /**
     * @param type тип пина
     * @return {@code true}, если это тип графа шейдера
     */
    public static boolean known(String type) {
        return ALL.contains(type);
    }

    /**
     * @param type тип пина
     * @return тип в GLSL
     */
    public static String glsl(String type) {
        return switch (type) {
            case COLOR -> VEC4;
            case TEXTURE -> "sampler2D";
            default -> type;
        };
    }

    /**
     * @param from тип выхода
     * @param to   тип входа
     * @return {@code true}, если провод можно протянуть
     */
    public static boolean assignable(String from, String to) {
        if (from.equals(to) || glsl(from).equals(glsl(to))) return true;
        if (from.equals(VEC3) && to.equals(COLOR)) return true; // RGB становится непрозрачным цветом
        int source = size(from);
        int target = size(to);
        return source > 0 && target > 0 && (source == 1 || source >= target);
    }

    /**
     * @param expression выражение GLSL
     * @param from       его тип
     * @param to         нужный тип; {@link #assignable(String, String)} должен быть верен
     * @return выражение нужного типа
     */
    public static String convert(String expression, String from, String to) {
        if (glsl(from).equals(glsl(to))) return expression;
        if (from.equals(VEC3) && to.equals(COLOR)) return "vec4(" + expression + ", 1.0)";
        int source = size(from);
        int target = size(to);
        if (source == 1) return glsl(to) + "(" + expression + ")";
        return operand(expression) + "." + "xyzw".substring(0, target);
    }

    /**
     * @param expression выражение
     * @return выражение, которое можно поставить рядом с оператором, не меняя смысла
     */
    public static String operand(String expression) {
        if (expression.matches("[0-9]+(\\.[0-9]*)?([eE][-+]?[0-9]+)?")) return expression;
        boolean simple = expression.matches("[A-Za-z_][A-Za-z0-9_.]*(\\(.*\\))?") && balanced(expression);
        return simple ? expression : "(" + expression + ")";
    }

    private static boolean balanced(String expression) {
        // vec3(a) * vec3(b) тоже «имя(…)»: проверяем, что первая скобка закрывается в самом конце.
        int open = expression.indexOf('(');
        if (open < 0) return true;
        int depth = 0;
        for (int i = open; i < expression.length(); i++) {
            char c = expression.charAt(i);
            if (c == '(') depth++;
            else if (c == ')' && --depth == 0) return i == expression.length() - 1;
        }
        return false;
    }

    /**
     * @param type тип
     * @return значение по умолчанию: нули, у {@code color} непрозрачный чёрный, у матриц единичная
     */
    public static String zero(String type) {
        return switch (type) {
            case FLOAT -> "0.0";
            case COLOR -> "vec4(0.0, 0.0, 0.0, 1.0)";
            case MAT3, MAT4 -> type + "(1.0)";
            case TEXTURE ->
                    throw new IllegalArgumentException("a texture has no value of its own: connect a parameter.");
            default -> glsl(type) + "(0.0)";
        };
    }

    /**
     * Переводит значение, записанное в атрибуте ноды или параметра, в константу GLSL.
     *
     * <ul>
     *   <li>{@code float}: {@code 0.5};</li>
     *   <li>векторы: одно число на все компоненты или все через запятую ({@code 1, 0.5});</li>
     *   <li>{@code color}: {@code #RRGGBB}, {@code #RRGGBBAA} или три-четыре числа 0–1.</li>
     * </ul>
     *
     * @param type тип
     * @param text запись
     * @return константа GLSL
     * @throws IllegalArgumentException если запись не подходит типу; сообщение готово для автора
     */
    public static String literal(String type, String text) {
        String trimmed = text.trim();
        if ((type.equals(COLOR) || type.equals(VEC4)) && trimmed.startsWith("#")) return vector(VEC4, color(trimmed));
        // Цвет без прозрачности годится и для vec3: так задаётся выход Color.
        if (type.equals(VEC3) && trimmed.startsWith("#")) return vector(VEC3, color(trimmed).subList(0, 3));
        int size = size(type);
        if (size == 0) throw new IllegalArgumentException("a " + type + " cannot be written as a value.");
        List<Double> numbers = numbers(trimmed);
        if (type.equals(COLOR) && numbers.size() == 3) numbers.add(1.0);
        if (numbers.size() == 1 && size > 1) return glsl(type) + "(" + number(numbers.get(0)) + ")";
        if (numbers.size() != size) {
            throw new IllegalArgumentException("'" + trimmed + "' is not a " + type + ": expected " + size
                    + (size == 1 ? " number." : " numbers or one for all."));
        }
        return size == 1 ? number(numbers.get(0)) : vector(glsl(type), numbers);
    }

    private static List<Double> numbers(String text) {
        List<Double> numbers = new ArrayList<>();
        for (String part : text.split("[,\\s]+")) {
            if (part.isEmpty()) continue;
            try {
                double value = Double.parseDouble(part);
                if (!Double.isFinite(value)) throw new NumberFormatException();
                numbers.add(value);
            } catch (NumberFormatException failure) {
                throw new IllegalArgumentException("'" + part + "' is not a number.");
            }
        }
        if (numbers.isEmpty()) throw new IllegalArgumentException("the value is empty.");
        return numbers;
    }

    private static List<Double> color(String hex) {
        String digits = hex.substring(1);
        if (digits.length() != 6 && digits.length() != 8 || !digits.matches("[0-9A-Fa-f]+")) {
            throw new IllegalArgumentException("'" + hex + "' is not a color: expected #RRGGBB or #RRGGBBAA.");
        }
        List<Double> channels = new ArrayList<>();
        for (int i = 0; i < digits.length(); i += 2) {
            channels.add(Integer.parseInt(digits.substring(i, i + 2), 16) / 255.0);
        }
        if (channels.size() == 3) channels.add(1.0);
        return channels;
    }

    private static String vector(String glsl, List<Double> numbers) {
        StringBuilder out = new StringBuilder(glsl).append('(');
        for (int i = 0; i < numbers.size(); i++) {
            if (i > 0) out.append(", ");
            out.append(number(numbers.get(i)));
        }
        return out.append(')').toString();
    }

    /**
     * @param value число
     * @return запись GLSL с точкой: {@code 1.0}, {@code 0.25}
     */
    public static String number(double value) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException(value + " is not a number GLSL can hold.");
        if (value == Math.rint(value) && Math.abs(value) < 1e9) return String.format(Locale.ROOT, "%.1f", value);
        String text = String.format(Locale.ROOT, "%.9g", value);
        if (text.contains("e")) return text;
        text = text.replaceAll("0+$", "");
        return text.endsWith(".") ? text + "0" : text;
    }
}

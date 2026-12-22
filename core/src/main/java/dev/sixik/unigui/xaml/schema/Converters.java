package dev.sixik.unigui.xaml.schema;

import dev.sixik.unigui.api.layout.*;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.SliceBorders;
import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.api.render.TextureGroup;
import dev.sixik.unigui.api.render.TextureOptions;
import dev.sixik.unigui.api.render.shaders.ShaderHandle;
import dev.sixik.unigui.api.render.shaders.ShaderDrawOptions;
import dev.sixik.unigui.api.render.shaders.ShaderInputs;
import dev.sixik.unigui.api.render.shaders.ShaderUniforms;
import dev.sixik.unigui.api.style.StyleKeyRegistry;
import dev.sixik.unigui.api.style.SurfaceEffects;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.StylePropertyDescriptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Стандартные конвертеры значений свойств.
 *
 * <p>Логика разбора перенесена из прежнего {@code XmlValueParsers} без изменения поддерживаемого синтаксиса
 * (CSS-подобные отступы, {@code repeat(n, track)}, {@code fit-content(...)} и т. д.). Отличие одно: текстуры
 * разрешаются через явный {@link LoadContext}, а не через {@code ThreadLocal}.</p>
 */
public final class Converters {
    private static final class SurfaceValues {
        private static final StyleKeyRegistry KEYS = StyleKeyRegistry.builtIns();
        private static final StylePropertyDescriptor<TextureGroup> LAYERS = KEYS.descriptor(StyleKeys.OVERLAY_TEXTURES).orElseThrow();
        private static final StylePropertyDescriptor<ShaderDrawOptions> OPTIONS = KEYS.descriptor(StyleKeys.SHADER_OPTIONS).orElseThrow();
        private static final StylePropertyDescriptor<ShaderInputs> INPUTS = KEYS.descriptor(StyleKeys.SHADER_INPUTS).orElseThrow();

        static final ValueConverter<TextureGroup> OVERLAYS = ValueConverter.withContext(
                TextureGroup.class, ValueKind.STRING, (text, context) -> {
                    var group = LAYERS.parse(text);
                    for (var layer : group.layers()) {
                        var texture = layer.texture();
                        if (texture != null) layer.texture(context.textures().resolve(
                                texture.id(), texture.width(), texture.height(), texture.options()));
                    }
                    return group;
                }, LAYERS::format);
        static final ValueConverter<ShaderDrawOptions> DRAW_OPTIONS = ValueConverter.of(
                ShaderDrawOptions.class, ValueKind.STRING, OPTIONS::parse, OPTIONS::format);
        static final ValueConverter<ShaderUniforms> UNIFORMS = ValueConverter.of(
                ShaderUniforms.class, ValueKind.STRING, text -> {
                    ShaderInputs inputs = INPUTS.parse(text);
                    if (!inputs.parameters().isEmpty())
                        throw new IllegalArgumentException("Use Shader.* for named values and textures.");
                    return inputs == ShaderInputs.EMPTY ? ShaderUniforms.create() : inputs.uniforms();
                }, value -> INPUTS.format(ShaderInputs.EMPTY.withUniforms((ShaderUniforms) value)));
    }

    private static final ValueConverter<SurfaceEffects.Gradient> GRADIENT = ValueConverter.of(
            SurfaceEffects.Gradient.class, ValueKind.STRING, SurfaceEffects.Gradient::parse,
            value -> ((SurfaceEffects.Gradient) value).format());
    private static final ValueConverter<SurfaceEffects.Shadow> SHADOW = ValueConverter.of(
            SurfaceEffects.Shadow.class, ValueKind.STRING, SurfaceEffects.Shadow::parse,
            value -> ((SurfaceEffects.Shadow) value).format());
    private static final ValueConverter<SurfaceEffects.Glow> GLOW = ValueConverter.of(
            SurfaceEffects.Glow.class, ValueKind.STRING, SurfaceEffects.Glow::parse,
            value -> ((SurfaceEffects.Glow) value).format());

    public static final ValueConverter<String> STRING =
            ValueConverter.of(String.class, ValueKind.STRING, value -> value == null ? "" : value, Object::toString);
    public static final ValueConverter<Boolean> BOOLEAN =
            ValueConverter.of(Boolean.class, ValueKind.BOOLEAN, Converters::parseBoolean, Object::toString);
    public static final ValueConverter<Integer> INT =
            ValueConverter.of(Integer.class, ValueKind.NUMBER, value -> Integer.parseInt(required(value).trim()),
                    Object::toString);
    public static final ValueConverter<Long> LONG =
            ValueConverter.of(Long.class, ValueKind.NUMBER, value -> Long.parseLong(required(value).trim()),
                    Object::toString);
    public static final ValueConverter<Float> FLOAT =
            ValueConverter.of(Float.class, ValueKind.NUMBER, value -> Float.parseFloat(required(value).trim()),
                    value -> number(((Number) value).floatValue()));
    public static final ValueConverter<Float> FLOAT_OR_AUTO =
            ValueConverter.of(Float.class, ValueKind.NUMBER, Converters::parseFloatOrAuto,
                    value -> Float.isNaN(((Number) value).floatValue()) ? "auto" : number(((Number) value).floatValue()));
    public static final ValueConverter<Double> DOUBLE =
            ValueConverter.of(Double.class, ValueKind.NUMBER, value -> Double.parseDouble(required(value).trim()),
                    value -> {
                        double number = ((Number) value).doubleValue();
                        return number == Math.rint(number) && Math.abs(number) < 1e15
                                ? Long.toString((long) number) : Double.toString(number);
                    });
    public static final ValueConverter<MutableColor> COLOR =
            ValueConverter.of(MutableColor.class, ValueKind.COLOR, value -> MutableColor.fromHex(required(value).trim()),
                    value -> hex((ColorView) value));
    public static final ValueConverter<MutableRect> RECT =
            ValueConverter.of(MutableRect.class, ValueKind.STRING, Converters::parseRect, value -> {
                RectView rect = (RectView) value;
                return number(rect.x()) + " " + number(rect.y()) + " " + number(rect.width()) + " " + number(rect.height());
            });
    public static final ValueConverter<TextureHandle> TEXTURE =
            ValueConverter.withContext(TextureHandle.class, ValueKind.RESOURCE_ID, Converters::parseTexture,
                    value -> ((TextureHandle) value).id());
    public static final ValueConverter<ShaderHandle> SHADER =
            ValueConverter.of(ShaderHandle.class, ValueKind.RESOURCE_ID,
                    value -> ShaderHandle.resource(required(value).trim()), value -> ((ShaderHandle) value).id());
    public static final ValueConverter<SizeValue> SIZE =
            ValueConverter.of(SizeValue.class, ValueKind.SIZE_VALUE, Converters::parseSize,
                    value -> formatSize((SizeValue) value));
    public static final ValueConverter<EdgeInsets> INSETS =
            ValueConverter.of(EdgeInsets.class, ValueKind.INSETS, Converters::parseInsets, value -> {
                EdgeInsets insets = (EdgeInsets) value;
                if (insets.top() == insets.right() && insets.top() == insets.bottom() && insets.top() == insets.left()) {
                    return number(insets.top());
                }
                return number(insets.top()) + " " + number(insets.right()) + " "
                        + number(insets.bottom()) + " " + number(insets.left());
            });
    public static final ValueConverter<SliceBorders> SLICE_BORDERS =
            ValueConverter.of(SliceBorders.class, ValueKind.INSETS, Converters::parseSliceBorders, value -> {
                SliceBorders borders = (SliceBorders) value;
                return number(borders.left()) + " " + number(borders.top()) + " "
                        + number(borders.right()) + " " + number(borders.bottom());
            });
    public static final ValueConverter<AutoMargins> AUTO_MARGINS =
            ValueConverter.of(AutoMargins.class, ValueKind.STRING, Converters::parseAutoMargins,
                    value -> formatAutoMargins((AutoMargins) value));
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static final ValueConverter<List<GridTrack>> GRID_TRACKS =
            ValueConverter.of((Class) List.class, ValueKind.STRING, Converters::parseGridTracks,
                    value -> formatGridTracks((List<GridTrack>) value));

    private static final ConcurrentMap<Class<?>, ValueConverter<?>> ENUMS = new ConcurrentHashMap<>();

    private Converters() {
    }

    /**
     * Возвращает конвертер для enum-типа; регистр, пробелы и дефисы в тексте игнорируются.
     *
     * @param type enum-класс
     * @param <E>  enum-тип
     * @return кэшированный конвертер
     */
    @SuppressWarnings("unchecked")
    public static <E extends Enum<E>> ValueConverter<E> enumOf(Class<E> type) {
        return (ValueConverter<E>) ENUMS.computeIfAbsent(type, key -> {
            E[] constants = type.getEnumConstants();
            return ValueConverter.of(type, ValueKind.ENUM, value -> parseEnum(type, constants, value),
                    value -> ((Enum<?>) value).name().toLowerCase(Locale.ROOT).replace('_', '-'));
        });
    }

    /**
     * Подбирает конвертер по типу параметра Java-setter-а.
     *
     * @param type      тип параметра (примитивный или ссылочный)
     * @param autoFloat разрешить ли для float значение {@code auto}
     * @return конвертер или {@code null}, если тип не поддерживается
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ValueConverter<?> forType(Class<?> type, boolean autoFloat) {
        if (type == String.class) return STRING;
        if (type == boolean.class || type == Boolean.class) return BOOLEAN;
        if (type == int.class || type == Integer.class) return INT;
        if (type == float.class || type == Float.class) return autoFloat ? FLOAT_OR_AUTO : FLOAT;
        if (type == double.class || type == Double.class) return DOUBLE;
        if (type == SizeValue.class) return SIZE;
        if (type == EdgeInsets.class) return INSETS;
        if (type == SliceBorders.class) return SLICE_BORDERS;
        if (type == MutableColor.class || type == ColorView.class) return COLOR;
        if (type == MutableRect.class || type == RectView.class) return RECT;
        if (type == TextureHandle.class) return TEXTURE;
        if (type == ShaderHandle.class) return SHADER;
        if (type == SurfaceEffects.Gradient.class) return GRADIENT;
        if (type == SurfaceEffects.Shadow.class) return SHADOW;
        if (type == SurfaceEffects.Glow.class) return GLOW;
        if (type == ShaderDrawOptions.class) return SurfaceValues.DRAW_OPTIONS;
        if (type == ShaderUniforms.class) return SurfaceValues.UNIFORMS;
        if (type == TextureGroup.class) return SurfaceValues.OVERLAYS;
        if (type.isEnum()) return enumOf((Class) type);
        return null;
    }

    /**
     * Самое короткое представление, которое {@code Float.parseFloat} разберёт в то же число.
     */
    static String number(float value) {
        if (Float.isNaN(value) || Float.isInfinite(value)) return Float.toString(value);
        if (value == Math.rint(value) && Math.abs(value) < 1.0e7f) return Long.toString((long) value);
        return Float.toString(value);
    }

    private static String hex(ColorView color) {
        return "#" + channel(color.r()) + channel(color.g()) + channel(color.b()) + channel(color.a());
    }

    private static String channel(float value) {
        int channel = Math.max(0, Math.min(255, Math.round(value * 255.0f)));
        String text = Integer.toHexString(channel).toUpperCase(Locale.ROOT);
        return text.length() == 1 ? "0" + text : text;
    }

    private static String formatSize(SizeValue size) {
        if (size.isAuto()) return "auto";
        if (size.isContent()) return "content";
        if (size.isMinContent()) return "min-content";
        if (size.isMaxContent()) return "max-content";
        if (size.isFitContent()) return "fit-content(" + number(size.value()) + "px)";
        return size.isPercent() ? number(size.value()) + "%" : number(size.value());
    }

    private static String formatAutoMargins(AutoMargins margins) {
        if (margins.equals(AutoMargins.NONE)) return "none";
        if (margins.equals(AutoMargins.ALL)) return "all";
        if (margins.equals(AutoMargins.HORIZONTAL)) return "horizontal";
        if (margins.equals(AutoMargins.VERTICAL)) return "vertical";
        StringBuilder builder = new StringBuilder();
        if (margins.left()) builder.append("left ");
        if (margins.top()) builder.append("top ");
        if (margins.right()) builder.append("right ");
        if (margins.bottom()) builder.append("bottom ");
        return builder.toString().trim();
    }

    private static String formatGridTracks(List<GridTrack> tracks) {
        StringBuilder builder = new StringBuilder();
        for (GridTrack track : tracks) {
            if (track == null) continue;
            if (builder.length() > 0) builder.append(' ');
            builder.append(formatTrack(track));
        }
        return builder.toString();
    }

    private static String formatTrack(GridTrack track) {
        if (track instanceof GridTrack.Fixed matchedFixed1) return number(matchedFixed1.pixels());
        if (track instanceof GridTrack.Percent matchedPercent2) return number(matchedPercent2.percent()) + "%";
        if (track instanceof GridTrack.Flex matchedFlex3) return number(matchedFlex3.weight()) + "fr";
        if (track instanceof GridTrack.MinMax matchedMinMax4) {
            return "minmax(" + formatTrack(matchedMinMax4.min()) + ", " + formatTrack(matchedMinMax4.max()) + ")";
        }
        return "auto";
    }

    private static boolean parseBoolean(String value) {
        String normalized = required(value).trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "true", "1", "yes", "on" -> true;
            case "false", "0", "no", "off" -> false;
            default -> throw new IllegalArgumentException("Expected boolean, got: " + value);
        };
    }

    private static float parseFloatOrAuto(String value) {
        String normalized = required(value).trim();
        if (normalized.equalsIgnoreCase("auto")) return LayoutConstraints.AUTO;
        return Float.parseFloat(normalized);
    }

    private static SizeValue parseSize(String value) {
        String normalized = required(value).trim();
        if (normalized.equalsIgnoreCase("auto")) return SizeValue.auto();
        if (normalized.equalsIgnoreCase("content")) return SizeValue.content();
        if (normalized.equalsIgnoreCase("min-content")) return SizeValue.minContent();
        if (normalized.equalsIgnoreCase("max-content")) return SizeValue.maxContent();
        if (normalized.regionMatches(true, 0, "fit-content(", 0, 12) && normalized.endsWith(")")) {
            String inner = normalized.substring(12, normalized.length() - 1).trim();
            if (inner.endsWith("px")) inner = inner.substring(0, inner.length() - 2).trim();
            return SizeValue.fitContent(Float.parseFloat(inner));
        }
        if (normalized.endsWith("%")) {
            return SizeValue.percent(Float.parseFloat(normalized.substring(0, normalized.length() - 1).trim()));
        }
        if (normalized.endsWith("px")) {
            return SizeValue.px(Float.parseFloat(normalized.substring(0, normalized.length() - 2).trim()));
        }
        return SizeValue.px(Float.parseFloat(normalized));
    }

    /**
     * Парсит grid template: треки через пробел, {@code repeat(n, track)} разворачивается.
     */
    private static List<GridTrack> parseGridTracks(String value) {
        String normalized = required(value).trim();
        List<GridTrack> output = new ArrayList<>();
        StringBuilder token = new StringBuilder();
        int depth = 0;
        for (int index = 0; index < normalized.length(); index++) {
            char current = normalized.charAt(index);
            if (current == '(') depth++;
            else if (current == ')') depth--;
            if (Character.isWhitespace(current) && depth == 0) {
                flushGridToken(output, token.toString());
                token.setLength(0);
            } else {
                token.append(current);
            }
        }
        flushGridToken(output, token.toString());
        return output;
    }

    private static void flushGridToken(List<GridTrack> output, String token) {
        String normalized = token.trim();
        if (normalized.isEmpty()) return;
        if (normalized.regionMatches(true, 0, "repeat(", 0, 7) && normalized.endsWith(")")) {
            String inner = normalized.substring(7, normalized.length() - 1);
            int comma = inner.indexOf(',');
            if (comma < 0) throw new IllegalArgumentException("Expected repeat(count, track), got: " + token);
            int count = Integer.parseInt(inner.substring(0, comma).trim());
            output.addAll(GridTrack.repeat(count, GridTrack.parse(inner.substring(comma + 1))));
            return;
        }
        output.add(GridTrack.parse(normalized));
    }

    /**
     * Парсит {@code marginAuto}: набор из left/top/right/bottom/horizontal/vertical/all/none.
     */
    private static AutoMargins parseAutoMargins(String value) {
        String normalized = required(value).trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty() || normalized.equals("none")) return AutoMargins.NONE;
        boolean left = false;
        boolean top = false;
        boolean right = false;
        boolean bottom = false;
        for (String part : normalized.split("[\\s,]+")) {
            switch (part) {
                case "all" -> {
                    left = true;
                    top = true;
                    right = true;
                    bottom = true;
                }
                case "horizontal" -> {
                    left = true;
                    right = true;
                }
                case "vertical" -> {
                    top = true;
                    bottom = true;
                }
                case "left" -> left = true;
                case "top" -> top = true;
                case "right" -> right = true;
                case "bottom" -> bottom = true;
                default -> throw new IllegalArgumentException("Expected marginAuto sides, got: " + value);
            }
        }
        return AutoMargins.of(left, top, right, bottom);
    }

    private static TextureHandle parseTexture(String value, LoadContext context) {
        String id = required(value).trim();
        if (id.isEmpty()) throw new IllegalArgumentException("Texture id must not be blank");
        return context.textures().resolve(id, 16, 16, TextureOptions.defaults());
    }

    private static MutableRect parseRect(String value) {
        String[] parts = required(value).trim().split("\\s+");
        if (parts.length != 4) {
            throw new IllegalArgumentException("Expected 4 rect values: x y width height, got: " + value);
        }
        return new MutableRect(Float.parseFloat(parts[0]), Float.parseFloat(parts[1]),
                Float.parseFloat(parts[2]), Float.parseFloat(parts[3]));
    }

    /**
     * Парсит CSS-подобные отступы: одно значение, вертикаль/горизонталь или верх/право/низ/лево.
     */
    private static EdgeInsets parseInsets(String value) {
        String[] parts = required(value).trim().split("\\s+");
        if (parts.length == 1) return EdgeInsets.all(parseInset(parts[0]));
        if (parts.length == 2) {
            float vertical = parseInset(parts[0]);
            float horizontal = parseInset(parts[1]);
            return new EdgeInsets(horizontal, vertical, horizontal, vertical);
        }
        if (parts.length == 4) {
            float top = parseInset(parts[0]);
            float right = parseInset(parts[1]);
            float bottom = parseInset(parts[2]);
            float left = parseInset(parts[3]);
            return new EdgeInsets(left, top, right, bottom);
        }
        throw new IllegalArgumentException("Expected 1, 2 or 4 inset values, got: " + value);
    }

    private static float parseInset(String value) {
        String normalized = value.trim();
        if (normalized.endsWith("px")) normalized = normalized.substring(0, normalized.length() - 2).trim();
        return Float.parseFloat(normalized);
    }

    /**
     * Парсит nine-slice рамки: одно значение, горизонталь/вертикаль или left/top/right/bottom.
     */
    private static SliceBorders parseSliceBorders(String value) {
        String[] parts = required(value).trim().split("\\s+");
        if (parts.length == 1) return SliceBorders.all(parseInset(parts[0]));
        if (parts.length == 2) return SliceBorders.symmetric(parseInset(parts[0]), parseInset(parts[1]));
        if (parts.length == 4) {
            return new SliceBorders(parseInset(parts[0]), parseInset(parts[1]), parseInset(parts[2]), parseInset(parts[3]));
        }
        throw new IllegalArgumentException("Expected 1, 2 or 4 slice border values: left top right bottom, got: " + value);
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, E[] constants, String value) {
        String normalized = normalizeEnumName(required(value));
        for (E constant : constants) {
            if (normalizeEnumName(constant.name()).equals(normalized)) return constant;
        }
        throw new IllegalArgumentException("Unknown " + type.getSimpleName() + " value: " + value);
    }

    private static String normalizeEnumName(String value) {
        return value.trim().replace("-", "_").replace(" ", "_").toUpperCase(Locale.ROOT);
    }

    private static String required(String value) {
        if (value == null) throw new IllegalArgumentException("Value must not be null");
        return value;
    }
}

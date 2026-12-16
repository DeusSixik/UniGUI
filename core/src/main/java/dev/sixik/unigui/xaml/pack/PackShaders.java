package dev.sixik.unigui.xaml.pack;

import dev.sixik.unigui.api.render.shaders.ShaderHandle;
import dev.sixik.unigui.api.render.shaders.ShaderProvider;
import dev.sixik.unigui.api.render.shaders.ShaderSource;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.function.Function;

/**
 * Отдаёт рендеру шейдеры из папки {@code shaders/} пака или проекта. Имя шейдера — путь внутри папки:
 * {@code backgroundShader="glow.fsh"} читает {@code shaders/glow.fsh}. Рядом может лежать вершинный {@code glow.vsh}.
 *
 * <p>Без него шейдер рисует ровно прямоугольник виджета, и {@code uv} идёт от {@code (0, 0)} в левом верхнем углу до
 * {@code (1, 1)} в правом нижнем. {@code boxSize} — размер прямоугольника в единицах интерфейса.</p>
 *
 * <p>Если {@code .fsh} нет, но рядом лежит граф {@code glow.shadergraph}, шейдер собирается из графа. Имя можно
 * указать и с расширением графа: {@code backgroundShader="glow.shadergraph"}. Собранный шейдер запоминается, пока
 * файл графа не изменится; граф с ошибкой рисует свой цвет {@code Fallback}, а без него не рисуется вовсе.</p>
 */
public final class PackShaders implements ShaderProvider {
    /**
     * Папка шейдеров в паке.
     */
    public static final String FOLDER = "shaders/";
    private static final String FRAGMENT = ".fsh";
    /**
     * Ставит квад на место виджета: автору шейдера не нужно считать положение на экране.
     */
    private static final String BOX_VERTEX = """
            #version 150
            
            in vec3 Position;
            out vec2 uv;
            out vec2 boxSize;
            uniform vec2 ScreenSize;
            uniform vec4 SquareVertex;
            
            void main() {
                uv = vec2(Position.x * 0.5 + 0.5, 0.5 - Position.y * 0.5);
                boxSize = SquareVertex.zw - SquareVertex.xy;
                vec2 p = mix(SquareVertex.xy, SquareVertex.zw, uv);
                gl_Position = vec4(p.x / max(ScreenSize.x, 1.0) * 2.0 - 1.0,
                        1.0 - p.y / max(ScreenSize.y, 1.0) * 2.0, 0.0, 1.0);
            }
            """;

    private static final String GRAPH = dev.sixik.unigui.xaml.project.Project.SHADER_GRAPH;

    private final String namespace;
    private final Function<String, byte[]> files;
    /**
     * Собранные графы по пути: другой массив байтов означает, что граф изменился.
     */
    private final java.util.Map<String, Built> built = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * @param files содержимое файла по пути внутри пака или {@code null}
     */
    public PackShaders(Function<String, byte[]> files) {
        this(null, files);
    }

    /**
     * @param namespace пространство имён пака: имя {@code shop:glow.fsh} читает {@code shaders/glow.fsh} пака
     *                  {@code shop}; {@code null} — только имена без пространства
     * @param files     содержимое файла по пути внутри пака или {@code null}
     */
    public PackShaders(String namespace, Function<String, byte[]> files) {
        this.namespace = namespace;
        this.files = files;
    }

    /**
     * Путь графа, из которого собирается шейдер с этим именем: {@code glow}, {@code shop:glow},
     * {@code glow.fsh} и {@code glow.shadergraph} ведут к {@code shaders/glow.shadergraph}.
     *
     * @param id имя шейдера, как его пишут в {@code backgroundShader}
     * @return путь внутри пака или пусто, если имени нет
     */
    public static Optional<String> graphPath(String id) {
        String name = id == null ? "" : id.trim();
        int colon = name.indexOf(':');
        if (colon >= 0) name = name.substring(colon + 1);
        if (name.endsWith(GRAPH)) name = name.substring(0, name.length() - GRAPH.length());
        else if (name.endsWith(FRAGMENT)) name = name.substring(0, name.length() - FRAGMENT.length());
        return name.isEmpty() ? Optional.empty() : Optional.of(FOLDER + name + GRAPH);
    }

    /**
     * Собирает граф шейдера.
     *
     * @param id     имя шейдера, под которым его запросили
     * @param path   путь графа в паке
     * @param source текст графа
     * @return шейдер, цвет {@code Fallback} при ошибке или {@code null}, если и его нет
     */
    static ShaderSource compile(String id, String path, String source) {
        String name = path.substring(FOLDER.length());
        dev.sixik.unigui.xaml.shader.ShaderGraphDocument document;
        try {
            document = dev.sixik.unigui.xaml.shader.ShaderGraphDocument.parse(name, source);
        } catch (RuntimeException failure) {
            return null;
        }
        try {
            return source(id, dev.sixik.unigui.xaml.shader.ShaderGraphCompiler.compile(document));
        } catch (RuntimeException failure) {
            return document.fallback() == null ? null : fallback(id, document.fallback());
        }
    }

    /**
     * @param id     имя шейдера
     * @param shader собранный граф
     * @return источник для рендера; без своего вершинного шейдера используется квад виджета
     */
    public static ShaderSource source(String id, dev.sixik.unigui.xaml.shader.GeneratedShader shader) {
        ShaderSource source = ShaderSource.source(id, shader.vertex() == null ? BOX_VERTEX : shader.vertex(),
                shader.fragment()).withDefaults(defaults(shader.parameters()));
        // Не собрался на видеокарте (старая версия GLSL, ошибка драйвера) — виджет зальётся цветом Fallback.
        return shader.fallback() == null ? source : source.withFallback(fallback(id + "#fallback", shader.fallback()));
    }

    /**
     * Значения параметров по умолчанию как юниформы. Параметр без значения или с непонятным значением пропускается:
     * тогда шейдер получит 0, как без графа.
     *
     * @param parameters параметры графа
     * @return юниформы; текстуры в них не входят
     */
    public static dev.sixik.unigui.api.render.shaders.ShaderUniforms defaults(
            java.util.List<dev.sixik.unigui.xaml.shader.ShaderParameter> parameters) {
        dev.sixik.unigui.api.render.shaders.ShaderUniforms values = dev.sixik.unigui.api.render.shaders.ShaderUniforms.create();
        for (dev.sixik.unigui.xaml.shader.ShaderParameter parameter : parameters) {
            float[] numbers = numbers(parameter.type(), parameter.defaultValue());
            if (numbers == null) continue;
            switch (numbers.length) {
                case 1 -> values.setFloat(parameter.name(), numbers[0]);
                case 2 -> values.setVec2(parameter.name(), numbers[0], numbers[1]);
                case 3 -> values.setVec3(parameter.name(), numbers[0], numbers[1], numbers[2]);
                case 4 -> values.setVec4(parameter.name(), numbers[0], numbers[1], numbers[2], numbers[3]);
                default -> {
                }
            }
        }
        return values;
    }

    /**
     * Читает значение параметра в числа его типа: число, числа через запятую или {@code #RRGGBB[AA]} у цвета и
     * векторов из 3–4 чисел.
     *
     * @param type тип параметра
     * @param text запись значения
     * @return числа или {@code null}, если тип не число и не вектор или запись не читается
     */
    public static float[] numbers(String type, String text) {
        int size = switch (type) {
            case dev.sixik.unigui.xaml.shader.ShaderTypes.FLOAT -> 1;
            case dev.sixik.unigui.xaml.shader.ShaderTypes.VEC2 -> 2;
            case dev.sixik.unigui.xaml.shader.ShaderTypes.VEC3 -> 3;
            case dev.sixik.unigui.xaml.shader.ShaderTypes.VEC4, dev.sixik.unigui.xaml.shader.ShaderTypes.COLOR -> 4;
            default -> 0;
        };
        String value = text == null ? "" : text.trim();
        if (size == 0 || value.isEmpty()) return null;
        try {
            if (value.startsWith("#")) {
                if (size < 3) return null;
                int argb = dev.sixik.unigui.xaml.shader.ShaderGraphDocument.color(value);
                float[] rgba = {(argb >> 16 & 0xFF) / 255.0f, (argb >> 8 & 0xFF) / 255.0f, (argb & 0xFF) / 255.0f,
                        (argb >>> 24) / 255.0f};
                return java.util.Arrays.copyOf(rgba, size);
            }
            String[] parts = value.split("\\s*,\\s*|\\s+");
            if (parts.length != 1 && parts.length != size) return null;
            float[] numbers = new float[size];
            for (int i = 0; i < size; i++) numbers[i] = Float.parseFloat(parts[Math.min(i, parts.length - 1)]);
            return numbers;
        } catch (RuntimeException unreadable) {
            return null;
        }
    }

    /**
     * @param id    имя шейдера
     * @param color цвет {@code 0xAARRGGBB}
     * @return шейдер, который заливает виджет одним цветом
     */
    public static ShaderSource fallback(String id, int color) {
        String rgba = channel(color >> 16) + ", " + channel(color >> 8) + ", " + channel(color) + ", " + channel(color >>> 24);
        return ShaderSource.source(id, BOX_VERTEX, "#version 150\n\nout vec4 fragColor;\n\nvoid main() {\n    fragColor = vec4("
                + rgba + ");\n}\n");
    }

    private static String channel(int value) {
        return Float.toString((value & 0xFF) / 255.0f);
    }

    private static String text(byte[] data) {
        return new String(data, StandardCharsets.UTF_8);
    }

    @Override
    public Optional<ShaderSource> load(ShaderHandle handle) {
        return Optional.ofNullable(loadOrNull(handle));
    }

    @Override
    public ShaderSource loadOrNull(ShaderHandle handle) {
        String id = handle.id();
        int colon = id.indexOf(':');
        if (colon >= 0) {
            if (!id.substring(0, colon).equals(namespace)) return null; // другой пак или игра
            id = id.substring(colon + 1);
        }
        if (id.endsWith(GRAPH)) return graph(handle.id(), FOLDER + id);
        String path = FOLDER + (id.endsWith(FRAGMENT) ? id : id + FRAGMENT);
        byte[] fragment = files.apply(path);
        String base = path.substring(0, path.length() - FRAGMENT.length());
        if (fragment == null) return graph(handle.id(), base + GRAPH);
        byte[] vertex = files.apply(base + ".vsh");
        return ShaderSource.source(handle.id(), vertex == null ? BOX_VERTEX : text(vertex), text(fragment));
    }

    private ShaderSource graph(String id, String path) {
        byte[] source = files.apply(path);
        if (source == null) return null;
        Built known = built.get(path);
        if (known != null && java.util.Arrays.equals(known.source(), source)) return known.shader();
        ShaderSource shader = compile(id, path, text(source));
        built.put(path, new Built(source, shader));
        return shader;
    }

    private record Built(byte[] source, ShaderSource shader) {
    }
}

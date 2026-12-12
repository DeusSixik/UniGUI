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

    private final String namespace;
    private final Function<String, byte[]> files;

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

    @Override
    public Optional<ShaderSource> load(ShaderHandle handle) {
        return Optional.ofNullable(loadOrNull(handle));
    }

    @Override
    public ShaderSource loadOrNull(ShaderHandle handle) {
        String id = handle.id();
        int colon = id.indexOf(':');
        if (colon >= 0) {
            if (namespace == null || !id.substring(0, colon).equals(namespace)) return null; // другой пак или игра
            id = id.substring(colon + 1);
        }
        String path = FOLDER + (id.endsWith(FRAGMENT) ? id : id + FRAGMENT);
        byte[] fragment = files.apply(path);
        if (fragment == null) return null;
        byte[] vertex = files.apply(path.substring(0, path.length() - FRAGMENT.length()) + ".vsh");
        return ShaderSource.source(handle.id(), vertex == null ? BOX_VERTEX : text(vertex), text(fragment));
    }

    private static String text(byte[] data) {
        return new String(data, StandardCharsets.UTF_8);
    }
}

package dev.sixik.unigui.xaml.shader;

import java.util.List;

/**
 * Шейдер, собранный из графа.
 *
 * @param target     цель
 * @param version    версия GLSL
 * @param fragment   фрагментный шейдер ({@code .fsh})
 * @param vertex     вершинный шейдер ({@code .vsh}) или {@code null}, если подходит вершинный шейдер цели по умолчанию
 * @param parameters параметры: юниформы, которые задаёт виджет
 * @param fallback   цвет {@code 0xAARRGGBB}, если шейдер нельзя запустить, или {@code null}
 */
public record GeneratedShader(String target, int version, String fragment, String vertex,
                              List<ShaderParameter> parameters, Integer fallback) {
    public GeneratedShader {
        parameters = List.copyOf(parameters);
    }
}

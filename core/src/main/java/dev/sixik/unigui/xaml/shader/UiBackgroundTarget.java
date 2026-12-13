package dev.sixik.unigui.xaml.shader;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Цель {@code ui.background}: фон виджета. Шейдер рисует прямоугольник виджета, {@code UV} идёт от (0, 0) слева
 * сверху до (1, 1) справа снизу. Работает только фрагментная стадия; вершинный шейдер — квадрат виджета, как у
 * шейдеров пака без своего {@code .vsh}.
 *
 * <p>Выход один: {@code Color} ({@code color}, RGBA с прямой альфой). Прозрачность идёт в цвете, поэтому
 * альфа цвета или параметра доходит до экрана как есть; {@code vec3} в этот выход подаётся с альфой 1.</p>
 */
public final class UiBackgroundTarget implements ShaderTarget {
    /**
     * Имя цели в документе.
     */
    public static final String ID = "ui.background";
    private static final List<Builtin> INPUTS = List.of(
            new Builtin("UV", "UV", ShaderTypes.VEC2, "uv", "0..1 across the widget, (0, 0) at the top left."),
            new Builtin("BoxSize", "Box Size", ShaderTypes.VEC2, "boxSize", "Size of the widget in UI units."),
            new Builtin("BoxPosition", "Box Position", ShaderTypes.VEC2, "uv * boxSize",
                    "Position inside the widget in UI units, (0, 0) at the top left."),
            new Builtin("ScreenPosition", "Screen Position", ShaderTypes.VEC2,
                    "mix(SquareVertex.xy, SquareVertex.zw, uv)", "Position on the screen in UI units."),
            new Builtin("ScreenSize", "Screen Size", ShaderTypes.VEC2, "ScreenSize", "Size of the screen in UI units."),
            new Builtin("GuiScale", "GUI Scale", ShaderTypes.FLOAT, "GuiScale", "Pixels per UI unit."),
            new Builtin("Time", "Time", ShaderTypes.FLOAT, "Time", "Seconds; grows while the game runs."));
    private static final Map<String, String> UNIFORMS = Map.of(
            "ScreenPosition", "uniform vec4 SquareVertex;",
            "ScreenSize", "uniform vec2 ScreenSize;",
            "GuiScale", "uniform float GuiScale;",
            "Time", "uniform float Time;");
    private static final Set<String> RESERVED = Set.of("uv", "boxSize", "fragColor", "Time", "ScreenSize",
            "SquareVertex", "GuiScale", "PoseStack", "Position", "main");
    private static final String VERTEX_BODY = """
            void main() {
                uv = vec2(Position.x * 0.5 + 0.5, 0.5 - Position.y * 0.5);
                boxSize = SquareVertex.zw - SquareVertex.xy;
                vec2 p = mix(SquareVertex.xy, SquareVertex.zw, uv);
                gl_Position = vec4(p.x / max(ScreenSize.x, 1.0) * 2.0 - 1.0,
                        1.0 - p.y / max(ScreenSize.y, 1.0) * 2.0, 0.0, 1.0);
            }
            """;

    /**
     * Вершинный шейдер для версий, которые не совпадают с вершинным шейдером пака по умолчанию ({@code #version 150}).
     */
    private static String vertex(int version) {
        if (version == 150) return null;
        boolean modern = version >= 130;
        return "#version " + version + "\n\n"
                + (modern ? "in" : "attribute") + " vec3 Position;\n"
                + (modern ? "out" : "varying") + " vec2 uv;\n"
                + (modern ? "out" : "varying") + " vec2 boxSize;\n"
                + "uniform vec2 ScreenSize;\nuniform vec4 SquareVertex;\n\n" + VERTEX_BODY;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String title() {
        return "Widget background";
    }

    @Override
    public List<Builtin> inputs() {
        return INPUTS;
    }

    @Override
    public List<Output> outputs() {
        return List.of(new Output("Color", ShaderTypes.COLOR, "1"));
    }

    @Override
    public String checkParameters(List<ShaderParameter> parameters) {
        for (ShaderParameter parameter : parameters) {
            if (RESERVED.contains(parameter.name())) {
                return "parameter name '" + parameter.name() + "' is used by the widget background itself.";
            }
        }
        return "";
    }

    @Override
    public GeneratedShader assemble(ShaderCode code, List<ShaderParameter> parameters, Integer fallback) {
        boolean modern = code.modern();
        String in = modern ? "in" : "varying";
        StringBuilder out = new StringBuilder();
        out.append("#version ").append(code.version()).append("\n\n");
        out.append(in).append(" vec2 uv;\n").append(in).append(" vec2 boxSize;\n");
        for (Builtin input : INPUTS) {
            String uniform = UNIFORMS.get(input.id());
            if (uniform != null && code.builtins().contains(input.id())) out.append(uniform).append('\n');
        }
        for (String uniform : code.uniforms()) out.append(uniform).append('\n');
        if (modern) out.append("out vec4 fragColor;\n");
        for (String function : code.functions()) out.append('\n').append(function).append('\n');
        out.append("\nvoid main() {\n");
        for (String line : code.body()) out.append("    ").append(line).append('\n');
        ShaderValue color = code.results().get("Color");
        out.append("    ").append(modern ? "fragColor" : "gl_FragColor").append(" = ").append(color.code())
                .append(";\n}\n");
        return new GeneratedShader(ID, code.version(), out.toString(), vertex(code.version()), parameters, fallback);
    }
}

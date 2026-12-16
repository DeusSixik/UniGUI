package dev.sixik.unigui.xaml.shader.nodes;

import dev.sixik.unigui.xaml.logic.node.GraphNode;
import dev.sixik.unigui.xaml.logic.node.InputPort;
import dev.sixik.unigui.xaml.logic.node.NodePorts;
import dev.sixik.unigui.xaml.logic.node.OutputPort;
import dev.sixik.unigui.xaml.shader.*;

/**
 * Математика и векторы графа шейдера. Пины типа {@code T} принимают число или вектор: тип выводится по проводам.
 */
public final class MathNodes {
    private MathNodes() {
    }

    /**
     * Нода с одним входом: {@code sin(in)}.
     */
    public abstract static class Unary extends ShaderNode {
        @InputPort(id = "in", type = "T")
        public ShaderValue source;
        @OutputPort(id = "out", type = "T")
        public ShaderValue result;

        /**
         * @return выражение с {@code %s} на месте входа
         */
        protected abstract String template();

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(type("out"), template(), source);
        }
    }

    /**
     * Нода с двумя входами одного типа: {@code a + b}.
     */
    public abstract static class Binary extends ShaderNode {
        @InputPort(type = "T")
        public ShaderValue a;
        @InputPort(type = "T")
        public ShaderValue b;
        @OutputPort(type = "T")
        public ShaderValue result;

        /**
         * @return выражение с {@code %s} на местах {@code a} и {@code b}
         */
        protected abstract String template();

        /**
         * @return значение входов без провода
         */
        protected String identity() {
            return "0";
        }

        @Override
        protected void shape(NodePorts ports) {
            initial("a", identity());
            initial("b", identity());
        }

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(type("result"), template(), a, b);
        }
    }

    @GraphNode(id = "Math.Add", title = "Add", category = "Math", sign = "+", providers = ShaderGraphNodes.class)
    public static final class Add extends Binary {
        @Override
        protected String template() {
            return "%s + %s";
        }
    }

    @GraphNode(id = "Math.Subtract", title = "Subtract", category = "Math", sign = "-", providers = ShaderGraphNodes.class)
    public static final class Subtract extends Binary {
        @Override
        protected String template() {
            return "%s - %s";
        }
    }

    @GraphNode(id = "Math.Multiply", title = "Multiply", category = "Math", sign = "×", providers = ShaderGraphNodes.class)
    public static final class Multiply extends Binary {
        @Override
        protected String template() {
            return "%s * %s";
        }

        @Override
        protected String identity() {
            return "1";
        }
    }

    @GraphNode(id = "Math.Divide", title = "Divide", category = "Math", sign = "÷", providers = ShaderGraphNodes.class)
    public static final class Divide extends Binary {
        @Override
        protected String template() {
            return "%s / %s";
        }

        @Override
        protected String identity() {
            return "1";
        }
    }

    @GraphNode(id = "Math.Min", title = "Min", category = "Math", providers = ShaderGraphNodes.class)
    public static final class Min extends Binary {
        @Override
        protected String template() {
            return "min(%s, %s)";
        }
    }

    @GraphNode(id = "Math.Max", title = "Max", category = "Math", providers = ShaderGraphNodes.class)
    public static final class Max extends Binary {
        @Override
        protected String template() {
            return "max(%s, %s)";
        }
    }

    @GraphNode(id = "Math.Power", title = "Power", category = "Math", providers = ShaderGraphNodes.class)
    public static final class Power extends Binary {
        @Override
        protected String template() {
            return "pow(%s, %s)";
        }

        @Override
        protected String identity() {
            return "1";
        }
    }

    @GraphNode(id = "Math.Modulo", title = "Modulo", category = "Math", providers = ShaderGraphNodes.class)
    public static final class Modulo extends Binary {
        @Override
        protected String template() {
            return "mod(%s, %s)";
        }

        @Override
        protected String identity() {
            return "1";
        }
    }

    @GraphNode(id = "Math.Lerp", title = "Lerp", category = "Math",
            description = "Blends from A to B by T: 0 gives A, 1 gives B.", providers = ShaderGraphNodes.class)
    public static final class Lerp extends ShaderNode {
        @InputPort(type = "T", initial = "0")
        public ShaderValue a;
        @InputPort(type = "T", initial = "1")
        public ShaderValue b;
        @InputPort(id = "t", type = "T", initial = "0.5")
        public ShaderValue amount;
        @OutputPort(type = "T")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(type("result"), "mix(%s, %s, %s)", a, b, amount);
        }
    }

    @GraphNode(id = "Math.Clamp", title = "Clamp", category = "Math", providers = ShaderGraphNodes.class)
    public static final class Clamp extends ShaderNode {
        @InputPort(id = "in", type = "T")
        public ShaderValue source;
        @InputPort(type = "T", initial = "0")
        public ShaderValue min;
        @InputPort(type = "T", initial = "1")
        public ShaderValue max;
        @OutputPort(id = "out", type = "T")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(type("out"), "clamp(%s, %s, %s)", source, min, max);
        }
    }

    @GraphNode(id = "Math.Saturate", title = "Saturate", category = "Math",
            description = "Clamps to 0..1.", providers = ShaderGraphNodes.class)
    public static final class Saturate extends Unary {
        @Override
        protected String template() {
            return "clamp(%s, 0.0, 1.0)";
        }
    }

    @GraphNode(id = "Math.Step", title = "Step", category = "Math",
            description = "0 below Edge, 1 from Edge on.", providers = ShaderGraphNodes.class)
    public static final class Step extends ShaderNode {
        @InputPort(type = "T", initial = "0.5")
        public ShaderValue edge;
        @InputPort(id = "in", type = "T")
        public ShaderValue source;
        @OutputPort(id = "out", type = "T")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(type("out"), "step(%s, %s)", edge, source);
        }
    }

    @GraphNode(id = "Math.Smoothstep", title = "Smoothstep", category = "Math",
            description = "Smooth 0..1 between Edge 0 and Edge 1.", providers = ShaderGraphNodes.class)
    public static final class Smoothstep extends ShaderNode {
        @InputPort(type = "T", initial = "0")
        public ShaderValue edge0;
        @InputPort(type = "T", initial = "1")
        public ShaderValue edge1;
        @InputPort(id = "in", type = "T")
        public ShaderValue source;
        @OutputPort(id = "out", type = "T")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(type("out"), "smoothstep(%s, %s, %s)", edge0, edge1, source);
        }
    }

    @GraphNode(id = "Math.Sin", title = "Sine", category = "Math", providers = ShaderGraphNodes.class)
    public static final class Sin extends Unary {
        @Override
        protected String template() {
            return "sin(%s)";
        }
    }

    @GraphNode(id = "Math.Cos", title = "Cosine", category = "Math", providers = ShaderGraphNodes.class)
    public static final class Cos extends Unary {
        @Override
        protected String template() {
            return "cos(%s)";
        }
    }

    @GraphNode(id = "Math.Fract", title = "Fraction", category = "Math", providers = ShaderGraphNodes.class)
    public static final class Fract extends Unary {
        @Override
        protected String template() {
            return "fract(%s)";
        }
    }

    @GraphNode(id = "Math.Floor", title = "Floor", category = "Math", providers = ShaderGraphNodes.class)
    public static final class Floor extends Unary {
        @Override
        protected String template() {
            return "floor(%s)";
        }
    }

    @GraphNode(id = "Math.Abs", title = "Absolute", category = "Math", providers = ShaderGraphNodes.class)
    public static final class Abs extends Unary {
        @Override
        protected String template() {
            return "abs(%s)";
        }
    }

    @GraphNode(id = "Math.OneMinus", title = "One Minus", category = "Math", sign = "1-", providers = ShaderGraphNodes.class)
    public static final class OneMinus extends Unary {
        @Override
        protected String template() {
            return "1.0 - %s";
        }
    }

    @GraphNode(id = "Math.Negate", title = "Negate", category = "Math", providers = ShaderGraphNodes.class)
    public static final class Negate extends Unary {
        @Override
        protected String template() {
            return "-%s";
        }
    }

    /**
     * Округление; в GLSL 120 нет {@code round}, там оно записано через {@code floor}.
     */
    @GraphNode(id = "Math.Round", title = "Round", category = "Math", providers = ShaderGraphNodes.class)
    public static final class Round extends ShaderNode {
        @InputPort(id = "in", type = "T")
        public ShaderValue source;
        @OutputPort(id = "out", type = "T")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.modern() ? code.value(type("out"), "round(%s)", source)
                    : code.value(type("out"), "floor(%s + 0.5)", source);
        }
    }

    /**
     * Отбрасывает дробную часть к нулю; такой функции в GLSL 120 нет.
     */
    @GraphNode(id = "Math.Truncate", title = "Truncate", category = "Math", providers = ShaderGraphNodes.class)
    @ShaderNodeInfo(version = 130)
    public static final class Truncate extends Unary {
        @Override
        protected String template() {
            return "trunc(%s)";
        }
    }

    // ------------------------------------------------------------------ векторы

    @GraphNode(id = "Vector.Length", title = "Length", category = "Vector", providers = ShaderGraphNodes.class)
    public static final class Length extends ShaderNode {
        @InputPort(id = "in", type = "T")
        public ShaderValue source;
        @OutputPort(id = "out", type = "float")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(ShaderTypes.FLOAT, "length(%s)", source);
        }
    }

    @GraphNode(id = "Vector.Distance", title = "Distance", category = "Vector", providers = ShaderGraphNodes.class)
    public static final class Distance extends ShaderNode {
        @InputPort(type = "T")
        public ShaderValue a;
        @InputPort(type = "T")
        public ShaderValue b;
        @OutputPort(id = "out", type = "float")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(ShaderTypes.FLOAT, "distance(%s, %s)", a, b);
        }
    }

    @GraphNode(id = "Vector.Dot", title = "Dot Product", category = "Vector", providers = ShaderGraphNodes.class)
    public static final class Dot extends ShaderNode {
        @InputPort(type = "T")
        public ShaderValue a;
        @InputPort(type = "T")
        public ShaderValue b;
        @OutputPort(id = "out", type = "float")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(ShaderTypes.FLOAT, "dot(%s, %s)", a, b);
        }
    }

    @GraphNode(id = "Vector.Normalize", title = "Normalize", category = "Vector", providers = ShaderGraphNodes.class)
    public static final class Normalize extends Unary {
        @Override
        protected String template() {
            return "normalize(%s)";
        }
    }

    /**
     * Раскладывает вектор на числа; выходов столько, сколько компонент у подключённого вектора.
     */
    @GraphNode(id = "Vector.Split", title = "Split", category = "Vector", providers = ShaderGraphNodes.class)
    public static final class Split extends ShaderNode {
        @InputPort(id = "in", type = "T")
        public ShaderValue source;
        @OutputPort(type = "float")
        public ShaderValue x;
        @OutputPort(type = "float")
        public ShaderValue y;
        @OutputPort(type = "float")
        public ShaderValue z;
        @OutputPort(type = "float")
        public ShaderValue w;

        @Override
        protected void shape(NodePorts ports) {
            String wired = shader().wired("in");
            int size = ShaderTypes.size(wired) == 0 ? 4 : ShaderTypes.size(wired);
            if (ShaderTypes.size(wired) == 0) ports.type("in", ShaderTypes.VEC4); // без провода — все четыре
            String[] names = {"x", "y", "z", "w"};
            for (int i = size; i < 4; i++) ports.remove(names[i]);
        }

        @Override
        protected void emit(ShaderCode code) {
            if (type("in").equals(ShaderTypes.FLOAT)) {
                x = source;
                return;
            }
            int size = ShaderTypes.size(type("in"));
            x = code.inline(ShaderTypes.FLOAT, "%s.x", source);
            y = code.inline(ShaderTypes.FLOAT, "%s.y", source);
            if (size > 2) z = code.inline(ShaderTypes.FLOAT, "%s.z", source);
            if (size > 3) w = code.inline(ShaderTypes.FLOAT, "%s.w", source);
        }
    }

    /**
     * Собирает вектор из чисел.
     */
    @GraphNode(id = "Vector.Combine", title = "Combine", category = "Vector", providers = ShaderGraphNodes.class)
    public static final class Combine extends ShaderNode {
        @InputPort(type = "float", initial = "0")
        public ShaderValue x;
        @InputPort(type = "float", initial = "0")
        public ShaderValue y;
        @InputPort(type = "float", initial = "0")
        public ShaderValue z;
        @InputPort(type = "float", initial = "1")
        public ShaderValue w;
        @OutputPort(type = "vec2")
        public ShaderValue xy;
        @OutputPort(type = "vec3")
        public ShaderValue xyz;
        @OutputPort(type = "vec4")
        public ShaderValue xyzw;

        @Override
        protected void emit(ShaderCode code) {
            xyzw = code.value(ShaderTypes.VEC4, "vec4(%s, %s, %s, %s)", x, y, z, w);
            xy = code.inline(ShaderTypes.VEC2, "%s.xy", xyzw);
            xyz = code.inline(ShaderTypes.VEC3, "%s.xyz", xyzw);
        }
    }
}

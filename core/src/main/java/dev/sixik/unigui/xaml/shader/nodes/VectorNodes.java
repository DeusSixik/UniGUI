package dev.sixik.unigui.xaml.shader.nodes;

import dev.sixik.unigui.xaml.logic.node.GraphNode;
import dev.sixik.unigui.xaml.logic.node.InputPort;
import dev.sixik.unigui.xaml.logic.node.OutputPort;
import dev.sixik.unigui.xaml.shader.*;

/**
 * Ноды {@code Break} и {@code Make} в духе Unreal Engine: разбирают вектор, цвет или матрицу на части и собирают
 * обратно. В отличие от обобщённых {@code Split} и {@code Combine}, у каждой ноды свой тип входа, поэтому палитра
 * провода предлагает ровно ту, что подходит выходу.
 */
public final class VectorNodes {
    private VectorNodes() {
    }

    /**
     * Раскладывает vec2 на числа.
     */
    @GraphNode(id = "Vector.Break2", title = "Break Vector2", category = "Vector", providers = ShaderGraphNodes.class)
    public static final class BreakVector2 extends ShaderNode {
        @InputPort(id = "in", type = "vec2")
        public ShaderValue source;
        @OutputPort(type = "float")
        public ShaderValue x;
        @OutputPort(type = "float")
        public ShaderValue y;

        @Override
        protected void emit(ShaderCode code) {
            x = code.inline(ShaderTypes.FLOAT, "%s.x", source);
            y = code.inline(ShaderTypes.FLOAT, "%s.y", source);
        }
    }

    /**
     * Раскладывает vec3 на числа.
     */
    @GraphNode(id = "Vector.Break3", title = "Break Vector3", category = "Vector", providers = ShaderGraphNodes.class)
    public static final class BreakVector3 extends ShaderNode {
        @InputPort(id = "in", type = "vec3")
        public ShaderValue source;
        @OutputPort(type = "float")
        public ShaderValue x;
        @OutputPort(type = "float")
        public ShaderValue y;
        @OutputPort(type = "float")
        public ShaderValue z;

        @Override
        protected void emit(ShaderCode code) {
            x = code.inline(ShaderTypes.FLOAT, "%s.x", source);
            y = code.inline(ShaderTypes.FLOAT, "%s.y", source);
            z = code.inline(ShaderTypes.FLOAT, "%s.z", source);
        }
    }

    /**
     * Раскладывает vec4 на числа.
     */
    @GraphNode(id = "Vector.Break4", title = "Break Vector4", category = "Vector", providers = ShaderGraphNodes.class)
    public static final class BreakVector4 extends ShaderNode {
        @InputPort(id = "in", type = "vec4")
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
        protected void emit(ShaderCode code) {
            x = code.inline(ShaderTypes.FLOAT, "%s.x", source);
            y = code.inline(ShaderTypes.FLOAT, "%s.y", source);
            z = code.inline(ShaderTypes.FLOAT, "%s.z", source);
            w = code.inline(ShaderTypes.FLOAT, "%s.w", source);
        }
    }

    /**
     * Раскладывает цвет на каналы.
     */
    @GraphNode(id = "Color.Break", title = "Break Color", category = "Color", providers = ShaderGraphNodes.class)
    public static final class BreakColor extends ShaderNode {
        @InputPort(id = "in", type = "color")
        public ShaderValue source;
        @OutputPort(type = "float")
        public ShaderValue r;
        @OutputPort(type = "float")
        public ShaderValue g;
        @OutputPort(type = "float")
        public ShaderValue b;
        @OutputPort(type = "float")
        public ShaderValue a;

        @Override
        protected void emit(ShaderCode code) {
            r = code.inline(ShaderTypes.FLOAT, "%s.r", source);
            g = code.inline(ShaderTypes.FLOAT, "%s.g", source);
            b = code.inline(ShaderTypes.FLOAT, "%s.b", source);
            a = code.inline(ShaderTypes.FLOAT, "%s.a", source);
        }
    }

    /**
     * Раскладывает {@code mat3} на столбцы, как их хранит GLSL.
     */
    @GraphNode(id = "Matrix.Break3", title = "Break Matrix3", category = "Matrix", providers = ShaderGraphNodes.class)
    public static final class BreakMatrix3 extends ShaderNode {
        @InputPort(id = "in", type = "mat3")
        public ShaderValue source;
        @OutputPort(type = "vec3")
        public ShaderValue column0;
        @OutputPort(type = "vec3")
        public ShaderValue column1;
        @OutputPort(type = "vec3")
        public ShaderValue column2;

        @Override
        protected void emit(ShaderCode code) {
            column0 = code.inline(ShaderTypes.VEC3, "%s[0]", source);
            column1 = code.inline(ShaderTypes.VEC3, "%s[1]", source);
            column2 = code.inline(ShaderTypes.VEC3, "%s[2]", source);
        }
    }

    /**
     * Раскладывает {@code mat4} на столбцы, как их хранит GLSL.
     */
    @GraphNode(id = "Matrix.Break4", title = "Break Matrix4", category = "Matrix", providers = ShaderGraphNodes.class)
    public static final class BreakMatrix4 extends ShaderNode {
        @InputPort(id = "in", type = "mat4")
        public ShaderValue source;
        @OutputPort(type = "vec4")
        public ShaderValue column0;
        @OutputPort(type = "vec4")
        public ShaderValue column1;
        @OutputPort(type = "vec4")
        public ShaderValue column2;
        @OutputPort(type = "vec4")
        public ShaderValue column3;

        @Override
        protected void emit(ShaderCode code) {
            column0 = code.inline(ShaderTypes.VEC4, "%s[0]", source);
            column1 = code.inline(ShaderTypes.VEC4, "%s[1]", source);
            column2 = code.inline(ShaderTypes.VEC4, "%s[2]", source);
            column3 = code.inline(ShaderTypes.VEC4, "%s[3]", source);
        }
    }

    /**
     * Собирает vec2 из чисел.
     */
    @GraphNode(id = "Vector.Make2", title = "Make Vector2", category = "Vector", providers = ShaderGraphNodes.class)
    public static final class MakeVector2 extends ShaderNode {
        @InputPort(type = "float", initial = "0")
        public ShaderValue x;
        @InputPort(type = "float", initial = "0")
        public ShaderValue y;
        @OutputPort(id = "out", type = "vec2")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(ShaderTypes.VEC2, "vec2(%s, %s)", x, y);
        }
    }

    /**
     * Собирает vec3 из чисел.
     */
    @GraphNode(id = "Vector.Make3", title = "Make Vector3", category = "Vector", providers = ShaderGraphNodes.class)
    public static final class MakeVector3 extends ShaderNode {
        @InputPort(type = "float", initial = "0")
        public ShaderValue x;
        @InputPort(type = "float", initial = "0")
        public ShaderValue y;
        @InputPort(type = "float", initial = "0")
        public ShaderValue z;
        @OutputPort(id = "out", type = "vec3")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(ShaderTypes.VEC3, "vec3(%s, %s, %s)", x, y, z);
        }
    }

    /**
     * Собирает vec4 из чисел.
     */
    @GraphNode(id = "Vector.Make4", title = "Make Vector4", category = "Vector", providers = ShaderGraphNodes.class)
    public static final class MakeVector4 extends ShaderNode {
        @InputPort(type = "float", initial = "0")
        public ShaderValue x;
        @InputPort(type = "float", initial = "0")
        public ShaderValue y;
        @InputPort(type = "float", initial = "0")
        public ShaderValue z;
        @InputPort(type = "float", initial = "0")
        public ShaderValue w;
        @OutputPort(id = "out", type = "vec4")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(ShaderTypes.VEC4, "vec4(%s, %s, %s, %s)", x, y, z, w);
        }
    }

    /**
     * Собирает цвет из каналов.
     */
    @GraphNode(id = "Color.Make", title = "Make Color", category = "Color", providers = ShaderGraphNodes.class)
    public static final class MakeColor extends ShaderNode {
        @InputPort(type = "float", initial = "0")
        public ShaderValue r;
        @InputPort(type = "float", initial = "0")
        public ShaderValue g;
        @InputPort(type = "float", initial = "0")
        public ShaderValue b;
        @InputPort(type = "float", initial = "1")
        public ShaderValue a;
        @OutputPort(id = "out", type = "color")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(ShaderTypes.COLOR, "vec4(%s, %s, %s, %s)", r, g, b, a);
        }
    }

    /**
     * Собирает {@code mat3} из столбцов; без проводов — единичная матрица.
     */
    @GraphNode(id = "Matrix.Make3", title = "Make Matrix3", category = "Matrix", providers = ShaderGraphNodes.class)
    public static final class MakeMatrix3 extends ShaderNode {
        @InputPort(type = "vec3", initial = "1, 0, 0")
        public ShaderValue column0;
        @InputPort(type = "vec3", initial = "0, 1, 0")
        public ShaderValue column1;
        @InputPort(type = "vec3", initial = "0, 0, 1")
        public ShaderValue column2;
        @OutputPort(id = "out", type = "mat3")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(ShaderTypes.MAT3, "mat3(%s, %s, %s)", column0, column1, column2);
        }
    }

    /**
     * Собирает {@code mat4} из столбцов; без проводов — единичная матрица.
     */
    @GraphNode(id = "Matrix.Make4", title = "Make Matrix4", category = "Matrix", providers = ShaderGraphNodes.class)
    public static final class MakeMatrix4 extends ShaderNode {
        @InputPort(type = "vec4", initial = "1, 0, 0, 0")
        public ShaderValue column0;
        @InputPort(type = "vec4", initial = "0, 1, 0, 0")
        public ShaderValue column1;
        @InputPort(type = "vec4", initial = "0, 0, 1, 0")
        public ShaderValue column2;
        @InputPort(type = "vec4", initial = "0, 0, 0, 1")
        public ShaderValue column3;
        @OutputPort(id = "out", type = "mat4")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(ShaderTypes.MAT4, "mat4(%s, %s, %s, %s)", column0, column1, column2, column3);
        }
    }

    /**
     * Умножает матрицу на вектор: {@code m * v}.
     */
    @GraphNode(id = "Matrix.Transform3", title = "Transform Vector3", category = "Matrix", providers = ShaderGraphNodes.class)
    public static final class TransformVector3 extends ShaderNode {
        @InputPort(id = "matrix", type = "mat3")
        public ShaderValue matrix;
        @InputPort(id = "vector", type = "vec3")
        public ShaderValue vector;
        @OutputPort(id = "out", type = "vec3")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(ShaderTypes.VEC3, "(%s * %s)", matrix, vector);
        }
    }

    /**
     * Транспонирует матрицу.
     */
    @GraphNode(id = "Matrix.Transpose3", title = "Transpose Matrix3", category = "Matrix", providers = ShaderGraphNodes.class)
    public static final class TransposeMatrix3 extends ShaderNode {
        @InputPort(id = "in", type = "mat3")
        public ShaderValue source;
        @OutputPort(id = "out", type = "mat3")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(ShaderTypes.MAT3, "transpose(%s)", source);
        }
    }

    /**
     * Обращает матрицу; {@code inverse} есть в GLSL с версии 1.40.
     */
    @ShaderNodeInfo(version = 150)
    @GraphNode(id = "Matrix.Inverse3", title = "Inverse Matrix3", category = "Matrix", providers = ShaderGraphNodes.class)
    public static final class InverseMatrix3 extends ShaderNode {
        @InputPort(id = "in", type = "mat3")
        public ShaderValue source;
        @OutputPort(id = "out", type = "mat3")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(ShaderTypes.MAT3, "inverse(%s)", source);
        }
    }

    /**
     * Умножает матрицу на вектор: {@code m * v}.
     */
    @GraphNode(id = "Matrix.Transform4", title = "Transform Vector4", category = "Matrix", providers = ShaderGraphNodes.class)
    public static final class TransformVector4 extends ShaderNode {
        @InputPort(id = "matrix", type = "mat4")
        public ShaderValue matrix;
        @InputPort(id = "vector", type = "vec4")
        public ShaderValue vector;
        @OutputPort(id = "out", type = "vec4")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(ShaderTypes.VEC4, "(%s * %s)", matrix, vector);
        }
    }

    /**
     * Транспонирует матрицу.
     */
    @GraphNode(id = "Matrix.Transpose4", title = "Transpose Matrix4", category = "Matrix", providers = ShaderGraphNodes.class)
    public static final class TransposeMatrix4 extends ShaderNode {
        @InputPort(id = "in", type = "mat4")
        public ShaderValue source;
        @OutputPort(id = "out", type = "mat4")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(ShaderTypes.MAT4, "transpose(%s)", source);
        }
    }

    /**
     * Обращает матрицу; {@code inverse} есть в GLSL с версии 1.40.
     */
    @ShaderNodeInfo(version = 150)
    @GraphNode(id = "Matrix.Inverse4", title = "Inverse Matrix4", category = "Matrix", providers = ShaderGraphNodes.class)
    public static final class InverseMatrix4 extends ShaderNode {
        @InputPort(id = "in", type = "mat4")
        public ShaderValue source;
        @OutputPort(id = "out", type = "mat4")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(ShaderTypes.MAT4, "inverse(%s)", source);
        }
    }

    /**
     * Цвет из RGB и прозрачности: так маска или число задают альфу выхода.
     */
    @GraphNode(id = "Color.SetAlpha", title = "Set Alpha", category = "Color", providers = ShaderGraphNodes.class)
    public static final class SetAlpha extends ShaderNode {
        @InputPort(type = "vec3", initial = "1")
        public ShaderValue rgb;
        @InputPort(id = "alpha", type = "float", initial = "1")
        public ShaderValue alpha;
        @OutputPort(id = "out", type = "color")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(ShaderTypes.COLOR, "vec4(%s, %s)", rgb, alpha);
        }
    }
}

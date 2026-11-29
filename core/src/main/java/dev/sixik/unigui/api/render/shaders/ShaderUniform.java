package dev.sixik.unigui.api.render.shaders;

import dev.sixik.unigui.api.docs.AiDoc;

import java.util.Arrays;

/**
 * Immutable value of a single shader uniform.
 *
 * <p>A uniform stores its type and either a float-array payload or an int payload. Arrays are copied on
 * creation and read so the draw command does not depend on an external mutable array.</p>
 */
@AiDoc(
        summary = "Immutable container holding a single typed shader parameter payload (float, int, vector, or mat4).",
        purpose = "Wraps typed shader uniform values with defensive copying so graphics draw commands remain immutable.",
        useWhen = {
                "Construct individual uniforms using `ShaderUniform.float1()`, `vec2()`, `vec3()`, `vec4()`, or `mat4()`.",
                "Inspect uniform types and raw float arrays when writing custom graphics backend adapters."
        },
        criticalRules = {
                "Array values are defensively copied on creation and extraction.",
                "`mat4` requires an array of exactly 16 float values."
        },
        related = {"ShaderUniforms", "ShaderHandle", "DrawScope"})
public final class ShaderUniform {
    private final Type type;
    private final float[] floats;
    private final int integer;

    private ShaderUniform(Type type, float[] floats, int integer) {
        this.type = type;
        this.floats = floats == null ? new float[0] : Arrays.copyOf(floats, floats.length);
        this.integer = integer;
    }

    /**
     * Creates a float uniform.
     *
     * @param value float value
     * @return uniform of type {@link Type#FLOAT}
     */
    public static ShaderUniform float1(float value) {
        return new ShaderUniform(Type.FLOAT, new float[]{value}, 0);
    }

    /**
     * Creates an int uniform.
     *
     * @param value int value
     * @return uniform of type {@link Type#INT}
     */
    public static ShaderUniform int1(int value) {
        return new ShaderUniform(Type.INT, null, value);
    }

    /**
     * @return uniform of type {@link Type#VEC2}
     */
    public static ShaderUniform vec2(float x, float y) {
        return new ShaderUniform(Type.VEC2, new float[]{x, y}, 0);
    }

    /**
     * @return uniform of type {@link Type#VEC3}
     */
    public static ShaderUniform vec3(float x, float y, float z) {
        return new ShaderUniform(Type.VEC3, new float[]{x, y, z}, 0);
    }

    /**
     * @return uniform of type {@link Type#VEC4}
     */
    public static ShaderUniform vec4(float x, float y, float z, float w) {
        return new ShaderUniform(Type.VEC4, new float[]{x, y, z, w}, 0);
    }

    /**
     * Creates a mat4 uniform.
     *
     * @param values exactly 16 float values
     * @return uniform of type {@link Type#MAT4}
     */
    public static ShaderUniform mat4(float[] values) {
        if (values == null || values.length != 16) {
            throw new IllegalArgumentException("mat4 uniform requires exactly 16 values");
        }
        return new ShaderUniform(Type.MAT4, values, 0);
    }

    /**
     * @return uniform type
     */
    public Type type() {
        return type;
    }

    /**
     * @return copy of the float payload
     */
    public float[] floats() {
        return Arrays.copyOf(floats, floats.length);
    }

    /**
     * @return int payload of the uniform
     */
    public int integer() {
        return integer;
    }

    /**
     * @return independent copy of the uniform
     */
    public ShaderUniform copy() {
        return new ShaderUniform(type, floats, integer);
    }

    /**
     * Supported shader uniform types.
     */
    public enum Type {
        FLOAT,
        INT,
        VEC2,
        VEC3,
        VEC4,
        MAT4
    }
}
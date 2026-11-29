package dev.sixik.unigui.api.posteffect;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.render.shaders.ShaderUniform;
import dev.sixik.unigui.api.render.shaders.ShaderUniforms;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Uniform set for a single UI PostEffect pass.
 *
 * <p>This class is a thin layer over {@link ShaderUniforms}: the backend uploads regular shader
 * uniforms, while the PostEffect layer adds dynamic values via {@link Supplier}. This allows a HUD
 * to read external host state without leaking Minecraft types into the core API.</p>
 */
@WikiPage(
        title = "UiPostEffectUniforms",
        slug = "ui-post-effect-uniforms",
        category = "<key:ui.post.effect.uniforms.category>",
        summary = "<key:ui.post.effect.uniforms.summary>",
        order = 50
)
@WikiSection(
        title = "<key:ui.post.effect.uniforms.section.overview.title>",
        markdown = "<key:ui.post.effect.uniforms.section.overview.body>",
        order = 10
)
@WikiExample(
        title = "<key:ui.post.effect.uniforms.example.dynamic.title>",
        code = "<key:ui.post.effect.uniforms.example.dynamic.code>",
        order = 20
)
@AiDoc(
        summary = "Container for post-processing shader uniforms with static values and dynamic suppliers.",
        purpose = "Allows binding animated properties (time, player stats, color pulses) without recreating pass objects.",
        useWhen = {"Configuring shader parameters on a UiPostEffectPass."},
        related = {"UiPostEffectPass", "ShaderUniforms", "ShaderUniform"}
)
public final class UiPostEffectUniforms {
    private final LinkedHashMap<String, UniformValue> values = new LinkedHashMap<>();

    /**
     * @return new empty uniform set
     */
    @WikiMethod(
            title = "<key:ui.post.effect.uniforms.method.create.title>",
            summary = "<key:ui.post.effect.uniforms.method.create.summary>"
    )
    @WikiReturn("<key:ui.post.effect.uniforms.method.create.return>")
    public static UiPostEffectUniforms create() {
        return new UiPostEffectUniforms();
    }

    /**
     * @return empty uniform set
     */
    @WikiMethod(
            title = "<key:ui.post.effect.uniforms.method.empty.title>",
            summary = "<key:ui.post.effect.uniforms.method.empty.summary>"
    )
    @WikiReturn("<key:ui.post.effect.uniforms.method.empty.return>")
    public static UiPostEffectUniforms empty() {
        return new UiPostEffectUniforms();
    }

    private static String normalizeName(String name) {
        String normalized = name == null ? "" : name.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Uniform name must not be empty");
        }
        return normalized;
    }

    private static float safeFloat(Float value, float fallback) {
        return value == null || !Float.isFinite(value) ? fallback : value;
    }

    /**
     * Stores a static shader uniform.
     */
    @WikiMethod(
            title = "<key:ui.post.effect.uniforms.method.set.title>",
            summary = "<key:ui.post.effect.uniforms.method.set.summary>"
    )
    @WikiReturn("<key:ui.post.effect.uniforms.method.set.return>")
    public UiPostEffectUniforms set(
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.set.name>") String name,
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.set.uniform>") ShaderUniform uniform) {
        values.put(normalizeName(name), new StaticUniformValue(Objects.requireNonNull(uniform, "uniform").copy()));
        return this;
    }

    /**
     * Stores a dynamic uniform resolved before each pass.
     */
    @WikiMethod(
            title = "<key:ui.post.effect.uniforms.method.set_dynamic.title>",
            summary = "<key:ui.post.effect.uniforms.method.set_dynamic.summary>"
    )
    @WikiReturn("<key:ui.post.effect.uniforms.method.set_dynamic.return>")
    public UiPostEffectUniforms setDynamic(
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.set_dynamic.name>") String name,
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.set_dynamic.supplier>") Supplier<ShaderUniform> supplier) {
        values.put(normalizeName(name), new DynamicUniformValue(Objects.requireNonNull(supplier, "supplier")));
        return this;
    }

    /**
     * @return this set after storing a float uniform
     */
    @WikiMethod(
            title = "<key:ui.post.effect.uniforms.method.float_value.title>",
            summary = "<key:ui.post.effect.uniforms.method.float_value.summary>"
    )
    @WikiReturn("<key:ui.post.effect.uniforms.method.float_value.return>")
    public UiPostEffectUniforms floatValue(
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.float_value.name>") String name,
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.float_value.value>") float value) {
        return set(name, ShaderUniform.float1(value));
    }

    /**
     * @return this set after storing a dynamic float uniform
     */
    @WikiMethod(
            title = "<key:ui.post.effect.uniforms.method.float_supplier.title>",
            summary = "<key:ui.post.effect.uniforms.method.float_supplier.summary>"
    )
    @WikiReturn("<key:ui.post.effect.uniforms.method.float_supplier.return>")
    public UiPostEffectUniforms floatSupplier(
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.float_supplier.name>") String name,
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.float_supplier.supplier>") Supplier<Float> supplier) {
        Objects.requireNonNull(supplier, "supplier");
        return setDynamic(name, () -> ShaderUniform.float1(safeFloat(supplier.get(), 0.0f)));
    }

    /**
     * @return this set after storing an int uniform
     */
    @WikiMethod(
            title = "<key:ui.post.effect.uniforms.method.int_value.title>",
            summary = "<key:ui.post.effect.uniforms.method.int_value.summary>"
    )
    @WikiReturn("<key:ui.post.effect.uniforms.method.int_value.return>")
    public UiPostEffectUniforms intValue(
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.int_value.name>") String name,
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.int_value.value>") int value) {
        return set(name, ShaderUniform.int1(value));
    }

    /**
     * @return this set after storing a boolean uniform as int {@code 0/1}
     */
    @WikiMethod(
            title = "<key:ui.post.effect.uniforms.method.bool_value.title>",
            summary = "<key:ui.post.effect.uniforms.method.bool_value.summary>"
    )
    @WikiReturn("<key:ui.post.effect.uniforms.method.bool_value.return>")
    public UiPostEffectUniforms boolValue(
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.bool_value.name>") String name,
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.bool_value.value>") boolean value) {
        return intValue(name, value ? 1 : 0);
    }

    /**
     * @return this set after storing a vec2 uniform
     */
    @WikiMethod(
            title = "<key:ui.post.effect.uniforms.method.vec2.title>",
            summary = "<key:ui.post.effect.uniforms.method.vec2.summary>"
    )
    @WikiReturn("<key:ui.post.effect.uniforms.method.vec2.return>")
    public UiPostEffectUniforms vec2(
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.vec2.name>") String name,
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.vec2.x>") float x,
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.vec2.y>") float y) {
        return set(name, ShaderUniform.vec2(x, y));
    }

    /**
     * @return this set after storing a vec3 uniform
     */
    @WikiMethod(
            title = "<key:ui.post.effect.uniforms.method.vec3.title>",
            summary = "<key:ui.post.effect.uniforms.method.vec3.summary>"
    )
    @WikiReturn("<key:ui.post.effect.uniforms.method.vec3.return>")
    public UiPostEffectUniforms vec3(
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.vec3.name>") String name,
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.vec3.x>") float x,
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.vec3.y>") float y,
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.vec3.z>") float z) {
        return set(name, ShaderUniform.vec3(x, y, z));
    }

    /**
     * @return this set after storing a vec4 uniform
     */
    @WikiMethod(
            title = "<key:ui.post.effect.uniforms.method.vec4.title>",
            summary = "<key:ui.post.effect.uniforms.method.vec4.summary>"
    )
    @WikiReturn("<key:ui.post.effect.uniforms.method.vec4.return>")
    public UiPostEffectUniforms vec4(
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.vec4.name>") String name,
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.vec4.x>") float x,
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.vec4.y>") float y,
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.vec4.z>") float z,
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.vec4.w>") float w) {
        return set(name, ShaderUniform.vec4(x, y, z, w));
    }

    /**
     * Stores a color as a vec4 uniform.
     */
    @WikiMethod(
            title = "<key:ui.post.effect.uniforms.method.color.title>",
            summary = "<key:ui.post.effect.uniforms.method.color.summary>"
    )
    @WikiReturn("<key:ui.post.effect.uniforms.method.color.return>")
    public UiPostEffectUniforms color(
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.color.name>") String name,
            @WikiParameter(description = "<key:ui.post.effect.uniforms.method.color.color>") ColorView color) {
        if (color == null) {
            return vec4(name, 1.0f, 1.0f, 1.0f, 1.0f);
        }
        return vec4(name, color.r(), color.g(), color.b(), color.a());
    }

    /**
     * @return {@code true} if the set is empty
     */
    @WikiMethod(
            title = "<key:ui.post.effect.uniforms.method.is_empty.title>",
            summary = "<key:ui.post.effect.uniforms.method.is_empty.summary>"
    )
    @WikiReturn("<key:ui.post.effect.uniforms.method.is_empty.return>")
    public boolean isEmpty() {
        return values.isEmpty();
    }

    /**
     * Resolves static and dynamic uniforms into a standard {@link ShaderUniforms}.
     */
    @WikiMethod(
            title = "<key:ui.post.effect.uniforms.method.resolve.title>",
            summary = "<key:ui.post.effect.uniforms.method.resolve.summary>"
    )
    @WikiReturn("<key:ui.post.effect.uniforms.method.resolve.return>")
    public ShaderUniforms resolve() {
        ShaderUniforms resolved = ShaderUniforms.create();
        for (Map.Entry<String, UniformValue> entry : values.entrySet()) {
            ShaderUniform uniform = entry.getValue().resolve();
            if (uniform != null) {
                resolved.set(entry.getKey(), uniform);
            }
        }
        return resolved;
    }

    /**
     * @return independent copy of this uniform set
     */
    @WikiMethod(
            title = "<key:ui.post.effect.uniforms.method.copy.title>",
            summary = "<key:ui.post.effect.uniforms.method.copy.summary>"
    )
    @WikiReturn("<key:ui.post.effect.uniforms.method.copy.return>")
    public UiPostEffectUniforms copy() {
        UiPostEffectUniforms copy = new UiPostEffectUniforms();
        for (Map.Entry<String, UniformValue> entry : values.entrySet()) {
            copy.values.put(entry.getKey(), entry.getValue().copy());
        }
        return copy;
    }

    @AiDoc(
            summary = "Internal abstraction representing a static or dynamically evaluated uniform value.",
            purpose = "Encapsulates uniform resolution during shader execution.",
            useWhen = {"Interacting with internal uniform values."},
            related = {"UiPostEffectUniforms"}
    )
    private interface UniformValue {
        ShaderUniform resolve();

        UniformValue copy();
    }

    private record StaticUniformValue(ShaderUniform uniform) implements UniformValue {
        private StaticUniformValue(ShaderUniform uniform) {
            this.uniform = Objects.requireNonNull(uniform, "uniform");
        }

        @Override
        public ShaderUniform resolve() {
            return uniform;
        }

        @Override
        public UniformValue copy() {
            return new StaticUniformValue(uniform.copy());
        }
    }

    private record DynamicUniformValue(Supplier<ShaderUniform> supplier) implements UniformValue {
        private DynamicUniformValue(Supplier<ShaderUniform> supplier) {
            this.supplier = Objects.requireNonNull(supplier, "supplier");
        }

        @Override
        public ShaderUniform resolve() {
            try {
                ShaderUniform value = supplier.get();
                return value == null ? null : value.copy();
            } catch (Throwable t) {
                return null;
            }
        }

        @Override
        public UniformValue copy() {
            return new DynamicUniformValue(supplier);
        }
    }
}

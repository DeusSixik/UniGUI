package dev.sixik.unigui.api.render.shaders;

import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.TextureHandle;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Immutable background shader inputs. Each name denotes either a uniform or a texture sampler.
 * Named parameters retain their source type for export. Raw uniforms retain their GPU type.
 */
public final class ShaderInputs {
    public static final ShaderInputs EMPTY = new ShaderInputs(Map.of(), Map.of());

    private enum Kind { RAW, NUMBER, BOOLEAN, COLOR, VECTOR }
    private record Entry(ShaderUniform value, Kind kind) {
        Object parameter() {
            float[] values = value.floats();
            return switch (kind) {
                case NUMBER -> values[0];
                case BOOLEAN -> values[0] != 0;
                case COLOR -> MutableColor.rgba(values[0], values[1], values[2], values[3]);
                case VECTOR -> values;
                case RAW -> null;
            };
        }
    }

    private final Map<String, Entry> uniforms;
    private final Map<String, TextureHandle> textures;

    private ShaderInputs(Map<String, Entry> uniforms, Map<String, TextureHandle> textures) {
        this.uniforms = Collections.unmodifiableMap(uniforms);
        this.textures = Collections.unmodifiableMap(textures);
    }

    /** Replaces the uniform block. A uniform supersedes any sampler with the same name. */
    public ShaderInputs withUniforms(ShaderUniforms values) {
        var next = new LinkedHashMap<String, Entry>();
        var samplers = new LinkedHashMap<>(textures);
        if (values != null) {
            values.values().forEach((name, value) -> {
                next.put(name, new Entry(value, Kind.RAW));
                samplers.remove(name);
            });
        }
        return next.isEmpty() && samplers.isEmpty() ? EMPTY : new ShaderInputs(next, samplers);
    }

    /** Returns a new snapshot. Null removes a single binding. */
    public ShaderInputs withParameter(String name, Object value) {
        String key = name == null ? "" : name.trim();
        if (key.isEmpty()) return this;
        if (value == null && !uniforms.containsKey(key) && !textures.containsKey(key)) return this;
        var next = new LinkedHashMap<>(uniforms);
        var samplers = new LinkedHashMap<>(textures);
        if (value instanceof TextureHandle texture) {
            next.remove(key);
            samplers.put(key, texture);
        } else {
            samplers.remove(key);
            if (value == null) next.remove(key);
            else next.put(key, entry(key, value));
        }
        return next.isEmpty() && samplers.isEmpty() ? EMPTY : new ShaderInputs(next, samplers);
    }

    private static Entry entry(String name, Object value) {
        if (value instanceof Number number) return new Entry(ShaderUniform.float1(number.floatValue()), Kind.NUMBER);
        if (value instanceof Boolean flag) return new Entry(ShaderUniform.float1(flag ? 1 : 0), Kind.BOOLEAN);
        if (value instanceof ColorView c) return new Entry(ShaderUniform.vec4(c.r(), c.g(), c.b(), c.a()), Kind.COLOR);
        if (value instanceof float[] v && v.length >= 1 && v.length <= 4) {
            return new Entry(switch (v.length) {
                case 1 -> ShaderUniform.float1(v[0]);
                case 2 -> ShaderUniform.vec2(v[0], v[1]);
                case 3 -> ShaderUniform.vec3(v[0], v[1], v[2]);
                default -> ShaderUniform.vec4(v[0], v[1], v[2], v[3]);
            }, Kind.VECTOR);
        }
        throw new IllegalArgumentException("Shader parameter '" + name + "' requires a number, boolean, color, 1-4 floats or texture");
    }

    /** Returns a detached uniform block, or null for sampler-only inputs. */
    public ShaderUniforms uniforms() {
        return uniforms(false);
    }

    /** Returns only the bindings that do not already have a Shader.* attribute. */
    public ShaderUniforms rawUniforms() {
        return uniforms(true);
    }

    private ShaderUniforms uniforms(boolean rawOnly) {
        if (uniforms.isEmpty()) return null;
        var result = ShaderUniforms.create();
        uniforms.forEach((name, entry) -> {
            if (!rawOnly || entry.kind() == Kind.RAW) result.set(name, entry.value());
        });
        return result.isEmpty() ? null : result;
    }

    public Map<String, TextureHandle> textures() {
        return textures;
    }

    public Object parameter(String name) {
        if (name == null) return null;
        String key = name.trim();
        Entry entry = uniforms.get(key);
        return entry == null ? textures.get(key) : entry.parameter();
    }

    /** Returns named inputs for XAML. Raw uniforms have no XAML property. */
    public Map<String, Object> parameters() {
        if (this == EMPTY) return Map.of();
        var result = new LinkedHashMap<String, Object>();
        uniforms.forEach((name, entry) -> {
            if (entry.kind() != Kind.RAW) result.put(name, entry.parameter());
        });
        result.putAll(textures);
        return Collections.unmodifiableMap(result);
    }
}

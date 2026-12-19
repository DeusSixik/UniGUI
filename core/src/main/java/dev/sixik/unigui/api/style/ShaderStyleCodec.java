package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.api.render.shaders.*;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.StringJoiner;

/** StylePack representation of typed uniforms and named shader parameters. */
final class ShaderStyleCodec implements StyleValueCodec<ShaderInputs> {
    private final StyleValueCodec<TextureHandle> textures;

    ShaderStyleCodec(StyleValueCodec<TextureHandle> textures) {
        this.textures = textures;
    }

    @Override
    public ShaderInputs parse(String text) {
        if (text == null || text.isBlank() || "none".equalsIgnoreCase(text.trim())) return ShaderInputs.EMPTY;
        var raw = ShaderUniforms.create();
        var named = new LinkedHashMap<String, Object>();
        var names = new HashSet<String>();
        for (String entry : text.split(",", -1)) {
            String[] parts = entry.trim().split("\\s+", 3);
            if (parts.length != 3) throw new IllegalArgumentException("Expected shader input name, type and value");
            String name = parts[0];
            if (!names.add(name)) throw new IllegalArgumentException("Duplicate shader input " + name);
            String value = parts[2];
            switch (parts[1].toLowerCase(Locale.ROOT)) {
                case "texture" -> named.put(name, textures.parse(value));
                case "number" -> named.put(name, Float.parseFloat(value));
                case "boolean" -> named.put(name, StyleKeyRegistry.parseBoolean(value));
                case "vector" -> named.put(name, floats(value, 1, 4));
                case "color" -> {
                    float[] c = floats(value, 4, 4);
                    named.put(name, MutableColor.rgba(c[0], c[1], c[2], c[3]));
                }
                case "int" -> raw.setInt(name, Integer.parseInt(value));
                case "float" -> raw.setFloat(name, Float.parseFloat(value));
                case "mat4" -> raw.setMat4(name, floats(value, 16, 16));
                case "vec2", "vec3", "vec4" -> {
                    int size = parts[1].charAt(3) - '0';
                    float[] v = floats(value, size, size);
                    if (size == 2) raw.setVec2(name, v[0], v[1]);
                    else if (size == 3) raw.setVec3(name, v[0], v[1], v[2]);
                    else raw.setVec4(name, v[0], v[1], v[2], v[3]);
                }
                default -> throw new IllegalArgumentException("Unknown shader input type " + parts[1]);
            }
        }
        ShaderInputs result = ShaderInputs.EMPTY.withUniforms(raw);
        for (var param : named.entrySet()) result = result.withParameter(param.getKey(), param.getValue());
        return result;
    }

    private static float[] floats(String value, int min, int max) {
        String[] parts = value.split("\\s+");
        if (parts.length < min || parts.length > max)
            throw new IllegalArgumentException("Invalid shader input length " + parts.length);
        float[] result = new float[parts.length];
        for (int i = 0; i < parts.length; i++) result[i] = Float.parseFloat(parts[i]);
        return result;
    }

    @Override
    public String format(ShaderInputs inputs) {
        if (inputs == null) return "";
        StringJoiner result = new StringJoiner(", ").setEmptyValue("none");
        ShaderUniforms raw = inputs.uniforms();
        if (raw != null) raw.values().forEach((name, uniform) -> {
            Object parameter = inputs.parameter(name);
            String type;
            if (parameter instanceof Boolean) type = "boolean";
            else if (parameter instanceof ColorView) type = "color";
            else if (parameter instanceof float[]) type = "vector";
            else if (parameter instanceof Number) type = "number";
            else type = uniform.type().name().toLowerCase(Locale.ROOT);
            StringBuilder entry = new StringBuilder(checkName(name)).append(' ').append(type);
            if (parameter instanceof Boolean) entry.append(' ').append(parameter);
            else if (uniform.type() == ShaderUniform.Type.INT) entry.append(' ').append(uniform.integer());
            else for (float v : uniform.floats()) entry.append(' ').append(v);
            result.add(entry);
        });
        inputs.textures().forEach((name, texture) ->
                result.add(checkName(name) + " texture " + textures.format(texture)));
        return result.toString();
    }

    private static String checkName(String name) {
        if (name.contains(",") || name.chars().anyMatch(Character::isWhitespace))
            throw new IllegalArgumentException("Invalid shader input name " + name);
        return name;
    }

    static ShaderDrawOptions options(String value) {
        String[] parts = value.trim().split("\\s+");
        if (parts.length != 3) throw new IllegalArgumentException("Expected builtinUniforms, blend and vertex offset");
        return ShaderDrawOptions.defaults().builtinUniforms(StyleKeyRegistry.parseBoolean(parts[0]))
                .blend(StyleKeyRegistry.parseBoolean(parts[1]))
                .squareVertexOffset(Float.parseFloat(parts[2]));
    }
}

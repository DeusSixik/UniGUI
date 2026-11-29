package dev.sixik.unigui.api.render.shaders;

import dev.sixik.unigui.api.docs.AiDoc;

import java.util.Objects;

/**
 * Shader source code resolved for a {@link ShaderHandle}.
 *
 * <p>The fragment source is required, while the vertex source is optional. If the vertex source is omitted,
 * the backend can use its standard UI quad vertex shader.</p>
 */
@AiDoc(
        summary = "Resolved GLSL source code container for a ShaderHandle, bundling optional vertex and mandatory fragment shaders.",
        purpose = "Supplies normalized GLSL source text and unique integer IDs to backend shader compilers.",
        useWhen = {
                "Return from `ShaderProvider#load(ShaderHandle)` with loaded GLSL source text.",
                "Construct via `ShaderSource.fragment(id, fragCode)` or `ShaderSource.source(id, vertCode, fragCode)`."
        },
        criticalRules = {
                "Fragment shader source must not be blank.",
                "If vertex shader source is null, backends supply their standard 2D UI vertex shader."
        },
        related = {"ShaderHandle", "ShaderProvider", "ShaderProviders"})
public final class ShaderSource {
    private final String id;
    private final String vertexSource;
    private final String fragmentSource;
    private final int intId;

    private ShaderSource(String id, String vertexSource, String fragmentSource) {
        this.id = normalizeId(id);
        this.vertexSource = emptyToNull(vertexSource);
        this.fragmentSource = Objects.requireNonNull(fragmentSource, "fragmentSource");
        if (this.fragmentSource.isBlank()) {
            throw new IllegalArgumentException("Fragment shader source must not be blank");
        }
        this.intId = calculateIntId(this.id, this.vertexSource, this.fragmentSource);
    }

    /**
     * Creates a source with only a fragment shader.
     *
     * @param id             shader id
     * @param fragmentSource GLSL fragment shader code
     * @return new source
     */
    public static ShaderSource fragment(String id, String fragmentSource) {
        return new ShaderSource(id, null, fragmentSource);
    }

    /**
     * Creates a source with both vertex and fragment shaders.
     *
     * @param id             shader id
     * @param vertexSource   GLSL vertex source or {@code null}
     * @param fragmentSource GLSL fragment shader code
     * @return new source
     */
    public static ShaderSource source(String id, String vertexSource, String fragmentSource) {
        return new ShaderSource(id, vertexSource, fragmentSource);
    }

    private static String normalizeId(String id) {
        String normalized = id == null ? "" : id.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Shader source id must not be empty");
        }
        return normalized;
    }

    private static String emptyToNull(String value) {
        if (value == null || value.isBlank()) return null;
        return value;
    }

    private static int calculateIntId(String id, String vertexSource, String fragmentSource) {
        int hash = 0x811C9DC5;
        hash = hashString(hash, id);
        hash = hashString(hash, vertexSource);
        hash = hashString(hash, fragmentSource);
        hash ^= hash >>> 16;
        hash *= 0x85EBCA6B;
        hash ^= hash >>> 13;
        hash *= 0xC2B2AE35;
        hash ^= hash >>> 16;
        return hash == 0 ? 1 : hash;
    }

    private static int hashString(int hash, String value) {
        if (value == null) {
            return hash * 16777619 ^ 0xFF;
        }
        hash = hash * 16777619 ^ value.length();
        for (int i = 0; i < value.length(); i++) {
            hash = hash * 16777619 ^ value.charAt(i);
        }
        return hash;
    }

    /**
     * @return shader source identifier
     */
    public String id() {
        return id;
    }

    /**
     * @return GLSL vertex source or {@code null}
     */
    public String vertexSource() {
        return vertexSource;
    }

    /**
     * @return GLSL fragment shader code
     */
    public String fragmentSource() {
        return fragmentSource;
    }

    /**
     * Returns a compact key for the shader source code.
     *
     * <p>The key is computed once when the source is created and covers its id,
     * vertex source, and fragment source. This allows backends to use a
     * primitive cache without string concatenation during rendering.</p>
     *
     * @return stable 32-bit source code key
     */
    public int intId() {
        return intId;
    }

    /**
     * @return {@code true} if the source includes an explicit vertex shader
     */
    public boolean hasVertexSource() {
        return vertexSource != null && !vertexSource.isBlank();
    }

    /**
     * @return independent copy of the source
     */
    public ShaderSource copy() {
        return new ShaderSource(id, vertexSource, fragmentSource);
    }
}

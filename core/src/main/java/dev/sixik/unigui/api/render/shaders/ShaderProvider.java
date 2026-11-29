package dev.sixik.unigui.api.render.shaders;

import dev.sixik.unigui.api.docs.AiDoc;

import java.util.Optional;

/**
 * Resolves shader source code for backend-specific or application-specific shader ids.
 *
 * <p>A provider can be registered manually via {@link ShaderProviders#register(ShaderProvider)}
 * or discovered through Java {@link java.util.ServiceLoader} by adding
 * {@code META-INF/services/dev.sixik.unigui.api.render.shaders.ShaderProvider}.</p>
 */
@AiDoc(
        summary = "SPI interface resolving shader source code (vertex/fragment GLSL) for named shader handles.",
        purpose = "Decouples shader resource loading from graphics drivers, allowing mods or plugins to supply custom GLSL sources.",
        useWhen = {
                "Implement a custom shader loader to supply shaders from JAR resources, assets folders, or remote endpoints.",
                "Register via Java ServiceLoader (`META-INF/services`) or `ShaderProviders#register(ShaderProvider)`."
        },
        criticalRules = {
                "Prefer overriding `loadOrNull(ShaderHandle)` in high-frequency rendering paths to avoid `Optional` allocation.",
                "Return null or Optional.empty() if this provider does not recognize the requested shader ID."
        },
        related = {"ShaderProviders", "ShaderHandle", "ShaderSource"})
public interface ShaderProvider {
    /**
     * Loads the source for a shader handle.
     *
     * @param handle shader handle
     * @return source or {@link Optional#empty()} if the provider does not recognize this shader
     */
    Optional<ShaderSource> load(ShaderHandle handle);

    /**
     * Loads the source without allocating an intermediate {@link Optional}.
     *
     * <p>Intended for backends operating on the hot render path. Implementations
     * that only support the legacy {@link #load(ShaderHandle)} method
     * get a compatible fallback converting {@code Optional} to {@code null}.</p>
     *
     * @param handle shader handle
     * @return source or {@code null} if the provider does not recognize this shader
     */
    default ShaderSource loadOrNull(ShaderHandle handle) {
        Optional<ShaderSource> source = load(handle);
        return source == null ? null : source.orElse(null);
    }
}

package dev.sixik.unigui.api.render.shaders;

import dev.sixik.unigui.api.docs.AiDoc;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Optional;

/**
 * Loads shader files from the Java classpath.
 *
 * <p>The provider searches for fragment/vertex sources using candidates from {@link ShaderResourcePaths}.
 * It serves as a default fallback for mods and applications that place shader resources alongside Java assets.</p>
 */
@AiDoc(
        summary = "Standard ShaderProvider resolving shader source files from the Java application classpath.",
        purpose = "Serves as the default fallback provider searching JAR asset directories for vertex (.vsh) and fragment (.fsh) shaders.",
        useWhen = {
                "Load shaders packaged directly into mod JAR files in assets directories.",
                "Instantiate with a custom ClassLoader to isolate resource lookups."
        },
        criticalRules = {
                "Resolves candidate paths following standard resource conventions (e.g. `assets/<namespace>/shaders/core/<name>.fsh`)."
        },
        related = {"ShaderProvider", "ShaderProviders", "ShaderHandle"})
public final class ClasspathShaderProvider implements ShaderProvider {
    private final ClassLoader classLoader;

    /**
     * Creates a provider using the current thread's context class loader.
     */
    public ClasspathShaderProvider() {
        this(defaultClassLoader());
    }

    /**
     * Creates a provider with an explicit class loader.
     *
     * @param classLoader loader used to resolve resources
     */
    public ClasspathShaderProvider(ClassLoader classLoader) {
        this.classLoader = Objects.requireNonNull(classLoader, "classLoader");
    }

    private static String stripLeadingSlash(String path) {
        String normalized = path == null ? "" : path;
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        return normalized;
    }

    private static ClassLoader defaultClassLoader() {
        ClassLoader context = Thread.currentThread().getContextClassLoader();
        return context == null ? ClasspathShaderProvider.class.getClassLoader() : context;
    }

    /**
     * Attempts to load source for a shader handle from the classpath.
     *
     * @param handle shader handle
     * @return shader source or empty
     */
    @Override
    public Optional<ShaderSource> load(ShaderHandle handle) {
        return Optional.ofNullable(loadOrNull(handle));
    }

    @Override
    public ShaderSource loadOrNull(ShaderHandle handle) {
        if (handle == null || handle.hasEmbeddedFragmentSource()) return null;

        String fragment = readFirst(ShaderResourcePaths.classpathFragmentCandidates(handle.id()));
        if (fragment == null || fragment.isBlank()) return null;

        String vertex = readFirst(ShaderResourcePaths.classpathVertexCandidates(handle.id()));
        return ShaderSource.source(handle.id(), vertex, fragment);
    }

    private String readFirst(Iterable<String> paths) {
        for (String path : paths) {
            String source = read(path);
            if (source != null) return source;
        }
        return null;
    }

    private String read(String path) {
        try (InputStream stream = classLoader.getResourceAsStream(stripLeadingSlash(path))) {
            if (stream == null) return null;
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
            return null;
        }
    }
}

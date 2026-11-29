package dev.sixik.unigui.api.render.shaders;

import dev.sixik.unigui.api.docs.AiDoc;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Shared path normalization for shader resource handles.
 *
 * <p>Builds candidate paths for classpath and namespaced resource lookup. Accepts both simple ids
 * and {@code namespace:path}, adds standard {@code shaders/} and extension variants, and removes
 * duplicates while preserving order.</p>
 */
@AiDoc(
        summary = "Resource path normalizer and candidate generator for resolving shader assets across classpath and mod namespaces.",
        purpose = "Generates standard asset candidate paths (e.g. .fsh, .vsh, .json) for namespaced and vanilla shader identifiers.",
        useWhen = {
                "Generate candidate paths when implementing custom ShaderProvider loaders.",
                "Parse namespaced shader identifiers via `ShaderResourcePaths.parse(id)`."
        },
        criticalRules = {
                "Preserves order and eliminates duplicates when building candidate lookup lists."
        },
        related = {"ClasspathShaderProvider", "ShaderProvider", "ShaderHandle"})
public final class ShaderResourcePaths {
    private ShaderResourcePaths() {
    }

    /**
     * Parses a shader id into a namespace/path pair.
     *
     * @param id shader id
     * @return parsed resource id
     */
    public static ResourceId parse(String id) {
        String normalized = normalize(id);
        int separator = normalized.indexOf(':');
        if (separator > 0) {
            String namespace = normalized.substring(0, separator).trim();
            String path = normalized.substring(separator + 1).trim();
            if (!namespace.isEmpty() && !path.isEmpty()) {
                return new ResourceId(namespace, normalizePath(path));
            }
        }
        return new ResourceId(null, normalizePath(normalized));
    }

    /**
     * @return classpath candidates for fragment shader source
     */
    public static List<String> classpathFragmentCandidates(String id) {
        return classpathCandidates(id, "fsh");
    }

    /**
     * @return classpath candidates for vertex shader source
     */
    public static List<String> classpathVertexCandidates(String id) {
        return classpathCandidates(id, "vsh");
    }

    /**
     * Builds classpath candidates for a shader resource.
     *
     * @param id        shader id
     * @param extension extension without leading dot
     * @return candidates in lookup order
     */
    public static List<String> classpathCandidates(String id, String extension) {
        ResourceId parsed = parse(id);
        String ext = normalizeExtension(extension);
        String path = parsed.path();
        Set<String> candidates = new LinkedHashSet<>();

        if (parsed.hasNamespace()) {
            addNamespacedClasspath(candidates, parsed.namespace(), path, ext);
        } else {
            addUnqualifiedClasspath(candidates, path, ext);
        }

        return new ObjectArrayList<>(candidates);
    }

    /**
     * @return namespaced candidates for fragment shader source
     */
    public static List<NamespacedPath> namespacedFragmentCandidates(String id) {
        return namespacedCandidates(id, "fsh");
    }

    /**
     * @return namespaced candidates for vertex shader source
     */
    public static List<NamespacedPath> namespacedVertexCandidates(String id) {
        return namespacedCandidates(id, "vsh");
    }

    /**
     * Builds namespaced resource candidates.
     *
     * @param id        shader id with namespace
     * @param extension extension without leading dot
     * @return candidates in lookup order
     */
    public static List<NamespacedPath> namespacedCandidates(String id, String extension) {
        ResourceId parsed = parse(id);
        if (!parsed.hasNamespace()) return List.of();

        String ext = normalizeExtension(extension);
        String namespace = parsed.namespace();
        String path = parsed.path();
        Set<NamespacedPath> candidates = new LinkedHashSet<>();
        if (path.startsWith("shaders/")) {
            candidates.add(new NamespacedPath(namespace, withExtension(path, ext)));
        } else {
            candidates.add(new NamespacedPath(namespace, "shaders/" + withExtension(path, ext)));
            candidates.add(new NamespacedPath(namespace, withExtension(path, ext)));
        }
        return new ObjectArrayList<>(candidates);
    }

    private static void addNamespacedClasspath(Set<String> candidates, String namespace, String path, String ext) {
        if (path.startsWith("assets/")) {
            candidates.add(withExtension(path, ext));
            return;
        }

        if (path.startsWith("shaders/")) {
            candidates.add("assets/" + namespace + "/" + withExtension(path, ext));
        } else {
            candidates.add("assets/" + namespace + "/shaders/" + withExtension(path, ext));
            candidates.add("assets/" + namespace + "/" + withExtension(path, ext));
        }
    }

    private static void addUnqualifiedClasspath(Set<String> candidates, String path, String ext) {
        if (path.startsWith("assets/")) {
            candidates.add(withExtension(path, ext));
            return;
        }

        if (path.startsWith("shaders/")) {
            candidates.add(withExtension(path, ext));
            candidates.add("assets/" + withExtension(path, ext));
        } else {
            candidates.add("shaders/" + withExtension(path, ext));
            candidates.add(withExtension(path, ext));
            candidates.add("assets/shaders/" + withExtension(path, ext));
        }
    }

    private static String withExtension(String path, String extension) {
        String normalized = normalizePath(path);
        String suffix = "." + extension;
        return normalized.endsWith(suffix) ? normalized : normalized + suffix;
    }

    private static String normalize(String id) {
        String normalized = id == null ? "" : id.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Shader resource id must not be empty");
        }
        return normalized.replace('\\', '/');
    }

    private static String normalizePath(String path) {
        String normalized = path == null ? "" : path.trim().replace('\\', '/');
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Shader resource path must not be empty");
        }
        return normalized;
    }

    private static String normalizeExtension(String extension) {
        String normalized = extension == null ? "" : extension.trim();
        while (normalized.startsWith(".")) {
            normalized = normalized.substring(1);
        }
        return normalized.isEmpty() ? "fsh" : normalized;
    }

    /**
     * Parsed resource id.
     *
     * @param namespace namespace or {@code null}
     * @param path      normalized path
     */
    public record ResourceId(String namespace, String path) {
        /**
         * @return {@code true} if the id contains a namespace
         */
        public boolean hasNamespace() {
            return namespace != null && !namespace.isBlank();
        }
    }

    /**
     * Namespaced path for backend resource lookup.
     *
     * @param namespace resource namespace
     * @param path      path within namespace
     */
    public record NamespacedPath(String namespace, String path) {
    }
}
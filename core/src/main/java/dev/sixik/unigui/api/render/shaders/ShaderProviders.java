package dev.sixik.unigui.api.render.shaders;

import dev.sixik.unigui.api.docs.AiDoc;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Global registry of shader providers used by render backends.
 *
 * <p>Resolution order: embedded source in {@link ShaderHandle}, preferred providers from the call,
 * manually registered providers, ServiceLoader providers, and classpath fallback. Exceptions from
 * individual providers are intentionally suppressed so one broken provider does not break the entire UI.</p>
 */
@AiDoc(
        summary = "Global registry and resolution dispatcher for ShaderProvider implementations.",
        purpose = "Coordinates shader lookup across embedded sources, registered mod providers, ServiceLoader discoveries, and classpath assets.",
        useWhen = {
                "Register custom shader providers at runtime with `ShaderProviders.register(provider)`.",
                "Resolve shader source for a ShaderHandle via `ShaderProviders.resolve(handle)`."
        },
        criticalRules = {
                "Resolution order: 1) Embedded source in ShaderHandle, 2) Preferred providers, 3) Manually registered providers, 4) ServiceLoader, 5) Classpath fallback.",
                "Exceptions thrown by individual providers are suppressed to prevent crashing the entire UI."
        },
        related = {"ShaderProvider", "ShaderHandle", "ShaderSource"})
public final class ShaderProviders {
    private static final CopyOnWriteArrayList<ShaderProvider> REGISTERED = new CopyOnWriteArrayList<>();
    private static final CopyOnWriteArrayList<ShaderProvider> SERVICES = new CopyOnWriteArrayList<>();
    private static final ShaderProvider CLASSPATH = new ClasspathShaderProvider();
    private static volatile boolean servicesLoaded;

    private ShaderProviders() {
    }

    /**
     * Manually registers a provider.
     *
     * @param provider shader source supplier
     * @return closeable that removes the provider from the registry
     */
    public static AutoCloseable register(ShaderProvider provider) {
        ShaderProvider normalized = Objects.requireNonNull(provider, "provider");
        REGISTERED.addIfAbsent(normalized);
        return () -> unregister(normalized);
    }

    /**
     * Unregisters a manually registered provider.
     *
     * @param provider provider to remove
     * @return {@code true} if the provider was registered
     */
    public static boolean unregister(ShaderProvider provider) {
        return provider != null && REGISTERED.remove(provider);
    }

    /**
     * @return snapshot of manually registered providers
     */
    public static List<ShaderProvider> registeredProviders() {
        return List.copyOf(REGISTERED);
    }

    /**
     * Resolves shader source with an optional list of preferred providers.
     *
     * @param handle             shader handle
     * @param preferredProviders highest-priority providers
     * @return shader source or empty
     */
    public static Optional<ShaderSource> resolve(ShaderHandle handle, ShaderProvider... preferredProviders) {
        return Optional.ofNullable(resolveOrNull(handle, preferredProviders));
    }

    /**
     * Resolves shader source without allocating an {@link Optional}.
     *
     * <p>Intended for backends and other hot render paths.
     * Returns {@code null} if no source is found.</p>
     *
     * @param handle             shader handle
     * @param preferredProviders highest-priority providers
     * @return shader source or {@code null}
     */
    public static ShaderSource resolveOrNull(ShaderHandle handle, ShaderProvider... preferredProviders) {
        return resolveOrNullInternal(handle, null, preferredProviders);
    }

    /**
     * Resolves shader source via a single preferred provider without allocating a varargs array.
     *
     * @param handle            shader handle
     * @param preferredProvider highest-priority provider
     * @return shader source or {@code null}
     */
    public static ShaderSource resolveOrNull(ShaderHandle handle, ShaderProvider preferredProvider) {
        return resolveOrNullInternal(handle, preferredProvider, null);
    }

    /**
     * Resolves shader source through the standard provider chain without {@link Optional}.
     *
     * @param handle shader handle
     * @return shader source or {@code null}
     */
    public static ShaderSource resolveOrNull(ShaderHandle handle) {
        return resolveOrNullInternal(handle, null, null);
    }

    /**
     * Resolves shader source through the standard provider chain.
     *
     * @param handle shader handle
     * @return shader source or empty
     */
    public static Optional<ShaderSource> resolve(ShaderHandle handle) {
        return Optional.ofNullable(resolveOrNull(handle));
    }

    /**
     * Returns a full snapshot of the provider chain after ServiceLoader discovery.
     *
     * @return providers in resolution order
     */
    public static List<ShaderProvider> allProvidersSnapshot() {
        ensureServicesLoaded();
        List<ShaderProvider> providers = new ObjectArrayList<>(REGISTERED.size() + SERVICES.size() + 1);
        providers.addAll(REGISTERED);
        providers.addAll(SERVICES);
        providers.add(CLASSPATH);
        return List.copyOf(providers);
    }

    /**
     * Reloads providers from ServiceLoader.
     */
    public static void reloadServices() {
        SERVICES.clear();
        servicesLoaded = false;
        ensureServicesLoaded();
    }

    private static ShaderSource resolveOrNullInternal(ShaderHandle handle,
                                                      ShaderProvider preferredProvider,
                                                      ShaderProvider[] preferredProviders) {
        if (handle == null) return null;

        if (handle.hasEmbeddedFragmentSource()) {
            return ShaderSource.source(handle.id(), handle.vertexSource(), handle.fragmentSource());
        }

        if (preferredProvider != null) {
            ShaderSource resolved = loadOrNull(preferredProvider, handle);
            if (resolved != null) return resolved;
        }
        if (preferredProviders != null) {
            for (ShaderProvider provider : preferredProviders) {
                ShaderSource resolved = loadOrNull(provider, handle);
                if (resolved != null) return resolved;
            }
        }

        ensureServicesLoaded();

        for (ShaderProvider provider : REGISTERED) {
            ShaderSource resolved = loadOrNull(provider, handle);
            if (resolved != null) return resolved;
        }
        for (ShaderProvider provider : SERVICES) {
            ShaderSource resolved = loadOrNull(provider, handle);
            if (resolved != null) return resolved;
        }

        return loadOrNull(CLASSPATH, handle);
    }

    private static ShaderSource loadOrNull(ShaderProvider provider, ShaderHandle handle) {
        if (provider == null) return null;
        try {
            return provider.loadOrNull(handle);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void ensureServicesLoaded() {
        if (servicesLoaded) return;
        synchronized (ShaderProviders.class) {
            if (servicesLoaded) return;
            loadServices(Thread.currentThread().getContextClassLoader());
            loadServices(ShaderProvider.class.getClassLoader());
            servicesLoaded = true;
        }
    }

    private static void loadServices(ClassLoader classLoader) {
        if (classLoader == null) return;
        try {
            for (ShaderProvider provider : ServiceLoader.load(ShaderProvider.class, classLoader)) {
                SERVICES.addIfAbsent(provider);
            }
        } catch (Throwable ignored) {
            // ServiceLoader discovery runs best-effort; manual registration and classpath fallback remain available.
        }
    }
}

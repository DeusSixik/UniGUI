package dev.sixik.unigui.impl.render.shaders;

import dev.sixik.unigui.api.render.shaders.ShaderHandle;
import dev.sixik.unigui.api.render.shaders.ShaderSource;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.LongSupplier;

/**
 * Недолго помнит найденные исходники шейдеров. Провайдеры читают {@code .fsh} из ресурсов игры, и без кэша это
 * происходило бы на каждой отрисовке каждого шейдера. Срок короткий, чтобы правка шейдера (в редакторе или в паке)
 * появлялась без перезагрузки ресурсов.
 *
 * <p>Шейдер, исходник которого записан в самом handle, не кэшируется: его не нужно читать. Не потокобезопасен.</p>
 */
public final class ShaderSourceCache {
    /**
     * Сколько помнить исходник: полсекунды.
     */
    public static final long LIFETIME_NANOS = 500_000_000L;
    private final Map<String, Entry> entries = new HashMap<>();
    private final LongSupplier clock;
    /**
     * Кэш по часам {@link System#nanoTime()}.
     */
    public ShaderSourceCache() {
        this(System::nanoTime);
    }

    /**
     * @param clock часы в наносекундах
     */
    public ShaderSourceCache(LongSupplier clock) {
        this.clock = clock;
    }

    /**
     * @param handle  шейдер
     * @param resolve поиск исходника, когда запомненного нет или он устарел
     * @return исходник или {@code null}; отсутствие исходника тоже запоминается
     */
    public ShaderSource resolve(ShaderHandle handle, Function<ShaderHandle, ShaderSource> resolve) {
        if (handle.hasEmbeddedFragmentSource()) return resolve.apply(handle);
        long now = clock.getAsLong();
        Entry entry = entries.get(handle.id());
        if (entry != null && now - entry.time() < LIFETIME_NANOS) return entry.source();
        ShaderSource source = resolve.apply(handle);
        entries.put(handle.id(), new Entry(source, now));
        return source;
    }

    /**
     * Забывает все исходники, например при перезагрузке ресурсов.
     */
    public void clear() {
        entries.clear();
    }

    private record Entry(ShaderSource source, long time) {
    }
}

package dev.sixik.unigui.widgets.rendering;

import dev.sixik.unigui.api.render.TextureFilter;
import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.api.render.TextureOptions;

import java.util.Objects;

/**
 * Offscreen target texture with a sampling filter override.
 *
 * <p>The backend binds {@link #nativeHandle()} and reads sampling options from {@link #options()}.
 * The wrapper forwards the other properties to the target texture.</p>
 */
record SampledTexture(TextureHandle source, TextureOptions options) implements TextureHandle {
    SampledTexture(TextureHandle source, TextureFilter options) {
        this(Objects.requireNonNull(source, "source"), samplingOptions(source, options));
    }

    private static TextureOptions samplingOptions(TextureHandle source, TextureFilter filter) {
        TextureOptions base = source.options() == null ? TextureOptions.defaults() : source.options();
        return base.sampling(filter);
    }

    /**
     * Reads the original texture.
     *
     * @return the target's source texture.
     */
    @Override
    public TextureHandle source() {
        return source;
    }

    @Override
    public String id() {
        return source.id();
    }

    @Override
    public int width() {
        return source.width();
    }

    @Override
    public int height() {
        return source.height();
    }

    @Override
    public Object nativeHandle() {
        return source.nativeHandle();
    }
}

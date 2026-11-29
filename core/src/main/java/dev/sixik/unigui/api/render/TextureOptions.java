package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.docs.*;

/**
 * Immutable texture sampling and wrapping parameters.
 *
 * <p>Options do not own a GPU resource. They describe only how the backend should sample the texture:
 * min/mag filtering, wrap mode, mipmaps, and premultiplied alpha. Modifier methods return a new
 * instance or the current instance if the value did not change.</p>
 */
@AiDoc(
        summary = "Immutable texture sampling configuration defining min/mag filtering, UV wrapping, mipmaps, and premultiplied alpha.",
        purpose = "Governs GPU texture sampler state, ensuring reproducible visual quality across pixel-art and smooth scaling without owning GPU handles.",
        useWhen = {
                "Define custom texture sampling for `TextureHandle` via `TextureOptions`.",
                "Enable UV tiling patterns using `wrap(TextureWrap.REPEAT)`.",
                "Enable smooth scaling and antialiasing using `sampling(TextureFilter.LINEAR)` and `mipmaps(true)`.",
                "Eliminate dark edge fringing using `premultipliedAlpha(true)`."
        },
        criticalRules = {
                "TextureOptions is strictly immutable; modifier methods return new instances or `this` if values match.",
                "`packed()` provides a 10-bit integer key suitable for O(1) state caching in render backends without heap allocations.",
                "UniGUI defaults use `NEAREST` filtering and `CLAMP_TO_EDGE` wrapping to preserve crisp Minecraft pixel-art aesthetics."
        },
        related = {"TextureHandle", "TextureFilter", "TextureWrap", "DrawScope"},
        examples = {
                @AiDoc.Example(
                        title = "Create repeating tiled texture options",
                        order = 10,
                        code = """
                                TextureOptions options = TextureOptions.defaults()
                                        .wrap(TextureWrap.REPEAT);
                                """),
                @AiDoc.Example(
                        title = "Create smooth linear options with mipmaps",
                        order = 20,
                        code = """
                                TextureOptions options = TextureOptions.linear()
                                        .mipmaps(true)
                                        .premultipliedAlpha(true);
                                """)
        })
@WikiPage(
        title = "<key:texture.options.title>",
        slug = "texture-options",
        category = "<key:texture.options.category>",
        summary = "<key:texture.options.summary>",
        order = 40)
@WikiSection(
        title = "<key:texture.options.section.overview.title>",
        markdown = "<key:texture.options.section.overview.body>",
        order = 10)
@WikiSection(
        title = "<key:texture.options.section.filtering.title>",
        markdown = "<key:texture.options.section.filtering.body>",
        order = 20)
@WikiSection(
        title = "<key:texture.options.section.wrapping.title>",
        markdown = "<key:texture.options.section.wrapping.body>",
        order = 30)
@WikiSection(
        title = "<key:texture.options.section.alpha.title>",
        markdown = "<key:texture.options.section.alpha.body>",
        order = 40)
@WikiSection(
        title = "<key:texture.options.section.packed.title>",
        markdown = "<key:texture.options.section.packed.body>",
        order = 50)
@WikiExample(
        title = "<key:texture.options.example.tiled.title>",
        code = "<key:texture.options.example.tiled.code>",
        order = 10)
@WikiExample(
        title = "<key:texture.options.example.smooth.title>",
        code = "<key:texture.options.example.smooth.code>",
        order = 20)
public final class TextureOptions {
    private static final TextureOptions DEFAULTS = new TextureOptions(
            TextureFilter.NEAREST,
            TextureFilter.NEAREST,
            TextureWrap.CLAMP_TO_EDGE,
            TextureWrap.CLAMP_TO_EDGE,
            false,
            false);
    private static final TextureOptions LINEAR = DEFAULTS.sampling(TextureFilter.LINEAR);

    private final TextureFilter minFilter;
    private final TextureFilter magFilter;
    private final TextureWrap wrapS;
    private final TextureWrap wrapT;
    private final boolean mipmaps;
    private final boolean premultipliedAlpha;
    private final int packed;

    private TextureOptions(TextureFilter minFilter,
                           TextureFilter magFilter,
                           TextureWrap wrapS,
                           TextureWrap wrapT,
                           boolean mipmaps,
                           boolean premultipliedAlpha) {
        this.minFilter = minFilter == null ? TextureFilter.NEAREST : minFilter;
        this.magFilter = magFilter == null ? TextureFilter.NEAREST : magFilter;
        this.wrapS = wrapS == null ? TextureWrap.CLAMP_TO_EDGE : wrapS;
        this.wrapT = wrapT == null ? TextureWrap.CLAMP_TO_EDGE : wrapT;
        this.mipmaps = mipmaps;
        this.premultipliedAlpha = premultipliedAlpha;
        this.packed = pack(this.minFilter, this.magFilter, this.wrapS, this.wrapT,
                this.mipmaps, this.premultipliedAlpha);
    }

    /**
     * @return default UniGUI options: nearest filtering and clamp-to-edge
     */
    @WikiMethod(
            title = "<key:texture.options.method.defaults.title>",
            summary = "<key:texture.options.method.defaults.summary>",
            section = "<key:texture.options.api.section.presets>",
            sectionOrder = 10,
            order = 10)
    @WikiReturn("<key:texture.options.method.defaults.return>")
    public static TextureOptions defaults() {
        return DEFAULTS;
    }

    /**
     * @return options for pixel-perfect nearest sampling
     */
    @WikiMethod(
            title = "<key:texture.options.method.nearest.title>",
            summary = "<key:texture.options.method.nearest.summary>",
            section = "<key:texture.options.api.section.presets>",
            sectionOrder = 10,
            order = 20)
    @WikiReturn("<key:texture.options.method.nearest.return>")
    public static TextureOptions nearest() {
        return DEFAULTS;
    }

    /**
     * @return options for smooth linear sampling
     */
    @WikiMethod(
            title = "<key:texture.options.method.linear.title>",
            summary = "<key:texture.options.method.linear.summary>",
            section = "<key:texture.options.api.section.presets>",
            sectionOrder = 10,
            order = 30)
    @WikiReturn("<key:texture.options.method.linear.return>")
    public static TextureOptions linear() {
        return LINEAR;
    }

    private static TextureFilter magCompatible(TextureFilter filter) {
        return switch (filter) {
            case NEAREST, NEAREST_MIPMAP_NEAREST -> TextureFilter.NEAREST;
            case LINEAR, LINEAR_MIPMAP_LINEAR -> TextureFilter.LINEAR;
        };
    }

    private static int pack(TextureFilter minFilter,
                            TextureFilter magFilter,
                            TextureWrap wrapS,
                            TextureWrap wrapT,
                            boolean mipmaps,
                            boolean premultipliedAlpha) {
        return filterCode(minFilter)
                | (filterCode(magFilter) << 2)
                | (wrapCode(wrapS) << 4)
                | (wrapCode(wrapT) << 6)
                | (mipmaps ? 1 << 8 : 0)
                | (premultipliedAlpha ? 1 << 9 : 0);
    }

    private static int filterCode(TextureFilter filter) {
        return switch (filter) {
            case NEAREST -> 0;
            case LINEAR -> 1;
            case NEAREST_MIPMAP_NEAREST -> 2;
            case LINEAR_MIPMAP_LINEAR -> 3;
        };
    }

    private static int wrapCode(TextureWrap wrap) {
        return switch (wrap) {
            case CLAMP_TO_EDGE -> 0;
            case REPEAT -> 1;
            case MIRRORED_REPEAT -> 2;
        };
    }

    /**
     * @return texture minification filter
     */
    @WikiMethod(
            title = "<key:texture.options.method.min_filter_get.title>",
            summary = "<key:texture.options.method.min_filter_get.summary>",
            section = "<key:texture.options.api.section.properties>",
            sectionOrder = 20,
            order = 10)
    @WikiReturn("<key:texture.options.method.min_filter_get.return>")
    public TextureFilter minFilter() {
        return minFilter;
    }

    /**
     * @return texture magnification filter
     */
    @WikiMethod(
            title = "<key:texture.options.method.mag_filter_get.title>",
            summary = "<key:texture.options.method.mag_filter_get.summary>",
            section = "<key:texture.options.api.section.properties>",
            sectionOrder = 20,
            order = 20)
    @WikiReturn("<key:texture.options.method.mag_filter_get.return>")
    public TextureFilter magFilter() {
        return magFilter;
    }

    /**
     * @return wrap mode along U/S coordinate
     */
    @WikiMethod(
            title = "<key:texture.options.method.wrap_s_get.title>",
            summary = "<key:texture.options.method.wrap_s_get.summary>",
            section = "<key:texture.options.api.section.properties>",
            sectionOrder = 20,
            order = 30)
    @WikiReturn("<key:texture.options.method.wrap_s_get.return>")
    public TextureWrap wrapS() {
        return wrapS;
    }

    /**
     * @return wrap mode along V/T coordinate
     */
    @WikiMethod(
            title = "<key:texture.options.method.wrap_t_get.title>",
            summary = "<key:texture.options.method.wrap_t_get.summary>",
            section = "<key:texture.options.api.section.properties>",
            sectionOrder = 20,
            order = 40)
    @WikiReturn("<key:texture.options.method.wrap_t_get.return>")
    public TextureWrap wrapT() {
        return wrapT;
    }

    /**
     * @return {@code true} if the backend should use mipmaps
     */
    @WikiMethod(
            title = "<key:texture.options.method.mipmaps_get.title>",
            summary = "<key:texture.options.method.mipmaps_get.summary>",
            section = "<key:texture.options.api.section.properties>",
            sectionOrder = 20,
            order = 50)
    @WikiReturn("<key:texture.options.method.mipmaps_get.return>")
    public boolean mipmaps() {
        return mipmaps;
    }

    /**
     * @return {@code true} if texture data already stores premultiplied alpha
     */
    @WikiMethod(
            title = "<key:texture.options.method.premultiplied_alpha_get.title>",
            summary = "<key:texture.options.method.premultiplied_alpha_get.summary>",
            section = "<key:texture.options.api.section.properties>",
            sectionOrder = 20,
            order = 60)
    @WikiReturn("<key:texture.options.method.premultiplied_alpha_get.return>")
    public boolean premultipliedAlpha() {
        return premultipliedAlpha;
    }

    /**
     * Returns a compact key encoding all texture sampling parameters.
     *
     * <p>The key occupies the lowest 10 bits: two bits for each filter/wrap and one bit each
     * for {@code mipmaps} and {@code premultipliedAlpha}. Enum values are encoded explicitly
     * so the key does not depend on enum constant ordinal order.</p>
     *
     * @return stable integer representation of options
     */
    @WikiMethod(
            title = "<key:texture.options.method.packed.title>",
            summary = "<key:texture.options.method.packed.summary>",
            section = "<key:texture.options.api.section.packed>",
            sectionOrder = 40,
            order = 10)
    @WikiReturn("<key:texture.options.method.packed.return>")
    public int packed() {
        return packed;
    }

    /**
     * Returns a copy with a new min filter.
     *
     * @param filter new filter
     * @return current or new options object
     */
    @WikiMethod(
            title = "<key:texture.options.method.min_filter_set.title>",
            summary = "<key:texture.options.method.min_filter_set.summary>",
            section = "<key:texture.options.api.section.modifiers>",
            sectionOrder = 30,
            order = 10)
    @WikiReturn("<key:texture.options.method.min_filter_set.return>")
    public TextureOptions minFilter(@WikiParameter(name = "filter", description = "<key:texture.options.param.filter>") TextureFilter filter) {
        TextureFilter normalized = filter == null ? TextureFilter.NEAREST : filter;
        if (minFilter == normalized) return this;
        return new TextureOptions(normalized, magFilter, wrapS, wrapT, mipmaps, premultipliedAlpha);
    }

    /**
     * Returns a copy with a new mag filter.
     *
     * @param filter new filter
     * @return current or new options object
     */
    @WikiMethod(
            title = "<key:texture.options.method.mag_filter_set.title>",
            summary = "<key:texture.options.method.mag_filter_set.summary>",
            section = "<key:texture.options.api.section.modifiers>",
            sectionOrder = 30,
            order = 20)
    @WikiReturn("<key:texture.options.method.mag_filter_set.return>")
    public TextureOptions magFilter(@WikiParameter(name = "filter", description = "<key:texture.options.param.filter>") TextureFilter filter) {
        TextureFilter normalized = filter == null ? TextureFilter.NEAREST : filter;
        if (magFilter == normalized) return this;
        return new TextureOptions(minFilter, normalized, wrapS, wrapT, mipmaps, premultipliedAlpha);
    }

    /**
     * Sets both min and mag sampling from a single filter value.
     *
     * @param filter base sampling filter
     * @return current or new options object
     */
    @WikiMethod(
            title = "<key:texture.options.method.sampling_set.title>",
            summary = "<key:texture.options.method.sampling_set.summary>",
            section = "<key:texture.options.api.section.modifiers>",
            sectionOrder = 30,
            order = 30)
    @WikiReturn("<key:texture.options.method.sampling_set.return>")
    public TextureOptions sampling(@WikiParameter(name = "filter", description = "<key:texture.options.param.filter>") TextureFilter filter) {
        TextureFilter normalized = filter == null ? TextureFilter.NEAREST : filter;
        TextureFilter normalizedMag = magCompatible(normalized);
        if (minFilter == normalized && magFilter == normalizedMag) return this;
        return new TextureOptions(normalized, normalizedMag, wrapS, wrapT, mipmaps, premultipliedAlpha);
    }

    /**
     * Sets the same wrap mode on both axes.
     *
     * @param wrap texture wrap mode
     * @return current or new options object
     */
    @WikiMethod(
            title = "<key:texture.options.method.wrap_uniform_set.title>",
            summary = "<key:texture.options.method.wrap_uniform_set.summary>",
            section = "<key:texture.options.api.section.modifiers>",
            sectionOrder = 30,
            order = 40)
    @WikiReturn("<key:texture.options.method.wrap_uniform_set.return>")
    public TextureOptions wrap(@WikiParameter(name = "wrap", description = "<key:texture.options.param.wrap>") TextureWrap wrap) {
        return wrap(wrap, wrap);
    }

    /**
     * Sets the wrap mode independently on both axes.
     *
     * @param s wrap mode along U/S coordinate
     * @param t wrap mode along V/T coordinate
     * @return current or new options object
     */
    @WikiMethod(
            title = "<key:texture.options.method.wrap_axes_set.title>",
            summary = "<key:texture.options.method.wrap_axes_set.summary>",
            section = "<key:texture.options.api.section.modifiers>",
            sectionOrder = 30,
            order = 50)
    @WikiReturn("<key:texture.options.method.wrap_axes_set.return>")
    public TextureOptions wrap(@WikiParameter(name = "s", description = "<key:texture.options.param.s>") TextureWrap s, @WikiParameter(name = "t", description = "<key:texture.options.param.t>") TextureWrap t) {
        TextureWrap normalizedS = s == null ? TextureWrap.CLAMP_TO_EDGE : s;
        TextureWrap normalizedT = t == null ? TextureWrap.CLAMP_TO_EDGE : t;
        if (wrapS == normalizedS && wrapT == normalizedT) return this;
        return new TextureOptions(minFilter, magFilter, normalizedS, normalizedT, mipmaps, premultipliedAlpha);
    }

    /**
     * Enables or disables mipmaps.
     *
     * @param mipmaps new value
     * @return current or new options object
     */
    @WikiMethod(
            title = "<key:texture.options.method.mipmaps_set.title>",
            summary = "<key:texture.options.method.mipmaps_set.summary>",
            section = "<key:texture.options.api.section.modifiers>",
            sectionOrder = 30,
            order = 60)
    @WikiReturn("<key:texture.options.method.mipmaps_set.return>")
    public TextureOptions mipmaps(@WikiParameter(name = "mipmaps", description = "<key:texture.options.param.mipmaps>") boolean mipmaps) {
        if (this.mipmaps == mipmaps) return this;
        return new TextureOptions(minFilter, magFilter, wrapS, wrapT, mipmaps, premultipliedAlpha);
    }

    /**
     * Specifies whether texture data stores premultiplied alpha.
     *
     * @param premultipliedAlpha new value
     * @return current or new options object
     */
    @WikiMethod(
            title = "<key:texture.options.method.premultiplied_alpha_set.title>",
            summary = "<key:texture.options.method.premultiplied_alpha_set.summary>",
            section = "<key:texture.options.api.section.modifiers>",
            sectionOrder = 30,
            order = 70)
    @WikiReturn("<key:texture.options.method.premultiplied_alpha_set.return>")
    public TextureOptions premultipliedAlpha(@WikiParameter(name = "premultipliedAlpha", description = "<key:texture.options.param.premultipliedAlpha>") boolean premultipliedAlpha) {
        if (this.premultipliedAlpha == premultipliedAlpha) return this;
        return new TextureOptions(minFilter, magFilter, wrapS, wrapT, mipmaps, premultipliedAlpha);
    }

    /**
     * @return {@code true} if options equal {@link #defaults()}
     */
    @WikiMethod(
            title = "<key:texture.options.method.is_default.title>",
            summary = "<key:texture.options.method.is_default.summary>",
            section = "<key:texture.options.api.section.presets>",
            sectionOrder = 10,
            order = 40)
    @WikiReturn("<key:texture.options.method.is_default.return>")
    public boolean isDefault() {
        return packed == DEFAULTS.packed;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof TextureOptions that)) return false;
        return mipmaps == that.mipmaps
                && premultipliedAlpha == that.premultipliedAlpha
                && minFilter == that.minFilter
                && magFilter == that.magFilter
                && wrapS == that.wrapS
                && wrapT == that.wrapT;
    }

    @Override
    public int hashCode() {
        return packed;
    }

    @Override
    public String toString() {
        return "TextureOptions{" +
                "minFilter=" + minFilter +
                ", magFilter=" + magFilter +
                ", wrapS=" + wrapS +
                ", wrapT=" + wrapT +
                ", mipmaps=" + mipmaps +
                ", premultipliedAlpha=" + premultipliedAlpha +
                '}';
    }
}

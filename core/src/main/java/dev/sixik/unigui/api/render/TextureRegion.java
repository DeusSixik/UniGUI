package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.math.MutableRect;

import java.util.Objects;

/**
 * Immutable rectangular sub-region inside another texture: a texture atlas sprite.
 *
 * <p>A region behaves like a regular {@link TextureHandle}: it can be passed to {@code TextureWidget},
 * {@code ImageView}, {@link NineSlice}, or {@link DrawScope#texture}. Its {@link #width()}/{@link #height()}
 * equal the region size in pixels, so {@link ImageFit} computes aspect ratios from the sprite rather than the atlas.
 * Before reaching the backend, {@link DrawList} replaces the region with the atlas and remaps command UVs.</p>
 *
 * <p>Limitations: {@link TextureWrap#REPEAT} tiles the entire atlas rather than the region, so a region is not
 * suitable for tiling. A region cannot be bound directly as a shader sampler ({@code shaderTexture}), where it is
 * sampled as the full atlas.</p>
 */
@AiDoc(
        summary = "Immutable UV sub-rectangle of a parent texture, used to draw sprites from texture atlases.",
        purpose = "Lets widgets and draw calls address one sprite of an atlas as if it were a standalone texture.",
        useWhen = {
                "Draw a sprite from an atlas via `TextureRegion.ofPixels(atlas, x, y, w, h)`.",
                "Slice a uniform grid sprite sheet by cell index via `TextureRegion.ofCell(sheet, cellW, cellH, index)`.",
                "Pass a region anywhere a TextureHandle is accepted, including NineSlice."
        },
        criticalRules = {
                "UV rectangle is normalized `0..1` relative to the parent; pixel factories convert using the parent size.",
                "`width()`/`height()` report the region size in pixels, `id()` and `nativeHandle()` come from the base texture.",
                "Regions nest: a region of a region or of an AnimatedTexture is composed against the physical texture.",
                "TextureWrap.REPEAT tiles the whole base texture, not the region."
        },
        related = {"TextureHandle", "AnimatedTexture", "NineSlice", "DrawList"},
        examples = {
                @AiDoc.Example(
                        title = "Draw one sprite of an atlas",
                        order = 10,
                        code = """
                                TextureHandle sword = TextureRegion.ofPixels(atlas, 32, 0, 16, 16);
                                scope.texture(sword, x, y, 32.0f, 32.0f, Paint.NONE);
                                """),
                @AiDoc.Example(
                        title = "Pick a sprite from a grid by index",
                        order = 20,
                        code = """
                                TextureHandle icon = TextureRegion.ofCell(sheet, 8, 8, 35);
                                """)
        })
@WikiPage(
        title = "<key:texture.region.title>",
        slug = "texture-region",
        category = "<key:texture.handle.category>",
        summary = "<key:texture.region.summary>",
        order = 52
)
@WikiSection(
        title = "<key:wiki.section.overview.title>",
        markdown = "<key:texture.region.section.overview.body>",
        order = 10
)
@WikiSection(
        title = "<key:texture.region.section.factories.title>",
        markdown = "<key:texture.region.section.factories.body>",
        order = 20
)
@WikiSection(
        title = "<key:texture.region.section.composition.title>",
        markdown = "<key:texture.region.section.composition.body>",
        order = 30
)
@WikiExample(
        title = "<key:texture.region.example.pixels.title>",
        code = """
                TextureHandle sword = TextureRegion.ofPixels(atlas, 32, 0, 16, 16);
                scope.texture(sword, x, y, 32.0f, 32.0f, Paint.NONE);
                """,
        order = 10
)
@WikiExample(
        title = "<key:texture.region.example.cell.title>",
        code = """
                TextureHandle icon = TextureRegion.ofCell(sheet, 8, 8, 35);
                scope.texture(icon, x, y, 16.0f, 16.0f, Paint.NONE);
                """,
        order = 20
)
@WikiLink(
        label = "TextureHandle",
        target = "page:texture-handle",
        description = "<key:texture.handle.summary>"
)
@WikiLink(
        label = "AnimatedTexture",
        target = "page:animated-texture",
        description = "<key:animated.texture.summary>"
)
@WikiLink(
        label = "NineSlice",
        target = "page:nine-slice",
        description = "<key:nine.slice.summary>"
)
public record TextureRegion(TextureHandle parent, float u, float v, float uWidth,
                            float vHeight) implements TextureHandle {
    /**
     * Creates a region in normalized UV coordinates of the parent.
     *
     * @param parent  parent texture or another view
     * @param u       starting U coordinate, {@code 0..1}
     * @param v       starting V coordinate, {@code 0..1}
     * @param uWidth  region width, {@code > 0}
     * @param vHeight region height, {@code > 0}
     * @throws IllegalArgumentException if coordinates are non-finite or the region is empty
     */
    @AiDoc(summary = "Constructs a texture region with normalized UV coordinates relative to parent texture.")
    @WikiMethod(summary = "<key:texture.region.method.ctor>")
    public TextureRegion(
            @WikiParameter(name = "parent", description = "<key:texture.region.param.parent>") TextureHandle parent,
            @WikiParameter(name = "u", description = "<key:texture.region.param.u>") float u,
            @WikiParameter(name = "v", description = "<key:texture.region.param.v>") float v,
            @WikiParameter(name = "uWidth", description = "<key:texture.region.param.uWidth>") float uWidth,
            @WikiParameter(name = "vHeight", description = "<key:texture.region.param.vHeight>") float vHeight
    ) {
        this.parent = Objects.requireNonNull(parent, "parent");
        if (!Float.isFinite(u) || !Float.isFinite(v) || !Float.isFinite(uWidth) || !Float.isFinite(vHeight)) {
            throw new IllegalArgumentException("Region UV must be finite");
        }
        if (uWidth <= 0.0f || vHeight <= 0.0f) {
            throw new IllegalArgumentException("Region size must be positive: " + uWidth + "x" + vHeight);
        }
        this.u = u;
        this.v = v;
        this.uWidth = uWidth;
        this.vHeight = vHeight;
    }

    /**
     * Creates a region in normalized UV coordinates.
     *
     * @param parent  parent texture
     * @param u       starting U
     * @param v       starting V
     * @param uWidth  region width
     * @param vHeight region height
     * @return new region
     */
    @AiDoc(summary = "Factory method creating a texture region from normalized UV coordinates.")
    @WikiMethod(summary = "<key:texture.region.method.ofUv>")
    @WikiReturn("<key:texture.region.return.region>")
    public static TextureRegion ofUv(
            @WikiParameter(name = "parent", description = "<key:texture.region.param.parent>") TextureHandle parent,
            @WikiParameter(name = "u", description = "<key:texture.region.param.u>") float u,
            @WikiParameter(name = "v", description = "<key:texture.region.param.v>") float v,
            @WikiParameter(name = "uWidth", description = "<key:texture.region.param.uWidth>") float uWidth,
            @WikiParameter(name = "vHeight", description = "<key:texture.region.param.vHeight>") float vHeight
    ) {
        return new TextureRegion(parent, u, v, uWidth, vHeight);
    }

    /**
     * Creates a region from pixel coordinates in the parent texture (origin at top-left corner).
     *
     * @param parent parent texture with known dimensions
     * @param x      left edge in pixels
     * @param y      top edge in pixels
     * @param width  width in pixels, {@code > 0}
     * @param height height in pixels, {@code > 0}
     * @return new region
     * @throws IllegalArgumentException if the parent has no dimensions or the region is empty
     */
    @AiDoc(summary = "Factory method creating a texture region from pixel coordinates and dimensions on parent texture.")
    @WikiMethod(summary = "<key:texture.region.method.ofPixels>")
    @WikiReturn("<key:texture.region.return.region>")
    public static TextureRegion ofPixels(
            @WikiParameter(name = "parent", description = "<key:texture.region.param.parent>") TextureHandle parent,
            @WikiParameter(name = "x", description = "<key:texture.region.param.pixelX>") int x,
            @WikiParameter(name = "y", description = "<key:texture.region.param.pixelY>") int y,
            @WikiParameter(name = "width", description = "<key:texture.region.param.pixelWidth>") int width,
            @WikiParameter(name = "height", description = "<key:texture.region.param.pixelHeight>") int height
    ) {
        Objects.requireNonNull(parent, "parent");
        requireSized(parent);
        return new TextureRegion(parent,
                (float) x / parent.width(), (float) y / parent.height(),
                (float) width / parent.width(), (float) height / parent.height());
    }

    /**
     * Creates a region for a uniform grid cell. Cells are numbered left-to-right, top-to-bottom.
     *
     * @param parent     parent texture with known dimensions
     * @param cellWidth  cell width in pixels
     * @param cellHeight cell height in pixels
     * @param index      cell index, {@code 0 ..< columns * rows}
     * @return new region
     * @throws IllegalArgumentException if cell dimensions are non-positive or index is out of bounds
     */
    @AiDoc(summary = "Factory method extracting a single cell from a uniform grid sprite sheet by cell index.")
    @WikiMethod(summary = "<key:texture.region.method.ofCell>")
    @WikiReturn("<key:texture.region.return.region>")
    public static TextureRegion ofCell(
            @WikiParameter(name = "parent", description = "<key:texture.region.param.parent>") TextureHandle parent,
            @WikiParameter(name = "cellWidth", description = "<key:texture.region.param.cellWidth>") int cellWidth,
            @WikiParameter(name = "cellHeight", description = "<key:texture.region.param.cellHeight>") int cellHeight,
            @WikiParameter(name = "index", description = "<key:texture.region.param.cellIndex>") int index
    ) {
        Objects.requireNonNull(parent, "parent");
        requireSized(parent);
        if (cellWidth <= 0 || cellHeight <= 0) {
            throw new IllegalArgumentException("Cell size must be positive: " + cellWidth + "x" + cellHeight);
        }
        int columns = Math.max(1, parent.width() / cellWidth);
        int rows = Math.max(1, parent.height() / cellHeight);
        if (index < 0 || index >= columns * rows) {
            throw new IllegalArgumentException("Cell index " + index + " is outside the " + columns + "x" + rows + " grid");
        }
        return ofPixels(parent, (index % columns) * cellWidth, (index / columns) * cellHeight, cellWidth, cellHeight);
    }

    private static void requireSized(TextureHandle parent) {
        if (parent.width() <= 0 || parent.height() <= 0) {
            throw new IllegalArgumentException("Parent texture has no size: " + parent.id());
        }
    }

    /**
     * @return parent texture or view
     */
    @Override
    @AiDoc(summary = "Returns the parent texture handle containing this sub-region.")
    @WikiMethod(summary = "<key:texture.region.method.parent>")
    @WikiReturn("<key:texture.region.return.parent>")
    public TextureHandle parent() {
        return parent;
    }

    /**
     * @return region start U relative to parent
     */
    @Override
    @AiDoc(summary = "Returns the normalized start U coordinate within parent texture.")
    @WikiMethod(summary = "<key:texture.region.method.u>")
    @WikiReturn("<key:texture.region.return.u>")
    public float u() {
        return u;
    }

    /**
     * @return region start V relative to parent
     */
    @Override
    @AiDoc(summary = "Returns the normalized start V coordinate within parent texture.")
    @WikiMethod(summary = "<key:texture.region.method.v>")
    @WikiReturn("<key:texture.region.return.v>")
    public float v() {
        return v;
    }

    /**
     * @return region U width relative to parent
     */
    @Override
    @AiDoc(summary = "Returns the normalized U width extent within parent texture.")
    @WikiMethod(summary = "<key:texture.region.method.uWidth>")
    @WikiReturn("<key:texture.region.return.uWidth>")
    public float uWidth() {
        return uWidth;
    }

    /**
     * @return region V height relative to parent
     */
    @Override
    @AiDoc(summary = "Returns the normalized V height extent within parent texture.")
    @WikiMethod(summary = "<key:texture.region.method.vHeight>")
    @WikiReturn("<key:texture.region.return.vHeight>")
    public float vHeight() {
        return vHeight;
    }

    @Override
    @AiDoc(summary = "Returns the resource identifier delegated from the parent texture.")
    @WikiMethod(summary = "<key:texture.region.method.id>")
    @WikiReturn("<key:texture.region.return.id>")
    public String id() {
        return parent.id();
    }

    @Override
    @AiDoc(summary = "Returns the region width in physical pixels based on parent dimensions.")
    @WikiMethod(summary = "<key:texture.region.method.width>")
    @WikiReturn("<key:texture.region.return.pixelWidth>")
    public int width() {
        return Math.round(parent.width() * uWidth);
    }

    @Override
    @AiDoc(summary = "Returns the region height in physical pixels based on parent dimensions.")
    @WikiMethod(summary = "<key:texture.region.method.height>")
    @WikiReturn("<key:texture.region.return.pixelHeight>")
    public int height() {
        return Math.round(parent.height() * vHeight);
    }

    @Override
    @AiDoc(summary = "Returns texture sampling options delegated from the parent texture.")
    @WikiMethod(summary = "<key:texture.region.method.options>")
    @WikiReturn("<key:texture.region.return.options>")
    public TextureOptions options() {
        return parent.options();
    }

    @Override
    @AiDoc(summary = "Returns low-level platform handle delegated from the parent texture.")
    @WikiMethod(summary = "<key:texture.region.method.nativeHandle>")
    @WikiReturn("<key:texture.region.return.nativeHandle>")
    public Object nativeHandle() {
        return parent.nativeHandle();
    }

    @Override
    @AiDoc(summary = "Returns the underlying physical storage texture handle.")
    @WikiMethod(summary = "<key:texture.region.method.base>")
    @WikiReturn("<key:texture.region.return.base>")
    public TextureHandle base() {
        return parent.base();
    }

    @Override
    @AiDoc(summary = "Resolves compound UV coordinates for this region relative to root physical storage.")
    @WikiMethod(summary = "<key:texture.region.method.resolveUv>")
    @WikiReturn("<key:texture.region.return.resolveUv>")
    public boolean resolveUv(@WikiParameter(name = "out", description = "<key:texture.region.param.outRect>") MutableRect out) {
        TextureViews.compose(parent, u, v, uWidth, vHeight, out);
        return true;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof TextureRegion matchedTextureRegion1)) return false;
        return Float.compare(u, matchedTextureRegion1.u()) == 0
                && Float.compare(v, matchedTextureRegion1.v()) == 0
                && Float.compare(uWidth, matchedTextureRegion1.uWidth()) == 0
                && Float.compare(vHeight, matchedTextureRegion1.vHeight()) == 0
                && parent.equals(matchedTextureRegion1.parent());
    }

    @Override
    public String toString() {
        return "TextureRegion{" + parent.id() + " uv=" + u + "," + v + " " + uWidth + "x" + vHeight + '}';
    }
}

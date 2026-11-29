package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.docs.AiDoc;

import java.util.Objects;

/**
 * Simple immutable implementation of {@link TextureHandle}.
 *
 * <p>Convenient for backend adapters, tests, and inline texture resolvers: stores id, dimensions,
 * optional native handle, and {@link TextureOptions} without imposing a specific resource type.</p>
 */
@AiDoc(
        summary = "Standard immutable implementation of TextureHandle for tests, dynamic texture providers, and backend adapters.",
        purpose = "Provides a concrete, unmodifiable TextureHandle instance encapsulating id, dimensions, optional native handle, and TextureOptions.",
        useWhen = {
                "Instantiate TextureHandle instances in platform backend adapters or test harnesses.",
                "Wrap custom dynamic procedural textures with known pixel dimensions.",
                "Derive texture variations with altered sampling using `withOptions(TextureOptions)`."
        },
        criticalRules = {
                "Dimensions must be non-negative integers.",
                "`withOptions(TextureOptions)` returns a new instance preserving id and nativeHandle."
        },
        related = {"TextureHandle", "TextureOptions", "RenderBackend"},
        examples = {
                @AiDoc.Example(
                        title = "Create simple texture handle",
                        order = 10,
                        code = """
                                TextureHandle handle = new SimpleTextureHandle("mod:icon", 16, 16, nativeTex, TextureOptions.defaults());
                                """)
        })
public record SimpleTextureHandle(String id, int width, int height, Object nativeHandle,
                                  TextureOptions options) implements TextureHandle {
    /**
     * Creates a handle without a native object.
     *
     * @param id     texture id
     * @param width  width in pixels
     * @param height height in pixels
     */
    public SimpleTextureHandle(String id, int width, int height) {
        this(id, width, height, null);
    }

    /**
     * Creates a handle with a native object and default options.
     *
     * @param id           texture id
     * @param width        width in pixels
     * @param height       height in pixels
     * @param nativeHandle backend-specific texture object
     */
    public SimpleTextureHandle(String id, int width, int height, Object nativeHandle) {
        this(id, width, height, nativeHandle, TextureOptions.defaults());
    }

    /**
     * Creates a handle with the full parameter set.
     *
     * @param id           texture id
     * @param width        width in pixels
     * @param height       height in pixels
     * @param nativeHandle backend-specific texture object
     * @param options      sampling/wrap parameters
     */
    public SimpleTextureHandle(String id, int width, int height, Object nativeHandle, TextureOptions options) {
        this.id = Objects.requireNonNull(id, "id");
        this.width = width;
        this.height = height;
        this.nativeHandle = nativeHandle;
        this.options = options == null ? TextureOptions.defaults() : options;
    }

    /**
     * Returns a handle with updated texture options.
     *
     * @param options new options
     * @return current handle if options match, otherwise a new handle
     */
    public SimpleTextureHandle withOptions(TextureOptions options) {
        TextureOptions normalized = options == null ? TextureOptions.defaults() : options;
        if (this.options.equals(normalized)) return this;
        return new SimpleTextureHandle(id, width, height, nativeHandle, normalized);
    }
}

package dev.sixik.unigui.api.render.shaders;

import dev.sixik.unigui.api.docs.*;

/**
 * Backend-facing parameters for a shader draw command.
 *
 * <p>Options control whether the backend should inject standard uniforms, enable blending, and
 * offset the automatically supplied {@code SquareVertex}. Separated into its own object so
 * {@link dev.sixik.unigui.api.render.DrawCommand} remains backend-neutral.</p>
 */
@AiDoc(
        summary = "Backend-facing configuration for shader draw commands governing blending, built-in uniforms, and vertex offsets.",
        purpose = "Decouples shader hardware state parameters from draw commands, enabling zero-allocation pooling.",
        useWhen = {
                "Pass into `DrawScope#shader` to configure blending and vertex offset.",
                "Toggle `builtinUniforms` to control automatic injection of projection matrices and SquareVertex."
        },
        criticalRules = {
                "`squareVertexOffset` defaults to -0.25f to preserve compatibility with existing quad shaders.",
                "Options are snapshotted or pooled during command replay."
        },
        related = {"ShaderHandle", "ShaderUniforms", "DrawScope"},
        examples = {
                @AiDoc.Example(
                        title = "Configure blending and built-in uniforms",
                        order = 10,
                        code = """
                                ShaderDrawOptions options = ShaderDrawOptions.defaults()
                                        .blend(true)
                                        .builtinUniforms(true);
                                """)
        })
@WikiPage(
        title = "<key:shader.draw.options.title>",
        slug = "shader-draw-options",
        category = "<key:shader.draw.options.category>",
        summary = "<key:shader.draw.options.summary>",
        order = 20)
@WikiSection(
        title = "<key:shader.draw.options.section.overview.title>",
        markdown = "<key:shader.draw.options.section.overview.body>",
        order = 10)
@WikiSection(
        title = "<key:shader.draw.options.section.builtins.title>",
        markdown = "<key:shader.draw.options.section.builtins.body>",
        order = 20)
@WikiExample(
        title = "<key:shader.draw.options.example.title>",
        code = "<key:shader.draw.options.example.code>",
        order = 10)
public final class ShaderDrawOptions {
    private boolean builtinUniforms = true;
    private boolean blend = true;
    private float squareVertexOffset = -0.25f;

    /**
     * @return new options object with default values
     */
    @WikiMethod(
            title = "<key:shader.draw.options.method.defaults.title>",
            summary = "<key:shader.draw.options.method.defaults.summary>",
            section = "<key:shader.draw.options.api.section.factories>",
            sectionOrder = 10,
            order = 10)
    @WikiReturn("<key:shader.draw.options.method.defaults.return>")
    public static ShaderDrawOptions defaults() {
        return new ShaderDrawOptions();
    }

    /**
     * @return {@code true} if the backend should inject standard uniforms
     */
    @WikiMethod(
            title = "<key:shader.draw.options.method.builtin_uniforms_get.title>",
            summary = "<key:shader.draw.options.method.builtin_uniforms_get.summary>",
            section = "<key:shader.draw.options.api.section.options>",
            sectionOrder = 20,
            order = 10)
    @WikiReturn("<key:shader.draw.options.method.builtin_uniforms_get.return>")
    public boolean builtinUniforms() {
        return builtinUniforms;
    }

    /**
     * Enables or disables standard uniforms.
     *
     * @param builtinUniforms new value
     * @return this options object
     */
    @WikiMethod(
            title = "<key:shader.draw.options.method.builtin_uniforms_set.title>",
            summary = "<key:shader.draw.options.method.builtin_uniforms_set.summary>",
            section = "<key:shader.draw.options.api.section.options>",
            sectionOrder = 20,
            order = 20)
    @WikiReturn("<key:shader.draw.options.method.builtin_uniforms_set.return>")
    public ShaderDrawOptions builtinUniforms(@WikiParameter(name = "builtinUniforms", description = "<key:shader.draw.options.param.builtinUniforms>") boolean builtinUniforms) {
        this.builtinUniforms = builtinUniforms;
        return this;
    }

    /**
     * @return {@code true} if the shader command should use blending
     */
    @WikiMethod(
            title = "<key:shader.draw.options.method.blend_get.title>",
            summary = "<key:shader.draw.options.method.blend_get.summary>",
            section = "<key:shader.draw.options.api.section.options>",
            sectionOrder = 20,
            order = 30)
    @WikiReturn("<key:shader.draw.options.method.blend_get.return>")
    public boolean blend() {
        return blend;
    }

    /**
     * Enables or disables blending.
     *
     * @param blend new value
     * @return this options object
     */
    @WikiMethod(
            title = "<key:shader.draw.options.method.blend_set.title>",
            summary = "<key:shader.draw.options.method.blend_set.summary>",
            section = "<key:shader.draw.options.api.section.options>",
            sectionOrder = 20,
            order = 40)
    @WikiReturn("<key:shader.draw.options.method.blend_set.return>")
    public ShaderDrawOptions blend(@WikiParameter(name = "blend", description = "<key:shader.draw.options.param.blend>") boolean blend) {
        this.blend = blend;
        return this;
    }

    /**
     * Returns the offset for the automatically supplied {@code SquareVertex} uniform.
     *
     * <p>The default preserves compatibility with existing full-screen quad shaders from SDMShop2.</p>
     *
     * @return uniform offset for the square vertices
     */
    @WikiMethod(
            title = "<key:shader.draw.options.method.square_vertex_offset_get.title>",
            summary = "<key:shader.draw.options.method.square_vertex_offset_get.summary>",
            section = "<key:shader.draw.options.api.section.options>",
            sectionOrder = 20,
            order = 50)
    @WikiReturn("<key:shader.draw.options.method.square_vertex_offset_get.return>")
    public float squareVertexOffset() {
        return squareVertexOffset;
    }

    /**
     * Sets the offset for the {@code SquareVertex} uniform.
     *
     * @param squareVertexOffset new offset
     * @return this options object
     */
    @WikiMethod(
            title = "<key:shader.draw.options.method.square_vertex_offset_set.title>",
            summary = "<key:shader.draw.options.method.square_vertex_offset_set.summary>",
            section = "<key:shader.draw.options.api.section.options>",
            sectionOrder = 20,
            order = 60)
    @WikiReturn("<key:shader.draw.options.method.square_vertex_offset_set.return>")
    public ShaderDrawOptions squareVertexOffset(@WikiParameter(name = "squareVertexOffset", description = "<key:shader.draw.options.param.squareVertexOffset>") float squareVertexOffset) {
        this.squareVertexOffset = Float.isFinite(squareVertexOffset) ? squareVertexOffset : 0.0f;
        return this;
    }

    /**
     * @return independent copy of options
     */
    @WikiMethod(
            title = "<key:shader.draw.options.method.copy.title>",
            summary = "<key:shader.draw.options.method.copy.summary>",
            section = "<key:shader.draw.options.api.section.factories>",
            sectionOrder = 10,
            order = 20)
    @WikiReturn("<key:shader.draw.options.method.copy.return>")
    public ShaderDrawOptions copy() {
        return new ShaderDrawOptions()
                .builtinUniforms(builtinUniforms)
                .blend(blend)
                .squareVertexOffset(squareVertexOffset);
    }

    /**
     * Copies parameters into an existing instance without allocating a new options object.
     * Used by the per-frame replay path where the command object is borrowed from a pool.
     *
     * @param source parameter source; {@code null} restores default values
     * @return this options object
     */
    @WikiMethod(
            title = "<key:shader.draw.options.method.copy_from.title>",
            summary = "<key:shader.draw.options.method.copy_from.summary>",
            section = "<key:shader.draw.options.api.section.factories>",
            sectionOrder = 10,
            order = 30)
    @WikiReturn("<key:shader.draw.options.method.copy_from.return>")
    public ShaderDrawOptions copyFrom(@WikiParameter(name = "source", description = "<key:shader.draw.options.param.source>") ShaderDrawOptions source) {
        if (source == null) {
            builtinUniforms = true;
            blend = true;
            squareVertexOffset = -0.25f;
            return this;
        }
        builtinUniforms = source.builtinUniforms;
        blend = source.blend;
        squareVertexOffset = source.squareVertexOffset;
        return this;
    }
}

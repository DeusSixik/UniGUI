package dev.sixik.unigui.api.render.shaders;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.render.DrawCommandType;
import org.intellij.lang.annotations.Language;

import java.util.Objects;

/**
 * Identifier of a UI shader for the {@link DrawCommandType#SHADER} command.
 *
 * <p>A handle may reference a resource id or act as a container for embedded GLSL source. The backend
 * checks whether an embedded fragment source is present first; otherwise, it asks {@link ShaderProviders}
 * to resolve the id through registered providers.</p>
 */
@AiDoc(
        summary = "Identifier and container for UI shaders, referencing external resource paths or embedding GLSL source code.",
        purpose = "Decouples shader execution commands from graphics driver shader compilation, supporting both static resources and dynamic procedural GLSL.",
        useWhen = {
                "Execute custom GPU shaders via `DrawScope#shader(ShaderHandle, x, y, w, h, uniforms, options)`.",
                "Reference external mod or Minecraft shaders with `ShaderHandle.resource(id)`.",
                "Inject embedded procedural procedural GLSL shaders using `ShaderHandle.fragmentSource(id, code)`."
        },
        criticalRules = {
                "Shader programs are compiled and cached on GPU by `id()`; keep IDs consistent to prevent continuous recompilation.",
                "When using embedded shaders, ensure GLSL versions match backend requirements (#version 150 core in modern Minecraft)."
        },
        related = {"ShaderUniforms", "ShaderDrawOptions", "ShaderProvider", "DrawScope"},
        examples = {
                @AiDoc.Example(
                        title = "Create embedded fragment shader",
                        order = 10,
                        code = """
                                ShaderHandle shader = ShaderHandle.fragmentSource("mod:glow", glslCode);
                                scope.shader(shader, x, y, width, height, uniforms, ShaderDrawOptions.defaults());
                                """)
        })
@WikiPage(
        title = "<key:shader.handle.title>",
        slug = "shader-handle",
        category = "<key:shader.handle.category>",
        summary = "<key:shader.handle.summary>",
        order = 10)
@WikiSection(
        title = "<key:shader.handle.section.overview.title>",
        markdown = "<key:shader.handle.section.overview.body>",
        order = 10)
@WikiSection(
        title = "<key:shader.handle.section.execution.title>",
        markdown = "<key:shader.handle.section.execution.body>",
        order = 20)
@WikiExample(
        title = "<key:shader.handle.example.procedural.title>",
        code = "<key:shader.handle.example.procedural.code>",
        order = 10)
public final class ShaderHandle {
    private final String id;
    private final String vertexSource;
    private final String fragmentSource;

    private ShaderHandle(String id, @Language("GLSL") String vertexSource, @Language("GLSL") String fragmentSource) {
        this.id = normalizeId(id);
        this.vertexSource = emptyToNull(vertexSource);
        this.fragmentSource = emptyToNull(fragmentSource);
    }

    /**
     * Creates a handle referencing a shader resource.
     *
     * @param id shader resource id
     * @return new handle
     */
    @WikiMethod(
            title = "<key:shader.handle.method.resource.title>",
            summary = "<key:shader.handle.method.resource.summary>",
            section = "<key:shader.handle.api.section.factories>",
            sectionOrder = 10,
            order = 10)
    @WikiReturn("<key:shader.handle.method.resource.return>")
    public static ShaderHandle resource(@WikiParameter(name = "id", description = "<key:shader.handle.param.id>") String id) {
        return new ShaderHandle(id, null, null);
    }

    /**
     * Creates a handle with an embedded fragment source.
     *
     * @param id             shader id
     * @param fragmentSource GLSL fragment shader code
     * @return new handle
     */
    @WikiMethod(
            title = "<key:shader.handle.method.fragment_source.title>",
            summary = "<key:shader.handle.method.fragment_source.summary>",
            section = "<key:shader.handle.api.section.factories>",
            sectionOrder = 10,
            order = 20)
    @WikiReturn("<key:shader.handle.method.fragment_source.return>")
    public static ShaderHandle fragmentSource(@WikiParameter(name = "id", description = "<key:shader.handle.param.id>") String id, @WikiParameter(name = "fragmentSource", description = "<key:shader.handle.param.fragmentSource>") @Language("GLSL") String fragmentSource) {
        return new ShaderHandle(id, null, Objects.requireNonNull(fragmentSource, "fragmentSource"));
    }

    /**
     * Creates a handle with embedded vertex and fragment sources.
     *
     * @param id             shader id
     * @param vertexSource   GLSL vertex shader code
     * @param fragmentSource GLSL fragment shader code
     * @return new handle
     */
    @WikiMethod(
            title = "<key:shader.handle.method.source.title>",
            summary = "<key:shader.handle.method.source.summary>",
            section = "<key:shader.handle.api.section.factories>",
            sectionOrder = 10,
            order = 30)
    @WikiReturn("<key:shader.handle.method.source.return>")
    public static ShaderHandle source(@WikiParameter(name = "id", description = "<key:shader.handle.param.id>") String id, @WikiParameter(name = "vertexSource", description = "<key:shader.handle.param.vertexSource>") @Language("GLSL") String vertexSource, @WikiParameter(name = "fragmentSource", description = "<key:shader.handle.param.fragmentSource>") @Language("GLSL") String fragmentSource) {
        return new ShaderHandle(id,
                Objects.requireNonNull(vertexSource, "vertexSource"),
                Objects.requireNonNull(fragmentSource, "fragmentSource"));
    }

    private static String normalizeId(String id) {
        String normalized = id == null ? "" : id.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Shader id must not be empty");
        }
        return normalized;
    }

    private static String emptyToNull(String value) {
        if (value == null || value.isEmpty()) return null;
        return value;
    }

    /**
     * @return shader id or resource id
     */
    @WikiMethod(
            title = "<key:shader.handle.method.id.title>",
            summary = "<key:shader.handle.method.id.summary>",
            section = "<key:shader.handle.api.section.properties>",
            sectionOrder = 20,
            order = 10)
    @WikiReturn("<key:shader.handle.method.id.return>")
    public String id() {
        return id;
    }

    /**
     * @return embedded vertex source or {@code null}
     */
    @WikiMethod(
            title = "<key:shader.handle.method.vertex_source.title>",
            summary = "<key:shader.handle.method.vertex_source.summary>",
            section = "<key:shader.handle.api.section.properties>",
            sectionOrder = 20,
            order = 20)
    @WikiReturn("<key:shader.handle.method.vertex_source.return>")
    public String vertexSource() {
        return vertexSource;
    }

    /**
     * @return embedded fragment source or {@code null}
     */
    @WikiMethod(
            title = "<key:shader.handle.method.fragment_source_get.title>",
            summary = "<key:shader.handle.method.fragment_source_get.summary>",
            section = "<key:shader.handle.api.section.properties>",
            sectionOrder = 20,
            order = 30)
    @WikiReturn("<key:shader.handle.method.fragment_source_get.return>")
    public String fragmentSource() {
        return fragmentSource;
    }

    /**
     * @return {@code true} if the handle contains an embedded vertex source
     */
    @WikiMethod(
            title = "<key:shader.handle.method.has_vertex.title>",
            summary = "<key:shader.handle.method.has_vertex.summary>",
            section = "<key:shader.handle.api.section.properties>",
            sectionOrder = 20,
            order = 40)
    @WikiReturn("<key:shader.handle.method.has_vertex.return>")
    public boolean hasEmbeddedVertexSource() {
        return vertexSource != null;
    }

    /**
     * @return {@code true} if the handle contains an embedded fragment source
     */
    @WikiMethod(
            title = "<key:shader.handle.method.has_fragment.title>",
            summary = "<key:shader.handle.method.has_fragment.summary>",
            section = "<key:shader.handle.api.section.properties>",
            sectionOrder = 20,
            order = 50)
    @WikiReturn("<key:shader.handle.method.has_fragment.return>")
    public boolean hasEmbeddedFragmentSource() {
        return fragmentSource != null;
    }

    /**
     * @return independent copy of the handle
     */
    @WikiMethod(
            title = "<key:shader.handle.method.copy.title>",
            summary = "<key:shader.handle.method.copy.summary>",
            section = "<key:shader.handle.api.section.properties>",
            sectionOrder = 20,
            order = 60)
    @WikiReturn("<key:shader.handle.method.copy.return>")
    public ShaderHandle copy() {
        return new ShaderHandle(id, vertexSource, fragmentSource);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof ShaderHandle other)) return false;
        return id.equals(other.id)
                && Objects.equals(vertexSource, other.vertexSource)
                && Objects.equals(fragmentSource, other.fragmentSource);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, vertexSource, fragmentSource);
    }

    @Override
    public String toString() {
        return id;
    }
}

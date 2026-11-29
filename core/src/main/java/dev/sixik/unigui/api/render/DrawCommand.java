package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.math.Transform;
import dev.sixik.unigui.api.render.shaders.ShaderDrawOptions;
import dev.sixik.unigui.api.render.shaders.ShaderHandle;
import dev.sixik.unigui.api.render.shaders.ShaderUniforms;
import dev.sixik.unigui.api.text.RichText;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Single backend-neutral draw command in a {@link DrawList}.
 *
 * <p>A command stores its type, bounds, paint, transform, and optional texture/text/path/mesh/shader data,
 * acting as the intermediate format between widgets and {@link RenderBackend}. Most setters return the
 * command itself so renderers can assemble it fluently.</p>
 *
 * <p>Mutable inputs are copied on write: {@link Paint}, {@link VectorPath}, {@link DrawMesh},
 * {@link Transform}, and shader options cannot leak out once placed into the draw list.</p>
 */
@AiDoc(
        summary = "Backend-neutral draw command recorded into a DrawList representing a single procedural drawing primitive, image, text run, mesh, or clip state.",
        purpose = "Decouples widget rendering logic from the physical RenderBackend, encapsulating geometry bounds, paints, transforms, UVs, and shader bindings.",
        useWhen = {
                "Low-level rendering routines assemble custom GPU commands.",
                "Custom RenderBackends iterate over DrawList commands to execute drawing."
        },
        criticalRules = {
                "DrawCommand defensively copies mutable references (paints, meshes, transforms) upon recording.",
                "Commands retrieved via DrawList#obtain must not be retained beyond DrawList#clear()."
        },
        related = {"DrawCommandType", "DrawList", "Paint", "Transform", "DrawMesh", "TextureHandle", "VectorPath"}
)
public final class DrawCommand {
    private final MutableRect bounds = new MutableRect();
    private final MutableRect uv = new MutableRect(0.0f, 0.0f, 1.0f, 1.0f);
    private final Transform transform = new Transform();
    private final ObjectArrayList<TransformLayer> transformStack = new ObjectArrayList<>();
    /**
     * Pool of layers temporarily removed from the command's active stack.
     */
    private final ObjectArrayList<TransformLayer> recycledTransformLayers = new ObjectArrayList<>();
    private final List<TransformLayer> transformStackView = Collections.unmodifiableList(transformStack);
    /**
     * Explicit text brush-fill rectangle; active only when {@link #hasBrushBounds} is true.
     */
    private final MutableRect brushBounds = new MutableRect();
    private final LinkedHashMap<String, TextureHandle> shaderTextures = new LinkedHashMap<>();
    private final Map<String, TextureHandle> shaderTexturesView = Collections.unmodifiableMap(shaderTextures);
    private DrawCommandType type;
    private Paint paint = new Paint();
    private VectorPath path;
    private DrawMesh mesh;
    private TextureHandle texture;
    private String text;
    private RichText richText;
    private boolean textPixelSnap = true;
    private boolean hasBrushBounds;
    private CustomDraw customDraw;
    private ShaderHandle shader;
    private ShaderUniforms shaderUniforms = ShaderUniforms.empty();
    private ShaderDrawOptions shaderOptions = ShaderDrawOptions.defaults();
    private float radius;
    private int segments;
    private float quadX1;
    private float quadY1;
    private float quadX2;
    private float quadY2;
    private float quadX3;
    private float quadY3;
    private float quadX4;
    private float quadY4;
    private float quadU1;
    private float quadV1;
    private float quadU2;
    private float quadV2;
    private float quadU3;
    private float quadV3;
    private float quadU4;
    private float quadV4;

    /**
     * Creates a command of the specified type.
     *
     * @param type draw command type
     */
    public DrawCommand(DrawCommandType type) {
        this.type = type;
    }

    /**
     * Creates a rectangle command.
     *
     * @param bounds command bounds
     * @param paint  fill/stroke parameters
     * @return new command
     */
    public static DrawCommand rect(RectView bounds, Paint paint) {
        return new DrawCommand(DrawCommandType.RECT).bounds(bounds).paint(paint);
    }

    /**
     * Creates a texture command.
     *
     * @param texture texture handle
     * @param bounds  destination bounds
     * @param paint   tint/blend parameters
     * @return new command
     */
    public static DrawCommand texture(TextureHandle texture, RectView bounds, Paint paint) {
        return new DrawCommand(DrawCommandType.TEXTURE).texture(texture).bounds(bounds).paint(paint);
    }

    /**
     * Creates a plain text command.
     *
     * @param text   text string
     * @param bounds text block bounds
     * @param paint  color and blend parameters
     * @return new command
     */
    public static DrawCommand text(String text, RectView bounds, Paint paint) {
        return new DrawCommand(DrawCommandType.TEXT).text(text).bounds(bounds).paint(paint);
    }

    /**
     * Creates a vector path command.
     *
     * @param path   path to render
     * @param bounds path command bounds
     * @param paint  fill/stroke parameters
     * @return new command
     */
    public static DrawCommand path(VectorPath path, RectView bounds, Paint paint) {
        return new DrawCommand(DrawCommandType.PATH).path(path).bounds(bounds).paint(paint);
    }

    /**
     * Creates a circle/ellipse command.
     *
     * @param bounds shape bounds
     * @param paint  render parameters
     * @return new command
     */
    public static DrawCommand circle(RectView bounds, Paint paint) {
        return new DrawCommand(DrawCommandType.CIRCLE).bounds(bounds).paint(paint);
    }

    /**
     * Creates a line command.
     *
     * @param bounds stores start point and delta to end point
     * @param paint  stroke parameters
     * @return new command
     */
    public static DrawCommand line(RectView bounds, Paint paint) {
        return new DrawCommand(DrawCommandType.LINE).bounds(bounds).paint(paint);
    }

    /**
     * Creates a custom callback command.
     *
     * @param customDraw backend-specific render callback
     * @return new command
     */
    public static DrawCommand custom(CustomDraw customDraw) {
        return new DrawCommand(DrawCommandType.CUSTOM).customDraw(customDraw);
    }

    /**
     * Creates a shader command.
     *
     * @param shader   shader handle
     * @param bounds   fullscreen/quad region bounds
     * @param uniforms command uniforms
     * @return new command
     */
    public static DrawCommand shader(ShaderHandle shader, RectView bounds, ShaderUniforms uniforms) {
        return new DrawCommand(DrawCommandType.SHADER).shader(shader).bounds(bounds).shaderUniforms(uniforms);
    }

    /**
     * Creates a mesh command.
     *
     * @param mesh    triangle mesh geometry
     * @param texture optional texture
     * @return new command
     */
    public static DrawCommand mesh(DrawMesh mesh, TextureHandle texture) {
        return new DrawCommand(DrawCommandType.MESH).mesh(mesh).texture(texture);
    }

    /**
     * Creates a marker command {@link DrawCommandType#DRAW_CMD}.
     *
     * @return new command
     */
    public static DrawCommand drawCmd() {
        return new DrawCommand(DrawCommandType.DRAW_CMD);
    }

    /**
     * Creates a command that pushes a clip/scissor region.
     *
     * @param bounds clip region bounds
     * @return new command
     */
    public static DrawCommand pushClip(RectView bounds) {
        return new DrawCommand(DrawCommandType.PUSH_CLIP).bounds(bounds);
    }

    /**
     * Creates a command that pops the most recent clip/scissor region.
     *
     * @return new command
     */
    public static DrawCommand popClip() {
        return new DrawCommand(DrawCommandType.POP_CLIP);
    }

    private static int countNonNullLayers(List<TransformLayer> source) {
        int count = 0;
        for (int i = 0, size = source.size(); i < size; i++) {
            if (source.get(i) != null) count++;
        }
        return count;
    }

    public DrawCommandType type() {
        return type;
    }

    public MutableRect bounds() {
        return bounds;
    }

    public DrawCommand bounds(RectView bounds) {
        this.bounds.set(bounds);
        return this;
    }

    DrawCommand bounds(float x, float y, float width, float height) {
        this.bounds.set(x, y, width, height);
        return this;
    }

    /**
     * Returns the reference rectangle used to compute text brush fills (gradients).
     *
     * <p>If no explicit rectangle is set, the regular {@link #bounds()} is returned. An explicit rectangle
     * is needed when a single logical text block is split across multiple commands (lines, runs, inline chunks):
     * all commands must evaluate the gradient against the shared rectangle of the entire text, otherwise
     * the gradient restarts on every command. Coordinates are in the same space as {@link #bounds()}.</p>
     *
     * @return brush-fill rectangle; never {@code null}
     */
    public RectView brushBounds() {
        return hasBrushBounds ? brushBounds : bounds;
    }

    /**
     * @return {@code true} if an explicit brush-fill rectangle is set for the command
     */
    public boolean hasBrushBounds() {
        return hasBrushBounds;
    }

    /**
     * Sets an explicit text brush-fill rectangle.
     *
     * @param rect rectangle in {@link #bounds()} space, or {@code null} to reset
     * @return this command
     */
    public DrawCommand brushBounds(RectView rect) {
        if (rect == null) {
            hasBrushBounds = false;
            return this;
        }
        brushBounds.set(rect);
        hasBrushBounds = true;
        return this;
    }

    /**
     * Sets an explicit text brush-fill rectangle by components.
     *
     * @param x      left edge
     * @param y      top edge
     * @param width  width
     * @param height height
     * @return this command
     */
    public DrawCommand brushBounds(float x, float y, float width, float height) {
        brushBounds.set(x, y, width, height);
        hasBrushBounds = true;
        return this;
    }

    public MutableRect uv() {
        return uv;
    }

    public DrawCommand uv(RectView uv) {
        this.uv.set(uv);
        return this;
    }

    DrawCommand uv(float x, float y, float width, float height) {
        this.uv.set(x, y, width, height);
        return this;
    }

    public Transform transform() {
        return transform;
    }

    public DrawCommand transform(Transform transform) {
        this.transform.copyFrom(transform);
        return this;
    }

    public List<TransformLayer> transformStack() {
        return transformStackView;
    }

    public Object[] transformStackElements() {
        return transformStack.elements();
    }

    public int transformStackSize() {
        return transformStack.size();
    }

    public DrawCommand transformStack(List<TransformLayer> transformStack) {
        copyTransformStackFrom(transformStack);
        return this;
    }

    public DrawCommand prependTransformStack(List<TransformLayer> transformStack) {
        if (transformStack == null || transformStack.isEmpty()) return this;
        if (transformStack == this.transformStack || transformStack == transformStackView) {
            int oldSize = this.transformStack.size();
            ensureTransformStackSize(oldSize * 2);
            for (int i = oldSize - 1; i >= 0; i--) {
                this.transformStack.get(oldSize + i).copyFrom(this.transformStack.get(i));
            }
            return this;
        }

        int prefixSize = countNonNullLayers(transformStack);
        if (prefixSize == 0) return this;
        int oldSize = this.transformStack.size();
        ensureTransformStackSize(oldSize + prefixSize);
        for (int i = oldSize - 1; i >= 0; i--) {
            this.transformStack.set(i + prefixSize, this.transformStack.get(i));
        }

        int targetIndex = 0;
        for (int i = 0, size = transformStack.size(); i < size; i++) {
            TransformLayer layer = transformStack.get(i);
            if (layer != null) {
                this.transformStack.get(targetIndex++).copyFrom(layer);
            }
        }
        return this;
    }

    private void copyTransformStackFrom(List<TransformLayer> source) {
        if (source == this.transformStack || source == transformStackView) return;
        int targetSize = source == null ? 0 : countNonNullLayers(source);
        ensureTransformStackSize(targetSize);

        int targetIndex = 0;
        if (source != null) {
            for (int i = 0, size = source.size(); i < size; i++) {
                TransformLayer layer = source.get(i);
                if (layer != null) {
                    transformStack.get(targetIndex++).copyFrom(layer);
                }
            }
        }
        trimTransformStack(targetIndex);
    }

    private void ensureTransformStackSize(int size) {
        while (transformStack.size() < size) {
            int recycledSize = recycledTransformLayers.size();
            TransformLayer layer = recycledSize == 0
                    ? new TransformLayer(null, null)
                    : recycledTransformLayers.remove(recycledSize - 1);
            transformStack.add(layer);
        }
    }

    private void trimTransformStack(int size) {
        while (transformStack.size() > size) {
            recycledTransformLayers.add(transformStack.remove(transformStack.size() - 1));
        }
    }

    private void clearTransformStack() {
        trimTransformStack(0);
    }

    public Paint paint() {
        return paint;
    }

    public DrawCommand paint(Paint paint) {
        this.paint = paint == null ? new Paint() : paint.copy();
        return this;
    }

    /**
     * Copies paint into the command's internal object without allocating a copy.
     */
    DrawCommand paintOwned(Paint paint) {
        this.paint.copyFrom(paint);
        return this;
    }

    /**
     * Writes a solid fill color without allocating a temporary {@link Paint}.
     */
    DrawCommand paintColorOwned(ColorView color, float opacity) {
        if (color == null) {
            paint.reset();
            return this;
        }
        float multiplier = Float.isFinite(opacity) ? Math.max(0.0f, opacity) : 1.0f;
        paint.color().set(color.r(), color.g(), color.b(), color.a() * multiplier);
        paint.stroke(false).strokeWidth(0.0f).blend(BlendMode.NORMAL).clearDash();
        return this;
    }

    public VectorPath path() {
        return path;
    }

    public DrawCommand path(VectorPath path) {
        this.path = path == null ? null : path.copy();
        return this;
    }

    /**
     * Transfers ownership of the path to the command without copying.
     */
    DrawCommand pathOwned(VectorPath path) {
        this.path = path;
        return this;
    }

    public TextureHandle texture() {
        return texture;
    }

    public DrawMesh mesh() {
        return mesh;
    }

    public DrawCommand mesh(DrawMesh mesh) {
        this.mesh = mesh == null ? null : mesh.copy();
        return this;
    }

    /**
     * Transfers ownership of the mesh to the command without copying.
     */
    DrawCommand meshOwned(DrawMesh mesh) {
        this.mesh = mesh;
        return this;
    }

    public DrawCommand texture(TextureHandle texture) {
        this.texture = texture;
        return this;
    }

    public String text() {
        return text;
    }

    public DrawCommand text(String text) {
        this.text = text;
        this.richText = text == null ? null : RichText.plain(text);
        return this;
    }

    public RichText richText() {
        return richText;
    }

    public DrawCommand richText(RichText richText) {
        this.richText = richText;
        this.text = richText == null ? null : richText.plainText();
        return this;
    }

    public boolean textPixelSnap() {
        return textPixelSnap;
    }

    public DrawCommand textPixelSnap(boolean textPixelSnap) {
        this.textPixelSnap = textPixelSnap;
        return this;
    }

    public CustomDraw customDraw() {
        return customDraw;
    }

    public DrawCommand customDraw(CustomDraw customDraw) {
        this.customDraw = customDraw;
        return this;
    }

    public ShaderHandle shader() {
        return shader;
    }

    public DrawCommand shader(ShaderHandle shader) {
        this.shader = shader == null ? null : shader.copy();
        return this;
    }

    public ShaderUniforms shaderUniforms() {
        return shaderUniforms;
    }

    public DrawCommand shaderUniforms(ShaderUniforms shaderUniforms) {
        this.shaderUniforms = shaderUniforms == null ? ShaderUniforms.empty() : shaderUniforms.copy();
        return this;
    }

    public ShaderDrawOptions shaderOptions() {
        return shaderOptions;
    }

    public DrawCommand shaderOptions(ShaderDrawOptions shaderOptions) {
        this.shaderOptions = shaderOptions == null ? ShaderDrawOptions.defaults() : shaderOptions.copy();
        return this;
    }

    public Map<String, TextureHandle> shaderTextures() {
        return shaderTexturesView;
    }

    public DrawCommand shaderTexture(String uniformName, TextureHandle texture) {
        String name = uniformName == null ? "" : uniformName.trim();
        if (name.isEmpty()) return this;
        if (texture == null) shaderTextures.remove(name);
        else shaderTextures.put(name, texture);
        return this;
    }

    public DrawCommand shaderTextures(Map<String, TextureHandle> textures) {
        shaderTextures.clear();
        if (textures == null || textures.isEmpty()) return this;
        for (Map.Entry<String, TextureHandle> entry : textures.entrySet()) {
            shaderTexture(entry.getKey(), entry.getValue());
        }
        return this;
    }

    public float radius() {
        return radius;
    }

    public DrawCommand radius(float radius) {
        this.radius = radius;
        return this;
    }

    /**
     * @return number of segments for circle geometry; {@code 0} means backend default
     */
    public int segments() {
        return segments;
    }

    /**
     * Sets the segment count for a circle or ellipse.
     */
    public DrawCommand segments(int segments) {
        this.segments = Math.max(0, segments);
        return this;
    }

    /**
     * Records a textured quad without allocating position or vertex objects.
     */
    public DrawCommand texturedQuad(float x1, float y1, float x2, float y2,
                                    float x3, float y3, float x4, float y4,
                                    float u1, float v1, float u2, float v2,
                                    float u3, float v3, float u4, float v4) {
        quadX1 = x1;
        quadY1 = y1;
        quadX2 = x2;
        quadY2 = y2;
        quadX3 = x3;
        quadY3 = y3;
        quadX4 = x4;
        quadY4 = y4;
        quadU1 = u1;
        quadV1 = v1;
        quadU2 = u2;
        quadV2 = v2;
        quadU3 = u3;
        quadV3 = v3;
        quadU4 = u4;
        quadV4 = v4;
        return this;
    }

    public float quadX1() {
        return quadX1;
    }

    public float quadY1() {
        return quadY1;
    }

    public float quadX2() {
        return quadX2;
    }

    public float quadY2() {
        return quadY2;
    }

    public float quadX3() {
        return quadX3;
    }

    public float quadY3() {
        return quadY3;
    }

    public float quadX4() {
        return quadX4;
    }

    public float quadY4() {
        return quadY4;
    }

    public float quadU1() {
        return quadU1;
    }

    public float quadV1() {
        return quadV1;
    }

    public float quadU2() {
        return quadU2;
    }

    public float quadV2() {
        return quadV2;
    }

    public float quadU3() {
        return quadU3;
    }

    public float quadV3() {
        return quadV3;
    }

    public float quadU4() {
        return quadU4;
    }

    public float quadV4() {
        return quadV4;
    }

    /**
     * Prepares a command obtained from the retained pool for a new recording.
     * Intended for the internal DrawList frame path.
     */
    DrawCommand resetForReuse(DrawCommandType type) {
        this.type = type;
        bounds.set(0.0f, 0.0f, 0.0f, 0.0f);
        uv.set(0.0f, 0.0f, 1.0f, 1.0f);
        transform.position().set(0.0f, 0.0f);
        transform.scale().set(1.0f, 1.0f);
        transform.pivot().set(0.0f, 0.0f);
        transform.setRotationDegrees(0.0f);
        clearTransformStack();
        paint.reset();
        path = null;
        mesh = null;
        texture = null;
        text = null;
        richText = null;
        textPixelSnap = true;
        hasBrushBounds = false;
        customDraw = null;
        shader = null;
        shaderUniforms.clear();
        shaderOptions.builtinUniforms(true).blend(true).squareVertexOffset(-0.25f);
        shaderTextures.clear();
        radius = 0.0f;
        segments = 0;
        quadX1 = quadY1 = quadX2 = quadY2 = quadX3 = quadY3 = quadX4 = quadY4 = 0.0f;
        quadU1 = quadV1 = quadU2 = quadV2 = quadU3 = quadV3 = quadU4 = quadV4 = 0.0f;
        return this;
    }

    /**
     * Releases external references before returning the command to the retained pool.
     */
    void releaseForPool() {
        path = null;
        mesh = null;
        texture = null;
        text = null;
        richText = null;
        customDraw = null;
        shader = null;
        shaderUniforms.clear();
        shaderTextures.clear();
        clearTransformStack();
        quadX1 = quadY1 = quadX2 = quadY2 = quadX3 = quadY3 = quadX4 = quadY4 = 0.0f;
        quadU1 = quadV1 = quadU2 = quadV2 = quadU3 = quadV3 = quadU4 = quadV4 = 0.0f;
    }

    /**
     * Creates a deep copy of the command for safe retention in a draw list.
     *
     * @return independent copy of the command
     */
    public DrawCommand copy() {
        DrawCommand copy = new DrawCommand(type);
        copy.bounds.set(bounds);
        copy.uv.set(uv);
        copy.transform.copyFrom(transform);
        copy.transformStack(transformStack);
        copy.paint = paint.copy();
        copy.path = path == null ? null : path.copy();
        copy.mesh = mesh == null ? null : mesh.copy();
        copy.texture = texture;
        copy.text = text;
        copy.richText = richText;
        copy.textPixelSnap = textPixelSnap;
        copy.brushBounds.set(brushBounds);
        copy.hasBrushBounds = hasBrushBounds;
        copy.customDraw = customDraw;
        copy.shader = shader == null ? null : shader.copy();
        copy.shaderUniforms = shaderUniforms == null ? ShaderUniforms.empty() : shaderUniforms.copy();
        copy.shaderOptions = shaderOptions == null ? ShaderDrawOptions.defaults() : shaderOptions.copy();
        copy.shaderTextures(shaderTextures);
        copy.radius = radius;
        copy.segments = segments;
        copy.texturedQuad(quadX1, quadY1, quadX2, quadY2, quadX3, quadY3, quadX4, quadY4,
                quadU1, quadV1, quadU2, quadV2, quadU3, quadV3, quadU4, quadV4);
        return copy;
    }

    /**
     * Copies a retained command into an instance borrowed from the frame pool.
     *
     * <p>Used to replay retained render fragments without allocating a new {@code DrawCommand}.
     * Snapshots of path and mesh are safely reused because the command already owns their copies.</p>
     */
    void copyForReplayTo(DrawCommand target) {
        if (target == null) return;
        target.resetForReuse(type);
        target.bounds.set(bounds);
        target.uv.set(uv);
        target.transform.copyFrom(transform);
        target.transformStack(transformStack);
        target.paint.copyFrom(paint);
        target.path = path;
        target.mesh = mesh;
        target.texture = texture;
        target.text = text;
        target.richText = richText;
        target.textPixelSnap = textPixelSnap;
        target.brushBounds.set(brushBounds);
        target.hasBrushBounds = hasBrushBounds;
        target.customDraw = customDraw;
        target.shader = shader;
        target.shaderUniforms.copyFrom(shaderUniforms);
        target.shaderOptions.copyFrom(shaderOptions);
        target.shaderTextures.putAll(shaderTextures);
        target.radius = radius;
        target.segments = segments;
        target.quadX1 = quadX1;
        target.quadY1 = quadY1;
        target.quadX2 = quadX2;
        target.quadY2 = quadY2;
        target.quadX3 = quadX3;
        target.quadY3 = quadY3;
        target.quadX4 = quadX4;
        target.quadY4 = quadY4;
        target.quadU1 = quadU1;
        target.quadV1 = quadV1;
        target.quadU2 = quadU2;
        target.quadV2 = quadV2;
        target.quadU3 = quadU3;
        target.quadV3 = quadV3;
        target.quadU4 = quadU4;
        target.quadV4 = quadV4;
    }
}

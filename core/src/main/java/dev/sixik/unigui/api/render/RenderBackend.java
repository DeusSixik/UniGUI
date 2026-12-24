package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiLink;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiSection;
import dev.sixik.unigui.api.text.FontFace;
import dev.sixik.unigui.api.text.Fonts;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.impl.text.TextEngine;

/**
 * Backend that executes a {@link DrawList} and bridges UniGUI to a concrete rendering system.
 *
 * <p>Widgets emit backend-neutral commands, and the {@code RenderBackend} implementation translates them into
 * Minecraft/OpenGL/other runtime calls. The backend is also responsible for offscreen targets and text-measurement
 * helpers when the platform can measure text more accurately than the default {@link TextEngine}.</p>
 */
@AiDoc(
        summary = "Platform rendering backend contract that executes recorded DrawList commands and manages offscreen RenderTargets.",
        purpose = "Decouples widget rendering from platform graphics APIs (Minecraft, OpenGL, headless tests) while providing text measurement and offscreen target hooks.",
        useWhen = {
                "Implement a graphics adapter for a specific game version or standalone windowing toolkit.",
                "Pass to RenderContext or UiPostEffectRenderer to execute frame DrawLists."
        },
        criticalRules = {
                "Frame lifecycle calls must follow beginFrame(frame) -> render(...) -> endFrame().",
                "Passing null as RenderTarget renders directly to the screen/default framebuffer.",
                "measureTextWidth(RichText) overrides must preserve inline spans via RichText#mapTextRuns."
        },
        related = {"DrawList", "RenderContext", "RenderTarget", "UiPostEffectBackend", "Scene3DRenderer"}
)
@WikiPage(
        title = "RenderBackend",
        slug = "render-backend",
        category = "<key:core.render.category>",
        summary = "<key:render.backend.summary>",
        order = 28)
@WikiSection(title = "<key:render.backend.section.overview.title>", markdown = "<key:render.backend.section.overview.body>", order = 10)
@WikiLink(label = "RenderContext", target = "page:render-context")
@WikiLink(label = "DrawList", target = "page:draw-list")
@WikiLink(label = "Scene3DRenderer", target = "page:scene-3d-renderer")
public interface RenderBackend {
    /**
     * Creates an offscreen render target.
     *
     * @param width   target width in backend pixels
     * @param height  target height in backend pixels
     * @param options target options
     * @return new managed target
     */
    default RenderTarget createRenderTarget(int width, int height, RenderTargetOptions options) {
        throw new UnsupportedOperationException("Render target creation is not supported by this backend");
    }

    /**
     * Returns the 3D scene renderer for offscreen viewports.
     *
     * @return backend-specific renderer for a target with depth.
     * @throws UnsupportedOperationException if the backend does not support 3D scenes.
     */
    default Scene3DRenderer scene3D() {
        throw new UnsupportedOperationException("3D scenes are not supported by this backend");
    }

    /**
     * Measures plain text width.
     *
     * @param text text string
     * @return width in logical UI pixels
     */
    default float measureTextWidth(String text) {
        return TextEngine.measureLineWidth(text);
    }

    /**
     * Measures rich text width.
     *
     * <p>Plain text is measured via the plain fallback; text with inline spans is measured via
     * {@link TextEngine#measureLineWidth(RichText, FontFace)} so icon widths are preserved.
     * Overrides must preserve inline spans (use {@link RichText#mapTextRuns}).</p>
     *
     * @param text rich text to render
     * @return width in logical UI pixels
     */
    default float measureTextWidth(RichText text) {
        if (text == null) return 0.0f;
        if (text.hasInlineContent()) return TextEngine.measureLineWidth(text, defaultTextFace());
        return measureTextWidth(text.plainText());
    }

    /**
     * Можно ли вычислить позиции каретки за один проход по глифам через FontFace.advance и трекинг.
     * Бэкенды с собственным формированием строки оставляют измерение каждого префикса за собой.
     */
    default boolean usesGlyphAdvances() {
        return false;
    }

    /**
     * Returns the backend's default font face.
     *
     * @return default font face
     */
    default FontFace defaultTextFace() {
        return Fonts.defaultFace();
    }

    /**
     * Begins a render frame.
     *
     * @param frame current UI frame context
     */
    void beginFrame(FrameContext frame);

    /**
     * Renders a draw list into a target.
     *
     * @param drawList frame command list
     * @param target   render target, or {@code null} if the backend should draw to the screen
     */
    void render(DrawList drawList, RenderTarget target);

    /**
     * Renders a draw list into a target with an explicit coordinate scale: one UI unit occupies
     * {@code coordinateScale} target pixels. Used for crisp offscreen rendering (e.g.,
     * {@code RenderToTexture} on a screen with GUI scale 3).
     *
     * <p>By default only scale {@code 1} is supported; backends supporting arbitrary scales
     * override this method.</p>
     *
     * @param drawList        command list
     * @param target          render target, or {@code null} for the screen
     * @param coordinateScale target pixels per UI unit
     * @throws UnsupportedOperationException if the backend does not support a scale other than {@code 1}
     */
    default void render(DrawList drawList, RenderTarget target, float coordinateScale) {
        if (Math.abs(coordinateScale - 1.0f) <= 1.0e-4f) {
            render(drawList, target);
            return;
        }
        throw new UnsupportedOperationException(getClass().getSimpleName()
                + " does not support scaled offscreen rendering (coordinateScale=" + coordinateScale + ")");
    }

    /**
     * Ends the render frame and resets transient backend state.
     */
    void endFrame();
}

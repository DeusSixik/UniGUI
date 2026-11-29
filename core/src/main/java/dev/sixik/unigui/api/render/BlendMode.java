package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Blending mode requested by a draw command from the render backend.
 *
 * <p>The backend maps these values to its GPU blend states. The command stores only the
 * rendering intent, not specific OpenGL/DirectX/Vulkan parameters.</p>
 */
@AiDoc(
        summary = "Blending mode requested by a draw command from the render backend.",
        purpose = "Expresses UI compositing intent (standard alpha vs. additive glow) in a backend-agnostic way.",
        useWhen = {
                "Configure blending mode on a DrawCommand or Paint/shader draw call.",
                "Select ADDITIVE for glow, light, or highlight effects."
        },
        related = {"DrawCommand", "RenderBackend", "Paint"}
)
public enum BlendMode {
    /**
     * Standard alpha blending for UI.
     */
    NORMAL,

    /**
     * Additive blending for glow, light, and highlight effects.
     */
    ADDITIVE
}
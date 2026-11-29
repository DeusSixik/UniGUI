package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.impl.text.DefaultFontRegistry;

/**
 * Entry point to the process-wide font registry.
 *
 * <p>For most runtime scenarios the global registry is sufficient: load a font once, set it as
 * the default, or pass a specific {@link FontFace} into {@link TextRun}. Separate registries can be
 * used by text backend implementations, while public code typically starts here.</p>
 */
@AiDoc(
        summary = "Well-known standard font identifier constants and registry lookup shortcuts.",
        purpose = "Provides convenient static access to standard UI font identifiers.",
        useWhen = {"Referencing standard system fonts like DEFAULT, MONO, or TITLE."},
        related = {"FontFace", "FontRegistry"}
)
public final class Fonts {
    private Fonts() {
    }

    /**
     * Returns the global font registry.
     *
     * @return the process-wide {@link FontRegistry}
     */
    public static FontRegistry global() {
        return DefaultFontRegistry.global();
    }

    /**
     * Convenience shortcut for the default face of the global registry.
     *
     * @return the current default font face
     */
    public static FontFace defaultFace() {
        return global().defaultFace();
    }
}
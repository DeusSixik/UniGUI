package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Converts a string into {@link RichText}, optionally replacing markers with inline content.
 *
 * <p>Widgets have no knowledge of concrete marker syntax. They call {@link RichText#resolve(String)},
 * while the active resolver is supplied externally via {@link InlineContentResolvers#push(InlineContentResolver)}.
 * This allows a mod or screen to register its own format, such as {@code {item:...}} or
 * {@code {icon:...}}, without hardcoding it into base widgets.</p>
 *
 * @see InlineContentResolvers
 * @see InlineContentSpan
 */
@AiDoc(
        summary = "Parser interface converting string placeholders (like {icon:id}) into RichText with inline spans.",
        purpose = "Enables declarative string-based syntax for embedding icons across XML and code.",
        useWhen = {"Resolving string markers into rich text via RichText.resolve(String)."},
        related = {"InlineContentResolvers", "RichText"}
)
@FunctionalInterface
public interface InlineContentResolver {
    /**
     * Default resolver: leaves the string as plain {@link RichText}.
     */
    InlineContentResolver PLAIN = RichText::plain;

    /**
     * Parses a string into rich text.
     *
     * @param text source string; {@code null} is handled by the resolver implementation
     * @return rich text containing plain text runs and, where applicable, inline spans
     */
    RichText resolve(String text);
}

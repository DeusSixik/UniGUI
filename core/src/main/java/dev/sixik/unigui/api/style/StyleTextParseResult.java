package dev.sixik.unigui.api.style;

import dev.sixik.unigui.xaml.UiDiagnostic;

import java.util.List;

/**
 * Result of parsing an inline widget style declaration.
 */
public record StyleTextParseResult(MutableStyle style, List<UiDiagnostic> diagnostics) {
    /**
     * Normalizes the parser result so values are non-null and externally unmodifiable.
     */
    public StyleTextParseResult {
        style = style == null ? new MutableStyle() : style;
        diagnostics = diagnostics == null ? List.of() : List.copyOf(diagnostics);
    }

    /**
     * @return {@code true} if all declarations were accepted without diagnostics
     */
    public boolean valid() {
        return diagnostics.isEmpty();
    }
}

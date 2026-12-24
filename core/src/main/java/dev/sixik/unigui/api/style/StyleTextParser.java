package dev.sixik.unigui.api.style;

import dev.sixik.unigui.xaml.UiDiagnostic;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Parses the compact inline style syntax used by {@code Widget.style(String)}.
 */
public final class StyleTextParser {
    private static final StyleKeyRegistry BUILT_INS = StyleKeyRegistry.builtIns();

    private StyleTextParser() {
    }

    /**
     * Parses declarations and preserves valid properties even when another declaration is invalid.
     *
     * @param text semicolon-separated style declarations
     * @return parsed style and diagnostics for editor feedback
     */
    public static StyleTextParseResult parseEditor(String text) {
        MutableStyle style = new MutableStyle();
        List<UiDiagnostic> diagnostics = new ArrayList<>();
        if (text == null || text.isBlank()) return new StyleTextParseResult(style, diagnostics);

        String[] declarations = text.split(";", -1);
        for (int i = 0; i < declarations.length; i++) {
            String declaration = declarations[i].trim();
            if (declaration.isEmpty()) continue;
            int separator = declaration.indexOf(':');
            if (separator <= 0) {
                diagnostics.add(new UiDiagnostic("Inline style declaration " + (i + 1)
                        + " must have format 'property: value'."));
                continue;
            }
            String property = normalizeProperty(declaration.substring(0, separator));
            String value = declaration.substring(separator + 1).trim();
            StylePropertyDescriptor<?> descriptor = BUILT_INS.descriptor(property).orElse(null);
            if (descriptor == null) {
                diagnostics.add(new UiDiagnostic("Unknown inline style property '" + property + "'."));
                continue;
            }
            try {
                put(style, descriptor, value);
            } catch (RuntimeException exception) {
                diagnostics.add(new UiDiagnostic("Invalid inline style value for '" + property
                        + "': " + exception.getMessage()));
            }
        }
        return new StyleTextParseResult(style, diagnostics);
    }

    /**
     * Parses declarations, skipping invalid entries while preserving valid ones.
     */
    public static MutableStyle parse(String text) {
        return parseEditor(text).style();
    }

    private static String normalizeProperty(String value) {
        String property = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return switch (property) {
            case "background" -> StyleIds.Key.BACKGROUND_COLOR;
            case "border" -> StyleIds.Key.BORDER_COLOR;
            case "font" -> StyleIds.Key.TEXT_FONT;
            case "color" -> StyleIds.Key.TEXT_COLOR;
            default -> property;
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void put(MutableStyle style, StylePropertyDescriptor<?> descriptor, String value) {
        StylePropertyDescriptor typed = descriptor;
        style.put(typed.key(), typed.parse(value));
    }
}

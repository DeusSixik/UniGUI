package dev.sixik.unigui.api.style;

import java.util.Collection;
import java.util.Locale;

/**
 * Simple selector matching by widget type, style class, and explicit style id.
 *
 * <p>This is a lightweight resolver short of a full CSS-style selector engine. A selector can
 * constrain a rule by widget type ({@link #target()}), style class ({@link #styleClass()}),
 * and/or widget style id ({@link #widgetId()}). {@link #specificity()} is retained for inspectors
 * and compatibility, but does not alter cascade order.</p>
 *
 * @param target     widget type id, e.g. {@link StyleIds.Widget#BUTTON}
 * @param styleClass widget style class without leading dot
 * @param widgetId   explicit widget style id
 */
public record StyleSelector(String target, String styleClass, String widgetId) {
    /**
     * Empty selector that never matches on its own.
     */
    public static final StyleSelector EMPTY = new StyleSelector("", "", "");

    /**
     * Normalizes selector components.
     */
    public StyleSelector {
        target = normalize(target);
        styleClass = normalizeClass(styleClass);
        widgetId = normalize(widgetId);
    }

    /**
     * Creates a selector matching only by widget type.
     *
     * @param target widget type id
     * @return selector for the given target
     */
    public static StyleSelector target(String target) {
        return new StyleSelector(target, "", "");
    }

    /**
     * Creates a selector matching only by style class.
     *
     * @param styleClass widget style class
     * @return selector for the given class
     */
    public static StyleSelector styleClass(String styleClass) {
        return new StyleSelector("", styleClass, "");
    }

    /**
     * Creates a selector matching only by explicit widget style id.
     *
     * @param widgetId widget style id
     * @return selector for the given widget style id
     */
    public static StyleSelector widgetId(String widgetId) {
        return new StyleSelector("", "", widgetId);
    }

    private static boolean hasClass(Collection<String> classes, String styleClass) {
        if (classes == null || classes.isEmpty()) return false;
        for (String value : classes) {
            if (normalizeClass(value).equals(styleClass)) return true;
        }
        return false;
    }

    private static String normalizeClass(String value) {
        return normalize(value).toLowerCase(Locale.ROOT);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    /**
     * @return {@code true} if the selector has no conditions
     */
    public boolean empty() {
        return target.isEmpty() && styleClass.isEmpty() && widgetId.isEmpty();
    }

    /**
     * Checks whether this selector matches the given widget attributes.
     *
     * @param widgetType    widget type id
     * @param widgetStyleId explicit widget style id
     * @param widgetClasses widget style classes
     * @return {@code true} if all non-empty selector parts match
     */
    public boolean matches(String widgetType, String widgetStyleId, Collection<String> widgetClasses) {
        String normalizedType = normalize(widgetType);
        String normalizedStyleId = normalize(widgetStyleId);
        if (!target.isEmpty() && !target.equals(normalizedType)) return false;
        if (!widgetId.isEmpty() && !widgetId.equals(normalizedStyleId)) return false;
        if (!styleClass.isEmpty() && !hasClass(widgetClasses, styleClass)) return false;
        return !empty();
    }

    /**
     * Returns an informational selector weight. The {@link StylePack} cascade orders rules by
     * insertion order and does not sort by this weight.
     *
     * @return numeric specificity; id outweighs class, class outweighs type
     */
    public int specificity() {
        int value = 0;
        if (!target.isEmpty()) value += 10;
        if (!styleClass.isEmpty()) value += 100;
        if (!widgetId.isEmpty()) value += 1000;
        return value;
    }
}
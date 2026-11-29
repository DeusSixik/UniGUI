package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.animation.TransitionSpec;
import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Declarative animation step for a single style or widget property.
 *
 * <p>Describes which property to animate, its starting value, its target value, and the
 * transition settings to use. Values are stored as strings because style properties span
 * different types (numbers, colors, enums, texture ids, or future custom formats). The runtime
 * layer selects the matching property adapter and parses the string into the required type.</p>
 *
 * @param propertyName property id, e.g. {@link StyleAnimationIds.Property#SCALE}
 * @param fromValue    starting value or {@link #CURRENT} to read the current runtime value
 * @param toValue      target value; an empty string is allowed for adapters where applicable
 * @param transition   duration, easing, and repeat settings
 */
@AiDoc(
        summary = "Declarative transition of one named widget or style property between string-encoded values.",
        purpose = "Describes one editable step inside a `StyleAnimationDefinition` without hard-coding a Java value type.",
        useWhen = "Animate a property supported by the target widget's runtime animation adapter.",
        criticalRules = {
                "`propertyName` must be non-blank and should use a constant from `StyleAnimationIds.Property` or the target widget.",
                "Values are strings interpreted by the target property's adapter; use the format expected by that property.",
                "Use `CURRENT` or `currentTo` to start from the current runtime value.",
                "A null transition is normalized to `TransitionSpec.DEFAULT`; a blank `toValue` remains adapter-dependent."
        },
        related = {"StyleAnimationDefinition", "StyleAnimationIds", "TransitionSpec"})
public record StylePropertyTween(String propertyName,
                                 String fromValue,
                                 String toValue,
                                 TransitionSpec transition) {
    /**
     * Marker value indicating that the starting value should be read from the current runtime property state.
     */
    public static final String CURRENT = "current";

    /**
     * Creates a tween from the current runtime value to the target value.
     *
     * @param propertyName property id
     * @param toValue      target value
     * @param transition   transition settings
     */
    public StylePropertyTween(String propertyName, String toValue, TransitionSpec transition) {
        this(propertyName, CURRENT, toValue, transition);
    }

    /**
     * Normalizes names and substitutes safe defaults.
     */
    public StylePropertyTween {
        propertyName = normalizeRequired(propertyName, "propertyName");
        fromValue = normalizeOptional(fromValue, CURRENT);
        toValue = normalizeOptional(toValue, "");
        transition = transition == null ? TransitionSpec.DEFAULT : transition;
    }

    /**
     * Creates a tween from the current runtime value to the target value.
     *
     * @param propertyName property id
     * @param toValue      target value
     * @param transition   transition settings
     * @return new tween starting from {@link #CURRENT}
     */
    @AiDoc(section = "Creation", sectionOrder = 10, order = 10,
            summary = "Creates a tween whose starting value is read from the current runtime property value.")
    public static StylePropertyTween currentTo(String propertyName, String toValue, TransitionSpec transition) {
        return new StylePropertyTween(propertyName, CURRENT, toValue, transition);
    }

    private static String normalizeRequired(String value, String name) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(name + " cannot be empty");
        }
        return normalized;
    }

    private static String normalizeOptional(String value, String fallback) {
        String normalized = value == null ? "" : value.trim();
        return normalized.isEmpty() ? fallback : normalized;
    }
}

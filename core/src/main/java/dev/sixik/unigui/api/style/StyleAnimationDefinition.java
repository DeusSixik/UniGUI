package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.docs.AiDoc;

import java.util.ArrayList;
import java.util.List;

/**
 * Named animation preset stored inside a {@link StylePack} as data.
 *
 * <p>{@code StyleAnimationDefinition} does not start an animation on its own. It declares which
 * properties to animate, while a style uses {@link StyleDefinition#eventAnimation(String, String)}
 * to specify which event triggers the preset. The runtime/editor layer can inspect the definition,
 * read each {@link StylePropertyTween}, and apply it to the widget.</p>
 *
 * <p>Crucially, the preset is editable data: it can be serialized to XML, shown in a visual editor,
 * reused across styles, and bound to different events without Java callbacks.</p>
 *
 * <pre>{@code
 * StyleAnimationDefinition press = StyleAnimationDefinition.of("button.press",
 *         StylePropertyTween.currentTo(
 *                 Button.AnimationProperties.SCALE,
 *                 "0.96",
 *                 TransitionSpec.of(0.12f, AnimationEasing.EASE_OUT).yoyo()),
 *         StylePropertyTween.currentTo(
 *                 Button.AnimationProperties.OPACITY,
 *                 "0.82",
 *                 TransitionSpec.of(0.12f, AnimationEasing.EASE_OUT).yoyo()));
 *
 * StyleDefinition button = StyleDefinition.of("button.primary", style)
 *         .target(Button.STYLE_TYPE)
 *         .eventAnimation(Button.AnimationEvents.ON_CLICK, press.id());
 * }</pre>
 *
 * @param id     stable preset id within the {@link StylePack}
 * @param tweens list of property tweens executed by this preset
 * @see StylePropertyTween
 * @see StyleAnimationIds
 * @see StyleDefinition#eventAnimation(String, String)
 */
@AiDoc(
        summary = "Immutable named animation preset made of declarative property tweens.",
        purpose = "Stores reusable animation data in a `StylePack` so style events can reference it by stable id.",
        useWhen = "Create an animation preset for `StylePack.putAnimation` and bind it through `StyleDefinition.eventAnimation`.",
        criticalRules = {
                "The definition only describes animation data; it does not start an animation by itself.",
                "The id must be non-blank and unique within its style pack.",
                "Null tweens are ignored and the stored tween list is immutable.",
                "Property and event ids should come from `StyleAnimationIds` or the target widget's animation constants."
        },
        related = {"StylePack", "StyleDefinition", "StylePropertyTween", "StyleAnimationIds"},
        examples = @AiDoc.Example(
                title = "Create and bind a press preset",
                code = """
                        StyleAnimationDefinition press = StyleAnimationDefinition.of(
                                "button.press",
                                StylePropertyTween.currentTo(
                                        Button.AnimationProperties.SCALE,
                                        "0.96",
                                        TransitionSpec.of(0.12f, AnimationEasing.EASE_OUT).yoyo()));
                        
                        pack.putAnimation(press)
                                .put(buttonDefinition.eventAnimation(
                                        Button.AnimationEvents.ON_CLICK,
                                        press.id()));
                        """))
public record StyleAnimationDefinition(String id, List<StylePropertyTween> tweens) {
    /**
     * Normalizes the id and strips null elements from the tween list.
     */
    public StyleAnimationDefinition {
        id = normalizeRequired(id, "id");
        tweens = normalizeTweens(tweens);
    }

    /**
     * Creates an animation preset from a varargs list of tweens.
     *
     * <p>{@code null} tweens are ignored, which is convenient when assembling presets from
     * optional entries in an editor or demo code.</p>
     *
     * @param id     preset id
     * @param tweens animation steps
     * @return new {@code StyleAnimationDefinition}
     */
    @AiDoc(section = "Creation", sectionOrder = 10, order = 10,
            summary = "Creates an immutable named preset from zero or more non-null property tweens.")
    public static StyleAnimationDefinition of(String id, StylePropertyTween... tweens) {
        if (tweens == null || tweens.length == 0) {
            return new StyleAnimationDefinition(id, List.of());
        }
        List<StylePropertyTween> normalized = new ArrayList<>(tweens.length);
        for (StylePropertyTween tween : tweens) {
            if (tween != null) normalized.add(tween);
        }
        return new StyleAnimationDefinition(id, normalized);
    }

    private static List<StylePropertyTween> normalizeTweens(List<StylePropertyTween> source) {
        if (source == null || source.isEmpty()) return List.of();
        List<StylePropertyTween> normalized = new ArrayList<>(source.size());
        for (StylePropertyTween tween : source) {
            if (tween != null) normalized.add(tween);
        }
        return List.copyOf(normalized);
    }

    private static String normalizeRequired(String value, String name) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(name + " cannot be empty");
        }
        return normalized;
    }

    /**
     * Returns a copy of this preset with an additional tween appended.
     *
     * @param tween new animation step; {@code null} is ignored
     * @return new preset or the current instance if {@code tween} is null
     */
    @AiDoc(section = "Composition", sectionOrder = 20, order = 10,
            summary = "Returns a new preset with one additional tween; null leaves the preset unchanged.")
    public StyleAnimationDefinition withTween(StylePropertyTween tween) {
        if (tween == null) return this;
        List<StylePropertyTween> next = new ArrayList<>(tweens);
        next.add(tween);
        return new StyleAnimationDefinition(id, next);
    }
}

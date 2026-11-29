package dev.sixik.unigui.api.animation;

import dev.sixik.unigui.api.docs.AiDoc;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectList;
import it.unimi.dsi.fastutil.objects.ObjectLists;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Immutable sequence of keyframes targeting a single property on a named widget.
 *
 * <p>Keyframes are copied and sorted by timestamp on construction. On the frame hot path,
 * the player operates on compiled arrays without re-sorting collections.</p>
 *
 * @param <T> property value type
 */
@AiDoc(
        summary = "Immutable sorted keyframe track targeting one property of a named widget in a Storyboard.",
        purpose = "Binds a target widget ID, property path, keyframe list, and interpolator into a reusable Storyboard track.",
        useWhen = {
                "Author float keyframe tracks via PropertyTrack.floats(...) without per-frame boxing.",
                "Author custom typed keyframe tracks via the PropertyTrack constructor with an Interpolator<T>."
        },
        criticalRules = {
                "At least one non-null keyframe is required, and duplicate keyframe timestamps are rejected.",
                "Use PropertyTrack.floats(...) for numeric float properties so StoryboardPlayer compiles primitive arrays."
        },
        related = {"Storyboard", "StoryboardPlayer", "Keyframe", "SplineKeyframe", "DiscreteKeyframe"})
public final class PropertyTrack<T> {
    private static final Comparator<Keyframe<?>> BY_TIME =
            (left, right) -> Float.compare(left.timeSeconds(), right.timeSeconds());

    private final String targetName;
    private final String propertyPath;
    private final ObjectList<Keyframe<T>> keyframes;
    private final Interpolator<T> interpolator;
    private final FloatInterpolator floatInterpolator;
    private final float durationSeconds;

    /**
     * Creates a track for an arbitrary value type.
     *
     * @param targetName   target widget ID
     * @param propertyPath property path on the target widget
     * @param keyframes    track keyframes
     * @param interpolator value interpolator for spline segments
     */
    public PropertyTrack(String targetName,
                         String propertyPath,
                         List<? extends Keyframe<T>> keyframes,
                         Interpolator<T> interpolator) {
        this(targetName, propertyPath, keyframes, Objects.requireNonNull(interpolator, "interpolator"), null);
    }

    private PropertyTrack(String targetName,
                          String propertyPath,
                          List<? extends Keyframe<T>> keyframes,
                          Interpolator<T> interpolator,
                          FloatInterpolator floatInterpolator) {
        this.targetName = requireText(targetName, "targetName");
        this.propertyPath = requireText(propertyPath, "propertyPath");
        this.interpolator = interpolator;
        this.floatInterpolator = floatInterpolator;

        ObjectArrayList<Keyframe<T>> copy = new ObjectArrayList<>();
        if (keyframes != null) copy.addAll(keyframes);
        if (copy.isEmpty()) {
            throw new IllegalArgumentException("PropertyTrack должен содержать хотя бы один keyframe.");
        }
        for (int i = 0; i < copy.size(); i++) {
            if (copy.get(i) == null) {
                throw new IllegalArgumentException("PropertyTrack не поддерживает null keyframe.");
            }
        }
        copy.sort((left, right) -> BY_TIME.compare(left, right));
        for (int i = 0; i < copy.size(); i++) {
            if (i > 0 && copy.get(i - 1).timeSeconds() == copy.get(i).timeSeconds()) {
                throw new IllegalArgumentException("Keyframe'ы одного трека не могут иметь одинаковое время: "
                        + copy.get(i).timeSeconds());
            }
        }
        this.keyframes = ObjectLists.unmodifiable(copy);
        this.durationSeconds = copy.get(copy.size() - 1).timeSeconds();
    }

    /**
     * Creates a primitive-optimized float track without per-tick boxing.
     */
    public static PropertyTrack<Float> floats(String targetName,
                                              String propertyPath,
                                              List<? extends Keyframe<Float>> keyframes) {
        return floats(targetName, propertyPath, keyframes, FloatInterpolator.LINEAR);
    }

    /**
     * Creates a primitive-optimized float track with a custom float interpolator.
     */
    public static PropertyTrack<Float> floats(String targetName,
                                              String propertyPath,
                                              List<? extends Keyframe<Float>> keyframes,
                                              FloatInterpolator interpolator) {
        FloatInterpolator normalized = interpolator == null ? FloatInterpolator.LINEAR : interpolator;
        Interpolator<Float> boxed = (start, end, progress) -> normalized.interpolate(start, end, progress);
        return new PropertyTrack<>(targetName, propertyPath, keyframes, boxed, normalized);
    }

    private static String requireText(String value, String name) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.isEmpty()) throw new IllegalArgumentException(name + " не должен быть пустым.");
        return normalized;
    }

    public String targetName() {
        return targetName;
    }

    public String propertyPath() {
        return propertyPath;
    }

    public ObjectList<Keyframe<T>> keyframes() {
        return keyframes;
    }

    public Interpolator<T> interpolator() {
        return interpolator;
    }

    public float durationSeconds() {
        return durationSeconds;
    }

    boolean primitiveFloat() {
        return floatInterpolator != null;
    }

    FloatInterpolator floatInterpolator() {
        return floatInterpolator;
    }
}

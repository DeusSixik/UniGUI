package dev.sixik.unigui.api.animation;

/**
 * A single time point of a property track.
 *
 * <p>The keyframe type defines the behavior of the segment ending at this point:
 * {@link DiscreteKeyframe} holds the previous value until its timestamp, whereas
 * {@link SplineKeyframe} interpolates the value from the preceding keyframe.</p>
 *
 * @param <T> animated value type
 */
public sealed interface Keyframe<T> permits DiscreteKeyframe, SplineKeyframe {
    /**
     * @return keyframe time offset from the start of the storyboard in seconds
     */
    float timeSeconds();

    /**
     * @return property value at this time point
     */
    T value();

    /**
     * @return {@code true} if the transition to this keyframe should be instantaneous
     */
    default boolean discrete() {
        return this instanceof DiscreteKeyframe<?>;
    }
}

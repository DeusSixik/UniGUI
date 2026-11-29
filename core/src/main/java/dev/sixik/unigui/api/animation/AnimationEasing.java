package dev.sixik.unigui.api.animation;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * Standard named easing functions for retained UI animations.
 *
 * <p>Each easing takes a linear progress {@code t} in 0..1 and returns the transformed progress.
 * Inputs are clamped to 0..1 automatically so stray negative values, {@code NaN}, or values above 1
 * do not propagate into transition evaluation.</p>
 *
 * <p>The {@code EASE_*} constants are kept for backward compatibility and map to quadratic curves.
 * For new styles and animations, prefer selecting the explicit family: {@code QUAD_*},
 * {@code CUBIC_*}, or {@code EXPO_*}.</p>
 *
 * <pre>{@code
 * TransitionSpec hover = TransitionSpec.of(0.16f, AnimationEasing.CUBIC_OUT);
 * button.animateOpacity(0.85f, hover);
 * }</pre>
 *
 * @see Easing#cubicBezier(float, float, float, float)
 * @see TransitionSpec
 * @see FloatTransition
 */
@AiDoc(
        summary = "Built-in named Easing presets (LINEAR, QUAD_*, CUBIC_*, EXPO_*, and EASE_* aliases).",
        purpose = "Provides allocation-free standard timing curves for TransitionSpec and StoryboardXml.",
        useWhen = {
                "Pick a standard acceleration/deceleration curve without authoring a custom Easing.",
                "Use EASE_IN/EASE_OUT/EASE_IN_OUT as compatibility aliases for QUAD_*."
        },
        related = {"Easing", "TransitionSpec", "FloatTransition"})
public enum AnimationEasing implements Easing {
    /**
     * Linear progress without acceleration or deceleration.
     */
    LINEAR {
        @Override
        public float apply(float t) {
            return Easing.clamp01(t);
        }
    },
    /**
     * Compatibility alias for {@link #QUAD_IN}.
     */
    EASE_IN {
        @Override
        public float apply(float t) {
            return QUAD_IN.apply(t);
        }
    },
    /**
     * Compatibility alias for {@link #QUAD_OUT}.
     */
    EASE_OUT {
        @Override
        public float apply(float t) {
            return QUAD_OUT.apply(t);
        }
    },
    /**
     * Compatibility alias for {@link #QUAD_IN_OUT}.
     */
    EASE_IN_OUT {
        @Override
        public float apply(float t) {
            return QUAD_IN_OUT.apply(t);
        }
    },
    /**
     * Quadratic curve: slow start, fast end.
     */
    QUAD_IN {
        @Override
        public float apply(float t) {
            t = Easing.clamp01(t);
            return t * t;
        }
    },
    /**
     * Quadratic curve: fast start, gentle end.
     */
    QUAD_OUT {
        @Override
        public float apply(float t) {
            t = Easing.clamp01(t);
            return 1.0f - (1.0f - t) * (1.0f - t);
        }
    },
    /**
     * Quadratic curve: gentle start and gentle end.
     */
    QUAD_IN_OUT {
        @Override
        public float apply(float t) {
            t = Easing.clamp01(t);
            return t < 0.5f ? 2.0f * t * t : 1.0f - square(-2.0f * t + 2.0f) * 0.5f;
        }
    },
    /**
     * Cubic curve: slow start, fast end.
     */
    CUBIC_IN {
        @Override
        public float apply(float t) {
            t = Easing.clamp01(t);
            return t * t * t;
        }
    },
    /**
     * Cubic curve: fast start, gentle end.
     */
    CUBIC_OUT {
        @Override
        public float apply(float t) {
            t = 1.0f - Easing.clamp01(t);
            return 1.0f - t * t * t;
        }
    },
    /**
     * Cubic curve: gentle start and gentle end.
     */
    CUBIC_IN_OUT {
        @Override
        public float apply(float t) {
            t = Easing.clamp01(t);
            return t < 0.5f ? 4.0f * t * t * t : 1.0f - cube(-2.0f * t + 2.0f) * 0.5f;
        }
    },
    /**
     * Exponential curve: very slow start, fast end.
     */
    EXPO_IN {
        @Override
        public float apply(float t) {
            t = Easing.clamp01(t);
            return t <= 0.0f ? 0.0f : (float) Math.pow(2.0, 10.0f * t - 10.0f);
        }
    },
    /**
     * Exponential curve: fast start, very gentle end.
     */
    EXPO_OUT {
        @Override
        public float apply(float t) {
            t = Easing.clamp01(t);
            return t >= 1.0f ? 1.0f : 1.0f - (float) Math.pow(2.0, -10.0f * t);
        }
    },
    /**
     * Exponential curve: very gentle start and end.
     */
    EXPO_IN_OUT {
        @Override
        public float apply(float t) {
            t = Easing.clamp01(t);
            if (t <= 0.0f || t >= 1.0f) return t;
            return t < 0.5f
                    ? (float) Math.pow(2.0, 20.0f * t - 10.0f) * 0.5f
                    : (2.0f - (float) Math.pow(2.0, -20.0f * t + 10.0f)) * 0.5f;
        }
    };

    private static float square(float value) {
        return value * value;
    }

    private static float cube(float value) {
        return value * value * value;
    }
}
package dev.sixik.unigui.api.animation;

import dev.sixik.unigui.api.docs.*;

/**
 * Spring-physics animation of a single {@code float} value.
 *
 * <p>Retargeting to a new target preserves the current velocity. The closed-form analytical
 * solution is step-size independent and allocates no temporary objects per frame.</p>
 */
@AiDoc(
        summary = "Closed-form analytical damped spring animation for a single float value.",
        purpose = "Produces velocity-preserving physics motion that handles retargeting smoothly without frame-rate dependence or allocations.",
        useWhen = {
                "Animate interactive drag, hover, or scroll properties where interruptions should preserve momentum.",
                "Retarget an active animation mid-flight via retarget(newTarget) without snapping."
        },
        criticalRules = {
                "stiffness and damping must be positive finite numbers (defaulting to 170.0 and 24.0 otherwise).",
                "Settles and finishes when both |value - target| <= 0.001 and |velocity| <= 0.001."
        },
        related = {"PlayableAnimation", "FloatValueWriter", "FloatTransition", "AnimationController"})
@WikiPage(
        title = "SpringAnimation",
        slug = "spring-animation",
        category = "<key:core.animation.category>",
        summary = "<key:spring.animation.summary>",
        order = 70)
@WikiSection(title = "<key:spring.animation.section.overview.title>", markdown = "<key:spring.animation.section.overview.body>", order = 10)
@WikiExample(title = "<key:spring.animation.example.basic.title>", code = "<key:spring.animation.example.basic.code>", order = 10)
@WikiLink(label = "AnimationController", target = "page:animation-controller")
@WikiLink(label = "WidgetBase", target = "page:widget-base")
public final class SpringAnimation implements PlayableAnimation {
    private static final float POSITION_EPSILON = 0.001f;
    private static final float VELOCITY_EPSILON = 0.001f;
    private final float stiffness;
    private final float damping;
    private FloatValueWriter writer;
    private float value;
    private float target;
    private float velocity;
    private boolean settled;
    private boolean cancelled;

    /**
     * Creates a spring animation.
     */
    public SpringAnimation(float start, float target, float stiffness, float damping,
                           FloatValueWriter writer) {
        this.value = sanitize(start);
        this.target = sanitize(target);
        this.stiffness = positive(stiffness, 170.0f);
        this.damping = positive(damping, 24.0f);
        this.writer = writer;
        this.settled = nearlyEqual(value, this.target);
        write();
    }

    private static boolean nearlyEqual(float a, float b) {
        return Math.abs(a - b) <= POSITION_EPSILON;
    }

    private static float sanitize(float value) {
        return Float.isFinite(value) ? value : 0.0f;
    }

    private static float positive(float value, float fallback) {
        return Float.isFinite(value) && value > 0.0f ? value : fallback;
    }

    /**
     * @return current value
     */
    public float value() {
        return value;
    }

    /**
     * @return current target value
     */
    public float target() {
        return target;
    }

    /**
     * @return current velocity
     */
    public float velocity() {
        return velocity;
    }

    /**
     * @return spring stiffness constant
     */
    public float stiffness() {
        return stiffness;
    }

    /**
     * @return spring damping coefficient
     */
    public float damping() {
        return damping;
    }

    /**
     * Checks whether the spring parameters match for instance reuse.
     */
    public boolean matches(float requestedStiffness, float requestedDamping) {
        return stiffness == positive(requestedStiffness, 170.0f)
                && damping == positive(requestedDamping, 24.0f);
    }

    /**
     * Retargets the spring while preserving its current position and velocity.
     */
    public SpringAnimation retarget(float newTarget) {
        target = sanitize(newTarget);
        cancelled = false;
        settled = false;
        return this;
    }

    /**
     * Retargets the spring and replaces its writer when reusing the instance for another value owner.
     */
    public SpringAnimation retarget(float newTarget, FloatValueWriter newWriter) {
        writer = newWriter;
        return retarget(newTarget);
    }

    @Override
    public void update(float deltaSeconds) {
        if (cancelled || settled) return;
        float delta = AnimationClock.sanitizeDelta(deltaSeconds);
        if (delta <= 0.0f) return;

        float displacement = value - target;
        float frequency = (float) Math.sqrt(stiffness);
        float ratio = damping / (2.0f * frequency);
        if (ratio < 1.0f) {
            float damped = frequency * (float) Math.sqrt(1.0f - ratio * ratio);
            float angle = damped * delta;
            float exponential = (float) Math.exp(-ratio * frequency * delta);
            float sine = (float) Math.sin(angle);
            float cosine = (float) Math.cos(angle);
            float coefficient = (velocity + ratio * frequency * displacement) / damped;
            value = target + exponential * (displacement * cosine + coefficient * sine);
            velocity = exponential * (velocity * (cosine - ratio * frequency / damped * sine)
                    - displacement * (frequency * frequency / damped) * sine);
        } else if (Math.abs(ratio - 1.0f) < 0.0001f) {
            float exponential = (float) Math.exp(-frequency * delta);
            float coefficient = velocity + frequency * displacement;
            value = target + exponential * (displacement + coefficient * delta);
            velocity = exponential * (velocity - frequency * coefficient * delta);
        } else {
            float root = (float) Math.sqrt(ratio * ratio - 1.0f);
            float rootA = -frequency * (ratio - root);
            float rootB = -frequency * (ratio + root);
            float coefficientB = (velocity - rootA * displacement) / (rootB - rootA);
            float coefficientA = displacement - coefficientB;
            float exponentialA = (float) Math.exp(rootA * delta);
            float exponentialB = (float) Math.exp(rootB * delta);
            value = target + coefficientA * exponentialA + coefficientB * exponentialB;
            velocity = coefficientA * rootA * exponentialA + coefficientB * rootB * exponentialB;
        }
        if (!Float.isFinite(value) || !Float.isFinite(velocity)) {
            value = target;
            velocity = 0.0f;
        }
        if (Math.abs(value - target) <= POSITION_EPSILON && Math.abs(velocity) <= VELOCITY_EPSILON) {
            value = target;
            velocity = 0.0f;
            settled = true;
        }
        write();
    }

    @Override
    public boolean isFinished() {
        return cancelled || settled;
    }

    @Override
    public void cancel() {
        cancelled = true;
    }

    private void write() {
        if (writer != null) writer.set(value);
    }
}

package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.docs.AiDoc;

import java.util.function.LongSupplier;

/**
 * Tick source for animated textures.
 *
 * <p>One tick equals {@link #MILLIS_PER_TICK} milliseconds, matching a Minecraft tick (20 ticks per second).
 * Core has no dependency on a specific game loop, so by default ticks are derived from the system clock.
 * A backend can supply the actual client tick counter via {@link #source(LongSupplier)} so animations
 * pause along with the game.</p>
 */
@AiDoc(
        summary = "Global tick source driving AnimatedTexture frame selection; defaults to wall-clock time at 20 ticks per second.",
        purpose = "Lets render backends substitute the real game tick counter while keeping core backend-neutral.",
        useWhen = {
                "Bind animated textures to the game tick counter (pauses with the game) from a backend.",
                "Make animation frame selection deterministic in tests by installing a fixed tick source."
        },
        criticalRules = {
                "The source must be cheap and monotonic: it is read once per animated texture draw command.",
                "`source(null)` restores the wall-clock default."
        },
        related = {"AnimatedTexture", "TextureHandle"})
public final class TextureClock {
    /**
     * Duration of a single tick in milliseconds.
     */
    public static final long MILLIS_PER_TICK = 50L;

    private static final LongSupplier WALL_CLOCK = () -> System.nanoTime() / (MILLIS_PER_TICK * 1_000_000L);

    private static volatile LongSupplier source = WALL_CLOCK;

    private TextureClock() {
    }

    /**
     * @return current tick count from the active source
     */
    public static long ticks() {
        return source.getAsLong();
    }

    /**
     * Replaces the tick source.
     *
     * @param ticks new tick source; {@code null} restores the system wall clock
     */
    public static void source(LongSupplier ticks) {
        source = ticks == null ? WALL_CLOCK : ticks;
    }
}

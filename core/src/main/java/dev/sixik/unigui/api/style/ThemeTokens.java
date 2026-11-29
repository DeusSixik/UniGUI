package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.docs.*;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Immutable snapshot of theme visual design tokens.
 *
 * <p>Tokens act as the lowest-priority style fallback: {@link StylePack} rules and local widget
 * styles take precedence. Snapshots are safe to share across multiple UI trees.</p>
 */
@AiDoc(
        summary = "Immutable design-token snapshot for colors, shapes, typography, and spacing.",
        purpose = "Supplies consistent theme defaults as the lowest-priority active layer of a `Theme` or `StylePack`.",
        useWhen = {
                "Create a coherent palette and geometry baseline shared by many widget styles.",
                "Read token groups directly for custom widget or renderer behavior."
        },
        criticalRules = {
                "Tokens are fallback values: StylePack rules and local widget styles take priority.",
                "`EMPTY` is inactive and contributes no values; `defaults()` creates an active neutral dark token set.",
                "Built snapshots are immutable; derive a new group with `toBuilder` and build a new `ThemeTokens` instance.",
                "Only keys mapped by `ThemeTokens` are supplied through `asStyle`; unknown keys preserve the caller fallback."
        },
        related = {"Theme", "StylePack", "ThemeColors", "ThemeShapes", "ThemeTypography", "ThemeSpacing"},
        examples = @AiDoc.Example(
                title = "Create custom theme tokens",
                code = """
                        ThemeTokens tokens = ThemeTokens.builder()
                                .colors(colors -> colors.accent(accentColor))
                                .shapes(shapes -> shapes.radiusMd(6.0f))
                                .spacing(spacing -> spacing.controlGap(6.0f))
                                .build();
                        """))
@WikiPage(
        title = "ThemeTokens",
        slug = "theme-tokens",
        category = "<key:style.category>",
        summary = "<key:theme.tokens.summary>",
        order = 50)
@WikiSection(title = "<key:theme.tokens.section.overview.title>",
        markdown = "<key:theme.tokens.section.overview.body>", order = 10)
@WikiSection(title = "<key:theme.tokens.section.priority.title>",
        markdown = "<key:theme.tokens.section.priority.body>", order = 20)
@WikiExample(title = "<key:theme.tokens.example.custom.title>",
        code = "<key:theme.tokens.example.custom.code>", order = 10)
public final class ThemeTokens {
    /**
     * Empty snapshot that supplies no values over the caller-provided fallback.
     */
    public static final ThemeTokens EMPTY = new ThemeTokens(
            ThemeColors.builder().build(),
            ThemeShapes.builder().build(),
            ThemeTypography.builder().build(),
            ThemeSpacing.builder().build(),
            0L,
            false);
    private static final AtomicLong NEXT_VERSION = new AtomicLong();
    private final ThemeColors colors;
    private final ThemeShapes shapes;
    private final ThemeTypography typography;
    private final ThemeSpacing spacing;
    private final long version;
    private final boolean active;
    private final Style style;

    private ThemeTokens(ThemeColors colors,
                        ThemeShapes shapes,
                        ThemeTypography typography,
                        ThemeSpacing spacing,
                        long version,
                        boolean active) {
        this.colors = Objects.requireNonNull(colors, "colors");
        this.shapes = Objects.requireNonNull(shapes, "shapes");
        this.typography = Objects.requireNonNull(typography, "typography");
        this.spacing = Objects.requireNonNull(spacing, "spacing");
        this.version = version;
        this.active = active;
        this.style = active ? new TokenStyle(this) : Style.EMPTY;
    }

    /**
     * @return builder for a new active token snapshot
     */
    @AiDoc(section = "Creation", sectionOrder = 10, order = 10,
            summary = "Starts a builder for an active immutable token snapshot.")
    @WikiMethod(title = "builder()", summary = "<key:theme.tokens.method.builder.summary>",
            section = "<key:theme.tokens.api.section.creation>", sectionOrder = 10, order = 10)
    @WikiReturn("<key:theme.tokens.method.builder.return>")
    public static Builder builder() {
        return new Builder();
    }

    /**
     * @return standard active snapshot with a neutral dark palette
     */
    @AiDoc(section = "Creation", sectionOrder = 10, order = 20,
            summary = "Creates the active neutral dark default token set.")
    @WikiMethod(title = "defaults()", summary = "<key:theme.tokens.method.defaults.summary>",
            section = "<key:theme.tokens.api.section.creation>", sectionOrder = 10, order = 20)
    @WikiReturn("<key:theme.tokens.method.defaults.return>")
    public static ThemeTokens defaults() {
        return builder().build();
    }

    /**
     * @return color token group
     */
    public ThemeColors colors() {
        return colors;
    }

    /**
     * @return shape token group
     */
    public ThemeShapes shapes() {
        return shapes;
    }

    /**
     * @return typography token group
     */
    public ThemeTypography typography() {
        return typography;
    }

    /**
     * @return spacing token group
     */
    public ThemeSpacing spacing() {
        return spacing;
    }

    /**
     * @return snapshot version for invalidation and caching
     */
    public long version() {
        return version;
    }

    /**
     * Exposes the token layer as a {@link Style} for composition with the existing cascade.
     *
     * @return immutable token style or {@link Style#EMPTY} for the empty snapshot
     */
    @AiDoc(section = "Integration", sectionOrder = 20, order = 10,
            summary = "Exposes mapped tokens as a read-only style layer for cascade composition.")
    @WikiMethod(title = "asStyle()", summary = "<key:theme.tokens.method.as_style.summary>",
            section = "<key:theme.tokens.api.section.integration>", sectionOrder = 20, order = 10)
    @WikiReturn("<key:theme.tokens.method.as_style.return>")
    public Style asStyle() {
        return style;
    }

    /**
     * Looks up a token as a style property value.
     *
     * @param key      property key
     * @param state    widget state
     * @param fallback value from the previous layer or caller fallback
     * @param <T>      property value type
     * @return token value or the provided fallback
     */
    @SuppressWarnings("unchecked")
    public <T> T get(StyleKey<T> key, WidgetState state, T fallback) {
        Objects.requireNonNull(key, "key");
        if (!active) return fallback;
        WidgetState normalized = state == null ? WidgetState.NORMAL : state;
        Object value = valueFor(key, normalized);
        if (!key.type().isInstance(value)) return fallback;
        return (T) value;
    }

    private Object valueFor(StyleKey<?> key, WidgetState state) {
        if (key == StyleKeys.BACKGROUND_COLOR) {
            return switch (state) {
                case HOVERED -> colors.surfaceHover();
                case PRESSED -> colors.surfacePressed();
                case CHECKED, SELECTED -> colors.surfaceSelected();
                case DISABLED -> colors.surfaceDisabled();
                default -> colors.surface();
            };
        }
        if (key == StyleKeys.BORDER_COLOR) {
            return switch (state) {
                case HOVERED, PRESSED, FOCUSED, CHECKED, SELECTED -> colors.accent();
                case DISABLED -> colors.borderDisabled();
                default -> colors.border();
            };
        }
        if (key == StyleKeys.TEXT_COLOR) {
            return switch (state) {
                case PRESSED, CHECKED, SELECTED -> colors.textOnAccent();
                case DISABLED -> colors.textMuted();
                default -> colors.textPrimary();
            };
        }
        if (key == StyleKeys.PLACEHOLDER_COLOR) return colors.textMuted();
        if (key == StyleKeys.ACCENT_COLOR) {
            return switch (state) {
                case HOVERED, FOCUSED -> colors.accentHover();
                case DISABLED -> colors.accentDim();
                default -> colors.accent();
            };
        }
        if (key == StyleKeys.TRACK_COLOR) return colors.surface();
        if (key == StyleKeys.THUMB_COLOR) {
            return switch (state) {
                case HOVERED -> colors.textSecondary();
                case PRESSED, CHECKED, SELECTED -> colors.accent();
                case DISABLED -> colors.borderDisabled();
                default -> colors.borderStrong();
            };
        }
        if (key == StyleKeys.BORDER_WIDTH) return shapes.borderWidth();
        if (key == StyleKeys.RADIUS) return shapes.radiusMd();
        return null;
    }

    /**
     * Builder for token groups prior to publishing an immutable snapshot.
     */
    public static final class Builder {
        private ThemeColors colors = ThemeColors.builder().build();
        private ThemeShapes shapes = ThemeShapes.builder().build();
        private ThemeTypography typography = ThemeTypography.builder().build();
        private ThemeSpacing spacing = ThemeSpacing.builder().build();

        private Builder() {
        }

        /**
         * Configures colors through the color builder group.
         */
        public Builder colors(Consumer<ThemeColors.Builder> consumer) {
            ThemeColors.Builder builder = colors.toBuilder();
            Objects.requireNonNull(consumer, "consumer").accept(builder);
            colors = builder.build();
            return this;
        }

        /**
         * Sets a prebuilt immutable color token group.
         */
        public Builder colors(ThemeColors value) {
            colors = Objects.requireNonNull(value, "colors");
            return this;
        }

        /**
         * Configures shapes through the shape builder group.
         */
        public Builder shapes(Consumer<ThemeShapes.Builder> consumer) {
            ThemeShapes.Builder builder = shapes.toBuilder();
            Objects.requireNonNull(consumer, "consumer").accept(builder);
            shapes = builder.build();
            return this;
        }

        /**
         * Sets a prebuilt immutable shape token group.
         */
        public Builder shapes(ThemeShapes value) {
            shapes = Objects.requireNonNull(value, "shapes");
            return this;
        }

        /**
         * Configures typography through the typography builder group.
         */
        public Builder typography(Consumer<ThemeTypography.Builder> consumer) {
            ThemeTypography.Builder builder = typography.toBuilder();
            Objects.requireNonNull(consumer, "consumer").accept(builder);
            typography = builder.build();
            return this;
        }

        /**
         * Sets a prebuilt immutable typography token group.
         */
        public Builder typography(ThemeTypography value) {
            typography = Objects.requireNonNull(value, "typography");
            return this;
        }

        /**
         * Configures spacing through the spacing builder group.
         */
        public Builder spacing(Consumer<ThemeSpacing.Builder> consumer) {
            ThemeSpacing.Builder builder = spacing.toBuilder();
            Objects.requireNonNull(consumer, "consumer").accept(builder);
            spacing = builder.build();
            return this;
        }

        /**
         * Sets a prebuilt immutable spacing token group.
         */
        public Builder spacing(ThemeSpacing value) {
            spacing = Objects.requireNonNull(value, "spacing");
            return this;
        }

        /**
         * @return new immutable and active token snapshot
         */
        public ThemeTokens build() {
            return new ThemeTokens(colors, shapes, typography, spacing, NEXT_VERSION.incrementAndGet(), true);
        }
    }

    private record TokenStyle(ThemeTokens owner) implements Style {

        @Override
        public long version() {
            return owner.version;
        }

        @Override
        public <T> T get(StyleKey<T> key, WidgetState state, T fallback) {
            return owner.get(key, state, fallback);
        }
    }
}

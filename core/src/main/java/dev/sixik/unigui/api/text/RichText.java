package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.render.TextureHandle;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/**
 * Immutable rich text composed of styled text runs and optional inline content.
 *
 * <p>{@code RichText} exposes two projections of the same value:</p>
 *
 * <ul>
 *     <li>{@link #spans()} — the full stream of layout atoms, including both {@link TextRun} and {@link InlineContentSpan};</li>
 *     <li>{@link #runs()} — the legacy compatibility projection containing only text runs.</li>
 * </ul>
 *
 * <p>Inline content is not a widget and stores no backend-specific state. It is measured as an
 * atomic span and drawn later via {@link InlineContentRenderer}. For plain-text scenarios you can
 * continue using {@link #plain(String)} and {@link #of(String, FontFace, float)}.</p>
 *
 * <p>When a string originates from XML or a standard {@code text(String)} API, use {@link #resolve(String)}.
 * This method retrieves the active {@link InlineContentResolver} from {@link InlineContentResolvers},
 * allowing external code to plug in markers like {@code {icon:...}} without hardcoding them in widgets.</p>
 *
 * <pre>{@code
 * RichText text = RichText.builder()
 *         .append("Status ")
 *         .icon("status:ok", texture, 10.0f)
 *         .append(" Ready")
 *         .build();
 * }</pre>
 *
 * @see RichTextSpan
 * @see InlineContentSpan
 * @see InlineContentResolvers
 */
@AiDoc(
        summary = "Immutable multi-style rich text model supporting styled runs, fonts, brushes, gradients, and inline content spans.",
        purpose = "Provides a unified, immutable representation of text and embedded inline atoms (icons, badges, images) for UI layout, line wrapping, and rendering.",
        useWhen = {
                "Rendering formatted labels, buttons, tooltips, or chat logs with mixed fonts, sizes, and colors.",
                "Embedding icons, badges, or procedural inline graphics directly into continuous text flows.",
                "Applying multi-stop gradients or custom brushes across text runs."
        },
        criticalRules = {
                "RichText is strictly immutable. Methods like withBrush, withTextStyle, append, and slice return new instances.",
                "Inline content spans participate in line wrapping and alignment but do not receive direct UI input events.",
                "Plain string operations can use RichText.plain(String) or RichText.resolve(String) for automatic icon marker resolution.",
                "String markers like {key:jump} resolve everywhere once their type is registered in InlineMarkers; widgets' text(String) uses RichText.resolve.",
                "Use textRuns() only to read styles; rebuild text with mapTextRuns() or withFont() so inline spans are kept (runs() is deprecated).",
                "Empty results are the shared RichText.EMPTY instance; plain(\"\") does not allocate."
        },
        related = {"TextRun", "RichTextSpan", "InlineContentSpan", "InlineMarkers", "FontFace", "TextBrush", "TextEngine"},
        examples = {
                @AiDoc.Example(
                        title = "Building Rich Text with Text and Inline Icons",
                        order = 10,
                        code = """
                                RichText text = RichText.builder()
                                        .append("Status: ")
                                        .icon("icon:ok", checkTexture)          // 1em, follows the text size
                                        .append(" All systems online", s -> s.color(MutableColor.rgba255(80, 220, 100, 255)))
                                        .build();
                                """),
                @AiDoc.Example(
                        title = "Applying Linear Gradient Across Text",
                        order = 20,
                        code = """
                                RichText gradientTitle = RichText.gradient(
                                        "UniGUI Engine",
                                        Fonts.defaultFace(),
                                        18.0f,
                                        MutableColor.rgba255(255, 100, 100, 255),
                                        MutableColor.rgba255(100, 150, 255, 255),
                                        45.0f
                                );
                                """),
                @AiDoc.Example(
                        title = "Global String Markers",
                        order = 30,
                        code = """
                                InlineMarkers.register("key", (argument, size) -> {
                                    TextureHandle icon = KeyIcons.forBinding(argument);
                                    return icon == null ? null
                                            : InlineContentSpan.sized("key:" + argument, size, InlineContentRenderer.texture(icon))
                                                    .withAlignment(InlineContentAlignment.BASELINE)
                                                    .withMargins(1, 1);
                                });
                                new Label("Hold {key:key.attack} to pan the map.");
                                """)
        })
@WikiPage(
        title = "<key:rich.text.title>",
        slug = "rich-text",
        category = "<key:rich.text.category>",
        summary = "<key:rich.text.summary>",
        order = 10)
@WikiSection(
        title = "<key:rich.text.section.overview.title>",
        markdown = "<key:rich.text.section.overview.body>",
        order = 10)
@WikiSection(
        title = "<key:rich.text.section.spans.title>",
        markdown = "<key:rich.text.section.spans.body>",
        order = 20)
@WikiSection(
        title = "<key:rich.text.section.inline.title>",
        markdown = "<key:rich.text.section.inline.body>",
        order = 30)
@WikiSection(
        title = "<key:rich.text.section.markers.title>",
        markdown = "<key:rich.text.section.markers.body>",
        order = 35)
@WikiSection(
        title = "<key:rich.text.section.brushes.title>",
        markdown = "<key:rich.text.section.brushes.body>",
        order = 40)
@WikiSection(
        title = "<key:rich.text.section.transform.title>",
        markdown = "<key:rich.text.section.transform.body>",
        order = 50)
@WikiSection(
        title = "<key:rich.text.section.builder.title>",
        markdown = "<key:rich.text.section.builder.body>",
        order = 60)
@WikiExample(
        title = "<key:rich.text.example.mixed.title>",
        code = "<key:rich.text.example.mixed.code>",
        order = 10)
@WikiExample(
        title = "<key:rich.text.example.gradient.title>",
        code = "<key:rich.text.example.gradient.code>",
        order = 20)
@WikiExample(
        title = "<key:rich.text.example.scoped.title>",
        code = "<key:rich.text.example.scoped.code>",
        order = 30)
public final class RichText {
    /**
     * Empty rich text. {@link #plain(String)} with an empty string and any factories that leave
     * no spans after normalization return this shared instance, so {@code RichText.plain("")}
     * performs no allocations.
     */
    public static final RichText EMPTY = new RichText(Normalized.of(null));

    private final List<RichTextSpan> spans;
    private final List<TextRun> runs;
    private final String plainText;
    private final boolean hasInlineContent;

    /**
     * Creates rich text from a legacy list of text runs.
     *
     * @param runs text runs; {@code null} and empty runs are ignored
     * @deprecated use {@link #ofSpans(List)} (which also accepts {@code List<TextRun>}) or {@link #builder()}
     */
    @Deprecated
    public RichText(List<TextRun> runs) {
        this(Normalized.of(runs));
    }

    private RichText(Normalized normalized) {
        this.spans = normalized.spans();
        this.runs = normalized.runs();
        this.plainText = normalized.plainText();
        this.hasInlineContent = normalized.hasInlineContent();
    }

    /**
     * Single creation point: normalizes spans and returns {@link #EMPTY} if nothing remains.
     */
    private static RichText create(List<? extends RichTextSpan> spans) {
        Normalized normalized = Normalized.of(spans);
        return normalized.spans().isEmpty() ? EMPTY : new RichText(normalized);
    }

    /**
     * Creates plain rich text with no inline content and no explicit font face.
     *
     * @param text source text
     * @return rich text with a single {@link TextRun}
     */
    @WikiMethod(
            title = "<key:rich.text.method.plain.title>",
            summary = "<key:rich.text.method.plain.summary>",
            order = 10)
    @WikiReturn("<key:rich.text.method.plain.return>")
    public static RichText plain(
            @WikiParameter(name = "text", description = "<key:rich.text.method.plain.text>")
            String text) {
        return create(List.of(new TextRun(text, null, TextRun.DEFAULT_PIXEL_SIZE)));
    }

    /**
     * Parses a string using the current {@link InlineContentResolver}.
     *
     * <p>If no resolver is installed, the result is identical to {@link #plain(String)}. Used by
     * ordinary string-based APIs so a widget can accept a string while the active screen or XML
     * loader decides whether markers should be expanded into inline icons.</p>
     *
     * @param text source string
     * @return resolved rich text
     */
    @WikiMethod(
            title = "<key:rich.text.method.resolve.title>",
            summary = "<key:rich.text.method.resolve.summary>",
            order = 20)
    @WikiReturn("<key:rich.text.method.resolve.return>")
    public static RichText resolve(
            @WikiParameter(name = "text", description = "<key:rich.text.method.resolve.text>")
            String text) {
        return InlineContentResolvers.resolve(text);
    }

    /**
     * Creates rich text from a single text run with the specified font and size.
     *
     * @param text      source text
     * @param font      font face, or {@code null} to let the backend choose its default
     * @param pixelSize text size in UI pixels
     * @return rich text with a single {@link TextRun}
     */
    @WikiMethod(
            title = "<key:rich.text.method.of_font.title>",
            summary = "<key:rich.text.method.of_font.summary>",
            order = 30)
    @WikiReturn("<key:rich.text.method.of_font.return>")
    public static RichText of(
            @WikiParameter(name = "text", description = "<key:rich.text.method.of_font.text>")
            String text,
            @WikiParameter(name = "font", description = "<key:rich.text.method.of_font.font>")
            FontFace font,
            @WikiParameter(name = "pixelSize", description = "<key:rich.text.method.of_font.pixel_size>")
            float pixelSize) {
        return create(List.of(new TextRun(text, font, pixelSize)));
    }

    /**
     * Creates rich text from a single text run with a color.
     *
     * @param text      source text
     * @param font      font face, or {@code null} to let the backend choose its default
     * @param pixelSize text size in UI pixels
     * @param color     run color, or {@code null} to let the renderer use the widget paint
     * @return rich text with a single {@link TextRun}
     */
    @WikiMethod(
            title = "<key:rich.text.method.of_color.title>",
            summary = "<key:rich.text.method.of_color.summary>",
            order = 40)
    @WikiReturn("<key:rich.text.method.of_color.return>")
    public static RichText of(
            @WikiParameter(name = "text", description = "<key:rich.text.method.of_color.text>")
            String text,
            @WikiParameter(name = "font", description = "<key:rich.text.method.of_color.font>")
            FontFace font,
            @WikiParameter(name = "pixelSize", description = "<key:rich.text.method.of_color.pixel_size>")
            float pixelSize,
            @WikiParameter(name = "color", description = "<key:rich.text.method.of_color.color>")
            ColorView color) {
        return create(List.of(new TextRun(text, font, pixelSize, color)));
    }

    /**
     * Creates rich text from a single text run with a brush fill.
     *
     * @param text      source text
     * @param font      font face, or {@code null} to let the backend choose its default
     * @param pixelSize text size in UI pixels
     * @param brush     text brush fill, or {@code null} for regular color
     * @return rich text with a single {@link TextRun}
     */
    @WikiMethod(
            title = "<key:rich.text.method.brushed.title>",
            summary = "<key:rich.text.method.brushed.summary>",
            order = 50)
    @WikiReturn("<key:rich.text.method.brushed.return>")
    public static RichText brushed(
            @WikiParameter(name = "text", description = "<key:rich.text.method.brushed.text>")
            String text,
            @WikiParameter(name = "font", description = "<key:rich.text.method.brushed.font>")
            FontFace font,
            @WikiParameter(name = "pixelSize", description = "<key:rich.text.method.brushed.pixel_size>")
            float pixelSize,
            @WikiParameter(name = "brush", description = "<key:rich.text.method.brushed.brush>")
            TextBrush brush) {
        return create(List.of(new TextRun(text, font, pixelSize, null, brush)));
    }

    /**
     * Creates rich text from a single run with a linear gradient.
     *
     * @param text         source text
     * @param font         font face, or {@code null} to let the backend choose its default
     * @param pixelSize    text size in UI pixels
     * @param startColor   gradient start color
     * @param endColor     gradient end color
     * @param angleDegrees direction angle in degrees
     * @return rich text with a {@link LinearGradientTextBrush}
     */
    @WikiMethod(
            title = "<key:rich.text.method.gradient.title>",
            summary = "<key:rich.text.method.gradient.summary>",
            order = 60)
    @WikiReturn("<key:rich.text.method.gradient.return>")
    public static RichText gradient(
            @WikiParameter(name = "text", description = "<key:rich.text.method.gradient.text>")
            String text,
            @WikiParameter(name = "font", description = "<key:rich.text.method.gradient.font>")
            FontFace font,
            @WikiParameter(name = "pixelSize", description = "<key:rich.text.method.gradient.pixel_size>")
            float pixelSize,
            @WikiParameter(name = "startColor", description = "<key:rich.text.method.gradient.start_color>")
            ColorView startColor,
            @WikiParameter(name = "endColor", description = "<key:rich.text.method.gradient.end_color>")
            ColorView endColor,
            @WikiParameter(name = "angleDegrees", description = "<key:rich.text.method.gradient.angle_degrees>")
            float angleDegrees) {
        return brushed(text, font, pixelSize, TextBrush.linearGradient(startColor, endColor, angleDegrees));
    }

    /**
     * Creates rich text from a full list of layout spans.
     *
     * @param spans text and inline spans
     * @return normalized immutable rich text
     */
    @WikiMethod(
            title = "<key:rich.text.method.of_spans.title>",
            summary = "<key:rich.text.method.of_spans.summary>",
            order = 70)
    @WikiReturn("<key:rich.text.method.of_spans.return>")
    public static RichText ofSpans(
            @WikiParameter(name = "spans", description = "<key:rich.text.method.of_spans.spans>")
            List<? extends RichTextSpan> spans) {
        return create(spans);
    }

    /**
     * @return builder for fluent construction of mixed text and inline content
     */
    @WikiMethod(
            title = "<key:rich.text.method.builder.title>",
            summary = "<key:rich.text.method.builder.summary>",
            order = 80)
    @WikiReturn("<key:rich.text.method.builder.return>")
    public static Builder builder() {
        return new Builder();
    }

    private static TextRun sliceRun(TextRun run, int start, int end) {
        String value = run.text();
        int safeStart = Math.max(0, Math.min(start, value.length()));
        int safeEnd = Math.max(safeStart, Math.min(end, value.length()));
        return new TextRun(
                value.substring(safeStart, safeEnd),
                run.font(),
                run.pixelSize(),
                run.color(),
                run.brush(),
                run.tracking(),
                run.transform(), run.explicitSize());
    }

    /**
     * Compatibility projection containing only text runs.
     *
     * @return immutable list of {@link TextRun}; inline spans are omitted
     * @deprecated the name hides that inline spans are lost. Use {@link #textRuns()} when only runs
     * are needed, {@link #spans()} for the full stream, or {@link #mapTextRuns(UnaryOperator)} to
     * rebuild while preserving inline content.
     */
    @Deprecated
    @WikiMethod(
            title = "<key:rich.text.method.runs.title>",
            summary = "<key:rich.text.method.runs.summary>",
            order = 90)
    @WikiReturn("<key:rich.text.method.runs.return>")
    public List<TextRun> runs() {
        return runs;
    }

    /**
     * Text runs only, excluding inline spans.
     *
     * <p>Suitable for reading styles or for renderers guaranteed to receive plain text
     * ({@link #hasInlineContent()} == {@code false}). To rebuild text without losing icons, use
     * {@link #mapTextRuns(UnaryOperator)}.</p>
     *
     * @return immutable list of {@link TextRun}
     */
    @WikiMethod(
            title = "<key:rich.text.method.text_runs.title>",
            summary = "<key:rich.text.method.text_runs.summary>",
            order = 95)
    @WikiReturn("<key:rich.text.method.text_runs.return>")
    public List<TextRun> textRuns() {
        return runs;
    }

    /**
     * Returns a copy where each text run is replaced by the result of {@code mapper}; inline spans
     * are preserved in place.
     *
     * @param mapper run transformation; a {@code null} result removes the run
     * @return new rich text, or {@code this} if no run changed
     */
    @WikiMethod(
            title = "<key:rich.text.method.map_text_runs.title>",
            summary = "<key:rich.text.method.map_text_runs.summary>",
            order = 97)
    @WikiReturn("<key:rich.text.method.map_text_runs.return>")
    public RichText mapTextRuns(
            @WikiParameter(name = "mapper", description = "<key:rich.text.method.map_text_runs.mapper>")
            UnaryOperator<TextRun> mapper) {
        if (mapper == null || runs.isEmpty()) return this;
        ObjectArrayList<RichTextSpan> updated = new ObjectArrayList<>(spans.size());
        boolean changed = false;
        for (RichTextSpan span : spans) {
            if (span instanceof TextRun run) {
                TextRun mapped = mapper.apply(run);
                changed |= mapped != run;
                if (mapped != null) updated.add(mapped);
            } else {
                updated.add(span);
            }
        }
        return changed ? create(updated) : this;
    }

    /**
     * Returns a copy where all text runs use the specified font; inline spans are preserved.
     *
     * @param font font face, or {@code null} to let the backend choose its default
     * @return new rich text, or {@code this} if the font already matches
     */
    @WikiMethod(
            title = "<key:rich.text.method.with_font.title>",
            summary = "<key:rich.text.method.with_font.summary>",
            order = 155)
    @WikiReturn("<key:rich.text.method.with_font.return>")
    public RichText withFont(
            @WikiParameter(name = "font", description = "<key:rich.text.method.with_font.font>")
            FontFace font) {
        return mapTextRuns(run -> run.withFont(font));
    }

    /**
     * Full stream of layout atoms.
     *
     * @return immutable list of {@link TextRun} and {@link InlineContentSpan}
     */
    @WikiMethod(
            title = "<key:rich.text.method.spans.title>",
            summary = "<key:rich.text.method.spans.summary>",
            order = 100)
    @WikiReturn("<key:rich.text.method.spans.return>")
    public List<RichTextSpan> spans() {
        return spans;
    }

    /**
     * Plain fallback of the entire rich text.
     *
     * @return text runs plus the fallback text of inline spans
     */
    @WikiMethod(
            title = "<key:rich.text.method.plain_text.title>",
            summary = "<key:rich.text.method.plain_text.summary>",
            order = 110)
    @WikiReturn("<key:rich.text.method.plain_text.return>")
    public String plainText() {
        return plainText;
    }

    /**
     * @return {@code true} if the value contains at least one inline span
     */
    @WikiMethod(
            title = "<key:rich.text.method.has_inline_content.title>",
            summary = "<key:rich.text.method.has_inline_content.summary>",
            order = 120)
    @WikiReturn("<key:rich.text.method.has_inline_content.return>")
    public boolean hasInlineContent() {
        return hasInlineContent;
    }

    /**
     * @return {@code true} if no spans remain after normalization
     */
    @WikiMethod(
            title = "<key:rich.text.method.is_empty.title>",
            summary = "<key:rich.text.method.is_empty.summary>",
            order = 130)
    @WikiReturn("<key:rich.text.method.is_empty.return>")
    public boolean isEmpty() {
        return spans.isEmpty();
    }

    /**
     * Returns a copy of rich text where all text runs use the given brush.
     *
     * <p>Inline content spans are kept intact. The run color is preserved and continues to act as a tint.
     * Passing {@code null} clears the brush and restores ordinary solid fill via paint/run color.</p>
     *
     * @param brush new brush for all {@link TextRun} instances
     * @return new immutable rich text value
     */
    @WikiMethod(
            title = "<key:rich.text.method.with_brush.title>",
            summary = "<key:rich.text.method.with_brush.summary>",
            order = 140)
    @WikiReturn("<key:rich.text.method.with_brush.return>")
    public RichText withBrush(
            @WikiParameter(name = "brush", description = "<key:rich.text.method.with_brush.brush>")
            TextBrush brush) {
        if (spans.isEmpty()) return this;
        ObjectArrayList<RichTextSpan> updated = new ObjectArrayList<>(spans.size());
        for (RichTextSpan span : spans) {
            if (span instanceof TextRun run) {
                updated.add(new TextRun(
                        run.text(),
                        run.font(),
                        run.pixelSize(),
                        run.color(),
                        brush,
                        run.tracking(),
                        run.transform(), run.explicitSize()));
            } else {
                updated.add(span);
            }
        }
        return create(updated);
    }

    /**
     * Returns a copy of the text with overridden text run parameters.
     * Inline spans sized in em ({@link InlineContentSpan#scalesWithText()}) are rescaled for the
     * new {@code pixelSize}; all other inline content is kept unchanged.
     *
     * @param pixelSize new text size, or {@code null} to preserve each run's size
     * @param tracking  new tracking, or {@code null} to preserve each run's tracking
     * @param transform new transform, or {@code null} to preserve each run's transform
     * @return updated immutable rich text, or {@code this} if no overrides were provided
     */
    @WikiMethod(
            title = "<key:rich.text.method.with_text_style.title>",
            summary = "<key:rich.text.method.with_text_style.summary>",
            order = 150)
    @WikiReturn("<key:rich.text.method.with_text_style.return>")
    public RichText withTextStyle(
            @WikiParameter(name = "pixelSize", description = "<key:rich.text.method.with_text_style.pixel_size>")
            Float pixelSize,
            @WikiParameter(name = "tracking", description = "<key:rich.text.method.with_text_style.tracking>")
            Float tracking,
            @WikiParameter(name = "transform", description = "<key:rich.text.method.with_text_style.transform>")
            TextTransform transform) {
        return restyle(pixelSize, tracking, transform, false);
    }

    /** Каскад виджета сохраняет размеры, явно заданные отдельным фрагментам. */
    public RichText inheritTextStyle(Float pixelSize, Float tracking, TextTransform transform) {
        return restyle(pixelSize, tracking, transform, true);
    }

    private RichText restyle(Float pixelSize, Float tracking, TextTransform transform, boolean inherit) {
        if (spans.isEmpty() || (pixelSize == null && tracking == null && transform == null)) return this;
        ObjectArrayList<RichTextSpan> updated = new ObjectArrayList<>(spans.size());
        for (RichTextSpan span : spans) {
            if (span instanceof TextRun matchedTextRun1) {
                updated.add(new TextRun(
                        matchedTextRun1.text(),
                        matchedTextRun1.font(),
                        pixelSize == null || inherit && matchedTextRun1.explicitSize() ? matchedTextRun1.pixelSize() : pixelSize,
                        matchedTextRun1.color(),
                        matchedTextRun1.brush(),
                        tracking == null ? matchedTextRun1.tracking() : tracking,
                        transform == null ? matchedTextRun1.transform() : transform, matchedTextRun1.explicitSize()));
            } else if (pixelSize != null && span instanceof InlineContentSpan inline) {
                updated.add(inline.withTextSize(pixelSize));
            } else {
                updated.add(span);
            }
        }
        return create(updated);
    }

    /**
     * Returns a copy of rich text with a linear gradient applied to all text runs.
     */
    @WikiMethod(
            title = "<key:rich.text.method.with_linear_gradient.title>",
            summary = "<key:rich.text.method.with_linear_gradient.summary>",
            order = 160)
    @WikiReturn("<key:rich.text.method.with_linear_gradient.return>")
    public RichText withLinearGradient(
            @WikiParameter(name = "startColor", description = "<key:rich.text.method.with_linear_gradient.start_color>")
            ColorView startColor,
            @WikiParameter(name = "endColor", description = "<key:rich.text.method.with_linear_gradient.end_color>")
            ColorView endColor,
            @WikiParameter(name = "angleDegrees", description = "<key:rich.text.method.with_linear_gradient.angle_degrees>")
            float angleDegrees) {
        return withBrush(TextBrush.linearGradient(startColor, endColor, angleDegrees));
    }

    /**
     * Appends another rich-text value to the end of this one.
     *
     * @param other rich text to append, or {@code null}
     * @return new immutable value; the current instance is unchanged
     */
    @WikiMethod(
            title = "<key:rich.text.method.append.title>",
            summary = "<key:rich.text.method.append.summary>",
            order = 170)
    @WikiReturn("<key:rich.text.method.append.return>")
    public RichText append(
            @WikiParameter(name = "other", description = "<key:rich.text.method.append.other>")
            RichText other) {
        if (other == null || other.isEmpty()) return this;
        List<RichTextSpan> combined = new ObjectArrayList<>(spans.size() + other.spans.size());
        combined.addAll(spans);
        combined.addAll(other.spans);
        return create(combined);
    }

    /**
     * Returns a slice indexed over the plain fallback text.
     *
     * <p>If a slice covers an inline span completely, it is preserved as inline content. If a slice
     * cuts into an inline span's fallback text, that fragment degrades into a regular {@link TextRun}.
     * This preserves consistent plain behavior for search/copy/debug without creating partially
     * clipped draw commands.</p>
     *
     * @param startInclusive inclusive start index
     * @param endExclusive   exclusive end index
     * @return new rich text covering the selected range
     */
    @WikiMethod(
            title = "<key:rich.text.method.slice.title>",
            summary = "<key:rich.text.method.slice.summary>",
            order = 180)
    @WikiReturn("<key:rich.text.method.slice.return>")
    public RichText slice(
            @WikiParameter(name = "startInclusive", description = "<key:rich.text.method.slice.start_inclusive>")
            int startInclusive,
            @WikiParameter(name = "endExclusive", description = "<key:rich.text.method.slice.end_exclusive>")
            int endExclusive) {
        int start = Math.max(0, Math.min(startInclusive, plainText.length()));
        int end = Math.max(start, Math.min(endExclusive, plainText.length()));
        if (start == 0 && end == plainText.length()) return this;
        if (start == end) return RichText.plain("");

        List<RichTextSpan> sliced = new ObjectArrayList<>();
        int spanStart = 0;
        TextRun lastStyle = runs.isEmpty() ? null : runs.get(0);
        for (RichTextSpan span : spans) {
            String fallback = span.fallbackText();
            int spanEnd = spanStart + fallback.length();
            int overlapStart = Math.max(start, spanStart);
            int overlapEnd = Math.min(end, spanEnd);
            if (span instanceof TextRun run) lastStyle = run;
            if (overlapStart < overlapEnd) {
                if (span instanceof TextRun run) {
                    sliced.add(sliceRun(run, overlapStart - spanStart, overlapEnd - spanStart));
                } else if (overlapStart == spanStart && overlapEnd == spanEnd) {
                    sliced.add(span);
                } else {
                    // A partially sliced inline span degrades into text styled after the adjacent run.
                    String fallbackSlice = fallback.substring(overlapStart - spanStart, overlapEnd - spanStart);
                    sliced.add(lastStyle == null
                            ? new TextRun(fallbackSlice, null, TextRun.DEFAULT_PIXEL_SIZE)
                            : lastStyle.withText(fallbackSlice));
                }
            }
            spanStart = spanEnd;
            if (spanStart >= end) break;
        }
        return create(sliced);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        return other instanceof RichText richText && spans.equals(richText.spans);
    }

    @Override
    public int hashCode() {
        return spans.hashCode();
    }

    @Override
    public String toString() {
        return plainText;
    }

    /**
     * Normalization result of a span list: free of {@code null} and empty spans.
     */
    private record Normalized(List<RichTextSpan> spans, List<TextRun> runs, String plainText,
                              boolean hasInlineContent) {
        static Normalized of(List<? extends RichTextSpan> source) {
            ObjectArrayList<RichTextSpan> spans = new ObjectArrayList<>();
            ObjectArrayList<TextRun> runs = new ObjectArrayList<>();
            StringBuilder text = new StringBuilder();
            boolean inline = false;
            if (source != null) {
                for (RichTextSpan span : source) {
                    if (span == null || span.isEmpty()) continue;
                    spans.add(span);
                    text.append(span.fallbackText());
                    if (span instanceof TextRun run) {
                        runs.add(run);
                    } else {
                        inline = true;
                    }
                }
            }
            return new Normalized(Collections.unmodifiableList(spans), Collections.unmodifiableList(runs),
                    text.toString(), inline);
        }
    }

    /**
     * Fluent builder for {@link RichText}.
     *
     * <p>The builder holds the current text-run attributes: font, size, color, brush, tracking, and
     * transform. These are applied to subsequent {@link #append(String)} calls. Inline spans are
     * added as distinct atoms; they only inherit the builder's size when sized in em
     * ({@link InlineContentSpan#scalesWithText()}).</p>
     */
    @AiDoc(
            summary = "Fluent builder for assembling multi-style RichText with text runs and inline content atoms.",
            purpose = "Maintains persistent style attributes (font, size, color, brush, tracking, transform) that apply across chained append() calls, alongside dedicated icon() and inline() helpers.",
            useWhen = {
                    "Constructing formatted text containing multiple colors, fonts, or inline graphic spans.",
                    "Embedding icons or procedural badges into rich text."
            },
            criticalRules = {
                    "Style attributes set on the builder apply only to subsequent append() calls; they do not retroactively alter previously added spans.",
                    "Use append(text, style) or styled(style, body) for a style that should apply to one fragment only; the previous style is restored afterwards.",
                    "Consecutive append() calls with an identical style are merged into one TextRun.",
                    "Inline spans take only the builder size, and only when they are em-sized (icon(id, texture) without a size, or markers without @size).",
                    "appendResolved(String) expands {type:argument} markers using the builder style for the text parts."
            },
            related = {"RichText", "TextRun", "InlineContentSpan", "FontFace"}
    )
    public static final class Builder {
        private final List<RichTextSpan> spans = new ObjectArrayList<>();
        private FontFace font;
        private float pixelSize = TextRun.DEFAULT_PIXEL_SIZE;
        private ColorView color;
        private TextBrush brush;
        private float tracking;
        private TextTransform transform = TextTransform.NONE;

        /**
         * Sets the font face for subsequent text runs.
         *
         * @param font font face, or {@code null}
         * @return this builder
         */
        public Builder font(FontFace font) {
            this.font = font;
            return this;
        }

        /**
         * Sets the pixel size for subsequent text runs.
         *
         * @param pixelSize size in UI pixels
         * @return this builder
         */
        public Builder size(float pixelSize) {
            this.pixelSize = pixelSize;
            return this;
        }

        /**
         * Sets the color for subsequent text runs.
         *
         * @param color color, or {@code null} to let the renderer use the widget paint
         * @return this builder
         */
        public Builder color(ColorView color) {
            this.color = color;
            return this;
        }

        /**
         * Sets the brush fill for subsequent text runs.
         *
         * <p>The run color remains as a tint: the final color multiplies paint color, run color, and brush color.</p>
         *
         * @param brush brush, or {@code null} to use a regular solid fill
         * @return this builder
         */
        public Builder brush(TextBrush brush) {
            this.brush = brush;
            return this;
        }

        /**
         * Sets a linear gradient for subsequent text runs.
         *
         * @param startColor   gradient start color
         * @param endColor     gradient end color
         * @param angleDegrees direction angle in degrees
         * @return this builder
         */
        public Builder linearGradient(ColorView startColor, ColorView endColor, float angleDegrees) {
            return brush(TextBrush.linearGradient(startColor, endColor, angleDegrees));
        }

        /**
         * Clears the brush and restores regular solid fill via paint/run color.
         *
         * @return this builder
         */
        public Builder clearBrush() {
            return brush(null);
        }

        /**
         * Sets additional tracking for subsequent text runs.
         *
         * @param tracking extra spacing between glyphs in UI pixels
         * @return this builder
         */
        public Builder tracking(float tracking) {
            this.tracking = Float.isFinite(tracking) ? Math.max(0.0f, tracking) : 0.0f;
            return this;
        }

        /**
         * Sets the text transform for subsequent text runs.
         *
         * @param transform text transform, or {@code null} for {@link TextTransform#NONE}
         * @return this builder
         */
        public Builder transform(TextTransform transform) {
            this.transform = transform == null ? TextTransform.NONE : transform;
            return this;
        }

        /**
         * Enables uppercase transformation for subsequent text runs.
         *
         * @return this builder
         */
        public Builder uppercase() {
            return transform(TextTransform.UPPERCASE);
        }

        /**
         * Appends a text run using the builder's current parameters.
         *
         * @param text run text
         * @return this builder
         */
        public Builder append(String text) {
            TextRun run = new TextRun(text, font, pixelSize, color, brush, tracking, transform);
            if (run.isEmpty()) return this;
            // Consecutive append() calls with identical styles are merged into one run to reduce draw calls and spans.
            int last = spans.size() - 1;
            if (last >= 0 && spans.get(last) instanceof TextRun previous && previous.hasSameStyle(run)) {
                spans.set(last, previous.withText(previous.text() + run.text()));
            } else {
                spans.add(run);
            }
            return this;
        }

        /**
         * Appends text with a style applied only to that fragment.
         *
         * <pre>{@code
         * RichText.builder()
         *         .append("HP: ")
         *         .append("20", s -> s.color(RED).size(12))
         *         .append(" / 20")   // builder's previous style again
         *         .build();
         * }</pre>
         *
         * @param text  run text
         * @param style style adjustments (font, size, color, brush, tracking, transform) on top of the current style
         * @return this builder
         */
        public Builder append(String text, Consumer<Builder> style) {
            return styled(style, builder -> builder.append(text));
        }

        /**
         * Executes {@code body} with style modified by {@code style}, then restores the previous style.
         *
         * <pre>{@code
         * builder.styled(s -> s.color(GOLD), b -> b
         *         .append("Reward: ")
         *         .icon("coin", coinTexture)
         *         .append(" 50"));
         * }</pre>
         *
         * @param style style adjustments on top of the current style; {@code null} leaves it unchanged
         * @param body  content added under the temporary style
         * @return this builder
         */
        public Builder styled(Consumer<Builder> style, Consumer<Builder> body) {
            FontFace savedFont = font;
            float savedSize = pixelSize;
            ColorView savedColor = color;
            TextBrush savedBrush = brush;
            float savedTracking = tracking;
            TextTransform savedTransform = transform;
            try {
                if (style != null) style.accept(this);
                if (body != null) body.accept(this);
            } finally {
                font = savedFont;
                pixelSize = savedSize;
                color = savedColor;
                brush = savedBrush;
                tracking = savedTracking;
                transform = savedTransform;
            }
            return this;
        }

        /**
         * Appends all spans from another {@link RichText}.
         *
         * @param text rich text, or {@code null}
         * @return this builder
         */
        public Builder append(RichText text) {
            if (text != null) spans.addAll(text.spans);
            return this;
        }

        /**
         * Appends a string after expanding inline markers ({@code {icon:...}}, {@code {key:...}}, and
         * other types from {@link InlineMarkers}) via {@link RichText#resolve(String)}.
         *
         * <p>Text parts receive the builder's current style; em-sized icons inherit the current size.</p>
         *
         * @param text string containing markers
         * @return this builder
         */
        public Builder appendResolved(String text) {
            for (RichTextSpan span : RichText.resolve(text).spans()) {
                if (span instanceof TextRun run) {
                    append(run.text());
                } else if (span instanceof InlineContentSpan inline) {
                    appendInline(inline);
                }
            }
            return this;
        }

        /**
         * Appends a prebuilt inline span.
         *
         * <p>An em-sized span is rescaled to match the builder's current size.</p>
         *
         * @param span inline span, or {@code null}
         * @return this builder
         */
        public Builder appendInline(InlineContentSpan span) {
            if (span != null && !span.isEmpty()) spans.add(span.withTextSize(pixelSize));
            return this;
        }

        /**
         * Appends a prebuilt inline span; alias for {@link #appendInline(InlineContentSpan)}.
         *
         * <pre>{@code
         * builder.inline(InlineContentSpan.em("key:jump", 1.0f, 1.0f, 10.0f, InlineContentRenderer.texture(keyTexture))
         *         .withAlignment(InlineContentAlignment.BASELINE)
         *         .withMargins(1.0f, 1.0f));
         * }</pre>
         *
         * @param span inline span, or {@code null}
         * @return this builder
         */
        public Builder inline(InlineContentSpan span) {
            return appendInline(span);
        }

        /**
         * Appends a custom inline-content renderer.
         *
         * @param id           stable span id for debugging/diagnostics
         * @param fallbackText plain fallback for search/copy/debug
         * @param width        inline content width in UI pixels
         * @param height       inline content height in UI pixels
         * @param alignment    vertical alignment within the line
         * @param renderer     renderer receiving final bounds after layout
         * @return this builder
         */
        public Builder inline(String id, String fallbackText, float width, float height,
                              InlineContentAlignment alignment, InlineContentRenderer renderer) {
            return appendInline(new InlineContentSpan(id, fallbackText, width, height, alignment, renderer));
        }

        /**
         * Appends a custom inline-content renderer with center alignment.
         *
         * @param id           stable span id
         * @param fallbackText plain fallback
         * @param width        width in UI pixels
         * @param height       height in UI pixels
         * @param renderer     inline content renderer
         * @return this builder
         */
        public Builder inline(String id, String fallbackText, float width, float height,
                              InlineContentRenderer renderer) {
            return inline(id, fallbackText, width, height, InlineContentAlignment.CENTER, renderer);
        }

        /**
         * Appends a custom inline-content renderer with the default object replacement fallback.
         *
         * @param id       stable span id
         * @param width    width in UI pixels
         * @param height   height in UI pixels
         * @param renderer inline content renderer
         * @return this builder
         */
        public Builder inline(String id, float width, float height, InlineContentRenderer renderer) {
            return inline(id, InlineContentSpan.DEFAULT_FALLBACK_TEXT, width, height, renderer);
        }

        /**
         * Appends a square texture icon sized to the current text (1em).
         *
         * <p>The icon takes the builder's current size and is rescaled in
         * {@link RichText#withTextStyle(Float, Float, TextTransform)}, growing together with the font.
         * Texture colors are preserved; to tint with the text color, use
         * {@link #icon(String, TextureHandle, float, float, boolean)} or {@link #inline(InlineContentSpan)}.</p>
         *
         * @param id      stable content id
         * @param texture texture handle to render
         * @return this builder
         */
        public Builder icon(String id, TextureHandle texture) {
            return appendInline(InlineContentSpan.em(id, 1.0f, 1.0f, pixelSize, InlineContentRenderer.texture(texture)));
        }

        /**
         * Appends a square texture icon with an absolute pixel size.
         *
         * @param id      stable span id
         * @param texture texture handle to render
         * @param size    width and height in UI pixels
         * @return this builder
         */
        public Builder icon(String id, TextureHandle texture, float size) {
            return icon(id, texture, size, size);
        }

        /**
         * Appends a texture icon of arbitrary absolute size without text-color tinting.
         *
         * <p>If the texture is missing, the span still participates in layout but draws nothing.</p>
         *
         * @param id      stable span id
         * @param texture texture handle to render
         * @param width   width in UI pixels
         * @param height  height in UI pixels
         * @return this builder
         */
        public Builder icon(String id, TextureHandle texture, float width, float height) {
            return icon(id, texture, width, height, false);
        }

        /**
         * Appends a texture icon of arbitrary absolute size.
         *
         * @param id      stable span id
         * @param texture texture handle to render
         * @param width   width in UI pixels
         * @param height  height in UI pixels
         * @param tint    {@code true} to multiply the texture by the text color (monochrome glyph icons),
         *                {@code false} to preserve original texture colors
         * @return this builder
         */
        public Builder icon(String id, TextureHandle texture, float width, float height, boolean tint) {
            return appendInline(InlineContentSpan.of(id, width, height, InlineContentRenderer.texture(texture, tint)));
        }

        /**
         * Builds the immutable rich text.
         *
         * @return new {@link RichText}
         */
        public RichText build() {
            return create(spans);
        }
    }
}

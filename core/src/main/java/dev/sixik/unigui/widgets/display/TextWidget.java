package dev.sixik.unigui.widgets.display;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.layout.Alignment;
import dev.sixik.unigui.api.layout.EdgeInsets;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.layout.LayoutSize;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.*;
import dev.sixik.unigui.api.text.*;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.impl.widget.TextStyle;
import dev.sixik.unigui.widgets.containers.SurfaceWidget;
import dev.sixik.unigui.api.style.StylePart;
import dev.sixik.unigui.api.style.StyleKey;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;

import java.util.List;
import java.util.Objects;

@AiDoc(
        summary = "Base widget for text rendering components supporting plain strings, RichText, fonts, colors, and gradients.",
        purpose = "Provides shared font selection, text measurement, color brushes, and gradient styling for text widgets.",
        useWhen = {
                "Base class for custom text rendering components.",
                "Applying common text styling (fonts, size, gradients) across text views."
        },
        criticalRules = {
                "Supports both plain text String and styled RichText models.",
                "Automatically invalidates layout on font or content changes."
        },
        related = {"Label", "Text", "TextBlock", "RichTextView", "FontFace"})
@WikiPage(
        title = "<key:text.widget.title>",
        slug = "text-widget",
        category = "<key:core.widgets.display.category>",
        summary = "<key:text.widget.summary>",
        order = 10)
@WikiSection(
        title = "<key:text.widget.section.overview.title>",
        markdown = "<key:text.widget.section.overview.body>",
        order = 10)
@WikiExample(
        title = "<key:text.widget.example.basic.title>",
        code = "<key:text.widget.example.basic.code>",
        order = 10)
@XamlWidget("TextWidget")
public class TextWidget extends SurfaceWidget<TextWidget> implements FontTarget, StylePart.Preview {
    private WidgetState previewState;

    @Override
    public void previewStyleState(WidgetState state) {
        if (previewState == state) return;
        previewState = state;
        invalidateStyleState();
    }

    @Override
    protected WidgetState styleState() {
        return previewState == null ? super.styleState() : previewState;
    }

    public static final String STYLE_TYPE = dev.sixik.unigui.api.style.StyleIds.Widget.TEXT_WIDGET;

    private final TextStyle textStyle = new TextStyle();
    private final MutableColor color = new MutableColor(1, 1, 1, 1);
    private ColorView renderedColor = color;
    private boolean colorDeclared;
    private Float declaredSize;
    private FontFace declaredFont;
    private String text = "";
    private RichText sourceText = RichText.EMPTY;
    private RichText richText = RichText.EMPTY;
    private RichText preparedText = RichText.EMPTY;
    private boolean wrap = true;
    private TextOverflowMode overflowMode = TextOverflowMode.VISIBLE;
    private RichText ellipsisCacheSource;
    private Object ellipsisCacheBackend;
    private float ellipsisCacheWidth = Float.NaN;
    private RichText ellipsisCacheResult;
    private float marqueeSpeed = 24.0f;
    private float marqueeGap = 24.0f;
    private float marqueeOffset;
    private boolean marqueeActive;
    private RichText wrappedCacheText;
    private Object wrappedCacheBackend;
    private float wrappedCacheWidth = Float.NaN;
    private List<RichText> wrappedCacheLines = List.of();

    public TextWidget() {
        color.onChanged(this::declareColor);
    }

    private void declareColor() {
        colorDeclared = true;
        invalidateSurfaceStyle();
    }

    public TextWidget(String text) {
        this();
        text(text);
    }

    /**
     * Обрезает однострочный текст под {@code availableWidth} и добавляет {@code ...}.
     *
     * <p>Пусть {@code fit} - число символов, помещающихся без многоточия, а {@code withDots} - число
     * символов, после которых помещается и {@code ...}. Остаётся {@code min(fit - 1, withDots)} символов:
     * на один меньше, чем просто влезло бы, и всегда с запасом под точки. Хвостовые пробелы перед
     * многоточием убираются.</p>
     */
    private static RichText ellipsize(RenderContext context, RichText source, float availableWidth) {
        String plain = source.plainText();
        int length = plain.length();
        int fit = largestPrefix(context, source, length, availableWidth, false);
        int withDots = largestPrefix(context, source, length, availableWidth, true);
        int keep = Math.max(0, Math.min(fit - 1, withDots));
        while (keep > 0 && Character.isWhitespace(plain.charAt(keep - 1))) keep--;
        if (keep > 0 && Character.isHighSurrogate(plain.charAt(keep - 1))) keep--;

        return appendEllipsis(source, source.slice(0, keep));
    }

    private static RichText appendEllipsis(RichText source, RichText head) {
        TextRun style = null;
        for (TextRun run : head.textRuns()) style = run;
        if (style == null) {
            for (TextRun run : source.textRuns()) {
                style = run;
                break;
            }
        }
        // Текст из одних inline-span'ов: иконки сохраняются, точки рисуются стилем по умолчанию.
        if (style == null) return head.append(RichText.plain("..."));
        return head.append(RichText.ofSpans(List.of(style.withText("..."))));
    }

    /**
     * Наибольшее число символов префикса (с необязательным суффиксом), чья ширина не больше {@code limit}.
     */
    private static int largestPrefix(RenderContext context, RichText source, int length, float limit, boolean withDots) {
        int low = 0;
        int high = length;
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            RichText candidate = source.slice(0, mid);
            if (withDots) candidate = appendEllipsis(source, candidate);
            if (TextEngine.measureLineWidth(context, candidate) <= limit) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return low;
    }

    private static String normalize(String text) {
        return text == null ? "" : text;
    }

    private static float effectiveScale(float scale) {
        return Float.isFinite(scale) && Math.abs(scale) > 0.0001f ? Math.abs(scale) : 1.0f;
    }

    public String text() {
        return text;
    }

    @XamlProperty(value = "text", category = "Content", defaultValue = "", description = "Plain text content displayed by the widget.")
    @WikiMethod(
            title = "<key:text.widget.method.text.title>",
            summary = "<key:text.widget.method.text.summary>")
    public TextWidget text(String text) {
        String normalized = normalize(text);
        sourceText = RichText.resolve(normalized);
        RichText normalizedRichText = withDeclaredFont(sourceText);
        if (this.text.equals(normalized) && Objects.equals(this.richText, normalizedRichText)) return this;
        this.text = normalized;
        this.richText = normalizedRichText;
        preparedText = null;
        clearWrapCache();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    public RichText richText() {
        return richText;
    }

    /** Исходные фрагменты до подстановки шрифта и размера виджета. */
    public RichText sourceText() {
        return sourceText;
    }

    @WikiMethod(
            title = "<key:text.widget.method.rich_text.title>",
            summary = "<key:text.widget.method.rich_text.summary>")
    public TextWidget richText(RichText richText) {
        sourceText = richText == null ? RichText.EMPTY : richText;
        RichText normalized = withDeclaredFont(sourceText);
        if (Objects.equals(this.richText, normalized)) return this;
        this.richText = normalized;
        this.text = normalized.plainText();
        preparedText = null;
        clearWrapCache();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * Selects a face for the current plain text while preserving the normal TextWidget API.
     */
    @WikiMethod(
            title = "<key:text.widget.method.font.title>",
            summary = "<key:text.widget.method.font.summary>")
    public TextWidget font(FontFace font, float pixelSize) {
        boolean changed = declaredFont != font;
        declaredFont = font;
        return setSize(pixelSize, changed);
    }

    @Override
    public FontFace fontFace() {
        return declaredFont;
    }

    @Override
    public void styleFontResolver(java.util.function.Function<String, FontFace> resolver) {
        textStyle.fontResolver(resolver);
        invalidateSurfaceStyle();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    @Override
    public void fontFace(FontFace face) {
        if (declaredFont == face) return;
        declaredFont = face;
        invalidateSurfaceStyle();
        restyle(withDeclaredFont(sourceText));
    }

    /** Размер экземпляра без временных значений темы и состояний. */
    public float fontSize() {
        return declaredSize == null ? TextRun.DEFAULT_PIXEL_SIZE : declaredSize;
    }

    @XamlProperty(value = "fontSize", category = "Appearance", defaultValue = "9", description = "Text size in UI pixels.")
    public TextWidget fontSize(float pixelSize) {
        return setSize(pixelSize, false);
    }

    private TextWidget setSize(float pixelSize, boolean fontChanged) {
        float size = Float.isFinite(pixelSize) ? Math.max(1, pixelSize) : TextRun.DEFAULT_PIXEL_SIZE;
        if (!fontChanged && declaredSize != null && declaredSize == size) return this;
        declaredSize = size;
        invalidateSurfaceStyle();
        return restyle(withDeclaredFont(sourceText));
    }

    private RichText withDeclaredFont(RichText source) {
        if (declaredFont != null) {
            source = source.mapTextRuns(run -> run.font() == null ? run.withFont(declaredFont) : run);
        }
        return declaredSize == null ? source : source.inheritTextStyle(declaredSize, null, null);
    }

    private TextWidget restyle(RichText styled) {
        richText = styled;
        preparedText = null;
        clearWrapCache();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * Применяет brush-заливку ко всем текстовым run'ам текущего rich text.
     *
     * @param brush brush или {@code null}, чтобы вернуть обычную solid-заливку
     * @return этот widget для fluent-настройки
     */
    @WikiMethod(
            title = "<key:text.widget.method.text_brush.title>",
            summary = "<key:text.widget.method.text_brush.summary>")
    public TextWidget textBrush(TextBrush brush) {
        sourceText = sourceText.withBrush(brush);
        return restyle(withDeclaredFont(sourceText));
    }

    /**
     * Применяет brush-заливку из XML/XAML-строки.
     *
     * <p>Примеры: {@code solid(#FFFFFF)}, {@code #FFFFFF},
     * {@code linear-gradient(#60D8FF, #F7C45A, 35)} или {@code none}.</p>
     *
     * @param expression строковое описание brush'а
     * @return этот widget для fluent-настройки
     */
    @XamlProperty(value = "textBrush", category = "Appearance", defaultValue = "none",
            description = "Text brush expression: solid(#RRGGBB) or linear-gradient(#RRGGBB, #RRGGBB, angle).")
    public TextWidget textBrushExpression(String expression) {
        return textBrush(TextBrush.parse(expression));
    }

    /**
     * Применяет линейный градиент ко всем текстовым run'ам текущего rich text.
     *
     * @param startColor   цвет начала градиента
     * @param endColor     цвет конца градиента
     * @param angleDegrees угол направления в градусах
     * @return этот widget для fluent-настройки
     */
    @WikiMethod(
            title = "<key:text.widget.method.text_gradient.title>",
            summary = "<key:text.widget.method.text_gradient.summary>")
    public TextWidget textGradient(ColorView startColor, ColorView endColor, float angleDegrees) {
        return textBrush(TextBrush.linearGradient(startColor, endColor, angleDegrees));
    }

    /**
     * Сбрасывает brush-заливку текста.
     *
     * @return этот widget для fluent-настройки
     */
    public TextWidget clearTextBrush() {
        return textBrush(null);
    }

    public Alignment textAlignment() {
        return textHorizontalAlignment();
    }

    public TextWidget textAlignment(Alignment alignment) {
        layoutStyle().horizontalAlignment(alignment);
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    public MutableColor color() {
        return color;
    }

    @XamlProperty(value = "color", category = "Appearance", defaultValue = "#FFFFFFFF", description = "Text color parsed from XML color syntax.")
    public TextWidget color(ColorView color) {
        if (color != null) {
            this.color.set(color);
            if (!colorDeclared) declareColor();
        }
        return this;
    }

    public boolean wrap() {
        return wrap;
    }

    @XamlProperty(value = "wrap", category = "Content", defaultValue = "true", description = "Whether text wraps within available width.")
    public TextWidget wrap(boolean wrap) {
        if (this.wrap == wrap) return this;
        this.wrap = wrap;
        preparedText = null;
        clearWrapCache();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    public TextWidget wrapText() {
        return wrap(true);
    }

    public TextWidget noWrap() {
        return wrap(false);
    }

    public TextOverflowMode overflowMode() {
        return overflowMode;
    }

    @XamlProperty(value = "overflowMode", category = "Content", defaultValue = "visible", description = "How text behaves when it exceeds its layout bounds.")
    public TextWidget overflowMode(TextOverflowMode overflowMode) {
        TextOverflowMode normalized = overflowMode == null ? TextOverflowMode.VISIBLE : overflowMode;
        if (this.overflowMode == normalized) return this;
        this.overflowMode = normalized;
        marqueeOffset = 0.0f;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    public TextWidget clipOverflow() {
        return overflowMode(TextOverflowMode.CLIP);
    }

    public TextWidget shrinkToFit() {
        return overflowMode(TextOverflowMode.SHRINK_TO_FIT);
    }

    public TextWidget marqueeOnHover() {
        return overflowMode(TextOverflowMode.MARQUEE_ON_HOVER);
    }

    public float marqueeSpeed() {
        return marqueeSpeed;
    }

    @XamlProperty(value = "marqueeSpeed", category = "Content", defaultValue = "24", description = "Marquee scroll speed in pixels per second.")
    public TextWidget marqueeSpeed(float marqueeSpeed) {
        float normalized = Float.isFinite(marqueeSpeed) ? Math.max(0.0f, marqueeSpeed) : 24.0f;
        if (this.marqueeSpeed == normalized) return this;
        this.marqueeSpeed = normalized;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    public float hoverScrollSpeed() {
        return marqueeSpeed();
    }

    public TextWidget hoverScrollSpeed(float pixelsPerSecond) {
        return marqueeSpeed(pixelsPerSecond);
    }

    public boolean marqueeActive() {
        return marqueeActive;
    }

    public TextWidget marqueeActive(boolean marqueeActive) {
        if (this.marqueeActive == marqueeActive) return this;
        this.marqueeActive = marqueeActive;
        if (!marqueeActive) {
            marqueeOffset = 0.0f;
        }
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    public float marqueeGap() {
        return marqueeGap;
    }

    @XamlProperty(value = "marqueeGap", category = "Content", defaultValue = "24", description = "Gap between repeated marquee text runs.")
    public TextWidget marqueeGap(float marqueeGap) {
        float normalized = Math.max(0.0f, marqueeGap);
        if (this.marqueeGap == normalized) return this;
        this.marqueeGap = normalized;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    public TextWidget background(float r, float g, float b, float a) {
        return background(MutableColor.rgba(r, g, b, a));
    }

    public TextWidget border(ColorView color, float width) {
        return border(color).borderWidth(width);
    }

    public TextWidget border(float r, float g, float b, float a) {
        return border(MutableColor.rgba(r, g, b, a));
    }

    public TextWidget border(float r, float g, float b, float a, float width) {
        return border(r, g, b, a).borderWidth(width);
    }

    @Override
    protected <S> S instanceStyleValue(StyleKey<S> key, WidgetState state) {
        if (key.equals(StyleKeys.TEXT_FONT) && declaredFont != null) return key.type().cast(declaredFont.id());
        if (key.equals(StyleKeys.TEXT_COLOR) && colorDeclared) return key.type().cast(color);
        if (key.equals(StyleKeys.TEXT_SIZE)) return key.type().cast(declaredSize);
        return super.instanceStyleValue(key, state);
    }

    @Override
    protected void applyTheme() {
        if (updateSurfaceStyle()) {
            renderedColor = styleValue(StyleKeys.TEXT_COLOR, color);
            if (textStyle.resolve(this)) {
                preparedText = null;
                clearWrapCache();
            }
        }
        if (preparedText == null) preparedText = textStyle.apply(sourceText);
    }

    /** Текст, который используют измерение, перенос строк и отрисовка. */
    public RichText renderedRichText() {
        applyTheme();
        return preparedText;
    }

    @Override
    public void measure(LayoutContext context) {
        if (visibility() == dev.sixik.unigui.api.widget.Visibility.COLLAPSED) {
            setDesiredSize(0.0f, 0.0f);
            return;
        }
        EdgeInsets padding = layoutStyle().padding();
        applyTheme();
        float width = resolveDesiredWidth(context, intrinsicTextWidth() + padding.horizontal());
        float height = measuredTextHeight(Math.max(0, width - padding.horizontal())) + padding.vertical();
        setDesiredSize(width, resolveDesiredHeight(context, height));
    }

    @Override
    public LayoutSize minContentSize() {
        return minimumTextSize();
    }

    @Override
    public LayoutSize minContentSize(LayoutContext context) {
        return minimumTextSize();
    }

    @Override
    public LayoutSize maxContentSize() {
        if (visibility() == Visibility.COLLAPSED) return LayoutSize.ZERO;
        applyTheme();
        EdgeInsets padding = layoutStyle().padding();
        return LayoutSize.of(intrinsicTextWidth() + padding.horizontal(),
                measuredTextHeight(Float.POSITIVE_INFINITY) + padding.vertical());
    }

    @Override
    public LayoutSize maxContentSize(LayoutContext context) {
        return maxContentSize();
    }

    private LayoutSize minimumTextSize() {
        if (visibility() == Visibility.COLLAPSED) {
            return LayoutSize.ZERO;
        }
        EdgeInsets padding = layoutStyle().padding();
        float minWidth = TextEngine.minContentWidth(renderedRichText());
        float height = measuredTextHeight(minWidth)
                + padding.vertical();
        return LayoutSize.of(minWidth + padding.horizontal(), height);
    }

    @Override
    public float contentBaseline() {
        RichText text = renderedRichText();
        if (text == null || text.isEmpty()) {
            return Float.NaN;
        }
        for (RichTextSpan span : text.spans()) {
            if (span instanceof TextRun run && run.font() != null && run.pixelSize() > 0.0f) {
                return layoutStyle().padding().top() + run.font().metrics(run.pixelSize()).ascent();
            }
        }
        return Float.NaN;
    }

    @Override
    protected void paintContent(DrawScope draw) {
        if (!text.isEmpty()) renderText(draw);
    }

    private void renderText(DrawScope draw) {
        RenderContext context = draw.context();
        EdgeInsets padding = layoutStyle().padding();
        float x = layoutBounds().x() + padding.left();
        float y = layoutBounds().y() + padding.top();
        float width = Math.max(0, layoutBounds().width() - padding.horizontal());
        float height = Math.max(0, layoutBounds().height() - padding.vertical());
        boolean shrink = overflowMode == TextOverflowMode.SHRINK_TO_FIT;
        boolean marquee = overflowMode == TextOverflowMode.MARQUEE_ON_HOVER;
        boolean ellipsis = overflowMode == TextOverflowMode.ELLIPSIS;
        float naturalWidth = !wrap || shrink || marquee ? TextEngine.measureLineWidth(context, preparedText) : 0;
        boolean scroll = marquee && naturalWidth > width;
        boolean truncate = ellipsis && !wrap && naturalWidth > width + 0.01f;
        boolean clipContent = shrink || scroll || truncate;
        boolean clipBounds = overflowMode == TextOverflowMode.CLIP || (wrap && ellipsis);
        if (clipContent) draw.pushTextClip(x, y, width, height);
        else if (clipBounds) draw.pushTextClip(layoutBounds().x(), layoutBounds().y(),
                layoutBounds().width(), layoutBounds().height());
        try {
            Paint paint = textStyle.fill(renderedColor);
            if (wrap && !clipContent) {
                drawWrapped(draw, x, y, width, height, paint);
                return;
            }
            RichText line = truncate ? cachedEllipsis(context, preparedText, width) : preparedText;
            float lineHeight = TextEngine.measureTextHeight(context, line);
            float lineWidth = truncate ? TextEngine.measureLineWidth(context, line) : naturalWidth;
            float scale = shrink && lineWidth > width && width > 0 ? width / lineWidth : 1;
            float shownHeight = Math.min(height, lineHeight * scale);
            float drawY = TextEngine.alignedStart(y, height, shownHeight, textVerticalAlignment());
            if (scroll) {
                float period = Math.max(1, lineWidth + marqueeGap);
                boolean active = hovered() || marqueeActive;
                float start = active ? x - marqueeOffset % period : x;
                TextEngine.drawInline(draw, line, start, drawY, lineWidth, shownHeight, paint);
                if (active) TextEngine.drawInline(draw, line, start + period, drawY, lineWidth, shownHeight, paint);
            } else {
                float shownWidth = shrink ? lineWidth * scale : Math.min(width, lineWidth);
                float drawX = TextEngine.alignedStart(x, width, shownWidth, textHorizontalAlignment());
                DrawScope target = draw.scaledAt(drawX, drawY, scale);
                TextEngine.drawInline(target, line, drawX, drawY, shrink ? lineWidth : shownWidth,
                        shrink ? lineHeight : shownHeight, paint);
            }
        } finally {
            if (clipContent || clipBounds) draw.popClip();
        }
    }

    private void drawWrapped(DrawScope draw, float x, float y, float width, float height, Paint paint) {
        RenderContext context = draw.context();
        width /= effectiveScale(transform().scale().x());
        height /= effectiveScale(transform().scale().y());
        if (width <= 0 || height <= 0) return;
        List<RichText> lines = cachedWrappedLines(context, width);
        float startY = TextEngine.alignedStart(y, height, TextEngine.linesHeight(context, lines), textVerticalAlignment());
        // Positional brushes span all visible lines. Only these need a bounds pass before drawing.
        boolean needsBounds = lines.size() > 1 && overflowMode != TextOverflowMode.MARQUEE_ON_HOVER
                && TextEngine.usesPositionalBrush(preparedText);
        boolean brushScope = false;
        try {
            for (int pass = needsBounds ? 0 : 1; pass <= 1; pass++) {
                float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
                float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
                float lineY = startY;
                for (int i = 0; i < lines.size() && lineY < y + height; i++) {
                    RichText line = lines.get(i);
                    float lineHeight = TextEngine.lineHeight(context, line);
                    if (!line.isEmpty()) {
                        float w = Math.min(width, TextEngine.measureLineWidth(context, line));
                        float h = Math.min(lineHeight, TextEngine.measureTextHeight(context, line));
                        float left = TextEngine.alignedStart(x, width, w, textHorizontalAlignment());
                        float top = TextEngine.alignedStart(lineY, lineHeight, h, Alignment.CENTER);
                        if (pass == 0) {
                            minX = Math.min(minX, left);
                            minY = Math.min(minY, top);
                            maxX = Math.max(maxX, left + w);
                            maxY = Math.max(maxY, top + h);
                        } else {
                            TextEngine.drawInline(draw, line, left, top, w, h, paint);
                        }
                    }
                    lineY += lineHeight;
                }
                if (pass == 0 && minX <= maxX && minY <= maxY) {
                    context.pushTextBrushBounds(minX, minY, maxX - minX, maxY - minY);
                    brushScope = true;
                }
            }
        } finally {
            if (brushScope) context.popTextBrushBounds();
        }
    }

    @Override
    public void tick(FrameContext frame) {
        super.tick(frame);
        boolean activeMarquee = hovered() || marqueeActive;
        if (overflowMode != TextOverflowMode.MARQUEE_ON_HOVER || !activeMarquee || text.isEmpty()) {
            if (marqueeOffset != 0.0f) {
                marqueeOffset = 0.0f;
                invalidate(InvalidationFlags.VISUAL);
            }
            return;
        }

        applyTheme();
        float textWidth = intrinsicTextWidth();
        if (textWidth <= Math.max(0.0f, layoutBounds().width() - layoutStyle().padding().horizontal())) {
            if (marqueeOffset != 0.0f) {
                marqueeOffset = 0.0f;
                invalidate(InvalidationFlags.VISUAL);
            }
            return;
        }

        float deltaSeconds = frame == null || frame.deltaSeconds() <= 0.0f ? 1.0f / 60.0f : frame.deltaSeconds();
        marqueeOffset += marqueeSpeed * deltaSeconds;
        float period = Math.max(1.0f, textWidth + marqueeGap);
        if (marqueeOffset >= period) {
            marqueeOffset %= period;
        }
        invalidate(InvalidationFlags.VISUAL);
    }

    protected Alignment textVerticalAlignment() {
        return Alignment.CENTER;
    }

    protected Alignment textHorizontalAlignment() {
        Alignment alignment = layoutStyle().horizontalAlignment();
        return alignment == Alignment.STRETCH ? Alignment.START : alignment;
    }

    private RichText cachedEllipsis(RenderContext context, RichText source, float availableWidth) {
        Object backend = context == null ? null : context.backend();
        if (Objects.equals(ellipsisCacheSource, source)
                && ellipsisCacheBackend == backend
                && Float.compare(ellipsisCacheWidth, availableWidth) == 0
                && ellipsisCacheResult != null) {
            return ellipsisCacheResult;
        }
        ellipsisCacheSource = source;
        ellipsisCacheBackend = backend;
        ellipsisCacheWidth = availableWidth;
        ellipsisCacheResult = ellipsize(context, source, availableWidth);
        return ellipsisCacheResult;
    }

    private float measuredTextHeight(float width) {
        if (preparedText.isEmpty()) return 0;
        if (!wrap || !Float.isFinite(width) || width <= 0) return TextEngine.measureTextHeight(preparedText);
        return TextEngine.linesHeight(cachedWrappedLines(null, width / effectiveScale(transform().scale().x())));
    }

    private float intrinsicTextWidth() {
        return TextEngine.measureLineWidth(preparedText);
    }

    private List<RichText> cachedWrappedLines(RenderContext context, float availableWidth) {
        RichText currentText = preparedText;
        Object backend = context == null ? null : context.backend();
        if (Objects.equals(wrappedCacheText, currentText)
                && wrappedCacheBackend == backend
                && Float.compare(wrappedCacheWidth, availableWidth) == 0) {
            return wrappedCacheLines;
        }

        wrappedCacheText = currentText;
        wrappedCacheBackend = backend;
        wrappedCacheWidth = availableWidth;
        wrappedCacheLines = TextEngine.wrapLines(context, currentText, availableWidth);
        return wrappedCacheLines;
    }

    /**
     * Проверяет, обрезается ли текст из-за нехватки доступной ширины.
     *
     * @return {@code true}, если полная ширина текста превышает доступную ширину с учётом padding
     */
    public boolean isTextTruncated() {
        if (text == null || text.isEmpty()) return false;
        float paddingX = layoutStyle().padding().horizontal();
        float availableWidth;
        if (layoutBounds() != null && layoutBounds().width() > 0.0f) {
            availableWidth = Math.max(0.0f, layoutBounds().width() - paddingX);
        } else if (layoutStyle().maxWidth() != null && !layoutStyle().maxWidth().isAuto()) {
            availableWidth = Math.max(0.0f, layoutStyle().maxWidth().value() - paddingX);
        } else {
            return false;
        }
        applyTheme();
        return intrinsicTextWidth() > availableWidth + 0.5f;
    }

    private void clearWrapCache() {
        ellipsisCacheResult = null;
        ellipsisCacheSource = null;
        wrappedCacheText = null;
        wrappedCacheBackend = null;
        wrappedCacheWidth = Float.NaN;
        wrappedCacheLines = List.of();
    }
}

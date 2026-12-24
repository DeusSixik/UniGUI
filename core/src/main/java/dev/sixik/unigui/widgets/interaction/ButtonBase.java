package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.animation.AnimationEasing;
import dev.sixik.unigui.api.animation.TransitionSpec;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.MouseCursor;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.EdgeInsets;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.*;
import dev.sixik.unigui.api.render.shaders.ShaderDrawOptions;
import dev.sixik.unigui.api.render.shaders.ShaderHandle;
import dev.sixik.unigui.api.render.shaders.ShaderUniforms;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.text.FontFace;
import dev.sixik.unigui.api.text.FontTarget;
import dev.sixik.unigui.api.text.TextRun;
import dev.sixik.unigui.impl.widget.TextStyle;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.render.WidgetRole;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.widgets.ControlMetrics;
import dev.sixik.unigui.widgets.WidgetStyles;
import dev.sixik.unigui.widgets.containers.SurfaceWidget;
import dev.sixik.unigui.xaml.XamlProperty;

import java.util.Objects;

/**
 * Общие ввод, фокус, оформление поверхности и подготовка подписи.
 * Конкретный контрол измеряет и рисует содержимое своей формы.
 *
 * @param <T> тип контрола для цепочек вызовов
 */
public abstract class ButtonBase<T extends ButtonBase<T>> extends SurfaceWidget<T> implements FontTarget {
    protected static final float DEFAULT_TEXT_PADDING_X = ControlMetrics.CONTROL_PADDING_X;
    protected static final float DEFAULT_HEIGHT = ControlMetrics.CONTROL_HEIGHT;
    protected static final float DEFAULT_TEXT_PADDING_Y = (DEFAULT_HEIGHT - TextEngine.LINE_HEIGHT) * 0.5f;
    /**
     * Вынос фокус-кольца за границы кнопки (как у TextInput).
     */
    protected static final float FOCUS_RING_OUTSET = 2.0f;
    /**
     * Толщина фокус-кольца.
     */
    protected static final float FOCUS_RING_WIDTH = 2.0f;
    private final Paint labelPaint = new Paint();
    private final MutableColor textColor = labelPaint.color();
    private static final float FOCUS_RING_ALPHA = 0.30f;
    private static final ColorView DEFAULT_FOCUS_RING = new MutableColor(0.29f, 0.62f, 1.0f, FOCUS_RING_ALPHA);
    private final StateColor focusRingColor = new StateColor(this, DEFAULT_FOCUS_RING.r(), DEFAULT_FOCUS_RING.g(),
            DEFAULT_FOCUS_RING.b(), FOCUS_RING_ALPHA);
    private String text = "";
    private RichText richText = RichText.plain("");
    private RichText styledRichText = richText;
    private RichText styledTextSource;
    private FontFace fontFace;
    private Float declaredSize;
    private final TextStyle textStyle = new TextStyle();
    private RichText fittedTextSource;
    private RichText fittedRichText;
    private float fittedTextWidth = Float.NaN;
    private float fittedTextMinimumSize = Float.NaN;
    private float fittedTextSizeStep = Float.NaN;
    private int pressedPointerId = -1;
    private float textPaddingX = DEFAULT_TEXT_PADDING_X;
    private float textPaddingY = DEFAULT_TEXT_PADDING_Y;
    private boolean pressed;
    private boolean focused;
    private boolean focusRingVisible;
    private WidgetState previewState;
    private boolean interactionTransitions;
    private TransitionSpec interactionTransition = TransitionSpec.of(0.10f, AnimationEasing.EASE_OUT);
    private float normalScale = 1.0f;
    private float hoveredScale = 1.025f;
    private float pressedScale = 0.970f;
    private float normalOpacity = 1.0f;
    private float pressedOpacity = 0.88f;
    private float disabledOpacity = 0.55f;
    private static final ColorView DEFAULT_TEXT_COLOR = new MutableColor();
    private MutableColor declaredTextColor;
    private boolean resolvingTextColor;
    /**
     * Явные per-state фоны: побеждают тему для своего состояния.
     * Ленивые (null = не задан): цвет отдельно, текстура отдельно,
     * чтобы можно было задать только заливку или только текстуру.
     */
    private MutableColor hoverBackground;
    private TextureLayer hoverTexture;
    /**
     * Шейдер-оверлей hover-состояния; {@code null} отключает его.
     */
    private ShaderHandle hoverShader;
    /**
     * Uniforms hover-шейдера, переиспользуемые между кадрами.
     */
    private ShaderUniforms hoverShaderUniforms = ShaderUniforms.empty();
    /**
     * Параметры draw-команды hover-шейдера.
     */
    private ShaderDrawOptions hoverShaderOptions = ShaderDrawOptions.defaults();
    private MutableColor pressedBackground;
    private TextureLayer pressedTexture;
    @WikiMethod(order = 10, title = "<key:button.method.ctor.title>", summary = "<key:button.method.ctor.summary>")
    protected ButtonBase() {
        mouseCursor(MouseCursor.POINTER);
        focusable(true);
        textColor.onChanged(() -> {
            if (!resolvingTextColor && !surface().themeUpdating()) declareTextColor(textColor);
            invalidate(InvalidationFlags.VISUAL);
        });
    }

    protected ButtonBase(String text) {
        this();
        text(text);
    }

    protected ButtonBase(RichText text) {
        this();
        richText(text);
    }

    /**
     * Рисует текст с обрезкой по области контента.
     *
     * @param draw       draw scope
     * @param text       текст
     * @param clipX      X области обрезки
     * @param clipY      Y области обрезки
     * @param clipWidth  ширина области обрезки
     * @param clipHeight высота области обрезки
     * @param drawX      X отрисовки текста
     * @param drawY      Y отрисовки текста
     * @param drawWidth  ширина отрисовки текста
     * @param drawHeight высота отрисовки текста
     */
    protected final void renderLabel(DrawScope draw, RichText text,
                                      float clipX, float clipY, float clipWidth, float clipHeight,
                                      float drawX, float drawY, float drawWidth, float drawHeight) {
        if (draw == null || text == null || text.isEmpty()
                || clipWidth <= 0.0f || clipHeight <= 0.0f
                || drawWidth <= 0.0f || drawHeight <= 0.0f) {
            return;
        }
        draw.pushTextClip(clipX, clipY, clipWidth, clipHeight);
        try {
            TextEngine.drawInline(draw, text, drawX, drawY, drawWidth, drawHeight, labelPaint);
        } finally {
            draw.popClip();
        }
    }

    private static String normalize(String text) {
        return text == null ? "" : text;
    }

    private static float sanitizeScale(float value) {
        return Float.isFinite(value) ? Math.max(0.01f, value) : 1.0f;
    }

    private static float clamp01(float value) {
        if (!Float.isFinite(value)) return 1.0f;
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    /**
     * Общая обработка нажатий не требует фона и рамки. Строки дерева рисуют
     * собственную подсветку, а обычная кнопка задаёт оформление в {@link Button}.
     *
     * @return нейтральное оформление интерактивного элемента
     */
    @Override
    protected Style defaultStyle() {
        return WidgetStyles.Surface.UNSURFACED;
    }

    public String text() {
        return text;
    }

    @XamlProperty(value = "text", category = "Content", defaultValue = "", description = "Button label text.")
    public T text(String text) {
        String normalized = normalize(text);
        RichText normalizedRichText = RichText.resolve(normalized);
        if (Objects.equals(this.richText, normalizedRichText)) return self();
        this.text = normalized;
        this.richText = normalizedRichText;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return self();
    }

    @Override
    public FontFace fontFace() {
        return fontFace;
    }

    @Override
    public void styleFontResolver(java.util.function.Function<String, FontFace> resolver) {
        textStyle.fontResolver(resolver);
        invalidateSurfaceStyle();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    @Override
    public void fontFace(FontFace face) {
        if (fontFace == face) return;
        fontFace = face;
        invalidateSurfaceStyle();
        styledTextSource = null;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    /** Размер подписи без временных переопределений темы. */
    public float fontSize() {
        return declaredSize == null ? TextRun.DEFAULT_PIXEL_SIZE : declaredSize;
    }

    @XamlProperty(value = "fontSize", category = "Appearance", defaultValue = "9", description = "Button label size in UI pixels.")
    public T fontSize(float size) {
        declaredSize = Float.isFinite(size) ? Math.max(1, size) : TextRun.DEFAULT_PIXEL_SIZE;
        invalidateSurfaceStyle();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return self();
    }

    public RichText richText() {
        return richText;
    }

    /**
     * Возвращает текст после применения типизированных style-переопределений.
     * Предназначен штатным и совместимым custom renderer'ам.
     *
     * @return кэшированный текст для измерения и отрисовки
     */
    public RichText renderedRichText() {
        applyTheme();
        return styledRichText;
    }

    /** Возвращает подпись, которую preparePaint уже подготовил для текущего кадра. */
    protected final RichText preparedLabel() {
        return styledRichText;
    }

    /**
     * Возвращает текст, уменьшенный до заданной ширины, с кэшированием результата.
     * Повторный вызов с тем же текстом, шириной и параметрами не создаёт новый rich-text.
     *
     * @param maxWidth         доступная ширина текста
     * @param minimumPixelSize минимальный размер текста
     * @param pixelSizeStep    шаг уменьшения размера
     * @return текст, помещающийся в ширину настолько, насколько позволяют параметры
     */
    public RichText fittedRichText(float maxWidth, float minimumPixelSize, float pixelSizeStep) {
        RichText source = renderedRichText();
        float width = Float.isFinite(maxWidth) ? Math.max(0.0f, maxWidth) : 0.0f;
        float minimum = Float.isFinite(minimumPixelSize) ? Math.max(1.0f, minimumPixelSize) : 1.0f;
        float step = Float.isFinite(pixelSizeStep) ? Math.max(0.01f, pixelSizeStep) : 0.25f;
        if (fittedTextSource == source
                && Float.compare(fittedTextWidth, width) == 0
                && Float.compare(fittedTextMinimumSize, minimum) == 0
                && Float.compare(fittedTextSizeStep, step) == 0) {
            return fittedRichText;
        }

        fittedTextSource = source;
        fittedTextWidth = width;
        fittedTextMinimumSize = minimum;
        fittedTextSizeStep = step;
        fittedRichText = source;
        if (source.textRuns().isEmpty()) return fittedRichText;

        float size = source.textRuns().get(0).pixelSize();
        float minimumSize = Math.min(minimum, size);
        while (size > minimumSize && TextEngine.measureLineWidth(fittedRichText) > width) {
            size = Math.max(minimumSize, size - step);
            fittedRichText = source.withTextStyle(size, null, null);
        }
        return fittedRichText;
    }

    @WikiMethod(order = 50, title = "<key:button.method.rich_text.title>", summary = "<key:button.method.rich_text.summary>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    public T richText(@WikiParameter(description = "<key:button.param.rich_text>") RichText richText) {
        RichText normalized = richText == null ? RichText.plain("") : richText;
        if (Objects.equals(this.richText, normalized)) return self();
        this.richText = normalized;
        this.styledTextSource = null;
        this.text = normalized.plainText();
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return self();
    }

    public MutableColor textColor() {
        return textColor;
    }

    @XamlProperty(value = "textColor", category = "Appearance", defaultValue = "#FFFFFFFF", description = "Button text color parsed from XML color syntax.")
    public T textColor(ColorView color) {
        if (color != null) textColor(color.r(), color.g(), color.b(), color.a());
        return self();
    }

    public T textColor(float r, float g, float b, float a) {
        textColor.set(r, g, b, a);
        // Запись того же цвета тоже фиксирует локальное значение.
        declareTextColor(textColor);
        return self();
    }

    private void declareTextColor(ColorView color) {
        if (declaredTextColor == null) declaredTextColor = new MutableColor();
        declaredTextColor.set(color);
    }

    public boolean hasCustomTextColor() {
        return declaredTextColor != null;
    }

    public T clearCustomTextColor() {
        declaredTextColor = null;
        invalidate(InvalidationFlags.VISUAL);
        return self();
    }

    @Override
    protected <S> S instanceStyleValue(StyleKey<S> key, WidgetState state) {
        if (key.equals(StyleKeys.TEXT_FONT) && fontFace != null) return key.type().cast(fontFace.id());
        if (StyleKeys.TEXT_SIZE.equals(key)) return key.type().cast(declaredSize);
        if (StyleKeys.TEXT_COLOR.equals(key)) return key.type().cast(declaredTextColor);
        if (StyleKeys.FOCUS_RING_COLOR.equals(key)) return key.type().cast(focusRingColor.declared());
        return super.instanceStyleValue(key, state);
    }

    public T animateTextColor(ColorView color, float durationSeconds) {
        animateColor(textColor, color, durationSeconds);
        return self();
    }

    public T animateTextColor(ColorView color, TransitionSpec spec) {
        animateColor(textColor, color, spec);
        return self();
    }

    public float textPaddingX() {
        return textPaddingX;
    }

    public T textPadding(float horizontal, float vertical) {
        return textPaddingX(horizontal).textPaddingY(vertical);
    }

    @XamlProperty(value = "textPaddingX", category = "Layout", defaultValue = "8", description = "Horizontal padding around button text.")
    public T textPaddingX(float textPaddingX) {
        float normalized = Float.isFinite(textPaddingX) ? Math.max(0.0f, textPaddingX) : DEFAULT_TEXT_PADDING_X;
        if (this.textPaddingX == normalized) return self();
        this.textPaddingX = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return self();
    }

    public float textPaddingY() {
        return textPaddingY;
    }

    @XamlProperty(value = "textPaddingY", category = "Layout", defaultValue = "4", description = "Vertical padding around button text.")
    public T textPaddingY(float textPaddingY) {
        float normalized = Float.isFinite(textPaddingY) ? Math.max(0.0f, textPaddingY) : DEFAULT_TEXT_PADDING_Y;
        if (this.textPaddingY == normalized) return self();
        this.textPaddingY = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return self();
    }

    public boolean pressed() {
        return pressed;
    }

    /**
     * Возвращает, владеет ли кнопка клавиатурным фокусом.
     *
     * @return {@code true} после {@code FocusGainedEvent} до {@code FocusLostEvent}
     */
    public boolean focused() {
        return focused;
    }

    /**
     * Возвращает live-цвет внешнего фокус-кольца.
     *
     * <p>Кольцо рисуется самим классом (как у {@code TextInput}), тема только
     * отдаёт цвет через {@code ACCENT_COLOR}: по умолчанию акцент с 30% alpha.
     * Прозрачный цвет гасит кольцо без ломки остального хрома.</p>
     *
     * @return изменяемый цвет кольца вокруг сфокусированной кнопки
     */
    public MutableColor focusRingColor() {
        return focusRingColor.value;
    }

    /** Локальный цвет кольца без результата применения темы, для экспорта документа. */
    public ColorView declaredFocusRingColor() {
        return focusRingColor.declared();
    }

    /** Задаёт локальный цвет кольца. Значение null возвращает выбор теме. */
    public T focusRingColor(ColorView color) {
        focusRingColor.declare(color);
        return self();
    }

    @Override
    protected StyleSource explainStyleFallback(StyleKey<?> key, WidgetState state) {
        if (StyleKeys.FOCUS_RING_COLOR.equals(key)) {
            ColorView accent = styleValue(StyleKeys.ACCENT_COLOR, state, null);
            if (accent != null) {
                return new StyleSource("Accent", this, null, new MutableColor(accent.r(), accent.g(), accent.b(), FOCUS_RING_ALPHA));
            }
            return new StyleSource("Default", this, null, DEFAULT_FOCUS_RING);
        }
        return super.explainStyleFallback(key, state);
    }

    /**
     * Возвращает, рисуется ли внешнее фокус-кольцо.
     *
     * <p>По умолчанию выключено: фокус виден по акцентной рамке из темы,
     * кольцо — opt-in для мест, где нужен более заметный индикатор.</p>
     *
     * @return {@code true}, если кольцо рисуется в фокусе
     */
    public boolean focusRingVisible() {
        return focusRingVisible;
    }

    /**
     * Включает или выключает внешнее фокус-кольцо.
     *
     * @param focusRingVisible {@code true}, чтобы рисовать кольцо в фокусе
     * @return эта кнопка для fluent-настройки
     */
    @XamlProperty(value = "focusRingVisible", category = "Appearance", defaultValue = "false", description = "Whether the button paints an outer halo ring while focused.")
    public T focusRingVisible(boolean focusRingVisible) {
        if (this.focusRingVisible == focusRingVisible) return self();
        this.focusRingVisible = focusRingVisible;
        invalidate(InvalidationFlags.VISUAL);
        return self();
    }

    /**
     * Возвращает явный фон hover-состояния.
     *
     * <p>Ленивый live-цвет: создаётся при первом обращении, поэтому сам факт
     * вызова геттера включает per-state фон. Заданный цвет побеждает тему
     * для hover-состояния; текстура того же состояния рисуется поверх него.
     * Сброс — {@link #clearHoverBackground()}.</p>
     *
     * @return изменяемый hover-цвет фона
     */
    public MutableColor hoverBackground() {
        if (hoverBackground == null) {
            hoverBackground = new MutableColor(1.0f, 1.0f, 1.0f, 1.0f);
            hoverBackground.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
            invalidate(InvalidationFlags.VISUAL);
        }
        return hoverBackground;
    }

    /**
     * Задаёт фон hover-состояния одним вызовом.
     *
     * @param color новый hover-цвет; {@code null} сбрасывает к теме
     * @return эта кнопка для fluent-настройки
     */
    @XamlProperty(value = "hoverBackground", category = "Appearance", defaultValue = "", description = "Explicit hover background color; empty means themed.")
    @WikiMethod(order = 90, title = "<key:button.method.hover_background.title>", summary = "<key:button.method.hover_background.summary>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    public T hoverBackground(@WikiParameter(description = "<key:button.param.color>") ColorView color) {
        if (color == null) return clearHoverBackground();
        hoverBackground().set(color);
        return self();
    }

    /**
     * Сбрасывает явный фон hover-состояния: hover снова красится темой.
     *
     * @return эта кнопка для fluent-настройки
     */
    public T clearHoverBackground() {
        if (hoverBackground == null) return self();
        hoverBackground = null;
        invalidate(InvalidationFlags.VISUAL);
        return self();
    }

    /**
     * Возвращает явный фон pressed-состояния.
     *
     * <p>Семантика как у {@link #hoverBackground()}: ленивый live-цвет,
     * побеждает тему для pressed, сброс — {@link #clearPressedBackground()}.</p>
     *
     * @return изменяемый pressed-цвет фона
     */
    public MutableColor pressedBackground() {
        if (pressedBackground == null) {
            pressedBackground = new MutableColor(1.0f, 1.0f, 1.0f, 1.0f);
            pressedBackground.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
            invalidate(InvalidationFlags.VISUAL);
        }
        return pressedBackground;
    }

    /**
     * Задаёт фон pressed-состояния одним вызовом.
     *
     * @param color новый pressed-цвет; {@code null} сбрасывает к теме
     * @return эта кнопка для fluent-настройки
     */
    @XamlProperty(value = "pressedBackground", category = "Appearance", defaultValue = "", description = "Explicit pressed background color; empty means themed.")
    @WikiMethod(order = 100, title = "<key:button.method.pressed_background.title>", summary = "<key:button.method.pressed_background.summary>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    public T pressedBackground(@WikiParameter(description = "<key:button.param.color>") ColorView color) {
        if (color == null) return clearPressedBackground();
        pressedBackground().set(color);
        return self();
    }

    /**
     * Сбрасывает явный фон pressed-состояния: pressed снова красится темой.
     *
     * @return эта кнопка для fluent-настройки
     */
    public T clearPressedBackground() {
        if (pressedBackground == null) return self();
        pressedBackground = null;
        invalidate(InvalidationFlags.VISUAL);
        return self();
    }

    /**
     * Возвращает явную текстуру hover-состояния.
     *
     * <p>Ленивый слой: создаётся при первом обращении. Пустой слой
     * ({@code null}-текстура) ничего не рисует; заданная текстура рисуется
     * поверх hover-заливки того же состояния. Сброс —
     * {@link #clearHoverTexture()}.</p>
     *
     * @return изменяемый hover-слой
     */
    public TextureLayer hoverTexture() {
        if (hoverTexture == null) {
            hoverTexture = wireStateTexture(new TextureLayer(null));
        }
        return hoverTexture;
    }

    /**
     * Задаёт текстуру hover-состояния одним вызовом.
     *
     * @param texture handle текстуры или {@code null} для сброса к теме
     * @return эта кнопка для fluent-настройки
     */
    @XamlProperty(value = "hoverTexture", displayName = "Hover Texture", category = "Assets", defaultValue = "", description = "Explicit hover background texture; empty means themed.")
    public T hoverTexture(TextureHandle texture) {
        if (texture == null) return clearHoverTexture();
        hoverTexture().texture(texture);
        invalidate(InvalidationFlags.VISUAL);
        return self();
    }

    /**
     * Возвращает шейдер, рисуемый поверх hover-заливки и hover-текстуры.
     *
     * @return handle шейдера или {@code null}
     */
    public ShaderHandle hoverShader() {
        return hoverShader;
    }

    /**
     * Задаёт шейдерный слой для состояния наведения.
     *
     * @param shader шейдер; {@code null} отключает overlay
     * @return эта кнопка для fluent-настройки
     */
    @XamlProperty(value = "hoverShader", category = "Appearance", defaultValue = "", description = "Ресурс шейдера поверх состояния наведения.")
    public T hoverShader(ShaderHandle shader) {
        if (Objects.equals(hoverShader, shader)) return self();
        hoverShader = shader;
        invalidate(InvalidationFlags.VISUAL);
        return self();
    }

    /**
     * Сбрасывает шейдерный слой наведения.
     *
     * @return эта кнопка для fluent-настройки
     */
    public T clearHoverShader() {
        return hoverShader(null);
    }

    /**
     * Возвращает uniforms hover-шейдера.
     *
     * @return изменяемый набор uniforms
     */
    public ShaderUniforms hoverShaderUniforms() {
        return hoverShaderUniforms;
    }

    /**
     * Задаёт uniforms hover-шейдера.
     *
     * @param uniforms набор uniforms или {@code null} для пустого набора
     * @return эта кнопка для fluent-настройки
     */
    public T hoverShaderUniforms(ShaderUniforms uniforms) {
        hoverShaderUniforms = uniforms == null ? ShaderUniforms.empty() : uniforms;
        invalidate(InvalidationFlags.VISUAL);
        return self();
    }

    /**
     * Возвращает параметры отрисовки hover-шейдера.
     *
     * @return изменяемые параметры draw-команды
     */
    public ShaderDrawOptions hoverShaderOptions() {
        return hoverShaderOptions;
    }

    /**
     * Задаёт параметры отрисовки hover-шейдера.
     *
     * @param options параметры или {@code null} для значений по умолчанию
     * @return эта кнопка для fluent-настройки
     */
    public T hoverShaderOptions(ShaderDrawOptions options) {
        hoverShaderOptions = options == null ? ShaderDrawOptions.defaults() : options;
        invalidate(InvalidationFlags.VISUAL);
        return self();
    }

    /**
     * Сбрасывает явную текстуру hover-состояния.
     *
     * @return эта кнопка для fluent-настройки
     */
    public T clearHoverTexture() {
        if (hoverTexture == null) return self();
        unwireStateTexture(hoverTexture);
        hoverTexture = null;
        invalidate(InvalidationFlags.VISUAL);
        return self();
    }

    /**
     * Возвращает явную текстуру pressed-состояния.
     *
     * <p>Семантика как у {@link #hoverTexture()}: ленивый слой поверх
     * pressed-заливки, сброс — {@link #clearPressedTexture()}.</p>
     *
     * @return изменяемый pressed-слой
     */
    public TextureLayer pressedTexture() {
        if (pressedTexture == null) {
            pressedTexture = wireStateTexture(new TextureLayer(null));
        }
        return pressedTexture;
    }

    /**
     * Задаёт текстуру pressed-состояния одним вызовом.
     *
     * @param texture handle текстуры или {@code null} для сброса к теме
     * @return эта кнопка для fluent-настройки
     */
    @XamlProperty(value = "pressedTexture", displayName = "Pressed Texture", category = "Assets", defaultValue = "", description = "Explicit pressed background texture; empty means themed.")
    public T pressedTexture(TextureHandle texture) {
        if (texture == null) return clearPressedTexture();
        pressedTexture().texture(texture);
        invalidate(InvalidationFlags.VISUAL);
        return self();
    }

    /**
     * Сбрасывает явную текстуру pressed-состояния.
     *
     * @return эта кнопка для fluent-настройки
     */
    public T clearPressedTexture() {
        if (pressedTexture == null) return self();
        unwireStateTexture(pressedTexture);
        pressedTexture = null;
        invalidate(InvalidationFlags.VISUAL);
        return self();
    }

    private TextureLayer wireStateTexture(TextureLayer layer) {
        layer.source().onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        layer.tint().onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        invalidate(InvalidationFlags.VISUAL);
        return layer;
    }

    private void unwireStateTexture(TextureLayer layer) {
        layer.source().onChanged(null);
        layer.tint().onChanged(null);
    }

    public boolean interactionTransitions() {
        return interactionTransitions;
    }

    @XamlProperty(value = "interactionTransitions", category = "Behavior", defaultValue = "false", description = "Enables built-in hover/press transition animation.")
    public T interactionTransitions(boolean interactionTransitions) {
        if (this.interactionTransitions == interactionTransitions) return self();
        this.interactionTransitions = interactionTransitions;
        applyInteractionTransition();
        return self();
    }

    public T interactionTransition(TransitionSpec interactionTransition) {
        this.interactionTransition = interactionTransition == null ? TransitionSpec.DEFAULT : interactionTransition;
        return self();
    }

    public T interactionScales(float normal, float hovered, float pressed) {
        normalScale = sanitizeScale(normal);
        hoveredScale = sanitizeScale(hovered);
        pressedScale = sanitizeScale(pressed);
        applyInteractionTransition();
        return self();
    }

    public T interactionOpacities(float normal, float pressed, float disabled) {
        normalOpacity = clamp01(normal);
        pressedOpacity = clamp01(pressed);
        disabledOpacity = clamp01(disabled);
        applyInteractionTransition();
        return self();
    }

    @WikiMethod(order = 80, title = "<key:button.method.on_click.title>", summary = "<key:button.method.on_click.summary>")
    public EventSubscription onClick(@WikiParameter(description = "<key:button.param.listener>") EventListener<? super ButtonClickEvent> listener) {
        return on(ButtonClickEvent.TYPE, listener);
    }

    @Override
    @XamlProperty(value = "enabled", category = "Behavior", defaultValue = "true", description = "Whether the widget can be interacted with.")
    public T enabled(boolean enabled) {
        boolean changed = enabled() != enabled;
        super.enabled(enabled);
        if (!enabled) {
            // Отпускание уже не дойдёт до выключенной кнопки: handle() её игнорирует.
            cancelPress();
        }
        if (changed) {
            applyInteractionTransition();
        }
        return self();
    }

    /**
     * Меняет видимость; кнопка, переставшая быть {@link Visibility#VISIBLE}, автоматически отжимается.
     *
     * <p>Скрытая кнопка не получает события, поэтому без этого отпускание мыши до неё не дойдёт, а
     * {@link #pressed()} и захват указателя остались бы включёнными бесконечно.</p>
     */
    @Override
    public T visibility(Visibility visibility) {
        super.visibility(visibility);
        if (visibility() != Visibility.VISIBLE) {
            cancelPress();
        }
        return self();
    }

    /**
     * Принудительно отжимает кнопку без клика: снимает захват указателя и состояние pressed.
     * Ничего не делает, если кнопка не нажата.
     */
    protected void cancelPress() {
        if (!pressed && pressedPointerId < 0) return;
        UIContext context = uiContext();
        if (context != null && pressedPointerId >= 0) {
            context.releasePointer(pressedPointerId, this);
        }
        pressedPointerId = -1;
        setPressed(false);
    }

    /** Учитывает отступы для всей пары «индикатор и подпись» либо для текста обычной кнопки. */
    protected final void measurePaddedContent(LayoutContext context, float width, float height) {
        EdgeInsets padding = layoutStyle().padding();
        setDesiredSize(resolveDesiredSize(context,
                width + padding.horizontal() + 2 * textPaddingX,
                height + padding.vertical() + 2 * textPaddingY));
    }

    @Override
    public void dispose() {
        cancelPress();
        super.dispose();
    }

    @Override
    public void setUiContextInternal(UIContext context) {
        if (uiContext() != context) cancelPress();
        super.setUiContextInternal(context);
    }

    public ButtonClickEvent click() {
        ButtonClickEvent event = new ButtonClickEvent(this);
        UIContext context = uiContext();
        if (context == null) {
            emit(event);
        } else {
            context.routedEvents().dispatch(event);
        }
        return event;
    }

    @Override
    public void handle(Event event) {
        if (event instanceof FocusLostEvent) setFocused(false);
        if (visibility() != Visibility.VISIBLE || !enabled()) return;
        boolean hoverChanged = event instanceof PointerEnteredEvent entered && entered.phase() == EventPhase.TARGET
                || event instanceof PointerExitedEvent exited && exited.phase() == EventPhase.TARGET;
        super.handle(event);
        if (event instanceof FocusGainedEvent) {
            setFocused(true);
            return;
        }
        if (hoverChanged) {
            applyInteractionTransition();
        }
        if (event instanceof PointerEvent pointerEvent && pointerEvent.phase() == EventPhase.CAPTURE) return;

        if (!event.isCancelled() && event instanceof KeyPressedEvent key
                && key.phase() == EventPhase.TARGET
                && uiContext() != null
                && uiContext().focusManager().isFocused(this)
                && (key.keyCode() == KeyCodes.SPACE
                || key.keyCode() == KeyCodes.ENTER
                || key.keyCode() == KeyCodes.KEYPAD_ENTER)) {
            click();
            event.cancel();
            return;
        }

        if (event instanceof PointerReleasedEvent pointer && pointer.button() == PointerButton.PRIMARY && ownsPressedPointer(pointer)) {
            boolean wasPressed = pressed;
            boolean releasedInside = pointerInside(pointer);
            releasePressedPointer(pointer.pointerId());
            if (wasPressed && releasedInside && !event.isCancelled()) {
                click();
            }
            if (wasPressed) {
                event.cancel();
            }
            clearPointerFocus();
            return;
        }

        if (event instanceof PointerExitedEvent pointer && ownsPressedPointer(pointer)) {
            releasePressedPointer(pointer.pointerId());
        }

        if (event.isCancelled()) return;

        if (!pressed && event instanceof PointerPressedEvent pointer && pointer.button() == PointerButton.PRIMARY) {
            pressPointer(pointer.pointerId());
            event.cancel();
        }
    }

    @Override
    protected void paintForeground(DrawScope draw, boolean custom) {
        renderFocusRing(draw);
    }

    @Override
    protected void paintSurface(DrawScope draw) {
        super.paintSurface(draw);
        renderStateBackground(draw);
    }

    /** Цвет заливки для TemplateBinding с учётом локального оформления состояния. */
    final ColorView templateBackground() {
        WidgetState state = styleState();
        if (state.contains(WidgetState.DISABLED)) return background();
        MutableColor fill = state.contains(WidgetState.PRESSED) ? pressedBackground
                : state.contains(WidgetState.HOVERED) ? hoverBackground : null;
        return fill != null && fill.a() > 0 ? fill : background();
    }

    /**
     * Рисует явный per-state фон поверх базового surface-рендера.
     *
     * <p>Выбор в классе, не в стиле: pressed побеждает hover, hover побеждает
     * normal-базу. Внутри состояния сначала заливка, затем текстура поверх неё
     * (та же композиция, что у базового фона). Пустое состояние (ни цвета, ни
     * текстуры) — no-op, виден themed-базовый фон под ним.</p>
     *
     * @param draw область рисования кнопки
     */
    protected void renderStateBackground(DrawScope draw) {
        if (!backgroundVisible() || (previewState == null ? !enabled() : previewState.contains(WidgetState.DISABLED))) return;
        MutableColor fill = null;
        TextureLayer texture = null;
        ShaderHandle shader = null;
        if (previewState == null ? pressed : previewState.contains(WidgetState.PRESSED)) {
            fill = pressedBackground;
            texture = pressedTexture;
        } else if (previewState == null ? hovered() : previewState.contains(WidgetState.HOVERED)) {
            fill = hoverBackground;
            texture = hoverTexture;
            shader = hoverShader;
        }
        boolean hasFill = fill != null && fill.a() > 0.0f;
        boolean hasTexture = texture != null && texture.visible() && !texture.isEmpty();
        if (!hasFill && !hasTexture && shader == null) return;
        float x = layoutBounds().x();
        float y = layoutBounds().y();
        float width = layoutBounds().width();
        float height = layoutBounds().height();
        float radius = radius();
        if (hasFill) {
            draw.roundedRectFilled(x, y, width, height, radius, fill);
        }
        if (hasTexture) {
            renderTextureLayer(draw, texture, x, y, width, height, radius);
        }
        if (shader != null) {
            draw.shader(shader, x, y, width, height, hoverShaderUniforms, hoverShaderOptions);
        }
    }

    /**
     * Рисует внешнее фокус-кольцо вокруг кнопки.
     *
     * <p>Геометрия — в классе (outset/width, как у {@code TextInput}), цвет —
     * из темы через {@code ACCENT_COLOR}. No-op без фокуса, при выключенном
     * {@link #focusRingVisible()} или прозрачном цвете. Рисуется поверх
     * текста: тонкое кольцо снаружи границ текст не перекрывает.</p>
     *
     * @param draw draw scope виджета
     */
    protected void renderFocusRing(DrawScope draw) {
        if (draw == null || !focusRingVisible) return;
        if (previewState == null ? !focused : !previewState.contains(WidgetState.FOCUSED)) return;
        if (focusRingColor.value.a() <= 0.0f) return;
        float x = layoutBounds().x();
        float y = layoutBounds().y();
        float width = layoutBounds().width();
        float height = layoutBounds().height();
        if (width <= 0.0f || height <= 0.0f) return;
        draw.roundedRectStroke(
                x - FOCUS_RING_OUTSET,
                y - FOCUS_RING_OUTSET,
                width + FOCUS_RING_OUTSET * 2.0f,
                height + FOCUS_RING_OUTSET * 2.0f,
                radius() + FOCUS_RING_OUTSET,
                focusRingColor.value, FOCUS_RING_WIDTH);
    }

    @Override
    protected WidgetRole renderRole() {
        return WidgetRole.BUTTON;
    }

    protected float intrinsicTextHeight() {
        float measured = TextEngine.measureTextHeight(styledRichText);
        return measured > 0.0f ? measured : TextEngine.LINE_HEIGHT;
    }

    @Override
    protected void applyTheme() {
        boolean styleChanged = updateSurfaceStyle();
        WidgetState state = styleState();
        if (focusRingVisible) {
            ColorView ring = styleValue(StyleKeys.FOCUS_RING_COLOR, state, null);
            if (ring == null) focusRingColor.resolve(styleValue(StyleKeys.ACCENT_COLOR, state, null), FOCUS_RING_ALPHA);
            else focusRingColor.resolve(ring);
        }
        ColorView themedText = styleValue(StyleKeys.TEXT_COLOR, state, DEFAULT_TEXT_COLOR);
        resolvingTextColor = true;
        try {
            animateColor(textColor, themedText, styleTransition());
        } finally {
            resolvingTextColor = false;
        }
        boolean metricsChanged = styleChanged && textStyle.resolve(this);
        if (metricsChanged || styledTextSource != richText) {
            styledTextSource = richText;
            styledRichText = textStyle.apply(richText);
        }
    }

    /** Принудительное состояние участвует только в выборе оформления. */
    protected final void previewState(WidgetState state, java.util.List<WidgetState> allowed) {
        if (state == previewState) return;
        if (state != null && !allowed.contains(state)) {
            throw new IllegalArgumentException("Unsupported " + styleType() + " state " + state);
        }
        previewState = state;
        invalidateStyleState();
    }

    protected final boolean previewingState() {
        return previewState != null;
    }

    @Override
    protected WidgetState styleState() {
        if (previewState != null) return previewState;
        WidgetState state = super.styleState();
        if (focused) state = state.and(WidgetState.FOCUSED);
        if (pressed()) state = state.and(WidgetState.PRESSED);
        return state;
    }

    private void setFocused(boolean focused) {
        if (this.focused == focused) return;
        this.focused = focused;
        applyTheme();
        invalidateStyleState();
    }

    private void setPressed(boolean pressed) {
        if (this.pressed == pressed) return;
        this.pressed = pressed;
        invalidateStyleState();
        applyInteractionTransition();
    }

    private void pressPointer(int pointerId) {
        pressedPointerId = pointerId;
        UIContext context = uiContext();
        if (context != null) {
            context.capturePointer(pointerId, this);
        }
        setPressed(true);
    }

    private void releasePressedPointer(int pointerId) {
        UIContext context = uiContext();
        if (context != null) {
            context.releasePointer(pointerId, this);
        }
        pressedPointerId = -1;
        setPressed(false);
    }

    /**
     * Снимает фокус, который экран временно назначил кнопке для pointer-click.
     * Клавиатурная навигация продолжает управлять фокусом обычным образом.
     */
    private void clearPointerFocus() {
        UIContext context = uiContext();
        if (context != null && context.focusManager().isFocused(this)) {
            context.focusManager().clearFocus();
        }
    }

    private boolean ownsPressedPointer(PointerEvent pointer) {
        return pressed && pointer != null && (pressedPointerId < 0 || pressedPointerId == pointer.pointerId());
    }

    private boolean pointerInside(PointerEvent pointer) {
        if (pointer == null) return false;
        return pointer.localX() >= 0.0f
                && pointer.localY() >= 0.0f
                && pointer.localX() <= layoutBounds().width()
                && pointer.localY() <= layoutBounds().height();
    }

    private void applyInteractionTransition() {
        if (!interactionTransitions) return;
        float targetScale = pressed ? pressedScale : (enabled() && hovered() ? hoveredScale : normalScale);
        float targetOpacity = !enabled() ? disabledOpacity : (pressed ? pressedOpacity : normalOpacity);
        animateScale(targetScale, targetScale, interactionTransition);
        animateOpacity(targetOpacity, interactionTransition);
    }

    public static final class StyleProperties {
        public static final String BACKGROUND_COLOR = StyleIds.Key.BACKGROUND_COLOR;
        public static final String BORDER_COLOR = StyleIds.Key.BORDER_COLOR;
        public static final String BORDER_WIDTH = StyleIds.Key.BORDER_WIDTH;
        public static final String RADIUS = StyleIds.Key.RADIUS;
        public static final String TEXT_COLOR = StyleIds.Key.TEXT_COLOR;
        public static final String TEXT_SIZE = StyleIds.Key.TEXT_SIZE;
        public static final String TEXT_TRACKING = StyleIds.Key.TEXT_TRACKING;
        public static final String TEXT_TRANSFORM = StyleIds.Key.TEXT_TRANSFORM;
        public static final String TRANSITION_DURATION = StyleIds.Key.TRANSITION_DURATION;
        public static final String TRANSITION_EASING = StyleIds.Key.TRANSITION_EASING;

        private StyleProperties() {
        }
    }

    public static final class AnimationProperties {
        public static final String TEXT_COLOR = StyleAnimationIds.Property.TEXT_COLOR;
        public static final String BACKGROUND_COLOR = StyleAnimationIds.Property.BACKGROUND_COLOR;
        public static final String BORDER_COLOR = StyleAnimationIds.Property.BORDER_COLOR;
        public static final String BORDER_WIDTH = StyleAnimationIds.Property.BORDER_WIDTH;
        public static final String RADIUS = StyleAnimationIds.Property.RADIUS;
        public static final String OPACITY = StyleAnimationIds.Property.OPACITY;
        public static final String SCALE = StyleAnimationIds.Property.SCALE;
        public static final String ROTATION_DEGREES = StyleAnimationIds.Property.ROTATION_DEGREES;
        public static final java.util.List<String> ALL = StyleAnimationIds.Property.BUTTON;

        private AnimationProperties() {
        }
    }

    public static final class AnimationEvents {
        public static final String ON_CLICK = StyleAnimationIds.Event.ON_CLICK;
        public static final String ON_FOCUS = StyleAnimationIds.Event.ON_FOCUS;
        public static final String ON_BLUR = StyleAnimationIds.Event.ON_BLUR;
        public static final String ON_HOVER = StyleAnimationIds.Event.ON_HOVER;
        public static final String ON_HOVER_ENTER = StyleAnimationIds.Event.ON_HOVER_ENTER;
        public static final String ON_HOVER_EXIT = StyleAnimationIds.Event.ON_HOVER_EXIT;
        public static final String ON_PRESS = StyleAnimationIds.Event.ON_PRESS;
        public static final String ON_RELEASE = StyleAnimationIds.Event.ON_RELEASE;
        public static final java.util.List<String> ALL = StyleAnimationIds.Event.BUTTON;

        private AnimationEvents() {
        }
    }
}

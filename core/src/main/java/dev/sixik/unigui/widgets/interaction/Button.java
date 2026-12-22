package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.input.HitTestChildren;
import dev.sixik.unigui.api.layout.Alignment;
import dev.sixik.unigui.api.layout.EdgeInsets;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.*;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.api.widget.visual.BackgroundKind;
import dev.sixik.unigui.impl.layout.ZOrder;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.impl.widget.ChildSlot;
import dev.sixik.unigui.widgets.WidgetStyles;
import dev.sixik.unigui.widgets.containers.SurfaceWidget;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.XamlWidget;
import dev.sixik.unigui.xaml.load.ButtonTemplate;
import dev.sixik.unigui.xaml.load.XamlLoader;
import dev.sixik.unigui.xaml.schema.Template;
import java.util.List;

/**
 * Интерактивная кнопка с композируемой поверхностью и текстовым контентом.
 *
 * <p>Кнопка больше не наследуется от {@code Box}: поверхность (фон, рамка,
 * радиус) содержится в {@link SurfaceWidget}, а стандартный визуал рисует
 * поверхность плюс текстовый foreground. Источник фона выбирается через
 * {@link BackgroundKind} — цвет, текстура или шейдер переключаются стилем
 * без смены renderer-класса.</p>
 *
 * <p>Пользовательский renderer заменяет поверхность и текст. Дети и кольцо
 * фокуса рисуются после него общим проходом.</p>
 */
@AiDoc(
        summary = "Interactive push button with composable surface, text, icon, and rich state transitions.",
        purpose = "Primary button component in UniGUI for user actions, form submits, and toolbar triggers.",
        useWhen = {"Triggering actions on click, keypress, or gamepad activation."},
        related = {"HoldButton", "ToolButton", "ToggleButton", "SurfaceWidget"}
)
@WikiPage(
        title = "<key:button.title>",
        slug = "button",
        category = "<key:core.widgets.interaction.category>",
        summary = "<key:button.summary>",
        order = 10
)
@WikiSection(
        title = "<key:button.section.overview.title>",
        markdown = "<key:button.section.overview.body>",
        order = 10
)
@WikiSection(
        title = "<key:button.section.states.title>",
        markdown = "<key:button.section.states.body>",
        order = 20
)
@WikiExample(
        title = "<key:button.example.basic.title>",
        code = "<key:button.example.basic.code>",
        order = 10
)
@WikiLink(label = "HoldButton", target = "page:hold-button")
@WikiLink(label = "ToggleButton", target = "page:toggle-button")
@XamlWidget("Button")
public class Button extends ButtonBase<Button> implements StylePart.Preview, HitTestChildren {
    public static final String STYLE_TYPE = StyleIds.Widget.BUTTON;
    /**
     * Ширина слота trailing-шеврона: глиф 12px + отступ 12px от правого края.
     * Текст при видимом шевроне ужимается левее слота и выравнивается влево.
     */
    public static final float CHEVRON_SLOT_WIDTH = 24.0f;
    /**
     * Размер глифа шеврона в UI-пикселях.
     */
    public static final float CHEVRON_GLYPH_SIZE = 9.0f;
    private Template template;
    private ControlVisual visual;
    private ButtonTemplate themeTemplate;
    private XamlLoader templateLoader;
    private String templateProblem;
    private boolean templateClosed;
    private float layoutScale = 1f;
    private boolean chevronVisible;
    private boolean chevronUp;
    private Alignment textAlignment =
            Alignment.CENTER;

    public Button() {
        applyComponentStyleDefaults(WidgetStyles.Button.DEFAULT);
    }

    @WikiMethod(order = 20, title = "<key:button.method.ctor.text.title>", summary = "<key:button.method.ctor.text.summary>")
    public Button(@WikiParameter(description = "<key:button.param.text>") String text) {
        this();
        text(text);
    }

    @WikiMethod(order = 30, title = "<key:button.method.ctor.rich_text.title>", summary = "<key:button.method.ctor.rich_text.summary>")
    public Button(@WikiParameter(description = "<key:button.param.rich_text>") RichText text) {
        this();
        richText(text);
    }

    @Override
    protected Style defaultStyle() {
        return WidgetStyles.Button.DEFAULT;
    }

    /**
     * Возвращает горизонтальное выравнивание текста кнопки.
     *
     * @return выравнивание (default {@code CENTER})
     */
    public Alignment textAlignment() {
        return textAlignment;
    }

    /**
     * Задаёт горизонтальное выравнивание текста кнопки.
     *
     * <p>Нужно строкам списков (опции ComboBox — влево, {@code START}),
     * обычные кнопки остаются центрированными. {@code null} нормализуется
     * в {@code CENTER}.</p>
     *
     * @param textAlignment выравнивание текста
     * @return эта кнопка для fluent-настройки
     */
    public Button textAlignment(Alignment textAlignment) {
        Alignment normalized = textAlignment == null
                ? Alignment.CENTER
                : textAlignment;
        if (this.textAlignment == normalized) return this;
        this.textAlignment = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * Возвращает, рисуется ли trailing-шеврон в правом слоте кнопки.
     *
     * @return {@code true}, если шеврон виден (default {@code false})
     */
    public boolean chevronVisible() {
        return chevronVisible;
    }

    /**
     * Показывает или прячет trailing-шеврон: отдельный слот справа через
     * layout (текст ужимается, а не едет вместе с глифом), а не пробел
     * в тексте. Нужно хедерам dropdown/ComboBox.
     *
     * @param chevronVisible {@code true}, чтобы рисовать шеврон справа
     * @return эта кнопка для fluent-настройки
     */
    public Button chevronVisible(boolean chevronVisible) {
        if (this.chevronVisible == chevronVisible) return this;
        this.chevronVisible = chevronVisible;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * Возвращает направление шеврона: вверх ({@code true}) или вниз.
     *
     * @return направление шеврона
     */
    public boolean chevronUp() {
        return chevronUp;
    }

    /**
     * Задаёт направление шеврона (вверх — открытый список, вниз — закрытый).
     *
     * @param chevronUp {@code true} для шеврона вверх
     * @return эта кнопка для fluent-настройки
     */
    public Button chevronUp(boolean chevronUp) {
        if (this.chevronUp == chevronUp) return this;
        this.chevronUp = chevronUp;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    /** Цвет стандартной стрелки. Составные контролы могут оформить её отдельно от текста. */
    protected ColorView chevronColor() {
        return textColor();
    }

    @Override
    public void previewStyleState(WidgetState state) {
        previewState(state, StylePart.INTERACTION_STATES);
    }

    /** Локальная декларация для XAML и BAML. Общий шаблон темы не сохраняется на экземпляре. */
    public Template template() {
        return template;
    }

    /** Устанавливает локальное оформление. При ошибке сохраняет последнее рабочее дерево. */
    public Button template(Template next) {
        if (getClass() != Button.class) throw new IllegalStateException("Only Button supports Button.Template.");
        if (templateClosed) throw new IllegalStateException("Button template session is closed.");
        if (template == next) return this;
        if (next == null) {
            template = null;
            themeTemplate = null;
            if (themeDefinition() == null) replaceVisual(null);
            else refreshTemplate();
        } else {
            replaceVisual(new ControlVisual(this, next));
            template = next;
            themeTemplate = null;
        }
        return this;
    }

    /** Передаёт загрузчик экрана для разрешения текстур и привязок шаблона темы. */
    public void templateLoader(XamlLoader loader) {
        templateLoader = loader;
    }

    /** Причина отказа последнего шаблона темы либо null при успешной загрузке. */
    public String templateProblem() {
        return templateProblem;
    }

    private ButtonTemplate themeDefinition() {
        return themeEnabled() && uiContext() != null && uiContext().theme() instanceof StylePack pack
                ? pack.buttonTemplate() : null;
    }

    private void refreshTemplate() {
        if (getClass() != Button.class || template != null || templateClosed) return;
        var next = themeDefinition();
        if (themeTemplate == next) return;
        themeTemplate = next;
        if (next == null) {
            replaceVisual(null);
            return;
        }
        // Вложенный составной виджет может создать служебную кнопку вне декларации.
        for (Widget parent = parent(); parent != null; parent = parent.parent()) {
            if (parent.getClass() == Button.class) {
                if (visual != null) replaceVisual(null);
                return;
            }
        }
        try {
            var loader = templateLoader != null ? templateLoader : new XamlLoader(Xaml.defaultSchema(), null);
            replaceVisual(new ControlVisual(this, loader.buttonTemplate(next)));
        } catch (RuntimeException failure) {
            templateProblem = failure.getMessage();
            System.getLogger(Button.class.getName()).log(System.Logger.Level.WARNING,
                    "Button ''{0}'' rejected ControlTemplate: {1}", id(), templateProblem);
        }
    }

    private void replaceVisual(ControlVisual next) {
        if (next != null) {
            try {
                ChildSlot.attach(this, next.root);
                next.arrange(layoutBounds(), layoutScale);
            } catch (RuntimeException failure) {
                ChildSlot.detach(next.root);
                next.close();
                throw failure;
            }
        }
        ControlVisual previous = visual;
        visual = next;
        templateProblem = null;
        if (previous != null) {
            ChildSlot.detach(previous.root);
            previous.close();
        }
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    @Override
    public List<Widget> children() {
        return visual == null ? List.of() : visual.children;
    }

    /** События декоративного дерева получает кнопка. Составные наследники сохраняют обычный обход. */
    @Override
    public List<Widget> hitTestChildren(float x, float y) {
        return visual == null ? ZOrder.paintOrder(children()) : List.of();
    }

    @Override
    public void setUiContextInternal(UIContext context) {
        super.setUiContextInternal(context);
        if (visual != null) visual.root.setUiContextInternal(context);
        refreshTemplate();
    }

    @Override
    public Button text(String text) {
        super.text(text);
        if (visual != null) visual.update(this);
        return this;
    }

    @Override
    public Button richText(RichText text) {
        super.richText(text);
        if (visual != null) visual.update(this);
        return this;
    }

    @Override
    public Button enabled(boolean enabled) {
        super.enabled(enabled);
        if (visual != null) visual.update(this);
        return this;
    }

    @Override
    public void tick(FrameContext frame) {
        super.tick(frame);
        refreshTemplate();
        if (visual != null) visual.root.tick(frame);
    }

    @Override
    public void arrange(RectView bounds) {
        super.arrange(bounds);
        ControlVisual previous = visual;
        refreshTemplate();
        if (visual != null && visual == previous) {
            visual.update(this);
            visual.arrange(layoutBounds(), layoutScale);
        }
    }

    @Override
    protected boolean preparePaint(RenderContext context) {
        if (!super.preparePaint(context)) return false;
        refreshTemplate();
        if (visual != null) visual.update(this);
        return true;
    }

    /** Закрывает подписки и освобождает виджеты вместе с сессией экрана. */
    public void closeTemplate() {
        templateClosed = true;
        templateLoader = null;
        themeTemplate = null;
        if (visual != null) replaceVisual(null);
    }

    @Override
    public void dispose() {
        closeTemplate();
        super.dispose();
    }

    @Override
    protected void paintSurface(DrawScope draw) {
        if (visual == null) super.paintSurface(draw);
    }

    @Override
    public void measure(LayoutContext context) {
        if (visibility() == Visibility.COLLAPSED) {
            setDesiredSize(0.0f, 0.0f);
            return;
        }
        layoutScale = context.scale();
        applyTheme();
        refreshTemplate();
        float textWidth = TextEngine.measureLineWidth(preparedLabel());
        float textHeight = intrinsicTextHeight();
        float trailingSlot = chevronVisible ? CHEVRON_SLOT_WIDTH : 0.0f;
        measurePaddedContent(context, textWidth + trailingSlot, textHeight);
        if (visual != null) {
            visual.update(this);
            visual.root.measureCached(context);
            var size = visual.root.desiredSize();
            setDesiredSize(resolveDesiredSize(context, Math.max(size.width(), desiredSize().width()),
                    Math.max(size.height(), desiredSize().height())));
        }
    }

    @Override
    protected void paintContent(DrawScope draw) {
        if (visual == null) renderButtonText(draw);
        else renderChildWithInheritedTransform(draw.context(), visual.root);
    }

    /**
     * Рисует центрированный текст кнопки.
     *
     * <p>Используется кнопкой и наследниками с тем же текстовым layout
     * (toggle button, tool button). При видимом шевроне текст прижимается
     * влево и ужимается левее шеврон-слота, а сам шеврон рисуется справа.</p>
     *
     * @param draw draw scope виджета
     */
    protected void renderButtonText(DrawScope draw) {
        RichText textValue = preparedLabel();
        if (textValue == null || textValue.isEmpty()) {
            renderChevron(draw);
            return;
        }
        EdgeInsets padding = layoutStyle().padding();
        // Вертикальный отступ задаёт желаемую высоту. При сжатии сохраняем место для глифов.
        float y = layoutBounds().y() + padding.top();
        float height = Math.max(0, layoutBounds().height() - padding.vertical());
        float reservedRight = chevronVisible ? CHEVRON_SLOT_WIDTH : 0.0f;
        float contentX = layoutBounds().x() + padding.left() + textPaddingX();
        float contentWidth = Math.max(0.0f, layoutBounds().width() - padding.horizontal()
                - textPaddingX() - Math.max(textPaddingX(), reservedRight));
        if (contentWidth <= 0.0f) {
            renderChevron(draw);
            return;
        }
        float textWidth = TextEngine.measureLineWidth(draw.context(), textValue);
        float textHeight = TextEngine.measureTextHeight(draw.context(), textValue);
        float drawWidth = Math.min(contentWidth, Math.max(0.0f, textWidth));
        float drawHeight = Math.min(Math.max(0.0f, height), Math.max(0.0f, textHeight));
        if (drawWidth <= 0.0f || drawHeight <= 0.0f) {
            renderChevron(draw);
            return;
        }
        float drawX;
        if (chevronVisible) {
            drawX = contentX;
        } else if (textAlignment == Alignment.START) {
            drawX = contentX;
        } else if (textAlignment == Alignment.END) {
            drawX = contentX + Math.max(0.0f, contentWidth - drawWidth);
        } else {
            drawX = contentX + Math.max(0.0f, contentWidth - drawWidth) * 0.5f;
        }
        float drawY = y + Math.max(0.0f, height - drawHeight) * 0.5f;
        renderLabel(draw, textValue, contentX, y, contentWidth, height,
                drawX, drawY, drawWidth, drawHeight);
        renderChevron(draw);
    }

    /**
     * Рисует trailing-шеврон в правом слоте кнопки.
     *
     * <p>Шеврон — два stroke-отрезка (уголок вверх/вниз), а не filled
     * треугольник: совпадает с референсом и не зависит от шрифта.
     * No-op, если слот выключен или кнопке не хватило места.</p>
     *
     * @param draw draw scope виджета
     */
    protected void renderChevron(DrawScope draw) {
        if (draw == null || !chevronVisible) return;
        float x = layoutBounds().x();
        float y = layoutBounds().y();
        float width = layoutBounds().width();
        float height = layoutBounds().height();
        if (width < CHEVRON_SLOT_WIDTH || height <= 0.0f) return;
        float centerX = x + width - layoutStyle().padding().right() - textPaddingX() - CHEVRON_GLYPH_SIZE * 0.5f;
        EdgeInsets padding = layoutStyle().padding();
        float centerY = y + padding.top() + (height - padding.vertical()) * 0.5f;
        float half = CHEVRON_GLYPH_SIZE * 0.5f - 1.0f;
        float rise = CHEVRON_GLYPH_SIZE * 0.25f;
        Paint paint = Paint.stroke(chevronColor(), 1.25f);
        if (chevronUp) {
            draw.line(centerX - half, centerY + rise, centerX, centerY - rise, paint);
            draw.line(centerX, centerY - rise, centerX + half, centerY + rise, paint);
        } else {
            draw.line(centerX - half, centerY - rise, centerX, centerY + rise, paint);
            draw.line(centerX, centerY + rise, centerX + half, centerY - rise, paint);
        }
    }
}

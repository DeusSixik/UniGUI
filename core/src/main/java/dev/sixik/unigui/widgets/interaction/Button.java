package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.layout.Alignment;
import dev.sixik.unigui.api.layout.EdgeInsets;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.render.*;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.visual.BackgroundKind;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.widgets.WidgetStyles;
import dev.sixik.unigui.widgets.containers.SurfaceWidget;
import dev.sixik.unigui.xaml.XamlWidget;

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
public class Button extends ButtonBase<Button> {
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

    @Override
    public void measure(LayoutContext context) {
        if (visibility() == Visibility.COLLAPSED) {
            setDesiredSize(0.0f, 0.0f);
            return;
        }
        applyTheme();
        float textWidth = TextEngine.measureLineWidth(preparedLabel());
        float textHeight = intrinsicTextHeight();
        float trailingSlot = chevronVisible ? CHEVRON_SLOT_WIDTH : 0.0f;
        measurePaddedContent(context, textWidth + trailingSlot, textHeight);
    }

    @Override
    protected void paintContent(DrawScope draw) {
        renderButtonText(draw);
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
        Paint paint = Paint.stroke(textColor(), 1.25f);
        if (chevronUp) {
            draw.line(centerX - half, centerY + rise, centerX, centerY - rise, paint);
            draw.line(centerX, centerY - rise, centerX + half, centerY + rise, paint);
        } else {
            draw.line(centerX - half, centerY - rise, centerX, centerY + rise, paint);
            draw.line(centerX, centerY + rise, centerX + half, centerY - rise, paint);
        }
    }
}

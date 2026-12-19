package dev.sixik.unigui.widgets.containers;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.layout.LayoutConstraints;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.Collections;
import java.util.List;

/**
 * Двусторонняя строка панели: произвольные виджеты слева и справа.
 *
 * <p>Контейнер удобен для title bars, toolbars и строк настроек: заголовки или
 * navigation-кнопки можно класть слева, а действия и controls держать у правого
 * края. Левая группа раскладывается от левого края, правая — от правого.</p>
 *
 * <p>{@link #leftWidth(float)} и {@link #rightWidth(float)} могут зафиксировать
 * ширину группы. Значение {@link LayoutConstraints#AUTO} оставляет ширину по
 * measured-size детей.</p>
 *
 * <pre>{@code
 * PanelRowWidget row = new PanelRowWidget()
 *         .rowHeight(24.0f)
 *         .gap(12.0f);
 * row.left(titleLabel);
 * row.addRight(cancelButton);
 * row.addRight(applyButton);
 * }</pre>
 */
@AiDoc(
        summary = "Two-sided row container that organizes widgets into left-aligned and right-aligned groups.",
        purpose = "Creates title bars, action toolbars, and list item rows with clear left/right separation of titles and controls.",
        useWhen = {
                "A horizontal row needs left-aligned items (titles, icons) and right-aligned items (action buttons, badges).",
                "Creating toolbar strips or list item rows with left/right justification."
        },
        criticalRules = {
                "Left widgets are laid out sequentially from left to right; right widgets are laid out from right to left.",
                "left(Widget) and right(Widget) replace the entire group on that side, while addLeft/addRight append items to the groups.",
                "Overall row height and gaps can be customized per-instance via rowHeight, gap, leftGap, rightGap."
        },
        related = {"SettingRow", "HBox", "PanelWidget"},
        examples = @AiDoc.Example(
                title = "Toolbar row with left/right groups",
                code = "PanelRowWidget row = new PanelRowWidget().rowHeight(24.0f).gap(8.0f);\nrow.left(titleLabel);\nrow.addRight(applyButton);"))
@WikiPage(
        title = "<key:panel.row.widget.title>",
        slug = "panel-row-widget",
        category = "<key:panel.row.widget.category>",
        summary = "<key:panel.row.widget.summary>",
        order = 140)
@WikiSection(title = "<key:panel.row.widget.section.overview.title>",
        markdown = "<key:panel.row.widget.section.overview.body>", order = 10)
@WikiSection(title = "<key:panel.row.widget.section.alignment.title>",
        markdown = "<key:panel.row.widget.section.alignment.body>", order = 20)
@WikiExample(title = "<key:panel.row.widget.example.toolbar.title>",
        code = "<key:panel.row.widget.example.toolbar.code>", order = 10)
@WikiLink(label = "SettingRow", target = "page:setting-row")
@WikiLink(label = "HBox", target = "page:hbox")
@WikiLink(label = "PanelWidget", target = "page:panel-widget")
@XamlWidget("PanelRowWidget")
public class PanelRowWidget extends RowLayout<PanelRowWidget> {
    public static final String STYLE_TYPE = dev.sixik.unigui.api.style.StyleIds.Widget.PANEL_ROW_WIDGET;

    private final List<Widget> leftWidgets = new ObjectArrayList<>();
    private final List<Widget> rightWidgets = new ObjectArrayList<>();
    private final List<Widget> leftWidgetsView = Collections.unmodifiableList(leftWidgets);
    private final List<Widget> rightWidgetsView = Collections.unmodifiableList(rightWidgets);

    private float leftGap = DEFAULT_GAP;
    private float rightGap = DEFAULT_GAP;

    /**
     * Создаёт пустую двустороннюю строку.
     */
    public PanelRowWidget() {
    }

    /**
     * Создаёт строку с одним виджетом слева и одним справа.
     *
     * @param left  начальный левый виджет
     * @param right начальный правый виджет
     */
    public PanelRowWidget(Widget left, Widget right) {
        left(left);
        right(right);
    }

    @Override
    protected PanelRowWidget self() {
        return this;
    }

    /**
     * Возвращает неизменяемое представление левой группы.
     *
     * @return виджеты слева в порядке раскладки
     */
    @Override
    public List<Widget> leftWidgets() {
        return leftWidgetsView;
    }

    /**
     * Возвращает неизменяемое представление правой группы.
     *
     * @return виджеты справа в порядке добавления
     */
    @Override
    public List<Widget> rightWidgets() {
        return rightWidgetsView;
    }

    /**
     * Заменяет левую группу одним виджетом.
     *
     * @param widget новый левый виджет; {@code null} просто очищает группу
     * @return эта строка для fluent-настройки
     */
    @WikiMethod(order = 10, title = "<key:panel.row.widget.method.left.title>", summary = "<key:panel.row.widget.method.left>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Groups", sectionOrder = 10, order = 10, summary = "Replaces left group with a single widget.")
    public PanelRowWidget left(@WikiParameter(description = "<key:panel.row.widget.param.left>") Widget widget) {
        return replaceSide(widget, leftWidgets, rightWidgets);
    }

    /**
     * Заменяет правую группу одним виджетом.
     *
     * @param widget новый правый виджет; {@code null} просто очищает группу
     * @return эта строка для fluent-настройки
     */
    @WikiMethod(order = 20, title = "<key:panel.row.widget.method.right.title>", summary = "<key:panel.row.widget.method.right>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Groups", sectionOrder = 10, order = 20, summary = "Replaces right group with a single widget.")
    public PanelRowWidget right(@WikiParameter(description = "<key:panel.row.widget.param.right>") Widget widget) {
        return replaceSide(widget, rightWidgets, leftWidgets);
    }

    /**
     * Добавляет виджет в левую группу.
     *
     * @param widget виджет для добавления; {@code null} игнорируется
     * @return эта строка для fluent-настройки
     */
    @WikiMethod(order = 30, title = "<key:panel.row.widget.method.add_left.title>", summary = "<key:panel.row.widget.method.add_left>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Groups", sectionOrder = 10, order = 30, summary = "Appends widget to left group.")
    public PanelRowWidget addLeft(@WikiParameter(description = "<key:panel.row.widget.param.child>") Widget widget) {
        return addToSide(widget, leftWidgets, rightWidgets);
    }

    /**
     * Добавляет виджет в правую группу.
     *
     * @param widget виджет для добавления; {@code null} игнорируется
     * @return эта строка для fluent-настройки
     */
    @WikiMethod(order = 40, title = "<key:panel.row.widget.method.add_right.title>", summary = "<key:panel.row.widget.method.add_right>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Groups", sectionOrder = 10, order = 40, summary = "Appends widget to right group.")
    public PanelRowWidget addRight(@WikiParameter(description = "<key:panel.row.widget.param.child>") Widget widget) {
        return addToSide(widget, rightWidgets, leftWidgets);
    }

    /**
     * Очищает левую группу.
     *
     * @return эта строка для fluent-настройки
     */
    public PanelRowWidget clearLeft() {
        return left(null);
    }

    /**
     * Очищает правую группу.
     *
     * @return эта строка для fluent-настройки
     */
    public PanelRowWidget clearRight() {
        return right(null);
    }

    /**
     * Возвращает gap между элементами левой группы.
     *
     * @return left-side item gap
     */
    @Override
    public float leftGap() {
        return leftGap;
    }

    /**
     * Задаёт gap между элементами левой группы.
     *
     * @param leftGap gap в пикселях UI-пространства
     * @return эта строка для fluent-настройки
     */
    @XamlProperty(value = "leftGap", category = "Layout", defaultValue = "8", description = "Gap between widgets in the left group.")
    public PanelRowWidget leftGap(float leftGap) {
        float normalized = normalizeGap(leftGap, DEFAULT_GAP);
        if (this.leftGap == normalized) return this;
        this.leftGap = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * Возвращает gap между элементами правой группы.
     *
     * @return right-side item gap
     */
    @Override
    public float rightGap() {
        return rightGap;
    }

    /**
     * Задаёт gap между элементами правой группы.
     *
     * @param rightGap gap в пикселях UI-пространства
     * @return эта строка для fluent-настройки
     */
    @XamlProperty(value = "rightGap", category = "Layout", defaultValue = "8", description = "Gap between widgets in the right group.")
    public PanelRowWidget rightGap(float rightGap) {
        float normalized = normalizeGap(rightGap, DEFAULT_GAP);
        if (this.rightGap == normalized) return this;
        this.rightGap = normalized;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }

    @Override
    public void dispose() {
        leftWidgets.clear();
        rightWidgets.clear();
        super.dispose();
    }

    private PanelRowWidget replaceSide(Widget widget, List<Widget> target, List<Widget> other) {
        addToSide(widget, target, other);
        for (int i = target.size() - 1; i >= 0; i--) {
            if (target.get(i) != widget) replacePart(target.remove(i), null);
        }
        return this;
    }

    private PanelRowWidget addToSide(Widget widget, List<Widget> target, List<Widget> other) {
        if (widget == null || target.contains(widget)) return this;
        if (!other.remove(widget)) replacePart(null, widget);
        target.add(widget);
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return this;
    }
}

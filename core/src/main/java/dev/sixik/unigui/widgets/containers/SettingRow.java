package dev.sixik.unigui.widgets.containers;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.layout.LayoutConstraints;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;

import java.util.List;

/**
 * Удобная строка настройки: подпись слева и control/parameter widget справа.
 *
 * <p>Слева находится встроенная подпись {@link Label}. Справа можно разместить
 * один виджет. Нажатие на подпись переводит фокус на этот виджет.</p>
 *
 * <p>Если на любой стороне нужно несколько произвольных виджетов, используй
 * {@link PanelRowWidget} напрямую.</p>
 *
 * <pre>{@code
 * SettingRow volume = new SettingRow("Volume", new Slider())
 *         .controlWidth(96.0f)
 *         .rowHeight(24.0f);
 * }</pre>
 */
@AiDoc(
        summary = "Specialized settings row holding a label on the left and an interactive control on the right.",
        purpose = "Streamlines creating options dialogs, settings panes, and parameter forms with automatic label focus forwarding.",
        useWhen = {
                "Building configuration forms with key-value or label-control rows.",
                "Creating preferences screens where clicking on the label should automatically focus the control widget."
        },
        criticalRules = {
                "The left slot is reserved for an integrated Label, while the right slot holds the interactive control widget.",
                "Clicking the label automatically focuses the right-side control via label.focusTarget(control).",
                "For multiple widgets per side, use PanelRowWidget directly instead of SettingRow."
        },
        related = {"PanelRowWidget", "VBox", "Box"},
        examples = @AiDoc.Example(
                title = "Setting row for slider control",
                code = "SettingRow row = new SettingRow(\"Master Volume\", volumeSlider).controlWidth(120.0f);"))
@WikiPage(
        title = "<key:setting.row.title>",
        slug = "setting-row",
        category = "<key:setting.row.category>",
        summary = "<key:setting.row.summary>",
        order = 150)
@WikiSection(title = "<key:setting.row.section.overview.title>",
        markdown = "<key:setting.row.section.overview.body>", order = 10)
@WikiSection(title = "<key:setting.row.section.focus.title>",
        markdown = "<key:setting.row.section.focus.body>", order = 20)
@WikiExample(title = "<key:setting.row.example.basic.title>",
        code = "<key:setting.row.example.basic.code>", order = 10)
@WikiLink(label = "PanelRowWidget", target = "page:panel-row-widget")
@WikiLink(label = "VBox", target = "page:vbox")
@WikiLink(label = "Box", target = "page:box")
@XamlWidget("SettingRow")
public class SettingRow extends RowLayout<SettingRow> {
    public static final String STYLE_TYPE = dev.sixik.unigui.api.style.StyleIds.Widget.SETTING_ROW;

    private final Label label = new Label();
    private final List<Widget> labels = List.of(label);
    private List<Widget> controls = List.of();

    @Override
    protected SettingRow self() {
        return this;
    }

    @Override
    protected List<Widget> leftWidgets() {
        return labels;
    }

    @Override
    protected List<Widget> rightWidgets() {
        return controls;
    }

    /**
     * Создаёт пустую строку настройки с готовым label слева.
     */
    public SettingRow() {
        replacePart(null, label);
    }

    /**
     * Создаёт строку настройки с plain-text подписью и control'ом.
     *
     * @param labelText текст подписи
     * @param control   виджет управления справа
     */
    public SettingRow(String labelText, Widget control) {
        this();
        labelText(labelText);
        control(control);
    }

    /**
     * Создаёт строку настройки с rich-text подписью и control'ом.
     *
     * @param labelText rich-text подпись
     * @param control   виджет управления справа
     */
    public SettingRow(RichText labelText, Widget control) {
        this();
        labelText(labelText);
        control(control);
    }

    /**
     * Возвращает label, который расположен слева.
     *
     * @return live label строки
     */
    @WikiMethod(order = 10, title = "<key:setting.row.method.label.title>", summary = "<key:setting.row.method.label>")
    @WikiReturn("<key:setting.row.method.label.return>")
    @AiDoc(section = "Components", sectionOrder = 10, order = 10, summary = "Returns the live Label instance.")
    public Label label() {
        return label;
    }

    /**
     * Возвращает plain-text подпись label'а.
     *
     * @return текущий текст подписи
     */
    public String labelText() {
        return label.text();
    }

    /**
     * Задаёт plain-text подпись label'а.
     *
     * @param labelText новый текст подписи
     * @return эта строка для fluent-настройки
     */
    @XamlProperty(value = "labelText", category = "Content", defaultValue = "", description = "Plain text shown in the setting label.")
    @WikiMethod(order = 20, title = "<key:setting.row.method.label_text.title>", summary = "<key:setting.row.method.label_text>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Components", sectionOrder = 10, order = 20, summary = "Sets plain text for setting label.")
    public SettingRow labelText(@WikiParameter(description = "<key:setting.row.param.label_text>") String labelText) {
        label.text(labelText);
        return this;
    }

    /**
     * Возвращает rich-text подпись label'а.
     *
     * @return текущий rich text
     */
    public RichText labelRichText() {
        return label.richText();
    }

    /**
     * Задаёт rich-text подпись label'а.
     *
     * @param labelText новый rich text
     * @return эта строка для fluent-настройки
     */
    public SettingRow labelText(RichText labelText) {
        label.richText(labelText);
        return this;
    }

    /**
     * Возвращает control, расположенный справа.
     *
     * @return текущий control или {@code null}
     */
    public Widget control() {
        return controls.isEmpty() ? null : controls.get(0);
    }

    /**
     * Заменяет control справа и обновляет focus target label'а.
     *
     * @param control новый control или {@code null}
     * @return эта строка для fluent-настройки
     */
    @WikiMethod(order = 30, title = "<key:setting.row.method.control.title>", summary = "<key:setting.row.method.control>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Components", sectionOrder = 10, order = 30, summary = "Sets right-side control widget and wires focus redirection.")
    public SettingRow control(@WikiParameter(description = "<key:setting.row.param.control>") Widget control) {
        if (control() == control) return this;
        replacePart(control(), control);
        controls = control == null ? List.of() : List.of(control);
        label.focusTarget(control);
        return this;
    }

    @Override
    public void dispose() {
        label.focusTarget(null);
        controls = List.of();
        super.dispose();
    }

    /**
     * Возвращает предпочитаемую ширину control-группы.
     *
     * @return ширина control'а или {@link LayoutConstraints#AUTO}
     */
    public float controlWidth() {
        return rightWidth();
    }

    /**
     * Задаёт предпочитаемую ширину control-группы.
     *
     * @param controlWidth ширина control'а или {@link LayoutConstraints#AUTO}
     * @return эта строка для fluent-настройки
     */
    @XamlProperty(value = "controlWidth", category = "Layout", defaultValue = "auto", description = "Preferred width of the right-side control group.")
    @WikiMethod(order = 40, title = "<key:setting.row.method.control_width.title>", summary = "<key:setting.row.method.control_width>")
    @WikiReturn("<key:widget.base.method.fluent.return>")
    @AiDoc(section = "Sizing", sectionOrder = 20, order = 40, summary = "Sets preferred width for right control group.")
    public SettingRow controlWidth(@WikiParameter(description = "<key:setting.row.param.control_width>") float controlWidth) {
        rightWidth(controlWidth);
        return this;
    }

    /**
     * Alias для {@link #controlWidth(float)}.
     *
     * @param width ширина правого parameter/control блока
     * @return эта строка для fluent-настройки
     */
    public SettingRow parameterWidth(float width) {
        return controlWidth(width);
    }

    /**
     * Возвращает ширину control'а к auto-sizing.
     *
     * @return эта строка для fluent-настройки
     */
    public SettingRow autoControlWidth() {
        return controlWidth(LayoutConstraints.AUTO);
    }
}

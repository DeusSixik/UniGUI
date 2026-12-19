package dev.sixik.unigui.widgets.containers;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.xaml.XamlWidget;

/**
 * Одномерный flex-контейнер без переноса строк.
 *
 * <p>{@code LinearBox} синхронизирует своё {@code orientation/spacing} с
 * {@link dev.sixik.unigui.api.layout.LayoutStyle}: горизонтальная ориентация
 * использует {@code FlexDirection.ROW} и {@code columnGap}, вертикальная —
 * {@code FlexDirection.COLUMN} и {@code rowGap}. Остальные flex-свойства детей
 * задаются через {@code child.layout(style -> ...)}.</p>
 *
 * <p>Для обычного кода чаще используются готовые наследники {@link HBox} и
 * {@link VBox}. Сам {@code LinearBox} удобен, когда направление нужно менять
 * динамически.</p>
 *
 * <p>The panel is transparent by default. Background and border visibility are independent.</p>
 *
 * @see HBox
 * @see VBox
 * @see WrapPanel
 * @see SurfaceWidget
 */
@AiDoc(
        summary = "One-dimensional flex container arranging children sequentially along a main axis without wrapping.",
        purpose = "Synchronizes orientation and spacing into LayoutStyle flex properties. Supports opt-in Surface styling.",
        useWhen = {
                "Arrange widgets in a single row or column when orientation can change dynamically.",
                "Prefer VBox or HBox subclasses for static orientation."
        },
        criticalRules = {
                "Surface rendering is disabled by default; calling background() or border() automatically enables it.",
                "Changing orientation or spacing updates LayoutStyle and invalidates layout."
        },
        related = {"VBox", "HBox", "FlexBox", "WrapPanel", "SurfaceWidget"},
        examples = @AiDoc.Example(
                title = "Create LinearBox",
                code = "LinearBox box = new LinearBox(Orientation.HORIZONTAL).spacing(6.0f);"))
@WikiPage(
        title = "<key:linear.box.title>",
        slug = "linear-box",
        category = "<key:linear.box.category>",
        summary = "<key:linear.box.summary>",
        order = 40)
@WikiSection(title = "<key:linear.box.section.overview.title>",
        markdown = "<key:linear.box.section.overview.body>", order = 10)
@WikiSection(title = "<key:linear.box.section.surface.title>",
        markdown = "<key:linear.box.section.surface.body>", order = 20)
@WikiExample(title = "<key:linear.box.example.basic.title>",
        code = "<key:linear.box.example.basic.code>", order = 10)
@WikiLink(label = "VBox", target = "page:vbox")
@WikiLink(label = "HBox", target = "page:hbox")
@WikiLink(label = "FlexBox", target = "page:flex-box")
@XamlWidget("LinearBox")
public class LinearBox extends LinearLayout<LinearBox> implements ChildContainer {
    public static final String STYLE_TYPE = dev.sixik.unigui.api.style.StyleIds.Widget.LINEAR_BOX;

    /**
     * Создаёт линейный контейнер с заданной ориентацией.
     *
     * @param orientation направление раскладки; {@code null} трактуется как {@link Orientation#VERTICAL}
     */
    @WikiMethod(order = 10, title = "<key:linear.box.method.ctor.title>", summary = "<key:linear.box.method.ctor.summary>")
    @AiDoc(section = "Lifecycle", sectionOrder = 10, order = 10, summary = "Creates a LinearBox with the specified orientation.")
    public LinearBox(@WikiParameter(description = "<key:linear.box.method.orientation.param>") Orientation orientation) {
        super(orientation);
    }

    @Override
    public void addChild(Widget child) {
        parts.add(child);
    }

    @Override
    public void insertChild(int index, Widget child) {
        parts.insert(index, child);
    }

    @Override
    public void removeChild(Widget child) {
        parts.remove(child);
    }

    @Override
    public void clearChildren() {
        parts.clear();
    }
}

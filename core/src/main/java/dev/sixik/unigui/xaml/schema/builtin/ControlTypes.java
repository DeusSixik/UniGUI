package dev.sixik.unigui.xaml.schema.builtin;

import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.style.CheckboxMarkShape;
import dev.sixik.unigui.api.style.StylePart;
import dev.sixik.unigui.api.widget.CheckboxState;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.display.Separator;
import dev.sixik.unigui.widgets.feedback.*;
import dev.sixik.unigui.widgets.interaction.*;
import dev.sixik.unigui.widgets.navigation.MenuBar;
import dev.sixik.unigui.widgets.navigation.ToolBar;
import dev.sixik.unigui.xaml.bind.XamlCommand;
import dev.sixik.unigui.xaml.schema.*;

import static dev.sixik.unigui.xaml.schema.builtin.Types.singleContent;
import static dev.sixik.unigui.xaml.schema.builtin.Types.type;

/**
 * Интерактивные элементы и оверлеи: кнопки, поля ввода, переключатели, слайдеры, окна, всплывающие слои.
 */
final class ControlTypes {
    private ControlTypes() {
    }

    static void register(Schema schema) {
        schema.define("Button", () -> buttonParts(button(type("Button", Button.class, Button::new)),
                StylePart.BUTTON)
                .slot(SlotInfo.template("Template", new TemplateSlot<Button>() {
                    @Override
                    public void accept(Button parent, Template template) {
                        parent.template(template);
                    }

                    @Override
                    public Template current(Button parent) {
                        return parent.template();
                    }
                }, "Button visuals. Use a ControlTemplate with optional Background and Label."))
                .exportsChildren(button -> java.util.List.of())
                .build());
        schema.define("ToggleButton", () -> buttonParts(toggleButton(type("ToggleButton", ToggleButton.class, ToggleButton::new)),
                StylePart.TOGGLE_BUTTON).build());
        schema.define("ToggleSwitch", () -> toggleButton(type("ToggleSwitch", ToggleSwitch.class, ToggleSwitch::new))
                .describe("Toggle Switch", "Controls", "Switch-style checked/unchecked control.").build());
        schema.define("Checkbox", ControlTypes::checkbox);
        schema.define("RadioButton", () -> button(type("RadioButton", RadioButton.class, RadioButton::new))
                .describe("Radio Button", "Controls",
                        "Single radio option; group membership is currently wired by Java hosts.").build());
        schema.define("ComboBox", () -> Types.composite(type("ComboBox", ComboBox.class, ComboBox::new), StylePart.COMBO_BOX)
                .describe("Combo Box", "Controls",
                        "Selectable dropdown list. Use the items attribute for simple string options.")
                .reads("items", combo -> String.join("|", combo.items()))
                .propertyWithContext("onSelectionChanged", Converters.STRING, (widget, name, context) -> {
                    var command = command("onSelectionChanged", name, context);
                    widget.onSelectionChanged(event -> command.execute(widget, event));
                }, change("selectedIndex:int", "another option is selected")).build());
        schema.define("DropDownBox", ControlTypes::dropDownBox);
        schema.define("TreeListPicker", () -> type("TreeListPicker", TreeListPicker.class, TreeListPicker::new)
                .describe("Tree List Picker", "Controls",
                        "Combo-box picker for path-like tree values. Use the items attribute for simple XML lists.").build());
        schema.define("DatePicker", () -> type("DatePicker", DatePicker.class, DatePicker::new)
                .describe("Date Picker", "Controls",
                        "ISO-8601 date input with previous/next buttons and popup calendar.")
                .reads("value", widget -> widget.value() == null ? null : widget.value().toString()).build());
        schema.define("ColorPicker", () -> type("ColorPicker", ColorPicker.class, ColorPicker::new)
                .describe("Color Picker", "Controls",
                        "Color selection control with HSV and ARGB editing modes.").build());
        schema.define("Slider", ControlTypes::slider);
        schema.define("ProgressBar", ControlTypes::progressBar);
        schema.define("ScrollBar", () -> Types.bindableParts(type("ScrollBar", ScrollBar.class, ScrollBar::new), StylePart.SCROLL_BAR)
                .property("trackThickness", Converters.FLOAT, ScrollBar::trackThickness, Meta.category("Appearance"))
                .reads("trackThickness", ScrollBar::trackThickness)
                .property("thumbRadius", Converters.FLOAT, ScrollBar::thumbRadius, Meta.category("Appearance"))
                .reads("thumbRadius", ScrollBar::thumbRadius)
                .describe("Scroll Bar", "Controls", "Scroll position with a thumb sized by pageSize.")
                .property("trackColor", Converters.COLOR, (bar, color) -> bar.trackColor().set(color))
                .property("thumbColor", Converters.COLOR, (bar, color) -> bar.thumbColor().set(color))
                .property("thumbHoverColor", Converters.COLOR, (bar, color) -> bar.thumbHoverColor().set(color))
                .reads("trackColor", ScrollBar::trackColor)
                .reads("thumbColor", ScrollBar::thumbColor)
                .reads("thumbHoverColor", ScrollBar::thumbHoverColor)
                .bindable("value")
                .notifies("value", (bar, onChange) -> bar.onValueChanged(event -> onChange.accept(bar.value())))
                .build());
        schema.define("Spinner", () -> indicator(type("Spinner", Spinner.class, Spinner::new)).build());
        schema.define("LoadingIndicator", () -> indicator(type("LoadingIndicator", LoadingIndicator.class, LoadingIndicator::new))
                .describe("Loading Indicator", "Feedback",
                        "Animated activity indicator for spinner, dots and bar states.").build());
        schema.define("Toast", ControlTypes::toast);
        schema.define("NotificationView", ControlTypes::notificationView);
        schema.define("ContextMenu", ControlTypes::contextMenu);
        schema.define("OverlayLayer", ControlTypes::overlayLayer);
        schema.define("Popup", ControlTypes::popup);
        schema.define("Tooltip", () -> type("Tooltip", Tooltip.class, Tooltip::new)
                .describe("Tooltip", "Feedback", "Text tooltip overlay; anchor is wired by code.").build());
        schema.define("WindowWidget", ControlTypes::windowWidget);

        schema.define("TextInput", () -> textInput(type("TextInput", TextInput.class, TextInput::new)
                .describe("Text Input", "Controls", "Single-line editable text input.")).build());
        schema.define("TextField", () -> textInput(type("TextField", TextField.class, TextField::new)).build());
        schema.define("NumberField", () -> textInput(type("NumberField", NumberField.class, NumberField::new)
                .describe("Number Field", "Controls", "Numeric text field with range and step support.")).build());
        schema.define("SearchField", () -> textInput(type("SearchField", SearchField.class, SearchField::new)
                .describe("Search Field", "Controls",
                        "Single-line search input with submit and debounced change events.")).build());
        schema.define("PasswordField", () -> textInput(type("PasswordField", PasswordField.class, PasswordField::new)
                .describe("Password Field", "Controls", "Masked single-line password input.")
                .reads("mask", field -> String.valueOf(field.mask()))).build());
        schema.define("TimeSpanField", () -> textInput(type("TimeSpanField", TimeSpanField.class, TimeSpanField::new)
                .describe("Time Span Field", "Controls", "HH:MM:SS duration input.")
                .reads("value", field -> {
                    long seconds = field.value().getSeconds();
                    return String.format("%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
                })).build());
        schema.define("TextArea", () -> type("TextArea", TextArea.class, TextArea::new)
                .describe("Text Area", "Controls", "Multiline editable text control.").build());
        schema.define("CodeEditor", () -> Types.composite(type("CodeEditor", CodeEditor.class, CodeEditor::new), StylePart.CODE_EDITOR)
                .describe("Code Editor", "Controls", "Line-numbered source editor.").build());
        schema.define("XmlCodeEditor", () -> Types.composite(type("XmlCodeEditor", XmlCodeEditor.class, XmlCodeEditor::new), StylePart.XML_CODE_EDITOR)
                .describe("XML Code Editor", "Controls", "XML-aware source editor.").build());

        schema.define("MenuBar", () -> type("MenuBar", MenuBar.class, MenuBar::new)
                .describe("Menu Bar", "Navigation", "Horizontal application menu bar backed by editor commands.").build());
        schema.define("ToolBar", () -> Types.panel(type("ToolBar", ToolBar.class, ToolBar::new))
                .describe("Tool Bar", "Controls", "Compact grouped command toolbar.").build());
        schema.define("ToolButton", () -> toolButton(type("ToolButton", ToolButton.class, ToolButton::new)
                .describe("Tool Button", "Controls", "Compact toolbar button with icon/text display modes.")).build());
        schema.define("IconButton", () -> toolButton(type("IconButton", IconButton.class, IconButton::new)
                .describe("Icon Button", "Controls", "Icon-only toolbar button.")).build());
        schema.define("ToggleToolButton", () -> toolButton(type("ToggleToolButton", ToggleToolButton.class, ToggleToolButton::new)
                .describe("Toggle Tool Button", "Controls", "Toolbar button with checked active state.")).build());
    }

    private static <T extends ButtonBase<?>> TypeInfo.Builder<T> buttonParts(
            TypeInfo.Builder<T> builder, java.util.List<StylePart> parts) {
        return Types.bindableParts(builder, parts)
                .property("focusRingColor", Converters.COLOR, ButtonBase::focusRingColor)
                .reads("focusRingColor", ButtonBase::declaredFocusRingColor);
    }

    private static <T extends ButtonBase<?>> TypeInfo.Builder<T> button(TypeInfo.Builder<T> builder) {
        return builder
                .property("text", Converters.STRING, ButtonBase::text)
                .property("color", Converters.COLOR, ButtonBase::textColor)
                .property("textColor", Converters.COLOR, ButtonBase::textColor)
                .property("textPaddingX", Converters.FLOAT, ButtonBase::textPaddingX)
                .property("textPaddingY", Converters.FLOAT, ButtonBase::textPaddingY)
                .property("interactionTransitions", Converters.BOOLEAN, ButtonBase::interactionTransitions)
                .property("hoverBackground", Converters.COLOR, ButtonBase::hoverBackground)
                .property("pressedBackground", Converters.COLOR, ButtonBase::pressedBackground)
                .property("hoverTexture", Converters.TEXTURE, ButtonBase::hoverTexture)
                .property("pressedTexture", Converters.TEXTURE, ButtonBase::pressedTexture)
                .propertyWithContext("onClick", Converters.STRING, ControlTypes::bindClickCommand,
                        Meta.category("Behavior").kind(ValueKind.BINDING_OR_ACTION)
                                .description("Named command/action id invoked when the button is clicked."))
                .propertyWithContext("onHovered", Converters.STRING, (widget, name, context) -> {
                    var command = command("onHovered", name, context);
                    widget.on(PointerEnteredEvent.TYPE, event -> command.execute(widget, event));
                }, Meta.category("Behavior").kind(ValueKind.BINDING_OR_ACTION)
                        .description("Named command/action id invoked when the pointer comes over the button."))
                .propertyWithContext("onUnhovered", Converters.STRING, (widget, name, context) -> {
                    var command = command("onUnhovered", name, context);
                    widget.on(PointerExitedEvent.TYPE, event -> command.execute(widget, event));
                }, Meta.category("Behavior").kind(ValueKind.BINDING_OR_ACTION)
                        .description("Named command/action id invoked when the pointer leaves the button."))
                .bindable("text")
                .reads("textPaddingX", ButtonBase::textPaddingX)
                .reads("textPaddingY", ButtonBase::textPaddingY)
                // Состояния кнопки хранят TextureLayer; в документ идёт сама текстура.
                .reads("hoverTexture", widget -> widget.hoverTexture() == null ? null : widget.hoverTexture().texture())
                .reads("pressedTexture", widget -> widget.pressedTexture() == null ? null : widget.pressedTexture().texture());
    }

    private static void bindClickCommand(ButtonBase<?> button, String commandName, LoadContext context) {
        var command = command("onClick", commandName, context);
        button.onClick(event -> command.execute(button, event));
    }

    /**
     * Команда, которую называет свойство-действие.
     */
    private static XamlCommand command(String property, String commandName, LoadContext context) {
        String normalized = commandName == null ? "" : commandName.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(property + " command name must not be blank");
        }
        return context.commands()
                .command(normalized)
                .orElseThrow(() -> new IllegalArgumentException("Unknown XML command '" + normalized + "'"));
    }

    /**
     * Метаданные действия «значение изменилось». Такие свойства объявляются после самого значения: загрузчик применяет
     * их в порядке схемы, и начальное значение из документа команду не вызывает.
     */
    private static Meta change(String payload, String when) {
        return Meta.category("Behavior").kind(ValueKind.BINDING_OR_ACTION).payload(payload)
                .description("Named command/action id invoked when " + when + ".");
    }

    private static <T extends ButtonBase<?> & ToggleControl> TypeInfo.Builder<T> toggleButton(TypeInfo.Builder<T> builder) {
        return button(builder)
                .property("checked", Converters.BOOLEAN, ToggleControl::silentChecked)
                .property("checkedBackground", Converters.COLOR, (widget, color) -> widget.checkedBackground().set(color))
                .property("uncheckedBackground", Converters.COLOR, (widget, color) -> widget.uncheckedBackground().set(color))
                .bindable("checked")
                .notifies("checked", (widget, onChange) ->
                        widget.on(CheckedChangedEvent.TYPE, event -> onChange.accept(widget.checked())))
                .propertyWithContext("onCheckedChanged", Converters.STRING, (widget, name, context) -> {
                    var command = command("onCheckedChanged", name, context);
                    widget.on(CheckedChangedEvent.TYPE, event -> command.execute(widget, event));
                }, change("checked:bool", "the user checks or unchecks it"))
                .reads("checked", ToggleControl::checked)
                .reads("checkedBackground", ToggleControl::checkedBackground)
                .reads("uncheckedBackground", ToggleControl::uncheckedBackground);
    }

    private static TypeInfo<Checkbox> checkbox() {
        return buttonParts(toggleButton(type("Checkbox", Checkbox.class, Checkbox::new)),
                StylePart.CHECKBOX)
                .property("markShape", Converters.enumOf(CheckboxMarkShape.class), Checkbox::markShape, Meta.category("Appearance"))
                .reads("markShape", Checkbox::markShape)
                .property("state", Converters.enumOf(CheckboxState.class), Checkbox::silentState)
                .property("checked", Converters.BOOLEAN, Checkbox::silentChecked)
                .property("triState", Converters.BOOLEAN, Checkbox::triState)
                .property("boxSize", Converters.FLOAT, Checkbox::boxSize)
                .property("checkSize", Converters.FLOAT, Checkbox::checkSize)
                .property("textGap", Converters.FLOAT, Checkbox::textGap)
                .property("labelLeft", Converters.BOOLEAN, Checkbox::labelLeft)
                .reads("state", Checkbox::state)
                .reads("checked", Checkbox::checked)
                .build();
    }

    private static <T extends ToolButton> TypeInfo.Builder<T> toolButton(TypeInfo.Builder<T> builder) {
        return button(builder)
                .property("icon", Converters.STRING, ToolButton::icon)
                .property("label", Converters.STRING, ToolButton::label)
                .property("tooltip", Converters.STRING, ToolButton::tooltip)
                .property("command", Converters.STRING, ToolButton::commandId)
                .reads("command", ToolButton::commandId)
                .property("displayMode", Converters.enumOf(ToolButton.DisplayMode.class), ToolButton::displayMode)
                .property("checked", Converters.BOOLEAN, ToolButton::checked)
                .reads("checked", ToolButton::checked);
    }

    private static <T extends TextInput> TypeInfo.Builder<T> textInput(TypeInfo.Builder<T> builder) {
        return builder
                .reads("textPaddingLeft", TextInput::declaredTextPaddingLeft)
                .reads("textPaddingRight", TextInput::declaredTextPaddingRight)
                .property("text", Converters.STRING, TextInput::text,
                        Meta.category("Content").description("Editable text value."))
                .property("placeholder", Converters.STRING, TextInput::placeholder,
                        Meta.category("Content").description("Placeholder text shown while the value is empty."))
                .property("maxLength", Converters.INT, TextInput::maxLength,
                        Meta.category("Behavior").defaultValue("0")
                                .description("Maximum editable character count; 0 means unlimited."))
                .property("visualOnlyTextChanges", Converters.BOOLEAN, TextInput::visualOnlyTextChanges,
                        Meta.category("Behavior").defaultValue("false")
                                .description("Whether text changes invalidate visuals only instead of layout."))
                .property("cursorIndex", Converters.INT, TextInput::cursorIndex,
                        Meta.category("Behavior").defaultValue("0")
                                .description("Initial cursor position in the editable text."))
                .bindable("text")
                .notifies("text", (widget, onChange) ->
                        widget.on(TextChangedEvent.TYPE, event -> onChange.accept(widget.text())))
                .propertyWithContext("onTextChanged", Converters.STRING, (widget, name, context) -> {
                    var command = command("onTextChanged", name, context);
                    widget.on(TextChangedEvent.TYPE, event -> command.execute(widget, event));
                }, change("text:string", "the text changes"));
    }

    private static TypeInfo<DropDownBox> dropDownBox() {
        ChildSink<DropDownBox> content = (widget, child) -> widget.content(child);
        return singleContent(type("DropDownBox", DropDownBox.class, DropDownBox::new)
                        .describe("Drop Down Box", "Controls", "Dropdown host for arbitrary content widgets.")
                        .exportsChildren(widget -> Types.optional(widget.content())),
                content, "Single widget shown inside the dropdown content area.").build();
    }

    private static <T extends LoadingIndicator> TypeInfo.Builder<T> indicator(TypeInfo.Builder<T> builder) {
        return builder.property("trackColor", Converters.COLOR, (widget, color) -> widget.trackColor().set(color))
                .property("accentColor", Converters.COLOR, (widget, color) -> widget.accentColor().set(color))
                .property("secondaryColor", Converters.COLOR, (widget, color) -> widget.secondaryColor().set(color))
                .reads("trackColor", LoadingIndicator::trackColor)
                .reads("accentColor", LoadingIndicator::accentColor)
                .reads("secondaryColor", LoadingIndicator::secondaryColor);
    }

    private static TypeInfo<Slider> slider() {
        return Types.bindableParts(type("Slider", Slider.class, Slider::new), StylePart.SLIDER)
                .property("min", Converters.FLOAT, (widget, value) -> widget.range(value, widget.max()))
                .property("max", Converters.FLOAT, (widget, value) -> widget.range(widget.min(), value))
                .property("value", Converters.FLOAT, Slider::value)
                .property("step", Converters.FLOAT, Slider::step)
                .slot(SlotInfo.template("Template", new TemplateSlot<Slider>() {
                    @Override
                    public void accept(Slider parent, Template template) {
                        parent.template(template);
                    }

                    @Override
                    public Template current(Slider parent) {
                        return parent.template();
                    }
                }, "Slider visuals. Use a ControlTemplate with Track, optional Fill and Thumb."))
                .exportsChildren(slider -> java.util.List.of())
                .property("preferredWidth", Converters.FLOAT, Slider::preferredWidth)
                .property("preferredHeight", Converters.FLOAT, Slider::preferredHeight)
                .property("trackColor", Converters.COLOR, (widget, color) -> widget.trackColor().set(color))
                .property("fillColor", Converters.COLOR, (widget, color) -> widget.fillColor().set(color))
                .property("knobColor", Converters.COLOR, (widget, color) -> widget.knobColor().set(color))
                .property("trackThickness", Converters.FLOAT, Slider::trackThickness, Meta.category("Appearance"))
                .property("thumbThickness", Converters.FLOAT, Slider::thumbThickness, Meta.category("Appearance"))
                .property("thumbRadius", Converters.FLOAT, Slider::thumbRadius, Meta.category("Appearance"))
                .reads("trackThickness", Slider::trackThickness)
                .reads("thumbThickness", Slider::thumbThickness)
                .reads("thumbRadius", Slider::thumbRadius)
                .bindable("value")
                .notifies("value", (widget, onChange) ->
                        widget.on(SliderValueChangedEvent.TYPE, event -> onChange.accept(widget.value())))
                .reads("trackColor", Slider::trackColor)
                .reads("fillColor", Slider::fillColor)
                .reads("knobColor", Slider::knobColor)
                .propertyWithContext("onValueChanged", Converters.STRING, (widget, name, context) -> {
                    var command = command("onValueChanged", name, context);
                    widget.on(SliderValueChangedEvent.TYPE, event -> command.execute(widget, event));
                }, change("value:float", "the value changes"))
                .build();
    }

    private static TypeInfo<ProgressBar> progressBar() {
        return Types.bindableParts(type("ProgressBar", ProgressBar.class, ProgressBar::new), StylePart.PROGRESS_BAR)
                .property("trackThickness", Converters.FLOAT, ProgressBar::trackThickness, Meta.category("Appearance"))
                .reads("trackThickness", ProgressBar::trackThickness)
                .property("min", Converters.FLOAT, (widget, value) -> widget.range(value, widget.max()))
                .property("max", Converters.FLOAT, (widget, value) -> widget.range(widget.min(), value))
                .property("value", Converters.FLOAT, ProgressBar::value)
                .property("indeterminate", Converters.BOOLEAN, ProgressBar::indeterminate)
                .property("indeterminateSpeed", Converters.FLOAT, ProgressBar::indeterminateSpeed)
                .property("preferredWidth", Converters.FLOAT, ProgressBar::preferredWidth)
                .property("preferredHeight", Converters.FLOAT, ProgressBar::preferredHeight)
                .property("trackColor", Converters.COLOR, (widget, color) -> widget.trackColor().set(color))
                .property("fillColor", Converters.COLOR, (widget, color) -> widget.fillColor().set(color))
                .bindable("value")
                .reads("trackColor", ProgressBar::trackColor)
                .reads("fillColor", ProgressBar::fillColor)
                .build();
    }

    private static TypeInfo<Toast> toast() {
        return type("Toast", Toast.class, Toast::new)
                .describe("Toast", "Feedback", "Transient message card for overlay surfaces.")
                .property("open", Converters.BOOLEAN, ControlTypes::openToast,
                        Meta.category("Behavior").defaultValue("false")
                                .description("Whether the toast starts visible after XML load."))
                .reads("open", Toast::opened)
                .build();
    }

    private static TypeInfo<NotificationView> notificationView() {
        return type("NotificationView", NotificationView.class, NotificationView::new)
                .describe("Notification View", "Feedback", "Overlay host for stacked transient notification cards.")
                .property("open", Converters.BOOLEAN, ControlTypes::openNotificationView,
                        Meta.category("Behavior").defaultValue("false")
                                .description("Whether the pending notification text is shown after XML load."))
                .reads("open", NotificationView::opened)
                .build();
    }

    private static void openToast(Toast toast, boolean open) {
        if (open) toast.show();
        else toast.hide();
    }

    private static void openNotificationView(NotificationView view, boolean open) {
        if (open) view.show();
        else view.hide();
    }

    private static TypeInfo<ContextMenu> contextMenu() {
        ChildSink<ContextMenu> items = ControlTypes::addContextMenuItem;
        return type("ContextMenu", ContextMenu.class, ContextMenu::new)
                .describe("Context Menu", "Feedback", "Floating menu with button items and separators.")
                .content(items)
                .reads("open", ContextMenu::opened)
                .exportsChildren(ContextMenu::itemWidgets)
                .slot(SlotInfo.many("Items", items,
                        "Menu item widgets. Button children become actions; Separator children become menu dividers."))
                .build();
    }

    private static void addContextMenuItem(ContextMenu menu, Widget child) {
        if (child instanceof Button button) {
            menu.item(button);
        } else if (child instanceof Separator separator) {
            menu.separator(separator);
        } else {
            throw new IllegalArgumentException("ContextMenu items must be Button or Separator widgets.");
        }
    }

    private static TypeInfo<OverlayLayer> overlayLayer() {
        return type("OverlayLayer", OverlayLayer.class, OverlayLayer::new)
                .describe("Overlay Layer", "Feedback", "Root host for normal content plus popups, tooltips and windows.")
                .property("modalScrimColor", Converters.COLOR, (widget, color) -> widget.modalScrimColor().set(color),
                        Meta.category("Appearance").defaultValue("#0000007A")
                                .description("Color drawn behind the top modal window."))
                .reads("modalScrimColor", OverlayLayer::modalScrimColor)
                .content(ControlTypes::addOverlayLayerChild)
                .exportsChildren(layer -> layer.content() == null ? java.util.List.of() : layer.persistentChildren())
                .slot(SlotInfo.single("Content", ControlTypes::setOverlayLayerContent,
                        "Single base content widget rendered below overlays."))
                .slot(SlotInfo.many("Overlays", ControlTypes::addOverlayLayerOverlay,
                        layer -> layer.content() == null ? layer.persistentChildren() : java.util.List.of(),
                        "Overlay widgets rendered above the base content."))
                .build();
    }

    private static void addOverlayLayerChild(OverlayLayer layer, Widget child) {
        if (layer.content() == null) layer.content(child);
        else layer.addOverlay(child);
        layer.applyQueuedMutations();
    }

    private static void setOverlayLayerContent(OverlayLayer layer, Widget child) {
        if (layer.content() != null && layer.content() != child) {
            throw new IllegalArgumentException("Widget OverlayLayer can contain only one content child.");
        }
        layer.content(child);
        layer.applyQueuedMutations();
    }

    private static void addOverlayLayerOverlay(OverlayLayer layer, Widget child) {
        layer.addOverlay(child);
        layer.applyQueuedMutations();
    }

    private static TypeInfo<Popup> popup() {
        return singleContent(type("Popup", Popup.class, Popup::new)
                        .describe("Popup", "Feedback", "Overlay popup host for arbitrary content; anchor is wired by code.")
                        .reads("open", Popup::opened)
                        .exportsChildren(widget -> Types.optional(widget.content())),
                ControlTypes::setPopupContent, "Single widget shown inside the popup.").build();
    }

    private static void setPopupContent(Popup popup, Widget child) {
        if (popup.content() != null && popup.content() != child) {
            throw new IllegalArgumentException("Widget Popup can contain only one content child.");
        }
        popup.content(child);
        popup.applyQueuedMutations();
    }

    private static TypeInfo<WindowWidget> windowWidget() {
        return singleContent(type("WindowWidget", WindowWidget.class, WindowWidget::new)
                        .describe("Window", "Feedback", "Floating draggable and resizable overlay window.")
                        .reads("open", WindowWidget::opened)
                        .property("windowX", Converters.FLOAT, (widget, value) -> widget.position(value, widget.windowY()),
                                Meta.category("Layout").defaultValue("32")
                                        .description("Window position inside its overlay host on the X axis."))
                        .property("windowY", Converters.FLOAT, (widget, value) -> widget.position(widget.windowX(), value),
                                Meta.category("Layout").defaultValue("28")
                                        .description("Window position inside its overlay host on the Y axis."))
                        .reads("windowX", WindowWidget::windowX)
                        .reads("windowY", WindowWidget::windowY)
                        // В режиме docking содержимым окна служит его внутренний DockingRoot, а не сохраняемый виджет.
                        .exportsChildren(widget -> widget.dockingEnabled() ? java.util.List.of() : Types.optional(widget.content())),
                ControlTypes::setWindowContent, "Single widget shown inside the window body.").build();
    }

    private static void setWindowContent(WindowWidget window, Widget child) {
        if (window.content() != null && window.content() != child) {
            throw new IllegalArgumentException("Widget WindowWidget can contain only one content child.");
        }
        window.content(child);
        window.applyQueuedMutations();
    }
}

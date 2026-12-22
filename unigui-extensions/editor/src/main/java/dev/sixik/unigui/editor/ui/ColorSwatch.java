package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.event.ColorChangedEvent;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.widgets.interaction.ColorPicker;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.edit.ValueEditing;
import dev.sixik.unigui.xaml.load.ResourceScope;

/**
 * Образец цвета рядом с текстовым полем. Щелчок по образцу открывает палитру, а выбранный в ней цвет пишется в поле,
 * поэтому дальше он проходит тот же путь, что и набранный руками. Образец сам следит за текстом поля.
 */
final class ColorSwatch {
    private final ColorPicker picker = new ColorPicker();
    private final TextField field;
    private ValueEditing.ColorValue fallback;
    private ResourceScope resources;
    private boolean picking;

    /**
     * @param id       идентификатор кнопки образца
     * @param field    поле с записью цвета
     * @param fallback цвет пустого поля: запись цвета; всё остальное, включая {@code null}, означает «цвета нет»
     */
    ColorSwatch(String id, TextField field, String fallback) {
        this.field = field;
        this.fallback = parse(fallback);
        EditorStyles.styleColorPicker(picker);
        picker.preview().id(id);
        sync();
        field.onTextChanged(event -> sync());
        picker.on(ColorChangedEvent.TYPE, event -> pick());
    }

    private static ValueEditing.ColorValue parse(String text) {
        if (text == null || text.isBlank()) return null;
        try {
            return ValueEditing.ColorValue.parse(text);
        } catch (IllegalArgumentException notAColor) {
            return null;
        }
    }

    /**
     * @return виджет образца
     */
    ColorPicker widget() {
        return picker;
    }

    void fallback(ValueEditing.ColorValue value) {
        fallback = value;
        sync();
    }

    private void pick() {
        int argb = picker.argb();
        picking = true; // палитра уже показывает этот цвет: обратная запись сбила бы оттенок от округления
        try {
            field.text(new ValueEditing.ColorValue((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, argb >>> 24).format());
        } finally {
            picking = false;
        }
    }

    void resources(ResourceScope resources) {
        this.resources = resources;
        sync();
    }

    private void sync() {
        if (picking) return;
        String text = field.text().trim();
        if (resources != null && text.startsWith("{StaticResource ") && text.endsWith("}")) {
            String key = text.substring("{StaticResource ".length(), text.length() - 1).trim();
            text = resources.find(key).orElse("");
        }
        ValueEditing.ColorValue color = text.isBlank() ? fallback : parse(text);
        if (color != null) picker.rgba255(color.red(), color.green(), color.blue(), color.alpha());
        else picker.preview().background().set(EditorStyles.BG_INPUT); // привязка или недописанный цвет
    }
}

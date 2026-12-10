package dev.sixik.unigui.widgets;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.widgets.interaction.DatePicker;
import dev.sixik.unigui.widgets.interaction.DropDownBox;
import dev.sixik.unigui.widgets.interaction.IconButton;
import dev.sixik.unigui.widgets.interaction.NumberField;
import dev.sixik.unigui.widgets.interaction.PasswordField;
import dev.sixik.unigui.widgets.interaction.SearchField;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.widgets.interaction.ToggleButton;
import dev.sixik.unigui.widgets.interaction.ToolButton;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Однострочные контролы по умолчанию одной высоты, чтобы ряд из них не «прыгал».
 */
class ControlMetricsTest {
    @Test
    void singleLineControlsShareOneHeight() {
        Map<String, Widget> controls = new LinkedHashMap<>();
        controls.put("Button", new Button("A"));
        controls.put("ToggleButton", new ToggleButton("A"));
        controls.put("IconButton", new IconButton("+"));
        controls.put("ToolButton", new ToolButton("A"));
        controls.put("TextField", new TextField());
        controls.put("NumberField", new NumberField());
        controls.put("PasswordField", new PasswordField());
        controls.put("SearchField", new SearchField());
        controls.put("ComboBox", new ComboBox().items(List.of("A", "B")));
        controls.put("DropDownBox", new DropDownBox());
        controls.put("DatePicker", new DatePicker());
        controls.forEach((name, control) -> {
            control.measure(new LayoutContext(300.0f, 300.0f));
            assertEquals(ControlMetrics.CONTROL_HEIGHT, control.desiredSize().height(), 0.01f, name);
        });
    }
}

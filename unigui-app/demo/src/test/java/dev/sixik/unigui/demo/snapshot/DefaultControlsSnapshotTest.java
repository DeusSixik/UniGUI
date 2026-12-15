package dev.sixik.unigui.demo.snapshot;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.PanelWidget;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.ProgressBar;
import dev.sixik.unigui.widgets.interaction.*;
import dev.sixik.unigui.widgets.navigation.*;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Снимает все стандартные контролы без единой настройки стиля, чтобы было видно, согласованы ли их размеры.
 */
class DefaultControlsSnapshotTest {
    private static final Path OUT = Path.of("build", "snapshots");

    private static void row(VBox column, String name, Widget widget) {
        Label label = new Label(name);
        label.layout(style -> style.width(90.0f).flexShrink(0.0f));
        HBox row = new HBox();
        row.spacing(6.0f);
        row.layout(style -> style.flexGrow(0.0f).flexShrink(0.0f));
        row.addChild(label);
        row.addChild(widget);
        column.addChild(row);
    }

    private static VBox column(float width) {
        VBox column = new VBox();
        column.spacing(6.0f);
        column.layout(style -> style.width(width).margin(8.0f).flexGrow(0.0f).flexShrink(0.0f));
        return column;
    }

    @Test
    void defaultControls() throws IOException {
        VBox inputs = column(230.0f);
        row(inputs, "Button", new Button("Save"));
        row(inputs, "ToggleButton", new ToggleButton("Toggle"));
        row(inputs, "IconButton", new IconButton("+"));
        row(inputs, "TextField", new TextField("Steve"));
        row(inputs, "NumberField", new NumberField());
        row(inputs, "PasswordField", new PasswordField("secret"));
        row(inputs, "SearchField", new SearchField());
        row(inputs, "ComboBox", new ComboBox().items(List.of("One", "Two")));
        row(inputs, "DropDownBox", new DropDownBox());
        row(inputs, "DatePicker", new DatePicker());
        row(inputs, "Slider", new Slider());
        row(inputs, "ProgressBar", new ProgressBar());
        row(inputs, "Checkbox", new Checkbox("Sound"));
        row(inputs, "RadioButton", new RadioButton("Easy"));
        row(inputs, "ToggleSwitch", new ToggleSwitch("Music"));
        row(inputs, "TextArea", new TextArea("First\nSecond"));

        VBox navigation = column(230.0f);
        navigation.addChild(new Breadcrumb().items(List.of("Home", "Mods", "UniGUI")));
        TabControl tabs = new TabControl();
        tabs.addTab("General", new Label("Tab content"));
        tabs.addTab("Audio", new Label("Audio"));
        tabs.layout(style -> style.height(70.0f).flexGrow(0.0f).flexShrink(0.0f));
        navigation.addChild(tabs);
        ExpandablePanel panel = new ExpandablePanel("Expandable");
        panel.addChild(new Label("Panel content"));
        navigation.addChild(panel);
        TreeView tree = new TreeView();
        TreeViewNode root = tree.addRoot("Assets");
        root.addChild(new TreeViewNode("Textures"));
        root.addChild(new TreeViewNode("Models"));
        root.expanded(true);
        navigation.addChild(tree);
        Carousel carousel = new Carousel();
        carousel.addPage(new Label("Page 1"));
        carousel.addPage(new Label("Page 2"));
        carousel.layout(style -> style.height(70.0f).flexGrow(0.0f).flexShrink(0.0f));
        navigation.addChild(carousel);

        VBox opened = column(150.0f);
        ComboBox combo = new ComboBox().items(List.of("One", "Two", "Three", "Four"));
        combo.selectedIndex(1);
        combo.dropDownMode(ComboBox.DropDownMode.INLINE);
        opened.addChild(combo);
        combo.open();
        DropDownBox drop = new DropDownBox();
        drop.dropDownMode(ComboBox.DropDownMode.INLINE);
        VBox content = new VBox();
        content.addChild(new Checkbox("First"));
        content.addChild(new Checkbox("Second"));
        drop.content(content);
        opened.addChild(drop);
        drop.open();

        HBox columns = new HBox();
        columns.addChild(inputs);
        columns.addChild(navigation);
        columns.addChild(opened);
        SnapshotRenderer renderer = new SnapshotRenderer(new OverlayLayer(columns), 660.0f, 500.0f, 2.0f);
        renderer.settle(6);
        Path file = OUT.resolve("default-controls.png");
        renderer.write(file);
        assertTrue(Files.size(file) > 0, "the snapshot was written");
    }
}

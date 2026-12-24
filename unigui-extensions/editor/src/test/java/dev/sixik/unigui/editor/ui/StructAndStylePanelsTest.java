package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.feedback.ContextMenu;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class StructAndStylePanelsTest {
    private Project project;
    private DocumentEditor shell;
    private ContentBrowser projectPanel;

    @BeforeEach
    void setUp() {
        project = Project.create(new PackManifest("ui", "1", "UI", ""));
        project.createStruct("Product");
        project.createScreen("main");
        project.session("screens/main.xaml").replaceText("<VBox id=\"root\"><Button id=\"b\"/></VBox>");
        project.session("structs/product.xaml").replaceText(
                "<Struct x:Name=\"Product\" xmlns:x=\"https://unigui.dev/xaml\"><Field Name=\"title\" Type=\"string\"/></Struct>");
        shell = UiEditor.project(project, null, null);
        projectPanel = (ContentBrowser) shell.panel(UiEditor.CONTENT).orElseThrow();
        EditorPanes.pane(shell, UiEditor.CONTENT).content();
    }

    private Widget pane(String id) {
        Widget content = EditorPanes.pane(shell, id).content();
        applyAll(content);
        return content;
    }

    private static void applyAll(Widget widget) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        for (Widget child : widget.children()) applyAll(child);
    }

    private static Widget find(Widget widget, String id) {
        if (id.equals(widget.id())) return widget;
        for (Widget child : widget.children()) {
            Widget found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }

    private TypePicker picker(String id) {
        return (TypePicker) java.util.Objects.requireNonNull(find(pane(StructPanelAccess.ID), id), id);
    }

    private TextField field(String pane, String id) {
        Widget widget = find(pane(pane), id);
        assertNotNull(widget, "no widget " + id);
        return (TextField) widget;
    }

    private Button button(String pane, String id) {
        Widget widget = find(pane(pane), id);
        assertNotNull(widget, "no widget " + id);
        return (Button) widget;
    }

    private List<String> labels(String pane) {
        List<String> texts = new ArrayList<>();
        collect(pane(pane), texts);
        return texts;
    }

    private static void collect(Widget widget, List<String> texts) {
        if (widget instanceof Label label) texts.add(label.text());
        for (Widget child : widget.children()) collect(child, texts);
    }

    private void chooseFromMenu(String pane, String menuId, String item) {
        button(pane, menuId).click();
        for (ContextMenu menu : all(shell.shell().overlay(), ContextMenu.class)) {
            for (Widget entry : menu.itemWidgets()) {
                if (entry instanceof Button button && button.text().startsWith(item)) {
                    button.click();
                    return;
                }
            }
        }
        throw new AssertionError("no menu item '" + item + "'");
    }

    private static <T extends Widget> List<T> all(Widget root, Class<T> type) {
        List<T> found = new ArrayList<>();
        collect(root, type, found);
        return found;
    }

    private static <T extends Widget> void collect(Widget widget, Class<T> type, List<T> into) {
        if (type.isInstance(widget)) into.add(type.cast(widget));
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        for (Widget child : widget.children()) collect(child, type, into);
    }

    private String structText() {
        return project.text("structs/product.xaml").orElseThrow();
    }

    // ------------------------------------------------------------------ структуры

    @Test
    void theStructPanelShowsFieldsOnlyForAStructDocument() {
        projectPanel.open("screens/main.xaml");
        assertTrue(labels(StructPanelAccess.ID).contains("Not a struct document"));
        projectPanel.open("structs/product.xaml");
        assertNotNull(find(pane(StructPanelAccess.ID), "struct.field.title.name"));
    }

    @Test
    void fieldsAreAddedRetypedRenamedMovedAndRemoved() {
        projectPanel.open("structs/product.xaml");
        button(StructPanelAccess.ID, "struct.add").click();
        assertTrue(project.session("structs/product.xaml").text().contains("field2"));

        picker("struct.field.title.type").choose("int");
        assertTrue(project.session("structs/product.xaml").text().contains("Type=\"int\""));
        field(StructPanelAccess.ID, "struct.field.title.name").text("name");
        assertTrue(project.session("structs/product.xaml").text().contains("Name=\"name\""));
        assertFalse(project.session("structs/product.xaml").text().contains("Name=\"title\""));

        chooseFromMenu(StructPanelAccess.ID, "struct.menu.field2", "Remove");
        assertFalse(project.session("structs/product.xaml").text().contains("field2"));
    }

    private String product() {
        return project.session("structs/product.xaml").text();
    }

    /** Нажимает кнопку поля типа и выбирает строку найденного, как это делает автор. */
    private void search(String id, String button, String query) {
        TypePicker picker = picker(id);
        ((Button) find(picker, id + button)).click();
        picker.palette().searchField().text(query);
        assertTrue(picker.palette().pickSelected(), query);
    }

    @Test
    void aTypeIsFoundBySearch() {
        projectPanel.open("structs/product.xaml");
        search("struct.field.title.type", ".Element", "bool");
        assertTrue(product().contains("Name=\"title\" Type=\"bool\""), product());
        search("struct.field.title.type", ".Element", "integer");
        assertTrue(product().contains("Name=\"title\" Type=\"int\""), product());
    }

    @Test
    void theContainerIsChosenLikeInBlueprint() {
        projectPanel.open("structs/product.xaml");
        picker("struct.field.title.type").kind("set");
        assertTrue(product().contains("Type=\"set:string\""), product());
        picker("struct.field.title.type").kind("map");
        assertTrue(product().contains("Type=\"map:string:string\""), product());
        search("struct.field.title.type", ".Value", "float");
        assertTrue(product().contains("Type=\"map:string:float\""), product());
        search("struct.field.title.type", ".Element", "long");
        assertTrue(product().contains("Type=\"map:long:float\""), product());
        assertNotNull(find(pane(StructPanelAccess.ID), "struct.field.title.type.Value"));
        picker("struct.field.title.type").kind("");
        assertTrue(product().contains("Type=\"long\""), product());
        org.junit.jupiter.api.Assertions.assertNull(find(pane(StructPanelAccess.ID), "struct.field.title.type.Value"), "only a map has a second type");
    }

    private void dropOn(Widget zone, String type) {
        var payload = dev.sixik.unigui.widgets.dnd.DragPayload.of(type, TypePicker.PAYLOAD_TYPE, type, type);
        dev.sixik.unigui.widgets.dnd.DropHarness.drop(zone, payload);
    }

    @Test
    void aStructIsDroppedOnATypeOrOnThePanel() {
        project.createStruct("Price");
        projectPanel.open("structs/product.xaml");
        dropOn(find(pane(StructPanelAccess.ID), "struct.field.title.type.Element"), "struct:Price");
        assertTrue(product().contains("Name=\"title\" Type=\"struct:Price\""), product());
        picker("struct.field.title.type").kind("map");
        assertTrue(product().contains("Type=\"map:string:struct:Price\""), product());
        project.createStruct("Tag");
        dropOn(find(pane(StructPanelAccess.ID), "struct.field.title.type.Element"), "struct:Tag");
        assertTrue(product().contains("Type=\"map:string:struct:Tag\""), "a struct cannot be a key: " + product());
        dropOn(all(pane(StructPanelAccess.ID), dev.sixik.unigui.widgets.containers.ScrollView.class).get(0), "struct:Price");
        assertTrue(product().contains("Type=\"struct:Price\""), product());
        int fields = project.session("structs/product.xaml").document().root().children().size();
        dropOn(all(pane(StructPanelAccess.ID), dev.sixik.unigui.widgets.containers.ScrollView.class).get(0), "struct:Nothing");
        assertEquals(fields, project.session("structs/product.xaml").document().root().children().size());
    }

    @Test
    void aBadFieldTypeIsReportedAndNotWritten() {
        projectPanel.open("structs/product.xaml");
        picker("struct.field.title.type").choose("nonsense");
        assertTrue(project.session("structs/product.xaml").text().contains("Type=\"string\""));
        assertTrue(labels(StructPanelAccess.ID).stream().anyMatch(text -> !text.isEmpty() && text.toLowerCase().contains("nonsense")),
                labels(StructPanelAccess.ID).toString());
    }

    // ------------------------------------------------------------------ стили

    @Test
    void aColorSetterIsPickedFromThePalette() {
        projectPanel.open("screens/main.xaml");
        field(StructPanelAccess.STYLES, "style.key").text("Primary");
        field(StructPanelAccess.STYLES, "style.target").text("Button");
        button(StructPanelAccess.STYLES, "style.add").click();
        field(StructPanelAccess.STYLES, "style.Primary.property").text("background");
        field(StructPanelAccess.STYLES, "style.Primary.value").text("#112233");
        button(StructPanelAccess.STYLES, "style.Primary.add").click();
        var picker = (dev.sixik.unigui.widgets.interaction.ColorPicker)
                button(StructPanelAccess.STYLES, "style.Primary.setter.background.pick").parent();
        assertEquals(0xFF112233, picker.argb(), "the swatch shows the color of the setter");
        picker.emit(new dev.sixik.unigui.api.event.ColorChangedEvent(picker, picker.color(), picker.argb(0x80FF0000).color()));
        assertEquals("#FF000080", field(StructPanelAccess.STYLES, "style.Primary.setter.background").text());
    }

    @Test
    void stylesAreAddedWithSettersEditedAndRemoved() {
        projectPanel.open("screens/main.xaml");
        field(StructPanelAccess.STYLES, "style.key").text("Primary");
        field(StructPanelAccess.STYLES, "style.target").text("Button");
        button(StructPanelAccess.STYLES, "style.add").click();
        assertTrue(project.session("screens/main.xaml").text().contains("Primary"));

        field(StructPanelAccess.STYLES, "style.Primary.property").text("text");
        field(StructPanelAccess.STYLES, "style.Primary.value").text("Go");
        button(StructPanelAccess.STYLES, "style.Primary.add").click();
        assertTrue(project.session("screens/main.xaml").text().contains("Value=\"Go\""));

        field(StructPanelAccess.STYLES, "style.Primary.setter.text").text("Buy");
        assertTrue(project.session("screens/main.xaml").text().contains("Value=\"Buy\""));

        chooseFromMenu(StructPanelAccess.STYLES, "style.menu.Primary", "Remove style");
        assertFalse(project.session("screens/main.xaml").text().contains("Primary"));
    }

    @Test
    void namedStyleCanBeAppliedDirectlyToTheSelectedWidgetAndUndone() {
        projectPanel.open("screens/main.xaml");
        var session = project.session("screens/main.xaml");
        field(StructPanelAccess.STYLES, "style.key").text("Primary");
        field(StructPanelAccess.STYLES, "style.target").text("Button");
        button(StructPanelAccess.STYLES, "style.add").click();
        field(StructPanelAccess.STYLES, "style.Primary.property").text("text");
        field(StructPanelAccess.STYLES, "style.Primary.value").text("Confirm");
        button(StructPanelAccess.STYLES, "style.Primary.add").click();
        session.select(session.document().root());
        button(StructPanelAccess.STYLES, "style.Primary.assign").click();
        assertFalse(session.text().contains("{StaticResource Primary}"));
        session.select(session.document().root().children().get(0));
        button(StructPanelAccess.STYLES, "style.Primary.assign").click();
        assertTrue(session.text().contains("{StaticResource Primary}"));
        Widget root = dev.sixik.unigui.xaml.Xaml.load(session.text());
        assertEquals("Confirm", ((Button) root.children().get(0)).text());
        assertTrue(session.undo());
        assertFalse(session.text().contains("{StaticResource Primary}"));
    }

    @Test
    void anUnknownSetterPropertyIsRefusedWithAReason() {
        projectPanel.open("screens/main.xaml");
        field(StructPanelAccess.STYLES, "style.key").text("Primary");
        field(StructPanelAccess.STYLES, "style.target").text("Button");
        button(StructPanelAccess.STYLES, "style.add").click();
        field(StructPanelAccess.STYLES, "style.Primary.property").text("noSuchProperty");
        field(StructPanelAccess.STYLES, "style.Primary.value").text("1");
        button(StructPanelAccess.STYLES, "style.Primary.add").click();
        assertFalse(project.session("screens/main.xaml").text().contains("noSuchProperty"));
        assertTrue(labels(StructPanelAccess.STYLES).stream().anyMatch(text -> text.contains("noSuchProperty")),
                labels(StructPanelAccess.STYLES).toString());
    }

    @Test
    void aStyleNeedsAKeyAndAWidgetToLiveIn() {
        projectPanel.open("screens/main.xaml");
        button(StructPanelAccess.STYLES, "style.add").click();
        assertTrue(labels(StructPanelAccess.STYLES).contains("Type a key for the new style."));
        projectPanel.open("structs/product.xaml");
        assertTrue(labels(StructPanelAccess.STYLES).contains("This document has no widget to hold styles"));
        assertEquals(1, project.entries(Project.Kind.STRUCT).size());
    }
}

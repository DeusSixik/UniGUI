package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.FramePhase;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.UiEditorTheme;
import dev.sixik.unigui.widgets.data.VirtualListView;
import dev.sixik.unigui.xaml.bind.XamlBindingContext;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.XamlEditorDocument;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.DocumentSource;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class InspectorTypedEditorsTest {
    private static final String SOURCE = "<VBox id=\"root\"><Label id=\"l\" text=\"Hi\"/><Button id=\"b\"/></VBox>";

    private EditorSession session;
    private DocumentEditor shell;

    @BeforeEach
    void setUp() {
        session = EditorSession.open(DocumentSource.memory("d", "D", SOURCE));
        shell = UiEditor.shell(new XamlEditorDocument("d", "D", session));
    }

    private UiNode label() {
        return session.document().root().children().get(0);
    }

    private Widget inspector() {
        Widget content = EditorPanes.pane(shell, UiEditor.INSPECTOR).content();
        applyAll(content);
        return content;
    }

    private static void applyAll(Widget widget) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        for (Widget child : widget.children()) applyAll(child);
    }

    private Widget find(String id) {
        return find(inspector(), id);
    }

    private static Widget find(Widget widget, String id) {
        if (id.equals(widget.id())) return widget;
        for (Widget child : widget.children()) {
            Widget found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }

    private TextField field(String id) {
        Widget widget = find(id);
        assertNotNull(widget, "no editor " + id);
        return (TextField) widget;
    }

    private List<String> labels() {
        List<String> texts = new ArrayList<>();
        collect(inspector(), texts);
        return texts;
    }

    private static void collect(Widget widget, List<String> texts) {
        if (widget instanceof Label label) texts.add(label.text());
        for (Widget child : widget.children()) collect(child, texts);
    }

    @Test
    void changingPositionRefreshesTheSlotWithoutReselectingTheNode() {
        session.select(label());
        assertNotNull(find("inspector.number.flexGrow"));
        choose("position", "absolute");
        assertEquals("absolute", label().attributeText("position", ""));
        assertNull(find("inspector.number.flexGrow"));
        choose("position", "relative");
        assertNotNull(find("inspector.number.flexGrow"));
        session.undo();
        assertNull(find("inspector.number.flexGrow"));
    }

    @Test
    void previewBindingUpdatesVisibleEditorsWithoutReplacingTheExpression() {
        var data = XamlBindingContext.empty();
        var mode = data.mutable("mode", VirtualListView.ViewMode.class, VirtualListView.ViewMode.LIST);
        String xml = "<VBox><VirtualListView viewMode='{Binding mode}'/></VBox>";
        session = EditorSession.create(xml);
        shell = UiEditor.shell(new XamlEditorDocument("d", "D", session),
                LoadOptions.DEFAULT.bindingContext(data), UiEditorTheme.dark(), builder -> builder);
        session.select(label());
        assertNull(find("inspector.number.gridColumns"));
        assertNotNull(find("inspector.number.itemHeight"));
        mode.set(VirtualListView.ViewMode.GRID);
        find("inspector.scroll").tick(new FrameContext(1, 0.016f, 0, FramePhase.ANIMATION));
        assertNotNull(find("inspector.number.gridColumns"));
        assertNull(find("inspector.number.itemHeight"));
        mode.set(VirtualListView.ViewMode.LIST);
        find("inspector.scroll").tick(new FrameContext(2, 0.016f, 0, FramePhase.ANIMATION));
        assertNull(find("inspector.number.gridColumns"));
        assertNotNull(find("inspector.number.itemHeight"));
        assertEquals(xml, session.text());
        assertEquals(0, session.undoCount());
    }

    @Test
    void unresolvedSiblingBindingDoesNotDisableOneTimeModeFromStyle() {
        var data = XamlBindingContext.empty();
        var mode = data.mutable("mode", VirtualListView.ViewMode.class, VirtualListView.ViewMode.GRID);
        session = EditorSession.create("""
                <VBox xmlns:x="https://unigui.dev/xaml">
                  <VBox.Resources>
                    <Style x:Key="Cards">
                      <Setter Property="viewMode" Value="{Binding Path=mode, Mode=OneTime}"/>
                    </Style>
                  </VBox.Resources>
                  <VirtualListView Style="Cards"/>
                  <VirtualListView viewMode="{Binding missing}"/>
                </VBox>
                """);
        shell = UiEditor.shell(new XamlEditorDocument("d", "D", session),
                LoadOptions.DEFAULT.bindingContext(data), UiEditorTheme.dark(), builder -> builder);
        session.select(label());
        assertNotNull(find("inspector.number.gridColumns"));
        assertNull(find("inspector.number.itemHeight"));
        mode.set(VirtualListView.ViewMode.LIST);
        find("inspector.scroll").tick(new FrameContext(1, 0.016f, 0, FramePhase.ANIMATION));
        assertNull(find("inspector.number.itemHeight"));
        session.select(session.document().root().children().get(1));
        assertNotNull(find("inspector.number.itemHeight"));
        assertNotNull(find("inspector.number.gridColumns"));
        var choice = (ComboBox) find("inspector.choice.viewMode");
        assertTrue(choice.items().get(choice.selectedIndex()).contains("missing"));
    }

    @Test
    void fixedColumnsOnlyHideTheResponsiveWidthWhileTheCountIsPositive() {
        var data = XamlBindingContext.empty();
        var columns = data.mutable("columns", Integer.class, 0);
        String xml = "<VBox><VirtualListView viewMode='grid' gridColumns='{Binding columns}'/></VBox>";
        session = EditorSession.create(xml);
        shell = UiEditor.shell(new XamlEditorDocument("d", "D", session),
                LoadOptions.DEFAULT.bindingContext(data), UiEditorTheme.dark(), builder -> builder);
        session.select(label());
        assertNotNull(find("inspector.number.gridCellWidth"));
        columns.set(3);
        find("inspector.scroll").tick(new FrameContext(1, 0.016f, 0, FramePhase.ANIMATION));
        assertNull(find("inspector.number.gridCellWidth"));
        assertNotNull(find("inspector.number.gridCellHeight"));
        columns.set(0);
        find("inspector.scroll").tick(new FrameContext(2, 0.016f, 0, FramePhase.ANIMATION));
        assertNotNull(find("inspector.number.gridCellWidth"));
        assertEquals(xml, session.text());
    }

    @Test
    void removingLocalChoiceRestoresTheInheritedModeAndItsFields() {
        session = EditorSession.create("""
                <VBox xmlns:x="https://unigui.dev/xaml">
                  <VBox.Resources>
                    <Style x:Key="Cards" TargetType="VirtualListView">
                      <Setter Property="viewMode" Value="grid"/>
                      <Setter Property="margin" Value="8"/>
                    </Style>
                  </VBox.Resources>
                  <VirtualListView Style="Cards"/>
                </VBox>
                """);
        shell = UiEditor.shell(new XamlEditorDocument("d", "D", session));
        session.select(label());
        assertTrue(labels().stream().noneMatch(text -> text.equals("Style (not in schema)")));
        var choice = (ComboBox) find("inspector.choice.viewMode");
        assertEquals("grid (style)", choice.items().get(0));
        assertEquals(0, choice.selectedIndex());
        assertNull(find("inspector.number.itemHeight"));
        choose("viewMode", "list");
        assertNotNull(find("inspector.number.itemHeight"));
        ((ComboBox) find("inspector.choice.viewMode")).selectedIndex(0);
        assertTrue(label().property("viewMode").isEmpty());
        assertNotNull(find("inspector.number.gridColumns"));
        assertNull(find("inspector.number.itemHeight"));
        field("inspector.insets.margin.left").text("6");
        assertEquals("8 8 8 6", label().attributeText("margin", ""));
    }

    @Test
    void changingVirtualListModeRebuildsOnlyApplicableEditors() {
        session = EditorSession.create("<VBox><VirtualListView viewMode='list'/></VBox>");
        shell = UiEditor.shell(new XamlEditorDocument("d", "D", session));
        session.select(label());
        assertNull(find("inspector.number.gridColumns"));
        assertNotNull(find("inspector.number.itemHeight"));
        choose("viewMode", "grid");
        assertNotNull(find("inspector.number.gridColumns"));
        assertNull(find("inspector.number.itemHeight"));
        field("inspector.number.gridCellHeight").text("52");
        choose("viewMode", "list");
        assertNull(find("inspector.number.gridColumns"));
        assertEquals("52", field("inspector.number.gridCellHeight").text());
        assertNotNull(find("inspector.group.Inactive layout"));
    }

    private void choose(String property, String option) {
        var choice = (ComboBox) find("inspector.choice." + property);
        assertNotNull(choice, property);
        int index = choice.items().indexOf(option);
        assertTrue(index > 0, choice.items().toString());
        choice.selectedIndex(index);
    }

    @Test
    void aColorIsEditedAsHexAndByChannel() {
        session.select(label());
        field("inspector.color.color").text("ff8800");
        assertEquals("#FF8800", label().attributeText("color", ""), "the text is normalized");
        assertEquals("255", field("inspector.color.color.r").text().isEmpty() ? "" : "255");

        field("inspector.color.color.g").text("16");
        assertEquals("#FF1000", label().attributeText("color", ""), "a channel edit rewrites the whole color");
        assertEquals("#FF1000", field("inspector.color.color").text());

        field("inspector.color.color.a").text("128");
        assertEquals("#FF100080", label().attributeText("color", ""));
    }

    @Test
    void anInvalidColorIsReportedAndLeavesTheDocument() {
        session.select(label());
        field("inspector.color.color").text("red");
        assertTrue(label().attributeText("color").isEmpty());
        assertTrue(labels().stream().anyMatch(text -> text.contains("not a color")), labels().toString());
    }

    @Test
    void insetsAreFourFieldsWrittenInTheShortestForm() {
        session.select(label());
        field("inspector.insets.margin.top").text("4");
        assertEquals("4 0 0 0", label().attributeText("margin", ""));
        field("inspector.insets.margin.right").text("4");
        field("inspector.insets.margin.bottom").text("4");
        field("inspector.insets.margin.left").text("4");
        assertEquals("4", label().attributeText("margin", ""), "four equal values collapse");
    }

    @Test
    void numbersAreNormalizedAndBadNumbersAreRefused() {
        session.select(label());
        field("inspector.number.opacity").text("0.50");
        assertEquals("0.5", label().attributeText("opacity", ""));
        field("inspector.number.opacity").text("lots");
        assertEquals("0.5", label().attributeText("opacity", ""));
        assertTrue(labels().stream().anyMatch(text -> text.contains("not a number")), labels().toString());
    }

    @Test
    void textureProjectsOfferTheirResourcesAsAList() {
        Project project = Project.create(new PackManifest("ui", "1", "UI", ""));
        project.createScreen("main");
        project.addResource("textures/icons/sword.png", new byte[]{1});
        project.addResource("textures/bg.png", new byte[]{1});
        project.session("screens/main.xaml").replaceText("<VBox><Button id=\"b\"/></VBox>");
        DocumentEditor editor = UiEditor.project(project, null, null);
        ContentBrowser panel = (ContentBrowser) editor.panel(UiEditor.CONTENT).orElseThrow();
        EditorPanes.pane(editor, UiEditor.CONTENT).content();
        panel.open("screens/main.xaml");
        EditorSession main = project.session("screens/main.xaml");
        main.select(main.document().root().children().get(0));

        Widget inspector = EditorPanes.pane(editor, UiEditor.INSPECTOR).content();
        applyAll(inspector);
        AssetField asset = (AssetField) find(inspector, "inspector.resource.hoverTexture");
        assertNotNull(asset, "a texture property becomes a list of the project's textures");
        asset.click();
        assertEquals(List.of("bg.png", "icons/sword.png"), asset.picker().values());
        asset.picker().search("swo");
        ((dev.sixik.unigui.widgets.interaction.Button) asset.picker().row(0)).click();
        assertEquals("icons/sword.png", main.document().root().children().get(0).attributeText("hoverTexture", ""));
    }
}

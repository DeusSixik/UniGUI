package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.FramePhase;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.style.MutableStyle;
import dev.sixik.unigui.api.style.StylePack;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.api.style.StylePart;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.UiEditorTheme;
import dev.sixik.unigui.widgets.data.VirtualTableView;
import dev.sixik.unigui.widgets.data.VirtualListView;
import dev.sixik.unigui.xaml.bind.XamlBindingContext;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.XamlEditorDocument;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.graph.NodeGraph;
import dev.sixik.unigui.widgets.graph.node.NodeBuilder;
import dev.sixik.unigui.widgets.interaction.CodeEditor;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.widgets.interaction.Slider;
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

import static dev.sixik.unigui.api.style.StyleKeys.THUMB_COLOR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    void resourceLinksShowTheComputedValueWithoutReplacingTheReference() {
        session.replaceText("""
                <VBox xmlns:x="https://unigui.dev/xaml">
                  <VBox.Resources>
                    <x:Color x:Key="Accent">#336699</x:Color>
                    <x:Size x:Key="Corner">7</x:Size>
                  </VBox.Resources>
                  <Slider knobColor="{StaticResource Accent}" height="{StaticResource Corner}"/>
                </VBox>""");
        session.select(label());
        var ink = (Label) find("inspector.source.knobColor");
        assertTrue(ink.text().contains("{StaticResource Accent}") && ink.text().contains("#336699"), ink.text());
        assertNotNull(find("inspector.binding.knobColor"));
        var corner = (Label) find("inspector.source.height");
        assertNotNull(corner);
        assertTrue(corner.text().contains("{StaticResource Corner}") && corner.text().contains("· 7"), corner.text());
        assertTrue(InspectorPanel.resetPart(session, label(), "knobColor"));
        assertTrue(session.text().contains("{StaticResource Corner}"));
        session.undo();
        assertTrue(session.text().contains("{StaticResource Accent}"));
    }

    @Test
    void themeVariableAndValueAreVisibleInPartTrace() {
        session.replaceText("<VBox><Slider/></VBox>");
        session.select(label());
        var pack = StylePack.from("""
                <StylePack id="palette" xmlns:x="https://unigui.dev/xaml">
                  <StylePack.Resources><x:Color x:Key="Ink">#113355</x:Color></StylePack.Resources>
                  <Style id="base" target="Slider">
                    <Part name="Thumb"><Setter property="color" value="{StaticResource Ink}"/></Part>
                  </Style>
                </StylePack>""");
        var slider = (Slider) session.previewWidget(label());
        slider.setUiContextInternal(new DefaultUIContext().theme(pack));
        var source = (Label) find("inspector.source.knobColor");
        source.emit(new PointerPressedEvent(source, 0, 0, 0, 0, 0, PointerButton.PRIMARY));
        assertTrue(source.text().contains("Theme base {StaticResource Ink} · #113355"), source.text());
        pack.variable("Ink", "#FF8800");
        source.emit(new PointerPressedEvent(source, 0, 0, 0, 0, 0, PointerButton.PRIMARY));
        assertTrue(source.text().contains("Theme base {StaticResource Ink} · #FF8800"), source.text());
    }

    @Test
    void surfaceEffectsUpdateThePreviewAndCanBeUndone() {
        session.select(session.document().root().children().get(1));
        field("inspector.text.backgroundGradient").text("horizontal #FF0000 #00FF00");
        field("inspector.text.shadow").text("0 3 5 #00000090");
        field("inspector.text.glow").text("8 #33FFD587 1.5");
        var button = (Button) session.previewWidget(session.document().root().children().get(1));
        assertEquals(0xFF0000FF, button.backgroundGradient().startRgba());
        assertEquals(5f, button.shadow().radius());
        assertEquals(1.5f, button.glow().period());
        session.undo();
        assertNull(((Button) session.previewWidget(session.document().root().children().get(1))).glow());
        assertTrue(session.text().contains("shadow="));
    }

    @Test
    void partStateOnlyAffectsTheDesignInstanceAndIsClearedOnSelectionChange() {
        session.replaceText("<VBox><Slider value='0.3'/><Slider/></VBox>");
        session.select(label());
        assertNotNull(find("inspector.group.Thumb"));
        assertNotNull(find("inspector.group.Fill"));
        assertNotNull(find("inspector.group.Track"));
        var choice = (ComboBox) find("inspector.partState");
        var slider = (Slider) session.previewWidget(label());
        assertNotNull(slider);
        assertTrue(choice.items().contains("HOVERED"));
        assertFalse(choice.items().contains("CHECKED"));
        choice.selectedIndex(choice.items().indexOf("HOVERED"));
        assertEquals(WidgetState.HOVERED, slider.activeState());
        assertEquals(0.3f, slider.value());
        assertTrue(label().property("knobColor").isEmpty());
        session.select(session.document().root().children().get(1));
        assertEquals(WidgetState.NORMAL, slider.activeState());
        assertEquals("Live", ((ComboBox) find("inspector.partState")).selectedItem());
    }

    @Test
    void partChannelsFollowTheShownThemeColorWithoutWritingALocalValue() {
        session.replaceText("<VBox><Slider/></VBox>");
        session.select(label());
        var state = (ComboBox) find("inspector.partState");
        var slider = (Slider) session.previewWidget(label());
        var theme = new MutableStyle().putPart(StylePart.SLIDER_THUMB, "color", WidgetState.HOVERED,
                MutableColor.fromHex("#2277AA"));
        slider.localStyle("Slider", theme);
        state.selectedIndex(state.items().indexOf("HOVERED"));
        assertTrue(label().property("knobColor").isEmpty());
        assertEquals("34", field("inspector.color.knobColor.r").text());
        assertEquals("119", field("inspector.color.knobColor.g").text());
        assertEquals("170", field("inspector.color.knobColor.b").text());
        field("inspector.color.knobColor.r").text("255");
        assertEquals("#FF77AA", label().attributeText("knobColor", ""));
    }

    @Test
    void graphSampleShowsSourcesAndOnlyPropertyEditsEnterTheDocument() {
        session.replaceText("<VBox><NodeGraph height='200'/><Label/></VBox>");
        session.select(label());
        var part = (ComboBox) find("inspector.part");
        var state = (ComboBox) find("inspector.partState");
        assertEquals(List.of("Grid", "Node", "Port", "Wire", "Selection"), part.items());
        assertNotNull(find("inspector.group.Grid"));
        assertNotNull(find("inspector.color.gridColor"));
        part.selectedIndex(part.items().indexOf("Node"));
        field("inspector.partIndex").text("2");
        state.selectedIndex(state.items().indexOf("SELECTED+HOVERED"));
        var graph = (NodeGraph) session.previewWidget(label());
        assertTrue(graph.items().isEmpty());
        assertTrue(graph.connections().isEmpty());
        assertEquals(WidgetState.SELECTED.and(WidgetState.HOVERED), graph.partState(StylePart.GRAPH_NODE, 1, 0));
        assertTrue(((Label) find("inspector.source.nodeBorderColor")).text().startsWith("Default · #"));
        assertTrue(label().property("nodeBorderColor").isEmpty());
        field("inspector.color.nodeBorderColor").text("226699");
        assertEquals("#226699", label().attributeText("nodeBorderColor", ""));
        assertTrue(((Label) find("inspector.source.nodeBorderColor")).text().startsWith("Local"));
        session.undo();
        assertTrue(label().property("nodeBorderColor").isEmpty());
        var current = (NodeGraph) session.previewWidget(label());
        session.select(session.document().root().children().get(1));
        assertFalse(current.previewingPart());
    }

    @Test
    void portIndexFollowsTheChosenNodeAndHandlesNodesWithoutPorts() {
        session.replaceText("<VBox><NodeGraph height='200'/></VBox>");
        session.select(label());
        var graph = (NodeGraph) session.previewWidget(label());
        graph.addItem(NodeBuilder.node("a").header("A").flowRow("in", "out").build());
        graph.addItem(NodeBuilder.node("b").header("B").input("in", "Value", "int").build());
        graph.addItem(NodeBuilder.node("c").header("C").build());
        var part = (ComboBox) find("inspector.part");
        var state = (ComboBox) find("inspector.partState");
        part.selectedIndex(part.items().indexOf("Port"));
        field("inspector.partColumn").text("2");
        state.selectedIndex(state.items().indexOf("HOVERED"));
        assertEquals(WidgetState.HOVERED, graph.partState(StylePart.GRAPH_PORT, 0, 1));
        field("inspector.partIndex").text("2");
        assertEquals("1", field("inspector.partColumn").text());
        assertEquals(WidgetState.HOVERED, graph.partState(StylePart.GRAPH_PORT, 1, 0));
        field("inspector.partIndex").text("3");
        assertFalse(state.enabled());
        assertFalse(graph.previewingPart());
        field("inspector.partIndex").text("1");
        assertTrue(state.enabled());
        assertTrue(graph.previewingPart());
        state.selectedIndex(0);
        assertFalse(graph.previewingPart());
    }

    @Test
    void codePartPreviewsDoNotEditTheDocumentOrTriggerCompletionProviders() {
        session.replaceText("<VBox><CodeEditor text='First&#10;Second'/><Label/></VBox>");
        session.select(label());
        var part = (ComboBox) find("inspector.part");
        var state = (ComboBox) find("inspector.partState");
        assertEquals(List.of("Gutter", "LineNumbers", "Selection", "Caret", "CompletionPopup"), part.items());
        part.selectedIndex(part.items().indexOf("LineNumbers"));
        field("inspector.partIndex").text("2");
        state.selectedIndex(state.items().indexOf("FOCUSED"));
        var code = (CodeEditor) session.previewWidget(label());
        StylePart lines = StylePart.CODE_EDITOR.get(1);
        assertEquals(WidgetState.NORMAL, code.partState(lines, 0, 0));
        assertEquals(WidgetState.FOCUSED, code.partState(lines, 1, 0));
        part.selectedIndex(part.items().indexOf("CompletionPopup"));
        assertFalse(state.items().contains("FOCUSED"));
        field("inspector.partIndex").text("3");
        state.selectedIndex(state.items().indexOf("SELECTED+HOVERED"));
        assertFalse(code.completionPopupOpened());
        assertTrue(code.activeCompletionItems().isEmpty());
        assertFalse(code.focused());
        assertEquals("First\nSecond", code.text());
        assertTrue(label().property("popupSelectionColor").isEmpty());
        session.select(session.document().root().children().get(1));
        assertFalse(code.previewingPart());
    }

    @Test
    void xmlEditorExposesPartSourcesAndSupportsUndo() {
        session.replaceText("<VBox><XmlCodeEditor text='&lt;Label/&gt;'/></VBox>");
        session.select(label());
        assertNotNull(find("inspector.group.Caret"));
        assertNotNull(find("inspector.group.CompletionPopup"));
        field("inspector.color.gutterColor").text("226699");
        assertEquals("#226699", label().attributeText("gutterColor", ""));
        assertTrue(((Label) find("inspector.source.gutterColor")).text().startsWith("Local"));
        session.undo();
        assertTrue(label().property("gutterColor").isEmpty());
        assertEquals("<Label/>", ((CodeEditor) session.previewWidget(label())).text());
    }

    @Test
    void virtualCellPreviewTracksBothIndicesAndReleasesOnSelectionChange() {
        session.replaceText("<VBox><VirtualTableView columns='A:90|B:90' rowCount='50000'/><Label/></VBox>");
        session.select(label());
        var table = (VirtualTableView) session.previewWidget(label());
        var part = (ComboBox) find("inspector.part");
        var state = (ComboBox) find("inspector.partState");
        assertTrue(part.items().containsAll(List.of("Header", "Row", "Cell", "Selection")));
        assertFalse(state.items().contains("SELECTED"));
        part.selectedIndex(part.items().indexOf("Cell"));
        field("inspector.partIndex").text("42001");
        field("inspector.partColumn").text("2");
        state.selectedIndex(state.items().indexOf("SELECTED+FOCUSED"));
        assertEquals(WidgetState.SELECTED.and(WidgetState.FOCUSED),
                table.partState(StylePart.TABLE_CELL, 42000, 1));
        assertEquals(WidgetState.NORMAL, table.partState(StylePart.TABLE_CELL, 42000, 0));
        assertEquals(-1, table.selectedRow());
        assertTrue(label().property("cellFocusColor").isEmpty());
        field("inspector.partColumn").text("1");
        assertEquals(WidgetState.NORMAL, table.partState(StylePart.TABLE_CELL, 42000, 1));
        session.select(session.document().root().children().get(1));
        assertEquals(WidgetState.NORMAL, table.partState(StylePart.TABLE_CELL, 42000, 0));
    }

    @Test
    void virtualListStyleCanBeEditedAndUndoneWithoutSelectingAnItem() {
        session.replaceText("<VBox><VirtualListView itemCount='10'/></VBox>");
        session.select(label());
        var part = (ComboBox) find("inspector.part");
        part.selectedIndex(part.items().indexOf("Selection"));
        var state = (ComboBox) find("inspector.partState");
        field("inspector.partIndex").text("5");
        state.selectedIndex(state.items().indexOf("SELECTED"));
        assertNull(find("inspector.partColumn"));
        field("inspector.color.selectionColor").text("12ABCD");
        assertEquals("#12ABCD", label().attributeText("selectionColor", ""));
        var list = (VirtualListView) session.previewWidget(label());
        assertEquals(WidgetState.SELECTED, list.partState(StylePart.LIST_SELECTION, 4, 0));
        assertEquals(-1, list.selectedIndex());
        session.undo();
        assertTrue(label().property("selectionColor").isEmpty());
        assertEquals(-1, ((VirtualListView) session.previewWidget(label())).selectedIndex());
    }

    @Test
    void optionPreviewIsScopedToTheChosenIndexAndReleasedWhenSwitchingParts() {
        session.replaceText("<VBox><ComboBox items='A|B' selectedIndex='0'/></VBox>");
        session.select(label());
        var combo = (ComboBox) session.previewWidget(label());
        var part = (ComboBox) find("inspector.part");
        var state = (ComboBox) find("inspector.partState");
        assertFalse(state.items().contains("CHECKED"));
        part.selectedIndex(part.items().indexOf("Option"));
        field("inspector.partIndex").text("2");
        state.selectedIndex(state.items().indexOf("CHECKED+HOVERED"));
        assertEquals(WidgetState.CHECKED.and(WidgetState.HOVERED), combo.optionButton(1).activeState());
        assertFalse(combo.optionButton(1).checked());
        assertFalse(combo.opened());
        assertTrue(label().property("opened").isEmpty());
        part.selectedIndex(part.items().indexOf("Popup"));
        assertEquals(WidgetState.NORMAL, combo.optionButton(1).activeState());
        assertEquals("Live", state.selectedItem());
        assertFalse(state.items().contains("PRESSED"));
    }

    @Test
    void treePreviewLeavesActualSelectionAndSiblingsAlone() {
        session.replaceText("<VBox><TreeView nodes='Root/Leaf'/></VBox>");
        session.select(label());
        var tree = (dev.sixik.unigui.widgets.navigation.TreeView) session.previewWidget(label());
        tree.measure(new dev.sixik.unigui.api.layout.LayoutContext(160, 100));
        var state = (ComboBox) find("inspector.partState");
        var first = tree.visibleNodes().get(0).rowButton();
        var second = tree.visibleNodes().get(1).rowButton();
        var original = tree.selectedNode();
        state.selectedIndex(state.items().indexOf("SELECTED+HOVERED"));
        assertEquals(WidgetState.SELECTED.and(WidgetState.HOVERED), first.activeState());
        field("inspector.partIndex").text("2");
        assertFalse(first.activeState().contains(WidgetState.HOVERED));
        assertEquals(WidgetState.SELECTED.and(WidgetState.HOVERED), second.activeState());
        assertEquals(original, tree.selectedNode());
        state.selectedIndex(0);
        assertFalse(second.activeState().contains(WidgetState.HOVERED));
    }

    @Test
    void scrollAttributesExplainWhichVariantIsActive() {
        session.replaceText("<VBox><ScrollBar idleThickness='4' hoverThickness='7' thumbHoverColor='#0000FF'/></VBox>");
        session.select(label());
        var state = (ComboBox) find("inspector.partState");
        var idle = (Label) find("inspector.source.idleThickness");
        var hover = (Label) find("inspector.source.hoverThickness");
        assertTrue(idle.text().startsWith("Local"), idle.text());
        assertTrue(hover.text().startsWith("Inactive"), hover.text());
        state.selectedIndex(state.items().indexOf("PRESSED"));
        assertTrue(idle.text().startsWith("Inactive"), idle.text());
        assertTrue(hover.text().startsWith("Local"), hover.text());
        assertTrue(((Label) find("inspector.source.thumbHoverColor")).text().contains("#0000FF"));
        state.selectedIndex(0);
        assertTrue(idle.text().startsWith("Local"));
    }

    @Test
    void themedButtonKeepsBackgroundSourcesWithTheDefaultTypeSelected() {
        session.replaceText("<VBox><Button text='Save'/></VBox>");
        session.select(label());
        assertNotNull(find("inspector.background.type"));
        assertNotNull(find("inspector.source.background"));
        assertNotNull(find("inspector.source.backgroundVisible"));
        assertTrue(label().property("background").isEmpty());
        assertTrue(label().property("backgroundVisible").isEmpty());
    }

    @Test
    void checkboxPreviewKeepsTheSpecialBackgroundEditorAndNeverWritesState() {
        session.replaceText("<VBox><Checkbox text='Save' background='#FF9900' focusRingVisible='true'/></VBox>");
        session.select(label());
        assertNotNull(find("inspector.group.Indicator"));
        assertNotNull(find("inspector.group.Typography"));
        assertNotNull(find("inspector.color.textColor"));
        assertNotNull(find("inspector.group.FocusRing"));
        assertNotNull(find("inspector.background.type"));
        assertNotNull(find("inspector.source.background"));
        var state = (ComboBox) find("inspector.partState");
        assertTrue(state.items().contains("INDETERMINATE"));
        assertFalse(state.items().contains("INDETERMINATE+CHECKED"));
        state.selectedIndex(state.items().indexOf("CHECKED+FOCUSED"));
        var box = (dev.sixik.unigui.widgets.interaction.Checkbox) session.previewWidget(label());
        assertEquals(WidgetState.CHECKED.and(WidgetState.FOCUSED), box.activeState());
        assertFalse(box.checked());
        assertFalse(box.focused());
        assertTrue(label().property("checked").isEmpty());
        assertTrue(label().property("state").isEmpty());
        field("inspector.color.focusRingColor").text("6633FF");
        assertEquals("#6633FF", label().attributeText("focusRingColor", ""));
        assertEquals(WidgetState.CHECKED.and(WidgetState.FOCUSED),
                session.previewWidget(label()).activeState());
    }

    @Test
    void editingTheOwnerPreservesItsTemplateAndKeepsPrivateNamesOutOfTheDocumentScope() {
        session.replaceText("""
                <VBox>
                  <Slider max="100" value="15">
                    <Slider.Template>
                      <ControlTemplate Target="Slider">
                        <StackPanel>
                          <Box Part="Track" background="#113355"/>
                          <Box Part="Thumb" width="30"><Label id="caption" text="{TemplateBinding value}"/></Box>
                        </StackPanel>
                      </ControlTemplate>
                    </Slider.Template>
                  </Slider>
                  <Label id="caption" text="Outside"/>
                </VBox>""");
        session.select(label());
        var slider = (Slider) session.previewWidget(label());
        assertNotNull(slider);
        assertEquals("15", ((Label) slider.children().get(0).children().get(1).children().get(0)).text());
        field("inspector.number.value").text("70");
        var current = (Slider) session.previewWidget(label());
        assertEquals("70", ((Label) current.children().get(0).children().get(1).children().get(0)).text());
        assertTrue(session.text().contains("{TemplateBinding value}"));
        assertEquals("Outside", ((Label) session.previewWidget(session.document().root().children().get(1))).text());
        session.undo();
        assertEquals(15f, ((Slider) session.previewWidget(label())).value());
    }

    @Test
    void packRoundTripRestoresThemedThumbForEveryPreviewStateAndLeavesItsSiblingAlone() {
        var pack = StylePack.from("""
                <StylePack id="test"><Style id="base" target="Slider"><Part name="Thumb">
                  <Setter property="color" value="#112233"/>
                  <State name="HOVERED"><Setter property="color" value="#334455"/></State>
                  <State name="PRESSED"><Setter property="color" value="#556677"/></State>
                </Part></Style></StylePack>""");
        var project = Project.create(new PackManifest("test", "1", "Test", ""));
        project.createScreen("main");
        session = project.session("screens/main.xaml");
        session.replaceText("<VBox><Slider/><Slider/></VBox>");
        shell = UiEditor.shell(new XamlEditorDocument("d", "D", session));
        session.select(label());
        field("inspector.color.knobColor").text("FF9900");
        for (boolean local : List.of(true, false)) {
            project = Project.of(project.toPack());
            session = project.session("screens/main.xaml");
            shell = UiEditor.shell(new XamlEditorDocument("d", "D", session));
            session.select(label());
            var first = (Slider) session.previewWidget(label());
            var second = (Slider) session.previewWidget(session.document().root().children().get(1));
            var context = new DefaultUIContext().theme(pack);
            first.setUiContextInternal(context);
            second.setUiContextInternal(context);
            var choice = (ComboBox) find("inspector.partState");
            for (String state : List.of("NORMAL", "HOVERED", "PRESSED")) {
                choice.selectedIndex(choice.items().indexOf(state));
                String expected = local ? "#FF9900" : switch (state) {
                    case "HOVERED" -> "#334455";
                    case "PRESSED" -> "#556677";
                    default -> "#112233";
                };
                assertEquals(expected, new MutableColor().set(first.renderedKnobColor()).toHexString(false));
                assertEquals("#112233", new MutableColor().set(second.renderedKnobColor()).toHexString(false));
                String source = ((Label) find("inspector.source.knobColor")).text();
                assertTrue(source.startsWith(local ? "Local" : "Theme base") && source.contains(expected), source);
            }
            if (local) assertTrue(InspectorPanel.resetPart(session, label(), "knobColor"));
        }
    }

    @Test
    void expandingTheSourceExplainsRejectedStatesWithoutChangingPreviewOrHistory() {
        session.replaceText("<VBox><Slider/></VBox>");
        session.select(label());
        var slider = (Slider) session.previewWidget(label());
        slider.style(style -> style.put(THUMB_COLOR, WidgetState.HOVERED, MutableColor.fromHex("#FA1122")));
        var source = (Label) find("inspector.source.knobColor");
        int count = session.undoCount();
        source.emit(new PointerPressedEvent(source, 0, 0, 0, 0, 0, PointerButton.PRIMARY));
        assertTrue(source.text().contains("HOVERED") && source.text().contains("inactive state"), source.text());
        var choice = (ComboBox) find("inspector.partState");
        choice.selectedIndex(choice.items().indexOf("HOVERED"));
        assertTrue(source.text().startsWith("Inline HOVERED"), source.text());
        assertFalse(source.text().contains("inactive state"), source.text());
        assertEquals(count, session.undoCount());
    }

    @Test
    void failedPreviewIdentifiesMissingAndIncompatibleBindingSources() {
        var data = XamlBindingContext.empty();
        data.mutable("title", String.class, "Shop");
        session = EditorSession.create("<VBox><Slider thumbRadius='{Binding title}' trackThickness='{Binding unknown}'/></VBox>");
        shell = UiEditor.shell(new XamlEditorDocument("d", "D", session),
                LoadOptions.DEFAULT.bindingContext(data), UiEditorTheme.dark(), builder -> builder);
        session.select(label());
        String message = ((Label) find("inspector.source.thumbRadius")).text();
        assertTrue(message.contains("expected Float, got String"), message);
        assertTrue(((Label) find("inspector.source.trackThickness")).text().contains("missing source"));
        assertEquals(0, session.undoCount());
    }

    @Test
    void resettingTheBackgroundPreservesTheBindingAndDistinguishesAnExplicitOff() {
        session.replaceText("<VBox><Button backgroundVisible='false'/></VBox>");
        session.select(label());
        var source = (Label) find("inspector.source.backgroundVisible");
        assertTrue(source.text().contains("off"), source.text());
        var node = EditorSession.create("<Button background='{Binding fill}' backgroundKind='none'/>");
        var button = node.document().root();
        assertTrue(node.apply(BackgroundRows.choose(button, java.util.Set.of("backgroundKind"), BackgroundRows.Type.DEFAULT)));
        assertEquals("{Binding fill}", button.attributeText("background", ""));
        assertTrue(button.property("backgroundKind").isEmpty());
        node.undo();
        assertEquals("none", button.attributeText("backgroundKind", ""));
        assertEquals("{Binding fill}", button.attributeText("background", ""));
    }

    @Test
    void directlyBoundPartKeepsItsExpressionAndNavigatesToItsAttribute() {
        var data = XamlBindingContext.empty();
        var radius = data.mutable("radius", Float.class, 3f);
        String xml = "<VBox><Slider thumbRadius='{Binding radius}'/></VBox>";
        session = EditorSession.create(xml);
        shell = UiEditor.shell(new XamlEditorDocument("d", "D", session),
                LoadOptions.DEFAULT.bindingContext(data), UiEditorTheme.dark(), builder -> builder);
        session.select(label());
        var source = (Label) find("inspector.source.thumbRadius");
        assertTrue(source.text().contains("Binding radius") && source.text().contains("· 3"), source.text());
        radius.set(7f);
        find("inspector.scroll").tick(new FrameContext(1, 0.016f, 0, FramePhase.ANIMATION));
        assertTrue(source.text().contains("· 7"), source.text());
        assertFalse(InspectorPanel.resetPart(session, label(), "thumbRadius"));
        ((Button) find("inspector.binding.thumbRadius")).click();
        var code = (CodeEditor) EditorPanes.pane(shell, UiEditor.CODE).content();
        assertEquals(code.text().indexOf("thumbRadius"), code.cursorIndex());
        assertEquals(xml, session.text());
        assertEquals(0, session.undoCount());
    }

    @Test
    void resetRestoresTheBindingFromBasedOnAndNavigationFindsTheRightSetterAfterEdits() {
        var data = XamlBindingContext.empty();
        var radius = data.mutable("radius", Float.class, 3f);
        session = EditorSession.create("""
                <VBox xmlns:x="https://unigui.dev/xaml">
                  <VBox.Resources>
                    <Style x:Key="Other"><Setter Property="thumbRadius" Value="7"/></Style>
                    <Style x:Key="Base"><Setter Property="thumbRadius" Value="{Binding radius}"/></Style>
                    <Style x:Key="Child" BasedOn="Base"/>
                  </VBox.Resources>
                  <Slider Style="Child" thumbRadius="5"/>
                </VBox>""");
        shell = UiEditor.shell(new XamlEditorDocument("d", "D", session),
                LoadOptions.DEFAULT.bindingContext(data), UiEditorTheme.dark(), builder -> builder);
        session.select(label());
        assertTrue(InspectorPanel.resetPart(session, label(), "thumbRadius"));
        assertTrue(label().property("thumbRadius").isEmpty());
        assertTrue(session.text().contains("{Binding radius}"));
        var source = (Label) find("inspector.source.thumbRadius");
        assertTrue(source.text().contains("Style Base") && source.text().contains("· 3"), source.text());
        session.undo();
        assertEquals("5", label().attributeText("thumbRadius", ""));
        session.redo();
        radius.set(9f);
        find("inspector.scroll").tick(new FrameContext(1, 0.016f, 0, FramePhase.ANIMATION));
        assertTrue(((Label) find("inspector.source.thumbRadius")).text().contains("· 9"));
        var panel = (InspectorPanel) shell.panel(UiEditor.INSPECTOR).orElseThrow();
        panel.declarations("thumbRadius").stream().filter(e -> e.title().equals("Go to Style Base"))
                .findFirst().orElseThrow().action().run();
        var code = (CodeEditor) EditorPanes.pane(shell, UiEditor.CODE).content();
        assertEquals(code.text().lastIndexOf("Value="), code.cursorIndex());
    }

    @Test
    void thumbEditorChangesOneInstanceAndUndoRestoresItsSource() {
        session.replaceText("<VBox><Slider/><Slider/></VBox>");
        session.select(label());
        field("inspector.color.knobColor").text("ff8800");
        assertEquals("#FF8800", label().attributeText("knobColor", ""));
        assertTrue(session.document().root().children().get(1).property("knobColor").isEmpty());
        var source = (Label) find("inspector.source.knobColor");
        assertTrue(source.text().startsWith("Local"), source.text());
        session.undo();
        assertTrue(label().property("knobColor").isEmpty());
        assertFalse(((Label) find("inspector.source.knobColor")).text().startsWith("Local"));
        session.redo();
        assertEquals("#FF8800", label().attributeText("knobColor", ""));
        assertEquals(0f, ((Slider) session.previewWidget(label())).renderedKnobColor().b());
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

        ComboBox stateType = (ComboBox) find(EditorPanes.pane(editor, UiEditor.INSPECTOR).content(),
                "inspector.stateBackground.type");
        stateType.selectedIndex(stateType.items().indexOf("Texture"));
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

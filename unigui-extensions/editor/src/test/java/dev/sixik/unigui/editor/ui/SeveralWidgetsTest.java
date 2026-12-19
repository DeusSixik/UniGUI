package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.XamlEditorDocument;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.DocumentSource;
import dev.sixik.unigui.xaml.edit.EditorSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Выбор нескольких виджетов, маркеры размера и буфер обмена в Designer. */
class SeveralWidgetsTest {
    private static final String SOURCE = """
            <StackPanel width="400" height="300">
              <Button id="one" text="1" horizontalAlignment="start" verticalAlignment="start" width="60" height="30" margin="10"/>
              <Button id="two" text="2" horizontalAlignment="start" verticalAlignment="start" width="60" height="30" margin="10 0 0 100"/>
              <Label id="three" text="3" horizontalAlignment="start" verticalAlignment="start" margin="120 0 0 10"/>
            </StackPanel>""";

    private EditorSession session;
    private DocumentEditor shell;

    @BeforeEach
    void setUp() {
        session = EditorSession.open(DocumentSource.memory("s", "S", SOURCE));
        shell = UiEditor.shell(new XamlEditorDocument("s", "S", session));
        viewport().zoom(1.0f); // These tests express snap distances and pointer deltas in layout units.
        frame();
    }

    private void frame() {
        Widget root = shell.root();
        for (int i = 0; i < 3; i++) {
            applyAll(root);
            root.measure(new dev.sixik.unigui.api.layout.LayoutContext(1280.0f, 900.0f));
            root.arrange(new dev.sixik.unigui.api.math.MutableRect(0.0f, 0.0f, 1280.0f, 900.0f));
        }
    }

    private static void applyAll(Widget widget) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        for (Widget child : widget.children()) applyAll(child);
    }

    private ViewportPanel viewport() {
        return (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
    }

    private HierarchyPanel hierarchy() {
        return (HierarchyPanel) shell.panel(UiEditor.HIERARCHY).orElseThrow();
    }

    private UiNode node(int index) {
        return session.document().root().children().get(index);
    }

    private RectView bounds(int index) {
        session.select(node(index));
        return viewport().onScreen(viewport().selectedWidget().layoutBounds());
    }

    private Widget inspector(String id) {
        return find(EditorPanes.pane(shell, UiEditor.INSPECTOR).content(), id);
    }

    private static Widget find(Widget widget, String id) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        if (id.equals(widget.id())) return widget;
        for (Widget child : widget.children()) {
            Widget found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }

    // ------------------------------------------------------------------ размер

    @Test
    void aHandleResizesTheWidgetInOneStep() {
        RectView box = bounds(0);
        assertEquals(60.0f, box.width());
        int steps = session.undoCount();
        viewport().press(box.x() + box.width(), box.y() + box.height(), false);
        viewport().drag(box.x() + box.width() + 11, box.y() + box.height() + 3, false);
        viewport().drag(box.x() + box.width() + 20, box.y() + box.height() + 5, false);
        viewport().release();
        assertEquals("80", node(0).attributeText("width", ""));
        assertEquals("35", node(0).attributeText("height", ""));
        assertEquals("10", node(0).attributeText("margin", ""));
        frame();
        RectView now = bounds(0);
        assertEquals(80.0f, now.width());
        assertEquals(box.x(), now.x());
        assertEquals(steps + 1, session.undoCount());

        viewport().press(now.x(), now.y() + now.height() / 2.0f, false);
        viewport().drag(now.x() + 30, now.y(), false);
        viewport().release();
        frame();
        RectView left = bounds(0);
        assertEquals(now.x() + now.width(), left.x() + left.width(), "the right side stays in place");
        assertEquals(50.0f, left.width());
    }

    /** Растянутый виджет тянут за край: он остаётся растянутым, а край встаёт туда, куда его привели. */
    @Test
    void theEdgeFollowsThePointerForAStretchedAndACenteredWidget() {
        for (String anchor : List.of("", "horizontalAlignment=\"center\" verticalAlignment=\"center\" width=\"100\" height=\"40\"",
                "horizontalAlignment=\"end\" verticalAlignment=\"end\" width=\"100\" height=\"40\"")) {
            session.replaceText("<StackPanel width=\"400\" height=\"300\"><Button text=\"x\" " + anchor + "/></StackPanel>");
            frame();
            RectView before = bounds(0);
            float right = before.x() + before.width();
            float bottom = before.y() + before.height();
            viewport().press(right, bottom, false);
            viewport().drag(right - 30, bottom - 10, false);
            viewport().release();
            frame();
            RectView after = bounds(0);
            assertEquals(before.x(), after.x(), 0.01f, anchor);
            assertEquals(right - 30, after.x() + after.width(), 0.01f, anchor);
            assertEquals(bottom - 10, after.y() + after.height(), 0.01f, anchor);
        }
    }

    // ------------------------------------------------------------------ прилипание

    @Test
    void aDraggedWidgetSnapsToItsNeighboursAndShowsTheLine() {
        session.replaceText(SOURCE.replace("margin=\"10 0 0 100\"", "margin=\"80 0 0 100\""));
        frame();
        RectView one = bounds(0);
        RectView two = bounds(1);
        session.select(node(1));
        int steps = session.undoCount();
        viewport().press(two.x() + 20, two.y() + 15, false);
        assertEquals(List.of(), viewport().guides());
        viewport().drag(two.x() + 20 - 87, two.y() + 15 + 11, false);
        frame();
        assertEquals(one.x(), viewport().onScreen(viewport().selectedWidget().layoutBounds()).x(), "3 pixels away from the left side");
        assertTrue(viewport().guides().stream().anyMatch(guide -> guide.vertical()), viewport().guides().toString());
        viewport().drag(two.x() + 20 - 80, two.y() + 15 + 11, false);
        frame();
        assertEquals("90 0 0 20", node(1).attributeText("margin", ""), "the left side is free, the lower one meets the label");
        viewport().release();
        assertEquals(List.of(), viewport().guides());
        assertEquals(steps + 1, session.undoCount());
    }

    @Test
    void theMagnetButtonTurnsSnappingOff() {
        ((dev.sixik.unigui.widgets.interaction.Button) find(shell.root(), "viewport.snap")).click();
        RectView two = bounds(1);
        viewport().press(two.x() + 20, two.y() + 15, false);
        viewport().drag(two.x() + 20 - 87, two.y() + 15 + 40, false);
        viewport().release();
        assertEquals("50 0 0 13", node(1).attributeText("margin", ""));
    }

    @Test
    void aResizedSideSnapsToo() {
        session.replaceText(SOURCE.replace("margin=\"10 0 0 100\"", "margin=\"80 0 0 30\""));
        frame();
        RectView one = bounds(0);
        viewport().press(one.x() + one.width(), one.y() + one.height() / 2.0f, false);
        viewport().drag(one.x() + one.width() + 18, one.y(), false);
        frame();
        assertEquals("80", node(0).attributeText("width", ""), "the right side meets the right side of the neighbour");
        assertEquals(1, viewport().guides().size(), viewport().guides().toString());
        viewport().drag(one.x() + one.width() + 12, one.y(), false);
        viewport().release();
        assertEquals("72", node(0).attributeText("width", ""));
    }

    /** Указатель чуть дрогнул при щелчке: виджет в паре пикселей от чужой линии остаётся на месте. */
    @Test
    void aShakyClickDoesNotSnap() {
        session.replaceText(SOURCE.replace("margin=\"10 0 0 100\"", "margin=\"80 0 0 13\""));
        frame();
        RectView two = bounds(1);
        viewport().press(two.x() + 20, two.y() + 15, false);
        viewport().drag(two.x() + 20, two.y() + 16, false);
        viewport().release();
        assertEquals("81 0 0 13", node(1).attributeText("margin", ""));
    }

    // ------------------------------------------------------------------ выбор

    @Test
    void widgetsAreAddedWithCtrlAndMovedTogether() {
        RectView one = bounds(0);
        RectView two = bounds(1);
        viewport().press(one.x() + 20, one.y() + 15, false);
        viewport().release();
        viewport().press(two.x() + 20, two.y() + 15, true);
        viewport().release();
        assertEquals(List.of(node(0), node(1)), session.selection());

        int steps = session.undoCount();
        viewport().press(one.x() + 20, one.y() + 15, false);
        viewport().drag(one.x() + 25, one.y() + 17, false);
        viewport().drag(one.x() + 30, one.y() + 20, false);
        viewport().release();
        assertEquals("15 10 10 20", node(0).attributeText("margin", ""));
        assertEquals("15 0 0 110", node(1).attributeText("margin", ""));
        assertEquals(2, session.selection().size());
        assertEquals(steps + 1, session.undoCount());

        frame();
        viewport().press(one.x() + 30, one.y() + 20, false);
        viewport().release();
        assertEquals(List.of(node(0)), session.selection(), "a click without a drag leaves only that widget");
    }

    @Test
    void aFrameFromTheEmptySpaceSelectsWhatIsInside() {
        RectView one = bounds(0);
        RectView two = bounds(1);
        viewport().press(one.x() - 5, one.y() - 5, false);
        viewport().drag(two.x() + two.width() + 4, two.y() + two.height() + 4, false);
        assertEquals(List.of(node(0), node(1)), session.selection());
        viewport().drag(one.x() + one.width() + 4, two.y() + two.height() + 4, false);
        viewport().release();
        assertEquals(List.of(node(0)), session.selection());
    }

    @Test
    void theHierarchySelectsWithCtrlAndShift() {
        hierarchy().click(session, node(0), false, false);
        hierarchy().click(session, node(2), false, true);
        assertEquals(List.of(node(0), node(1), node(2)), session.selection());
        hierarchy().click(session, node(1), true, false);
        assertEquals(List.of(node(0), node(2)), session.selection());
        hierarchy().treeNodeOf(node(2)).rowButton().click();
        assertEquals(List.of(node(2)), session.selection(), "a plain click on the main row leaves only it");
        hierarchy().treeNodeOf(node(0)).rowButton().click();
        assertEquals(List.of(node(0)), session.selection());
    }

    // ------------------------------------------------------------------ правки

    @Test
    void deleteDuplicateAndMoveWorkOnAllOfThem() {
        session.selectAll(List.of(node(1), node(0)));
        assertTrue(UiEdits.duplicateSelected(session));
        assertEquals(5, session.document().root().children().size());
        assertEquals(List.of(node(1), node(3)), session.selection());
        assertTrue(UiEdits.deleteSelected(session));
        assertEquals(3, session.document().root().children().size());

        UiNode one = node(0);
        UiNode two = node(1);
        session.selectAll(List.of(one, two));
        assertFalse(UiEdits.moveSelected(session, -1), "the first one has nowhere to go");
        assertTrue(UiEdits.moveSelected(session, 1));
        assertEquals(List.of(one, two), session.document().root().children().subList(1, 3));
        assertTrue(UiEdits.moveAllOnto(session, two, session.document().root()));
        assertTrue(UiEdits.deleteSelected(session));
        assertEquals(1, session.document().root().children().size());
        session.undo();
        assertEquals(3, session.document().root().children().size(), "one step");
    }

    @Test
    void hierarchyDropCanInsertBesideAWidgetOrMoveItIntoAContainer() {
        session.replaceText("<StackPanel><VBox id=\"box\"/><Button id=\"two\"/><Button id=\"one\"/></StackPanel>");
        UiNode box = node(0);
        UiNode two = node(1);
        UiNode one = node(2);
        int steps = session.undoCount();

        session.select(one);
        assertTrue(UiEdits.moveAt(session, one, two, UiEdits.DropPosition.BEFORE));
        assertEquals(List.of(box, one, two), session.document().root().children());
        assertEquals(steps + 1, session.undoCount());

        assertTrue(UiEdits.moveAt(session, one, box, UiEdits.DropPosition.INSIDE));
        assertEquals(List.of(box, two), session.document().root().children());
        assertSame(one, box.children().get(0));
        assertTrue(session.undo());
        assertEquals(List.of(box, one, two), session.document().root().children());
        assertTrue(session.undo());
        assertEquals(List.of(box, two, one), session.document().root().children());
    }

    @Test
    void theInspectorEditsCommonProperties() {
        session.selectAll(List.of(node(0), node(2)));
        assertNotNull(inspector("inspector.several"));
        assertNull(inspector("inspector.name"), "a name belongs to one widget");
        assertNull(inspector("inspector.bind.text"));
        int steps = session.undoCount();
        TextField radius = (TextField) inspector("inspector.number.radius");
        radius.text("1");
        radius.text("12");
        assertEquals("12", node(0).attributeText("radius", ""));
        assertEquals("12", node(2).attributeText("radius", ""));
        assertEquals(steps + 1, session.undoCount(), "typing is one step");

        ComboBox border = (ComboBox) inspector("inspector.border.type");
        border.selectedIndex(border.items().indexOf("Color"));
        assertEquals("#FFFFFF", node(2).attributeText("border", ""));

        session.apply(dev.sixik.unigui.xaml.edit.Edits.setProperty(node(0), "radius", "3"));
        TextField mixed = (TextField) inspector("inspector.number.radius");
        assertEquals("", mixed.text());
        assertEquals("—", mixed.placeholder());
        mixed.text("7");
        assertEquals("7", node(2).attributeText("radius", ""));
    }

    /** Margin у виджетов разный: общей остаётся только та сторона, которую правят. */
    @Test
    void oneSideOfAMarginIsEditedForAll() {
        session.selectAll(List.of(node(0), node(1)));
        TextField left = (TextField) inspector("inspector.insets.margin.left");
        TextField top = (TextField) inspector("inspector.insets.margin.top");
        assertEquals("10", top.text());
        assertEquals("", left.text());
        assertEquals("—", left.placeholder());
        left.text("4");
        assertEquals("10 10 10 4", node(0).attributeText("margin", ""));
        assertEquals("10 0 0 4", node(1).attributeText("margin", ""));
    }

    @Test
    void mixedMarginsKeepUneditedSidesFromEachStyle() {
        session.replaceText("""
                <VBox xmlns:x="https://unigui.dev/xaml">
                  <VBox.Resources>
                    <Style x:Key="Small"><Setter Property="margin" Value="2"/></Style>
                    <Style x:Key="Large"><Setter Property="margin" Value="6"/></Style>
                  </VBox.Resources>
                  <Label Style="Small"/><Label Style="Large"/>
                </VBox>
                """);
        session.selectAll(List.of(node(0), node(1)));
        var left = (TextField) inspector("inspector.insets.margin.left");
        assertEquals("", left.text());
        left.text("4");
        assertEquals("2 2 2 4", node(0).attributeText("margin", ""));
        assertEquals("6 6 6 4", node(1).attributeText("margin", ""));
        session.undo();
        assertTrue(node(0).property("margin").isEmpty());
        assertTrue(node(1).property("margin").isEmpty());
    }

    // ------------------------------------------------------------------ буфер обмена

    @Test
    void pastedWidgetsStandNextToTheOriginalOrInsideAContainer() {
        session.replaceText("<VBox><HBox id=\"box\"><Label id=\"l\" text=\"t\"/></HBox><Button id=\"b\"/></VBox>");
        session.select(node(0));
        String copied = UiEdits.copySelected(session);
        assertTrue(UiEdits.paste(session, copied));
        assertTrue(UiEdits.paste(session, copied));
        assertEquals(List.of("box", "box1", "box2", "b"), session.document().root().children().stream()
                .map(node -> node.attributeText("id", "")).toList(), "the same container is not put into itself");

        session.select(node(3));
        assertTrue(UiEdits.paste(session, "<Label text=\"new\"/>"));
        assertEquals("new", node(4).attributeText("text", ""), "a leaf takes it as a neighbour");
        session.select(node(0));
        assertTrue(UiEdits.paste(session, "<Label text=\"in\"/>"));
        assertEquals("in", node(0).children().get(1).attributeText("text", ""));
        assertFalse(UiEdits.paste(session, "just text"));
    }

    @Test
    void aWidgetIsNotPastedIntoItself() {
        session.replaceText("<Component Name=\"Card\"><VBox/></Component>");
        session.select(session.document().root().children().get(0));
        assertFalse(UiEdits.paste(session, "<Box><Card/></Box>"));
        assertTrue(UiEdits.paste(session, "<Box/>"));
    }
}

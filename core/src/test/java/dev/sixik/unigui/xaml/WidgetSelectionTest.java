package dev.sixik.unigui.xaml;

import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.Edits;
import dev.sixik.unigui.xaml.edit.Resizing;
import dev.sixik.unigui.xaml.edit.SessionChange;
import dev.sixik.unigui.xaml.edit.WidgetFragments;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Выбор нескольких узлов, изменение размера и виджеты в буфере обмена. */
class WidgetSelectionTest {
    private static UiNode child(EditorSession session, int index) {
        return session.document().root().children().get(index);
    }

    // ------------------------------------------------------------------ выбор

    @Test
    void theLastSelectedNodeIsTheMainOne() {
        EditorSession session = EditorSession.create("<VBox><Label/><Button/><Box/></VBox>");
        List<SessionChange.Kind> events = new ArrayList<>();
        session.onChanged(change -> events.add(change.kind()));
        session.selectAll(List.of(child(session, 0), child(session, 1), child(session, 0)));
        assertEquals(2, session.selection().size());
        assertSame(child(session, 1), session.selected().orElseThrow());
        session.selectAll(List.of(child(session, 0), child(session, 1)));
        assertEquals(1, events.size(), "the same selection is not an event");

        session.toggleSelection(child(session, 2));
        assertSame(child(session, 2), session.selected().orElseThrow());
        session.toggleSelection(child(session, 2));
        session.toggleSelection(child(session, 1));
        assertEquals(List.of(child(session, 0)), session.selection());
    }

    @Test
    void theSelectionSurvivesTypingAndLosesDeletedNodes() {
        EditorSession session = EditorSession.create("<VBox><Label/><Button/></VBox>");
        session.selectAll(List.of(child(session, 0), child(session, 1)));
        session.replaceText("<VBox><Label text=\"x\"/><Button/></VBox>");
        assertEquals(List.of(child(session, 0), child(session, 1)), session.selection());
        session.apply(Edits.remove(session.document(), child(session, 1)));
        assertEquals(List.of(child(session, 0)), session.selection());
    }

    @Test
    void aGestureIsOneStepOfUndo() {
        EditorSession session = EditorSession.create("<VBox><Label/><Button/></VBox>");
        String before = dev.sixik.unigui.xaml.format.XamlFormat.INSTANCE.write(session.document());
        Object gesture = new Object();
        for (int i = 1; i <= 20; i++) {
            assertTrue(session.apply(Edits.group("Move", List.of(
                    Edits.setProperty(child(session, 0), "width", "" + i),
                    Edits.setProperty(child(session, 1), "height", "" + i))), gesture));
        }
        assertEquals(1, session.undoCount());
        String after = session.text();
        session.apply(Edits.setProperty(child(session, 0), "width", "50"), new Object());
        assertEquals(2, session.undoCount(), "another gesture is another step");
        session.undo();
        assertEquals(after, session.text());
        session.undo();
        assertEquals(before, session.text());
        session.redo();
        assertEquals(after, session.text());
    }

    // ------------------------------------------------------------------ размер

    private static String resized(String parent, String attributes, int horizontal, int vertical, float dx, float dy) {
        EditorSession session = EditorSession.create("<" + parent + "><Box " + attributes + "/></" + parent + ">");
        Resizing resizing = Resizing.begin(session, child(session, 0), horizontal, vertical, 100.0f, 40.0f).orElseThrow();
        resizing.to(dx * 3.0f, dy * 3.0f, false);
        assertTrue(resizing.to(dx, dy, false)); // считается от начала, а не от прошлого движения
        assertEquals(1, session.undoCount());
        UiNode node = child(session, 0);
        StringBuilder text = new StringBuilder();
        for (String name : List.of("width", "height", "margin", "left", "right", "top", "bottom")) {
            node.attributeText(name).ifPresent(value -> text.append(name).append('=').append(value).append(' '));
        }
        return text.toString().trim();
    }

    @Test
    void inAFlowOnlyTheSizeIsWritten() {
        assertEquals("width=120 height=45", resized("VBox", "", 1, 1, 20, 5));
        assertEquals("width=90", resized("VBox", "", -1, 0, 10, 5));
        assertEquals("height=50", resized("HBox", "", 0, -1, 10, -10));
    }

    @Test
    void theOppositeSideStaysInPlaceForEveryAnchor() {
        String start = "horizontalAlignment=\"start\" verticalAlignment=\"start\" margin=\"4\"";
        assertEquals("width=120 margin=4", resized("StackPanel", start, 1, 0, 20, 0));
        assertEquals("width=80 margin=4 4 4 24", resized("StackPanel", start, -1, 0, 20, 0));
        String end = "horizontalAlignment=\"end\" verticalAlignment=\"end\" margin=\"30\"";
        assertEquals("width=80 margin=30", resized("StackPanel", end, -1, 0, 20, 0));
        assertEquals("width=120 margin=30 10 30 30", resized("StackPanel", end, 1, 0, 20, 0));
        String center = "horizontalAlignment=\"center\" verticalAlignment=\"center\"";
        assertEquals("width=120 margin=0 0 0 20", resized("StackPanel", center, 1, 0, 20, 0));
        assertEquals("margin=0 20 0 0", resized("StackPanel", "", 1, 0, -20, 0), "a stretched widget stays stretched");
        assertEquals("width=80 left=30 top=5", resized("Box", "position=\"absolute\" left=\"10\" top=\"5\"", -1, 0, 20, 0));
        assertEquals("width=120 right=-10", resized("Box", "position=\"absolute\" right=\"10\"", 1, 0, 20, 0));
    }

    @Test
    void aCornerCanKeepTheProportions() {
        EditorSession session = EditorSession.create("<VBox><Box/></VBox>");
        Resizing resizing = Resizing.begin(session, child(session, 0), 1, 1, 100.0f, 40.0f).orElseThrow();
        resizing.to(50.0f, 0.0f, true);
        assertEquals("150", child(session, 0).attributeText("width", ""));
        assertEquals("60", child(session, 0).attributeText("height", ""));
        resizing.to(-500.0f, -500.0f, false);
        assertEquals("1", child(session, 0).attributeText("width", ""));
    }

    @Test
    void aSideDoesNotGoBeyondTheEdgeOfTheSlot() {
        EditorSession session = EditorSession.create(
                "<StackPanel><Box horizontalAlignment=\"start\" verticalAlignment=\"start\" margin=\"0 0 0 15\"/></StackPanel>");
        Resizing resizing = Resizing.begin(session, child(session, 0), -1, 0, 100.0f, 40.0f).orElseThrow();
        assertTrue(resizing.to(-50.0f, 0.0f, false));
        assertEquals("115", child(session, 0).attributeText("width", ""));
        assertEquals("0", child(session, 0).attributeText("margin", ""));
    }

    // ------------------------------------------------------------------ буфер обмена

    @Test
    void copiedWidgetsAreMarkupAndKeepTheirOrder() {
        EditorSession session = EditorSession.create("<VBox><Label id=\"a\"/><HBox><Button id=\"b\"/></HBox><Box/></VBox>");
        UiNode inner = child(session, 1).children().get(0);
        List<UiNode> top = WidgetFragments.top(session.document(), List.of(child(session, 1), inner, child(session, 0)));
        assertEquals(List.of(child(session, 0), child(session, 1)), top, "a widget inside another one is not copied twice");
        String text = WidgetFragments.copy(top);
        List<UiNode> read = WidgetFragments.read(text);
        assertEquals(2, read.size());

        assertTrue(WidgetFragments.insert(session, session.document().root(), 1, read, "Paste"));
        assertEquals(5, session.document().root().children().size());
        assertEquals("a1", child(session, 1).attributeText("id", ""), session.text());
        assertEquals(2, session.selection().size());
        session.undo();
        assertEquals(3, session.document().root().children().size());
    }

    @Test
    void onlyWidgetMarkupIsRead() {
        assertEquals(1, WidgetFragments.read("<Button text=\"Buy\"/>").size());
        for (String text : new String[]{null, "", "hello", "<Button", "<Component><Box/></Component>", "<Graph/>"}) {
            assertEquals(List.of(), WidgetFragments.read(text), String.valueOf(text));
        }
    }
}

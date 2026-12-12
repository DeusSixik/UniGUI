package dev.sixik.unigui.xaml;

import dev.sixik.unigui.xaml.edit.DocumentSource;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.WidgetWrapping;
import dev.sixik.unigui.xaml.format.XamlFormat;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class WidgetWrappingTest {
    private static EditorSession session(String text) {
        EditorSession session = EditorSession.open(DocumentSource.memory("t", "T", text));
        session.replaceText(XamlFormat.INSTANCE.write(session.document())); // отмена пишет документ в обычном виде
        return session;
    }

    private static UiNode byId(UiNode node, String id) {
        if (id.equals(node.attributeText("id", ""))) return node;
        for (UiNode child : node.children()) {
            UiNode found = byId(child, id);
            if (found != null) return found;
        }
        return null;
    }

    private static List<UiNode> nodes(EditorSession session, String... ids) {
        return java.util.Arrays.stream(ids).map(id -> byId(session.document().root(), id)).toList();
    }

    private static String has(UiNode node, String name) {
        return node.attributeText(name, "-");
    }

    /** Контейнер занимает место виджета вместе с якорем, ячейкой и долей размера. */
    @Test
    void oneWidgetGivesItsPlaceToTheContainer() {
        EditorSession session = session("<StackPanel><Label id=\"a\"/><Button id=\"b\" position=\"absolute\" left=\"10\" "
                + "top=\"5\" width=\"50%\" height=\"20\" margin=\"2\" text=\"Buy\"/></StackPanel>");
        String before = session.text();
        UiNode wrapper = WidgetWrapping.wrap(session, nodes(session, "b"), "VBox").orElseThrow();
        assertSame(wrapper, session.document().root().children().get(1));
        assertSame(wrapper, session.selected().orElseThrow());
        assertEquals(List.of("absolute", "10", "5", "50%", "2", "-"), List.of(has(wrapper, "position"),
                has(wrapper, "left"), has(wrapper, "top"), has(wrapper, "width"), has(wrapper, "margin"), has(wrapper, "height")));
        UiNode button = wrapper.children().get(0);
        assertEquals(List.of("-", "-", "100%", "20", "Buy"), List.of(has(button, "position"), has(button, "left"),
                has(button, "width"), has(button, "height"), has(button, "text")));
        session.undo();
        assertEquals(before, session.text(), "one undo step");
    }

    @Test
    void siblingsKeepTheirOrder() {
        EditorSession session = session("<VBox><Label id=\"a\"/><Label id=\"b\" margin=\"3\"/><Label id=\"c\"/><Label id=\"d\"/></VBox>");
        UiNode wrapper = WidgetWrapping.wrap(session, nodes(session, "d", "b"), "HBox").orElseThrow();
        assertEquals(List.of("a", "HBox", "c"), session.document().root().children().stream()
                .map(node -> node.attributeText("id", node.type().local())).toList());
        assertEquals(List.of("b", "d"), wrapper.children().stream().map(node -> has(node, "id")).toList());
        assertEquals("3", has(wrapper.children().get(0), "margin"), "spacing between the widgets stays with them");
    }

    @Test
    void anchoredWidgetsStayInALayerAndFlowInABox() {
        String text = "<StackPanel><Label id=\"a\" position=\"absolute\" left=\"10\" top=\"5\"/>"
                + "<Label id=\"b\" position=\"absolute\" right=\"8\" bottom=\"4\"/></StackPanel>";
        EditorSession layers = session(text);
        UiNode layer = WidgetWrapping.wrap(layers, nodes(layers, "a", "b"), "StackPanel").orElseThrow();
        assertEquals(List.of("absolute", "0", "0"), List.of(has(layer, "position"), has(layer, "left"), has(layer, "bottom")));
        assertEquals("8", has(layer.children().get(1), "right"));

        EditorSession flow = session(text);
        UiNode box = WidgetWrapping.wrap(flow, nodes(flow, "a", "b"), "VBox").orElseThrow();
        assertEquals(List.of("absolute", "10", "5"), List.of(has(box, "position"), has(box, "left"), has(box, "top")));
        assertEquals(List.of("-", "-"), List.of(has(box.children().get(1), "position"), has(box.children().get(1), "right")));
    }

    @Test
    void theTopWidgetCanBeWrappedToo() {
        EditorSession screen = session("<VBox id=\"root\"><Label/></VBox>");
        String before = screen.text();
        WidgetWrapping.wrap(screen, List.of(screen.document().root()), "ScrollView").orElseThrow();
        assertEquals("ScrollView", screen.document().root().type().local());
        assertEquals("root", has(screen.document().root().children().get(0), "id"));
        screen.undo();
        assertEquals(before, screen.text());

        EditorSession component = session("<Component x:Name=\"Card\" xmlns:x=\"https://unigui.dev/xaml\"><VBox id=\"root\"/></Component>");
        WidgetWrapping.wrap(component, nodes(component, "root"), "Box").orElseThrow();
        assertEquals("Box", component.document().root().children().get(0).type().local());
        assertFalse(WidgetWrapping.canWrap(component, List.of(component.document().root()), "Box"));
    }

    @Test
    void differentParentsAndFullContainersAreRefused() {
        EditorSession session = session("<VBox><Label id=\"a\"/><HBox><Label id=\"b\"/></HBox><Label id=\"c\"/></VBox>");
        assertFalse(WidgetWrapping.canWrap(session, nodes(session, "a", "b"), "VBox"));
        assertFalse(WidgetWrapping.canWrap(session, nodes(session, "a", "c"), "ScrollView"), "a scroll view holds one widget");
        for (String container : WidgetWrapping.CONTAINERS) {
            assertTrue(WidgetWrapping.canWrap(session, nodes(session, "a"), container), container);
        }
    }
}

package dev.sixik.unigui.demo.ui;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawCommand;
import dev.sixik.unigui.api.render.DrawCommandType;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.widgets.containers.ScrollView;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.AdminConsole;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RetroTerminalScreenTest {
    @ParameterizedTest
    @ValueSource(strings = {"Diagnostics received with status NOMINAL. ", "AAAAAAAAAAAAAAAAAAAA"})
    void longOutput_wrapsWithinViewportAndReflowsOnResize(String chunk) {
        Widget root = RetroTerminalScreen.createScreen().root();
        layout(root, 420);
        AdminConsole console = find(root, AdminConsole.class);
        assertNotNull(console);
        ScrollView output = find(console, ScrollView.class);
        assertNotNull(output);
        String message = chunk.repeat(10).strip();
        console.clearOutput().appendInfo(message);

        layout(root, 420);
        int wideRows = checkOutput(output, message);
        layout(root, 260);
        int narrowRows = checkOutput(output, message);

        assertTrue(wideRows > 1);
        assertTrue(narrowRows > wideRows);
        assertTrue(output.maxScrollY() > 0);
        assertEquals(0.0f, output.maxScrollX(), 0.01f);
    }

    private static void layout(Widget root, float width) {
        root.measure(new LayoutContext(width, 220));
        root.arrange(new MutableRect(0, 0, width, 220));
    }

    private static int checkOutput(ScrollView output, String message) {
        Label label = (Label) output.content().children().get(0);
        DrawList drawList = new DrawList();
        label.render(new DefaultRenderContext(drawList));
        List<DrawCommand> rows = drawList.commands().stream()
                .filter(command -> command.type() == DrawCommandType.TEXT)
                .toList();
        float right = output.verticalScrollBar().layoutBounds().x() - output.scrollbarGap();
        float bottom = label.layoutBounds().y() + label.layoutBounds().height();
        for (DrawCommand row : rows) {
            assertTrue(row.bounds().x() + TextEngine.measureLineWidth(row.richText()) <= right + 0.01f);
            assertTrue(row.bounds().y() + row.bounds().height() <= bottom + 0.01f);
        }
        String drawnText = rows.stream().map(DrawCommand::text).collect(Collectors.joining());
        assertEquals(message.replace(" ", ""), drawnText.replace(" ", ""));
        return rows.size();
    }

    private static <T extends Widget> T find(Widget root, Class<T> type) {
        if (type.isInstance(root)) return type.cast(root);
        for (Widget child : root.children()) {
            T match = find(child, type);
            if (match != null) return match;
        }
        return null;
    }
}

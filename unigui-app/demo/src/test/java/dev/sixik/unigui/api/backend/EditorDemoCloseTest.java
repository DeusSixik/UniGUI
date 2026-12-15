package dev.sixik.unigui.api.backend;

import dev.sixik.unigui.api.input.InputHandle;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.screen.UniScreen;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.demo.ui.editor.UiLayoutDemoScreen;
import dev.sixik.unigui.demo.ui.terrain.TerrainEditorScreen;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.interaction.Button;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Exercises the editor demos' exit buttons through input routing and the version backend API. */
class EditorDemoCloseTest {
    /**
     * Provides each newly assembled editor demo.
     *
     * @return test screens for the UI Layout and Terrain editors
     */
    private static Stream<UniScreen> editors() {
        return Stream.of(UiLayoutDemoScreen.createScreen(), TerrainEditorScreen.createScreen());
    }

    /**
     * Sends a real click to the top-right action and checks the exact screen passed to the backend.
     *
     * @param screen demo screen under test
     */
    @ParameterizedTest
    @MethodSource("editors")
    void closeDemo_clicked_closesTheScreenThroughTheBackend(UniScreen screen) {
        Widget root = screen.root();
        ((WidgetBase) root).setUiContextInternal(screen.context());
        root.measure(new LayoutContext(1000, 640));
        root.arrange(new MutableRect(0, 0, 1000, 640));
        Button button = closeButton(root).findFirst().orElseThrow();
        var bounds = button.layoutBounds();
        assertTrue(bounds.width() > 0 && bounds.height() > 0);
        assertTrue(bounds.x() > 500);
        AtomicReference<UniScreen> closed = new AtomicReference<>();
        UniGuiRuntime.install(new UniGuiBackend() {
            /** {@inheritDoc} */
            @Override
            public void openScreen(UniScreen opened) {
                fail("Closing the editor must use the backend's close action");
            }

            /** {@inheritDoc} */
            @Override
            public void closeScreen(UniScreen closing) {
                closed.set(closing);
            }
        });
        try {
            InputHandle input = new InputHandle(root, screen.context());
            float x = bounds.x() + bounds.width() * 0.5f;
            float y = bounds.y() + bounds.height() * 0.5f;
            input.pointerPressed(x, y, 0, PointerButton.PRIMARY);
            input.pointerReleased(x, y, 0, PointerButton.PRIMARY);
            assertSame(screen, closed.get());
        } finally {
            UniGuiRuntime.uninstall();
        }
    }

    /**
     * Finds exit controls in the assembled widget tree.
     *
     * @param root subtree to search
     * @return matching buttons in UI order
     */
    private static Stream<Button> closeButton(Widget root) {
        if (root instanceof Button button && "Close Demo".equals(button.text())) return Stream.of(button);
        return root.children().stream().flatMap(EditorDemoCloseTest::closeButton);
    }
}

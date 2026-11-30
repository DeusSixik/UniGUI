package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.input.InputHandle;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawCommandType;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.widget.CheckboxState;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.interaction.Button;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** Tests the inspector's component builder and native interaction routing. */
class InspectorComponentTest {
    /** Verifies both arrow orientations and the transparent caption over the header surface. */
    @Test
    void header_render_emitsVectorFoldoutAndNoCaptionFill() {
        var inspector = new EditorInspector<Object>();
        var component = new InspectorComponent("Mesh Renderer").toggleable(false);
        inspector.addSection(component);
        var view = new Fixture(inspector);
        var controls = component.header().children().get(0).children();
        var foldout = (Button) controls.get(0);
        var caption = (Label) controls.stream().filter(Label.class::isInstance).findFirst().orElseThrow();

        var expanded = new DefaultRenderContext(new DrawList());
        foldout.render(expanded);
        assertTrue(expanded.drawList().commands().stream().anyMatch(command ->
                command.type() == DrawCommandType.PATH && command.paint().color().a() > 0
                        && command.bounds().width() > command.bounds().height()));

        view.click(foldout);
        assertFalse(component.expanded());
        var collapsed = new DefaultRenderContext(new DrawList());
        foldout.render(collapsed);
        assertTrue(collapsed.drawList().commands().stream().anyMatch(command ->
                command.type() == DrawCommandType.PATH && command.paint().color().a() > 0
                        && command.bounds().height() > command.bounds().width()));

        var title = new DefaultRenderContext(new DrawList());
        caption.render(title);
        assertTrue(title.drawList().commands().stream().noneMatch(command ->
                command.type() == DrawCommandType.RECT || command.type() == DrawCommandType.ROUNDED_RECT));
    }

    /** Exercises header clicks, model activation updates and independent options. */
    @Test
    void header_toggleFoldoutAndTools_routeIndependently() {
        AtomicInteger actions = new AtomicInteger();
        AtomicReference<Button> tool = new AtomicReference<>();
        List<Boolean> activation = new ArrayList<>();
        List<Boolean> expansion = new ArrayList<>();
        var inspector = EditorInspector.<Object>builder()
                .component("Mesh Renderer", component -> {
                    component.expanded(false).onExpandChanged(expansion::add).onActiveChanged(activation::add);
                    tool.set(component.headerButton("Reset", actions::incrementAndGet));
                }, body -> body.widget(() -> new Label("Material")))
                .build();
        Fixture view = new Fixture(inspector);
        var component = (InspectorComponent) inspector.content().children().get(0);
        assertFalse(component.expanded());

        view.click(tool.get());
        assertEquals(1, actions.get());
        assertTrue(expansion.isEmpty());
        view.click(component.header());
        assertEquals(Visibility.VISIBLE, component.contentHost().visibility());
        assertEquals(List.of(true), expansion);

        view.click(component.activeCheckbox());
        assertEquals(List.of(false), activation);
        assertFalse(component.contentHost().enabled());
        assertTrue(component.expanded());

        component.activeState(CheckboxState.INDETERMINATE);
        assertTrue(component.contentHost().enabled());
        assertEquals(List.of(false), activation);

        inspector.editable(false);
        assertFalse(component.activeCheckbox().enabled());
        inspector.editable(true);
        component.toggleEditable(false);
        assertFalse(component.activeCheckbox().enabled());
        component.toggleable(false).collapsible(false).expanded(false);
        view.layout();
        view.click(component.header());
        assertNull(component.activeCheckbox());
        assertTrue(component.expanded());
        assertEquals(List.of(true), expansion);
    }

    /** Verifies native drag order, callbacks and pinned barriers with a plain leading section. */
    @Test
    void reorder_dragAndCommands_respectPinnedBoundaries() {
        List<EditorInspector.ComponentMove> moves = new ArrayList<>();
        var inspector = EditorInspector.<Object>builder().reorderComponents(false).onComponentMoved(moves::add).build();
        Label heading = new Label("Object");
        var first = new InspectorComponent("Mesh");
        var second = new InspectorComponent("Material");
        var pinned = new InspectorComponent("Transform").pinned(true);
        var last = new InspectorComponent("Light");
        inspector.addSection(heading);
        inspector.addSection(first);
        inspector.addSection(second);
        inspector.addSection(pinned);
        inspector.addSection(last);
        Fixture view = new Fixture(inspector);

        view.drag(second, first, true);
        assertEquals(List.of(heading, first, second, pinned, last), inspector.content().children());
        inspector.reorderComponents(true);
        view.drag(second, first, true);
        assertEquals(List.of(heading, second, first, pinned, last), inspector.content().children());
        assertEquals(List.of(new EditorInspector.ComponentMove(second, 2, 1)), moves);
        assertTrue(second.expanded());

        view.drag(first, last, false);
        view.drag(pinned, second, true);
        assertEquals(List.of(heading, second, first, pinned, last), inspector.content().children());
        assertFalse(pinned.move(-1));
        assertFalse(first.canMove(1));
        assertFalse(last.canMove(-1));
        assertTrue(first.move(-1));
        assertEquals(List.of(heading, first, second, pinned, last), inspector.content().children());
        assertEquals(new EditorInspector.ComponentMove(first, 2, 1), moves.get(1));

        pinned.visibility(Visibility.COLLAPSED);
        view.layout();
        view.drag(second, last, false);
        assertEquals(2, moves.size());
        assertFalse(second.canMove(1));
    }

    /** Keyboard focus leaves the body when its controls become unavailable. */
    @Test
    void body_unavailable_releasesFocusAndSkipsItsControls() {
        var inspector = new EditorInspector<Object>();
        var component = new InspectorComponent("Light").toggleable(false);
        Button property = new Button("Intensity");
        component.contentHost().addChild(property);
        inspector.addSection(component);
        new Fixture(inspector);
        var focus = property.uiContext().focusManager();

        focus.requestFocus(property);
        assertSame(property, focus.focusedWidget());
        component.active(false);
        assertNull(focus.focusedWidget());
        focus.requestFocus(property);
        assertNull(focus.focusedWidget());
        assertTrue(focus.focusNext(inspector.content()));
        assertNotSame(property, focus.focusedWidget());

        component.active(true);
        focus.requestFocus(property);
        assertSame(property, focus.focusedWidget());
        component.expanded(false);
        assertNull(focus.focusedWidget());
    }

    /** Hosts an inspector in an overlay with normal layout and pointer routing. */
    private static final class Fixture {
        /** Host for the inspector and drag ghost. */
        private final OverlayLayer overlay = new OverlayLayer();
        /** Routes pointer gestures through the host. */
        private final InputHandle input;

        /**
         * Mounts and lays out an inspector.
         *
         * @param inspector inspector under test
         */
        private Fixture(EditorInspector<?> inspector) {
            var context = new DefaultUIContext();
            overlay.content(inspector.content());
            overlay.setUiContextInternal(context);
            input = new InputHandle(overlay, context);
            layout();
        }

        /** Arranges the inspector and applies pending widget changes. */
        private void layout() {
            overlay.measure(new LayoutContext(400, 400));
            overlay.arrange(new MutableRect(0, 0, 400, 400));
        }

        /**
         * Clicks a widget at its center.
         *
         * @param widget visible target
         */
        private void click(Widget widget) {
            var bounds = widget.layoutBounds();
            float x = bounds.x() + bounds.width() * 0.5f;
            float y = bounds.y() + bounds.height() * 0.5f;
            input.pointerPressed(x, y, 0, PointerButton.PRIMARY);
            input.pointerReleased(x, y, 0, PointerButton.PRIMARY);
            layout();
        }

        /**
         * Drags the free header area above or below another component's midpoint.
         *
         * @param source component to drag
         * @param target destination component
         * @param before whether to target its upper half
         */
        private void drag(InspectorComponent source, InspectorComponent target, boolean before) {
            var from = source.header().layoutBounds();
            var to = target.layoutBounds();
            float x = from.x() + from.width() * 0.5f;
            float y = before ? to.y() + 2 : to.bottom() - 2;
            input.pointerPressed(x, from.y() + from.height() * 0.5f, 0, PointerButton.PRIMARY);
            input.pointerMoved(x, y, 0);
            input.pointerReleased(x, y, 0, PointerButton.PRIMARY);
            layout();
        }
    }
}

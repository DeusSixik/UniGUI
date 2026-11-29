package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.NumberField;
import dev.sixik.unigui.widgets.interaction.TextInput;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Consumer;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EditorInspectorTest {
    private static final class Target {
        private double size;
        private String name;

        private Target(double size, String name) {
            this.size = size;
            this.name = name;
        }
    }

    @Test
    void numericProperty_displaysMixedValuesAndWritesEachSelectedItem() {
        EditorInspector<Target> inspector = new EditorInspector<>();
        NumberField field = new NumberField();
        inspector.addProperty(inspector.section("Dimensions"),
                new EditorInspector.Property<>("Size", target -> target.size, (target, value) -> target.size = value),
                EditorInspector.numberField(field));
        assertFalse(field.enabled());
        EditorSelection<Target> selection = new EditorSelection<>();
        Target a = new Target(1, "A");
        Target b = new Target(2, "B");
        AtomicInteger commits = new AtomicInteger();
        inspector.onBeginEdit((widget, targets) -> {
            assertSame(field, widget);
            assertEquals(List.of(a, b), targets);
            return commits::incrementAndGet;
        });

        try (var subscription = inspector.observe(selection)) {
            selection.set(List.of(a, b), b);
            assertTrue(field.enabled());
            assertTrue(Double.isNaN(field.value()));
            assertEquals("", field.text());
            assertEquals("\u2014", field.placeholder());
            field.value(7);
            assertEquals(7, a.size, 0.0);
            assertEquals(7, b.size, 0.0);
            assertEquals(1, commits.get());

            inspector.editable(false);
            field.value(12);
            assertEquals(7, a.size, 0.0);
            assertEquals(7, b.size, 0.0);
            assertFalse(field.enabled());
        }
    }

    @Test
    void customSectionAndField_bindToModelWithoutFeedback() {
        EditorInspector<Target> inspector = new EditorInspector<>();
        Label help = new Label("Custom section");
        inspector.addSection(help);
        TextInput input = new TextInput("");
        EditorInspector.Field<String> adapter = new EditorInspector.Field<>() {
            @Override
            public Widget widget() {
                return input;
            }

            @Override
            public void display(EditorInspector.Value<String> value) {
                input.enabled(value.editable());
                input.text(value.targetCount() == 0 || value.mixed() ? "" : value.value());
            }

            @Override
            public void onEdit(Consumer<String> listener) {
                input.onTextChanged(event -> listener.accept(event.newText()));
            }
        };
        AtomicInteger edits = new AtomicInteger();
        inspector.addProperty(inspector.section("Name"), new EditorInspector.Property<>("Name", target -> target.name,
                (target, text) -> {
                    target.name = text;
                    edits.incrementAndGet();
                }), adapter);
        Target target = new Target(1, "Before");
        inspector.setTargets(new EditorSelection.State<>(List.of(target), target));
        inspector.content().applyQueuedMutations();
        assertSame(help, inspector.content().children().get(0));
        assertEquals("Before", input.text());
        assertEquals(0, edits.get());

        input.text("After");
        assertEquals("After", target.name);
        assertEquals(1, edits.get());
    }
}

package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.NumberField;
import dev.sixik.unigui.widgets.interaction.TextInput;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class EditorInspectorTest {
    /** Verifies theme, initial editability and grouped writes for a builder-bound selection. */
    @Test
    void builder_numericProperty_preservesInspectorBindingBehavior() {
        EditorSelection<Target> selection = new EditorSelection<>();
        Target first = new Target(1, "A");
        Target second = new Target(2, "B");
        selection.set(List.of(first, second), second);
        NumberField field = new NumberField();
        EditorTheme theme = new EditorTheme() {
            /** {@inheritDoc} */
            @Override
            public NumberField numberField() {
                return field;
            }
        };
        AtomicInteger commits = new AtomicInteger();

        try (var inspector = EditorInspector.<Target>builder().theme(theme).selection(selection).editable(false)
                .onBeginEdit((widget, targets) -> {
                    assertSame(field, widget);
                    assertEquals(List.of(first, second), targets);
                    return commits::incrementAndGet;
                })
                .section("Dimensions", section -> section.number("Size", target -> target.size,
                        (target, value) -> target.size = value, input -> input.range(0, 8)))
                .build()) {
            assertTrue(inspector.ownsField(field));
            assertFalse(field.enabled());
            assertEquals("\u2014", field.placeholder());

            inspector.editable(true);
            field.value(10);
            assertEquals(8, first.size, 0.0);
            assertEquals(8, second.size, 0.0);
            assertEquals(1, commits.get());
        }
    }

    /** Verifies section order, independent factory products and disposal of one selection binding. */
    @Test
    void builder_reusedDefinition_createsIndependentViews() {
        Target first = new Target(1, "A");
        Target second = new Target(2, "B");
        EditorSelection<Target> selection = new EditorSelection<>();
        selection.set(List.of(first), first);
        List<NumberField> fields = new ArrayList<>();
        var builder = EditorInspector.<Target>builder().selection(selection)
                .customSection(() -> new Label("Header"))
                .section("Details", section -> section
                        .widget(() -> new Label("Units"))
                        .property(new EditorInspector.Property<>("Size", target -> target.size, null), () -> {
                            NumberField field = new NumberField();
                            fields.add(field);
                            return EditorInspector.numberField(field);
                        }));

        try (var left = builder.build(); var right = builder.build()) {
            left.content().measure(new LayoutContext(200, 100));
            right.content().measure(new LayoutContext(200, 100));
            List<Widget> sections = left.content().children();
            assertEquals("Header", ((Label) sections.get(0)).text());
            assertEquals("Details", ((Label) sections.get(1).children().get(0)).text());
            assertEquals("Units", ((Label) sections.get(1).children().get(1)).text());
            assertNotSame(sections.get(0), right.content().children().get(0));
            assertTrue(left.ownsField(fields.get(0)));
            assertTrue(right.ownsField(fields.get(1)));
            assertFalse(left.ownsField(fields.get(1)));
            assertFalse(fields.get(0).enabled());

            left.close();
            selection.set(List.of(second), second);
            assertEquals(1, fields.get(0).value(), 0.0);
            assertEquals(2, fields.get(1).value(), 0.0);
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

    private static final class Target {
        private double size;
        private String name;

        private Target(double size, String name) {
            this.size = size;
            this.name = name;
        }
    }
}

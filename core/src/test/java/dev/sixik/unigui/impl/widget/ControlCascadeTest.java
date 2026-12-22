package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.impl.style.DefaultStylePack;
import dev.sixik.unigui.impl.style.DefaultTheme;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.Slider;
import dev.sixik.unigui.xaml.Xaml;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static dev.sixik.unigui.api.style.StyleKeys.*;
import static dev.sixik.unigui.api.style.WidgetState.*;
import static org.junit.jupiter.api.Assertions.*;

/** Сверяет результат каскада из Inspector с командами повторной отрисовки одного экземпляра. */
class ControlCascadeTest {
    private final DrawList commands = new DrawList();
    private final DefaultRenderContext draw = new DefaultRenderContext(commands);
    private final MutableRect bounds = new MutableRect(0, 0, 180, 40);

    static Stream<Arguments> states() {
        return Stream.of("Button", "Slider").flatMap(type -> Stream.of(
                Arguments.of(type, NORMAL, NORMAL, 1f),
                Arguments.of(type, HOVERED.and(FOCUSED), FOCUSED, 3f),
                Arguments.of(type, PRESSED.and(FOCUSED), PRESSED, 4f),
                Arguments.of(type, HOVERED.and(PRESSED).and(FOCUSED), HOVERED.and(PRESSED), 5f),
                Arguments.of(type, DISABLED.and(FOCUSED), DISABLED, 6f)));
    }

    @ParameterizedTest(name = "{0} / {1}")
    @MethodSource("states")
    void removingOverridesRestoresEachLayerInOrder(String type, WidgetState state, WidgetState rule, float radius) {
        StyleKey<Float> key = type.equals("Button") ? RADIUS : THUMB_RADIUS;
        var themed = new MutableStyle().put(key, 1f).put(key, DISABLED, 6f)
                .put(key, HOVERED.and(PRESSED), 5f).put(key, PRESSED, 4f)
                .put(key, FOCUSED, 3f).put(key, HOVERED, 2f);
        var pack = StylePack.create("shop").putStyle(type, themed);
        var root = new VBox();
        root.setUiContextInternal(new DefaultUIContext().theme(StylePack.from(StylePackXml.toXmlString(pack))));
        var owner = (WidgetBase) Xaml.load("<" + type + "/>");
        root.addChild(owner);
        root.applyQueuedMutations();
        owner.arrange(bounds);
        var preview = (StylePart.Preview) owner;
        preview.previewStyleState(state);
        assertRadius(owner, key, radius);
        assertSame(rule, owner.traceStyle(key, state).sources().get(0).rule());

        root.localStyle("*", new MutableStyle().put(key, state, 7f));
        root.localStyle(type, new MutableStyle().put(key, 8f));
        owner.localStyle(type, new MutableStyle().put(key, 9f));
        if (owner instanceof Slider slider) slider.thumbRadius(10f);
        else ((Button) owner).radius(10f);
        owner.style(style -> style.put(key, 11f));
        assertRadius(owner, key, 11f);
        owner.styleClear();
        assertRadius(owner, key, 10f);
        if (owner instanceof Slider slider) slider.thumbRadius(null);
        else {
            var button = (Button) owner;
            button.boxStyle(button.boxStyle().without(key));
        }
        assertRadius(owner, key, 9f);
        owner.localStyle(type, null);
        assertRadius(owner, key, 8f);
        root.localStyle(type, null);
        assertRadius(owner, key, 7f);
        owner.styleScope(true);
        assertRadius(owner, key, radius);
        owner.styleScope(false);
        assertRadius(owner, key, 7f);
        root.localStyle("*", null);
        assertRadius(owner, key, radius);
        preview.previewStyleState(null);
        assertSame(NORMAL, owner.activeState());
        assertRadius(owner, key, 1f);
    }

    private void assertRadius(WidgetBase owner, StyleKey<Float> key, float expected) {
        commands.clear();
        owner.renderCached(draw);
        var trace = owner.traceStyle(key, owner.activeState());
        assertEquals(expected, trace.sources().get(0).value(), trace.sources()::toString);
        int index = owner instanceof Slider ? commands.size() - 1 : 0;
        assertEquals(expected, commands.commands().get(index).radius(), trace.sources()::toString);
    }

    static Stream<Arguments> builtIns() {
        return Stream.of("Slider", "Button", "ToggleButton", "Checkbox")
                .flatMap(name -> Stream.of(Arguments.of(name, "default", DefaultTheme.INSTANCE),
                        Arguments.of(name, "pack", DefaultStylePack.copy())));
    }

    @ParameterizedTest(name = "{0} / {1}")
    @MethodSource("builtIns")
    void existingThemesAllowJavaRendererAndRestoreNativeCommands(String type, String source, Theme theme) {
        var owner = (WidgetBase) Xaml.load("<" + type + "/>");
        owner.setUiContextInternal(new DefaultUIContext().theme(theme));
        owner.arrange(bounds);
        owner.renderCached(draw);
        var nativeCommands = signature();
        assertFalse(nativeCommands.isEmpty());
        var calls = new AtomicInteger();
        owner.renderer(WidgetRender.of(owner.getClass(), (scope, target) -> {
            assertSame(owner, target);
            calls.incrementAndGet();
        }));
        commands.clear();
        owner.renderCached(draw);
        assertEquals(1, calls.get());
        assertEquals(0, commands.size());
        owner.renderer(null);
        commands.clear();
        owner.renderCached(draw);
        assertEquals(nativeCommands, signature());
    }

    private List<String> signature() {
        return commands.commands().stream().map(c -> c.type() + "/" + c.radius() + "/"
                + (c.paint() == null || c.paint().color() == null ? "" : c.paint().color().toHexString(true))).toList();
    }
}

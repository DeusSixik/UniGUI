package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.interaction.Button;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static dev.sixik.unigui.api.style.StyleKeys.*;
import static org.junit.jupiter.api.Assertions.*;

class ThemeInvalidationTest {
    private record Change(String name, Theme theme, Runnable reset) {
        @Override public String toString() { return name; }
    }

    private static Stream<Change> changes() {
        var large = new MutableStyle().put(TEXT_SIZE, 32f);
        var pack = StylePack.create("shop").putStyle("Button", large);
        var other = StylePack.create("shop").putStyle("Button", large);
        var fallback = StylePack.create("shop").fallback(large);
        var direct = new MutableTheme().put("Button", large);
        var base = new MutableTheme().fallback(large);
        return Stream.of(
                new Change("remove rule", pack, () -> pack.removeStyle("Button")),
                new Change("replace rule", other, () -> other.putStyle("Button", Style.EMPTY)),
                new Change("clear pack fallback", fallback, () -> fallback.fallback(null)),
                new Change("replace in mutable theme", direct, () -> direct.put("Button", Style.EMPTY)),
                new Change("clear theme fallback", base, () -> base.fallback(null)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("changes")
    void droppingTheOnlyDeclarationInvalidatesMeasurement(Change change) {
        var ui = new DefaultUIContext().theme(change.theme());
        var button = new Button("Confirm");
        button.setUiContextInternal(ui);
        var available = new LayoutContext(500, 100);
        button.measureCached(available);
        var before = button.desiredSize();
        long version = ui.styleVersion();
        change.reset().run();
        button.measureCached(available);
        var cached = button.desiredSize();
        button.measure(available);
        assertTrue(cached.width() < before.width(), "Cached size still uses the old font");
        assertEquals(button.desiredSize(), cached);
        long after = ui.styleVersion();
        assertTrue(after > version);
        assertEquals(after, ui.styleVersion());
    }

    @Test
    void replacementWithOneFewerDeclarationCannotReuseCachedSurface() {
        var first = StylePack.create("old").putStyle("Button", new MutableStyle().put(RADIUS, 12f).put(BORDER_WIDTH, 3f));
        var second = StylePack.create("next").putStyle("Button", new MutableStyle().put(RADIUS, 2f));
        var ui = new DefaultUIContext().theme(first);
        var button = new Button("Save");
        button.setUiContextInternal(ui);
        button.arrange(new MutableRect(0, 0, 140, 40));
        var draw = new DefaultRenderContext(new DrawList());
        button.renderCached(draw);
        assertEquals(12f, button.radius());
        long version = ui.styleVersion();
        ui.theme(second);
        button.renderCached(draw);
        assertEquals(2f, button.radius());
        assertTrue(ui.styleVersion() > version);
    }

    @Test
    void replacingNamedFallbackAndEditingTheReplacementAreBothObserved() {
        var rule = new MutableStyle().put(RADIUS, 11f);
        var pack = StylePack.create("shop").putStyle("base", rule).fallbackStyle("base");
        var ui = new DefaultUIContext().theme(pack);
        long before = ui.styleVersion();
        pack.fallbackStyle("");
        assertTrue(ui.styleVersion() > before);
        long detached = ui.styleVersion();
        var replacement = new MutableStyle();
        pack.putStyle("base", replacement);
        long replaced = ui.styleVersion();
        assertTrue(replaced > detached);
        replacement.put(RADIUS, 6f);
        assertTrue(ui.styleVersion() > replaced);
        long after = ui.styleVersion();
        rule.put(RADIUS, 10f);
        assertEquals(after, ui.styleVersion());
    }
}

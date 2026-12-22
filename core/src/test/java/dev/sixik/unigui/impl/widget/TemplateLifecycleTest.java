package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.style.StyleKeyRegistry;
import dev.sixik.unigui.api.style.StylePack;
import dev.sixik.unigui.api.style.StylePackXml;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.Slider;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.bind.XamlBindingContext;
import dev.sixik.unigui.xaml.format.Baml;
import dev.sixik.unigui.xaml.load.DocumentValidator;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class TemplateLifecycleTest {
    private static String template(String type, String label) {
        String parts = type.equals("Slider") ? "<Box Part='Track'/><Box Part='Thumb'/>" : "";
        return "<ControlTemplate Target='" + type + "'><StackPanel>" + label + parts + "</StackPanel></ControlTemplate>";
    }

    private static String local(String type, String template) {
        return "<%1$s><%1$s.Template>%2$s</%1$s.Template></%1$s>".formatted(type, template);
    }

    private static StylePack theme(String type, String name) {
        String label = "<Label text='{Binding " + name + "}'/>";
        return StylePack.from("<StylePack>" + template(type, label) + "</StylePack>");
    }

    private static Label label(WidgetBase owner) {
        return (Label) owner.children().get(0).children().get(0);
    }

    @ParameterizedTest
    @CsvSource({"Button, XAML", "Button, BAML", "Slider, XAML", "Slider, BAML"})
    void localThenThemeThenFailedReloadThenClose(String type, String format) {
        var data = XamlBindingContext.empty();
        var title = data.mutable("title", String.class, "one");
        var options = LoadOptions.DEFAULT.bindingContext(data);
        var xml = local(type, template(type, "<Label text='{Binding title}'/>"));
        var screen = format.equals("XAML") ? Xaml.loadScreen(xml, options)
                : Xaml.loadScreen(Baml.compile(xml), options);
        var owner = (WidgetBase) screen.root();
        var ui = new DefaultUIContext().theme(theme(type, "title"));
        var draw = new DefaultRenderContext(new DrawList());
        owner.setUiContextInternal(ui);
        owner.arrange(new MutableRect(0, 0, 160, 36));
        var localLabel = label(owner);
        var localRoot = localLabel.parent();
        assertEquals("one", localLabel.text());
        if (owner instanceof Slider slider) slider.template(null);
        else ((Button) owner).template(null);
        assertNull(localRoot.parent());
        var first = label(owner);
        assertNotSame(localLabel, first);
        title.set("two");
        assertEquals("one", localLabel.text());
        assertEquals("two", first.text());

        ui.theme(theme(type, "missing"));
        owner.renderCached(draw);
        assertSame(first, label(owner));
        assertNotNull(problem(owner));
        title.set("three");
        assertEquals("three", first.text());

        ui.theme(theme(type, "title"));
        owner.renderCached(draw);
        assertNull(problem(owner));
        var second = label(owner);
        assertNotSame(first, second);
        title.set("four");
        assertEquals("three", first.text());
        assertEquals("four", second.text());
        screen.close();
        title.set("five");
        assertEquals("four", second.text());
        owner.renderCached(draw);
        assertTrue(owner.children().isEmpty());
        owner.dispose();
    }

    private static String problem(WidgetBase owner) {
        return owner instanceof Slider slider ? slider.templateProblem() : ((Button) owner).templateProblem();
    }

    static Stream<Arguments> invalidTemplates() {
        return Stream.of("Button", "Slider").flatMap(type -> Stream.of(
                Arguments.of(type, "<Label text='{TemplateBinding unknown}'/>", "unknown"),
                Arguments.of(type, "<Box background='{TemplateBinding enabled}'/>", "enabled"),
                Arguments.of(type, "<Box Part='UnknownPart'/>", "UnknownPart"),
                Arguments.of(type, "<Box><Slider/></Box>", "Slider")));
    }

    @ParameterizedTest(name = "{0} / {2}")
    @MethodSource("invalidTemplates")
    void invalidDeclarationsAreRejectedInThePackEditorAndBothScreenFormats(String type, String node, String cause) {
        String template = template(type, node);
        var pack = StylePackXml.parseEditor("<StylePack>" + template + "</StylePack>",
                StyleKeyRegistry.builtIns(), "styles/main.xml");
        var problem = pack.firstDiagnostic().orElseThrow();
        assertTrue(problem.hasLocation());
        assertTrue(problem.message().startsWith("styles/main.xml: "));
        assertTrue(problem.message().contains(cause), problem.message());
        String xml = local(type, template);
        var validator = new DocumentValidator(Xaml.defaultSchema());
        var result = validator.validate(xml);
        assertTrue(result.diagnostics().stream().anyMatch(d -> d.hasLocation() && d.message().contains(cause)),
                result.diagnostics()::toString);
        assertThrows(XamlLoadException.class, () -> Xaml.load(xml));
        byte[] binary = Baml.compile(xml);
        assertFalse(validator.validate(Baml.read(binary)).valid());
        assertThrows(XamlLoadException.class, () -> Xaml.load(binary));
    }
}

package dev.sixik.unigui.xaml;

import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.text.DefaultFontRegistry;
import dev.sixik.unigui.widgets.display.TextWidget;
import dev.sixik.unigui.widgets.interaction.ButtonBase;
import dev.sixik.unigui.xaml.format.Baml;
import dev.sixik.unigui.xaml.bind.XamlBindingContext;
import dev.sixik.unigui.xaml.component.ComponentHost;
import dev.sixik.unigui.xaml.edit.GameAssets;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.load.DocumentValidator;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextRunsTest {
    private static final DocumentValidator VALIDATOR = new DocumentValidator(Xaml.defaultSchema());

    private static RichText rendered(Widget widget) {
        return widget instanceof TextWidget label ? label.renderedRichText() : ((ButtonBase<?>) widget).renderedRichText();
    }

    @Test
    void explicitRunSizeAndFontSurviveCascadingSnapshotsAndBaml() {
        try (var fonts = new DefaultFontRegistry()) {
            var title = fonts.registerSystem("title", "Serif");
            var price = fonts.registerSystem("price", "Monospaced");
            var options = LoadOptions.strict().fontResolver(fonts::find);
            for (String type : List.of("Label", "TextBlock", "Text", "RichTextView", "Button", "Checkbox")) {
                String xml = """
                        <%1$s font="title" fontSize="17">
                            <%1$s.RichText>
                                <Run text="Цена &amp; "/>
                                <Run text="150" color="#FCA640" font="price" fontSize="9"/>
                                <Run text=" &#10;монет"/>
                            </%1$s.RichText>
                        </%1$s>""".formatted(type);
                assertTrue(VALIDATOR.validate(xml).valid(), () -> VALIDATOR.validate(xml).diagnostics().toString());
                var snapshot = Xaml.snapshot(Xaml.load(xml, options)).document();
                assertTrue(snapshot.root().property("text").isEmpty());
                assertEquals(1, dev.sixik.unigui.xaml.edit.Hierarchy.rows(snapshot, Xaml.defaultSchema()).size());
                for (Widget widget : List.of(Xaml.load(Baml.compile(xml), options),
                        Xaml.load(XamlFormat.INSTANCE.write(snapshot), options))) {
                    var text = rendered(widget);
                    assertEquals("Цена & 150 \nмонет", text.plainText(), type);
                    assertEquals(3, text.textRuns().size());
                    var runs = text.textRuns();
                    assertSame(title, runs.get(0).font());
                    assertEquals(17, runs.get(0).pixelSize());
                    assertNull(runs.get(0).color());
                    assertSame(price, runs.get(1).font());
                    assertEquals(9, runs.get(1).pixelSize());
                    assertEquals(0xFC / 255f, runs.get(1).color().r(), 0.001);
                    assertEquals(17, runs.get(2).pixelSize());
                    assertEquals(9, text.slice(7, 9).inheritTextStyle(24f, null, null).textRuns().get(0).pixelSize());
                }
            }
        }
    }

    @Test
    void bindingTranslationAndIconKeepTheirSourceAcrossUpdatesAndSnapshots() {
        var bindings = XamlBindingContext.empty();
        var price = bindings.mutable("shop.price", Integer.class, 21);
        var options = LoadOptions.strict().bindingContext(bindings);
        String xml = """
                <Button fontSize="16"><Button.RichText>
                    <Run text="{Translate shop.buy}"/>
                    <Run text=" "/>
                    <Run text="{Binding shop.price}" color="#FCA640"/>
                    <Run text="{Icon icons/coin.png}"/>
                    <Run text="{Binding Path=shop.price, Mode=OneTime}" fontSize="11"/>
                </Button.RichText></Button>""";
        var previous = GameAssets.current();
        GameAssets.install(new GameAssets() {
            public List<String> ids(Kind kind) { return List.of(); }
            public String translate(String key) { return key.equals("shop.buy") ? "Купить" : key; }
        });
        try {
            assertTrue(VALIDATOR.validate(xml).valid());
            Widget button;
            try (var screen = Xaml.loadScreen(Baml.compile(xml), options)) {
                button = screen.root();
                var rich = rendered(button);
                assertTrue(rich.plainText().startsWith("Купить 21"));
                var icon = assertInstanceOf(dev.sixik.unigui.api.text.InlineContentSpan.class, rich.spans().get(3));
                assertEquals("icons/coin.png", icon.id());
                assertEquals(16f, icon.width());
                price.set(37);
                rich = rendered(button);
                assertEquals("37", rich.textRuns().get(2).text());
                assertNotNull(rich.textRuns().get(2).color());
                assertEquals("21", rich.textRuns().get(3).text());
                assertEquals(11, rich.textRuns().get(3).pixelSize());
                String saved = XamlFormat.INSTANCE.write(Xaml.snapshot(button).document());
                for (var token : List.of("{Translate shop.buy}", "{Binding shop.price}", "{Icon icons/coin.png}"))
                    assertTrue(saved.contains(token), saved);
                assertTrue(VALIDATOR.validate(saved).valid());
            }
            price.set(48);
            assertTrue(rendered(button).plainText().startsWith("Купить 37"));
        } finally {
            GameAssets.install(previous);
        }
    }

    @Test
    void componentRunValuesUpdateIndependentlyEvenWhenInitiallyEmpty() {
        String xml = """
                <Component xmlns:x="https://unigui.dev/xaml" x:Name="Cost">
                    <Component.Contract>
                        <Param Name="Title" Type="string" Default=""/>
                        <Var Name="Price" Type="int" Default="15"/>
                    </Component.Contract>
                    <Label><Label.RichText>
                        <Run text="{Param Title}"/>
                        <Run text="{Var Price}" fontSize="20"/>
                    </Label.RichText></Label>
                    <Component.Graph><Node Id="start" Type="Event.Construct"/></Component.Graph>
                </Component>""";
        assertTrue(VALIDATOR.validate(xml).valid(), () -> VALIDATOR.validate(xml).diagnostics().toString());
        assertFalse(VALIDATOR.validate(xml.replace("{Var Price}", "{Var Missing}")).valid());
        try (var screen = Xaml.loadScreen(xml)) {
            var host = (ComponentHost) screen.root();
            var label = host.screen().orElseThrow().root();
            assertEquals("15", rendered(label).plainText());
            host.instance().set("Title", "Price ");
            host.instance().variable("Price", 50);
            assertEquals("Price 50", rendered(label).plainText());
            assertEquals(20, rendered(label).textRuns().get(1).pixelSize());
        }
    }

    @Test
    void rejectsUnsupportedAndConflictingDeclarations() {
        for (var xml : List.of(
                "<TextField><TextField.RichText><Run text='Hello'/></TextField.RichText></TextField>",
                "<Button text='Buy'><Button.RichText><Run text='Sell'/></Button.RichText></Button>",
                "<Label text='{Binding price}'><Label.RichText><Run text='1'/></Label.RichText></Label>",
                "<Label><Label.RichText><Run text='x' fontSize='NaN'/></Label.RichText></Label>",
                "<Label><Label.RichText><Run text='x' wrong='bad'/></Label.RichText></Label>",
                "<Label><Label.RichText><Button/></Label.RichText></Label>",
                "<Label><Label.RichText><Run text='{Binding price, Mode=TwoWay}'/></Label.RichText></Label>",
                "<Label><Label.RichText><Run text='{Translate}'/></Label.RichText></Label>",
                "<Label><Label.RichText><Run text='{Icon}'/></Label.RichText></Label>")) {
            assertFalse(VALIDATOR.validate(xml).valid(), xml);
            assertThrows(XamlLoadException.class, () -> Xaml.load(xml), xml);
        }
    }
}

package dev.sixik.unigui.demo.mod;

import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.StylePack;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.ui.UiEditor;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.xaml.component.Args;
import dev.sixik.unigui.xaml.pack.AssetPack;
import dev.sixik.unigui.xaml.pack.PackInstallation;
import dev.sixik.unigui.xaml.pack.UiMods;
import dev.sixik.unigui.xaml.pack.UiScreenHandle;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Пример мода: контракт из Java, UI по умолчанию из uipacks/, покупка через Java. */
final class DemoShopModTest {
    private PackInstallation installation;
    private AssetPack pack;

    @BeforeEach
    void setUp() throws Exception {
        DemoShopMod.register();
        DemoShopMod.resetBalance();
        pack = AssetPack.openFolder(Path.of(DemoShopModTest.class.getResource("/uipacks/demo_shop").toURI()));
        installation = pack.install();
        assertEquals(List.of(), installation.problems());
    }

    @AfterEach
    void tearDown() {
        installation.close();
    }

    private static Widget find(Widget widget, String id) {
        if (id.equals(widget.id())) return widget;
        for (Widget child : widget.children()) {
            Widget found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }

    private static List<Widget> all(Widget widget, String id, List<Widget> into) {
        if (id.equals(widget.id())) into.add(widget);
        for (Widget child : widget.children()) all(child, id, into);
        return into;
    }

    private static String text(UiScreenHandle shop, String id) {
        return ((Label) find(shop.root(), id)).text();
    }

    @Test
    void theDefaultScreenShowsTheGoodsAndBuysThroughJava() {
        try (UiScreenHandle shop = UiMods.load(DemoShopMod.SCREEN,
                Args.of("Products", DemoShopMod.PRODUCTS, "Balance", DemoShopMod.balance()))) {
            shop.instance().flush();
            assertEquals("100", text(shop, "balance"));
            List<Widget> prices = all(shop.root(), "price", new ArrayList<>());
            assertEquals(3, prices.size(), "a row for every product");
            assertEquals("60 coins", ((Label) prices.get(0)).text(), "the price text comes from Java");

            ((Button) all(shop.root(), "buy", new ArrayList<>()).get(0)).click();
            shop.instance().flush();
            assertEquals(40, DemoShopMod.balance());
            assertEquals("40", text(shop, "balance"));
            assertEquals("Bought Iron Sword", text(shop, "message"));
            List<Widget> buttons = all(shop.root(), "buy", new ArrayList<>());
            assertFalse(((Button) buttons.get(0)).enabled(), "the sword is too expensive now");
            assertTrue(((Button) buttons.get(2)).enabled(), "bread is still affordable");
        }
    }

    @Test
    void theDefaultPackHasNoProblemsInTheEditor() {
        Project project = Project.of(pack);
        project.defaults(pack);
        assertEquals(List.of(), project.check());
        assertEquals(Project.Origin.DEFAULT, project.origin("screens/shop.xaml"));
        assertEquals(List.of(), project.session("screens/shop.xaml").allDiagnostics(), "the status bar is clean");
        assertEquals(List.of(), project.session("components/productRow.xaml").allDiagnostics());
    }

    private static Widget editorControl(Widget root, String id) {
        if (root.id() != null && root.id().equals(id)) return root;
        if (root instanceof ChildContainer children) children.applyQueuedMutations();
        for (var child : root.children()) {
            var result = editorControl(child, id);
            if (result != null) return result;
        }
        return null;
    }

    @Test
    void exportedStyleOverlayWorksOnTheUnmodifiedShop() {
        var project = Project.of(pack);
        project.defaults(pack);
        project.addResource("styles/palette.xml", """
                <StylePack id="palette" xmlns:x="https://unigui.dev/xaml">
                  <StylePack.Resources><x:Color x:Key="Ink">#18B699</x:Color></StylePack.Resources>
                  <Style id="purchase" target="Button">
                    <Setter property="background.color" value="{StaticResource Ink}"/>
                    <State name="HOVERED"><Setter property="background.color" value="#FF9944"/></State>
                  </Style>
                </StylePack>""".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var shell = UiEditor.project(project, null, null);
        UiEditor.openFirst(shell);
        assertTrue(shell.context().commands().run("view.styles", shell.context()));
        Widget panel = shell.shell().dock().findPane(UiEditor.STYLES).content();
        var source = (ComboBox) editorControl(panel, "pack.source");
        source.selectedIndex(source.items().indexOf("styles/palette.xml"));
        ((Button) editorControl(panel, "pack.template")).click();
        ((Button) editorControl(panel, "template.numbered")).click();
        var target = (ComboBox) editorControl(panel, "template.target");
        target.selectedIndex(target.items().indexOf("Button"));
        ((Button) editorControl(panel, "template.filled")).click();
        ((Button) editorControl(panel, "pack.screen")).click();
        var overlay = AssetPack.read(project.toOverlayArchive());
        assertFalse(overlay.has("screens/shop.xaml"));
        assertFalse(overlay.has("components/productRow.xaml"));
        assertTrue(overlay.text("styles/screens/shop.xml").orElseThrow().contains("{StaticResource Ink}"));
        try (var installed = overlay.install()) {
            assertEquals(List.of(), installed.problems());
            var shop = UiMods.screen(DemoShopMod.SCREEN,
                    Args.of("Products", DemoShopMod.PRODUCTS, "Balance", DemoShopMod.balance()));
            try {
                var context = shop.screen().context();
                var theme = assertInstanceOf(StylePack.class, context.theme());
                assertNotNull(theme.sliderTemplate());
                ((WidgetBase) shop.root()).setUiContextInternal(context);
                shop.instance().flush();
                var buy = (Button) all(shop.root(), "buy", new ArrayList<>()).get(0);
                assertNotNull(theme.buttonTemplate());
                assertNull(buy.templateProblem());
                assertEquals(2, buy.children().get(0).children().size());
                var background = (Box) buy.children().get(0).children().get(0);
                buy.arrange(new MutableRect(0, 0, 160, 42));
                for (var state : List.of(WidgetState.NORMAL, WidgetState.HOVERED)) {
                    var sourceColor = buy.explainStyle(StyleKeys.BACKGROUND_COLOR, state).get(0).value();
                    String expected = state == WidgetState.NORMAL ? "#18B699" : "#FF9944";
                    assertEquals(expected, new MutableColor().set((dev.sixik.unigui.api.math.ColorView) sourceColor).toHexString(false));
                    buy.previewStyleState(state);
                    buy.renderCached(new DefaultRenderContext(new DrawList()));
                    assertEquals(expected, background.background().toHexString(false));
                }
                buy.previewStyleState(null);
                buy.click();
                shop.instance().flush();
                assertEquals("40", text(shop, "balance"));
            } finally {
                shop.screen().closeCallback().run();
            }
        }
    }

    @Test
    void theContractIsRegisteredOnce() {
        DemoShopMod.register();
        assertTrue(UiMods.contract(DemoShopMod.SCREEN).isPresent());
        assertEquals(1, UiMods.contracts().stream().filter(c -> c.id().equals(DemoShopMod.SCREEN)).count());
    }
}

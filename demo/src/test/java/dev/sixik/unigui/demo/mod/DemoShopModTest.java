package dev.sixik.unigui.demo.mod;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.Button;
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

    @Test
    void theContractIsRegisteredOnce() {
        DemoShopMod.register();
        assertTrue(UiMods.contract(DemoShopMod.SCREEN).isPresent());
        assertEquals(1, UiMods.contracts().stream().filter(c -> c.id().equals(DemoShopMod.SCREEN)).count());
    }
}

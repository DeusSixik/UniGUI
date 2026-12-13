package dev.sixik.unigui.xaml.pack;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.xaml.component.Args;
import dev.sixik.unigui.xaml.component.Contract;
import dev.sixik.unigui.xaml.component.UiContract;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Экраны модов: контракт из Java подмешивается в разметку пака, граф вызывает Java, документ заменяет функции. */
final class UiModsTest {
    private final List<AutoCloseable> closing = new ArrayList<>();

    @AfterEach
    void cleanUp() throws Exception {
        for (int i = closing.size() - 1; i >= 0; i--) closing.get(i).close();
    }

    private record Product(String id, String title, int price) {
    }

    private void register() {
        closing.add(UiMods.register(UiContract.screen("modshop:shop")
                .struct("ModShopProduct", s -> s.field("id", "string").field("title", "string").field("price", "int"))
                .param("Products", "list:struct:ModShopProduct", "Goods for sale")
                .param("Balance", "int", "100", "Coins of the player")
                .param("Selected", "string", "Product to buy")
                .event("BuySelected", Contract.Direction.IN)
                .function("Buy", f -> f.input("id", "string").output("ok", "bool"))
                .function("PriceText", f -> f.input("price", "int").output("text", "string").pure().overridable()
                        .body((screen, args) -> args.get("price") + " coins"))
                .build()));
    }

    private void pack(String screen) {
        PackInstallation installation = AssetPack.read(new AssetPackWriter(new PackManifest("modshop", "1", "Shop", ""))
                .add("screens/shop.xaml", screen).toBytes()).install();
        closing.add(installation::close);
    }

    private static Widget find(Widget widget, String id) {
        if (id.equals(widget.id())) return widget;
        for (Widget child : widget.children()) {
            Widget found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }

    private static String text(UiScreenHandle screen, String id) {
        return ((Label) find(screen.root(), id)).text();
    }

    @Test
    void aPlainScreenGetsTheModMembersAndItsDataBeforeConstruct() {
        register();
        pack("""
                <VBox><Label id="balance" text="{Param Balance}"/></VBox>""");
        UiScreenHandle shop = UiMods.load("modshop:shop", Args.of("Balance", 90,
                "Products", List.of(new Product("sword", "Iron Sword", 60), Map.of("id", "bow", "price", 20))));
        closing.add(shop);
        assertEquals("90", text(shop, "balance"));
        shop.set("Balance", 50);
        assertEquals("50", text(shop, "balance"));
        assertEquals(2, ((List<?>) shop.get("Products")).size(), "records and maps become the struct of the mod");
        assertTrue(shop.instance().definition().contract().isProvided("Products"));
    }

    @Test
    void theGraphCallsJavaAndAScreenImplementationWins() {
        register();
        pack("""
                <Component x:Name="Shop" xmlns:x="https://unigui.dev/xaml">
                  <Component.Contract>
                    <Param Name="Balance" Type="int" Default="7" Description="Own default"/>
                    <Var Name="Result" Type="bool"/>
                  </Component.Contract>
                  <Component.Graph>
                    <Node Id="on" Type="Event.BuySelected" X="0" Y="0"/>
                    <Node Id="selected" Type="Param.Get" Name="Selected" X="0" Y="100"/>
                    <Node Id="buy" Type="Native.Call" Name="Buy" X="200" Y="0"/>
                    <Node Id="keep" Type="Var.Set" Name="Result" X="400" Y="0"/>
                    <Wire From="on.then" To="buy.exec"/>
                    <Wire From="selected.value" To="buy.id"/>
                    <Wire From="buy.then" To="keep.exec"/>
                    <Wire From="buy.ok" To="keep.value"/>
                  </Component.Graph>
                  <VBox><Label id="balance" text="{Param Balance}"/></VBox>
                </Component>""");
        UiScreenHandle shop = UiMods.load("modshop:shop", Args.of("Selected", "sword"));
        closing.add(shop);
        assertEquals("7", text(shop, "balance"), "the document keeps its own default");
        List<String> bought = new ArrayList<>();
        shop.implement("Buy", (screen, args) -> {
            bought.add((String) args.get("id"));
            return true;
        });
        shop.send("BuySelected", Args.empty());
        shop.instance().flush();
        assertEquals(List.of("sword"), bought);
        assertEquals(true, shop.get("Result"));
    }

    @Test
    void aFunctionWithoutJavaGivesDefaults() {
        register();
        pack("""
                <VBox/>""");
        UiScreenHandle shop = UiMods.load("modshop:shop", Args.empty());
        closing.add(shop);
        assertEquals(Map.of("ok", false), shop.call("Buy", Args.of("id", "x")));
        assertEquals(Map.of("text", "5 coins"), shop.call("PriceText", Args.of("price", 5)));
    }

    @Test
    void theDocumentReplacesAnOverridableFunctionAndCallsTheParent() {
        register();
        pack("""
                <Component x:Name="Shop" xmlns:x="https://unigui.dev/xaml">
                  <Component.Functions>
                    <Function Name="PriceText" Pure="true" Inputs="price:int" Outputs="text:string">
                      <Node Id="entry" Type="Function.Entry" X="0" Y="0"/>
                      <Node Id="result" Type="Function.Return" X="400" Y="0"/>
                      <Wire From="entry.then" To="result.exec"/>
                      <Node Id="parent" Type="Native.Parent" Name="PriceText" X="0" Y="100"/>
                      <Node Id="concat" Type="Text.Concat" X="200" Y="100" b="!"/>
                      <Wire From="entry.price" To="parent.price"/>
                      <Wire From="parent.text" To="concat.a"/>
                      <Wire From="concat.result" To="result.text"/>
                    </Function>
                  </Component.Functions>
                  <VBox/>
                </Component>""");
        UiScreenHandle shop = UiMods.load("modshop:shop", Args.empty());
        closing.add(shop);
        assertEquals(Map.of("text", "5 coins!"), shop.call("PriceText", Args.of("price", 5)));
    }

    @Test
    void aDocumentThatBreaksTheContractIsRejected() {
        register();
        pack("""
                <Component x:Name="Shop" xmlns:x="https://unigui.dev/xaml">
                  <Component.Contract><Param Name="Balance" Type="string"/></Component.Contract>
                  <VBox/>
                </Component>""");
        XamlLoadException wrongType = assertThrows(XamlLoadException.class, () -> UiMods.load("modshop:shop", Args.empty()));
        assertTrue(wrongType.getMessage().contains("provided by modshop as int"), wrongType.getMessage());
    }

    @Test
    void aFunctionThatIsNotOverridableCannotBeReplaced() {
        register();
        pack("""
                <Component x:Name="Shop" xmlns:x="https://unigui.dev/xaml">
                  <Component.Functions>
                    <Function Name="Buy" Inputs="id:string" Outputs="ok:bool">
                      <Node Id="entry" Type="Function.Entry" X="0" Y="0"/>
                      <Node Id="result" Type="Function.Return" X="400" Y="0"/>
                      <Wire From="entry.then" To="result.exec"/>
                    </Function>
                  </Component.Functions>
                  <VBox/>
                </Component>""");
        XamlLoadException replaced = assertThrows(XamlLoadException.class, () -> UiMods.load("modshop:shop", Args.empty()));
        assertTrue(replaced.getMessage().contains("cannot be replaced"), replaced.getMessage());
    }

    @Test
    void thePackScreenOpenedByNameAlsoGetsTheContract() {
        register();
        pack("""
                <VBox><Label id="balance" text="{Param Balance}"/></VBox>""");
        try (var loaded = UiPacks.load("modshop:shop")) {
            assertEquals("100", ((Label) find(loaded.root(), "balance")).text(), "the default of the mod");
        }
    }

    @Test
    void openingAScreenWithoutAContractExplainsWhy() {
        IllegalArgumentException missing = assertThrows(IllegalArgumentException.class,
                () -> UiMods.load("nomod:shop", Args.empty()));
        assertTrue(missing.getMessage().contains("UiMods.register"), missing.getMessage());
    }
}

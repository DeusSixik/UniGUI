package dev.sixik.unigui.demo.mod;

import dev.sixik.unigui.xaml.component.Args;
import dev.sixik.unigui.xaml.component.ComponentInstance;
import dev.sixik.unigui.xaml.component.Contract;
import dev.sixik.unigui.xaml.component.UiContract;
import dev.sixik.unigui.xaml.pack.UiMods;
import dev.sixik.unigui.xaml.pack.UiScreenHandle;

import java.util.List;
import java.util.Map;

/**
 * Пример мода с экраном, который игрок может переделать в редакторе. Мод делает три вещи:
 *
 * <ol>
 *     <li>объявляет контракт экрана {@code demo_shop:shop} в Java ({@link #CONTRACT}): данные товаров, баланс, функцию
 *     покупки и функцию текста цены, которую экран может заменить своим графом;</li>
 *     <li>кладёт UI по умолчанию папкой {@code uipacks/demo_shop/} рядом с {@code assets/};</li>
 *     <li>открывает экран с данными ({@link #open()}).</li>
 * </ol>
 *
 * <p>Игрок делает свою версию командой {@code /unigui editor} → «Customize UI of demo_shop» → Export: пак с
 * изменёнными файлами ложится поверх пака мода. Члены контракта в редакторе закреплены: их нельзя удалить или
 * переименовать, а покупка всегда идёт через Java.</p>
 */
public final class DemoShopMod {
    /** Идентификатор экрана: пространство имён пака и имя файла в {@code screens/}. */
    public static final String SCREEN = "demo_shop:shop";

    /** Товар; запись мода сама превращается в структуру {@code DemoShopProduct}. */
    public record Product(String id, String title, int price) {
    }

    /** Товары примера. Настоящий мод берёт их с сервера. */
    public static final List<Product> PRODUCTS = List.of(
            new Product("iron_sword", "Iron Sword", 60),
            new Product("shield", "Shield", 45),
            new Product("bread", "Bread", 5));

    private static final int START_BALANCE = 100;
    private static int balance = START_BALANCE;
    private static AutoCloseable registration;

    /** Контракт экрана магазина: что мод даёт разметке и что разметка может вызвать. */
    public static final UiContract CONTRACT = UiContract.screen(SCREEN)
            .protectFromDeletion()
            .group("Shop")
            .description("Browse products and purchase them with player coins.")
            .struct("DemoShopProduct", s -> s.field("id", "string").field("title", "string").field("price", "int"))
            .param("Title", "string", "Shop", "Caption of the window")
            .param("Products", "list:struct:DemoShopProduct", "Goods for sale")
            .param("Balance", "int", "0", "Coins of the player")
            .var("Message", "string", "", "Answer of the last purchase")
            .event("BalanceChanged", Contract.Direction.IN)
            .function("Buy", f -> f.input("id", "string").output("ok", "bool").output("message", "string")
                    .description("Sends the purchase to the mod; the balance is changed by the mod")
                    .body(DemoShopMod::buy))
            .function("PriceText", f -> f.input("price", "int").output("text", "string").pure().overridable()
                    .description("How a price is written; a screen may draw it its own way")
                    .body((screen, args) -> args.get("price") + " coins"))
            .sample("Products", PRODUCTS)
            .sample("Balance", 50)
            .build();

    private DemoShopMod() {
    }

    /** Регистрирует контракт; повторный вызов ничего не делает. Мод вызывает это при запуске клиента. */
    public static synchronized void register() {
        if (registration == null) registration = UiMods.register(CONTRACT);
    }

    /** @return экран магазина, открытый поверх игры */
    public static UiScreenHandle open() {
        register();
        return UiMods.open(SCREEN, Args.of("Products", PRODUCTS, "Balance", balance()));
    }

    /** @return монеты игрока в примере */
    public static synchronized int balance() {
        return balance;
    }

    /** Возвращает монеты примера к начальному числу; нужен тестам. */
    public static synchronized void resetBalance() {
        balance = START_BALANCE;
    }

    /**
     * Покупка. Настоящий мод здесь отправляет пакет на сервер; пример меняет баланс сам и сообщает экрану новый.
     */
    private static Object buy(ComponentInstance screen, Args args) {
        String id = String.valueOf(args.get("id"));
        Product product = PRODUCTS.stream().filter(each -> each.id().equals(id)).findFirst().orElse(null);
        if (product == null) return Map.of("ok", false, "message", "Unknown product " + id);
        synchronized (DemoShopMod.class) {
            if (balance < product.price()) return Map.of("ok", false, "message", "Not enough coins for " + product.title());
            balance -= product.price();
        }
        screen.set("Balance", balance());
        return Map.of("ok", true, "message", "Bought " + product.title());
    }
}

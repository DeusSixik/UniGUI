package dev.sixik.unigui.xaml.pack;

import dev.sixik.unigui.api.docs.WikiExample;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiSection;
import dev.sixik.unigui.api.screen.UniScreen;
import dev.sixik.unigui.xaml.component.Args;
import dev.sixik.unigui.xaml.component.ParamType;
import dev.sixik.unigui.xaml.component.UiContract;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.load.LoadedScreen;
import dev.sixik.unigui.xaml.struct.StructType;
import dev.sixik.unigui.xaml.struct.Structs;

import java.util.*;

/**
 * Экраны модов: контракты, которые объявляет Java, и открытие экранов с данными.
 *
 * <pre>{@code
 * // при запуске клиента
 * UiMods.register(UiContract.screen("sdm_shop:shop")
 *         .struct("Product", s -> s.field("id", "string").field("title", "string").field("price", "int"))
 *         .param("Products", "list:struct:Product", "Goods for sale")
 *         .param("Balance", "int", "Coins of the player")
 *         .function("Buy", f -> f.input("product", "struct:Product"))
 *         .build());
 *
 * // открыть магазин
 * UiScreenHandle shop = UiMods.open("sdm_shop:shop", Args.of("Products", products, "Balance", 100));
 * shop.implement("Buy", (screen, args) -> { sendBuyPacket(args.get("product")); return null; });
 * }</pre>
 *
 * <p>Разметку экрана даёт пак мода ({@link ModPacks}); пак игрока с тем же пространством имён может её заменить.
 * Контракт при этом остаётся за модом: {@link UiPacks#load} подмешивает его в любой экран с зарегистрированным
 * идентификатором, поэтому замена не может потерять данные или действия, которых ждёт Java.</p>
 */
@WikiPage(
        title = "UiMods",
        slug = "ui-mods",
        category = "<key:ui.mods.category>",
        summary = "<key:ui.mods.summary>",
        order = 10)
@WikiSection(title = "<key:ui.mods.section.overview.title>", markdown = "<key:ui.mods.section.overview.body>", order = 10)
@WikiSection(title = "<key:ui.mods.section.contract.title>", markdown = "<key:ui.mods.section.contract.body>", order = 20)
@WikiSection(title = "<key:ui.mods.section.pack.title>", markdown = "<key:ui.mods.section.pack.body>", order = 30)
@WikiSection(title = "<key:ui.mods.section.open.title>", markdown = "<key:ui.mods.section.open.body>", order = 40)
@WikiSection(title = "<key:ui.mods.section.players.title>", markdown = "<key:ui.mods.section.players.body>", order = 50)
@WikiExample(title = "<key:ui.mods.example.contract.title>", code = "<key:ui.mods.example.contract.code>", order = 10)
@WikiExample(title = "<key:ui.mods.example.open.title>", code = "<key:ui.mods.example.open.code>", order = 20)
@WikiExample(title = "<key:ui.mods.example.demo.title>", code = "<key:ui.mods.example.demo.code>", order = 30)
public final class UiMods {
    private static final Map<String, Registered> CONTRACTS = new LinkedHashMap<>();

    private UiMods() {
    }

    /**
     * Регистрирует контракт и его структуры; контракт с тем же идентификатором заменяется.
     *
     * @param contract контракт
     * @return {@link AutoCloseable}, снимающий регистрацию вместе со структурами
     * @throws IllegalArgumentException если тип поля структуры неизвестен
     */
    public static AutoCloseable register(UiContract contract) {
        List<AutoCloseable> structs = new ArrayList<>();
        try {
            for (UiContract.StructSpec spec : contract.structs()) {
                List<StructType.Field> fields = new ArrayList<>();
                for (UiContract.Pin field : spec.fields()) {
                    fields.add(new StructType.Field(field.name(), ParamType.parse(field.type())));
                }
                structs.add(Structs.register(StructType.define(spec.name(), fields)));
            }
        } catch (RuntimeException failure) {
            closeAll(structs);
            throw new IllegalArgumentException("Contract " + contract.id() + ": " + failure.getMessage(), failure);
        }
        Registered registered = new Registered(contract, structs);
        Registered previous;
        synchronized (UiMods.class) {
            previous = CONTRACTS.put(contract.id(), registered);
        }
        if (previous != null) closeAll(previous.structs);
        return () -> {
            boolean removed;
            synchronized (UiMods.class) {
                removed = CONTRACTS.remove(contract.id(), registered);
            }
            if (removed) closeAll(structs);
        };
    }

    /**
     * @param id идентификатор экрана {@code пространство:имя}
     * @return контракт или пусто
     */
    public static synchronized Optional<UiContract> contract(String id) {
        Registered registered = CONTRACTS.get(id);
        return registered == null ? Optional.empty() : Optional.of(registered.contract);
    }

    /**
     * @return зарегистрированные контракты по порядку регистрации
     */
    public static synchronized List<UiContract> contracts() {
        List<UiContract> all = new ArrayList<>();
        for (Registered registered : CONTRACTS.values()) all.add(registered.contract);
        return all;
    }

    /**
     * Загружает экран мода без окна: для встраивания в свой интерфейс и для тестов.
     *
     * @param id   идентификатор экрана
     * @param args значения параметров и переменных до события {@code Construct}
     * @return экран; закройте его, когда он больше не нужен
     */
    public static UiScreenHandle load(String id, Args args) {
        LoadedScreen<?> loaded = UiPacks.load(id, options(id, args));
        return new UiScreenHandle(id, loaded.root(), null, loaded::close);
    }

    /**
     * Загружает экран мода и готовит окно.
     *
     * @param id   идентификатор экрана
     * @param args значения параметров и переменных до события {@code Construct}
     * @return экран; окно открывает {@link UiScreenHandle#openGui()}
     */
    public static UiScreenHandle screen(String id, Args args) {
        UniScreen screen = UiPacks.screen(id, options(id, args));
        return new UiScreenHandle(id, screen.root(), screen, screen::closeGui);
    }

    /**
     * Загружает экран мода и сразу открывает его.
     *
     * @param id   идентификатор экрана
     * @param args значения параметров и переменных до события {@code Construct}
     * @return открытый экран
     */
    public static UiScreenHandle open(String id, Args args) {
        return screen(id, args).openGui();
    }

    private static LoadOptions options(String id, Args args) {
        UiContract contract = contract(id).orElseThrow(() -> new IllegalArgumentException("No mod contract for screen '"
                + id + "'. Registered: " + contracts().stream().map(UiContract::id).toList()
                + ". Register it with UiMods.register, or open the screen with UiPacks.open."));
        return LoadOptions.DEFAULT.contract(contract).arguments(args == null ? Args.empty() : args);
    }

    private static void closeAll(List<AutoCloseable> closeables) {
        for (AutoCloseable closeable : closeables) {
            try {
                closeable.close();
            } catch (Exception ignored) {
                // снятие регистрации структуры не бросает
            }
        }
    }

    private record Registered(UiContract contract, List<AutoCloseable> structs) {
    }
}

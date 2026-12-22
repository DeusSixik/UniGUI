package dev.sixik.unigui.xaml.pack;

import dev.sixik.unigui.api.backend.UniGuiRuntime;
import dev.sixik.unigui.api.core.UIScaleProvider;
import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.api.render.TextureOptions;
import dev.sixik.unigui.api.screen.UniScreen;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.xaml.edit.GameAssets;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.load.LoadedScreen;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.load.XamlTextureResolver;

import java.util.*;

/**
 * Установленные паки по пространствам имён и открытие окон из них.
 *
 * <pre>{@code
 * // мод: пак, упакованный в jar, один раз при запуске клиента
 * UiPacks.library().bundled(MyMod.class.getClassLoader(), "assets/mymod/packs/shop.zip");
 * UiPacks.reload();
 *
 * // где угодно: открыть экран main пака shop
 * UiPacks.open("shop:main");
 * }</pre>
 *
 * <p>Бэкенд игры при запуске подключает папку {@code config/unigui} ({@link #useDefaultLibrary()}): паки из
 * {@code config/unigui/packs/}, куда экспортирует редактор, ставятся сами. Перед загрузкой экрана папка проверяется (не
 * чаще раза в секунду, читаются только размеры и время файлов), поэтому новый экспорт виден без перезапуска игры.</p>
 *
 * <p>Пак попадает сюда сам, когда его ставят ({@link AssetPack#install()}, {@link PackLibrary#install()},
 * {@link PackLibrary.Live}, живая установка проекта в редакторе), и уходит, когда установку закрывают. Если пак с тем же
 * пространством имён поставлен дважды, виден последний; после его снятия снова виден прежний.</p>
 *
 * <p>Идентификатор экрана — {@code пространство:имя}, имя — путь в папке {@code screens/} без расширения:
 * {@code shop:menus/main} — файл {@code screens/menus/main.xaml} (или {@code .baml}) пака {@code shop}.</p>
 *
 * <p>Текстуры экрана: имя без пространства берётся из его пака, {@code другой:путь} — из пака {@code другой}, а если
 * такого пака нет, из игры.</p>
 */
public final class UiPacks {
    private static final Map<String, Deque<PackInstallation>> INSTALLED = new LinkedHashMap<>();
    private static final Map<String, Loaded> TEXTURES = new HashMap<>();
    private static final List<Runnable> LISTENERS = new ArrayList<>();
    private static final List<PackInstallation> MOD_PACKS = new ArrayList<>();
    private static final long POLL_NANOS = 1_000_000_000L;
    /**
     * Пак-вид по слоям каждого пространства имён; сбрасывается при установке и снятии.
     */
    private static final Map<String, AssetPack> LAYERED = new HashMap<>();
    private static volatile AssetPack.TextureDecoder decoder;
    /**
     * Папка с паками, которую ставит бэкенд, и её живая установка.
     */
    private static PackLibrary library;
    private static PackLibrary.Live live;
    private static List<ModPacks.Found> modPacks = List.of();
    private static long lastPoll;

    private UiPacks() {
    }

    /**
     * Ставит пак; то же, что {@link AssetPack#install()}.
     *
     * @param pack пак
     * @return установка; её {@code close()} снимает пак
     */
    public static PackInstallation install(AssetPack pack) {
        return pack.install();
    }

    static void added(PackInstallation installation) {
        synchronized (INSTALLED) {
            INSTALLED.computeIfAbsent(installation.pack().namespace(), ignored -> new ArrayDeque<>()).push(installation);
            forget(installation.pack().namespace());
        }
        changed();
    }

    /**
     * Снимает установку. Виджеты и структуры, которые она сняла, снова ставят оставшиеся слои того же пространства имён
     * (снизу вверх): снятый пак игрока возвращает виджеты мода, а не оставляет пустое место.
     */
    static void removed(PackInstallation installation, List<String> components, List<String> structs) {
        List<PackInstallation> remaining;
        synchronized (INSTALLED) {
            String namespace = installation.pack().namespace();
            Deque<PackInstallation> stack = INSTALLED.get(namespace);
            if (stack == null || !stack.remove(installation)) return;
            if (stack.isEmpty()) INSTALLED.remove(namespace);
            forget(namespace);
            remaining = stack.isEmpty() ? List.of() : new ArrayList<>(stack);
        }
        java.util.Collections.reverse(remaining);
        for (PackInstallation lower : remaining) lower.reinstate(components, structs);
        changed();
    }

    private static void forget(String namespace) {
        TEXTURES.keySet().removeIf(key -> key.startsWith(namespace + ":"));
        LAYERED.remove(namespace);
    }

    /**
     * Подписывает на установку и снятие паков. Вызов идёт в потоке, который ставил пак.
     *
     * @param listener слушатель
     * @return отписка
     */
    public static Runnable onChanged(Runnable listener) {
        synchronized (LISTENERS) {
            LISTENERS.add(listener);
        }
        return () -> {
            synchronized (LISTENERS) {
                LISTENERS.remove(listener);
            }
        };
    }

    private static void changed() {
        List<Runnable> copy;
        synchronized (LISTENERS) {
            copy = List.copyOf(LISTENERS);
        }
        for (Runnable listener : copy) listener.run();
    }

    /**
     * Ставит паки из папок {@code uipacks/} модов (рядом с {@code assets/}; см. {@link ModPacks}). Бэкенд вызывает при
     * запуске, передавая корни всех модов; кроме них просматривается classpath. Паки из {@code config/unigui/packs}
     * ставятся поверх: пак с тем же пространством имён в папке настроек заменяет пак мода, как ресурспак.
     *
     * @param roots корни модов (jar или папки); можно пустой список
     * @return найденные паки
     */
    public static synchronized List<ModPacks.Found> useModPacks(java.util.Collection<java.nio.file.Path> roots) {
        for (PackInstallation installation : MOD_PACKS) installation.close();
        MOD_PACKS.clear();
        List<java.nio.file.Path> all = new ArrayList<>(roots);
        try {
            all.addAll(ModPacks.classpathRoots(Thread.currentThread().getContextClassLoader(),
                    UiPacks.class.getClassLoader()));
        } catch (RuntimeException | LinkageError ignored) {
            // загрузчик модов не отдаёт ресурсы через classpath: хватит корней от бэкенда
        }
        List<String> problems = new ArrayList<>();
        List<ModPacks.Found> found = new ArrayList<>();
        // Один и тот же пак может найтись дважды (jar мода и он же вложенным в другой jar): ставится один раз.
        java.util.Set<String> seenPacks = new java.util.HashSet<>();
        for (ModPacks.Found pack : ModPacks.scan(all, problems)) {
            int content = 0;
            for (Map.Entry<String, byte[]> file : pack.pack().files().entrySet()) {
                content = 31 * content + file.getKey().hashCode() * 17 + java.util.Arrays.hashCode(file.getValue());
            }
            String identity = pack.pack().namespace() + "@" + pack.pack().manifest().version() + "#" + content;
            if (seenPacks.add(identity)) found.add(pack);
        }
        for (ModPacks.Found pack : found) {
            try {
                PackInstallation installation = pack.pack().install();
                MOD_PACKS.add(installation);
                for (String problem : installation.problems()) problems.add(pack.source() + ": " + problem);
            } catch (RuntimeException failure) {
                problems.add(pack.source() + ": " + failure.getMessage());
            }
        }
        modPacks = List.copyOf(found);
        var logger = UniGuiRuntime.logger(UiPacks.class);
        for (String problem : problems) logger.warn("UI pack: {}", problem);
        if (!found.isEmpty()) {
            logger.info("UI packs from mods: {}", found.stream()
                    .map(pack -> pack.pack().namespace() + " (" + pack.source() + ")").toList());
        }
        if (library != null) useLibrary(library); // паки папки настроек остаются поверх
        return modPacks;
    }

    /**
     * @return паки из модов, поставленные последним {@link #useModPacks}
     */
    public static synchronized List<ModPacks.Found> modPacks() {
        return modPacks;
    }

    /**
     * Подключает папку настроек {@code config/unigui} рабочего каталога игры. Вызывает бэкенд при запуске.
     *
     * @return библиотека
     */
    public static PackLibrary useDefaultLibrary() {
        return useLibrary(PackLibrary.open(java.nio.file.Path.of("config", "unigui")));
    }

    /**
     * Подключает папку с паками: все паки из неё ставятся сейчас и переставятся, когда файлы изменятся. Прежняя папка
     * снимается вместе со своими паками.
     *
     * @param next библиотека или {@code null}, чтобы отключить
     * @return та же библиотека
     */
    public static synchronized PackLibrary useLibrary(PackLibrary next) {
        if (live != null) live.close();
        live = null;
        library = next;
        if (next != null) {
            live = new PackLibrary.Live(next);
            report(live.installed());
        }
        lastPoll = System.nanoTime();
        return next;
    }

    /**
     * @return подключённая библиотека; без неё — пусто
     */
    public static synchronized Optional<PackLibrary> library() {
        return Optional.ofNullable(library);
    }

    /**
     * Переставляет паки библиотеки сразу: после {@link PackLibrary#bundled} или когда паки положили в папку.
     *
     * @return {@code true}, если библиотека подключена
     */
    public static synchronized boolean reload() {
        if (library == null) return false;
        useLibrary(library);
        return true;
    }

    /**
     * Проверяет папку паков и переставляет их, если файлы изменились; не чаще раза в секунду.
     *
     * @return {@code true}, если паки переставлены
     */
    public static synchronized boolean refresh() {
        if (live == null) return false;
        long now = System.nanoTime();
        if (now - lastPoll < POLL_NANOS) return false;
        lastPoll = now;
        boolean changed = live.poll();
        if (changed) report(live.installed());
        return changed;
    }

    private static void report(PackLibrary.Installed installed) {
        if (installed == null || installed.clean()) return;
        var logger = UniGuiRuntime.logger(UiPacks.class);
        for (String problem : installed.problems()) logger.warn("UI pack: {}", problem);
    }

    /**
     * Повторяет регистрацию отложенных компонентов во всех установленных паках, начиная с верхних
     * слоёв каждого пространства имён. При загрузке экрана вызывается автоматически.
     *
     * @return число компонентов, зарегистрированных при этом вызове
     */
    public static int retryPending() {
        int added = 0;
        for (PackInstallation installation : pendingInstallations()) added += installation.retryPending();
        if (added > 0) changed();
        return added;
    }

    /**
     * Ищет причину, по которой компонент пака пока не зарегистрирован.
     *
     * @param name идентификатор регистрации или имя тега из {@code x:Name}
     * @return путь файла и последняя ошибка чтения или регистрации, если она известна
     */
    public static Optional<String> componentProblem(String name) {
        synchronized (INSTALLED) {
            for (Deque<PackInstallation> layers : INSTALLED.values()) {
                for (PackInstallation layer : layers) {
                    Optional<String> problem = layer.componentProblem(name);
                    if (problem.isPresent()) return problem;
                }
            }
        }
        return Optional.empty();
    }

    private static List<PackInstallation> pendingInstallations() {
        // Вызовы реестров и обработчиков выполняются за пределами блокировки списка паков.
        synchronized (INSTALLED) {
            List<PackInstallation> pending = new ArrayList<>();
            for (Deque<PackInstallation> layers : INSTALLED.values()) {
                for (PackInstallation layer : layers) if (layer.hasPending()) pending.add(layer);
            }
            return pending;
        }
    }

    /**
     * @return пространства имён установленных паков в порядке установки
     */
    public static List<String> namespaces() {
        synchronized (INSTALLED) {
            return List.copyOf(INSTALLED.keySet());
        }
    }

    /**
     * Видимый пак пространства имён. Если паков с ним несколько (пак мода и поверх пак игрока), это их сложение по
     * файлам: каждый файл берётся из верхнего пака, где он есть. Пак игрока может содержать только изменённые экраны.
     *
     * @param namespace пространство имён
     * @return видимый пак с этим пространством или пусто
     */
    public static Optional<AssetPack> pack(String namespace) {
        synchronized (INSTALLED) {
            Deque<PackInstallation> stack = INSTALLED.get(namespace);
            if (stack == null || stack.isEmpty()) return Optional.empty();
            return Optional.of(LAYERED.computeIfAbsent(namespace, key -> {
                List<AssetPack> layers = new ArrayList<>();
                for (PackInstallation installation : stack) layers.add(0, installation.pack());
                return AssetPack.layered(layers);
            }));
        }
    }

    /**
     * Слои пространства имён снизу вверх: обычно пак мода, затем пак игрока.
     *
     * @param namespace пространство имён
     * @return установленные паки этого пространства
     */
    public static List<AssetPack> layers(String namespace) {
        synchronized (INSTALLED) {
            Deque<PackInstallation> stack = INSTALLED.get(namespace);
            List<AssetPack> layers = new ArrayList<>();
            if (stack != null) for (PackInstallation installation : stack) layers.add(0, installation.pack());
            return layers;
        }
    }

    /**
     * @return идентификаторы всех экранов всех паков: {@code shop:main}, {@code shop:menus/settings}
     */
    public static List<String> screens() {
        List<String> found = new ArrayList<>();
        for (String namespace : namespaces()) {
            pack(namespace).ifPresent(pack -> {
                for (String name : pack.screens()) found.add(namespace + ":" + name);
            });
        }
        return found;
    }

    /**
     * @param id идентификатор экрана {@code пространство:имя}
     * @return {@code true}, если такой экран есть
     */
    public static boolean hasScreen(String id) {
        int colon = id == null ? -1 : id.indexOf(':');
        return colon > 0 && pack(id.substring(0, colon)).map(pack -> pack.hasScreen(id)).orElse(false);
    }

    /**
     * Загружает экран пака.
     *
     * @param id идентификатор {@code пространство:имя}
     * @return экран; закройте его, когда он больше не нужен
     * @throws XamlLoadException если пака или экрана нет, или документ неверен
     */
    public static LoadedScreen<Widget> load(String id) {
        return load(id, LoadOptions.DEFAULT);
    }

    /**
     * Загружает экран пака со своими настройками: привязки данных, команды, резолвер текстур игры.
     *
     * @param id      идентификатор {@code пространство:имя}
     * @param options настройки
     * @return экран; закройте его, когда он больше не нужен
     * @throws XamlLoadException если пака или экрана нет, или документ неверен
     */
    public static LoadedScreen<Widget> load(String id, LoadOptions options) {
        return load(id, options, null);
    }

    private static LoadedScreen<Widget> load(String id, LoadOptions options, DefaultUIContext context) {
        int colon = id == null ? -1 : id.indexOf(':');
        if (colon <= 0 || colon == id.length() - 1) {
            throw new XamlLoadException("Screen id '" + id + "' must be namespace:name, for example shop:main. Screens: "
                    + screens() + ".");
        }
        String namespace = id.substring(0, colon);
        refresh();
        retryPending();
        AssetPack pack = pack(namespace).orElseThrow(() -> new XamlLoadException("No pack with the namespace '"
                + namespace + "' is installed. Packs: " + namespaces() + "."));
        LoadOptions effective = options == null ? LoadOptions.DEFAULT : options;
        // Экран мода всегда получает контракт мода: замена разметки паком игрока не теряет того, что ждёт Java.
        if (effective.contract() == null) effective = effective.contract(UiMods.contract(id).orElse(null));
        var style = pack.screenStyle(id).orElse(null);
        if (context != null && style != null) context.theme(style);
        return pack.screen(id, effective.textureResolver(textures(effective.textureResolver())), textureDecoder(), style);
    }

    /**
     * Загружает экран пака и готовит окно: масштаб из документа, закрытие окна закрывает и привязки.
     *
     * @param id идентификатор {@code пространство:имя}
     * @return окно; откройте его {@link UniScreen#openGui()}
     */
    public static UniScreen screen(String id) {
        return screen(id, LoadOptions.DEFAULT);
    }

    /**
     * Загружает экран пака со своими настройками и готовит окно.
     *
     * @param id      идентификатор {@code пространство:имя}
     * @param options настройки
     * @return окно; откройте его {@link UniScreen#openGui()}
     */
    public static UniScreen screen(String id, LoadOptions options) {
        DefaultUIContext context = new DefaultUIContext(UniGuiRuntime.clipboard());
        LoadedScreen<Widget> loaded = load(id, options, context);
        if (loaded.scaleProvider() != UIScaleProvider.IDENTITY) context.scaleProvider(loaded.scaleProvider());
        return new UniScreen(id, loaded.root(), context)
                .scaleWithGameGui(loaded.scaleWithMinecraftGui())
                .onClose(loaded::close);
    }

    /**
     * Загружает экран пака и сразу открывает его.
     *
     * @param id идентификатор {@code пространство:имя}
     * @return открытое окно
     */
    public static UniScreen open(String id) {
        return screen(id).openGui();
    }

    /**
     * Загружает экран пака со своими настройками и сразу открывает его.
     *
     * @param id      идентификатор {@code пространство:имя}
     * @param options настройки
     * @return открытое окно
     */
    public static UniScreen open(String id, LoadOptions options) {
        return screen(id, options).openGui();
    }

    /**
     * Резолвер текстур с пространствами имён: {@code shop:icons/sword.png} — файл {@code textures/icons/sword.png}
     * пака {@code shop}. Остальное уходит в {@code fallback}.
     *
     * @param fallback резолвер для текстур игры
     * @return резолвер
     */
    public static XamlTextureResolver textures(XamlTextureResolver fallback) {
        XamlTextureResolver next = fallback == null ? XamlTextureResolver.DEFAULT : fallback;
        return (id, width, height, options) -> {
            int colon = id.indexOf(':');
            if (colon > 0) {
                Optional<AssetPack> pack = pack(id.substring(0, colon));
                if (pack.isPresent() && pack.get().has("textures/" + id.substring(colon + 1))) {
                    return pack.get().textureResolver(textureDecoder(), next).resolve(id, width, height, options);
                }
            }
            return next.resolve(id, width, height, options);
        };
    }

    /**
     * Задаёт, как байты текстур паков становятся текстурами; обычно не нужен: по умолчанию текстуру грузит игра
     * через {@link GameAssets}, а без игры получается handle без нативной текстуры.
     *
     * @param value декодер или {@code null}, чтобы вернуть обычный
     */
    public static void textureDecoder(AssetPack.TextureDecoder value) {
        decoder = value;
        synchronized (INSTALLED) {
            TEXTURES.clear();
        }
    }

    /**
     * @return декодер текстур паков
     */
    public static AssetPack.TextureDecoder textureDecoder() {
        AssetPack.TextureDecoder custom = decoder;
        return custom != null ? custom : UiPacks::decodeWithGame;
    }

    /**
     * Текстура грузится в игру один раз на имя и параметры, пока пак стоит.
     */
    private static TextureHandle decodeWithGame(String id, byte[] data, int width, int height, TextureOptions options) {
        String key = id + "#" + Integer.toHexString(options == null ? 0 : options.hashCode());
        synchronized (INSTALLED) {
            Loaded known = TEXTURES.get(key);
            if (known != null && known.source() == data) return known.texture();
        }
        String name = "unigui:pack/" + id.replace(':', '/').toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_")
                + "/" + Integer.toHexString(options == null ? 0 : options.hashCode());
        TextureHandle texture = GameAssets.current().load(name, data, options == null ? TextureOptions.defaults() : options);
        if (texture == null) return AssetPack.TextureDecoder.simple().decode(id, data, width, height, options);
        synchronized (INSTALLED) {
            TEXTURES.put(key, new Loaded(data, texture));
        }
        return texture;
    }

    private record Loaded(byte[] source, TextureHandle texture) {
    }
}

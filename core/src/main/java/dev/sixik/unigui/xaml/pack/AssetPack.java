package dev.sixik.unigui.xaml.pack;

import dev.sixik.unigui.api.render.SimpleTextureHandle;
import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.api.render.TextureOptions;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.format.Baml;
import dev.sixik.unigui.api.style.StylePack;
import dev.sixik.unigui.xaml.load.ResourceScope;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.load.LoadedScreen;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.load.XamlTextureResolver;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Пак ресурсов: один архив, в котором лежит интерфейс как данные вместе со всем, что ему нужно, — экраны,
 * компоненты, структуры, текстуры, шрифты, шейдеры.
 *
 * <p>Соглашение о раскладке (всё необязательно, кроме паспорта):</p>
 * <ul>
 *   <li>{@code pack.xaml} — паспорт ({@link PackManifest});</li>
 *   <li>{@code structs/**.xaml} — структуры ({@code <Struct>});</li>
 *   <li>{@code components/**.xaml} — компоненты; регистрируются под идентификатором
 *   {@code <пространство>/<путь без расширения>}, например {@code shop/cards/item};</li>
 *   <li>{@code screens/**.xaml} — экраны для {@link #screen(String, LoadOptions, TextureDecoder)}: файл
 *   {@code screens/menus/main.xaml} — экран {@code menus/main}, снаружи пака {@code shop:menus/main};</li>
 *   <li>{@code textures/**}, {@code fonts/**}, {@code shaders/**} и любые другие файлы — ресурсы.</li>
 * </ul>
 *
 * <p>Документ может лежать и текстом ({@code .xaml}), и в двоичном виде ({@code .baml}, см.
 * {@link Baml}): {@link #toBinary()} собирает пак, где все документы двоичные.</p>
 *
 * <p>Ссылки на ресурсы: имя без пространства ({@code icons/sword.png}) — файл этого пака; с пространством
 * ({@code shop:icons/sword.png}) — файл пака с этим пространством имён, а если такого пака нет, ресурс игры.</p>
 *
 * <p>Пак читается целиком в память под жёсткими пределами (число и размер файлов, защита от путей с {@code ..}),
 * поэтому архив из чужих рук безопасно открывать. Содержимое пака — только данные: код Java он не несёт, а граф
 * компонента может вызвать лишь функции, которые зарегистрировал сам мод.</p>
 */
public final class AssetPack {
    /**
     * Предел числа файлов в архиве.
     */
    public static final int MAX_ENTRIES = 10_000;
    /**
     * Предел размера одного файла после распаковки, байт.
     */
    public static final long MAX_ENTRY_BYTES = 32L * 1024 * 1024;
    /**
     * Предел суммарного размера после распаковки, байт.
     */
    public static final long MAX_TOTAL_BYTES = 256L * 1024 * 1024;
    /**
     * Расширение текстового документа.
     */
    public static final String XAML = ".xaml";
    /**
     * Расширение двоичного документа.
     */
    public static final String BAML = ".baml";
    /**
     * Папка экранов.
     */
    public static final String SCREENS = "screens/";
    private final PackManifest manifest;
    private final Map<String, byte[]> files;
    private final PackFonts fonts;
    private final Set<String> folders;

    private AssetPack(PackManifest manifest, Map<String, byte[]> files, Set<String> folders) {
        this.manifest = manifest;
        this.files = Collections.unmodifiableMap(files);
        this.fonts = new PackFonts(this.files::get);
        this.folders = Collections.unmodifiableSet(folders);
    }

    /**
     * Пак из слоёв с одним пространством имён: файл берётся из верхнего слоя, где он есть, как у ресурспаков.
     * Документ одного слоя ({@code main.baml}) закрывает документ нижнего с другим расширением ({@code main.xaml}).
     *
     * @param layers паки снизу вверх; паспорт берётся у верхнего
     * @return пак-вид; у одного слоя — сам этот пак
     */
    static AssetPack layered(List<AssetPack> layers) {
        if (layers.isEmpty()) throw new IllegalArgumentException("no layers");
        if (layers.size() == 1) return layers.get(0);
        Map<String, byte[]> files = new java.util.TreeMap<>();
        Set<String> folders = new java.util.TreeSet<>();
        for (AssetPack layer : layers) {
            for (String path : layer.files.keySet()) {
                if (isDocument(path)) {
                    String stem = path.substring(0, path.lastIndexOf('.'));
                    files.remove(stem + XAML);
                    files.remove(stem + BAML);
                }
            }
            files.putAll(layer.files);
            folders.addAll(layer.folders);
        }
        return new AssetPack(layers.get(layers.size() - 1).manifest, files, folders);
    }

    /**
     * Открывает пак из файла.
     *
     * @param path путь к архиву
     * @return пак
     * @throws IOException       если файл не читается
     * @throws XamlLoadException если архив не пак (нет или неверен паспорт)
     */
    public static AssetPack open(Path path) throws IOException {
        return read(Files.readAllBytes(path));
    }

    /**
     * Открывает пак, лежащий распакованной папкой: в её корне {@code pack.xaml}, рядом {@code screens/},
     * {@code textures/} и так далее. Пределы те же, что у архива. Папка может быть и внутри jar (путь файловой системы
     * архива).
     *
     * @param folder папка пака
     * @return пак
     * @throws IOException       если файлы не читаются
     * @throws XamlLoadException если нет паспорта, файлов слишком много или они слишком большие
     */
    public static AssetPack openFolder(Path folder) throws IOException {
        Path manifestFile = folder.resolve(PackManifest.FILE);
        if (!Files.isRegularFile(manifestFile)) {
            throw new XamlLoadException("The folder " + folder + " has no " + PackManifest.FILE + ".");
        }
        PackManifest manifest = PackManifest.parse(new String(Files.readAllBytes(manifestFile), StandardCharsets.UTF_8));
        AssetPackWriter writer = new AssetPackWriter(manifest);
        long total = 0;
        int count = 0;
        try (java.util.stream.Stream<Path> walk = Files.walk(folder)) {
            for (Path path : (Iterable<Path>) walk::iterator) {
                if (path.equals(folder)) continue;
                String name = folder.relativize(path).toString().replace('\\', '/');
                if (++count > MAX_ENTRIES)
                    throw new XamlLoadException("The pack has more than " + MAX_ENTRIES + " files.");
                if (Files.isDirectory(path)) {
                    writer.addFolder(name);
                    continue;
                }
                if (name.equals(PackManifest.FILE)) continue;
                long size = Files.size(path);
                if (size > MAX_ENTRY_BYTES) {
                    throw new XamlLoadException("Pack entry '" + name + "' is larger than " + (MAX_ENTRY_BYTES >> 20) + " MB.");
                }
                total += size;
                if (total > MAX_TOTAL_BYTES) {
                    throw new XamlLoadException("The pack is larger than " + (MAX_TOTAL_BYTES >> 20) + " MB unpacked.");
                }
                writer.add(name, Files.readAllBytes(path));
            }
        }
        return read(writer.toBytes());
    }

    /**
     * Открывает пак из байтов архива.
     *
     * @param archive содержимое zip
     * @return пак
     */
    public static AssetPack read(byte[] archive) {
        return read(new ByteArrayInputStream(archive));
    }

    /**
     * Открывает пак из потока.
     *
     * @param stream поток zip; не закрывается
     * @return пак
     */
    public static AssetPack read(InputStream stream) {
        Map<String, byte[]> files = new TreeMap<>();
        Set<String> folders = new TreeSet<>();
        long total = 0;
        try {
            ZipInputStream zip = new ZipInputStream(stream, StandardCharsets.UTF_8);
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (files.size() + folders.size() >= MAX_ENTRIES) {
                    throw new XamlLoadException("The pack has more than " + MAX_ENTRIES + " files.");
                }
                String name = normalize(entry.getName());
                if (entry.isDirectory()) {
                    folders.add(name + "/");
                    continue;
                }
                byte[] data = readLimited(zip, name);
                total += data.length;
                if (total > MAX_TOTAL_BYTES) {
                    throw new XamlLoadException("The pack is larger than " + (MAX_TOTAL_BYTES >> 20) + " MB unpacked.");
                }
                if (files.put(name, data) != null) throw new XamlLoadException("The pack lists '" + name + "' twice.");
            }
        } catch (IOException failure) {
            throw new XamlLoadException("Cannot read the pack archive: " + failure.getMessage(), dev.sixik.unigui.xaml.SourceLocation.UNKNOWN, failure);
        }
        byte[] manifestBytes = files.get(PackManifest.FILE);
        if (manifestBytes == null)
            throw new XamlLoadException("The archive has no " + PackManifest.FILE + " in its root.");
        return new AssetPack(PackManifest.parse(new String(manifestBytes, StandardCharsets.UTF_8)), files, folders);
    }

    /**
     * Приводит имя записи к виду {@code a/b/c.ext} и отвергает пути, выходящие из архива.
     */
    static String normalize(String raw) {
        String name = raw.replace('\\', '/');
        if (name.startsWith("/") || name.matches("^[A-Za-z]:.*")) {
            throw new XamlLoadException("Pack entry '" + raw + "' has an absolute path.");
        }
        List<String> parts = new ArrayList<>();
        for (String part : name.split("/")) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..")) throw new XamlLoadException("Pack entry '" + raw + "' leaves the archive.");
            parts.add(part);
        }
        if (parts.isEmpty()) throw new XamlLoadException("Pack entry '" + raw + "' has an empty name.");
        return String.join("/", parts);
    }

    private static byte[] readLimited(ZipInputStream zip, String name) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[16 * 1024];
        long size = 0;
        for (int read = zip.read(buffer); read >= 0; read = zip.read(buffer)) {
            size += read;
            if (size > MAX_ENTRY_BYTES) {
                throw new XamlLoadException("Pack entry '" + name + "' is larger than " + (MAX_ENTRY_BYTES >> 20) + " MB.");
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    /**
     * @param path путь
     * @return {@code true}, если это документ: {@code .xaml} или {@code .baml}
     */
    public static boolean isDocument(String path) {
        return path.endsWith(XAML) || path.endsWith(BAML);
    }

    /**
     * @return паспорт
     */
    public PackManifest manifest() {
        return manifest;
    }

    /**
     * @return пространство имён пака
     */
    public String namespace() {
        return manifest.id();
    }

    /**
     * @return папки, записанные в архив отдельно (в том числе пустые), с завершающим {@code /}
     */
    public Set<String> folders() {
        return folders;
    }

    /**
     * @return пути всех файлов по алфавиту
     */
    public List<String> names() {
        return List.copyOf(files.keySet());
    }

    /**
     * @param folder папка с завершающим {@code /}, например {@code components/}
     * @return пути файлов в папке (включая вложенные) по алфавиту
     */
    public List<String> names(String folder) {
        List<String> found = new ArrayList<>();
        for (String name : files.keySet()) if (name.startsWith(folder)) found.add(name);
        return found;
    }

    /**
     * @param path путь файла
     * @return {@code true}, если файл есть
     */
    public boolean has(String path) {
        return files.containsKey(path);
    }

    /**
     * @param path путь файла
     * @return содержимое или пусто
     */
    public Optional<byte[]> bytes(String path) {
        byte[] data = files.get(path);
        return data == null ? Optional.empty() : Optional.of(data.clone());
    }

    /**
     * @param path путь файла
     * @return содержимое как текст UTF-8 или пусто
     */
    public Optional<String> text(String path) {
        byte[] data = files.get(path);
        return data == null ? Optional.empty() : Optional.of(new String(data, StandardCharsets.UTF_8));
    }

    /**
     * Текст документа: {@code .baml} превращается в XAML, {@code .xaml} отдаётся как есть.
     *
     * @param path путь файла
     * @return текст XAML или пусто, если файла нет
     */
    public Optional<String> documentText(String path) {
        byte[] data = files.get(path);
        return data == null ? Optional.empty() : Optional.of(Baml.textOf(data));
    }

    /**
     * @return имена экранов пака без папки {@code screens/} и расширения, по алфавиту
     */
    public List<String> screens() {
        List<String> found = new ArrayList<>();
        for (String path : names(SCREENS)) {
            if (!isDocument(path)) continue;
            String name = path.substring(SCREENS.length(), path.length() - XAML.length());
            if (!found.contains(name)) found.add(name);
        }
        return found;
    }

    /**
     * @param name имя экрана: {@code main}, {@code menus/main} или {@code shop:menus/main}
     * @return {@code true}, если такой экран есть в паке
     */
    public boolean hasScreen(String name) {
        return screenPath(name) != null;
    }

    /**
     * Путь файла экрана или {@code null}; имя с чужим пространством имён в этом паке не ищется.
     */
    private String screenPath(String name) {
        String local = localName(name);
        if (local == null) return null;
        for (String extension : List.of(XAML, BAML)) {
            String path = SCREENS + local + extension;
            if (files.containsKey(path)) return path;
        }
        return null;
    }

    /**
     * Имя внутри пака: {@code shop:main} у пака {@code shop} — это {@code main}.
     *
     * @return имя без пространства или {@code null}, если пространство чужое
     */
    private String localName(String name) {
        int colon = name.indexOf(':');
        if (colon < 0) return name;
        return name.substring(0, colon).equals(namespace()) ? name.substring(colon + 1) : null;
    }

    /**
     * Регистрирует структуры и компоненты пака. Ошибки отдельных файлов не прерывают установку: остальные файлы
     * ставятся, а проблемы перечисляются в {@link PackInstallation#problems()}.
     *
     * @return установка; её {@code close()} снимает всё установленное
     */
    public PackInstallation install() {
        return PackInstallation.install(this);
    }

    /**
     * Загружает экран пака. Текстуры берутся из пака, а чего в нём нет, ищется прежним резолвером.
     *
     * @param name    имя файла в {@code screens/} без расширения
     * @param options настройки загрузки
     * @param decoder превращает байты текстур в handle
     * @return экран
     * @throws XamlLoadException если экрана нет или он неверен
     */
    public LoadedScreen<Widget> screen(String name, LoadOptions options, TextureDecoder decoder) {
        return screen(name, options, decoder, screenStyle(name).orElse(null));
    }

    /** Путь явного оформления экрана внутри пака. Имя экрана указывается без пространства и расширения. */
    public static String screenStylePath(String localName) {
        return "styles/screens/" + localName + ".xml";
    }

    /** Загружает оформление только для выбранного экрана. Прочие файлы styles остаются библиотекой редактора. */
    public Optional<StylePack> screenStyle(String name) {
        String local = localName(name);
        if (local == null) return Optional.empty();
        String path = screenStylePath(local);
        return text(path).map(xml -> {
            try {
                return StylePack.from(xml);
            } catch (XamlLoadException invalid) {
                throw new XamlLoadException(path + ": " + invalid.getMessage());
            }
        });
    }

    LoadedScreen<Widget> screen(String name, LoadOptions options, TextureDecoder decoder, StylePack style) {
        String path = screenPath(name);
        if (path == null) {
            throw new XamlLoadException("The pack " + manifest.id() + " has no screen '" + name + "'. Screens: "
                    + screens() + ".");
        }
        LoadOptions effective = options == null ? LoadOptions.DEFAULT : options;
        if (style != null && effective.resources() == ResourceScope.EMPTY) effective = effective.resources(style.resources());
        var fallback = effective.fontResolver();
        return Xaml.loadScreen(files.get(path), effective
                .textureResolver(textureResolver(decoder, effective.textureResolver()))
                .fontResolver(id -> {
                    var face = fonts.find(namespace(), id);
                    return face == null && fallback != null ? fallback.apply(id) : face;
                }));
    }

    /**
     * Резолвер текстур, который сначала ищет файл в паке: идентификатор {@code icons/sword.png} (или
     * {@code <пространство>:icons/sword.png}) означает {@code textures/icons/sword.png}. Если файла нет, запрос уходит в
     * {@code fallback}. Декодер получает имя с пространством пака: {@code shop:icons/sword.png}.
     *
     * @param decoder  превращает байты в handle
     * @param fallback резолвер для текстур вне пака (например, игровой)
     * @return резолвер
     */
    public XamlTextureResolver textureResolver(TextureDecoder decoder, XamlTextureResolver fallback) {
        TextureDecoder effective = decoder == null ? TextureDecoder.simple() : decoder;
        XamlTextureResolver next = fallback == null ? XamlTextureResolver.DEFAULT : fallback;
        return (id, width, height, options) -> {
            String local = localName(id);
            byte[] data = local == null ? null : files.get("textures/" + local);
            return data == null ? next.resolve(id, width, height, options)
                    : effective.decode(namespace() + ":" + local, data, width, height, options);
        };
    }

    /**
     * @return файлы по путям; нужен записи пака обратно
     */
    Map<String, byte[]> files() {
        return files;
    }

    /**
     * Собирает этот пак заново, превратив все документы XAML (кроме паспорта) в BAML. Документ, который не
     * читается, остаётся текстом: пак не должен ломаться при сборке.
     *
     * @return архив
     */
    public byte[] toBinary() {
        AssetPackWriter writer = new AssetPackWriter(manifest);
        for (String folder : folders) writer.addFolder(folder);
        for (Map.Entry<String, byte[]> entry : files.entrySet()) {
            String path = entry.getKey();
            if (path.equals(PackManifest.FILE)) continue;
            byte[] data = entry.getValue();
            if (path.endsWith(XAML)) {
                try {
                    writer.add(path.substring(0, path.length() - XAML.length()) + BAML,
                            Baml.compile(new String(data, StandardCharsets.UTF_8)));
                    continue;
                } catch (RuntimeException unreadable) {
                    // Битый документ так и едет текстом: ошибку покажет установка.
                }
            }
            writer.add(path, data);
        }
        return writer.toBytes();
    }

    @Override
    public String toString() {
        return "AssetPack[" + manifest.id() + " " + manifest.version() + ", " + files.size() + " files]";
    }

    /**
     * @return копия содержимого, сгруппированная по папкам верхнего уровня (для отчётов и редактора)
     */
    public Map<String, Integer> summary() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String name : files.keySet()) {
            int slash = name.indexOf('/');
            counts.merge(slash < 0 ? "(root)" : name.substring(0, slash + 1), 1, Integer::sum);
        }
        return counts;
    }

    /**
     * Превращает байты текстуры из пака в рабочий handle; реализует бэкенд.
     */
    @FunctionalInterface
    public interface TextureDecoder {
        /**
         * @return декодер без бэкенда: handle без нативной текстуры (тесты, предпросмотр без игры)
         */
        static TextureDecoder simple() {
            return (id, data, width, height, options) -> new SimpleTextureHandle(id, width, height, null, options);
        }

        /**
         * @param id      путь текстуры в паке
         * @param data    содержимое файла
         * @param width   запрошенная ширина
         * @param height  запрошенная высота
         * @param options параметры выборки
         * @return handle
         */
        TextureHandle decode(String id, byte[] data, int width, int height, TextureOptions options);
    }
}

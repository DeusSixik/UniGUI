package dev.sixik.unigui.xaml.project;

import dev.sixik.unigui.xaml.*;
import dev.sixik.unigui.xaml.component.ComponentDefinition;
import dev.sixik.unigui.xaml.component.Library;
import dev.sixik.unigui.xaml.edit.DocumentSource;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.load.DocumentValidator;
import dev.sixik.unigui.xaml.pack.*;
import dev.sixik.unigui.xaml.schema.Schema;
import dev.sixik.unigui.xaml.schema.TypeInfo;
import dev.sixik.unigui.xaml.struct.StructType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Проект интерфейса: набор документов и ресурсов, из которого собирается пак. Это модель редактора без привязки к
 * экрану: список файлов по видам, создание, переименование и удаление, открытые сессии правок, проверка всего проекта
 * разом, живая установка в рантайм и обмен с диском и паками.
 *
 * <p>Раскладка та же, что у {@link AssetPack}: {@code screens/}, {@code components/}, {@code structs/},
 * {@code textures/}, паспорт {@code pack.xaml}. Проект, открытый из папки, и проект, открытый из пака, неотличимы, а
 * {@link #toPack()} собирает пак тем же детерминированным писателем.</p>
 *
 * <p>Сессии правок кэшируются: панели редактора, открывшие один документ, видят одни и те же правки и одну историю
 * отмены. Правки живут в сессии, пока их не сохранят ({@link #save(Path)}, {@link #toPack()} или
 * {@link #sync()}).</p>
 */
public final class Project {
    /**
     * Глубина истории структурных правок проекта.
     */
    public static final int HISTORY_LIMIT = 50;
    /**
     * Файл цветов папок в корне папки проекта: строки {@code папка/=#RRGGBB}.
     */
    public static final String FOLDER_COLORS = ".folder-colors";
    /**
     * Расширение графа шейдера.
     */
    public static final String SHADER_GRAPH = ".shadergraph";
    private static final Schema BUILT_INS = Schema.builtIns();
    private static final Pattern NAME = Pattern.compile("[A-Za-z][A-Za-z0-9_]*");
    private static final Pattern COLOR = Pattern.compile("#[0-9A-Fa-f]{6}");
    private static final Pattern FOLDER = Pattern.compile("[A-Za-z0-9_][A-Za-z0-9_.\\-]*");
    /**
     * Папки, созданные явно: пустая папка видна, пока её не удалят. Папки с файлами видны и без этого.
     */
    private final java.util.Set<String> folders = new java.util.TreeSet<>();
    /**
     * Папки, которые проект видел на диске: при сохранении пустые удалённые убираются.
     */
    private final java.util.Set<String> knownFolders = new java.util.TreeSet<>();
    /**
     * Цвета папок, которые автор выбрал для удобства: папка с завершающим {@code /} → {@code #RRGGBB}. Это настройка
     * редактора: она лежит в папке проекта файлом {@link #FOLDER_COLORS} и в пак не попадает.
     */
    private final Map<String, String> folderColors = new TreeMap<>();
    /**
     * Цвета, которые лежат на диске: незачем переписывать файл, если они не менялись.
     */
    private final Map<String, String> savedFolderColors = new TreeMap<>();
    private final Map<String, byte[]> files = new TreeMap<>();
    private final PackFonts fonts = new PackFonts(files::get);
    private final Map<String, EditorSession> sessions = new LinkedHashMap<>();
    private final List<Runnable> listeners = new ArrayList<>();
    private final java.util.ArrayDeque<Snapshot> undoStack = new java.util.ArrayDeque<>();
    private final java.util.ArrayDeque<Snapshot> redoStack = new java.util.ArrayDeque<>();
    private final Map<String, ComponentType> componentTypes = new TreeMap<>();
    private final Map<String, StructType> structs = new TreeMap<>();
    private final Map<String, Object> structContents = new LinkedHashMap<>();
    /**
     * Пути, которые проект когда-либо содержал: при сохранении удалённые и переименованные убираются с диска.
     */
    private final java.util.Set<String> knownPaths = new java.util.TreeSet<>();
    /**
     * Содержимое файлов на диске, каким его видел проект: по нему узнаются несохранённые правки.
     */
    private final Map<String, String> savedTexts = new TreeMap<>();
    // Байты в files заменяются целиком. В проверке доступности Save достаточно сравнить снимки.
    private final Map<String, byte[]> savedStyles = new TreeMap<>();
    /**
     * Пак мода под проектом; без явного задания ищется среди паков модов.
     */
    private AssetPack defaults;
    private boolean defaultsSet;
    private PackManifest manifest;
    private PackInstallation installation;
    private Schema schema;
    private boolean readingStructs;
    private long libraryVersion;
    private boolean structureDirty;
    private String lastSignature = "";

    private Project(PackManifest manifest) {
        this.manifest = manifest;
    }

    /**
     * Создаёт пустой проект.
     *
     * @param manifest паспорт
     * @return проект
     */
    public static Project create(PackManifest manifest) {
        Project project = new Project(manifest);
        project.structureDirty = true;
        return project;
    }

    /**
     * Открывает проект из пака.
     *
     * @param pack пак
     * @return проект с копией всех файлов
     */
    public static Project of(AssetPack pack) {
        Project project = new Project(pack.manifest());
        for (String name : pack.names()) {
            if (name.equals(PackManifest.FILE)) continue;
            if (name.endsWith(AssetPack.BAML)) {
                // Двоичный документ редактор правит текстом.
                String text = pack.documentText(name).orElseThrow();
                project.files.put(name.substring(0, name.length() - AssetPack.BAML.length()) + AssetPack.XAML,
                        text.getBytes(StandardCharsets.UTF_8));
                continue;
            }
            project.files.put(name, pack.bytes(name).orElseThrow());
            if (isStylePack(name)) project.rememberSaved(name);
        }
        project.folders.addAll(pack.folders());
        return project;
    }

    /**
     * Открывает проект из папки с раскладкой пака.
     *
     * @param folder папка, в корне которой лежит {@code pack.xaml}
     * @return проект
     * @throws IOException если файлы не читаются
     */
    public static Project open(Path folder) throws IOException {
        Path manifestFile = folder.resolve(PackManifest.FILE);
        if (!Files.isRegularFile(manifestFile)) throw new IOException("No " + PackManifest.FILE + " in " + folder);
        Project project = new Project(PackManifest.parse(Files.readString(manifestFile, StandardCharsets.UTF_8)));
        try (Stream<Path> walk = Files.walk(folder)) {
            for (Path file : (Iterable<Path>) walk.filter(Project::belongs)::iterator) {
                String name = folder.relativize(file).toString().replace('\\', '/');
                if (name.equals(PackManifest.FILE)) continue;
                project.files.put(name, Files.readAllBytes(file));
                project.rememberSaved(name);
            }
        }
        try (Stream<Path> walk = Files.walk(folder)) {
            for (Path directory : (Iterable<Path>) walk.filter(Files::isDirectory)::iterator) {
                if (directory.equals(folder)) continue;
                project.folders.add(folder.relativize(directory).toString().replace('\\', '/') + "/");
            }
        }
        project.knownFolders.addAll(project.folders());
        Path colors = folder.resolve(FOLDER_COLORS);
        if (Files.isRegularFile(colors)) {
            for (String line : Files.readAllLines(colors, StandardCharsets.UTF_8)) {
                int equals = line.indexOf('=');
                if (equals <= 0) continue;
                String key = line.substring(0, equals).trim();
                String color = line.substring(equals + 1).trim();
                if (key.endsWith("/") && COLOR.matcher(color).matches())
                    project.folderColors.put(key, color.toUpperCase(java.util.Locale.ROOT));
            }
            project.savedFolderColors.putAll(project.folderColors);
        }
        return project;
    }

    private static boolean belongs(Path file) {
        return Files.isRegularFile(file) && !SafeFiles.temporary(file)
                && !file.getFileName().toString().equals(FOLDER_COLORS);
    }

    private static String signatureOf(Path folder) throws IOException {
        StringBuilder text = new StringBuilder();
        try (Stream<Path> walk = Files.walk(folder)) {
            for (Path file : (Iterable<Path>) walk.filter(Files::isRegularFile)
                    .sorted(java.util.Comparator.comparing(Path::toString))::iterator) {
                text.append(folder.relativize(file)).append('|').append(Files.size(file)).append('|')
                        .append(Files.getLastModifiedTime(file).toMillis()).append(';');
            }
        }
        return text.toString();
    }

    /**
     * Путь файла документа по виду и имени.
     *
     * @param kind вид документа
     * @param name имя
     * @return путь, под которым проект хранит такой документ
     */
    public static String pathOf(Kind kind, String name) {
        return kind.folder() + fileName(name, kind);
    }

    /**
     * Файл компонента и структуры носит имя в нижнем регистре, как принято в паке; экран — как введено.
     */
    private static String fileName(String name, Kind kind) {
        if (kind == Kind.SHADER) return name + SHADER_GRAPH;
        String base = kind == Kind.SCREEN ? name : name.substring(0, 1).toLowerCase(Locale.ROOT) + name.substring(1);
        return base + ".xaml";
    }

    private static void scan(UiNode node, Kind kind, String key, String path, List<Usage> found) {
        String label = node.type().local() + node.attributeText("id").map(id -> " #" + id)
                .or(() -> node.attributeText("Id").map(id -> " #" + id)).orElse("");
        if (kind == Kind.COMPONENT && node.type().local().equals(key))
            found.add(new Usage(path, "<" + label.trim() + ">"));
        for (var property : node.properties()) {
            if (property.value() instanceof UiValue.Literal matchedLiteral1 && mentions(kind, key, matchedLiteral1.text())) {
                // Тег виджета — обычное слово: ссылка на него это только атрибут Component ноды или тип component:Тег.
                if (kind != Kind.COMPONENT || property.name().local().equals("Component")
                        || matchedLiteral1.text().contains("component:" + key)) {
                    found.add(new Usage(path, label + "." + property.name().local()));
                }
            } else if (property.value() instanceof UiValue.Elements matchedElements2) {
                for (var item : matchedElements2.content())
                    if (item instanceof UiNode nested) scan(nested, kind, key, path, found);
            }
        }
        for (UiNode child : node.children()) scan(child, kind, key, path, found);
    }

    private static boolean mentions(Kind kind, String key, String text) {
        if (kind == Kind.COMPONENT) {
            return text.equals(key) || text.matches("(?s).*(^|[\\s,:])component:" + Pattern.quote(key) + "($|[\\s,]).*");
        }
        if (kind == Kind.STRUCT) {
            return text.matches("(?s).*(^|[\\s,:])struct:" + Pattern.quote(key) + "($|[\\s,]).*") || text.equals(key);
        }
        if (kind == Kind.TEXTURE || kind == Kind.SHADER || kind == Kind.OTHER) {
            return text.equals(key) || text.matches("(?s).*[\\s,(\"']" + Pattern.quote(key) + "($|[\\s,)\"']).*");
        }
        return false;
    }

    private static String resourceId(String path) {
        int slash = path.indexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }

    private static void renameFieldInGraph(List<dev.sixik.unigui.xaml.UiContent> items, String struct, String oldField,
                                           String newField, boolean[] changed) {
        java.util.Map<String, String> byId = new java.util.HashMap<>(); // нода структуры -> тип
        for (var item : items) {
            if (item instanceof UiNode node && node.type().local().equals("Node")
                    && struct.equals(node.attributeText("Struct", ""))) {
                byId.put(node.attributeText("Id", ""), node.attributeText("Type", ""));
            }
        }
        for (var item : items) {
            if (!(item instanceof UiNode node)) continue;
            if (node.type().local().equals("Node") && byId.containsKey(node.attributeText("Id", ""))) {
                String type = node.attributeText("Type", "");
                if (type.equals("Struct.With") && oldField.equals(node.attributeText("Field", ""))) {
                    node.set("Field", newField);
                    changed[0] = true;
                } else if (type.equals("Struct.Make") && node.attributeText(oldField).isPresent()) {
                    String value = node.attributeText(oldField).orElse("");
                    node.remove(null, UiName.of(oldField));
                    node.set(newField, value);
                    changed[0] = true;
                }
            } else if (node.type().local().equals("Wire")) {
                for (String end : new String[]{"From", "To"}) {
                    String value = node.attributeText(end, "");
                    int dot = value.indexOf('.');
                    if (dot <= 0 || !byId.containsKey(value.substring(0, dot))) continue;
                    String type = byId.get(value.substring(0, dot));
                    boolean makeInput = end.equals("To") && type.equals("Struct.Make");
                    boolean breakOutput = end.equals("From") && type.equals("Struct.Break");
                    if ((makeInput || breakOutput) && value.substring(dot + 1).equals(oldField)) {
                        node.set(end, value.substring(0, dot + 1) + newField);
                        changed[0] = true;
                    }
                }
            }
        }
    }

    private static void retype(UiNode node, String oldName, String newName, boolean declaration, boolean[] changed) {
        for (var property : List.copyOf(node.properties())) {
            if (property.value() instanceof UiValue.Literal matchedLiteral3) {
                String next = matchedLiteral3.text().replaceAll("(^|[\\s,:])struct:" + Pattern.quote(oldName) + "(?=$|[\\s,])",
                        "$1struct:" + newName);
                boolean isDeclaration = declaration && property.name().local().equals("Name") && property.owner() == null
                        && node.type().local().equals("Struct") && matchedLiteral3.text().trim().equals(oldName);
                boolean isNodeRef = property.name().local().equals("Struct") && matchedLiteral3.text().trim().equals(oldName);
                if (isDeclaration || isNodeRef) next = newName;
                if (!next.equals(matchedLiteral3.text())) {
                    node.set(new dev.sixik.unigui.xaml.UiProperty(property.name(), property.owner(),
                            new dev.sixik.unigui.xaml.UiValue.Literal(next), property.form(), property.location()));
                    changed[0] = true;
                }
            } else if (property.value() instanceof UiValue.Elements matchedElements4) {
                for (var item : matchedElements4.content()) {
                    if (item instanceof UiNode nested) retype(nested, oldName, newName, declaration, changed);
                }
            }
        }
        for (UiNode child : node.children()) retype(child, oldName, newName, declaration, changed);
    }

    private static void visit(UiNode node, String oldTag, String newTag, boolean[] changed) {
        if (node.type().local().equals(oldTag) && !node.type().local().equals("Component")) {
            node.type(UiName.of(newTag));
            changed[0] = true;
        }
        for (var property : List.copyOf(node.properties())) {
            if (property.value() instanceof UiValue.Literal matchedLiteral5) {
                String next = property.name().local().equals("Component") && matchedLiteral5.text().equals(oldTag) ? newTag
                        : matchedLiteral5.text().replaceAll("(^|[\\s,:])component:" + Pattern.quote(oldTag) + "(?=$|[\\s,])",
                        "$1component:" + newTag);
                if (!next.equals(matchedLiteral5.text())) {
                    node.set(new UiProperty(property.name(), property.owner(), new UiValue.Literal(next),
                            property.form(), property.location()));
                    changed[0] = true;
                }
            }
            if (property.value() instanceof UiValue.Elements matchedElements6) {
                for (var item : matchedElements6.content())
                    if (item instanceof UiNode nested) visit(nested, oldTag, newTag, changed);
            }
        }
        for (UiNode child : node.children()) visit(child, oldTag, newTag, changed);
    }

    private static Entry entry(String path) {
        Kind kind = Kind.of(path);
        String file = path.substring(path.lastIndexOf('/') + 1);
        int dot = file.lastIndexOf('.');
        return new Entry(path, kind, dot < 0 ? file : file.substring(0, dot));
    }

    /**
     * @return папка файла с завершающим {@code /}; у файла в корне пустая строка
     */
    private static String folderOf(String path) {
        return path.substring(0, path.lastIndexOf('/', path.length() - 2) + 1);
    }

    /**
     * Каждая часть пути — допустимое имя папки.
     */
    private static boolean validFolder(String folder) {
        for (String part : folder.split("/")) if (!part.isEmpty() && !FOLDER.matcher(part).matches()) return false;
        return !folder.contains("..");
    }

    /**
     * Папки видов ({@code screens/}, {@code textures/}…) нельзя переименовать, перенести или удалить.
     */
    private static boolean kindRoot(String folder) {
        for (Kind kind : Kind.values()) if (!kind.folder().isEmpty() && kind.folder().equals(folder)) return true;
        return false;
    }

    /**
     * Пути без тех, что лежат в другой папке из списка, без повторов и в исходном порядке.
     */
    private static List<String> outermost(List<String> paths) {
        List<String> result = new ArrayList<>();
        for (String path : new java.util.LinkedHashSet<>(paths)) {
            boolean inner = false;
            for (String other : paths) {
                if (!other.equals(path) && other.endsWith("/") && path.startsWith(other)) {
                    inner = true;
                    break;
                }
            }
            if (!inner) result.add(path);
        }
        return result;
    }

    /**
     * Имя без хвоста копии: копия {@code cardCopy2} называется от {@code card}, а не {@code cardCopy2Copy}.
     */
    private static String original(String name) {
        String trimmed = name.replaceFirst("Copy\\d*$", "");
        return trimmed.isEmpty() ? name : trimmed;
    }

    /**
     * Документ с другим {@code x:Name}; нечитаемый остаётся как есть.
     */
    private static byte[] renamed(byte[] data, String name) {
        try {
            UiDocument document = XamlFormat.INSTANCE.read(new String(data, StandardCharsets.UTF_8));
            for (var property : document.root().properties()) {
                if (property.name().local().equals("Name") && property.owner() == null
                        && property.value() instanceof dev.sixik.unigui.xaml.UiValue.Literal) {
                    document.root().set(new dev.sixik.unigui.xaml.UiProperty(property.name(), property.owner(),
                            new dev.sixik.unigui.xaml.UiValue.Literal(name), property.form(), property.location()));
                    return XamlFormat.INSTANCE.write(document).getBytes(StandardCharsets.UTF_8);
                }
            }
        } catch (RuntimeException unreadable) {
            // копия совпадёт по имени с оригиналом; проверка проекта об этом скажет
        }
        return data;
    }

    /**
     * @param path путь внутри проекта
     * @return {@code true}, если это граф шейдера в {@code shaders/}
     */
    public static boolean isShaderGraph(String path) {
        return path.startsWith(Kind.SHADER.folder()) && path.endsWith(SHADER_GRAPH);
    }

    /**
     * @param path путь внутри проекта
     * @return {@code true}, если файл открывается как документ XAML
     */
    public static boolean isDocument(String path) {
        return Kind.of(path).document() || isShaderGraph(path);
    }

    /**
     * @param folder папка с завершающим {@code /}
     * @return цвет папки {@code #RRGGBB} или пусто, если цвет обычный
     */
    public Optional<String> folderColor(String folder) {
        return Optional.ofNullable(folderColors.get(folder));
    }

    /**
     * Красит папки одной правкой, которую можно отменить. Цвет едет с папкой при переносе и переименовании, копия
     * папки получает её цвет.
     *
     * @param folders папки с завершающим {@code /}; папки, которых нет, пропускаются
     * @param color   {@code #RRGGBB} или {@code null} — обычный цвет
     * @return {@code true}, если что-то изменилось
     */
    public boolean folderColor(List<String> folders, String color) {
        if (color != null && !COLOR.matcher(color).matches())
            throw new IllegalArgumentException("Not a #RRGGBB color: " + color);
        String value = color == null ? null : color.toUpperCase(java.util.Locale.ROOT);
        List<String> changing = folders.stream().filter(folder -> hasFolder(folder) || kindRoot(folder))
                .filter(folder -> !java.util.Objects.equals(folderColors.get(folder), value)).toList();
        if (changing.isEmpty()) return false;
        record(value == null ? "Clear folder color" : "Color " + (changing.size() == 1 ? changing.get(0) : changing.size() + " folders"));
        for (String folder : changing) {
            if (value == null) folderColors.remove(folder);
            else folderColors.put(folder, value);
        }
        structureDirty = true;
        changed();
        return true;
    }

    /**
     * Записывает цвета папок в папку проекта, не трогая документы. Цвет — настройка редактора: редактор пишет его сразу
     * после правки, не дожидаясь сохранения проекта. Проект без цветов не получает лишнего файла.
     *
     * @param folder папка проекта
     * @throws IOException при ошибке записи
     */
    public void saveFolderColors(Path folder) throws IOException {
        if (savedFolderColors.equals(folderColors) && Files.exists(folder.resolve(FOLDER_COLORS)) != folderColors.isEmpty())
            return;
        Path colors = folder.resolve(FOLDER_COLORS);
        if (folderColors.isEmpty()) {
            Files.deleteIfExists(colors);
        } else {
            Files.createDirectories(folder);
            StringBuilder text = new StringBuilder();
            folderColors.forEach((key, color) -> text.append(key).append('=').append(color).append('\n'));
            SafeFiles.write(colors, text.toString().getBytes(StandardCharsets.UTF_8));
        }
        savedFolderColors.clear();
        savedFolderColors.putAll(folderColors);
    }

    /**
     * Цвета папок едут за папками: ключи с префиксом {@code from} получают префикс {@code to}.
     */
    private void moveColors(String from, String to) {
        Map<String, String> moved = new TreeMap<>();
        folderColors.entrySet().removeIf(entry -> {
            if (!entry.getKey().startsWith(from)) return false;
            moved.put(to + entry.getKey().substring(from.length()), entry.getValue());
            return true;
        });
        folderColors.putAll(moved);
    }

    /**
     * Запоминает состояние перед структурной правкой. Правки внутри документов в историю проекта не входят: у каждого
     * документа своя история в его сессии.
     */
    private void record(String label) {
        sync();
        knownPaths.addAll(files.keySet());
        undoStack.push(new Snapshot(label, manifest, new TreeMap<>(files), new java.util.TreeSet<>(folders), new TreeMap<>(folderColors)));
        while (undoStack.size() > HISTORY_LIMIT) undoStack.removeLast();
        redoStack.clear();
    }

    /**
     * @return {@code true}, если есть структурная правка, которую можно отменить
     */
    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    /**
     * @return {@code true}, если есть отменённая правка, которую можно вернуть
     */
    public boolean canRedo() {
        return !redoStack.isEmpty();
    }

    /**
     * @return описание правки, которую отменит {@link #undo()}
     */
    public Optional<String> undoLabel() {
        return Optional.ofNullable(undoStack.peek()).map(Snapshot::label);
    }

    /**
     * @return описание правки, которую вернёт {@link #redo()}
     */
    public Optional<String> redoLabel() {
        return Optional.ofNullable(redoStack.peek()).map(Snapshot::label);
    }

    /**
     * Отменяет последнюю структурную правку: создание, удаление и переименование файлов, добавление ресурса, смену
     * паспорта. Проект возвращается к состоянию до неё целиком; правки документов, сделанные после неё и не
     * сохранённые, попадают в состояние для {@link #redo()}, но в откатываемом состоянии их нет. Открытые сессии
     * затронутых файлов закрываются: их надо открыть заново.
     *
     * @return {@code true}, если было что отменять
     */
    public boolean undo() {
        Snapshot previous = undoStack.peek();
        if (previous == null) return false;
        sync();
        undoStack.pop();
        redoStack.push(new Snapshot(previous.label(), manifest, new TreeMap<>(files), new java.util.TreeSet<>(folders), new TreeMap<>(folderColors)));
        restore(previous);
        return true;
    }

    /**
     * Возвращает последнюю отменённую структурную правку.
     *
     * @return {@code true}, если было что возвращать
     */
    public boolean redo() {
        Snapshot next = redoStack.peek();
        if (next == null) return false;
        sync();
        redoStack.pop();
        undoStack.push(new Snapshot(next.label(), manifest, new TreeMap<>(files), new java.util.TreeSet<>(folders), new TreeMap<>(folderColors)));
        restore(next);
        return true;
    }

    /**
     * Заменяет содержимое проекта файлами пака одной структурной правкой: её можно отменить. Диск не меняется, а
     * документы, чей текст отличается от лежащего там, считаются несохранёнными.
     *
     * @param pack  новое содержимое
     * @param label описание правки для истории
     */
    public void restore(AssetPack pack, String label) {
        record(label);
        Map<String, byte[]> content = new TreeMap<>();
        for (String name : pack.names()) {
            if (!name.equals(PackManifest.FILE)) content.put(name, pack.bytes(name).orElseThrow());
        }
        restore(new Snapshot(label, pack.manifest(), content, pack.folders(), new TreeMap<>(folderColors)));
    }

    private void restore(Snapshot snapshot) {
        knownPaths.addAll(files.keySet());
        manifest = snapshot.manifest();
        files.clear();
        files.putAll(snapshot.files());
        folders.clear();
        folders.addAll(snapshot.folders());
        folderColors.clear();
        folderColors.putAll(snapshot.colors());
        // Сессии файлов, чьё содержимое изменилось или которых больше нет, устарели.
        sessions.entrySet().removeIf(entry -> {
            byte[] now = files.get(entry.getKey());
            return now == null || !java.util.Arrays.equals(now, entry.getValue().text().getBytes(StandardCharsets.UTF_8));
        });
        structureDirty = true;
        changed();
    }

    /** Путь персонального оформления для файла screens/name.xaml или screens/name.baml. */
    public static String screenStylePath(String path) {
        if (!path.startsWith(AssetPack.SCREENS) || !AssetPack.isDocument(path)) {
            throw new IllegalArgumentException("Expected a screen file: " + path);
        }
        return AssetPack.screenStylePath(path.substring(AssetPack.SCREENS.length(), path.lastIndexOf('.')));
    }

    /** Пакет оформления хранится в проекте отдельно от экранов и компонентов. */
    public static boolean isStylePack(String path) {
        return path.startsWith("styles/") && path.endsWith(".xml");
    }

    private void rememberSaved(String path) {
        if (isStylePack(path)) savedStyles.put(path, files.get(path));
        else if (isDocument(path)) savedTexts.put(path, new String(files.get(path), StandardCharsets.UTF_8));
    }

    /**
     * Записывает на диск один документ, не трогая остальные. Если проекта в папке ещё нет, записывается весь проект.
     *
     * @param folder папка проекта
     * @param path   путь документа
     * @throws IOException при ошибке записи
     */
    public void save(Path folder, String path) throws IOException {
        if (!files.containsKey(path)) throw new IllegalArgumentException("No file '" + path + "' in this project.");
        if (!Files.isRegularFile(folder.resolve(PackManifest.FILE))) {
            save(folder);
            return;
        }
        EditorSession session = sessions.get(path);
        if (session != null && session.dirty()) session.save();
        SafeFiles.write(folder.resolve(path), files.get(path));
        rememberSaved(path);
    }

    /**
     * В отличие от {@link #dirty(String)} сравнивает документ с диском: структурные правки проекта переносят тексты
     * документов в его память, но не в файлы.
     *
     * @param path путь документа
     * @return {@code true}, если на диске другой текст или файла там ещё нет
     */
    public boolean unsaved(String path) {
        if (isStylePack(path)) return files.containsKey(path) && !java.util.Arrays.equals(files.get(path), savedStyles.get(path));
        return files.containsKey(path) && !text(path).orElse("").equals(savedTexts.get(path));
    }

    /**
     * В отличие от {@link #dirty()} сравнивает с диском, как и {@link #unsaved(String)}.
     *
     * @return {@code true}, если на диске не всё, что есть в проекте
     */
    public boolean unsaved() {
        if (structureDirty) return true;
        for (String path : files.keySet()) if ((isDocument(path) || isStylePack(path)) && unsaved(path)) return true;
        return false;
    }

    /**
     * @return файлы с учётом несохранённых правок: текст открытого изменённого документа или байты
     */
    Map<String, Object> liveFiles() {
        Map<String, Object> live = new TreeMap<>(files);
        sessions.forEach((path, session) -> {
            if (session.dirty() && files.containsKey(path)) live.put(path, session.text());
        });
        return live;
    }

    /**
     * Возвращает документ к виду на диске; у документа, который ещё не сохраняли, отменяет правки с момента создания.
     *
     * @param path путь документа
     */
    public void revert(String path) {
        if (isStylePack(path) && savedStyles.containsKey(path) && unsaved(path)) {
            files.put(path, savedStyles.get(path));
            changed();
            return;
        }
        String saved = savedTexts.get(path);
        if (saved != null && files.containsKey(path)) files.put(path, saved.getBytes(StandardCharsets.UTF_8));
        EditorSession session = sessions.get(path);
        if (session != null) session.revert();
    }

    /**
     * Записывает проект в папку: паспорт, документы (с несохранёнными правками) и ресурсы. Файлы, удалённые или
     * переименованные в проекте, удаляются и из папки; чужие файлы в ней не трогаются.
     *
     * @param folder папка; создаётся
     * @throws IOException при ошибке записи
     */
    public void save(Path folder) throws IOException {
        sync();
        Files.createDirectories(folder);
        SafeFiles.write(folder.resolve(PackManifest.FILE), manifest.toXaml().getBytes(StandardCharsets.UTF_8));
        // Сначала удаление: на Windows после смены регистра в имени старый и новый путь указывают на один файл.
        for (String path : knownPaths) if (!files.containsKey(path)) Files.deleteIfExists(folder.resolve(path));
        for (Map.Entry<String, byte[]> file : files.entrySet()) {
            SafeFiles.write(folder.resolve(file.getKey()), file.getValue());
        }
        List<String> all = folders();
        for (String path : all) Files.createDirectories(folder.resolve(path));
        // Папки, которых в проекте больше нет: сначала вложенные. Папку с чужими файлами не трогаем.
        List<String> gone = new ArrayList<>(knownFolders);
        gone.removeAll(all);
        gone.sort(java.util.Comparator.comparingInt(String::length).reversed());
        for (String path : gone) {
            try {
                Files.deleteIfExists(folder.resolve(path));
            } catch (java.nio.file.DirectoryNotEmptyException foreign) {
                // В папке остались файлы, которых проект не знает.
            }
        }
        folderColors.keySet().removeIf(key -> !all.contains(key) && !kindRoot(key));
        saveFolderColors(folder);
        knownFolders.clear();
        knownFolders.addAll(all);
        knownPaths.clear();
        knownPaths.addAll(files.keySet());
        savedTexts.clear();
        savedStyles.clear();
        files.keySet().forEach(this::rememberSaved);
        structureDirty = false;
        lastSignature = signatureOf(folder);
    }

    /**
     * Задаёт пак мода, поверх которого лежит этот проект. Без явного задания берётся пак из модов
     * ({@link UiPacks#modPacks()}) с тем же пространством имён.
     *
     * @param pack пак мода или {@code null}, если проект ни на что не ложится
     */
    public void defaults(AssetPack pack) {
        defaults = pack;
        defaultsSet = true;
        changed();
    }

    /**
     * @return пак мода, поверх которого лежит проект, или пусто
     */
    public Optional<AssetPack> defaults() {
        if (defaultsSet) return Optional.ofNullable(defaults);
        for (dev.sixik.unigui.xaml.pack.ModPacks.Found found : dev.sixik.unigui.xaml.pack.UiPacks.modPacks()) {
            if (found.pack().namespace().equals(manifest.id())) return Optional.of(found.pack());
        }
        return Optional.empty();
    }

    /**
     * Сравнивает файл с паком мода. Документы сравниваются текстом: двоичный документ мода читается так же, как при
     * переносе пака в проект.
     *
     * @param path путь файла
     * @return откуда файл
     */
    public Origin origin(String path) {
        byte[] original = defaultBytes(path).orElse(null);
        if (original == null) return Origin.OWN;
        byte[] now = isDocument(path) ? text(path).orElse("").getBytes(StandardCharsets.UTF_8) : files.get(path);
        return java.util.Arrays.equals(original, now) ? Origin.DEFAULT : Origin.MODIFIED;
    }

    /**
     * @param path путь файла проекта
     * @return содержимое того же файла в паке мода: документ — текстом
     */
    private Optional<byte[]> defaultBytes(String path) {
        AssetPack pack = defaults().orElse(null);
        if (pack == null || !files.containsKey(path)) return Optional.empty();
        if (isDocument(path)) {
            String stem = path.substring(0, path.lastIndexOf('.'));
            for (String candidate : List.of(stem + AssetPack.XAML, stem + AssetPack.BAML)) {
                if (pack.has(candidate)) {
                    return pack.documentText(candidate).map(text -> text.getBytes(StandardCharsets.UTF_8));
                }
            }
            return Optional.empty();
        }
        return pack.bytes(path);
    }

    /**
     * Возвращает файлы к виду из пака мода одной структурной правкой (её можно отменить). Свои и не изменённые файлы
     * пропускаются.
     *
     * @param paths пути файлов
     * @return сколько файлов возвращено
     */
    public int resetToDefault(List<String> paths) {
        List<String> changed = new ArrayList<>();
        for (String path : paths) if (origin(path) == Origin.MODIFIED) changed.add(path);
        if (changed.isEmpty()) return 0;
        record(changed.size() == 1 ? "Reset to Default" : "Reset " + changed.size() + " files to Default");
        for (String path : changed) {
            files.put(path, defaultBytes(path).orElseThrow());
            sessions.remove(path); // открытая сессия держит прежний текст
        }
        structureDirty = true;
        changed();
        return changed.size();
    }

    /**
     * Архив для папки паков игрока: если проект лежит поверх пака мода, в нём только свои и изменённые файлы, остальное
     * игра возьмёт из мода. Без пака мода — то же, что {@link #toArchive()}.
     *
     * @return содержимое zip
     */
    public byte[] toOverlayArchive() {
        if (defaults().isEmpty()) return toArchive();
        sync();
        AssetPackWriter writer = new AssetPackWriter(manifest);
        for (String path : folders) writer.addFolder(path);
        files.forEach((path, bytes) -> {
            if (origin(path) != Origin.DEFAULT) writer.add(path, bytes);
        });
        return writer.toBytes();
    }

    /**
     * Собирает пак из проекта (с несохранёнными правками документов).
     *
     * @return пак
     */
    public AssetPack toPack() {
        return AssetPack.read(toArchive());
    }

    /**
     * Собирает архив пака (с несохранёнными правками документов) в виде байтов, готовых к записи в файл.
     *
     * @return содержимое zip; один и тот же проект всегда даёт одни и те же байты
     */
    public byte[] toArchive() {
        sync();
        AssetPackWriter writer = new AssetPackWriter(manifest);
        for (String path : folders) writer.addFolder(path);
        files.forEach(writer::add);
        return writer.toBytes();
    }

    /**
     * @param path путь документа
     * @return {@code true}, если у открытого документа есть несохранённые правки
     */
    public boolean dirty(String path) {
        if (isStylePack(path)) return unsaved(path);
        EditorSession session = sessions.get(path);
        return session != null && session.dirty();
    }

    /**
     * @return паспорт проекта
     */
    public PackManifest manifest() {
        return manifest;
    }

    /**
     * Меняет паспорт.
     *
     * @param next новый паспорт
     */
    public void manifest(PackManifest next) {
        record("Change manifest");
        this.manifest = next;
        structureDirty = true;
        changed();
    }

    /**
     * @return все файлы по алфавиту
     */
    public List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        for (String path : files.keySet()) entries.add(entry(path));
        return entries;
    }

    /**
     * @param kind вид
     * @return файлы этого вида по алфавиту
     */
    public List<Entry> entries(Kind kind) {
        return entries().stream().filter(entry -> entry.kind() == kind).toList();
    }

    /**
     * @param path путь
     * @return {@code true}, если файл есть
     */
    public boolean has(String path) {
        return files.containsKey(path);
    }

    /**
     * @param path путь файла
     * @return текст документа с учётом несохранённых правок или пусто
     */
    public Optional<String> text(String path) {
        EditorSession session = sessions.get(path);
        if (session != null) return Optional.of(session.text());
        byte[] data = files.get(path);
        return data == null ? Optional.empty() : Optional.of(new String(data, StandardCharsets.UTF_8));
    }

    /**
     * @param path путь файла
     * @return содержимое файла или пусто
     */
    public Optional<byte[]> bytes(String path) {
        byte[] data = files.get(path);
        return data == null ? Optional.empty() : Optional.of(data.clone());
    }

    /**
     * Сессия правок документа. Сессия одна на документ: все панели работают с одной историей.
     *
     * @param path путь документа XAML
     * @return сессия
     * @throws IllegalArgumentException если файла нет или он не документ
     */
    public EditorSession session(String path) {
        EditorSession open = sessions.get(path);
        if (open != null) return open;
        if (!files.containsKey(path) || !isDocument(path)) {
            throw new IllegalArgumentException("'" + path + "' is not a document of this project.");
        }
        DocumentSource source = new DocumentSource() {
            @Override
            public String id() {
                return manifest.id() + "/" + path;
            }

            @Override
            public String title() {
                return path.substring(path.lastIndexOf('/') + 1);
            }

            @Override
            public String readText() {
                byte[] data = files.get(path);
                return data == null ? "" : new String(data, StandardCharsets.UTF_8);
            }

            @Override
            public boolean writable() {
                return true;
            }

            @Override
            public void writeText(String text) {
                if (files.containsKey(path)) files.put(path, text.getBytes(StandardCharsets.UTF_8));
            }
        };
        EditorSession session = EditorSession.open(source, schema());
        screenContract(path).ifPresent(session::provided);
        sessions.put(path, session);
        return session;
    }

    /**
     * Контракт мода для экрана проекта: проект с пространством имён мода ({@code sdm_shop}) настраивает его экраны.
     *
     * @param path путь документа
     * @return контракт мода, зарегистрированный для {@code пространство:имя} экрана, или пусто
     */
    public Optional<dev.sixik.unigui.xaml.component.UiContract> screenContract(String path) {
        if (path == null || Kind.of(path) != Kind.SCREEN) return Optional.empty();
        String name = path.substring(Kind.SCREEN.folder().length());
        int dot = name.lastIndexOf('.');
        if (dot > 0) name = name.substring(0, dot);
        return dev.sixik.unigui.xaml.pack.UiMods.contract(manifest.id() + ":" + name);
    }

    /**
     * @param path путь файла или папки проекта
     * @return {@code true}, если файл — защищённый экран или структура мода либо папка содержит такой файл
     */
    public boolean protectedFromDeletion(String path) {
        if (path == null) return false;
        if (path.endsWith("/")) return filesIn(path).stream().anyMatch(this::protectedDocument);
        return protectedDocument(path);
    }

    private boolean protectedDocument(String path) {
        if (screenContract(path).map(dev.sixik.unigui.xaml.component.UiContract::protectedFromDeletion).orElse(false))
            return true;
        if (Kind.of(path) != Kind.STRUCT) return false;
        String name = structName(path);
        if (name == null || name.isEmpty()) return false;
        return dev.sixik.unigui.xaml.pack.UiMods.contracts().stream()
                .filter(contract -> contract.namespace().equals(manifest.id()))
                .flatMap(contract -> contract.structs().stream())
                .anyMatch(struct -> struct.name().equals(name));
    }

    private String protectedDeletionReason(String path) {
        return "'" + path + "' is required by the mod and cannot be deleted.";
    }

    /**
     * Записывает правки всех открытых документов в проект.
     */
    public void sync() {
        for (EditorSession session : sessions.values()) if (session.dirty()) session.save();
    }

    /**
     * @return {@code true}, если есть несохранённые правки документов или структурные изменения
     */
    public boolean dirty() {
        if (structureDirty) return true;
        for (EditorSession session : sessions.values()) if (session.dirty()) return true;
        for (String path : files.keySet()) if (isStylePack(path) && unsaved(path)) return true;
        return false;
    }

    /**
     * Подтягивает изменения из папки проекта: так проект перечитывается, когда файлы правит внешний редактор или
     * игра запущена с живой папкой. Документ с несохранёнными правками не перезаписывается, а попадает в
     * {@link Refresh#conflicts()}. Если проект установлен в рантайм, установка обновляется.
     *
     * @param folder папка с раскладкой пака
     * @return что изменилось
     * @throws IOException если папка не читается
     */
    public Refresh refreshFrom(Path folder) throws IOException {
        List<String> added = new ArrayList<>();
        List<String> changedFiles = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        List<String> conflicts = new ArrayList<>();
        Path manifestFile = folder.resolve(PackManifest.FILE);
        if (Files.isRegularFile(manifestFile)) {
            PackManifest fresh = PackManifest.parse(Files.readString(manifestFile, StandardCharsets.UTF_8));
            if (!fresh.equals(manifest)) {
                manifest = fresh;
                changedFiles.add(PackManifest.FILE);
            }
        }
        java.util.Set<String> onDisk = new java.util.HashSet<>();
        try (Stream<Path> walk = Files.walk(folder)) {
            for (Path file : (Iterable<Path>) walk.filter(Project::belongs)::iterator) {
                String name = folder.relativize(file).toString().replace('\\', '/');
                if (name.equals(PackManifest.FILE)) continue;
                onDisk.add(name);
                byte[] data = Files.readAllBytes(file);
                byte[] known = files.get(name);
                if (known == null) {
                    files.put(name, data);
                    rememberSaved(name);
                    added.add(name);
                } else if (!java.util.Arrays.equals(known, data)) {
                    if (dirty(name)) {
                        if (!isStylePack(name) || !java.util.Arrays.equals(data, savedStyles.get(name))) {
                            conflicts.add(name);
                        }
                    } else {
                        files.put(name, data);
                        rememberSaved(name);
                        sessions.remove(name);
                        changedFiles.add(name);
                    }
                }
            }
        }
        for (String name : new ArrayList<>(files.keySet())) {
            if (onDisk.contains(name)) continue;
            if (dirty(name)) {
                if (!isStylePack(name) || savedStyles.containsKey(name)) conflicts.add(name);
                continue;
            }
            files.remove(name);
            sessions.remove(name);
            removed.add(name);
        }
        Refresh result = new Refresh(added, changedFiles, removed, conflicts);
        if (result.any()) {
            if (installation != null) install();
            changed();
        }
        return result;
    }

    /**
     * Дешёвая проверка папки на изменения: сравнивает имена, размеры и время изменения файлов, содержимое не читает, и
     * только при отличии вызывает {@link #refreshFrom}. Подходит для вызова раз в секунду из тика игры.
     *
     * @param folder папка проекта
     * @return что изменилось или пусто, если папка не менялась с прошлого вызова
     * @throws IOException если папка не читается
     */
    public Optional<Refresh> poll(Path folder) throws IOException {
        String now = signatureOf(folder);
        if (now.equals(lastSignature)) return Optional.empty();
        Refresh refresh = refreshFrom(folder);
        lastSignature = now;
        return Optional.of(refresh);
    }

    /**
     * Создаёт экран.
     *
     * @param name имя файла без расширения
     * @return запись
     */
    public Entry createScreen(String name) {
        return createScreenIn(Kind.SCREEN.folder(), name);
    }

    /**
     * Создаёт экран во вложенной папке.
     *
     * @param folder папка внутри {@code screens/}, например {@code screens/menus/}
     * @param name   имя файла без расширения
     * @return запись
     */
    public Entry createScreenIn(String folder, String name) {
        return create(Kind.SCREEN, folder, name, "<VBox id=\"root\" spacing=\"6\" padding=\"10\">\n</VBox>\n");
    }

    /**
     * Создаёт компонент; тег компонента совпадает с именем.
     *
     * @param name имя в виде идентификатора (оно же имя тега)
     * @return запись
     */
    public Entry createComponent(String name) {
        return createComponentIn(Kind.COMPONENT.folder(), name);
    }

    /**
     * Создаёт компонент во вложенной папке; тег компонента совпадает с именем.
     *
     * @param folder папка внутри {@code components/}
     * @param name   имя в виде идентификатора (оно же имя тега)
     * @return запись
     */
    public Entry createComponentIn(String folder, String name) {
        return create(Kind.COMPONENT, folder, name, "<Component x:Name=\"" + name + "\" xmlns:x=\"" + XamlNamespaces.LANGUAGE
                + "\">\n  <Component.Contract>\n  </Component.Contract>\n  <VBox id=\"root\">\n  </VBox>\n</Component>\n");
    }

    /**
     * Создаёт компонент с готовым содержимым.
     *
     * @param name имя в виде идентификатора (оно же имя тега)
     * @param text документ; {@code x:Name} в нём должен совпадать с именем
     * @return запись
     */
    public Entry createComponent(String name, String text) {
        return create(Kind.COMPONENT, name, text);
    }

    /**
     * Создаёт граф шейдера с одной нодой выхода.
     *
     * @param folder папка внутри {@code shaders/}
     * @param name   имя файла без расширения; оно же имя шейдера
     * @param target цель шейдера
     * @return запись
     */
    public Entry createShaderGraphIn(String folder, String name, dev.sixik.unigui.xaml.shader.ShaderTarget target) {
        return create(Kind.SHADER, folder, name, dev.sixik.unigui.xaml.shader.ShaderGraphEdits.template(name, target));
    }

    /**
     * Создаёт структуру.
     *
     * @param name имя структуры
     * @return запись
     */
    public Entry createStruct(String name) {
        return createStructIn(Kind.STRUCT.folder(), name);
    }

    /**
     * Создаёт структуру во вложенной папке.
     *
     * @param folder папка внутри {@code structs/}
     * @param name   имя структуры
     * @return запись
     */
    public Entry createStructIn(String folder, String name) {
        return create(Kind.STRUCT, folder, name, "<Struct x:Name=\"" + name + "\" xmlns:x=\"" + XamlNamespaces.LANGUAGE
                + "\">\n</Struct>\n");
    }

    /**
     * Добавляет ресурс (текстуру, шрифт…) под путём внутри проекта.
     *
     * @param path путь, например {@code textures/icons/sword.png}
     * @param data содержимое
     * @return запись
     */
    public Entry addResource(String path, byte[] data) {
        String normalized = path.replace('\\', '/');
        if (normalized.startsWith("/") || normalized.contains("..") || normalized.equals(PackManifest.FILE)) {
            throw new IllegalArgumentException("'" + path + "' is not a valid resource path.");
        }
        record("Add " + normalized);
        files.put(normalized, data.clone());
        structureDirty = true;
        changed();
        return entry(normalized);
    }

    /**
     * Сохраняет правку существующего ресурса из редактора со своей историей.
     * Структура проекта и сессии соседних документов остаются на месте.
     */
    public void editStylePack(String path, byte[] data) {
        if (!files.containsKey(path) || !isStylePack(path)) {
            throw new IllegalArgumentException("Expected an existing resource: " + path);
        }
        if (java.util.Arrays.equals(files.get(path), data)) return;
        files.put(path, data.clone());
        changed();
    }

    private Entry create(Kind kind, String name, String text) {
        return create(kind, kind.folder(), name, text);
    }

    private Entry create(Kind kind, String folder, String name, String text) {
        if (!NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("'" + name + "' is not a valid name. Start with a letter; use letters, digits and underscores.");
        }
        String parent = folder == null || folder.isEmpty() ? kind.folder() : folder.endsWith("/") ? folder : folder + "/";
        if (!parent.startsWith(kind.folder()) || !validFolder(parent)) {
            throw new IllegalArgumentException("'" + folder + "' is not a folder inside " + kind.folder() + ".");
        }
        String path = parent + fileName(name, kind);
        if (files.containsKey(path)) throw new IllegalArgumentException("'" + path + "' already exists.");
        record("Create " + path);
        files.put(path, text.getBytes(StandardCharsets.UTF_8));
        structureDirty = true;
        changed();
        return entry(path);
    }

    /**
     * @return все папки проекта с завершающим {@code /} по алфавиту: созданные явно и те, где лежат файлы
     */
    public List<String> folders() {
        java.util.Set<String> all = new java.util.TreeSet<>(folders);
        for (String path : files.keySet()) {
            for (int slash = path.indexOf('/'); slash >= 0; slash = path.indexOf('/', slash + 1)) {
                all.add(path.substring(0, slash + 1));
            }
        }
        return List.copyOf(all);
    }

    /**
     * @param folder папка с завершающим {@code /}
     * @return {@code true}, если папка есть
     */
    public boolean hasFolder(String folder) {
        return folders().contains(folder);
    }

    /**
     * Создаёт папку. Пустая папка сохраняется на диск и в пак.
     *
     * @param parent папка, в которой создать, с завершающим {@code /}, например {@code screens/}
     * @param name   имя: латинские буквы, цифры и {@code _ . -}
     * @return путь новой папки
     * @throws IllegalArgumentException если имя неверное или папка уже есть
     */
    public String createFolder(String parent, String name) {
        if (name == null || !FOLDER.matcher(name).matches()) {
            throw new IllegalArgumentException("'" + name + "' is not a valid folder name. Use letters, digits and _ . -");
        }
        String base = parent == null ? "" : parent.isEmpty() || parent.endsWith("/") ? parent : parent + "/";
        if (!validFolder(base)) throw new IllegalArgumentException("'" + parent + "' is not a valid folder.");
        String path = base + name + "/";
        if (hasFolder(path)) throw new IllegalArgumentException("'" + path + "' already exists.");
        record("Create folder " + path);
        folders.add(path);
        structureDirty = true;
        changed();
        return path;
    }

    /**
     * Ресурс, на который ссылаются документы, переносить нельзя: ссылки по имени файла сломаются.
     */
    private String usedResource(java.util.Collection<String> paths) {
        for (String path : paths) {
            if (Kind.of(path).document()) continue;
            List<Usage> used = usages(path);
            if (!used.isEmpty()) {
                return "'" + path + "' is used by " + used.get(0).path() + "; moving it would break the link.";
            }
        }
        return "";
    }

    private List<String> filesIn(String folder) {
        List<String> inside = new ArrayList<>();
        for (String path : files.keySet()) if (path.startsWith(folder)) inside.add(path);
        return inside;
    }

    /**
     * Переносит файлы из одной папки в другую одной правкой: пути документов меняются, теги компонентов и имена
     * структур остаются. Ресурсы, на которые есть ссылки, не переносятся.
     */
    private String relocate(String label, Map<String, String> moves, String oldFolder, String newFolder) {
        return relocate(label, moves, oldFolder == null ? Map.of() : Map.of(oldFolder, newFolder));
    }

    private String relocate(String label, Map<String, String> moves, Map<String, String> folderMoves) {
        for (Map.Entry<String, String> move : moves.entrySet()) {
            if (files.containsKey(move.getValue()) && !moves.containsKey(move.getValue())) {
                return "'" + move.getValue() + "' already exists.";
            }
        }
        String used = usedResource(moves.keySet());
        if (!used.isEmpty()) return used;
        record(label);
        Map<String, byte[]> moved = new TreeMap<>();
        for (Map.Entry<String, String> move : moves.entrySet()) {
            moved.put(move.getValue(), files.remove(move.getKey()));
            sessions.remove(move.getKey());
        }
        files.putAll(moved);
        for (Map.Entry<String, String> folderMove : folderMoves.entrySet()) {
            String oldFolder = folderMove.getKey();
            String newFolder = folderMove.getValue();
            moveColors(oldFolder, newFolder);
            List<String> renamed = new ArrayList<>();
            folders.removeIf(path -> {
                if (!path.startsWith(oldFolder)) return false;
                renamed.add(newFolder + path.substring(oldFolder.length()));
                return true;
            });
            folders.addAll(renamed);
        }
        structureDirty = true;
        changed();
        return "";
    }

    /**
     * Переименовывает папку вместе со всем содержимым.
     *
     * @param folder  папка с завершающим {@code /}
     * @param newName новое имя
     * @return пустая строка при успехе или причина отказа
     */
    public String renameFolder(String folder, String newName) {
        if (!hasFolder(folder)) return "No folder '" + folder + "'.";
        if (kindRoot(folder)) return "'" + folder + "' cannot be renamed.";
        if (newName == null || !FOLDER.matcher(newName).matches())
            return "'" + newName + "' is not a valid folder name.";
        String target = folderOf(folder) + newName + "/";
        if (target.equals(folder)) return "";
        if (hasFolder(target)) return "'" + target + "' already exists.";
        Map<String, String> moves = new TreeMap<>();
        for (String path : filesIn(folder)) moves.put(path, target + path.substring(folder.length()));
        return relocate("Rename " + folder + " to " + target, moves, folder, target);
    }

    /**
     * Переносит файл или папку в другую папку того же вида: экран — только в {@code screens/…}, компонент — в
     * {@code components/…}.
     *
     * @param path   путь файла или папки (с завершающим {@code /})
     * @param target папка назначения с завершающим {@code /}
     * @return пустая строка при успехе или причина отказа
     */
    public String move(String path, String target) {
        boolean folder = path.endsWith("/");
        if (folder ? !hasFolder(path) : !files.containsKey(path)) return "No '" + path + "'.";
        if (!hasFolder(target)) return "No folder '" + target + "'.";
        if (folder && kindRoot(path)) return "'" + path + "' cannot be moved.";
        Kind kind = Kind.of(path);
        if (kind != Kind.of(target + "x")) {
            return "'" + path + "' can only move inside " + (kind.folder().isEmpty() ? "other files" : kind.folder()) + ".";
        }
        if (folder && target.startsWith(path)) return "A folder cannot move into itself.";
        String name = path.substring(folderOf(path).length());
        String destination = target + name;
        if (destination.equals(path)) return "";
        if (folder) {
            if (hasFolder(destination)) return "'" + destination + "' already exists.";
            Map<String, String> moves = new TreeMap<>();
            for (String file : filesIn(path)) moves.put(file, destination + file.substring(path.length()));
            return relocate("Move " + path + " to " + target, moves, path, destination);
        }
        return relocate("Move " + path + " to " + target, Map.of(path, destination), null, null);
    }

    /**
     * Переносит несколько файлов и папок в папку одной правкой. Путь внутри другой переносимой папки едет вместе с ней;
     * то, что уже лежит в папке назначения, остаётся на месте.
     *
     * @param paths  пути файлов и папок
     * @param target папка назначения
     * @return пустая строка при успехе или причина отказа; при отказе ничего не меняется
     */
    public String move(List<String> paths, String target) {
        List<String> roots = outermost(paths);
        if (roots.size() == 1) return move(roots.get(0), target);
        if (!hasFolder(target)) return "No folder '" + target + "'.";
        Map<String, String> moves = new TreeMap<>();
        Map<String, String> folderMoves = new java.util.LinkedHashMap<>();
        for (String path : roots) {
            boolean folder = path.endsWith("/");
            if (folder ? !hasFolder(path) : !files.containsKey(path)) return "No '" + path + "'.";
            if (folder && kindRoot(path)) return "'" + path + "' cannot be moved.";
            Kind kind = Kind.of(path);
            if (kind != Kind.of(target + "x")) {
                return "'" + path + "' can only move inside " + (kind.folder().isEmpty() ? "other files" : kind.folder()) + ".";
            }
            if (folder && target.startsWith(path)) return "A folder cannot move into itself.";
            String destination = target + path.substring(folderOf(path).length());
            if (destination.equals(path)) continue;
            if (folder) {
                if (hasFolder(destination) || folderMoves.containsValue(destination))
                    return "'" + destination + "' already exists.";
                folderMoves.put(path, destination);
                for (String file : filesIn(path)) moves.put(file, destination + file.substring(path.length()));
            } else {
                if (moves.containsValue(destination)) return "'" + destination + "' already exists.";
                moves.put(path, destination);
            }
        }
        if (moves.isEmpty() && folderMoves.isEmpty()) return "";
        return relocate("Move " + roots.size() + " items to " + target, moves, folderMoves);
    }

    /**
     * Удаляет несколько файлов и папок одной правкой, которую можно отменить. Как и {@link #deleteIfUnused(String)},
     * отказывает, если удаляемым файлом пользуется файл, который остаётся.
     *
     * @param paths пути файлов и папок
     * @return пустая строка при успехе или причина отказа; при отказе ничего не меняется
     */
    public String deleteIfUnused(List<String> paths) {
        List<String> roots = outermost(paths);
        java.util.Set<String> gone = new java.util.HashSet<>();
        for (String path : roots) {
            if (path.endsWith("/")) {
                if (!hasFolder(path)) return "No folder '" + path + "'.";
                if (kindRoot(path)) return "'" + path + "' cannot be deleted.";
                gone.addAll(filesIn(path));
            } else {
                if (!files.containsKey(path)) return "No file '" + path + "'.";
                gone.add(path);
            }
        }
        if (roots.isEmpty()) return "Nothing to delete.";
        String protectedPath = gone.stream().filter(this::protectedDocument).sorted().findFirst().orElse(null);
        if (protectedPath != null) return protectedDeletionReason(protectedPath);
        for (String path : gone) {
            for (Usage usage : usages(path)) {
                if (!gone.contains(usage.path())) {
                    return "'" + path + "' is used by " + usage.path() + ' ' + usage.where() + '.';
                }
            }
        }
        record(roots.size() == 1 ? "Delete " + roots.get(0) : "Delete " + roots.size() + " items");
        for (String path : gone) {
            files.remove(path);
            sessions.remove(path);
        }
        for (String path : roots) {
            if (!path.endsWith("/")) continue;
            folders.removeIf(folder -> folder.startsWith(path));
            folderColors.keySet().removeIf(folder -> folder.startsWith(path));
        }
        structureDirty = true;
        changed();
        return "";
    }

    /**
     * Копирует файлы и папки в папку одной правкой, которую можно отменить. Копия получает свободное имя:
     * {@code card} становится {@code cardCopy}, затем {@code cardCopy2}. У виджета, структуры и графа шейдера меняется и
     * {@code x:Name}, чтобы теги и имена в проекте не совпали. Копировать можно только в папку того же вида, как и
     * переносить; копия в ту же папку — это дублирование.
     *
     * @param paths  пути файлов и папок (папки с завершающим {@code /})
     * @param target папка назначения с завершающим {@code /}
     * @return созданные пути или причина отказа
     */
    public Copied copy(List<String> paths, String target) {
        paths = outermost(paths);
        if (paths.isEmpty()) return new Copied(List.of(), "Nothing to copy.");
        if (!hasFolder(target)) return new Copied(List.of(), "No folder '" + target + "'.");
        sync();
        for (String path : paths) {
            boolean folder = path.endsWith("/");
            if (folder ? !hasFolder(path) : !files.containsKey(path))
                return new Copied(List.of(), "No '" + path + "'.");
            if (folder && kindRoot(path)) return new Copied(List.of(), "'" + path + "' cannot be copied.");
            Kind kind = Kind.of(path);
            if (kind != Kind.of(target + "x")) {
                return new Copied(List.of(), "'" + path + "' can only be copied inside "
                        + (kind.folder().isEmpty() ? "other files" : kind.folder()) + ".");
            }
            if (folder && target.startsWith(path))
                return new Copied(List.of(), "A folder cannot be copied into itself.");
        }
        java.util.Set<String> names = new java.util.HashSet<>(); // теги виджетов и имена структур и шейдеров в проекте
        for (Entry entry : entries()) {
            if (entry.kind() == Kind.COMPONENT || entry.kind() == Kind.STRUCT || entry.kind() == Kind.SHADER) {
                String name = tagOf(entry.path());
                if (name != null) names.add(name);
            }
        }
        Map<String, byte[]> made = new java.util.LinkedHashMap<>();
        java.util.Set<String> madeFolders = new java.util.LinkedHashSet<>();
        Map<String, String> madeColors = new TreeMap<>();
        List<String> created = new ArrayList<>();
        for (String path : paths) {
            if (path.endsWith("/")) {
                String name = path.substring(folderOf(path).length(), path.length() - 1);
                String copy = freshFolder(target, name, madeFolders);
                madeFolders.add(copy);
                for (String inner : folders()) {
                    if (inner.startsWith(path) && !inner.equals(path))
                        madeFolders.add(copy + inner.substring(path.length()));
                }
                folderColors.forEach((colored, color) -> {
                    if (colored.startsWith(path)) madeColors.put(copy + colored.substring(path.length()), color);
                });
                for (String file : filesIn(path)) {
                    copyFile(file, copy + folderOf(file).substring(path.length()), made, names);
                }
                created.add(copy);
            } else {
                created.add(copyFile(path, target, made, names));
            }
        }
        record((paths.size() == 1 ? "Copy " + paths.get(0) : "Copy " + paths.size() + " items") + " to " + target);
        files.putAll(made);
        folders.addAll(madeFolders);
        folderColors.putAll(madeColors);
        structureDirty = true;
        changed();
        return new Copied(created, "");
    }

    /**
     * Свободное имя папки-копии: {@code iconsCopy}, {@code iconsCopy2}…
     */
    private String freshFolder(String target, String name, java.util.Set<String> taken) {
        name = original(name);
        for (int number = 1; ; number++) {
            String candidate = target + name + "Copy" + (number == 1 ? "" : number) + "/";
            if (!hasFolder(candidate) && !taken.contains(candidate)) return candidate;
        }
    }

    /**
     * Кладёт копию файла в папку. У документа, чьё имя видно в проекте (виджет, структура, шейдер), новое имя получает и
     * {@code x:Name}; экран и ресурс сохраняют имя, если в папке назначения его ещё нет.
     *
     * @return путь копии
     */
    private String copyFile(String path, String folder, Map<String, byte[]> made, java.util.Set<String> names) {
        Entry entry = entry(path);
        byte[] data = files.get(path).clone();
        String file = path.substring(folderOf(path).length());
        boolean named = entry.kind() == Kind.COMPONENT || entry.kind() == Kind.STRUCT || entry.kind() == Kind.SHADER;
        String oldName = named ? tagOf(path) : null;
        if (named && oldName != null && NAME.matcher(oldName).matches()) {
            // Имя виджета и структуры одно на весь проект: у копии оно новое всегда, даже в другой папке.
            for (int number = 1; ; number++) {
                String name = original(oldName) + "Copy" + (number == 1 ? "" : number);
                String candidate = folder + fileName(name, entry.kind());
                if (names.contains(name) || files.containsKey(candidate) || made.containsKey(candidate)) continue;
                names.add(name);
                made.put(candidate, renamed(data, name));
                return candidate;
            }
        }
        int dot = entry.kind() == Kind.SHADER || file.lastIndexOf('.') < 0 ? file.length() : file.lastIndexOf('.');
        if (file.endsWith(SHADER_GRAPH)) dot = file.length() - SHADER_GRAPH.length();
        String base = original(file.substring(0, dot));
        String extension = file.substring(dot);
        for (int number = 0; ; number++) {
            String candidate = folder + (number == 0 && base.equals(file.substring(0, dot)) ? base
                    : base + "Copy" + (number <= 1 ? "" : number)) + extension;
            if (!files.containsKey(candidate) && !made.containsKey(candidate)) {
                made.put(candidate, data);
                return candidate;
            }
        }
    }

    /**
     * Удаляет папку со всем содержимым одной правкой: её можно отменить.
     *
     * @param folder папка с завершающим {@code /}
     * @return {@code true}, если папка была
     */
    public boolean deleteFolder(String folder) {
        if (!hasFolder(folder) || kindRoot(folder) || protectedFromDeletion(folder)) return false;
        record("Delete " + folder);
        for (String path : filesIn(folder)) {
            files.remove(path);
            sessions.remove(path);
        }
        folders.removeIf(path -> path.startsWith(folder));
        folderColors.keySet().removeIf(path -> path.startsWith(folder));
        structureDirty = true;
        changed();
        return true;
    }

    /**
     * Удаляет файл вместе с открытой сессией.
     *
     * @param path путь
     * @return {@code true}, если файл был
     */
    public boolean delete(String path) {
        if (!files.containsKey(path) || protectedDocument(path)) return false;
        record("Delete " + path);
        files.remove(path);
        sessions.remove(path);
        structureDirty = true;
        changed();
        return true;
    }

    /**
     * Переименовывает документ. У экрана меняется только файл. У компонента меняются файл, {@code x:Name} и все
     * использования тега в остальных документах проекта. Структуры переименовывать нельзя: на них ссылаются типы
     * параметров и полей.
     *
     * @param path    путь
     * @param newName новое имя
     * @return пустая строка при успехе или причина отказа
     */
    public String rename(String path, String newName) {
        if (!files.containsKey(path)) return "No file '" + path + "'.";
        Entry entry = entry(path);
        if (!entry.document()) return "Only documents can be renamed.";
        if (entry.kind() == Kind.SHADER) {
            List<Usage> used = usages(path);
            if (!used.isEmpty())
                return "'" + path + "' is used by " + used.get(0).path() + "; renaming it would break the link.";
        }
        if (entry.kind() == Kind.STRUCT) return renameStruct(path, newName);
        if (!NAME.matcher(newName).matches()) return "'" + newName + "' is not a valid name.";
        String target = folderOf(path) + fileName(newName, entry.kind());
        if (!target.equals(path) && files.containsKey(target)) return "'" + target + "' already exists.";

        String oldTag = null;
        if (entry.kind() == Kind.COMPONENT) {
            sync();
            oldTag = tagOf(path);
            if (oldTag == null) return "The component document cannot be read.";
            if (!oldTag.equals(newName) && isTagUsedOrDeclared(newName))
                return "The tag '" + newName + "' is already in use.";
        }

        record("Rename " + path + " to " + target);
        byte[] data = files.remove(path);
        sessions.remove(path);
        files.put(target, data);
        if (entry.kind() == Kind.COMPONENT && !oldTag.equals(newName)) retag(target, oldTag, newName);
        structureDirty = true;
        changed();
        return "";
    }

    /**
     * Находит все ссылки на файл из других документов: теги компонента, типы {@code struct:Имя} и ноды
     * {@code Struct} структуры, идентификаторы ресурсов в значениях свойств.
     *
     * @param path путь файла
     * @return ссылки; пустой список, если файл никому не нужен
     */
    public List<Usage> usages(String path) {
        if (!files.containsKey(path)) return List.of();
        Entry target = entry(path);
        sync();
        List<Usage> found = new ArrayList<>();
        String key = switch (target.kind()) {
            case COMPONENT -> tagOf(path);
            case STRUCT -> structName(path);
            case TEXTURE, OTHER -> resourceId(path);
            default -> null;
        };
        if (key == null) return List.of();
        for (Entry entry : entries()) {
            if (!entry.kind().document() || entry.path().equals(path)) continue;
            UiDocument document;
            try {
                document = XamlFormat.INSTANCE.read(text(entry.path()).orElse(""));
            } catch (RuntimeException failure) {
                continue;
            }
            scan(document.root(), target.kind(), key, entry.path(), found);
        }
        return found;
    }

    /**
     * Имя структуры, которое объявляет документ: по нему её называют типы {@code struct:Имя}. Имя файла может отличаться.
     *
     * @param path путь документа структуры
     * @return имя; пусто, если документ не читается или имени в нём нет
     */
    public Optional<String> declaredStruct(String path) {
        return Optional.ofNullable(structName(path)).filter(name -> !name.isEmpty());
    }

    private String structName(String path) {
        try {
            for (var property : XamlFormat.INSTANCE.read(text(path).orElse("")).root().properties()) {
                if (property.name().local().equals("Name") && property.owner() == null
                        && property.value() instanceof UiValue.Literal matchedLiteral7) {
                    return matchedLiteral7.text().trim();
                }
            }
        } catch (RuntimeException failure) {
            return null;
        }
        return null;
    }

    /**
     * Удаляет файл, только если на него никто не ссылается.
     *
     * @param path путь файла
     * @return пустая строка при успехе или причина отказа со списком ссылок
     */
    public String deleteIfUnused(String path) {
        if (!files.containsKey(path)) return "No file '" + path + "'.";
        if (protectedDocument(path)) return protectedDeletionReason(path);
        List<Usage> users = usages(path);
        if (!users.isEmpty()) {
            StringBuilder reason = new StringBuilder("'" + path + "' is used by ");
            for (int i = 0; i < Math.min(5, users.size()); i++) {
                if (i > 0) reason.append(", ");
                reason.append(users.get(i).path()).append(' ').append(users.get(i).where());
            }
            if (users.size() > 5) reason.append(" and ").append(users.size() - 5).append(" more");
            return reason.append('.').toString();
        }
        delete(path);
        return "";
    }

    /**
     * Переименовывает структуру: файл, {@code x:Name}, типы {@code struct:Имя} и атрибуты {@code Struct} нод.
     */
    private String renameStruct(String path, String newName) {
        sync();
        String oldName = structName(path);
        if (oldName == null) return "The struct document cannot be read.";
        if (oldName.equals(newName)) return "";
        for (Entry entry : entries(Kind.STRUCT)) {
            if (!entry.path().equals(path) && newName.equals(structName(entry.path()))) {
                return "The struct '" + newName + "' already exists.";
            }
        }
        String target = folderOf(path) + fileName(newName, Kind.STRUCT);
        if (!target.equals(path) && files.containsKey(target)) return "'" + target + "' already exists.";

        record("Rename struct " + oldName + " to " + newName);
        for (Entry entry : entries()) {
            if (!entry.kind().document()) continue;
            UiDocument document;
            try {
                document = XamlFormat.INSTANCE.read(text(entry.path()).orElse(""));
            } catch (RuntimeException failure) {
                continue;
            }
            boolean[] changed = {false};
            boolean self = entry.path().equals(path);
            retype(document.root(), oldName, newName, self, changed);
            if (changed[0])
                files.put(entry.path(), XamlFormat.INSTANCE.write(document).getBytes(StandardCharsets.UTF_8));
            sessions.remove(entry.path());
        }
        byte[] data = files.remove(path);
        sessions.remove(path);
        files.put(target, data);
        structureDirty = true;
        changed();
        return "";
    }

    /**
     * Переименовывает поле структуры и обновляет граф каждого компонента проекта: ноды {@code Struct.Make} и
     * {@code Struct.Break} этой структуры (провода и значения по умолчанию на пинах поля) и {@code Struct.With}
     * (атрибут {@code Field}).
     *
     * @param path     путь документа структуры
     * @param oldField прежнее имя поля
     * @param newField новое имя поля
     * @return пустая строка при успехе или причина отказа
     */
    public String renameStructField(String path, String oldField, String newField) {
        if (!files.containsKey(path) || entry(path).kind() != Kind.STRUCT)
            return "'" + path + "' is not a struct document.";
        String struct = structName(path);
        if (struct == null) return "The struct document cannot be read.";
        record("Rename field " + oldField + " to " + newField);
        EditorSession session = session(path);
        if (!dev.sixik.unigui.xaml.struct.StructEdits.renameField(session, oldField, newField)) {
            undoStack.pop(); // правка не состоялась: запись в истории не нужна
            var found = session.diagnostics(EditorSession.Channel.EDIT);
            return found.isEmpty() ? "The field cannot be renamed." : found.get(0).message();
        }
        session.save();
        for (Entry entry : entries()) {
            if (entry.kind() != Kind.COMPONENT && entry.kind() != Kind.SCREEN) continue;
            UiDocument document;
            try {
                document = XamlFormat.INSTANCE.read(text(entry.path()).orElse(""));
            } catch (RuntimeException failure) {
                continue;
            }
            boolean[] changed = {false};
            for (var property : document.root().properties()) {
                if (!(property.value() instanceof UiValue.Elements matchedElements8)) continue;
                if (property.name().local().equals("Graph")) {
                    renameFieldInGraph(matchedElements8.content(), struct, oldField, newField, changed);
                } else if (property.name().local().equals("Functions")) {
                    for (var item : matchedElements8.content()) {
                        if (item instanceof UiNode function) {
                            renameFieldInGraph(function.content(), struct, oldField, newField, changed);
                        }
                    }
                }
            }
            if (changed[0]) {
                files.put(entry.path(), XamlFormat.INSTANCE.write(document).getBytes(StandardCharsets.UTF_8));
                sessions.remove(entry.path());
            }
        }
        structureDirty = true;
        changed();
        return "";
    }

    private String tagOf(String path) {
        try {
            UiDocument document = XamlFormat.INSTANCE.read(text(path).orElse(""));
            for (var property : document.root().properties()) {
                if (property.name().local().equals("Name") && property.owner() == null
                        && property.value() instanceof UiValue.Literal matchedLiteral9) {
                    return matchedLiteral9.text().trim();
                }
            }
            return null;
        } catch (RuntimeException failure) {
            return null;
        }
    }

    private boolean isTagUsedOrDeclared(String tag) {
        for (Entry entry : entries(Kind.COMPONENT)) if (tag.equals(tagOf(entry.path()))) return true;
        return false;
    }

    /**
     * Меняет {@code x:Name} компонента и тег во всех документах проекта.
     */
    private void retag(String componentPath, String oldTag, String newTag) {
        for (Entry entry : entries()) {
            if (!entry.kind().document() || entry.kind() == Kind.STRUCT) continue;
            String text = text(entry.path()).orElse("");
            UiDocument document;
            try {
                document = XamlFormat.INSTANCE.read(text);
            } catch (RuntimeException failure) {
                continue; // документ с синтаксической ошибкой остаётся как есть
            }
            boolean[] changed = {false};
            if (entry.path().equals(componentPath)) {
                for (var property : document.root().properties()) {
                    if (property.name().local().equals("Name") && property.owner() == null
                            && property.value() instanceof dev.sixik.unigui.xaml.UiValue.Literal) {
                        document.root().set(new dev.sixik.unigui.xaml.UiProperty(property.name(), property.owner(),
                                new dev.sixik.unigui.xaml.UiValue.Literal(newTag), property.form(), property.location()));
                        changed[0] = true;
                        break;
                    }
                }
            }
            visit(document.root(), oldTag, newTag, changed);
            if (changed[0])
                files.put(entry.path(), XamlFormat.INSTANCE.write(document).getBytes(StandardCharsets.UTF_8));
            sessions.remove(entry.path());
        }
    }

    /**
     * Ресурсы проекта для выбора в значениях свойств.
     *
     * @return каталог по папкам {@code textures/}, {@code fonts/}, {@code shaders/}
     */
    public dev.sixik.unigui.xaml.edit.ResourceCatalog resources() {
        return folder -> files.keySet().stream().filter(path -> path.startsWith(folder))
                .map(path -> path.substring(folder.length())).toList();
    }

    private void checkFont(Entry entry, String id, String owner, List<Problem> problems) {
        if (!PackFonts.supported(id)) return;
        try {
            if (font(id) == null && dev.sixik.unigui.api.text.Fonts.global().find(id) == null)
                problems.add(new Problem(entry.path(), "Missing font '" + id + "' on " + owner));
        } catch (IllegalArgumentException invalid) {
            problems.add(new Problem(entry.path(), invalid.getMessage()));
        }
    }

    /** Ищет шрифт предпросмотра в текущей версии проекта. */
    public dev.sixik.unigui.api.text.FontFace font(String id) {
        return fonts.find(manifest.id(), id);
    }

    /**
     * Проверяет все документы проекта. Сначала проект ставится в рантайм, чтобы компоненты и структуры видели друг
     * друга, затем каждый документ проходит {@link DocumentValidator}.
     *
     * @return найденные проблемы; пустой список, если проект чист
     */
    public List<Problem> check() {
        sync();
        List<Problem> problems = new ArrayList<>();
        PackInstallation installed = toPack().install();
        try {
            for (String problem : installed.problems()) {
                int colon = problem.indexOf(": ");
                problems.add(colon < 0 ? new Problem("", problem)
                        : new Problem(problem.substring(0, colon), problem.substring(colon + 2)));
            }
            DocumentValidator validator = new DocumentValidator(Xaml.defaultSchema());
            Map<String, List<dev.sixik.unigui.xaml.shader.ShaderParameter>> graphs = new HashMap<>();
            for (Entry entry : entries()) {
                if (isStylePack(entry.path())) {
                    var result = dev.sixik.unigui.api.style.StylePackXml.parseEditor(text(entry.path()).orElseThrow());
                    for (var error : result.diagnostics()) problems.add(new Problem(entry.path(), error.message()));
                    for (var rule : result.pack().styles().values()) {
                        for (var row : rule.style().values().entrySet()) {
                            if (row.getValue().get(dev.sixik.unigui.api.style.StyleKeys.TEXT_FONT) instanceof String fontId)
                                checkFont(entry, fontId, rule.id() + " / " + row.getKey().name(), problems);
                        }
                    }
                    continue;
                }
                if (isShaderGraph(entry.path())) {
                    checkShaderGraph(entry, problems);
                    continue;
                }
                if (entry.kind() != Kind.SCREEN && entry.kind() != Kind.COMPONENT) continue;
                Optional<UiDocument> modScreen = modScreen(entry.path());
                DocumentValidator current = validator;
                if (entry.kind() == Kind.SCREEN) {
                    String path = screenStylePath(entry.path());
                    if (has(path)) {
                        var style = dev.sixik.unigui.api.style.StylePackXml.parseEditor(text(path).orElseThrow());
                        if (style.valid()) current = new DocumentValidator(Xaml.defaultSchema(),
                                dev.sixik.unigui.xaml.load.LoadOptions.DEFAULT.resources(style.pack().resources()));
                    }
                }
                var result = modScreen.isPresent() ? current.validate(modScreen.get())
                        : current.validate(text(entry.path()).orElse(""));
                for (var diagnostic : result.diagnostics()) {
                    problems.add(new Problem(entry.path(), diagnostic.toString()));
                }
                if (result.diagnostics().isEmpty()) checkWidgetResources(entry, graphs, problems);
            }
        } finally {
            installed.close();
        }
        return problems;
    }

    /**
     * Экран мода проверяется так, как его загрузит игра: с членами контракта мода, простое дерево — обёрнутым.
     *
     * @param path путь экрана
     * @return документ для проверки или пусто, если экран не принадлежит моду или не читается
     */
    private Optional<UiDocument> modScreen(String path) {
        var contract = screenContract(path).orElse(null);
        if (contract == null) return Optional.empty();
        try {
            UiNode root = XamlFormat.INSTANCE.read(text(path).orElse("")).root();
            root.library(dev.sixik.unigui.xaml.component.Library.providing(null, contract));
            if (!dev.sixik.unigui.xaml.component.WidgetRoot.isComponent(root)
                    && dev.sixik.unigui.xaml.component.WidgetRoot.canHaveGraph(root)) {
                dev.sixik.unigui.xaml.component.WidgetRoot.wrap(root, "Screen").apply();
            }
            return Optional.of(UiDocument.of(root));
        } catch (RuntimeException unreadable) {
            return Optional.empty();
        }
    }

    /**
     * Проверяет ссылки на файлы шрифтов и параметры шейдеров виджетов.
     */
    private void checkWidgetResources(Entry entry, Map<String, List<dev.sixik.unigui.xaml.shader.ShaderParameter>> graphs,
                                       List<Problem> problems) {
        UiNode root;
        try {
            root = XamlFormat.INSTANCE.read(text(entry.path()).orElse("")).root();
        } catch (RuntimeException unreadable) {
            return;
        }
        java.util.ArrayDeque<UiNode> nodes = new java.util.ArrayDeque<>();
        nodes.add(root);
        while (!nodes.isEmpty()) {
            UiNode node = nodes.poll();
            nodes.addAll(node.children());
            var rich = TextRuns.property(node);
            if (rich != null && rich.value() instanceof UiValue.Elements elements) {
                for (var item : elements.content()) if (item instanceof UiNode run) nodes.add(run);
            }
            String fontId = node.attributeText("font", "").trim();
            checkFont(entry, fontId, node.type().local(), problems);
            String shader = node.attributeText("backgroundShader", "").trim();
            if (shader.isEmpty()) continue;
            List<dev.sixik.unigui.xaml.shader.ShaderParameter> declared = graphs.computeIfAbsent(shader, this::graphParameters);
            if (declared.isEmpty()) continue;
            String widget = node.attributeText("id", node.type().local());
            for (UiProperty property : node.properties()) {
                if (property.owner() == null || !property.owner().local()
                        .equals(dev.sixik.unigui.xaml.schema.ShaderParameterProperties.OWNER)) continue;
                String member = property.name().local();
                var parameter = declared.stream().filter(each -> each.name().equals(member)).findFirst().orElse(null);
                String message = parameter == null
                        ? "'" + member + "' is not a parameter of shader '" + shader + "'."
                        : dev.sixik.unigui.xaml.schema.ShaderParameterProperties.problem(parameter.type(),
                        node.attributeText(property.displayName(), ""));
                if (message != null) {
                    problems.add(new Problem(entry.path(), "'" + widget + "' Shader." + member + ": " + message));
                }
            }
        }
        dev.sixik.unigui.xaml.logic.GraphDefinition graph;
        try {
            graph = dev.sixik.unigui.xaml.logic.GraphEdits.read(root);
        } catch (RuntimeException unreadable) {
            return;
        }
        Map<String, String> targets = new java.util.HashMap<>(); // Widget.Reference -> имя виджета
        for (var node : graph.nodes()) {
            if (node.type().equals("Widget.Reference"))
                targets.put(node.id(), node.attributes().getOrDefault("Target", ""));
        }
        for (var setter : graph.nodes()) {
            if (!setter.type().equals("Widget.SetShaderParameter")) continue;
            String id = setter.id();
            String target = setter.attributes().getOrDefault("Target", "");
            if (target.isEmpty()) {
                target = graph.wires().stream().filter(wire -> wire.toNode().equals(id) && wire.toPort().equals("target"))
                        .map(wire -> targets.getOrDefault(wire.fromNode(), "")).findFirst().orElse("");
            }
            if (target.isEmpty()) continue; // ссылка из переменной: шейдер станет известен при запуске
            String shader = dev.sixik.unigui.xaml.component.WidgetVariables.find(root, target)
                    .map(widget -> widget.attributeText("backgroundShader", "").trim()).orElse("");
            String member = setter.attributes().getOrDefault("Parameter", "");
            String made = setter.attributes().getOrDefault("ShaderType", "");
            String where = "Node '" + id + "' Set Shader " + member + ": ";
            if (shader.isEmpty()) {
                problems.add(new Problem(entry.path(), where + "'" + target + "' has no shader from a shader graph."));
                continue;
            }
            List<dev.sixik.unigui.xaml.shader.ShaderParameter> declared = graphs.computeIfAbsent(shader, this::graphParameters);
            if (declared.isEmpty()) continue; // не граф: о параметрах GLSL-шейдера ничего не известно
            var parameter = declared.stream().filter(each -> each.name().equals(member)).findFirst().orElse(null);
            if (parameter == null) {
                problems.add(new Problem(entry.path(), where + "'" + member + "' is not a parameter of shader '" + shader + "'."));
            } else if (!parameter.type().equals(made)) {
                problems.add(new Problem(entry.path(), where + "the shader has it as " + parameter.type()
                        + " now, not " + made + "; add the node again."));
            }
        }
    }

    private List<dev.sixik.unigui.xaml.shader.ShaderParameter> graphParameters(String shader) {
        String path = dev.sixik.unigui.xaml.pack.PackShaders.graphPath(shader).orElse(null);
        String graph = path == null ? null : text(path).orElse(null);
        if (graph == null) return List.of();
        try {
            UiNode root = XamlFormat.INSTANCE.read(graph).root();
            return dev.sixik.unigui.xaml.shader.ShaderGraphEdits.isShaderGraph(root)
                    ? dev.sixik.unigui.xaml.shader.ShaderGraphEdits.parameters(root) : List.of();
        } catch (RuntimeException unreadable) {
            return List.of();
        }
    }

    private void checkShaderGraph(Entry entry, List<Problem> problems) {
        String id = entry.path().substring(Kind.SHADER.folder().length());
        try {
            UiDocument document = XamlFormat.INSTANCE.read(text(entry.path()).orElse(""));
            for (var problem : dev.sixik.unigui.xaml.shader.ShaderGraphEdits.analyze(id, document.root()).all()) {
                problems.add(new Problem(entry.path(), problem.message()));
            }
        } catch (RuntimeException failure) {
            problems.add(new Problem(entry.path(), String.valueOf(failure.getMessage())));
        }
    }

    /**
     * Схема проекта: типы библиотеки и компоненты самого проекта в их текущем виде, включая несохранённые правки.
     * Компоненты видны только документам проекта и не регистрируются в игре.
     *
     * @return схема; у проекта она одна
     */
    public Schema schema() {
        if (schema == null) {
            schema = Schema.builtIns();
            dev.sixik.unigui.xaml.schema.SchemaContributions.applyTo(schema);
            schema.dynamicTypes(this::componentTypes);
            schema.library(new ProjectLibrary());
        }
        return schema;
    }

    private Object content(String path) {
        EditorSession session = sessions.get(path);
        return session == null ? files.get(path) : session.text();
    }

    /**
     * Перечитывает структуры, если изменилась хоть одна: они могут ссылаться друг на друга. Структура, которая сейчас
     * не читается, остаётся в последнем рабочем виде.
     */
    private void refreshStructs() {
        if (readingStructs) return; // структура ищет другую структуру: берётся то, что уже прочитано
        Map<String, Object> now = new LinkedHashMap<>();
        for (String path : files.keySet()) {
            if (Kind.of(path) == Kind.STRUCT && path.endsWith(".xaml")) now.put(path, content(path));
        }
        boolean same = now.keySet().equals(structContents.keySet());
        for (Map.Entry<String, Object> entry : now.entrySet()) {
            same &= structContents.get(entry.getKey()) == entry.getValue();
        }
        if (same) return;
        structContents.clear();
        structContents.putAll(now);
        Map<String, StructType> previous = new LinkedHashMap<>(structs);
        structs.clear();
        readingStructs = true;
        try {
            List<String> pending = new ArrayList<>(now.keySet());
            boolean progress = true;
            while (progress && !pending.isEmpty()) {
                progress = pending.removeIf(path -> {
                    try {
                        UiDocument document = XamlFormat.INSTANCE.read(text(path).orElse(""));
                        document.root().library(schema.library());
                        structs.put(path, StructType.parse(document));
                        return true;
                    } catch (RuntimeException notYet) {
                        return false;
                    }
                });
            }
            for (String path : pending) if (previous.containsKey(path)) structs.put(path, previous.get(path));
        } finally {
            readingStructs = false;
        }
        componentTypes.replaceAll((path, known) -> new ComponentType(null, known.type(), known.definition()));
        libraryVersion++;
    }

    private List<TypeInfo<?>> componentTypes() {
        refreshStructs();
        List<TypeInfo<?>> types = new ArrayList<>();
        if (componentTypes.keySet().retainAll(files.keySet())) libraryVersion++;
        for (String path : files.keySet()) {
            if (Kind.of(path) != Kind.COMPONENT || !path.endsWith(".xaml")) continue;
            Object content = content(path);
            ComponentType known = componentTypes.get(path);
            // Сравнение ссылок: текст сессии и байты файла заменяются целиком, а не правятся на месте.
            if (known == null || known.content() != content) {
                TypeInfo<?> type = known == null ? null : known.type();
                ComponentDefinition definition = known == null ? null : known.definition();
                try {
                    UiDocument document = XamlFormat.INSTANCE.read(text(path).orElse(""));
                    document.root().library(schema.library());
                    String file = path.substring(Kind.COMPONENT.folder().length(), path.length() - ".xaml".length());
                    definition = ComponentDefinition.parse(manifest.id() + "/" + file, document);
                    type = BUILT_INS.contains(definition.tag()) ? null
                            : dev.sixik.unigui.xaml.component.Components.typeOf(definition, schema);
                } catch (RuntimeException unfinished) {
                    // Недописанный компонент остаётся в последнем рабочем виде: экраны с ним не ломаются.
                }
                known = new ComponentType(content, type, definition);
                libraryVersion++;
                componentTypes.put(path, known);
            }
            if (known.type() != null) types.add(known.type());
        }
        return types;
    }

    /**
     * Ставит проект в рантайм: структуры и компоненты становятся доступны по именам, документы могут создавать
     * экземпляры компонентов проекта. Прежняя установка этого проекта снимается.
     *
     * @return установка; закрывать не обязательно, её заменит следующий вызов
     */
    public PackInstallation install() {
        if (installation != null) installation.close();
        installation = toPack().install();
        return installation;
    }

    /**
     * Снимает установку проекта, если она есть.
     */
    public void uninstall() {
        if (installation != null) installation.close();
        installation = null;
    }

    /**
     * Подписывается на структурные изменения: создание, переименование, удаление, смена паспорта.
     *
     * @param listener вызывается после каждого такого изменения
     */
    public void onChanged(Runnable listener) {
        listeners.add(listener);
    }

    private void changed() {
        for (Runnable listener : List.copyOf(listeners)) listener.run();
    }

    /**
     * Откуда файл проекта по отношению к паку мода с тем же пространством имён ({@link #defaults()}).
     */
    public enum Origin {
        /**
         * Файла в паке мода нет: он свой.
         */
        OWN,
        /**
         * Файл из пака мода и не изменён.
         */
        DEFAULT,
        /**
         * Файл из пака мода, но изменён.
         */
        MODIFIED
    }

    /**
     * Вид файла проекта; определяется папкой.
     */
    public enum Kind {
        /**
         * Экран: корень — виджет.
         */
        SCREEN("screens/"),
        /**
         * Компонент: корень {@code <Component>}.
         */
        COMPONENT("components/"),
        /**
         * Структура данных: корень {@code <Struct>}.
         */
        STRUCT("structs/"),
        /**
         * Текстура и другие бинарные ресурсы.
         */
        TEXTURE("textures/"),
        /**
         * Шейдер интерфейса.
         */
        SHADER("shaders/"),
        /**
         * Любой другой файл.
         */
        OTHER("");

        private final String folder;

        Kind(String folder) {
            this.folder = folder;
        }

        static Kind of(String path) {
            for (Kind kind : values()) {
                if (!kind.folder.isEmpty() && path.startsWith(kind.folder)) return kind;
            }
            return OTHER;
        }

        /**
         * @return папка вида с завершающим {@code /}
         */
        public String folder() {
            return folder;
        }

        /**
         * @return {@code true}, если файлы этого вида — документы XAML
         */
        public boolean document() {
            return this == SCREEN || this == COMPONENT || this == STRUCT;
        }
    }

    /**
     * Итог копирования.
     *
     * @param created пути копий: файлов и папок верхнего уровня, в порядке исходных путей
     * @param reason  пустая строка при успехе или причина отказа
     */
    public record Copied(List<String> created, String reason) {
        public Copied {
            created = List.copyOf(created);
        }

        /**
         * @return {@code true}, если всё скопировано
         */
        public boolean ok() {
            return reason.isEmpty();
        }
    }

    private record ComponentType(Object content, TypeInfo<?> type, ComponentDefinition definition) {
    }

    /**
     * Запись списка файлов.
     *
     * @param path путь внутри проекта
     * @param kind вид
     * @param name имя без папки и расширения
     */
    public record Entry(String path, Kind kind, String name) {
        /**
         * @return {@code true}, если файл открывается как документ: экран, компонент, структура или граф шейдера
         */
        public boolean document() {
            return isDocument(path);
        }
    }

    /**
     * Проблема проекта.
     *
     * @param path    файл
     * @param message описание с позицией, если она известна
     */
    public record Problem(String path, String message) {
    }

    /**
     * Состояние проекта до структурной правки: паспорт и файлы (массивы не меняются на месте, поэтому копируются ссылки).
     */
    private record Snapshot(String label, PackManifest manifest, Map<String, byte[]> files,
                            java.util.Set<String> folders, Map<String, String> colors) {
    }

    /**
     * Итог обновления с диска.
     *
     * @param added     файлы, которых в проекте не было
     * @param changed   файлы, содержимое которых заменено
     * @param removed   файлы, которых на диске больше нет
     * @param conflicts документы с несохранёнными правками, которые на диске тоже изменились: они не тронуты
     */
    public record Refresh(List<String> added, List<String> changed, List<String> removed, List<String> conflicts) {
        /**
         * @return {@code true}, если проект изменился
         */
        public boolean any() {
            return !added.isEmpty() || !changed.isEmpty() || !removed.isEmpty();
        }
    }

    /**
     * Место, где файл используется другим документом.
     *
     * @param path  документ, который ссылается
     * @param where что именно ссылается: тег, тип поля, нода графа, значение свойства
     */
    public record Usage(String path, String where) {
    }

    /**
     * Структуры и виджеты проекта в их текущем виде, с несохранёнными правками.
     */
    private final class ProjectLibrary implements Library {
        @Override
        public Optional<StructType> struct(String name) {
            refreshStructs();
            return structs.values().stream().filter(struct -> struct.name().equals(name)).findFirst();
        }

        @Override
        public List<String> structs() {
            refreshStructs();
            return structs.values().stream().map(StructType::name).toList();
        }

        @Override
        public Optional<ComponentDefinition> component(String name) {
            componentTypes();
            return componentTypes.values().stream().map(ComponentType::definition)
                    .filter(definition -> definition != null && definition.tag().local().equals(name)).findFirst();
        }

        @Override
        public List<String> components() {
            componentTypes();
            return componentTypes.values().stream().map(ComponentType::definition).filter(java.util.Objects::nonNull)
                    .map(definition -> definition.tag().local()).toList();
        }

        @Override
        public long version() {
            componentTypes();
            return libraryVersion;
        }
    }
}

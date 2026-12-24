package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.xaml.edit.GameAssets;
import dev.sixik.unigui.xaml.project.Project;

import java.util.*;

/**
 * Папки обозревателя: слева файлы проекта, рядом ассеты игры. Ключ папки проекта — её путь ({@code components/}), ключ
 * папки игры начинается с {@link #GAME}: {@code game:Textures/minecraft/block/}.
 *
 * <p>Ассетов игры тысячи, поэтому каждый их вид читается, когда его папку впервые открыли.</p>
 */
final class ContentTree {
    /**
     * Корень файлов проекта.
     */
    static final String PROJECT = "";
    /**
     * Корень ассетов игры.
     */
    static final String GAME = "game:";

    /**
     * Папка вида в порядке показа.
     */
    private static final Map<String, GameAssets.Kind> KINDS = new LinkedHashMap<>();

    static {
        KINDS.put(GAME + "Textures/", GameAssets.Kind.TEXTURE);
        KINDS.put(GAME + "Shaders/", GameAssets.Kind.SHADER);
        KINDS.put(GAME + "Entities/", GameAssets.Kind.ENTITY);
        KINDS.put(GAME + "Items/", GameAssets.Kind.ITEM);
    }

    private final Project project;
    private final Map<GameAssets.Kind, GameKind> game = new HashMap<>();
    private Folder files = new Folder();

    ContentTree(Project project) {
        this.project = project;
        refresh();
    }

    private static Folder at(Folder root, String path) {
        Folder folder = root;
        for (String part : path.split("/")) {
            if (!part.isEmpty()) folder = folder.folders.computeIfAbsent(part, ignored -> new Folder());
        }
        return folder;
    }

    private static Folder walk(Folder root, String path) {
        Folder folder = root;
        for (String part : path.split("/")) {
            if (part.isEmpty()) continue;
            folder = folder.folders.get(part);
            if (folder == null) return null;
        }
        return folder;
    }

    private static void sort(Folder folder) {
        folder.items.sort(java.util.Comparator.comparing(Item::title));
        folder.folders.values().forEach(ContentTree::sort);
    }

    /**
     * {@code minecraft:textures/block/stone.png} лежит в {@code minecraft/block/}: папка вида уже названа выше.
     */
    private static String folderOf(String id) {
        int colon = id.indexOf(':');
        String space = colon < 0 ? "" : id.substring(0, colon + 1).replace(':', '/');
        String path = id.substring(colon + 1);
        for (String prefix : List.of("textures/", "shaders/")) {
            if (path.startsWith(prefix)) path = path.substring(prefix.length());
        }
        return space + path.substring(0, path.lastIndexOf('/') + 1);
    }

    private static void search(Folder folder, String query, List<Item> found) {
        for (Item item : folder.items) if (item.matches(query)) found.add(item);
        for (Folder nested : folder.folders.values()) search(nested, query, found);
    }

    /**
     * @return папка, в которой лежит эта; пусто у корней
     */
    static Optional<String> parent(String key) {
        if (key.equals(PROJECT) || key.equals(GAME)) return Optional.empty();
        int slash = key.lastIndexOf('/', key.length() - 2);
        return Optional.of(slash >= 0 ? key.substring(0, slash + 1) : key.startsWith(GAME) ? GAME : PROJECT);
    }

    /**
     * @return название папки для автора
     */
    static String title(String key) {
        return switch (key) {
            case PROJECT -> "Project";
            case GAME -> "Game Assets";
            case "screens/" -> "Scenes";
            case "components/" -> "Widgets";
            case "structs/" -> "Structs";
            case "textures/" -> "Textures";
            case "fonts/" -> "Fonts";
            case "shaders/" -> "Shaders";
            default ->
                    key.substring(Math.max(key.lastIndexOf('/', key.length() - 2), key.indexOf(':')) + 1, key.length() - 1);
        };
    }

    /**
     * Перечитывает файлы проекта.
     */
    void refresh() {
        Folder root = new Folder();
        for (Project.Kind kind : List.of(Project.Kind.SCREEN, Project.Kind.COMPONENT, Project.Kind.STRUCT,
                Project.Kind.SHADER))
            at(root, kind.folder()); // папки документов видны и пустыми: с них начинается проект
        at(root, "fonts/");
        for (String folder : project.folders()) at(root, folder);
        for (Project.Entry entry : project.entries()) {
            String path = entry.path();
            String name = path.substring(path.lastIndexOf('/') + 1);
            Assets.Ref asset = Assets.ofFile(path).orElse(null);
            at(root, path.substring(0, path.lastIndexOf('/') + 1)).items.add(new Item(path,
                    entry.document() || asset != null ? entry.name() : name, entry, asset));
        }
        files = root;
    }

    private Folder find(String key) {
        if (!key.startsWith(GAME)) return walk(files, key);
        for (Map.Entry<String, GameAssets.Kind> kind : KINDS.entrySet()) {
            if (key.startsWith(kind.getKey()))
                return walk(assets(kind.getValue()), key.substring(kind.getKey().length()));
        }
        return null;
    }

    private Folder assets(GameAssets.Kind kind) {
        List<String> ids = GameAssets.current().ids(kind);
        GameKind known = game.get(kind);
        if (known != null && (known.source() == ids || known.source().equals(ids))) return known.root();
        Folder root = new Folder();
        for (String id : ids) {
            Assets.Ref ref = new Assets.Ref(kind, id);
            at(root, folderOf(id)).items.add(new Item("asset." + kind + "." + id, ref.title(), null, ref));
        }
        sort(root);
        game.put(kind, new GameKind(ids, root));
        return root;
    }

    // ------------------------------------------------------------------ чтение

    /**
     * @return {@code true}, если папка есть
     */
    boolean exists(String key) {
        return key.equals(GAME) || find(key) != null;
    }

    /**
     * @return ключи вложенных папок в порядке показа
     */
    List<String> folders(String key) {
        if (key.equals(GAME)) return List.copyOf(KINDS.keySet());
        Folder folder = find(key);
        if (folder == null) return List.of();
        List<String> keys = new ArrayList<>();
        if (key.equals(PROJECT)) {
            for (Project.Kind kind : Project.Kind.values()) {
                String name = kind.folder().replace("/", "");
                if (folder.folders.containsKey(name)) keys.add(kind.folder());
            }
        }
        for (String name : folder.folders.keySet()) if (!keys.contains(key + name + "/")) keys.add(key + name + "/");
        return keys;
    }

    /**
     * @param key   папка
     * @param query строчная запись поиска; с ней находятся и файлы вложенных папок
     * @return файлы папки
     */
    List<Item> items(String key, String query) {
        List<Item> found = new ArrayList<>();
        if (query.isEmpty()) {
            Folder folder = key.equals(GAME) ? null : find(key);
            return folder == null ? List.of() : List.copyOf(folder.items);
        }
        for (String root : key.equals(GAME) ? List.copyOf(KINDS.keySet()) : List.of(key)) {
            Folder folder = find(root);
            if (folder != null) search(folder, query, found);
        }
        return found;
    }

    /**
     * Файл или ассет в папке.
     *
     * @param key   уникальное имя в обозревателе: путь файла или {@code asset.<вид>.<имя>}
     * @param title подпись
     * @param file  файл проекта или {@code null}
     * @param asset ассет, который можно перетащить в поле, или {@code null}
     */
    record Item(String key, String title, Project.Entry file, Assets.Ref asset) {
        private boolean matches(String query) {
            String name = file != null ? file.path() : asset.id();
            return name.toLowerCase(Locale.ROOT).contains(query);
        }
    }

    private static final class Folder {
        private final TreeMap<String, Folder> folders = new TreeMap<>();
        private final List<Item> items = new ArrayList<>();
    }

    /**
     * Ассеты вида и список, по которому они разложены: другой список означает, что ресурсы игры перечитаны.
     */
    private record GameKind(List<String> source, Folder root) {
    }
}

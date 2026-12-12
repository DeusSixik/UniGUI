package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.render.SimpleTextureHandle;
import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.api.render.TextureOptions;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.api.render.shaders.ShaderProviders;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.widgets.dnd.DragPayload;
import dev.sixik.unigui.xaml.edit.GameAssets;
import dev.sixik.unigui.xaml.edit.ImageSize;
import dev.sixik.unigui.xaml.load.XamlTextureResolver;
import dev.sixik.unigui.xaml.pack.PackShaders;
import dev.sixik.unigui.xaml.project.Project;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Всё, что можно поставить в поле ассета: картинки и шейдеры проекта и ассеты игры из {@link GameAssets}. Один источник
 * для Content Browser, инспектора, переменных и предпросмотра, поэтому картинка везде одна и та же.
 *
 * <p>Имя ресурса проекта — путь внутри его папки ({@code icons/sword.png}), имя ассета игры — полный идентификатор
 * с двоеточием ({@code minecraft:textures/item/diamond.png}): по двоеточию они и различаются.</p>
 */
final class Assets {
    /** Тип данных перетаскивания: в {@link DragPayload#data} лежит {@link Ref}. */
    static final String PAYLOAD_TYPE = "unigui.asset";
    private static final String TEXTURES = Project.Kind.TEXTURE.folder();
    private static final String SHADERS = PackShaders.FOLDER;

    /**
     * Один ассет.
     *
     * @param kind вид
     * @param id   имя, которое записывается в документ
     */
    record Ref(GameAssets.Kind kind, String id) {
        /** @return короткое имя без папок и расширения */
        String title() {
            String name = id.substring(Math.max(id.lastIndexOf('/'), id.indexOf(':')) + 1);
            int dot = kind == GameAssets.Kind.TEXTURE || kind == GameAssets.Kind.SHADER ? name.lastIndexOf('.') : -1;
            return dot > 0 ? name.substring(0, dot) : name;
        }

        /** @return данные перетаскивания этого ассета */
        DragPayload payload() {
            return DragPayload.of(id, PAYLOAD_TYPE, title(), this);
        }
    }

    /** Загруженная картинка проекта; другой массив байтов означает, что файл заменили. */
    private record Loaded(byte[] source, TextureHandle texture) {
    }

    /** Источник шейдеров открытого проекта. */
    private record Shared(java.lang.ref.WeakReference<Project> project, PackShaders shaders) {
    }

    private static final List<Shared> SHARED = new java.util.concurrent.CopyOnWriteArrayList<>();

    private final Project project;
    private final Map<String, Loaded> loaded = new HashMap<>();
    /** Имя загруженной картинки — имя из документа: виджет меняет размер и фильтр, называя уже загруженную. */
    private final Map<String, String> names = new HashMap<>();

    /** @param project проект или {@code null}, если открыт один файл */
    Assets(Project project) {
        this.project = project;
    }

    /**
     * @param context контекст редактора
     * @return ассеты открытого проекта, а без проекта — только ассеты игры
     */
    static Assets of(EditorContext context) {
        return context.service(Assets.class).orElseGet(() -> new Assets(null));
    }

    /**
     * @param payload данные перетаскивания
     * @param wanted  вид, который нужен полю
     * @return имя брошенного ассета; пусто, если он полю не подходит
     */
    static Optional<String> dropped(DragPayload payload, GameAssets.Kind wanted) {
        if (!payload.matchesType(PAYLOAD_TYPE) || !(payload.data() instanceof Ref ref)) return Optional.empty();
        if (ref.kind() == wanted) return Optional.of(ref.id());
        // В списке Items лежат и блоки: полю блока подходит предмет с тем же именем.
        boolean block = wanted == GameAssets.Kind.BLOCK && ref.kind() == GameAssets.Kind.ITEM
                && GameAssets.current().ids(GameAssets.Kind.BLOCK).contains(ref.id());
        return block ? Optional.of(ref.id()) : Optional.empty();
    }

    /**
     * @param type тип переменной, параметра или пина
     * @return вид ассета, который хранит значение этого типа
     */
    static Optional<GameAssets.Kind> kindOf(String type) {
        return switch (type == null ? "" : type) {
            case "texture" -> Optional.of(GameAssets.Kind.TEXTURE);
            case "shader" -> Optional.of(GameAssets.Kind.SHADER);
            default -> Optional.empty();
        };
    }

    /** @return тип переменной, в которой хранится ассет этого вида: у предметов и сущностей это их имя */
    static String typeOf(GameAssets.Kind kind) {
        return switch (kind) {
            case TEXTURE -> "texture";
            case SHADER -> "shader";
            default -> "string";
        };
    }

    /** @return название вида в поиске и подсказках */
    static String title(GameAssets.Kind kind) {
        return switch (kind) {
            case TEXTURE -> "texture";
            case SHADER -> "shader";
            case ITEM -> "item";
            case BLOCK -> "block";
            case ENTITY -> "entity";
        };
    }

    static UiIcon icon(GameAssets.Kind kind) {
        return switch (kind) {
            case TEXTURE -> EditorIcons.IMAGE;
            case SHADER -> EditorIcons.SHADER;
            case ENTITY -> EditorIcons.ENTITY;
            default -> EditorIcons.CUBE;
        };
    }

    /**
     * @param path путь файла проекта
     * @return ассет, который лежит в этом файле; пусто для документов и вспомогательных файлов
     */
    static Optional<Ref> ofFile(String path) {
        String name = path.toLowerCase(java.util.Locale.ROOT);
        if (path.startsWith(TEXTURES) && name.endsWith(".png")) {
            return Optional.of(new Ref(GameAssets.Kind.TEXTURE, path.substring(TEXTURES.length())));
        }
        if (path.startsWith(SHADERS) && name.endsWith(".fsh")) {
            return Optional.of(new Ref(GameAssets.Kind.SHADER, path.substring(SHADERS.length())));
        }
        return Optional.empty();
    }

    /** @return ассеты проекта этого вида по алфавиту */
    List<Ref> ofProject(GameAssets.Kind kind) {
        return project == null ? List.of() : project.entries().stream().flatMap(entry -> ofFile(entry.path()).stream())
                .filter(ref -> ref.kind() == kind).toList();
    }

    /** @return ассеты игры этого вида */
    static List<Ref> ofGame(GameAssets.Kind kind) {
        return GameAssets.current().ids(kind).stream().map(id -> new Ref(kind, id)).toList();
    }

    // ------------------------------------------------------------------ картинки

    /**
     * @param id имя картинки
     * @return её настоящий размер; пусто, если картинка не нашлась
     */
    Optional<ImageSize> size(String id) {
        if (id.indexOf(':') < 0) return bytes(id).flatMap(ImageSize::png);
        TextureHandle texture = GameAssets.current().texture(id);
        return texture == null ? Optional.empty() : Optional.of(new ImageSize(texture.width(), texture.height()));
    }

    private Optional<byte[]> bytes(String id) {
        return project == null ? Optional.empty() : project.bytes(TEXTURES + id);
    }

    /**
     * @param id имя картинки
     * @return текстура для предпросмотра или {@code null}
     */
    TextureHandle texture(String id) {
        return id.indexOf(':') < 0 ? load(id, TextureOptions.defaults()) : GameAssets.current().texture(id);
    }

    private TextureHandle load(String id, TextureOptions options) {
        byte[] data = bytes(id).orElse(null);
        if (data == null) return null;
        String key = "unigui:project/" + project.manifest().id() + "/" + Integer.toHexString(options.hashCode()) + "/"
                + id.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");
        names.put(key, id);
        Loaded known = loaded.get(key);
        if (known != null && java.util.Arrays.equals(known.source(), data)) return known.texture();
        TextureHandle texture = GameAssets.current().load(key, data, options);
        loaded.put(key, new Loaded(data, texture));
        return texture;
    }

    /**
     * Отдаёт рендеру шейдеры открытого проекта. Ссылка на проект слабая: закрытый редактор ничего не держит, а его
     * источник снимается сам.
     */
    void shareShaders() {
        if (project == null) return;
        SHARED.removeIf(old -> {
            boolean stale = old.project().get() == null || old.project().get() == project;
            if (stale) ShaderProviders.unregister(old.shaders());
            return stale;
        });
        java.lang.ref.WeakReference<Project> open = new java.lang.ref.WeakReference<>(project);
        Shared shared = new Shared(open, new PackShaders(path -> {
            Project files = open.get();
            return files == null ? null : files.bytes(path).orElse(null);
        }));
        SHARED.add(shared);
        ShaderProviders.register(shared.shaders());
    }

    /**
     * Картинки проекта в предпросмотре: пак ещё не собран, поэтому игра о них не знает.
     *
     * @param next резолвер остальных имён
     * @return резолвер предпросмотра
     */
    XamlTextureResolver resolver(XamlTextureResolver next) {
        return (id, width, height, options) -> {
            String name = names.getOrDefault(id, id);
            TextureHandle texture = name.indexOf(':') < 0 ? load(name, options) : null;
            return texture == null ? next.resolve(name, width, height, options)
                    : new SimpleTextureHandle(texture.id(), width, height, texture.nativeHandle(), options);
        };
    }

    /**
     * @param ref  ассет
     * @param size сторона квадрата
     * @return картинка ассета; она не перехватывает щелчки
     */
    Widget preview(Ref ref, float size) {
        Widget live = switch (ref.kind()) {
            case ITEM, BLOCK, ENTITY -> GameAssets.current().preview(ref.kind(), ref.id(), size);
            default -> null;
        };
        return live == null ? new AssetPreview(this, ref) : live;
    }
}

package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.EditorDocument;
import dev.sixik.unigui.editor.EditorDocuments;
import dev.sixik.unigui.widgets.docking.DockLayoutSnapshot;
import dev.sixik.unigui.widgets.docking.DockLayoutSnapshotCodec;

import java.util.*;

/**
 * Связывает окно проекта с настройками игрока ({@link EditorSettings}): что было открыто и как лежало, то и
 * возвращается при следующем открытии.
 *
 * <ul>
 *     <li>{@code editor.layout.<режим>} — раскладка панелей режима (общая для проектов);</li>
 *     <li>{@code editor.tabs.<пространство>}, {@code editor.tabs.active.<пространство>} — открытые вкладки;</li>
 *     <li>{@code editor.view.<пространство>:<путь>} — режим, окно и масштаб предпросмотра, показанный граф и виды
 *     полотен документа;</li>
 *     <li>{@code editor.content.*} — Content Browser ({@link ContentBrowser#remember}).</li>
 * </ul>
 */
final class EditorState {
    private static final String LAYOUT = "editor.layout.";
    private static final String TABS = "editor.tabs.";
    private static final String ACTIVE = "editor.tabs.active.";
    private static final String VIEW = "editor.view.";

    private EditorState() {
    }

    /**
     * Берёт состояние окна из настроек и с этих пор запоминает его там. Вызывается до открытия первого документа.
     *
     * @param editor   окно проекта
     * @param settings настройки игрока
     */
    static void attach(DocumentEditor editor, EditorSettings settings) {
        EditorContext context = editor.context();
        context.provide(EditorSettings.class, settings);
        var shell = editor.shell();
        for (String name : shell.layoutNames()) {
            String saved = settings.get(LAYOUT + name, null);
            if (saved != null) shell.arrangement(name, DockLayoutSnapshotCodec.decode(saved));
        }
        ContentBrowser content = context.require(ContentBrowser.class);
        content.remember(settings, context);
        String namespace = context.require(dev.sixik.unigui.xaml.project.Project.class).manifest().id();

        Set<String> openViews = new HashSet<>();
        settings.onCollect(context, () -> {
            context.events().post(new Collecting());
            for (Map.Entry<String, DockLayoutSnapshot> entry : shell.arrangements().entrySet()) {
                if (entry.getValue().root() != null) {
                    settings.set(LAYOUT + entry.getKey(), DockLayoutSnapshotCodec.encode(entry.getValue()));
                }
            }
            List<String> tabs = new ArrayList<>();
            Set<String> views = new HashSet<>();
            for (EditorDocument document : context.documents().open()) {
                if (!(document instanceof ProjectDocument project)) continue;
                tabs.add(project.path());
                // Вид ещё не показанного документа берётся из настроек, иначе сбор затёр бы запомненное.
                DocumentView view = context.documents().state(document, DocumentView.class, () -> view(context, document));
                String key = VIEW + namespace + ":" + project.path();
                settings.set(key, encode(view));
                views.add(key);
            }
            settings.set(TABS + namespace, String.join("|", tabs));
            settings.set(ACTIVE + namespace, context.document().filter(ProjectDocument.class::isInstance)
                    .map(document -> ((ProjectDocument) document).path()).orElse(null));
            openViews.clear();
            openViews.addAll(views);
        });
        // Виды закрытых документов не нужны, и файл настроек не растёт без конца. Убираются они только при закрытии
        // окна: пока вкладки открываются по одной, вид ещё не открытой не должен пропасть.
        settings.onRelease(context, () -> settings.retain(VIEW + namespace + ":", openViews));
        context.events().on(EditorContext.DocumentChanged.class, event -> settings.touch());
        context.events().on(EditorDocuments.Changed.class, event -> settings.touch());
        context.events().on(DocumentModes.Changed.class, event -> settings.touch());
        shell.dock().onLayoutChanged(event -> settings.touch());
    }

    /**
     * Открывает вкладки, открытые в прошлый раз; файлов, которых больше нет, пропускает.
     *
     * @param context контекст окна
     * @param open    открывает документ проекта
     * @return {@code true}, если что-то открыто
     */
    static boolean reopen(EditorContext context, java.util.function.Predicate<String> exists,
                          java.util.function.Consumer<String> open) {
        EditorSettings settings = context.service(EditorSettings.class).orElse(null);
        if (settings == null) return false;
        String namespace = context.require(dev.sixik.unigui.xaml.project.Project.class).manifest().id();
        String tabs = settings.get(TABS + namespace, "");
        // Читается до открытия: каждое открытие само записывает текущую вкладку.
        String active = settings.get(ACTIVE + namespace, "");
        boolean any = false;
        for (String path : tabs.split("\\|")) {
            if (path.isEmpty() || !exists.test(path)) continue;
            open.accept(path);
            any = true;
        }
        if (any && exists.test(active)) open.accept(active);
        return any;
    }

    /**
     * Вид документа из настроек, если его запоминали.
     *
     * @param context  контекст окна
     * @param document документ
     * @return вид
     */
    static DocumentView view(EditorContext context, EditorDocument document) {
        DocumentView view = new DocumentView();
        EditorSettings settings = context.service(EditorSettings.class).orElse(null);
        if (settings == null || !(document instanceof ProjectDocument project)) return view;
        String namespace = context.require(dev.sixik.unigui.xaml.project.Project.class).manifest().id();
        String saved = settings.get(VIEW + namespace + ":" + project.path(), null);
        if (saved != null) decode(saved, view);
        return view;
    }

    /**
     * {@code mode=Graph|screen=1920x1080|gui=2|zoom=0|graph=|cam.=x,y,z|cam.Matches=x,y,z}
     */
    static String encode(DocumentView view) {
        List<String> parts = new ArrayList<>();
        if (view.mode != null) parts.add("mode=" + view.mode.name());
        parts.add("screen=" + view.screen);
        parts.add("gui=" + view.guiScale);
        parts.add("ui=" + view.uiScale);
        parts.add("panX=" + view.panX);
        parts.add("panY=" + view.panY);
        parts.add("zoom=" + view.zoom);
        parts.add("graph=" + view.graph);
        for (Map.Entry<String, DocumentView.GraphCamera> camera : new java.util.TreeMap<>(view.cameras).entrySet()) {
            DocumentView.GraphCamera c = camera.getValue();
            parts.add("cam." + camera.getKey() + "=" + c.x() + "," + c.y() + "," + c.zoom());
        }
        return String.join("|", parts);
    }

    private static float finite(String text) {
        float value = Float.parseFloat(text);
        return Float.isFinite(value) ? value : 0.0f;
    }

    static void decode(String text, DocumentView view) {
        for (String part : text.split("\\|")) {
            int eq = part.indexOf('=');
            if (eq < 0) continue;
            String key = part.substring(0, eq);
            String value = part.substring(eq + 1);
            try {
                switch (key) {
                    case "mode" -> view.mode = DocumentModes.Mode.valueOf(value);
                    case "screen" -> view.screen = value;
                    case "gui" -> view.guiScale = Math.max(0, Integer.parseInt(value));
                    case "ui" -> view.uiScale = finite(value);
                    case "panX" -> view.panX = finite(value);
                    case "panY" -> view.panY = finite(value);
                    case "zoom" -> view.zoom = Math.max(0.0f, finite(value));
                    case "graph" -> view.graph = value;
                    default -> {
                        if (!key.startsWith("cam.")) break;
                        String[] xyz = value.split(",");
                        view.cameras.put(key.substring(4), new DocumentView.GraphCamera(Float.parseFloat(xyz[0]),
                                Float.parseFloat(xyz[1]), Float.parseFloat(xyz[2])));
                    }
                }
            } catch (RuntimeException unreadable) {
                // испорченная часть пропускается, остальное вида остаётся
            }
        }
    }

    /**
     * Посылается перед сбором: панели переносят в вид документа то, что держат у себя (камеру полотна).
     */
    record Collecting() {
    }
}

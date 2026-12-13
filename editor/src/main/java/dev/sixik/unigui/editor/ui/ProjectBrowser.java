package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.layout.Justify;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.api.text.TextOverflowMode;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.ScrollView;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.WindowWidget;
import dev.sixik.unigui.xaml.pack.*;
import dev.sixik.unigui.xaml.project.Project;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Окно библиотеки редактора: с него начинается работа. Проекты из {@code projects/} (открыть, убрать), UI модов, для
 * которых проекта ещё нет (настроить), паки из {@code packs/} без проекта (превратить в проект) и примеры.
 *
 * <p>Идентификаторы {@code browser.new}, {@code browser.open.<имя>}, {@code browser.remove.<имя>},
 * {@code browser.customize.<пространство>}, {@code browser.import.<пространство>}, {@code browser.example.<id>},
 * {@code browser.status}, {@code browser.confirm.accept} стабильны для тестов.</p>
 */
public final class ProjectBrowser extends Box {
    private static final float CONFIRM_WIDTH = 360.0f;
    private static final float CONFIRM_HEIGHT = 130.0f;
    private static final WidgetRender BACKGROUND = WidgetRender.of(Box.class, (draw, box) -> {
        RectView b = box.layoutBounds();
        draw.rectFilled(b.x(), b.y(), b.width(), b.height(), EditorStyles.BG_WORKSPACE);
    });
    private static final WidgetRender ROW = WidgetRender.of(HBox.class, (draw, row) -> {
        RectView b = row.layoutBounds();
        draw.roundedRectFilled(b.x(), b.y(), b.width(), b.height(), EditorStyles.RADIUS,
                row.hovered() ? EditorStyles.BG_HEADER_HOVER : EditorStyles.BG_PANEL);
    });
    private final PackLibrary library;
    private final List<Example> examples;
    private final Opener opener;
    private final EditorContext context = new EditorContext();
    private final OverlayLayer overlay = new OverlayLayer();
    private final VBox list = new VBox();
    private final Label status = EditorStyles.caption("");
    /**
     * @param library  библиотека
     * @param examples примеры, которые можно добавить
     * @param opener   открывает выбранный проект
     * @param trailing виджет справа в заголовке (например, кнопка закрытия) или {@code null}
     */
    public ProjectBrowser(PackLibrary library, List<Example> examples, Opener opener, Widget trailing) {
        this.library = library;
        this.examples = List.copyOf(examples);
        this.opener = opener;
        context.provide(OverlayLayer.class, overlay);
        layout(style -> style.sizePercent(100.0f, 100.0f));
        renderer(BACKGROUND);

        VBox page = new VBox();
        page.spacing(8.0f);
        page.layout(style -> style.sizePercent(100.0f, 100.0f).padding(14.0f));

        HBox header = new HBox();
        header.spacing(8.0f);
        header.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).alignItems(Align.CENTER));
        header.addChild(sized(Picture.icon(EditorIcons.LOGO, EditorStyles.INFO_BLUE, 1.0f), 22.0f));
        Label title = new Label("UniGUI Editor — Projects");
        title.color(EditorStyles.TEXT_BOLD);
        title.layout(style -> style.flexGrow(1.0f));
        header.addChild(title);
        ToolButton create = new ToolButton(EditorIcons.PLUS, "New Project", ToolButton.Variant.SOLID);
        create.id("browser.new");
        create.onClick(click -> showCreate());
        header.addChild(create);
        if (trailing != null) header.addChild(trailing);
        page.addChild(header);

        Label hint = EditorStyles.caption("Projects live in " + library.projects() + ". Export puts a pack into "
                + library.packs() + ", the game picks it up at once.");
        hint.wrap(true);
        hint.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f));
        page.addChild(hint);

        list.spacing(2.0f);
        list.layout(style -> style.widthPercent(100.0f).alignItems(Align.STRETCH));
        ScrollView scroll = new ScrollView(list);
        EditorStyles.styleScroll(scroll);
        scroll.id("browser.list");
        scroll.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f).flexShrink(1.0f).height(10.0f).minHeight(0.0f));
        page.addChild(scroll);

        status.id("browser.status");
        status.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f));
        page.addChild(status);
        page.applyQueuedMutations();

        overlay.content(page);
        overlay.layout(style -> style.sizePercent(100.0f, 100.0f));
        addChild(overlay);
        applyQueuedMutations();
        refresh();
    }

    private static Widget sized(Picture picture, float size) {
        picture.layout(style -> style.size(size, size).flexShrink(0.0f));
        return picture;
    }

    private static String describe(PackManifest manifest) {
        StringBuilder text = new StringBuilder(manifest.id()).append(" · v").append(manifest.version());
        if (!manifest.name().isBlank()) text.append(" · ").append(manifest.name());
        if (!manifest.description().isBlank()) text.append(" — ").append(manifest.description());
        return text.toString();
    }

    private static Widget empty(String text) {
        Label label = EditorStyles.caption(text);
        label.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).margin(2.0f, 0.0f, 2.0f, 8.0f));
        return label;
    }

    private static Widget row(UiIcon icon, dev.sixik.unigui.api.math.ColorView color, String title, String subtitle,
                              Widget... actions) {
        HBox row = new HBox();
        row.spacing(10.0f);
        row.layout(style -> style.widthPercent(100.0f).height(44.0f).flexShrink(0.0f).alignItems(Align.CENTER)
                .padding(4.0f, 10.0f, 4.0f, 10.0f));
        row.renderer(ROW);
        row.addChild(sized(Picture.icon(icon, color, 0.8f), 26.0f));
        VBox text = new VBox();
        text.spacing(2.0f);
        text.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).justifyContent(Justify.CENTER));
        Label name = new Label(title);
        name.color(EditorStyles.TEXT_BOLD);
        name.wrap(false);
        name.overflowMode(TextOverflowMode.ELLIPSIS);
        name.layout(style -> style.widthPercent(100.0f));
        Label line = EditorStyles.caption(subtitle);
        line.wrap(false);
        line.overflowMode(TextOverflowMode.ELLIPSIS);
        line.layout(style -> style.widthPercent(100.0f));
        text.addChild(name);
        text.addChild(line);
        row.addChild(text);
        for (Widget action : actions) row.addChild(action);
        row.applyQueuedMutations();
        return row;
    }

    private static ToolButton button(String id, String text, ToolButton.Variant variant, Runnable action) {
        ToolButton button = new ToolButton(null, text, variant);
        button.id(id);
        button.layout(style -> style.flexShrink(0.0f));
        button.onClick(click -> action.run());
        return button;
    }

    /**
     * @return контекст окна: в нём слой окон поверх списка
     */
    EditorContext context() {
        return context;
    }

    /**
     * @return текст строки состояния; нужен тестам
     */
    public String statusText() {
        return status.text();
    }

    /**
     * Показывает сообщение об ошибке под списком.
     *
     * @param text сообщение
     */
    public void failed(String text) {
        status.text(text);
        status.color(EditorStyles.ERROR_RED);
    }

    /**
     * Перечитывает библиотеку и строит список заново.
     */
    public void refresh() {
        list.clearChildren();
        List<String> names = library.projectNames();

        section("PROJECTS");
        if (names.isEmpty()) list.addChild(empty("No projects yet: create one or customize the UI of a mod."));
        for (String name : names) list.addChild(projectRow(name));

        List<Widget> mods = new ArrayList<>();
        for (ModPacks.Found found : UiPacks.modPacks()) {
            AssetPack pack = found.pack();
            if (names.contains(pack.namespace())) continue;
            mods.add(row(EditorIcons.CUBE, EditorStyles.CUBE_BLUE_TOP, pack.manifest().name().isBlank()
                            ? pack.namespace() : pack.manifest().name(),
                    pack.namespace() + " · " + pack.screens().size() + " screens · from " + found.source(),
                    button("browser.customize." + pack.namespace(), "Customize", ToolButton.Variant.SOLID,
                            () -> customize(pack))));
        }
        if (!mods.isEmpty()) {
            section("UI OF MODS");
            mods.forEach(list::addChild);
        }

        List<Widget> packs = new ArrayList<>();
        for (PackLibrary.Found found : library.scan()) {
            if (!found.ok() || names.contains(found.manifest().id())) continue;
            packs.add(row(EditorIcons.EXPORT, EditorStyles.TEXT_LABEL, found.file().getFileName().toString(),
                    describe(found.manifest()),
                    button("browser.import." + found.manifest().id(), "Import", ToolButton.Variant.SOLID,
                            () -> importPack(found))));
        }
        if (!packs.isEmpty()) {
            section("PACKS WITHOUT A PROJECT");
            packs.forEach(list::addChild);
        }

        List<Widget> samples = new ArrayList<>();
        for (Example example : examples) {
            if (names.contains(example.id())) continue;
            samples.add(row(EditorIcons.INFO, EditorStyles.PLAY_GREEN, example.title(), example.description(),
                    button("browser.example." + example.id(), "Add", ToolButton.Variant.SOLID, () -> addExample(example))));
        }
        if (!samples.isEmpty()) {
            section("EXAMPLES");
            samples.forEach(list::addChild);
        }
        list.applyQueuedMutations();
    }

    private Widget projectRow(String name) {
        String subtitle;
        UiIcon icon = EditorIcons.PROJECT;
        try {
            PackManifest manifest = PackManifest.parse(Files.readString(library.projects().resolve(name)
                    .resolve(PackManifest.FILE)));
            subtitle = describe(manifest);
            boolean mod = UiPacks.modPacks().stream().anyMatch(found -> found.pack().namespace().equals(manifest.id()));
            if (mod) subtitle += " · on top of the mod's UI";
        } catch (IOException | RuntimeException unreadable) {
            subtitle = "Cannot read " + PackManifest.FILE + ": " + unreadable.getMessage();
            icon = EditorIcons.ERROR;
        }
        return row(icon, EditorStyles.INFO_BLUE, name, subtitle,
                button("browser.remove." + name, "Remove", ToolButton.Variant.GHOST, () -> confirmRemove(name)),
                button("browser.open." + name, "Open", ToolButton.Variant.SOLID, () -> open(name)));
    }

    private void section(String title) {
        Label label = new Label(title);
        label.color(EditorStyles.TEXT_LABEL);
        label.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).margin(10.0f, 0.0f, 4.0f, 2.0f));
        list.addChild(label);
    }

    /**
     * Открывает проект библиотеки.
     *
     * @param name имя папки проекта
     * @return {@code true}, если проект открыт
     */
    public boolean open(String name) {
        try {
            opener.open(library.openProject(name), library.projects().resolve(name));
            return true;
        } catch (IOException | RuntimeException failure) {
            failed("Cannot open the project " + name + ": " + failure.getMessage());
            return false;
        }
    }

    private void showCreate() {
        PackSettings.open(context, "New Project", "Create", new PackManifest("my_ui", "1.0", "My UI", ""), manifest -> {
            if (library.projectNames().contains(manifest.id()))
                return "The project '" + manifest.id() + "' already exists.";
            try {
                Project created = library.createProject(manifest);
                opener.open(created, library.projects().resolve(manifest.id()));
                return "";
            } catch (IOException failure) {
                return "Cannot create the project: " + failure.getMessage();
            }
        });
    }

    // ------------------------------------------------------------------ действия

    private void customize(AssetPack pack) {
        try {
            opener.open(library.customize(pack), library.projects().resolve(pack.namespace()));
        } catch (IOException | RuntimeException failure) {
            failed("Cannot customize " + pack.namespace() + ": " + failure.getMessage());
        }
    }

    private void importPack(PackLibrary.Found found) {
        try {
            opener.open(library.importPack(found.file()), library.projects().resolve(found.manifest().id()));
        } catch (IOException | RuntimeException failure) {
            failed("Cannot import " + found.file().getFileName() + ": " + failure.getMessage());
        }
    }

    private void addExample(Example example) {
        try {
            Project project = library.addProject(example.project().get());
            opener.open(project, library.projects().resolve(project.manifest().id()));
        } catch (IOException | RuntimeException failure) {
            failed("Cannot add the example " + example.title() + ": " + failure.getMessage());
        }
    }

    private void confirmRemove(String name) {
        VBox body = new VBox();
        body.spacing(6.0f);
        body.layout(style -> style.sizePercent(100.0f, 100.0f));
        Label text = EditorStyles.label("Remove the project '" + name + "' from the library? Its folder moves to "
                + library.projects().getParent().resolve("trash") + "; the exported pack stays.");
        text.wrap(true);
        text.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f));
        HBox buttons = new HBox();
        buttons.spacing(6.0f);
        buttons.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).alignItems(Align.CENTER)
                .justifyContent(Justify.END));
        WindowWidget window = new WindowWidget("Remove Project", body).dockable(false).fixedModal(true)
                .resizable(false).closeButtonVisible(false);
        Runnable close = () -> {
            window.close();
            overlay.removeOverlay(window);
        };
        buttons.addChild(button("browser.confirm.cancel", "Cancel", ToolButton.Variant.GHOST, close));
        buttons.addChild(button("browser.confirm.accept", "Remove", ToolButton.Variant.SOLID, () -> {
            close.run();
            remove(name);
        }));
        body.addChild(text);
        body.addChild(buttons);
        body.applyQueuedMutations();
        window.id("browser.confirm");
        window.layout(style -> style.size(CONFIRM_WIDTH, CONFIRM_HEIGHT));
        window.background().set(EditorStyles.BG_WINDOW);
        overlay.addOverlay(window);
        overlay.applyQueuedMutations();
        window.openModal();
        RectView area = overlay.layoutBounds();
        window.position(Math.max(0.0f, (area.width() - CONFIRM_WIDTH) * 0.5f),
                Math.max(0.0f, (area.height() - CONFIRM_HEIGHT) * 0.4f));
    }

    private void remove(String name) {
        try {
            Path moved = library.removeProject(name);
            refresh();
            status.text("Removed " + name + ": the folder is in " + moved);
            status.color(EditorStyles.TEXT_LABEL);
        } catch (IOException | RuntimeException failure) {
            failed("Cannot remove " + name + ": " + failure.getMessage());
        }
    }

    /**
     * Открывает проект библиотеки в редакторе.
     */
    @FunctionalInterface
    public interface Opener {
        /**
         * @param project проект
         * @param folder  его папка в {@code projects/}
         */
        void open(Project project, Path folder);
    }

    /**
     * Пример, который можно добавить в библиотеку.
     *
     * @param id          пространство имён проекта примера
     * @param title       название
     * @param description одна строка о том, что в нём
     * @param project     создаёт проект примера
     */
    public record Example(String id, String title, String description, Supplier<Project> project) {
    }
}

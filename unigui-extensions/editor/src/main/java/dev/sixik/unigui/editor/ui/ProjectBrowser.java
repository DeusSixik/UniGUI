package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.layout.Justify;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.api.text.TextOverflowMode;
import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editor.style.FlatField;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.containers.GridBox;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.ScrollView;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.WindowWidget;
import dev.sixik.unigui.widgets.interaction.TextInput;
import dev.sixik.unigui.widgets.navigation.ExpandablePanel;
import dev.sixik.unigui.xaml.component.UiContract;
import dev.sixik.unigui.xaml.pack.*;
import dev.sixik.unigui.xaml.project.Project;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
    private static final WidgetRender CARD = WidgetRender.of(VBox.class, (draw, card) -> {
        RectView b = card.layoutBounds();
        draw.roundedRectFilled(b.x(), b.y(), b.width(), b.height(), EditorStyles.RADIUS, EditorStyles.BG_PANEL);
        draw.roundedRectStroke(b.x(), b.y(), b.width(), b.height(), EditorStyles.RADIUS, EditorStyles.BORDER_SUBTLE, 1.0f);
    });
    private static final WidgetRender PREVIEW = WidgetRender.of(HBox.class, (draw, preview) -> {
        RectView b = preview.layoutBounds();
        draw.rectFilled(b.x(), b.y(), b.width(), b.height(), EditorStyles.BG_HEADER);
    });
    private final PackLibrary library;
    private final List<Example> examples;
    private final Opener opener;
    private final EditorContext context = new EditorContext();
    private final OverlayLayer overlay = new OverlayLayer();
    private final VBox list = new VBox();
    private final Label status = EditorStyles.caption("");
    private final TextInput search = new TextInput("");
    private final Map<String, Boolean> expandedSections = new LinkedHashMap<>();
    private String query = "";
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
        ToolButton importPack = new ToolButton(EditorIcons.DOWNLOAD, "Import Pack…", ToolButton.Variant.GHOST);
        importPack.id("browser.import.external");
        importPack.onClick(click -> showImportPath());
        header.addChild(importPack);
        if (trailing != null) header.addChild(trailing);
        page.addChild(header);

        Label hint = EditorStyles.caption("Projects live in " + library.projects() + ". Export puts a pack into "
                + library.packs() + ", the game picks it up at once.");
        hint.wrap(true);
        hint.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f));
        page.addChild(hint);

        search.id("browser.search");
        search.placeholder("Search projects, mods and packs…");
        search.themeEnabled(false).backgroundVisible(true).borderVisible(true).borderWidth(1).radius(3);
        search.background().set(EditorStyles.BG_INPUT);
        search.borderColor().set(EditorStyles.BORDER_INPUT);
        search.textColor().set(EditorStyles.TEXT_PRIMARY);
        search.textPaddingX(7.0f);
        search.layout(style -> style.widthPercent(100.0f).height(EditorStyles.ROW_HEIGHT + 4.0f).flexShrink(0.0f));
        search.onTextChanged(event -> {
            query = event.newText().trim().toLowerCase(java.util.Locale.ROOT);
            refresh();
        });
        page.addChild(search);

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

        GridBox projectCards = grid("browser.grid.projects");
        int projectCount = 0;
        for (String name : names) {
            PackManifest manifest = readManifest(name);
            String description = manifest == null ? "Unreadable project" : describe(manifest);
            if (manifest != null && UiPacks.modPacks().stream()
                    .anyMatch(found -> found.pack().namespace().equals(manifest.id()))) {
                description += " · customized mod UI";
            }
            if (!matches(name, description)) continue;
            Widget remove = button("browser.remove." + name, "Remove", ToolButton.Variant.GHOST,
                    () -> confirmRemove(name));
            Widget open = button("browser.open." + name, "Open", ToolButton.Variant.SOLID, () -> open(name));
            projectCards.addChild(card(name, description, EditorIcons.PROJECT, EditorStyles.INFO_BLUE,
                    "browser.card.project." + name, open, remove));
            projectCount++;
        }
        if (projectCount == 0 && query.isEmpty()) projectCards.addChild(empty("No projects yet. Create one or customize a mod's UI."));
        if (projectCount > 0 || query.isEmpty()) addSection("projects", "Projects", true, projectCards);

        VBox modCards = new VBox();
        modCards.spacing(8.0f);
        modCards.layout(style -> style.widthPercent(100.0f).alignItems(Align.STRETCH));
        int modCount = 0;
        for (ModPacks.Found found : UiPacks.modPacks()) {
            AssetPack pack = found.pack();
            if (names.contains(pack.namespace())) continue;
            String displayName = pack.manifest().name().isBlank() ? pack.namespace() : pack.manifest().name();
            List<UiContract> contracts = UiMods.contracts().stream()
                    .filter(contract -> contract.namespace().equals(pack.namespace())).toList();
            boolean packMatches = matches(pack.namespace(), displayName, pack.manifest().description(), found.source());
            boolean contractMatches = contracts.stream().anyMatch(contract -> matches(contract.id(), contract.group(),
                    contract.description()));
            if (!packMatches && !contractMatches) continue;

            ExpandablePanel mod = panel("browser.mod." + pack.namespace(),
                    pack.namespace() + " · " + displayName, false);
            if (contracts.isEmpty()) {
                GridBox cards = grid("browser.grid.mod." + pack.namespace());
                cards.addChild(card(displayName, pack.manifest().description().isBlank()
                                ? pack.screens().size() + " screens · " + found.source()
                                : pack.manifest().description(),
                        EditorIcons.CUBE, EditorStyles.CUBE_BLUE_TOP, "browser.card.mod." + pack.namespace(),
                        button("browser.customize." + pack.namespace(), "Customize UI", ToolButton.Variant.SOLID,
                                () -> customize(pack))));
                mod.addContent(cards);
            } else {
                Map<String, List<UiContract>> grouped = new LinkedHashMap<>();
                for (UiContract contract : contracts) {
                    if (!packMatches && !matches(contract.id(), contract.group(), contract.description())) continue;
                    grouped.computeIfAbsent(contract.group(), ignored -> new ArrayList<>()).add(contract);
                }
                for (Map.Entry<String, List<UiContract>> entry : grouped.entrySet()) {
                    ExpandablePanel subgroup = panel("browser.mod." + pack.namespace() + ".group." + entry.getKey(),
                            entry.getKey(), true);
                    GridBox cards = grid("browser.grid.mod." + pack.namespace() + "." + entry.getKey());
                    for (UiContract contract : entry.getValue()) {
                        String title = contract.id().substring(contract.id().indexOf(':') + 1);
                        String description = contract.description().isBlank()
                                ? "UI screen · " + pack.manifest().name() : contract.description();
                        cards.addChild(card(title, description, EditorIcons.CUBE, EditorStyles.CUBE_BLUE_TOP,
                                "browser.card.contract." + contract.id(),
                        button("browser.customize." + pack.namespace() + (entry.getValue().get(0) == contract
                                        ? "" : "." + title), "Customize UI",
                                        ToolButton.Variant.SOLID, () -> customize(pack))));
                    }
                    subgroup.addContent(cards);
                    mod.addContent(subgroup);
                }
            }
            modCards.addChild(mod);
            modCount++;
        }
        if (modCount == 0 && query.isEmpty()) modCards.addChild(empty("No mods provide a UI pack."));
        if (modCount > 0 || query.isEmpty()) addSection("mods", "UI of Mods", true, modCards);

        GridBox packCards = grid("browser.grid.packs");
        int packCount = 0;
        for (PackLibrary.Found found : library.scan()) {
            if (!found.ok() || names.contains(found.manifest().id())) continue;
            String name = found.file().getFileName().toString();
            String description = describe(found.manifest());
            if (!matches(name, description, found.file().toString())) continue;
            packCards.addChild(card(name, description, EditorIcons.CUBE, EditorStyles.CUBE_BLUE_TOP,
                    "browser.card.pack." + found.manifest().id(),
                    button("browser.import." + found.manifest().id(), "Import", ToolButton.Variant.SOLID,
                            () -> importPack(found))));
            packCount++;
        }
        if (packCount == 0 && query.isEmpty()) packCards.addChild(empty("No packs in " + library.packs()
                + ". Use Import Pack to select a ZIP anywhere on your computer."));
        if (packCount > 0 || query.isEmpty())
            addSection("packs", "Packs Ready to Import · " + packCount, true, packCards);

        GridBox exampleCards = grid("browser.grid.examples");
        int exampleCount = 0;
        for (Example example : examples) {
            if (names.contains(example.id()) || !matches(example.id(), example.title(), example.description())) continue;
            exampleCards.addChild(card(example.title(), example.description(), EditorIcons.INFO, EditorStyles.PLAY_GREEN,
                    "browser.card.example." + example.id(),
                    button("browser.example." + example.id(), "Add Example", ToolButton.Variant.SOLID,
                            () -> addExample(example))));
            exampleCount++;
        }
        if (exampleCount == 0 && query.isEmpty()) exampleCards.addChild(empty("All examples are already in your projects."));
        if (exampleCount > 0 || query.isEmpty()) addSection("examples", "Examples", true, exampleCards);

        if (!query.isEmpty() && projectCount == 0 && modCount == 0 && packCount == 0 && exampleCount == 0)
            list.addChild(empty("No projects, mods, packs or examples match your search."));
        list.applyQueuedMutations();
    }

    private PackManifest readManifest(String name) {
        try {
            return PackManifest.parse(Files.readString(library.projects().resolve(name).resolve(PackManifest.FILE)));
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    private String projectSearchText(String name) {
        try {
            return describe(PackManifest.parse(Files.readString(library.projects().resolve(name)
                    .resolve(PackManifest.FILE))));
        } catch (IOException | RuntimeException ignored) {
            return "";
        }
    }

    private boolean matches(String... values) {
        if (query.isEmpty()) return true;
        for (String value : values) {
            if (value != null && value.toLowerCase(java.util.Locale.ROOT).contains(query)) return true;
        }
        return false;
    }

    private GridBox grid(String id) {
        GridBox grid = new GridBox().minColumnWidth(230.0f).maxColumns(6).spacing(10.0f);
        grid.id(id);
        grid.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f));
        return grid;
    }

    private Widget card(String title, String description, UiIcon icon,
                        dev.sixik.unigui.api.math.ColorView color, String id, Widget... actions) {
        VBox card = new VBox();
        card.id(id);
        card.spacing(0.0f);
        card.layout(style -> style.widthPercent(100.0f).height(280.0f).flexShrink(0.0f));
        card.renderer(CARD);

        HBox preview = new HBox();
        preview.layout(style -> style.widthPercent(100.0f).height(118.0f).flexShrink(0.0f)
                .alignItems(Align.CENTER).justifyContent(Justify.CENTER));
        preview.renderer(PREVIEW);
        preview.addChild(sized(Picture.icon(icon, color, 1.0f), 70.0f));
        card.addChild(preview);

        VBox details = new VBox();
        details.spacing(5.0f);
        details.layout(style -> style.widthPercent(100.0f).height(108.0f).flexShrink(0.0f).padding(10.0f));
        Label name = new Label(title);
        name.color(EditorStyles.TEXT_BOLD);
        name.wrap(false);
        name.overflowMode(TextOverflowMode.ELLIPSIS);
        name.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f));
        Label summary = EditorStyles.caption(description);
        summary.wrap(true);
        summary.overflowMode(TextOverflowMode.ELLIPSIS);
        summary.layout(style -> style.widthPercent(100.0f).height(52.0f).flexShrink(0.0f));
        details.addChild(name);
        details.addChild(summary);
        card.addChild(details);

        HBox footer = new HBox();
        footer.spacing(6.0f);
        footer.layout(style -> style.widthPercent(100.0f).height(48.0f).flexShrink(0.0f).padding(6.0f, 8.0f)
                .alignItems(Align.CENTER).justifyContent(Justify.START));
        card.addChild(EditorStyles.separatorLine());
        HBox actionRow = new HBox();
        actionRow.spacing(6.0f);
        actionRow.layout(style -> style.widthPercent(100.0f).alignItems(Align.CENTER).justifyContent(Justify.START));
        for (Widget action : actions) actionRow.addChild(action);
        footer.addChild(actionRow);
        card.addChild(footer);
        card.applyQueuedMutations();
        return card;
    }

    private ExpandablePanel panel(String key, String title, boolean expandedByDefault) {
        ExpandablePanel panel = new ExpandablePanel(title);
        panel.id(key);
        panel.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f));
        panel.contentHost().layout(style -> style.widthPercent(100.0f).flexShrink(0.0f));
        panel.headerButton().themeEnabled(false);
        panel.headerButton().backgroundVisible(true);
        panel.headerButton().background().set(EditorStyles.BG_HEADER);
        panel.headerButton().hoverBackground().set(EditorStyles.BG_HEADER_HOVER);
        panel.headerButton().pressedBackground().set(EditorStyles.BG_PANEL);
        panel.headerButton().layout(style -> style.widthPercent(100.0f).height(EditorStyles.ROW_HEIGHT + 4.0f)
                .flexGrow(0.0f).flexShrink(0.0f));
        panel.headerButton().borderVisible(true);
        panel.headerButton().borderColor().set(EditorStyles.BORDER_SUBTLE);
        panel.headerButton().textColor().set(EditorStyles.TEXT_PRIMARY);
        panel.headerButton().textPaddingX(8.0f);
        panel.headerButton().id(key + ".header");
        panel.silentExpanded(expandedSections.getOrDefault(key, expandedByDefault));
        panel.onExpandedChanged(event -> expandedSections.put(key, event.newValue()));
        return panel;
    }

    private void addSection(String key, String title, boolean expandedByDefault, Widget content) {
        ExpandablePanel panel = panel("browser.section." + key, title, expandedByDefault);
        panel.addContent(content);
        list.addChild(panel);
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

    private void showImportPath() {
        VBox body = new VBox();
        body.spacing(7.0f);
        body.layout(style -> style.sizePercent(100.0f, 100.0f));
        Label hint = EditorStyles.caption("Paste the path to a UI pack ZIP. The pack will be copied into your project library.");
        hint.wrap(true);
        hint.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f));
        FlatField path = new FlatField("", ignored -> { }).boxed();
        path.id("browser.import.path");
        path.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f));
        Label problem = EditorStyles.caption("");
        problem.id("browser.import.path.problem");
        problem.color(EditorStyles.ERROR_RED);
        problem.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f));

        WindowWidget window = new WindowWidget("Import UI Pack", body).dockable(false).fixedModal(true)
                .resizable(false).closeButtonVisible(false);
        Runnable close = () -> {
            window.close();
            overlay.removeOverlay(window);
        };
        Runnable importPath = () -> {
            String value = path.text().trim();
            if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\""))
                value = value.substring(1, value.length() - 1);
            if (value.isEmpty()) {
                problem.text("Enter the path to a ZIP file.");
                return;
            }
            try {
                Path source = Path.of(value);
                Project imported = library.importPack(source);
                close.run();
                opener.open(imported, library.projects().resolve(imported.manifest().id()));
            } catch (IOException | RuntimeException failure) {
                problem.text("Cannot import pack: " + failure.getMessage());
            }
        };
        path.on(KeyPressedEvent.TYPE, event -> {
            if (event.keyCode() == KeyCodes.ENTER || event.keyCode() == KeyCodes.KEYPAD_ENTER) importPath.run();
            if (event.keyCode() == KeyCodes.ESCAPE) close.run();
        });
        HBox buttons = new HBox();
        buttons.spacing(6.0f);
        buttons.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).alignItems(Align.CENTER)
                .justifyContent(Justify.END));
        buttons.addChild(button("browser.import.path.cancel", "Cancel", ToolButton.Variant.GHOST, close));
        buttons.addChild(button("browser.import.path.accept", "Import", ToolButton.Variant.SOLID, importPath));
        body.addChild(hint);
        body.addChild(path);
        body.addChild(problem);
        body.addChild(buttons);
        body.applyQueuedMutations();
        window.id("browser.import.path.dialog");
        window.layout(style -> style.size(460.0f, 170.0f));
        window.background().set(EditorStyles.BG_WINDOW);
        overlay.addOverlay(window);
        overlay.applyQueuedMutations();
        window.openModal();
        RectView area = overlay.layoutBounds();
        window.position(Math.max(0.0f, (area.width() - 460.0f) * 0.5f),
                Math.max(0.0f, (area.height() - 170.0f) * 0.4f));
        path.beginEdit();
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

package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.xaml.pack.PackLibrary;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Проекты библиотеки в одном редакторе: у каждого свой пак со своим пространством имён. Новый проект, открыть другой,
 * превратить готовый пак из {@code packs/} в проект. Перед переходом текущий проект сохраняется.
 *
 * <p>Сам редактор проект не меняет: его пересобирает тот, кто его показал ({@link UiEditor.ProjectOpener}).</p>
 */
final class ProjectSwitcher {
    private final PackLibrary library;
    private final java.nio.file.Path currentFolder;
    private final UiEditor.ProjectOpener opener;
    private final Runnable saveCurrent;
    private final Consumer<String> failed;

    ProjectSwitcher(PackLibrary library, java.nio.file.Path currentFolder, UiEditor.ProjectOpener opener,
                    Runnable saveCurrent, Consumer<String> failed) {
        this.library = library;
        this.currentFolder = currentFolder;
        this.opener = opener;
        this.saveCurrent = saveCurrent;
        this.failed = failed;
    }

    /**
     * @return пункты «открыть проект»: проекты библиотеки, затем паки без проекта
     */
    List<ContextMenus.Entry> entries() {
        List<ContextMenus.Entry> entries = new ArrayList<>();
        List<String> names = library.projectNames();
        String open = currentFolder.getFileName().toString();
        for (String name : names) {
            boolean here = name.equals(open);
            entries.add(ContextMenus.Entry.of((here ? "• " : "") + name, !here, () -> open(name)));
        }
        if (names.isEmpty()) entries.add(ContextMenus.Entry.of("No projects yet", false, () -> {
        }));
        List<ContextMenus.Entry> imports = new ArrayList<>();
        for (PackLibrary.Found found : library.scan()) {
            if (!found.ok() || names.contains(found.manifest().id())) continue;
            imports.add(ContextMenus.Entry.of("Import " + found.file().getFileName() + " (" + found.manifest().id() + ")",
                    () -> importPack(found)));
        }
        // UI модов, для которых ещё нет проекта: проект ляжет поверх пака мода.
        for (dev.sixik.unigui.xaml.pack.ModPacks.Found found : dev.sixik.unigui.xaml.pack.UiPacks.modPacks()) {
            String namespace = found.pack().namespace();
            if (names.contains(namespace)) continue;
            imports.add(ContextMenus.Entry.of("Customize UI of " + namespace, () -> customize(found.pack())));
        }
        if (!imports.isEmpty()) {
            entries.add(ContextMenus.Entry.separator());
            entries.addAll(imports);
        }
        return entries;
    }

    /**
     * Показывает список проектов посреди окна.
     */
    void showOpen(EditorContext context) {
        RectView window = context.require(OverlayLayer.class).layoutBounds();
        ContextMenus.open(context, window.x() + window.width() * 0.4f, window.y() + window.height() * 0.25f, entries());
    }

    /**
     * Спрашивает паспорт нового пака и открывает созданный проект.
     */
    void showCreate(EditorContext context) {
        PackSettings.open(context, "New Project", "Create", new PackManifest("my_ui", "1.0", "My UI", ""), manifest -> {
            if (library.projectNames().contains(manifest.id()))
                return "The project '" + manifest.id() + "' already exists.";
            try {
                Project created = library.createProject(manifest);
                switchTo(created, manifest.id());
                return "";
            } catch (IOException failure) {
                return "Cannot create the project: " + failure.getMessage();
            }
        });
    }

    void open(String name) {
        try {
            switchTo(library.openProject(name), name);
        } catch (IOException | RuntimeException failure) {
            failed.accept("Cannot open the project " + name + ": " + failure.getMessage());
        }
    }

    private void importPack(PackLibrary.Found found) {
        try {
            switchTo(library.importPack(found.file()), found.manifest().id());
        } catch (IOException | RuntimeException failure) {
            failed.accept("Cannot import " + found.file().getFileName() + ": " + failure.getMessage());
        }
    }

    private void customize(dev.sixik.unigui.xaml.pack.AssetPack modPack) {
        try {
            switchTo(library.customize(modPack), modPack.namespace());
        } catch (IOException | RuntimeException failure) {
            failed.accept("Cannot customize " + modPack.namespace() + ": " + failure.getMessage());
        }
    }

    private void switchTo(Project next, String folder) {
        saveCurrent.run();
        opener.open(next, library.projects().resolve(folder));
    }
}

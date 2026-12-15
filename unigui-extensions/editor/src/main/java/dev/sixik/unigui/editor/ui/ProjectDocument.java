package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.editor.XamlEditorDocument;
import dev.sixik.unigui.xaml.project.Project;

import java.io.IOException;
import java.nio.file.Path;
import java.util.function.Consumer;

/**
 * Документ проекта. Сессия хранит правки в памяти проекта, а сохранённым документ считается, когда его текст лежит на
 * диске: иначе «Saved» в строке состояния обещало бы больше, чем сделано.
 */
final class ProjectDocument extends XamlEditorDocument {
    private final Project project;
    private final String path;
    private final Path folder;
    private final Consumer<String> failed;

    /**
     * @param project проект
     * @param path    путь документа в проекте
     * @param folder  папка проекта на диске или {@code null}, если проект живёт только в памяти
     * @param failed  получает причину, если запись не удалась
     */
    ProjectDocument(Project project, String path, Path folder, Consumer<String> failed) {
        super(project.manifest().id() + "/" + path, path.substring(path.lastIndexOf('/') + 1), project.session(path));
        this.project = project;
        this.path = path;
        this.folder = folder;
        this.failed = failed;
    }

    /**
     * @return путь документа в проекте
     */
    String path() {
        return path;
    }

    @Override
    public boolean dirty() {
        return folder == null ? super.dirty() : project.unsaved(path);
    }

    @Override
    public boolean save() {
        if (folder == null) return super.save();
        try {
            project.save(folder, path);
            return true;
        } catch (IOException failure) {
            failed.accept("Cannot save " + title() + ": " + failure.getMessage());
            return false;
        }
    }

    @Override
    public void discard() {
        if (folder == null) super.discard();
        else project.revert(path);
    }
}

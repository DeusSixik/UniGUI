package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.EditorCommand;
import dev.sixik.unigui.editor.UiEditorTheme;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.pack.PackLibrary;
import dev.sixik.unigui.xaml.project.Project;

import java.nio.file.Path;
import java.util.List;

/**
 * Редактор как инструмент: одно окно, в котором сначала библиотека ({@link ProjectBrowser}), а после выбора — редактор
 * проекта. Из редактора можно вернуться к библиотеке (File → Projects) или перейти к другому проекту; перед переходом
 * проект сохраняется.
 */
public final class EditorApp {
    private final PackLibrary library;
    private final List<ProjectBrowser.Example> examples;
    private final LoadOptions previewOptions;
    private final Runnable close;
    private final Box host = new Box();
    private ProjectBrowser browser;
    private DocumentEditor editor;

    /**
     * @param library        библиотека
     * @param examples       примеры, которые библиотека предлагает добавить
     * @param previewOptions настройки предпросмотра (резолверы игры)
     * @param close          закрывает окно; {@code null} — без кнопки закрытия
     */
    public EditorApp(PackLibrary library, List<ProjectBrowser.Example> examples, LoadOptions previewOptions,
                     Runnable close) {
        this.library = library;
        this.examples = List.copyOf(examples);
        this.previewOptions = previewOptions == null ? LoadOptions.DEFAULT : previewOptions;
        this.close = close;
        host.layout(style -> style.sizePercent(100.0f, 100.0f));
    }

    /**
     * @return корень окна
     */
    public Widget root() {
        return host;
    }

    /**
     * @return показанная библиотека или {@code null}, если открыт проект
     */
    public ProjectBrowser browser() {
        return browser;
    }

    /**
     * @return открытый редактор проекта или {@code null}
     */
    public DocumentEditor editor() {
        return editor;
    }

    /**
     * Показывает библиотеку.
     *
     * @return эта же программа
     */
    public EditorApp showBrowser() {
        leaveEditor();
        editor = null;
        browser = new ProjectBrowser(library, examples, this::show, closeButton());
        replace(browser);
        return this;
    }

    /**
     * Открывает проект библиотеки по имени папки; если его нет, показывает библиотеку с сообщением.
     *
     * @param name имя проекта
     * @return {@code true}, если проект открыт
     */
    public boolean open(String name) {
        if (library.projectNames().contains(name)) {
            showBrowser();
            return browser.open(name);
        }
        showBrowser();
        browser.failed("No project '" + name + "' in the library.");
        return false;
    }

    private void show(Project project, Path folder) {
        leaveEditor();
        browser = null;
        editor = UiEditor.project(project, folder, library, previewOptions, UiEditorTheme.dark(),
                builder -> {
                    builder.command(EditorCommand.builder("file.projects").title("Projects").menu("File").order(0)
                            .action(context -> {
                                // Как при переходе к другому проекту: сначала сохранить.
                                context.require(ContentBrowser.class).saveAll();
                                showBrowser();
                            }).build());
                    if (close != null) builder.frame(frame -> frame.menuBarTrailing(owner -> closeButton()));
                    return builder;
                },
                this::show);
        UiEditor.openFirst(editor);
        replace(editor.root());
    }

    /**
     * Окно проекта уходит: его вид записывается в настройки игрока, а сборщики снимаются.
     */
    private void leaveEditor() {
        if (editor == null) return;
        EditorSettings settings = EditorSettings.open(library.settingsFile());
        settings.release(editor.context());
        settings.flush();
    }

    private void replace(Widget next) {
        host.clearChildren();
        host.addChild(next);
        host.applyQueuedMutations();
    }

    private ToolButton closeButton() {
        if (close == null) return null;
        ToolButton button = new ToolButton(EditorIcons.CLOSE, "Close", ToolButton.Variant.GHOST);
        button.id("app.close");
        button.onClick(event -> {
            leaveEditor();
            editor = null;
            close.run();
        });
        return button;
    }
}

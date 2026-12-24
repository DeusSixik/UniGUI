package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.editor.EditorCommand;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;
import org.openjdk.jmh.annotations.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/** Три проверки доступности команд за один кадр Styles. Открыт сохранённый XML с комментарием 64 КиБ. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class StyleCommandsBenchmark {
    private EditorCommand save, undo, redo;
    private EditorContext context;
    private Path folder;

    @Setup
    public void setup() throws IOException {
        var project = Project.create(new PackManifest("demo", "1", "Demo", ""));
        project.createScreen("main");
        String xml = "<StylePack id='shop'><!--" + "x".repeat(65536) + "--><Style id='base' target='Slider'/></StylePack>";
        project.addResource("styles/shop.xml", xml.getBytes(StandardCharsets.UTF_8));
        folder = Files.createTempDirectory("unigui-styles");
        var shell = UiEditor.project(Project.of(project.toPack()), folder, null);
        context = shell.context();
        if (!shell.shell().isOpen(UiEditor.CONTENT)) shell.shell().openPanel(UiEditor.CONTENT);
        var files = context.require(ContentBrowser.class);
        files.open("screens/main.xaml");
        files.open("styles/shop.xml");
        save = context.commands().find("file.save").orElseThrow();
        undo = context.commands().find("edit.undo").orElseThrow();
        redo = context.commands().find("edit.redo").orElseThrow();
        if (!(context.commandTarget().orElseThrow() instanceof StylePackDocument doc) || doc.dirty()) {
            throw new IllegalStateException("Expected a saved style pack");
        }
    }

    @Benchmark
    public int toolbar() {
        return (save.enabled(context) ? 1 : 0) | (undo.enabled(context) ? 2 : 0) | (redo.enabled(context) ? 4 : 0);
    }

    @TearDown
    public void close() throws IOException {
        Files.delete(folder);
    }
}

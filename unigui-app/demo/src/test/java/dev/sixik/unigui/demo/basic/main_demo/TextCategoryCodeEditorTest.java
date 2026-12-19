package dev.sixik.unigui.demo.basic.main_demo;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.demo.snapshot.SnapshotRenderer;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.interaction.CodeEditor;
import dev.sixik.unigui.widgets.interaction.CodeLineTokenizer;
import dev.sixik.unigui.widgets.interaction.TokenKind;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextCategoryCodeEditorTest {
    private static CodeEditor findEditor(Widget widget) {
        // Дети вложенных панелей добавляются отложенно, пока дерево не подключено к контексту.
        if (widget instanceof dev.sixik.unigui.widgets.containers.ChildContainer panel) panel.applyQueuedMutations();
        if (widget instanceof CodeEditor editor) return editor;
        for (Widget child : widget.children()) {
            CodeEditor found = findEditor(child);
            if (found != null) return found;
        }
        return null;
    }

    private static List<String> kinds(String line) {
        List<String> result = new ArrayList<>();
        TextCategory.JAVA.tokenizer().tokenizeLine(line, CodeLineTokenizer.INITIAL_STATE,
                (start, end, style) -> result.add(line.substring(start, end) + ":" + style.kind()));
        return result;
    }

    @Test
    void codeEditorPage_showsEditorWithJavaLanguage() {
        VBox root = new VBox();
        new TextCategory().addDemo("code-editor", root);
        root.applyQueuedMutations();
        CodeEditor editor = findEditor(root);
        assertNotNull(editor);
        assertSame(TextCategory.JAVA, editor.language());
        assertTrue(editor.text().contains("class RecipeBook"));
    }

    @Test
    void javaLanguage_highlightsTypicalDeclarations() {
        assertEquals(List.of("@Override:" + TokenKind.TYPE + ".annotation"), kinds("    @Override"));
        assertEquals(List.of("private:keyword", "final:keyword", "List:type", "<:operator", "String:type", ">:operator",
                        "=:operator", "new:keyword", "ArrayList:type", "<>:operator", "(:punctuation", "):punctuation",
                        ";:punctuation"),
                kinds("private final List<String> recipes = new ArrayList<>();"));
        assertEquals(List.of("return:keyword", "false:constant", ";:punctuation", "// full:comment"),
                kinds("return false; // full"));
        assertEquals(List.of("char:type", "=:operator", "'a':string", ";:punctuation"), kinds("char c = 'a';"));
    }

    @Test
    void codeEditorPage_snapshot() throws IOException {
        VBox page = new VBox();
        page.spacing(12.0f);
        page.layout(style -> style.widthPercent(100.0f).padding(16.0f));
        new TextCategory().addDemo("code-editor", page);
        SnapshotRenderer renderer = new SnapshotRenderer(page, 760.0f, 520.0f, 2.0f);
        renderer.settle(3);
        assertNotNull(findEditor(page));
        Path file = Path.of("build", "snapshots", "demo-code-editor.png");
        renderer.write(file);
        assertTrue(Files.size(file) > 0);
    }
}

package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;

/**
 * Полоса «Go to line» над текстом {@link CodeEditor}. Принимает {@code 12}, {@code 12:5} и сдвиг от строки каретки
 * {@code +3} или {@code -3}. Пока набирают, текст прокручивается к строке; Enter ставит туда каретку, Escape
 * возвращает прокрутку.
 */
final class CodeGoToBar {
    private final CodeEditor editor;
    private final VBox root = new VBox();
    private final TextField field = new TextField();
    private final Label status = new Label("");
    private String shownStatus = "";

    CodeGoToBar(CodeEditor editor) {
        this.editor = editor;
        root.id("code.goto");
        root.layout(style -> style.padding(CodeSearchBar.PAD + 1.0f, CodeSearchBar.PAD));
        HBox row = CodeSearchBar.row();
        Label title = new Label("Go to line");
        title.wrap(false);
        title.color(editor.lineNumberColor());
        title.layout(style -> style.flexShrink(0.0f).margin(4.0f, 0.0f));
        field.id("code.goto.line");
        field.placeholder("Line or line:column");
        CodeSearchBar.styleField(editor, field);
        field.onTextChanged(event -> editor.goToTyped(field.text()));
        status.id("code.goto.status");
        status.wrap(false);
        status.layout(style -> style.width(110.0f).flexShrink(0.0f).margin(4.0f, 0.0f));
        row.addChild(title);
        row.addChild(field);
        row.addChild(status);
        row.addChild(CodeSearchBar.closeKey(editor, "code.goto.close", () -> editor.closeGoToLine(false)));
        row.applyQueuedMutations();
        root.addChild(row);
        root.applyQueuedMutations();
        root.on(KeyPressedEvent.TYPE, event -> {
            if (event.phase() != EventPhase.CAPTURE || event.modifiers() != 0) return;
            switch (event.keyCode()) {
                case KeyCodes.ENTER, KeyCodes.KEYPAD_ENTER -> editor.closeGoToLine(true);
                case KeyCodes.ESCAPE -> editor.closeGoToLine(false);
                default -> {
                    return;
                }
            }
            event.cancel();
        });
    }

    /**
     * @param text        набранное
     * @param currentLine строка каретки с единицы
     * @param lineCount   строк в тексте
     * @return {строка, колонка} с единицы, строка в пределах текста; {@code null}, если набрано не число
     */
    static int[] parse(String text, int currentLine, int lineCount) {
        String value = text.trim();
        if (value.isEmpty()) return null;
        int split = indexOfAny(value, ':', ',');
        String linePart = split < 0 ? value : value.substring(0, split).trim();
        String columnPart = split < 0 ? "" : value.substring(split + 1).trim();
        try {
            int line;
            if (linePart.startsWith("+") || linePart.startsWith("-")) {
                line = currentLine + Integer.parseInt(linePart);
            } else {
                line = linePart.isEmpty() ? currentLine : Integer.parseInt(linePart);
            }
            int column = columnPart.isEmpty() ? 1 : Integer.parseInt(columnPart);
            if (column < 1) return null;
            return new int[]{Math.max(1, Math.min(line, lineCount)), column};
        } catch (NumberFormatException notNumber) {
            return null;
        }
    }

    private static int indexOfAny(String value, char first, char second) {
        int a = value.indexOf(first);
        int b = value.indexOf(second);
        return a < 0 ? b : b < 0 ? a : Math.min(a, b);
    }

    VBox root() {
        return root;
    }

    float height() {
        return CodeSearchBar.PAD * 2.0f + CodeSearchBar.ROW;
    }

    String text() {
        return field.text();
    }

    /**
     * Очищает поле и ставит в него курсор.
     */
    void open() {
        field.text("");
        if (editor.uiContext() != null) editor.uiContext().focusManager().requestFocus(field);
    }

    boolean focusInside() {
        return field.focused();
    }

    void status(String text, boolean failed) {
        if (shownStatus.equals(text)) return;
        shownStatus = text;
        status.text(text);
        status.color(failed ? editor.errorColor() : editor.lineNumberColor());
        root.invalidate(InvalidationFlags.VISUAL);
    }
}

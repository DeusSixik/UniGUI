package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.event.Event;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.widgets.interaction.CodeEditor;
import dev.sixik.unigui.widgets.interaction.CodeLineTokenizer;
import dev.sixik.unigui.widgets.interaction.CodeToken;
import dev.sixik.unigui.widgets.interaction.CodeTokenizationContext;
import dev.sixik.unigui.widgets.interaction.CodeTokenizer;
import dev.sixik.unigui.widgets.interaction.TokenStyle;

import java.util.List;
import java.util.function.Consumer;

/**
 * Текст журнала: только чтение, выделение мышью и {@code Ctrl+A}, копирование, прокрутка в обе стороны. Пока журнал
 * прокручен до конца и в нём ничего не выделено, он следует за новыми строками.
 */
final class LogView extends CodeEditor {
    private static final TokenStyle TIME = TokenStyle.color(EditorStyles.TEXT_MUTED);

    private final Consumer<OutputLog.Line> opened;
    private List<OutputLog.Line> lines = List.of();
    /** Где в тексте начинается каждая запись: запись с переводом строки занимает несколько строк. */
    private int[] starts = {};
    private boolean following = true;

    /**
     * @param opened получает запись, по которой дважды щёлкнули
     */
    LogView(Consumer<OutputLog.Line> opened) {
        this.opened = opened;
        readOnly(true);
        placeholder("");
        lineNumbersVisible(false);
        foldingProvider(dev.sixik.unigui.widgets.interaction.FoldingProvider.NONE);
        overlayScrollBars(false);
        selectionKeptWithoutFocus(true);
        visualOnlyTextChanges(true);
        themeEnabled(false);
        backgroundVisible(false);
        borderVisible(false);
        textColor().set(EditorStyles.TEXT_PRIMARY);
        for (MutableColor hidden : List.of(background(), borderColor(), currentLineColor(), bracketMatchColor())) {
            hidden.set(0.0f, 0.0f, 0.0f, 0.0f);
        }
        tokenizer(new Colors());
    }

    /**
     * @param next записи от старых к новым
     */
    void show(List<OutputLog.Line> next) {
        // Старые записи уходят с начала: выделение и прокрутка остаются на прежнем тексте.
        int removed = 0;
        if (!next.isEmpty()) while (removed < lines.size() && lines.get(removed) != next.get(0)) removed++;
        if (removed >= lines.size()) removed = 0;
        int shift = removed == 0 ? 0 : starts[removed];
        int anchor = editorModel().selectionAnchor();
        int focus = editorModel().selectionFocus();
        boolean selected = hasSelection();
        int cursor = cursorIndex();
        float y = scrollY() - (shift == 0 ? 0.0f : lineOf(shift) * effectiveLineHeight());

        StringBuilder text = new StringBuilder();
        int[] offsets = new int[next.size()];
        for (int i = 0; i < next.size(); i++) {
            if (i > 0) text.append('\n');
            offsets[i] = text.length();
            text.append(next.get(i).plain().replace("\r\n", "\n").replace('\r', '\n'));
        }
        lines = List.copyOf(next);
        starts = offsets;
        text(text.toString());
        if (shift > 0) {
            if (selected) select(Math.max(0, anchor - shift), Math.max(0, focus - shift));
            else cursorIndex(Math.max(0, cursor - shift));
            scrollTo(scrollX(), y);
        }
        follow();
    }

    private int lineOf(int index) {
        return editorModel().lines().lineOf(index);
    }

    private void follow() {
        if (following && !(focused() && hasSelection()) && scrollY() < maxScrollY()) scrollTo(scrollX(), maxScrollY());
    }

    /**
     * @param index место в тексте
     * @return запись, к которой оно относится, или {@code null}
     */
    private OutputLog.Line lineAt(int index) {
        int found = java.util.Arrays.binarySearch(starts, index);
        int line = found >= 0 ? found : -found - 2;
        return line < 0 || line >= lines.size() ? null : lines.get(line);
    }

    /**
     * @param rootX X в окне
     * @param rootY Y в окне
     * @return запись под указателем или {@code null}
     */
    OutputLog.Line lineUnder(float rootX, float rootY) {
        return lineAt(indexAtLocal(rootX - layoutBounds().x(), rootY - layoutBounds().y()));
    }

    @Override
    public void handle(Event event) {
        boolean before = hasSelection();
        super.handle(event);
        // Обычное нажатие снимает выделение, двойное выделяет слово.
        if (event instanceof PointerPressedEvent press && press.button() == PointerButton.PRIMARY && !before && hasSelection()) {
            OutputLog.Line line = lineAt(selectionStart());
            if (line != null) opened.accept(line);
        }
        if (scrolls(event)) following = scrollY() >= maxScrollY() - effectiveLineHeight();
    }

    private static boolean scrolls(Event event) {
        return event instanceof dev.sixik.unigui.api.event.ScrollEvent
                || event instanceof dev.sixik.unigui.api.event.PointerMovedEvent
                || event instanceof dev.sixik.unigui.api.event.PointerReleasedEvent
                || event instanceof dev.sixik.unigui.api.event.KeyPressedEvent;
    }

    @Override
    public void tick(FrameContext frame) {
        super.tick(frame);
        follow(); // высота панели меняется и без новых строк
    }

    // ------------------------------------------------------------------ цвета

    /** Построчная раскраска: новая запись не заставляет заново разбирать весь журнал. */
    private static final class Colors implements CodeTokenizer, CodeLineTokenizer {
        @Override
        public List<CodeToken> tokenize(CodeTokenizationContext context) {
            return CodeLineTokenizer.tokenizeDocument(this, context.text());
        }

        @Override
        public int tokenizeLine(String line, int state, TokenSink sink) {
            return color(line, state, sink);
        }
    }

    /** Время приглушено, остальное цвета своего вида; продолжение записи на новых строках красится так же. */
    private static int color(String line, int state, CodeLineTokenizer.TokenSink sink) {
        int close = line.startsWith("[") ? line.indexOf("] ") : -1;
        for (OutputLog.Kind kind : OutputLog.Kind.values()) {
            if (close != 13 || !line.startsWith(kind.title() + ": ", close + 2)) continue;
            sink.token(0, close + 2, TIME);
            sink.token(close + 2, line.length(), style(kind));
            return kind.ordinal() + 1;
        }
        if (state > 0 && !line.isEmpty()) sink.token(0, line.length(), style(OutputLog.Kind.values()[state - 1]));
        return state;
    }

    private static TokenStyle style(OutputLog.Kind kind) {
        ColorView color = switch (kind) {
            case PLAY -> EditorStyles.TEXT_SECONDARY;
            case EVENT -> EVENT;
            case PRINT -> PRINT;
            case ERROR -> EditorStyles.ERROR_RED;
        };
        return TokenStyle.color(color);
    }

    private static final MutableColor EVENT = MutableColor.rgba255(126, 178, 255, 255);
    private static final MutableColor PRINT = MutableColor.rgba255(120, 214, 220, 255);
}

package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.impl.widget.WidgetBase;

import java.util.List;
import java.util.function.IntConsumer;

/**
 * Список подсказок: строки с выделенными буквами и пояснение к выбранной под ними.
 */
final class CodeCompletionList extends WidgetBase {
    static final int SAMPLE_SIZE = 3;
    private static final float MIN_WIDTH = 150.0f;
    private static final float MAX_WIDTH = 300.0f;
    private static final float MARKER = 4.0f;
    private static final float TEXT_X = CodePopup.PADDING + MARKER + 5.0f;
    private static final float GAP = 12.0f;
    private static final int DESCRIPTION_LINES = 5;

    private final CodeEditor editor;
    private final IntConsumer accept;
    private List<CodeMatcher.Match> rows = List.of();
    private List<RichText> description = List.of();
    private int visibleRows = 8;
    private int selected;
    private int first;
    private int pointed = -1;
    private int savedFirst = -1;
    private float width = MIN_WIDTH;

    CodeCompletionList(CodeEditor editor, IntConsumer accept) {
        this.editor = editor;
        this.accept = accept;
    }

    /** Отдельный список для Designer. Не запрашивает подсказки у провайдера документа. */
    static CodeCompletionList sample(CodeEditor editor) {
        var list = new CodeCompletionList(editor, ignored -> {});
        list.show(List.of(
                CodeMatcher.match(new CompletionItem("content", "content", "property", 0, 0), "co"),
                CodeMatcher.match(new CompletionItem("color", "color", "property", 0, 0), "co"),
                CodeMatcher.match(new CompletionItem("columns", "columns", "property", 0, 0), "co")
        ), 0, SAMPLE_SIZE);
        return list;
    }

    void paintSample(DrawScope draw, float left, float top, float w, float h, float cursorX, float cursorY) {
        if (w <= 0 || h <= 0) return;
        float height = Math.min(h, visibleRows * CodePopup.ROW_HEIGHT);
        float x = Math.max(left, Math.min(left + w - width, cursorX));
        float y = Math.max(top, Math.min(top + h - height, cursorY));
        commitLayoutBounds(x, y, Math.min(w, width), height);
        draw.pushClip(x, y, layoutBounds().width(), height);
        try {
            ColorView fallback = editor.completionPopup().background();
            draw.rectFilled(x, y, layoutBounds().width(), height, fallback);
            paintContent(draw);
        } finally {
            draw.popClip();
        }
    }

    WidgetState rowState(int index) {
        WidgetState state = index == selected ? WidgetState.SELECTED : WidgetState.NORMAL;
        return index == pointed ? state.and(WidgetState.HOVERED) : state;
    }

    @Override
    public long currentRenderStyleVersion() {
        return super.currentRenderStyleVersion() * 31 + editor.currentRenderStyleVersion();
    }

    static ColorView faded(ColorView color) {
        return faded(color, 0.45f);
    }

    static ColorView faded(ColorView color, float opacity) {
        return new MutableColor(color.r(), color.g(), color.b(), color.a() * opacity);
    }

    void show(List<CodeMatcher.Match> matches, int selectedRow, int maxRows) {
        savedFirst = -1;
        rows = matches;
        visibleRows = Math.min(maxRows, rows.size());
        first = 0;
        pointed = -1;
        RenderContext metrics = editor.metricsContext();
        float widest = 0.0f;
        for (CodeMatcher.Match row : rows) {
            float detail = row.item().detail().isEmpty() ? 0.0f : GAP + TextEngine.measureLineWidth(metrics, row.item().detail());
            widest = Math.max(widest, TextEngine.measureLineWidth(metrics, row.item().label()) + detail);
        }
        width = Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, TEXT_X + widest + CodePopup.PADDING + 3.0f));
        select(selectedRow);
    }

    /** Прокручивает список к образцу без смены выбранного варианта или описания. */
    void previewRow(int index) {
        if (savedFirst < 0) savedFirst = first;
        first = Math.max(0, Math.min(Math.max(first, index - visibleRows + 1), index));
    }

    void restoreRows() {
        if (savedFirst < 0) return;
        first = savedFirst;
        savedFirst = -1;
    }

    void select(int row) {
        selected = row;
        first = Math.max(0, Math.min(Math.max(first, row - visibleRows + 1), row));
        String text = row < rows.size() ? rows.get(row).item().description() : "";
        List<RichText> lines = text.isEmpty() ? List.of()
                : TextEngine.wrapLines(editor.metricsContext(), RichText.plain(text), width - CodePopup.PADDING * 2.0f);
        description = lines.size() > DESCRIPTION_LINES ? lines.subList(0, DESCRIPTION_LINES) : lines;
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    private float descriptionHeight() {
        return description.isEmpty() ? 0.0f : description.size() * TextEngine.LINE_HEIGHT + CodePopup.PADDING * 2.0f;
    }

    @Override
    public void measure(LayoutContext context) {
        setDesiredSize(width, visibleRows * CodePopup.ROW_HEIGHT + descriptionHeight());
    }

    @Override
    public void arrange(RectView bounds) {
        commitLayoutBounds(bounds);
    }

    private int rowAt(float rootX, float rootY) {
        RectView bounds = layoutBounds();
        int row = (int) Math.floor((rootY - bounds.y()) / CodePopup.ROW_HEIGHT);
        boolean inside = rootX >= bounds.x() && rootX < bounds.x() + bounds.width() && row >= 0 && row < visibleRows;
        return inside && first + row < rows.size() ? first + row : -1;
    }

    @Override
    public void handle(Event event) {
        super.handle(event);
        if (event instanceof PointerMovedEvent moved && moved.phase() != EventPhase.CAPTURE) {
            point(rowAt(moved.rootX(), moved.rootY()));
        } else if (event instanceof PointerExitedEvent) {
            point(-1);
        } else if (event instanceof ScrollEvent scroll && scroll.phase() != EventPhase.CAPTURE) {
            first = Math.max(0, Math.min(rows.size() - visibleRows, first - Math.round(Math.signum(scroll.deltaY())) * 2));
            point(-1);
            invalidate(InvalidationFlags.VISUAL);
            event.cancel();
        } else if (event instanceof PointerPressedEvent pressed && pressed.phase() != EventPhase.CAPTURE) {
            int row = rowAt(pressed.rootX(), pressed.rootY());
            event.cancel();
            if (row >= 0) accept.accept(row);
        }
    }

    private void point(int row) {
        if (pointed == row) return;
        pointed = row;
        invalidate(InvalidationFlags.VISUAL);
    }

    @Override
    protected void paintContent(DrawScope draw) {
        RectView bounds = layoutBounds();
        float right = bounds.x() + bounds.width() - CodePopup.PADDING;
        boolean scrollable = rows.size() > visibleRows;
        if (scrollable) right -= 3.0f;
        for (int i = 0; i < visibleRows && first + i < rows.size(); i++) {
            int row = first + i;
            float y = bounds.y() + i * CodePopup.ROW_HEIGHT;
            WidgetState state = editor.completionState(row);
            boolean selectedRow = state.contains(WidgetState.SELECTED);
            ColorView bg = editor.completionColor(StyleKeys.CODE_COMPLETION_BACKGROUND, state, null);
            if (bg != null) draw.rectFilled(bounds.x(), y, bounds.width(), CodePopup.ROW_HEIGHT, bg);
            if (selectedRow || state.contains(WidgetState.HOVERED)) {
                ColorView color = editor.completionColor(StyleKeys.CODE_COMPLETION_SELECTION, state, null);
                if (color == null) color = selectedRow ? editor.popupSelectionColor() : faded(editor.popupSelectionColor());
                draw.roundedRectFilled(bounds.x(), y, bounds.width(), CodePopup.ROW_HEIGHT, 2.0f, color);
            }
            ColorView labelColor = editor.completionColor(StyleKeys.CODE_COMPLETION_TEXT, state, editor.textColor());
            ColorView detailColor = editor.completionColor(StyleKeys.CODE_COMPLETION_DETAIL, state, editor.lineNumberColor());
            CompletionItem item = rows.get(row).item();
            ColorView marker = item.kind().isEmpty() ? detailColor : editor.tokenColor(item.kind());
            draw.roundedRect(bounds.x() + CodePopup.PADDING, y + (CodePopup.ROW_HEIGHT - MARKER) * 0.5f, MARKER, MARKER,
                    1.0f, Paint.fill(marker));
            float x = bounds.x() + TEXT_X;
            float detail = item.detail().isEmpty() ? 0.0f
                    : Math.min(TextEngine.measureLineWidth(draw.context(), item.detail()), (right - x) * 0.5f);
            CodePopup.text(draw, item.detail(), right - detail, y, detail, CodePopup.ROW_HEIGHT, detailColor);
            CodePopup.text(draw, label(rows.get(row), state, labelColor), x, y,
                    right - detail - (detail > 0.0f ? 4.0f : 0.0f) - x, CodePopup.ROW_HEIGHT, labelColor);
        }
        if (scrollable) {
            float track = visibleRows * CodePopup.ROW_HEIGHT;
            float thumb = Math.max(8.0f, track * visibleRows / rows.size());
            float offset = (track - thumb) * first / Math.max(1, rows.size() - visibleRows);
            draw.rect(bounds.x() + bounds.width() - 2.0f, bounds.y() + offset, 2.0f, thumb,
                    Paint.fill(editor.lineNumberColor()));
        }
        if (description.isEmpty()) return;
        float y = bounds.y() + visibleRows * CodePopup.ROW_HEIGHT;
        WidgetState state = editor.completionState(selected);
        ColorView background = editor.completionColor(StyleKeys.CODE_COMPLETION_BACKGROUND, state, null);
        if (background != null) draw.rectFilled(bounds.x(), y, bounds.width(), descriptionHeight(), background);
        ColorView detail = editor.completionColor(StyleKeys.CODE_COMPLETION_DETAIL, state, editor.lineNumberColor());
        draw.rect(bounds.x(), y + 2.0f, bounds.width(), 1.0f, Paint.fill(faded(detail, 0.3f)));
        y += CodePopup.PADDING + 1.0f;
        for (RichText line : description) {
            CodePopup.text(draw, line, bounds.x() + CodePopup.PADDING, y, bounds.width() - CodePopup.PADDING * 2.0f,
                    TextEngine.LINE_HEIGHT, detail);
            y += TextEngine.LINE_HEIGHT;
        }
    }

    /**
     * Подсвечивает совпавшие буквы; у подписи со своим оформлением оставляет его.
     */
    private RichText label(CodeMatcher.Match match, WidgetState state, ColorView labelColor) {
        String text = match.item().labelPlainText();
        if (match.positions().length == 0 || match.item().label().runs().size() > 1) return match.item().label();
        RichText.Builder builder = RichText.builder();
        ColorView accent = editor.completionColor(StyleKeys.CODE_COMPLETION_MATCH, state, editor.infoColor());
        int at = 0;
        for (int i = 0; i < match.positions().length; ) {
            int start = match.positions()[i];
            int end = start + 1;
            while (++i < match.positions().length && match.positions()[i] == end) end++;
            if (start > at) builder.append(text.substring(at, start), part -> part.color(labelColor));
            builder.append(text.substring(start, end), part -> part.color(accent));
            at = end;
        }
        if (at < text.length()) builder.append(text.substring(at), part -> part.color(labelColor));
        return builder.build();
    }
}

package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.event.Event;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.event.PointerExitedEvent;
import dev.sixik.unigui.api.event.PointerMovedEvent;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.ScrollEvent;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.impl.widget.WidgetBase;

import java.util.List;
import java.util.function.IntConsumer;

/**
 * Список подсказок: строки с выделенными буквами и пояснение к выбранной под ними.
 */
final class CodeCompletionList extends WidgetBase {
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
    private float width = MIN_WIDTH;

    CodeCompletionList(CodeEditor editor, IntConsumer accept) {
        this.editor = editor;
        this.accept = accept;
    }

    void show(List<CodeMatcher.Match> matches, int selectedRow, int maxRows) {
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
        mutableLayoutBounds().set(bounds);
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
    public void render(RenderContext context) {
        DrawScope draw = new DrawScope(context, transform(), layoutBounds());
        RectView bounds = layoutBounds();
        float right = bounds.x() + bounds.width() - CodePopup.PADDING;
        boolean scrollable = rows.size() > visibleRows;
        if (scrollable) right -= 3.0f;
        for (int i = 0; i < visibleRows && first + i < rows.size(); i++) {
            int row = first + i;
            float y = bounds.y() + i * CodePopup.ROW_HEIGHT;
            if (row == selected || row == pointed) {
                ColorView color = editor.popupSelectionColor();
                draw.roundedRect(bounds.x(), y, bounds.width(), CodePopup.ROW_HEIGHT, 2.0f,
                        Paint.fill(row == selected ? color : faded(color)));
            }
            CompletionItem item = rows.get(row).item();
            ColorView marker = item.kind().isEmpty() ? editor.lineNumberColor() : editor.tokenColor(item.kind());
            draw.roundedRect(bounds.x() + CodePopup.PADDING, y + (CodePopup.ROW_HEIGHT - MARKER) * 0.5f, MARKER, MARKER,
                    1.0f, Paint.fill(marker));
            float x = bounds.x() + TEXT_X;
            float detail = item.detail().isEmpty() ? 0.0f
                    : Math.min(TextEngine.measureLineWidth(context, item.detail()), (right - x) * 0.5f);
            CodePopup.text(draw, item.detail(), right - detail, y, detail, CodePopup.ROW_HEIGHT, editor.lineNumberColor());
            CodePopup.text(draw, label(rows.get(row)), x, y, right - detail - (detail > 0.0f ? 4.0f : 0.0f) - x,
                    CodePopup.ROW_HEIGHT, editor.textColor());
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
        draw.rect(bounds.x(), y + 2.0f, bounds.width(), 1.0f, Paint.fill(faded(editor.lineNumberColor(), 0.3f)));
        y += CodePopup.PADDING + 1.0f;
        for (RichText line : description) {
            CodePopup.text(draw, line, bounds.x() + CodePopup.PADDING, y, bounds.width() - CodePopup.PADDING * 2.0f,
                    TextEngine.LINE_HEIGHT, editor.lineNumberColor());
            y += TextEngine.LINE_HEIGHT;
        }
    }

    static ColorView faded(ColorView color) {
        return faded(color, 0.45f);
    }

    static ColorView faded(ColorView color, float opacity) {
        return new MutableColor(color.r(), color.g(), color.b(), color.a() * opacity);
    }

    /**
     * Подсвечивает совпавшие буквы; у подписи со своим оформлением оставляет его.
     */
    private RichText label(CodeMatcher.Match match) {
        String text = match.item().labelPlainText();
        if (match.positions().length == 0 || match.item().label().runs().size() > 1) return match.item().label();
        RichText.Builder builder = RichText.builder();
        ColorView accent = editor.infoColor();
        int at = 0;
        for (int i = 0; i < match.positions().length; ) {
            int start = match.positions()[i];
            int end = start + 1;
            while (++i < match.positions().length && match.positions()[i] == end) end++;
            if (start > at) builder.append(text.substring(at, start), part -> part.color(editor.textColor()));
            builder.append(text.substring(start, end), part -> part.color(accent));
            at = end;
        }
        if (at < text.length()) builder.append(text.substring(at), part -> part.color(editor.textColor()));
        return builder.build();
    }
}

package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.event.Event;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.event.PointerExitedEvent;
import dev.sixik.unigui.api.event.PointerMovedEvent;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.impl.widget.WidgetBase;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Окно у слова: замечания, исправления, которые можно выбрать, и описание.
 */
final class CodeHintView extends WidgetBase {
    private static final float MAX_WIDTH = 280.0f;
    private static final float BAR = 2.0f;
    private static final float GAP = 4.0f;

    /**
     * Одна строка окна.
     */
    private record Line(RichText text, ColorView color, ColorView bar, int action, float height) {
    }

    private final CodeEditor editor;
    private final Consumer<CodeAction> apply;
    private List<CodeAction> actions = List.of();
    private final List<Line> lines = new ArrayList<>();
    private int selected = -1;
    private int pointed = -1;
    private float width;
    private float height;

    CodeHintView(CodeEditor editor, Consumer<CodeAction> apply) {
        this.editor = editor;
        this.apply = apply;
    }

    /**
     * @param problems замечания, сверху вниз
     * @param fixes    исправления под ними
     * @param hover    описание или {@code null}
     * @param choose   выбрать первое исправление, чтобы работал Enter
     * @return {@code false}, если показать нечего
     */
    boolean show(List<CodeEditor.Diagnostic> problems, List<CodeAction> fixes, CodeHover hover, boolean choose) {
        lines.clear();
        actions = fixes;
        pointed = -1;
        selected = choose && !fixes.isEmpty() ? 0 : -1;
        for (CodeEditor.Diagnostic problem : problems) {
            add(problem.message(), editor.textColor(), editor.diagnosticColor(problem));
        }
        for (int i = 0; i < fixes.size(); i++) {
            lines.add(new Line(RichText.plain(fixes.get(i).title()), editor.infoColor(), null, i, CodePopup.ROW_HEIGHT));
        }
        if (hover != null && !hover.title().isEmpty()) {
            if (!lines.isEmpty()) lines.add(new Line(RichText.EMPTY, null, null, -1, GAP));
            add(hover.title(), editor.textColor(), null);
            if (!hover.body().isEmpty()) add(hover.body(), editor.lineNumberColor(), null);
        }
        width = 0.0f;
        height = GAP;
        for (Line line : lines) {
            width = Math.max(width, TextEngine.measureLineWidth(editor.metricsContext(), line.text()) + CodePopup.PADDING * 2.0f + BAR);
            height += line.height();
        }
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        return !lines.isEmpty();
    }

    private void add(String text, ColorView color, ColorView bar) {
        for (RichText line : TextEngine.wrapLines(editor.metricsContext(), RichText.plain(text), MAX_WIDTH)) {
            lines.add(new Line(line, color, bar, -1, TextEngine.LINE_HEIGHT + 1.0f));
        }
    }

    List<CodeAction> actions() {
        return actions;
    }

    CodeAction selectedAction() {
        return selected < 0 ? null : actions.get(selected);
    }

    void moveSelection(int delta) {
        selected = Math.floorMod(selected + delta, actions.size());
        invalidate(InvalidationFlags.VISUAL);
    }

    @Override
    public void measure(LayoutContext context) {
        setDesiredSize(width, height);
    }

    @Override
    public void arrange(RectView bounds) {
        mutableLayoutBounds().set(bounds);
    }

    private int actionAt(float rootX, float rootY) {
        RectView bounds = layoutBounds();
        if (rootX < bounds.x() || rootX >= bounds.x() + bounds.width()) return -1;
        float y = bounds.y() + GAP * 0.5f;
        for (Line line : lines) {
            if (rootY >= y && rootY < y + line.height()) return line.action();
            y += line.height();
        }
        return -1;
    }

    @Override
    public void handle(Event event) {
        super.handle(event);
        if (event instanceof PointerMovedEvent moved && moved.phase() != EventPhase.CAPTURE) {
            point(actionAt(moved.rootX(), moved.rootY()));
        } else if (event instanceof PointerExitedEvent) {
            point(-1);
        } else if (event instanceof PointerPressedEvent pressed && pressed.phase() != EventPhase.CAPTURE) {
            int action = actionAt(pressed.rootX(), pressed.rootY());
            event.cancel();
            if (action >= 0) apply.accept(actions.get(action));
        }
    }

    private void point(int action) {
        if (pointed == action) return;
        pointed = action;
        invalidate(InvalidationFlags.VISUAL);
    }

    @Override
    public void render(RenderContext context) {
        DrawScope draw = new DrawScope(context, transform(), layoutBounds());
        RectView bounds = layoutBounds();
        float y = bounds.y() + GAP * 0.5f;
        for (Line line : lines) {
            if (line.action() >= 0 && (line.action() == selected || line.action() == pointed)) {
                ColorView color = editor.popupSelectionColor();
                draw.roundedRect(bounds.x(), y, bounds.width(), line.height(), 2.0f,
                        Paint.fill(line.action() == selected ? color : CodeCompletionList.faded(color)));
            }
            if (line.bar() != null) draw.rect(bounds.x(), y, BAR, line.height(), Paint.fill(line.bar()));
            if (line.color() != null) {
                CodePopup.text(draw, line.text(), bounds.x() + CodePopup.PADDING + BAR, y,
                        bounds.width() - CodePopup.PADDING - BAR, line.height(), line.color());
            }
            y += line.height();
        }
    }
}

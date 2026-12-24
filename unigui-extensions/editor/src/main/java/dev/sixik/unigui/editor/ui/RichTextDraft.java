package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.input.TextChange;
import dev.sixik.unigui.xaml.*;
import dev.sixik.unigui.xaml.TextRuns.Run;
import dev.sixik.unigui.xaml.TextRuns.Style;
import dev.sixik.unigui.xaml.edit.Edit;
import dev.sixik.unigui.xaml.edit.Edits;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/** Черновик окна. Позиции в UTF-16 совпадают с диапазонами TextArea. */
final class RichTextDraft {
    record State(TextRuns value, int start, int end) {}

    private final ArrayDeque<State> undo = new ArrayDeque<>();
    private final ArrayDeque<State> redo = new ArrayDeque<>();
    private final UiNode node;
    private final TextRuns original;
    private TextRuns value;

    RichTextDraft(UiNode node, String fallback) {
        this.node = node;
        UiProperty rich = TextRuns.property(node);
        UiProperty plain = plainProperty(node);
        if (rich != null) original = TextRuns.parse(node, rich);
        else if (plain != null && plain.value() instanceof UiValue.Literal literal) original = TextRuns.plain(literal.text());
        else if (plain != null) throw new IllegalArgumentException("Text is bound.");
        else original = TextRuns.plain(node.text().isBlank() ? fallback : node.text().trim());
        value = original;
    }

    static UiProperty plainProperty(UiNode node) {
        for (var property : node.properties()) {
            if (property.name().local().equalsIgnoreCase("text") && (property.owner() == null
                    || property.owner().local().equals(node.type().local()))) return property;
        }
        return null;
    }

    TextRuns value() { return value; }
    boolean changed() { return !value.equals(original); }
    boolean canUndo() { return !undo.isEmpty(); }
    boolean canRedo() { return !redo.isEmpty(); }

    State move(boolean back, int start, int end) {
        var from = back ? undo : redo;
        if (from.isEmpty()) return null;
        (back ? redo : undo).push(new State(value, start, end));
        var state = from.pop();
        value = state.value;
        return state;
    }

    private void change(TextRuns next, int start, int end) {
        if (value.equals(next)) return;
        if (undo.size() >= 100) undo.removeLast();
        undo.push(new State(value, start, end));
        redo.clear();
        value = next;
    }

    // Внутри выражения нельзя оставить половину ссылки. Вставка с курсором внутри идёт после неё.
    private int boundary(int offset, boolean right) {
        int at = 0;
        for (var run : value.runs()) {
            int next = at + run.text().length();
            if (offset <= at) break;
            if (offset < next) return run.source() == null ? offset : right ? next : at;
            at = next;
        }
        return offset;
    }

    Run selectedSource(int start, int end) {
        if (start == end) return null;
        var runs = range(start, end);
        return runs.size() == 1 && runs.get(0).source() != null ? runs.get(0) : null;
    }

    List<Run> range(int start, int end) {
        List<Run> selected = new ArrayList<>();
        int at = 0;
        for (var run : value.runs()) {
            if (at >= end) break;
            int next = at + run.text().length();
            int left = Math.max(at, start);
            int right = Math.min(next, end);
            if (left < right) selected.add(run.source() != null || left == at && right == next ? run :
                    new Run(run.text().substring(left - at, right - at), run.style()));
            at = next;
        }
        return selected;
    }

    void format(int start, int end, UnaryOperator<Style> apply) {
        if (start == end) return;
        int left = boundary(start, false);
        int right = boundary(end, true);
        List<Run> next = range(0, left);
        for (var run : range(left, right)) next.add(new Run(run.text(), apply.apply(run.style()), run.source()));
        next.addAll(range(right, Integer.MAX_VALUE));
        change(new TextRuns(next), start, end);
    }

    State insert(int start, int end, UiValue.Extension source, boolean replace) {
        int right = boundary(end, true);
        int left = replace ? boundary(start, false) : right;
        var marker = new Run("", inherited(left, right), source);
        replace(left, right, marker, start, end);
        return new State(value, left, left + marker.text().length());
    }

    /** При правке части ссылки возвращает исправленные текст и позицию курсора. */
    State edit(TextChange edit) {
        int start = edit.offset();
        int end = start + edit.removedLength();
        int left = boundary(start, start == end);
        int right = boundary(end, true);
        replace(left, right, new Run(edit.insertedText(), inherited(left, right)), start, end);
        int cursor = left + edit.insertedLength();
        return left == start && right == end ? null : new State(value, cursor, cursor);
    }

    private Style inherited(int start, int end) {
        int offset = start == end && start > 0 ? start - 1 : start;
        var nearby = range(offset, offset + 1);
        return nearby.isEmpty() ? Style.INHERIT : nearby.get(0).style();
    }

    private void replace(int left, int right, Run run, int start, int end) {
        List<Run> next = range(0, left);
        next.add(run);
        next.addAll(range(right, Integer.MAX_VALUE));
        change(new TextRuns(next), start, end);
    }

    /** Заменяет одну форму записи другой одним действием истории, включая прямой текст между тегами. */
    Edit commit() {
        List<Edit> edits = new ArrayList<>();
        var plain = plainProperty(node);
        var rich = TextRuns.property(node);
        if (!node.text().isBlank()) {
            var before = List.copyOf(node.content());
            edits.add(new Edit() {
                public String label() { return "Replace inline text"; }
                public void apply() {
                    for (var item : before) if (item instanceof UiContent.Text) node.remove(item);
                }
                public void undo() {
                    for (int i = 0; i < before.size(); i++)
                        if (before.get(i) instanceof UiContent.Text) node.add(i, before.get(i));
                }
            });
        }
        if (value.formatted()) {
            if (plain != null) edits.add(Edits.removeProperty(node, plain.owner(), plain.name()));
            edits.add(Edits.setProperty(node, rich == null ? node.type() : rich.owner(),
                    UiName.of(TextRuns.MEMBER), value.elements()));
        } else {
            if (rich != null) edits.add(Edits.removeProperty(node, rich.owner(), rich.name()));
            edits.add(Edits.setProperty(node, plain == null ? null : plain.owner(),
                    plain == null ? UiName.of("text") : plain.name(), new UiValue.Literal(value.text())));
        }
        return Edits.group("Edit rich text", edits);
    }
}

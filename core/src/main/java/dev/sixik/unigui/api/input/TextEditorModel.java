package dev.sixik.unigui.api.input;

import dev.sixik.unigui.api.docs.AiDoc;

import java.util.Objects;

/**
 * Unicode-safe text buffer, caret, and selection model.
 *
 * <p>Every mutation is a single range replacement: the model keeps a {@link TextLineIndex} in sync and reports
 * each replacement as a {@link TextChange} to the {@link EditListener}, so views can update only the lines
 * that changed. Replacing the whole text ({@link #text(String)}) is reduced to the differing middle part.</p>
 */
@AiDoc(
        summary = "UTF-16 surrogate-safe text editing model managing text, caret index, selection range, word navigation, and max length.",
        purpose = "Provides shared text input mechanics for TextField and editable widgets without coupling to rendering.",
        useWhen = {"Implementing text input widgets or manipulating editable text state programmatically."},
        criticalRules = {
                "All indices are clamped to valid UTF-16 code point boundaries via `clampToCodePointBoundary`.",
                "`silentText(String)` updates the buffer without firing the ChangeListener."
        },
        related = {"ClipboardService", "InputHandle"}
)
public final class TextEditorModel {
    private final TextLineIndex lines = new TextLineIndex();
    private String text = "";
    private int cursorIndex;
    private int selectionAnchor = -1;
    private int selectionFocus = -1;
    private int maxLength = Integer.MAX_VALUE;
    private ChangeListener changeListener = ChangeListener.NOOP;
    private EditListener editListener = EditListener.NOOP;
    private long version;

    public static boolean isPrintable(int codePoint) {
        return codePoint >= 32 && !Character.isISOControl(codePoint);
    }

    public static String sanitizePrintable(String text) {
        String normalized = normalize(text);
        StringBuilder builder = new StringBuilder(normalized.length());
        normalized.codePoints()
                .filter(TextEditorModel::isPrintable)
                .forEach(builder::appendCodePoint);
        return builder.toString();
    }

    public static int clampToCodePointBoundary(String text, int index) {
        String value = normalize(text);
        int clamped = clamp(index, 0, value.length());
        if (clamped > 0
                && clamped < value.length()
                && Character.isLowSurrogate(value.charAt(clamped))
                && Character.isHighSurrogate(value.charAt(clamped - 1))) {
            return clamped - 1;
        }
        return clamped;
    }

    private static boolean isWordCodePoint(int codePoint) {
        return Character.isLetterOrDigit(codePoint) || codePoint == '_';
    }

    private static String normalize(String text) {
        return text == null ? "" : text;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public String text() {
        return text;
    }

    /**
     * Returns the line index of the current text. The index is owned by the model and must not be modified.
     *
     * @return line starts of the current text
     */
    public TextLineIndex lines() {
        return lines;
    }

    /**
     * @return text version; grows by one with every applied change
     */
    public long version() {
        return version;
    }

    @AiDoc(section = "Text Buffer", sectionOrder = 10, order = 10,
            summary = "Replaces the text buffer, clamps to maxLength, and notifies the ChangeListener if modified.")
    public boolean text(String text) {
        return setText(normalize(text), true);
    }

    @AiDoc(section = "Text Buffer", sectionOrder = 10, order = 20,
            summary = "Replaces the text buffer without notifying the ChangeListener.")
    public boolean silentText(String text) {
        return setText(normalize(text), false);
    }

    public int cursorIndex() {
        return cursorIndex;
    }

    public boolean cursorIndex(int cursorIndex) {
        int clamped = clampToCodePointBoundary(text, cursorIndex);
        boolean changed = this.cursorIndex != clamped;
        this.cursorIndex = clamped;
        return clearSelection() || changed;
    }

    public int selectionStart() {
        return hasSelection() ? Math.min(selectionAnchor, selectionFocus) : cursorIndex;
    }

    public int selectionEnd() {
        return hasSelection() ? Math.max(selectionAnchor, selectionFocus) : cursorIndex;
    }

    public int selectionAnchor() {
        return selectionAnchor;
    }

    public int selectionFocus() {
        return selectionFocus;
    }

    public boolean hasSelection() {
        return selectionAnchor >= 0 && selectionFocus >= 0 && selectionAnchor != selectionFocus;
    }

    public String selectedText() {
        return hasSelection() ? text.substring(selectionStart(), selectionEnd()) : "";
    }

    @AiDoc(section = "Selection & Cursor", sectionOrder = 20, order = 10,
            summary = "Sets the selection anchor and focus (moving the cursor to focus), clamped to code point boundaries.")
    public boolean select(int start, int end) {
        int normalizedAnchor = clampToCodePointBoundary(text, start);
        int normalizedFocus = clampToCodePointBoundary(text, end);
        int normalizedCursor = normalizedFocus;
        boolean changed = selectionAnchor != normalizedAnchor || selectionFocus != normalizedFocus || cursorIndex != normalizedCursor;
        selectionAnchor = normalizedAnchor;
        selectionFocus = normalizedFocus;
        cursorIndex = normalizedCursor;
        return changed;
    }

    @AiDoc(section = "Selection & Cursor", sectionOrder = 20, order = 20,
            summary = "Moves the cursor to the given index, optionally extending the current selection.")
    public boolean moveCursor(int cursorIndex, boolean extendSelection) {
        int clamped = clampToCodePointBoundary(text, cursorIndex);
        if (extendSelection) {
            int anchor = selectionAnchor >= 0 ? selectionAnchor : this.cursorIndex;
            return select(anchor, clamped);
        }

        boolean changed = this.cursorIndex != clamped;
        this.cursorIndex = clamped;
        return clearSelection() || changed;
    }

    @AiDoc(section = "Selection & Cursor", sectionOrder = 20, order = 30,
            summary = "Selects the entire text buffer.")
    public boolean selectAll() {
        return select(0, text.length());
    }

    public boolean clearSelection() {
        if (selectionAnchor < 0 && selectionFocus < 0) return false;
        selectionAnchor = -1;
        selectionFocus = -1;
        return true;
    }

    public int maxLength() {
        return maxLength;
    }

    public boolean maxLength(int maxLength) {
        int normalized = Math.max(0, maxLength);
        if (this.maxLength == normalized) return false;
        this.maxLength = normalized;
        boolean changed = false;
        if (text.length() > normalized) {
            changed = setText(text.substring(0, clampToCodePointBoundary(text, normalized)), true);
        }
        cursorIndex = clampToCodePointBoundary(text, cursorIndex);
        normalizeSelectionBounds();
        return changed;
    }

    @AiDoc(section = "Editing", sectionOrder = 30, order = 10,
            summary = "Inserts a printable Unicode code point at the cursor or replaces the current selection.")
    public boolean insertCodePoint(int codePoint) {
        if (!isPrintable(codePoint)) return false;
        return insertText(new String(Character.toChars(codePoint)));
    }

    @AiDoc(section = "Editing", sectionOrder = 30, order = 20,
            summary = "Inserts text at the cursor or replaces the active selection, respecting maxLength.")
    public boolean insertText(String text) {
        String inserted = normalize(text);
        int start = selectionStart();
        int end = selectionEnd();
        int baseLength = this.text.length() - Math.max(0, end - start);
        int remaining = Math.max(0, maxLength - baseLength);
        if (inserted.length() > remaining) {
            inserted = inserted.substring(0, clampToCodePointBoundary(inserted, remaining));
        }
        if (inserted.isEmpty() && !hasSelection()) return false;

        boolean changed = replace(start, end, inserted, true);
        cursorIndex = start + inserted.length();
        selectionAnchor = -1;
        selectionFocus = -1;
        return changed;
    }

    @AiDoc(section = "Editing", sectionOrder = 30, order = 30,
            summary = "Deletes the selected text or the code point immediately before the cursor.")
    public boolean backspace() {
        if (deleteSelectionIfNeeded()) return true;
        if (cursorIndex <= 0 || text.isEmpty()) return false;
        int previous = text.offsetByCodePoints(cursorIndex, -1);
        boolean changed = replace(previous, cursorIndex, "", true);
        cursorIndex = previous;
        return changed;
    }

    public boolean backspaceWord() {
        if (deleteSelectionIfNeeded()) return true;
        if (cursorIndex <= 0 || text.isEmpty()) return false;
        int start = previousWordBoundary(cursorIndex);
        if (start == cursorIndex) return false;
        boolean changed = replace(start, cursorIndex, "", true);
        cursorIndex = start;
        return changed;
    }

    @AiDoc(section = "Editing", sectionOrder = 30, order = 40,
            summary = "Deletes the selected text or the code point immediately after the cursor.")
    public boolean delete() {
        if (deleteSelectionIfNeeded()) return true;
        if (cursorIndex >= text.length() || text.isEmpty()) return false;
        int next = text.offsetByCodePoints(cursorIndex, 1);
        return replace(cursorIndex, next, "", true);
    }

    public boolean deleteWord() {
        if (deleteSelectionIfNeeded()) return true;
        if (cursorIndex >= text.length() || text.isEmpty()) return false;
        int end = nextWordBoundary(cursorIndex);
        if (end == cursorIndex) return false;
        return replace(cursorIndex, end, "", true);
    }

    /**
     * Replaces {@code [start, end)} with {@code text} and places the cursor after the inserted text.
     * The range is ordered and clamped to code point boundaries; the insertion is trimmed to {@code maxLength}.
     *
     * @param start range start
     * @param end   range end
     * @param text  replacement; {@code null} means empty
     * @return {@code true} if the text changed
     */
    @AiDoc(section = "Editing", sectionOrder = 30, order = 50,
            summary = "Replaces a range with text as one change and places the cursor after the insertion.")
    public boolean replace(int start, int end, String text) {
        int from = clampToCodePointBoundary(this.text, Math.min(start, end));
        int to = clampToCodePointBoundary(this.text, Math.max(start, end));
        String inserted = normalize(text);
        int remaining = Math.max(0, maxLength - (this.text.length() - (to - from)));
        if (inserted.length() > remaining) {
            inserted = inserted.substring(0, clampToCodePointBoundary(inserted, remaining));
        }
        boolean changed = replace(from, to, inserted, true);
        cursorIndex = from + inserted.length();
        selectionAnchor = -1;
        selectionFocus = -1;
        return changed;
    }

    public boolean deleteSelectionIfNeeded() {
        if (!hasSelection()) return false;
        return insertText("");
    }

    public TextEditorModel onChanged(ChangeListener changeListener) {
        this.changeListener = changeListener == null ? ChangeListener.NOOP : changeListener;
        return this;
    }

    /**
     * Subscribes to range changes. Unlike {@link ChangeListener}, the edit listener is also notified for
     * {@link #silentText(String)}: it serves caches that must stay in sync with the text.
     *
     * @param editListener listener or {@code null} to remove
     * @return this model
     */
    public TextEditorModel onEdit(EditListener editListener) {
        this.editListener = editListener == null ? EditListener.NOOP : editListener;
        return this;
    }

    private boolean setText(String text, boolean emitChange) {
        String normalized = trimToMax(normalize(text));
        if (Objects.equals(this.text, normalized)) {
            cursorIndex = clampToCodePointBoundary(this.text, cursorIndex);
            normalizeSelectionBounds();
            return false;
        }
        // Сводим замену целиком к различающейся середине: общий префикс и суффикс не трогаем.
        String oldText = this.text;
        int oldLength = oldText.length();
        int newLength = normalized.length();
        int limit = Math.min(oldLength, newLength);
        int prefix = 0;
        while (prefix < limit && oldText.charAt(prefix) == normalized.charAt(prefix)) prefix++;
        int suffix = 0;
        while (suffix < limit - prefix
                && oldText.charAt(oldLength - 1 - suffix) == normalized.charAt(newLength - 1 - suffix)) {
            suffix++;
        }
        commit(normalized, prefix, oldLength - prefix - suffix, newLength - prefix - suffix, emitChange);
        return true;
    }

    /**
     * Replaces {@code [start, end)} of the current text with {@code inserted}.
     */
    private boolean replace(int start, int end, String inserted, boolean emitChange) {
        if (start == end && inserted.isEmpty()) return false;
        String next = text.substring(0, start) + inserted + text.substring(end);
        if (next.length() > maxLength) return setText(next, emitChange);
        commit(next, start, end - start, inserted.length(), emitChange);
        return true;
    }

    private void commit(String next, int offset, int removedLength, int insertedLength, boolean emitChange) {
        String oldText = this.text;
        this.text = next;
        String removedText = oldText.substring(offset, offset + removedLength);
        String insertedText = next.substring(offset, offset + insertedLength);
        TextLineIndex.LineSplice splice = lines.apply(offset, removedLength, insertedText);
        version++;
        cursorIndex = clampToCodePointBoundary(this.text, cursorIndex);
        normalizeSelectionBounds();
        editListener.onEdit(new TextChange(offset, removedText, insertedText, splice, version));
        if (emitChange) {
            changeListener.onTextChanged(oldText, this.text);
        }
    }

    public int previousWordBoundary(int index) {
        int position = clampToCodePointBoundary(text, index);
        while (position > 0) {
            int previous = text.offsetByCodePoints(position, -1);
            int codePoint = text.codePointAt(previous);
            if (!Character.isWhitespace(codePoint)) break;
            position = previous;
        }
        if (position <= 0) return 0;

        int previous = text.offsetByCodePoints(position, -1);
        boolean word = isWordCodePoint(text.codePointAt(previous));
        while (position > 0) {
            previous = text.offsetByCodePoints(position, -1);
            int codePoint = text.codePointAt(previous);
            if (Character.isWhitespace(codePoint)) break;
            if (isWordCodePoint(codePoint) != word) break;
            position = previous;
        }
        return position;
    }

    public int nextWordBoundary(int index) {
        int position = clampToCodePointBoundary(text, index);
        int length = text.length();
        while (position < length) {
            int codePoint = text.codePointAt(position);
            if (!Character.isWhitespace(codePoint)) break;
            position = text.offsetByCodePoints(position, 1);
        }
        if (position >= length) return length;

        int codePoint = text.codePointAt(position);
        boolean word = isWordCodePoint(codePoint);
        while (position < length) {
            int cp = text.codePointAt(position);
            if (Character.isWhitespace(cp) || isWordCodePoint(cp) != word) break;
            position = text.offsetByCodePoints(position, 1);
        }
        return position;
    }

    private String trimToMax(String value) {
        return value.length() <= maxLength ? value : value.substring(0, clampToCodePointBoundary(value, maxLength));
    }

    private void normalizeSelectionBounds() {
        if (selectionAnchor >= 0) selectionAnchor = clampToCodePointBoundary(text, selectionAnchor);
        if (selectionFocus >= 0) selectionFocus = clampToCodePointBoundary(text, selectionFocus);
    }

    @FunctionalInterface
    public interface ChangeListener {
        ChangeListener NOOP = (oldText, newText) -> {
        };

        void onTextChanged(String oldText, String newText);
    }

    /**
     * Receives every applied range change; see {@link #onEdit(EditListener)}.
     */
    @FunctionalInterface
    public interface EditListener {
        EditListener NOOP = change -> {
        };

        void onEdit(TextChange change);
    }
}

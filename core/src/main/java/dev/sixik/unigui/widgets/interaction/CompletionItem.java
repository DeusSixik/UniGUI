package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiExample;
import dev.sixik.unigui.api.docs.WikiMethod;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiParameter;
import dev.sixik.unigui.api.docs.WikiReturn;
import dev.sixik.unigui.api.docs.WikiSection;

/**
 * A single completion proposal returned by {@link CompletionProvider}.
 *
 * @param label        text shown in the list; typed letters are matched against it
 * @param insertText   text placed into the document
 * @param detail       short note on the right side of the row
 * @param replaceStart start of the replaced range or {@code -1} to insert at the caret
 * @param replaceEnd   end of the replaced range or {@code -1}
 * @param description  explanation shown under the list while the row is selected
 * @param kind         {@link TokenKind} that colors the row marker, or an empty string
 * @param caretOffset  caret position inside {@code insertText}, or {@code -1} for its end
 * @param continues    whether the list opens again after the item is inserted, for example for the value of a new attribute
 */
@AiDoc(
        summary = "Individual autocompletion suggestion with rich label, insertion text, and replacement range.",
        purpose = "Represents a single candidate item within the CodeEditor autocomplete popup menu.",
        useWhen = {
                "Emitted by CompletionProvider implementations."
        },
        criticalRules = {
                "insertText defines the characters inserted on confirmation."
        },
        related = {"CompletionProvider", "CompletionContext"})
@WikiPage(
        title = "<key:completion.item.title>",
        slug = "completion-item",
        category = "<key:core.widgets.interaction.support.category>",
        summary = "<key:completion.item.summary>",
        order = 360)
@WikiSection(
        title = "<key:completion.item.section.overview.title>",
        markdown = "<key:completion.item.section.overview.body>",
        order = 10)
public record CompletionItem(RichText label,
                             String insertText,
                             RichText detail,
                             int replaceStart,
                             int replaceEnd,
                             String description,
                             String kind,
                             int caretOffset,
                             boolean continues) {
    public CompletionItem(RichText label, String insertText, RichText detail, int replaceStart, int replaceEnd) {
        this(label, insertText, detail, replaceStart, replaceEnd, "", "", -1, false);
    }

    public CompletionItem(String label, String insertText) {
        this(label, insertText, "", -1, -1);
    }

    public CompletionItem(String label, String insertText, String detail, int replaceStart, int replaceEnd) {
        this(RichText.resolve(label == null ? "" : label.trim()), insertText,
                RichText.resolve(detail == null ? "" : detail.trim()), replaceStart, replaceEnd);
    }

    public CompletionItem(RichText label, String insertText) {
        this(label, insertText, RichText.plain(""), -1, -1);
    }

    public CompletionItem {
        label = label == null ? RichText.plain("") : label;
        insertText = insertText == null ? label.plainText() : insertText;
        detail = detail == null ? RichText.plain("") : detail;
        if (replaceStart < 0 || replaceEnd < replaceStart) {
            replaceStart = -1;
            replaceEnd = -1;
        }
        description = description == null ? "" : description.trim();
        kind = kind == null ? "" : kind.trim();
        caretOffset = caretOffset < 0 || caretOffset > insertText.length() ? -1 : caretOffset;
    }

    /**
     * @param text explanation shown under the list
     * @return copy of this item with the explanation
     */
    public CompletionItem describe(String text) {
        return new CompletionItem(label, insertText, detail, replaceStart, replaceEnd, text, kind, caretOffset, continues);
    }

    /**
     * @param value {@link TokenKind} of the row marker
     * @return copy of this item with the marker
     */
    public CompletionItem kind(String value) {
        return new CompletionItem(label, insertText, detail, replaceStart, replaceEnd, description, value, caretOffset,
                continues);
    }

    /**
     * @param offset caret position inside the inserted text
     * @param again  whether the list opens again at that place
     * @return copy of this item with the caret placed
     */
    public CompletionItem caret(int offset, boolean again) {
        return new CompletionItem(label, insertText, detail, replaceStart, replaceEnd, description, kind, offset, again);
    }

    public String labelPlainText() {
        return label.plainText();
    }

    public String detailPlainText() {
        return detail.plainText();
    }

    public boolean hasReplacementRange() {
        return replaceStart >= 0 && replaceEnd >= replaceStart;
    }
}
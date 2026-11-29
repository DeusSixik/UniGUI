package dev.sixik.unigui.api.widget;

import dev.sixik.unigui.api.docs.AiDoc;

/**
 * State of checkbox-like widgets.
 *
 * <p>This enum is used not only by the standard {@code Checkbox}, but also by any controls that
 * need to represent a binary or partially selected state. {@link #INDETERMINATE} is intended for
 * tree lists, batch selection, and settings where child items are only partially selected.</p>
 */
@AiDoc(
        summary = "Tri-state selection enum (UNCHECKED, CHECKED, INDETERMINATE) for checkboxes and toggle controls.",
        purpose = "Represents binary and partially selected states across checkboxes, tree views, and batch-selection controls.",
        useWhen = {"Reading or setting the checked state of a Checkbox or hierarchical selection control."},
        related = {"Widget"}
)
public enum CheckboxState {
    /**
     * Value is off; the check mark is not displayed.
     */
    UNCHECKED,

    /**
     * Value is on; the check mark is displayed as selected.
     */
    CHECKED,

    /**
     * Value is mixed: a subset of child or linked items is selected.
     */
    INDETERMINATE
}
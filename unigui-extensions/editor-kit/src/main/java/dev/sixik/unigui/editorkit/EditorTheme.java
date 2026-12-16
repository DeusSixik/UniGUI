package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.display.Separator;
import dev.sixik.unigui.widgets.docking.DockTheme;
import dev.sixik.unigui.widgets.docking.DockingRoot;
import dev.sixik.unigui.widgets.feedback.ContextMenu;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.Checkbox;
import dev.sixik.unigui.widgets.interaction.NumberField;

/**
 * Appearance of editor chrome and standard inspector controls.
 */
@AiDoc(summary = "Appearance hooks for editor chrome and docking.",
        purpose = "EditorShell and EditorInspector default to EditorTheme.unity(). Supply an EditorTheme implementation for custom appearance. Use the theme's button and number field factories for matching controls in your panels.",
        related = {"EditorShell"})
@WikiPage(title = "EditorTheme", slug = "editor-theme", category = "<key:editor.kit.category>",
        summary = "<key:editor.kit.editor-theme.summary>", order = 30)
@WikiSection(title = "<key:wiki.section.overview.title>", markdown = "<key:editor.kit.editor-theme.overview>", order = 10)
@WikiLink(label = "EditorShell", target = "page:editor-shell")
public interface EditorTheme {
    /**
     * Returns the Unity-inspired dark theme used by Editor Kit by default.
     *
     * @return shared stateless theme that creates fresh controls and docking styles
     */
    @WikiMethod(summary = "Returns the default Unity-inspired dark editor theme.")
    @WikiReturn("the shared editor theme")
    @AiDoc(summary = "Returns the Unity-inspired default used by EditorShell and EditorInspector.")
    static EditorTheme unity() {
        return UnityEditorTheme.INSTANCE;
    }

    /**
     * Provides the editor backdrop.
     *
     * @return color underneath the panes
     */
    default MutableColor workspaceBackground() {
        return new MutableColor(0.13f, 0.14f, 0.16f, 1.0f);
    }

    /**
     * Styles the workspace docking widget.
     *
     * @param dock docking root to configure
     */
    default void styleDock(DockingRoot dock) {
        dock.theme(DockTheme.editor()).tearOffOnDragOut(true);
    }

    /**
     * Creates the divider between editor bars.
     *
     * @return divider between the menu bar and toolbar
     */
    default Widget separator() {
        Box divider = new Box();
        divider.layout(style -> style.widthPercent(100.0f).height(1.0f).flexShrink(0.0f));
        return divider;
    }

    /**
     * Builds a trigger for a top-level menu.
     *
     * @param text top-level menu label
     * @return menu trigger
     */
    default Button menuButton(String text) {
        Button button = new Button(text);
        button.focusable(false);
        button.layout(style -> style.height(20.0f));
        return button;
    }

    /**
     * Builds the visible editor title.
     *
     * @param text editor title
     * @return title widget in the menu bar
     */
    default Widget title(String text) {
        return new Label(text);
    }

    /**
     * Creates a toolbar action button with the theme's control appearance.
     *
     * @param text visible action label
     * @return new button ready to bind to a command
     */
    @WikiMethod(summary = "Creates a toolbar button matching the theme.")
    @WikiReturn("a new button for binding to a command")
    @AiDoc(summary = "Creates a toolbar button with this theme's control appearance.")
    default Button toolbarButton(String text) {
        return new Button(text);
    }

    /**
     * Creates the caption for a standard inspector section or property.
     *
     * @param text          visible caption
     * @param sectionHeader whether this caption heads a section
     * @return new inspector label
     */
    default Label inspectorLabel(String text, boolean sectionHeader) {
        return new Label(text);
    }

    /**
     * Styles the header and activation checkbox of an inspector component.
     *
     * @param header     background surface behind the component controls
     * @param activation optional checkbox that controls component activity
     */
    default void styleInspectorHeader(Box header, Checkbox activation) {
    }

    /**
     * Creates a numeric input with the theme's control appearance.
     *
     * @return new field ready to configure and bind
     */
    @WikiMethod(summary = "Creates a numeric input matching the theme.")
    @WikiReturn("a new numeric input for binding to a property")
    @AiDoc(summary = "Creates a themed numeric input for use with EditorInspector.numberField.")
    default NumberField numberField() {
        return new NumberField();
    }

    /**
     * Sets the vertical space reserved for the menu bar.
     *
     * @return menu bar height in UI units
     */
    default float menuBarHeight() {
        return 26.0f;
    }

    /**
     * Sets the vertical space reserved for the toolbar.
     *
     * @return toolbar height in UI units
     */
    default float toolbarHeight() {
        return 28.0f;
    }

    /**
     * Sets the vertical space reserved for the status bar.
     *
     * @return status bar height in UI units
     */
    default float statusBarHeight() {
        return 20.0f;
    }

    /**
     * Sets the width of the menu command rows.
     *
     * @return menu item width in UI units
     */
    default float menuWidth() {
        return 170.0f;
    }

    /**
     * Applies styling to a newly created menu.
     *
     * @param menu newly created command menu
     */
    default void styleMenu(ContextMenu menu) {
    }

    /**
     * Adds a command to a popup using the current enabled state.
     *
     * @param menu     owning menu
     * @param text     command label
     * @param shortcut optional key binding label, or empty
     * @param enabled  current command availability
     * @param width    item width in UI units
     * @param action   callback to execute
     */
    default void addMenuItem(ContextMenu menu, String text, String shortcut, boolean enabled, float width,
                             Runnable action) {
        Button button = new Button(shortcut.isEmpty() ? text : text + "  " + shortcut);
        button.enabled(enabled);
        button.onClick(event -> action.run());
        menu.item(button);
        button.layout(style -> style.width(width));
    }

    /**
     * Adds a divider between groups of popup items.
     *
     * @param menu  owning menu
     * @param width row width in UI units
     */
    default void addMenuSeparator(ContextMenu menu, float width) {
        Separator separator = new Separator();
        separator.color().setArgb(0xFF505050);
        menu.separator(separator);
        separator.layout(style -> style.width(Math.max(0, width - 4)));
    }

    /**
     * Adds a trigger for a cascading popup submenu.
     *
     * @param menu    owning menu
     * @param text    submenu label
     * @param enabled whether the submenu can open
     * @param width   row width in UI units
     * @param submenu popup to attach to the row
     */
    default void addSubmenu(ContextMenu menu, String text, boolean enabled, float width, ContextMenu submenu) {
        Button button = new Button(text + "  ▶");
        button.enabled(enabled);
        button.layout(style -> style.size(width, 20).flexGrow(0).flexShrink(0));
        menu.submenu(button, submenu);
    }
}

package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.layout.EdgeInsets;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.docking.DockColor;
import dev.sixik.unigui.widgets.docking.DockTheme;
import dev.sixik.unigui.widgets.docking.DockingRoot;
import dev.sixik.unigui.widgets.feedback.ContextMenu;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.Checkbox;
import dev.sixik.unigui.widgets.interaction.NumberField;

/**
 * The Unity Demo's dark editor chrome and compact controls, available independently of the demo.
 */
final class UnityEditorTheme implements EditorTheme {
    /**
     * Stateless preset shared by editor shells and inspectors.
     */
    static final EditorTheme INSTANCE = new UnityEditorTheme();
    /**
     * Opaque color behind the menu bar and dock tab strip.
     */
    private static final ColorView WORKSPACE = MutableColor.fromArgb(0xFF202020);
    /**
     * Opaque background of the active tab and its pane.
     */
    private static final ColorView PANE = MutableColor.fromArgb(0xFF383838);
    /**
     * Opaque background of inactive tabs.
     */
    private static final ColorView INACTIVE_TAB = MutableColor.fromArgb(0xFF262626);
    /**
     * Opaque outline of the dock panes and menus.
     */
    private static final ColorView BORDER = MutableColor.fromArgb(0xFF222222);
    /**
     * Opaque blue accent on selected tabs.
     */
    private static final ColorView ACCENT = MutableColor.fromArgb(0xFF3B78D8);
    /**
     * Opaque blue highlight for hovered actions and split handles.
     */
    private static final ColorView SELECTION = MutableColor.fromArgb(0xFF2C5D88);
    /**
     * Opaque dark blue highlight for pressed menu actions.
     */
    private static final ColorView PRESSED = MutableColor.fromArgb(0xFF204870);
    /**
     * Opaque gray text for labels, menus and inputs.
     */
    private static final ColorView TEXT = MutableColor.fromArgb(0xFFDCDCDC);
    /**
     * Opaque gray text for unavailable actions and secondary text.
     */
    private static final ColorView MUTED_TEXT = MutableColor.fromArgb(0xFF888888);
    /**
     * Opaque bright text for active actions and section headers.
     */
    private static final ColorView BRIGHT_TEXT = MutableColor.fromArgb(0xFFECECEC);
    /**
     * Draws menu labels and shortcuts in separate columns.
     */
    private static final WidgetRender MENU_ROW = WidgetRender.of(MenuRow.class, (draw, row) -> {
        RectView bounds = row.layoutBounds();
        if (bounds.width() <= 0 || bounds.height() <= 0) return;
        boolean highlighted = row.enabled() && (row.hovered() || row.submenu != null && row.submenu.opened());
        boolean pressed = row.enabled() && row.pressed();
        if (pressed || highlighted) {
            draw.roundedRectFilled(bounds.x(), bounds.y(), bounds.width(), bounds.height(), 2,
                    pressed ? PRESSED : SELECTION);
        }
        float x = bounds.x() + 14;
        float width = Math.max(0, bounds.width() - 28);
        if (!row.shortcut.isEmpty() && width > 0) {
            float shortcutWidth = Math.min(width, TextEngine.measureLineWidth(draw.context(), row.shortcut));
            float height = TextEngine.measureTextHeight(draw.context(), row.shortcut);
            TextEngine.drawInline(draw, row.shortcut, x + width - shortcutWidth,
                    bounds.y() + Math.max(0, bounds.height() - height) * 0.5f, shortcutWidth, height,
                    Paint.fill(highlighted || pressed ? BRIGHT_TEXT : MUTED_TEXT));
            width = Math.max(0, width - shortcutWidth - 8);
        }
        if (width <= 0) return;
        RichText label = RichText.plain(row.text());
        float height = TextEngine.measureTextHeight(draw.context(), label);
        draw.pushTextClip(x, bounds.y(), width, bounds.height());
        try {
            ColorView color = !row.enabled() ? MUTED_TEXT : highlighted || pressed ? BRIGHT_TEXT : TEXT;
            TextEngine.drawInline(draw, label, x, bounds.y() + Math.max(0, bounds.height() - height) * 0.5f,
                    width, height, Paint.fill(color));
        } finally {
            draw.popClip();
        }
    });

    /**
     * Keeps construction internal to the preset.
     */
    private UnityEditorTheme() {
    }

    /**
     * Creates a themed menu row with a trailing shortcut or submenu marker.
     *
     * @param text     item label
     * @param shortcut trailing text
     * @param enabled  whether the row accepts input
     * @param submenu  popup whose open state highlights this row, or null for an action
     * @return button ready to add to a popup
     */
    private static MenuRow menuRow(String text, String shortcut, boolean enabled, ContextMenu submenu) {
        MenuRow button = new MenuRow(text, shortcut, submenu);
        button.themeEnabled(false);
        button.enabled(enabled);
        button.renderer(MENU_ROW);
        return button;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public MutableColor workspaceBackground() {
        return new MutableColor().set(WORKSPACE);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void styleDock(DockingRoot dock) {
        DockTheme theme = DockTheme.editor();
        theme.color(DockColor.STRIP_BACKGROUND).set(WORKSPACE);
        theme.color(DockColor.STRIP_BORDER).set(BORDER);
        theme.color(DockColor.TAB_BACKGROUND).set(INACTIVE_TAB);
        theme.color(DockColor.TAB_HOVER).set(PANE);
        theme.color(DockColor.TAB_SELECTED).set(PANE);
        theme.color(DockColor.TAB_SELECTED_INACTIVE).set(INACTIVE_TAB);
        theme.color(DockColor.TAB_ACCENT).set(ACCENT);
        theme.color(DockColor.TAB_ACCENT_INACTIVE).set(ACCENT);
        theme.color(DockColor.TAB_TEXT).set(TEXT);
        theme.color(DockColor.TAB_TEXT_MUTED).set(MUTED_TEXT);
        theme.color(DockColor.CONTENT_BACKGROUND).set(PANE);
        theme.color(DockColor.PANE_BORDER).set(BORDER);
        theme.color(DockColor.SPLIT).set(BORDER);
        theme.color(DockColor.SPLIT_HOVER).set(SELECTION);
        theme.color(DockColor.SPLIT_PRESSED).set(SELECTION);
        theme.splitStyle(DockingRoot.SplitHandleStyle.SEAM).splitThickness(3).tabHeight(22);
        dock.theme(theme).tearOffOnDragOut(true);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Widget separator() {
        Box line = new Box();
        line.themeEnabled(false);
        line.backgroundVisible(true);
        line.background().setArgb(0xFF242424);
        line.borderVisible(false);
        line.layout(style -> style.widthPercent(100).height(1).margin(0, 2));
        return line;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Button menuButton(String text) {
        Button button = new Button(text);
        button.themeEnabled(false);
        button.backgroundVisible(false).borderVisible(false);
        button.focusRingVisible(false);
        button.focusable(false);
        button.textColor().set(TEXT);
        button.layout(style -> style.height(20).padding(5, 0));
        return button;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Widget title(String text) {
        Label title = new Label(text).color(MUTED_TEXT);
        title.layout(style -> style.height(20).padding(16, 0));
        return title;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Button toolbarButton(String text) {
        Button button = new Button(text);
        button.themeEnabled(false);
        button.backgroundVisible(true);
        button.background().setArgb(0xFF4C4C4C);
        button.hoverBackground().setArgb(0xFF5A5A5A);
        button.pressedBackground().setArgb(0xFF3C3C3C);
        button.borderVisible(true);
        button.borderColor().setArgb(0xFF303030);
        button.radius(3);
        button.textPaddingX(8);
        button.textColor().set(BRIGHT_TEXT);
        button.layout(style -> style.height(22));
        return button;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Label inspectorLabel(String text, boolean sectionHeader) {
        Label label = new Label(text);
        if (sectionHeader) {
            label.color(BRIGHT_TEXT);
            label.backgroundVisible(true);
            label.background().setArgb(0xFF3E3E3E);
            label.layout(style -> style.widthPercent(100).height(22).padding(8, 0));
        } else {
            label.color(MutableColor.fromArgb(0xFFBEBEBE));
        }
        return label;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void styleInspectorHeader(Box header, Checkbox activation) {
        header.themeEnabled(false).backgroundVisible(true).borderVisible(true).borderWidth(0.5f);
        header.background().setArgb(0xFF3E3E3E);
        header.borderColor().set(BORDER);
        activation.boxSize(12).checkSize(8);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public NumberField numberField() {
        NumberField field = new NumberField();
        field.themeEnabled(false);
        field.backgroundVisible(true);
        field.background().setArgb(0xFF2A2A2A);
        field.borderVisible(true);
        field.borderColor().set(WORKSPACE);
        field.borderWidth(1);
        field.radius(2);
        field.textColor().set(TEXT);
        field.textPaddingX(4);
        field.layout(style -> style.height(18));
        return field;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public float menuBarHeight() {
        return 22;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public float toolbarHeight() {
        return 30;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public float menuWidth() {
        return 145;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void styleMenu(ContextMenu menu) {
        menu.themeEnabled(false);
        menu.backgroundVisible(true);
        menu.background().set(BORDER);
        menu.borderVisible(true);
        menu.borderColor().setArgb(0xFF2C2C2C);
        menu.borderWidth(1);
        menu.radius(3);
        menu.padding(EdgeInsets.all(3));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void addMenuItem(ContextMenu menu, String text, String shortcut, boolean enabled, float width,
                            Runnable action) {
        MenuRow button = menuRow(text, shortcut, enabled, null);
        button.onClick(event -> action.run());
        menu.item(button);
        button.layout(style -> style.size(width, 19).flexGrow(0).flexShrink(0));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void addSubmenu(ContextMenu menu, String text, boolean enabled, float width, ContextMenu submenu) {
        MenuRow button = menuRow(text, "▶", enabled, submenu);
        button.layout(style -> style.size(width, 19).flexGrow(0).flexShrink(0));
        menu.submenu(button, submenu);
    }

    /**
     * A menu button with a separately drawn keyboard shortcut.
     */
    private static final class MenuRow extends Button {
        /**
         * Keyboard shortcut displayed at the trailing edge, or empty.
         */
        private final RichText shortcut;
        /**
         * Submenu opened from this row, or null when the row executes an action.
         */
        private final ContextMenu submenu;

        /**
         * Stores the display title and optional shortcut for one action.
         *
         * @param text     action label
         * @param shortcut shortcut label, or null or empty for none
         * @param submenu  popup whose open state highlights the row, or null for an action
         */
        MenuRow(String text, String shortcut, ContextMenu submenu) {
            super(text);
            this.shortcut = RichText.plain(shortcut == null ? "" : shortcut);
            this.submenu = submenu;
        }
    }
}

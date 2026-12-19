package dev.sixik.unigui.demo.ui.unity;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.event.PointerEnteredEvent;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.editorkit.InspectorComponent;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.display.CanvasWidget;
import dev.sixik.unigui.widgets.feedback.ContextMenu;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.Tooltip;
import dev.sixik.unigui.widgets.interaction.Button;

import java.util.function.BiConsumer;

/** Adds the Unity demo's Help, Preset and context menu tools to the shared inspector component. */
public class UnityComponentSection extends InspectorComponent {
    /** Width of the context menu in UI units. */
    private static final float MENU_WIDTH = 175;
    /** Optional screen overlay for tooltips and menus. */
    private OverlayLayer overlayLayer;
    /** Help control used as a tooltip anchor. */
    private final Button helpButton;
    /** Preset control in the header. */
    private final Button presetButton;
    /** Opens the optional component context menu. */
    private final Button menuButton;
    /** Currently opened or most recently used component context menu. */
    private ContextMenu contextMenu;
    /** Tooltip for the help button. */
    private Tooltip helpTooltip;
    /** Whether the current press dismissed the already open menu. */
    private boolean closeOnRelease;
    /** Menu state before the next outside press reaches the overlay. */
    private boolean menuOpenLastFrame;
    /** Whether the menu can remove this component. */
    private boolean removable = true;
    /** Optional help action. */
    private Runnable helpAction = () -> {};
    /** Optional preset action. */
    private Runnable presetAction = () -> {};
    /** Optional notification when the menu tool is clicked. */
    private Runnable menuAction = () -> {};
    /** Optional reset action. */
    private Runnable resetAction;
    /** Removes the model component, or null to remove the demo widget. */
    private Runnable removeAction;
    /** Optional action for Copy Component. */
    private Runnable copyAction;
    /** Optional replacement for the Move Down command. */
    private Runnable moveDownAction;
    /** Optional action for Find References. */
    private Runnable findReferencesAction;
    /** Optional action for the Properties item. */
    private Runnable propertiesAction;

    /**
     * Creates the section with overlay discovery on first use.
     *
     * @param title component caption
     * @param icon optional component icon
     * @param hasEnableCheckbox whether to display its activation control
     */
    public UnityComponentSection(String title, CanvasWidget icon, boolean hasEnableCheckbox) {
        this(title, icon, hasEnableCheckbox, null);
    }

    /**
     * Creates the section with custom Unity header tools.
     *
     * @param title component caption
     * @param icon optional component icon
     * @param hasEnableCheckbox whether to display its activation control
     * @param overlayLayer optional overlay for context tools
     */
    public UnityComponentSection(String title, CanvasWidget icon, boolean hasEnableCheckbox, OverlayLayer overlayLayer) {
        super(title == null ? "Component" : title);
        this.overlayLayer = overlayLayer;
        iconWidget(icon);
        toggleable(hasEnableCheckbox);
        if (hasEnableCheckbox) UnityStyles.styleCheckbox(activeCheckbox());

        helpButton = tool((draw, button) -> {
            RectView bounds = button.layoutBounds();
            UnityIcons.drawHelpQuestionMark(draw, bounds.x() + bounds.width() * 0.5f,
                    bounds.y() + bounds.height() * 0.5f, 5, toolColor(button));
        });
        helpButton.onClick(event -> helpAction.run());
        helpButton.on(PointerEnteredEvent.TYPE, event -> ensureTooltip());

        presetButton = tool((draw, button) -> {
            RectView bounds = button.layoutBounds();
            float x = bounds.x() + bounds.width() * 0.5f;
            float y = bounds.y() + bounds.height() * 0.5f;
            ColorView color = toolColor(button);
            draw.addLine(x - 4.5f, y - 2.5f, x + 4.5f, y - 2.5f, color, 1.2f);
            draw.circleFilled(x - 1.5f, y - 4, 3, 3, color);
            draw.addLine(x - 4.5f, y + 2.5f, x + 4.5f, y + 2.5f, color, 1.2f);
            draw.circleFilled(x + 1, y + 1, 3, 3, color);
        });
        presetButton.onClick(event -> presetAction.run());

        menuButton = tool((draw, button) -> {
            RectView bounds = button.layoutBounds();
            float x = bounds.x() + bounds.width() * 0.5f - 1.2f;
            float y = bounds.y() + bounds.height() * 0.5f - 1.2f;
            ColorView color = toolColor(button);
            for (int offset = -4; offset <= 4; offset += 4) draw.circleFilled(x, y + offset, 2.4f, 2.4f, color);
        });
        menuButton.on(PointerPressedEvent.TYPE, true, event -> {
            if (event.currentTarget() == menuButton && event.button() == PointerButton.PRIMARY) {
                closeOnRelease = menuOpenLastFrame || contextMenu != null && contextMenu.opened();
            }
        });
        menuButton.onClick(event -> {
            if (closeOnRelease) {
                if (contextMenu != null) contextMenu.close();
            } else {
                openContextMenu();
            }
            closeOnRelease = false;
            menuAction.run();
        });

        headerWidget(helpButton);
        headerWidget(presetButton);
        headerWidget(menuButton);
        if (overlayLayer != null) ensureTooltip();
    }

    /** {@inheritDoc} */
    @Override
    public void tick(FrameContext frame) {
        super.tick(frame);
        menuOpenLastFrame = contextMenu != null && contextMenu.opened();
    }

    /**
     * Creates a compact icon tool.
     *
     * @param icon renderer for the icon and its current visual state
     * @return button ready to receive an action
     */
    private static Button tool(BiConsumer<DrawScope, Button> icon) {
        Button button = new Button();
        button.themeEnabled(false);
        button.backgroundVisible(false).borderVisible(false);
        button.focusRingVisible(false);
        button.focusable(false);
        button.layout(style -> style.size(16, 16).flexShrink(0));
        button.renderer(WidgetRender.of(Button.class, (draw, current) -> {
            RectView bounds = current.layoutBounds();
            if (current.pressed() || current.hovered()) {
                draw.roundedRectFilled(bounds.x(), bounds.y(), bounds.width(), bounds.height(), 2,
                        current.pressed() ? UnityStyles.BG_WORKSPACE : UnityStyles.BG_HEADER_HOVER);
            }
            icon.accept(draw, current);
        }));
        return button;
    }

    /**
     * Resolves the icon tint for a utility button.
     *
     * @param button utility control being drawn
     * @return foreground color of the icon
     */
    private static ColorView toolColor(Button button) {
        return button.hovered() ? UnityStyles.TEXT_PRIMARY : UnityStyles.TEXT_MUTED;
    }

    /** Resolves the overlay from the mounted section when none was supplied. */
    private void resolveOverlay() {
        if (overlayLayer != null) return;
        for (Widget parent = parent(); parent != null; parent = parent.parent()) {
            if (parent instanceof OverlayLayer overlay) {
                overlayLayer = overlay;
                return;
            }
        }
    }

    /** Creates and attaches the tool's tooltip once an overlay is available. */
    private void ensureTooltip() {
        resolveOverlay();
        if (overlayLayer == null || helpTooltip != null) return;
        helpTooltip = new Tooltip(helpButton, "Open Reference for " + title());
        UnityStyles.styleTooltip(helpTooltip);
        overlayLayer.addOverlay(helpTooltip);
    }

    /** Builds a new context menu using the current native reorder permissions. */
    private void openContextMenu() {
        resolveOverlay();
        if (overlayLayer == null) return;
        if (contextMenu != null && contextMenu.opened()) contextMenu.close();
        contextMenu = new ContextMenu();
        UnityStyles.styleContextMenu(contextMenu);
        menuItem("Reset", true, resetAction);
        UnityStyles.addContextMenuSeparator(contextMenu, MENU_WIDTH);
        menuItem("Move to Front", false, null);
        menuItem("Move to Back", false, null);
        menuItem("Move Up", canMove(-1), () -> move(-1));
        menuItem("Move Down", canMove(1), () -> {
            if (!canMove(1)) return;
            if (moveDownAction == null) move(1);
            else moveDownAction.run();
        });
        menuItem("Copy Component", true, copyAction);
        menuItem("Paste Component As New", false, null);
        menuItem("Paste Component Values", false, null);
        UnityStyles.addContextMenuSeparator(contextMenu, MENU_WIDTH);
        menuItem("Find References In Scene", true, findReferencesAction);
        UnityStyles.addContextMenuSeparator(contextMenu, MENU_WIDTH);
        menuItem("Properties...", true, propertiesAction);
        menuItem("Remove Component", removable, () -> {
            if (!removable) return;
            if (removeAction == null) removeSelf();
            else removeAction.run();
        });
        RectView bounds = menuButton.layoutBounds();
        overlayLayer.addOverlay(contextMenu);
        overlayLayer.applyQueuedMutations();
        contextMenu.openAt(bounds.right() - MENU_WIDTH, bounds.bottom() + 2);
    }

    /**
     * Adds a row to the component's context menu.
     *
     * @param text row label
     * @param enabled whether the row can be clicked
     * @param action optional callback
     */
    private void menuItem(String text, boolean enabled, Runnable action) {
        UnityStyles.addContextMenuItem(contextMenu, text, enabled, MENU_WIDTH, action);
    }

    /**
     * Adds an application control to the property body.
     *
     * @param row unattached property widget
     */
    public void addPropertyRow(Widget row) {
        contentHost().addChild(row);
    }

    /** @return the button opening the component context menu */
    public Button menuButton() {
        return menuButton;
    }

    /** @return the Help header control */
    public Button helpButton() {
        return helpButton;
    }

    /** @return the Preset header control */
    public Button presetButton() {
        return presetButton;
    }

    /** @return the latest built context menu, or null before first opening */
    public ContextMenu contextMenu() {
        return contextMenu;
    }

    /** @return the help tooltip, or null before an overlay is available */
    public Tooltip helpTooltip() {
        return helpTooltip;
    }

    /**
     * Configures whether the component menu may remove this section.
     *
     * @param allowed true to allow removal
     */
    void removable(boolean allowed) {
        removable = allowed;
    }

    /**
     * Sets the model removal action.
     *
     * @param action removes the model component, or null to remove only the demo widget
     * @return this section
     */
    public UnityComponentSection onRemove(Runnable action) {
        removeAction = action;
        return this;
    }

    /**
     * Sets the Help action.
     *
     * @param action help callback
     * @return this section
     */
    public UnityComponentSection onHelp(Runnable action) {
        helpAction = action == null ? () -> {} : action;
        return this;
    }

    /**
     * Sets the Preset action.
     *
     * @param action preset callback
     * @return this section
     */
    public UnityComponentSection onPreset(Runnable action) {
        presetAction = action == null ? () -> {} : action;
        return this;
    }

    /**
     * Sets the notification for the menu button.
     *
     * @param action notified on click
     * @return this section
     */
    public UnityComponentSection onMenu(Runnable action) {
        menuAction = action == null ? () -> {} : action;
        return this;
    }

    /**
     * Sets the Reset context action.
     *
     * @param action reset callback
     * @return this section
     */
    public UnityComponentSection onReset(Runnable action) {
        resetAction = action;
        return this;
    }

    /**
     * Sets the Copy context action.
     *
     * @param action copy callback
     * @return this section
     */
    public UnityComponentSection onCopy(Runnable action) {
        copyAction = action;
        return this;
    }

    /**
     * Sets the Move Down context action.
     *
     * @param action callback used when moving down is allowed, or null to use the native move
     * @return this section
     */
    public UnityComponentSection onMoveDown(Runnable action) {
        moveDownAction = action;
        return this;
    }

    /**
     * Sets the Find References context action.
     *
     * @param action callback that finds scene references
     * @return this section
     */
    public UnityComponentSection onFindReferences(Runnable action) {
        findReferencesAction = action;
        return this;
    }

    /**
     * Sets the Properties context action.
     *
     * @param action callback for the properties command
     * @return this section
     */
    public UnityComponentSection onProperties(Runnable action) {
        propertiesAction = action;
        return this;
    }

    /** Removes this demo section and dismisses its associated overlays. */
    public void removeSelf() {
        if (contextMenu != null) contextMenu.close();
        if (helpTooltip != null && overlayLayer != null) overlayLayer.removeOverlay(helpTooltip);
        if (parent() instanceof ChildContainer panel) {
            panel.removeChild(this);
            panel.applyQueuedMutations();
        }
    }

    /** Reattaches the tooltip when the Inspector restores a previously removed component. */
    void restoreHelpTooltip() {
        if (helpTooltip != null && overlayLayer != null && helpTooltip.parent() != overlayLayer) {
            overlayLayer.addOverlay(helpTooltip);
        }
    }
}

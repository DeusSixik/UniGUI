package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.editor.CommandManager;
import dev.sixik.unigui.api.editor.KeyBinding;
import dev.sixik.unigui.api.input.InputHandle;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawCommandType;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.display.Separator;
import dev.sixik.unigui.widgets.docking.DockColor;
import dev.sixik.unigui.widgets.docking.DockLayoutSnapshot;
import dev.sixik.unigui.widgets.docking.DockingRoot;
import dev.sixik.unigui.widgets.feedback.ContextMenu;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.TextInput;
import dev.sixik.unigui.widgets.navigation.Menu;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class EditorShellTest {
    /**
     * The shared dark preset applies to new shells and each dock can be customized locally.
     */
    @Test
    void defaultTheme_usesUnityChromeWithIndependentDockColors() {
        EditorShell shell = EditorShell.builder()
                .panel(new EditorShell.Panel("main", "Main", EditorWorkspace.Slot.CENTER, overlay -> new Box()))
                .build();
        EditorShell other = EditorShell.builder().build();

        assertSame(EditorTheme.unity(), shell.theme());
        assertEquals(22.0f, shell.dock().tabHeight(), 0.0f);
        assertEquals(3.0f, shell.dock().splitHandleThickness(), 0.0f);
        assertEquals(DockingRoot.SplitHandleStyle.SEAM, shell.dock().splitHandleStyle());
        assertEquals(0xFF383838, shell.dock().theme().color(DockColor.CONTENT_BACKGROUND).toArgbInt());
        assertEquals(0xFF3B78D8, shell.dock().theme().color(DockColor.TAB_ACCENT).toArgbInt());
        assertEquals(0xFF222222, shell.buildMenu("Window").background().toArgbInt());
        assertEquals(0xFF4C4C4C, shell.theme().toolbarButton("Frame").background().toArgbInt());
        assertEquals(0xFF2A2A2A, shell.theme().numberField().background().toArgbInt());

        shell.dock().theme().color(DockColor.CONTENT_BACKGROUND).setArgb(0xFFFFFFFF);
        shell.theme().workspaceBackground().setArgb(0xFFFFFFFF);
        assertEquals(0xFF383838, other.dock().theme().color(DockColor.CONTENT_BACKGROUND).toArgbInt());
        assertEquals(0xFF202020, other.theme().workspaceBackground().toArgbInt());
    }

    /**
     * An application can still supply its own visual defaults.
     */
    @Test
    void suppliedTheme_overridesDefaultDockingAppearance() {
        EditorTheme custom = new EditorTheme() {
            /** {@inheritDoc} */
            @Override
            public void styleDock(DockingRoot dock) {
                EditorTheme.super.styleDock(dock);
                dock.tabHeight(34);
            }
        };
        EditorShell shell = EditorShell.builder().theme(custom).build();

        assertSame(custom, shell.theme());
        assertEquals(34.0f, shell.dock().tabHeight(), 0.0f);
    }

    @Test
    void layoutSwitch_windowMenuReopensSamePanel() {
        TextInput inspector = new TextInput("State kept between layouts");
        EditorShell shell = EditorShell.builder()
                .panel(new EditorShell.Panel("main", "Main", EditorWorkspace.Slot.CENTER, overlay -> new Box()))
                .panel(new EditorShell.Panel("inspect", "Inspector", EditorWorkspace.Slot.RIGHT, overlay -> inspector))
                .layout("Default", () -> new EditorLayout().center("main").right(0.3f, "inspect").build())
                .layout("Main only", () -> new EditorLayout().center("main").build())
                .build();
        DockLayoutSnapshot saved = shell.dock().manager().snapshot();
        assertEquals(List.of("Default", "Main only"), shell.layoutNames());

        shell.applyLayout("Main only");
        assertNull(shell.dock().findPane("inspect"));
        ((Button) shell.buildMenu("Window").itemWidgets().get(1)).click();
        assertSame(inspector, shell.dock().findPane("inspect").content());
        assertEquals("inspect", shell.dock().manager().snapshot().activePaneId());

        shell.restoreLayout(saved);
        assertEquals("", shell.currentLayout());
        assertEquals(saved, shell.dock().manager().snapshot());
    }

    @Test
    void switchLayout_keepsTheArrangementOfEachLayout() {
        EditorShell shell = EditorShell.builder()
                .panel(new EditorShell.Panel("main", "Main", EditorWorkspace.Slot.CENTER, overlay -> new Box()))
                .panel(new EditorShell.Panel("inspect", "Inspector", EditorWorkspace.Slot.RIGHT, overlay -> new Box()))
                .layout("First", () -> new EditorLayout().center("main").build())
                .layout("Second", () -> new EditorLayout().center("inspect").build())
                .build();
        shell.openPanel("inspect");
        shell.switchLayout("Second");
        assertNull(shell.dock().findPane("main"));
        shell.switchLayout("First");
        assertTrue(shell.isOpen("inspect"), "the panel opened by the user is still there");

        shell.applyLayout("First");
        assertFalse(shell.isOpen("inspect"), "applying a layout resets it");
        shell.switchLayout("Second");
        shell.switchLayout("First");
        assertFalse(shell.isOpen("inspect"));
        assertThrows(IllegalArgumentException.class, () -> shell.switchLayout("Third"));
    }

    @Test
    void documentBar_liesBetweenTheMenuAndTheWorkspace() {
        Box bar = new Box();
        bar.layout(style -> style.widthPercent(100.0f).height(20.0f));
        EditorShell shell = EditorShell.builder().title("Test")
                .panel(new EditorShell.Panel("main", "Main", EditorWorkspace.Slot.CENTER, overlay -> new Box()))
                .layout("Default", () -> new EditorLayout().center("main").build())
                .documentBar(owner -> bar)
                .build();
        layoutMenus(shell);
        assertTrue(bar.layoutBounds().y() >= shell.theme().menuBarHeight(), "below the menu");
        assertEquals(600.0f, bar.layoutBounds().width(), 0.5f);
        assertTrue(shell.dock().layoutBounds().y() >= bar.layoutBounds().y() + 20.0f, "above the panes");
    }

    @Test
    void commandAvailability_appliesToMenuAndHotkeyWithoutInterceptingText() {
        AtomicInteger runs = new AtomicInteger();
        AtomicBoolean available = new AtomicBoolean(false);
        CommandManager commands = new CommandManager();
        commands.register("reset", "Reset", runs::incrementAndGet).enabledWhen(available::get);
        commands.bind("reset", KeyCodes.D, KeyModifiers.CONTROL);
        TextInput input = new TextInput("");
        EditorShell shell = EditorShell.builder().commands(commands).menu("Edit", "reset")
                .panel(new EditorShell.Panel("text", "Text", EditorWorkspace.Slot.CENTER, overlay -> input))
                .build();

        assertFalse(shell.buildMenu("Edit").itemWidgets().get(0).enabled());
        DefaultUIContext context = new DefaultUIContext();
        ((WidgetBase) shell.root()).setUiContextInternal(context);
        InputHandle keys = new InputHandle(shell.root(), context);
        context.focusManager().requestFocus(shell.root());
        assertFalse(keys.keyPressed(KeyCodes.D, 0, KeyModifiers.CONTROL));
        keys.keyReleased(KeyCodes.D, 0, KeyModifiers.CONTROL);

        available.set(true);
        ((Button) shell.buildMenu("Edit").itemWidgets().get(0)).click();
        assertTrue(keys.keyPressed(KeyCodes.D, 0, KeyModifiers.CONTROL));
        keys.keyReleased(KeyCodes.D, 0, KeyModifiers.CONTROL);
        assertEquals(2, runs.get());

        context.focusManager().requestFocus(input);
        keys.keyPressed(KeyCodes.D, 0, KeyModifiers.CONTROL);
        assertEquals(2, runs.get());
    }

    /** With the option enabled, chords unused by text run while typing and the field keeps its own editing keys. */
    @Test
    void shortcutsInTextFields_leaveEditingKeysToTheField() {
        CommandManager commands = new CommandManager();
        for (String chord : List.of("Ctrl+S", "Ctrl+Z", "Ctrl+C", "Alt+Up", "Delete", "F2")) {
            commands.register(chord, chord, () -> {
            });
            commands.bind(chord, KeyBinding.parse(chord));
        }
        TextInput input = new TextInput("");
        EditorShell shell = EditorShell.builder().commands(commands).shortcutsInTextFields()
                .panel(new EditorShell.Panel("text", "Text", EditorWorkspace.Slot.CENTER, overlay -> input))
                .build();

        assertTrue(shell.handleKey(KeyCodes.S, KeyModifiers.CONTROL, input));
        assertTrue(shell.handleKey(KeyCodes.UP, KeyModifiers.ALT, input));
        assertFalse(shell.handleKey(KeyCodes.Z, KeyModifiers.CONTROL, input));
        assertFalse(shell.handleKey(KeyCodes.C, KeyModifiers.CONTROL, input));
        assertFalse(shell.handleKey(KeyCodes.DELETE, 0, input));
        assertFalse(shell.handleKey(KeyCodes.F2, 0, input));
        assertTrue(shell.handleKey(KeyCodes.DELETE, 0, shell.root()));
    }

    /** Menus from a source follow its current entries, and the status bar is created on request. */
    @Test
    void menuSourceAndStatusBar_areAddedToTheShell() {
        CommandManager commands = new CommandManager();
        commands.register("one", "One", () -> {
        });
        Menu tools = new Menu("Tools");
        Box status = new Box();
        EditorShell shell = EditorShell.builder().commands(commands).menusFrom(() -> List.of(tools))
                .statusBar(EditorShell.Toolbar.RIGHT, owner -> status)
                .build();

        assertEquals(0, shell.buildMenu("Tools").itemCount());
        tools.command("one");
        assertEquals(1, shell.buildMenu("Tools").itemCount());
        assertNotNull(status.parent());
    }

    /** Combines both declaration styles and resolves command metadata each time the popup is built. */
    @Test
    void menuDeclarations_appendItemsAndReadCurrentCommandState() {
        AtomicBoolean enabled = new AtomicBoolean(false);
        AtomicBoolean checked = new AtomicBoolean(false);
        AtomicInteger runs = new AtomicInteger();
        CommandManager commands = new CommandManager();
        commands.register("toggle", "Toggle Grid", runs::incrementAndGet)
                .enabledWhen(enabled::get).checkedWhen(checked::get);
        commands.bind("toggle", KeyCodes.R, KeyModifiers.CONTROL);
        EditorShell shell = EditorShell.builder().commands(commands).theme(new EditorTheme() {})
                .menu("View", "missing", "toggle")
                .menu("View", menu -> menu.separator().action("Reset", runs::incrementAndGet))
                .build();

        ContextMenu popup = shell.buildMenu("View");
        assertEquals("Toggle Grid  Ctrl+R", popup.itemButton(0).text());
        assertFalse(popup.itemButton(0).enabled());
        assertInstanceOf(Separator.class, popup.itemWidgets().get(1));
        assertEquals("Reset", popup.itemButton(1).text());

        enabled.set(true);
        checked.set(true);
        popup = shell.buildMenu("View");
        assertEquals("✓ Toggle Grid  Ctrl+R", popup.itemButton(0).text());
        assertTrue(popup.itemButton(0).enabled());
        popup.itemButton(0).click();
        popup.itemButton(1).click();
        assertEquals(2, runs.get());
    }

    /** Hovering opens the custom Window submenu and keeps its parent row highlighted during traversal. */
    @Test
    void windowMenu_keepsPaneEntriesAndOpensTheConfiguredSubmenu() {
        AtomicInteger resets = new AtomicInteger();
        Menu layouts = new Menu("Layouts").action("Reset Layout", resets::incrementAndGet);
        EditorShell shell = EditorShell.builder()
                .panel(new EditorShell.Panel("main", "Main", EditorWorkspace.Slot.CENTER, overlay -> new Box()))
                .menu(new Menu("Window").submenu(layouts))
                .build();
        layouts.clear();
        DefaultUIContext context = new DefaultUIContext();
        ((WidgetBase) shell.root()).setUiContextInternal(context);
        InputHandle input = new InputHandle(shell.root(), context);
        shell.openMenu("Window", new MutableRect(10, 0, 60, 20));
        layoutMenus(shell);
        ContextMenu window = openedMenu(shell, null);

        assertEquals("Main", window.itemButton(0).text());
        assertInstanceOf(Separator.class, window.itemWidgets().get(1));
        Button trigger = window.itemButton(1);
        assertEquals("Layouts", trigger.text());
        assertFalse(highlighted(trigger));
        hoverMenuItem(input, trigger);
        layoutMenus(shell);
        ContextMenu submenu = openedMenu(shell, window);
        assertEquals("Reset Layout", submenu.itemButton(0).text());
        hoverMenuItem(input, submenu.itemButton(0));
        assertFalse(trigger.hovered());
        assertTrue(highlighted(trigger));

        hoverMenuItem(input, window.itemButton(0));
        assertFalse(submenu.opened());
        assertFalse(highlighted(trigger));
        hoverMenuItem(input, trigger);
        layoutMenus(shell);
        clickMenuItem(input, submenu.itemButton(0));
        assertEquals(1, resets.get());
        assertFalse(window.opened());
        assertFalse(submenu.opened());
    }

    /** Rejects recursive menu models while assembling the shell. */
    @Test
    void menuDefinitions_rejectAncestorCycles() {
        Menu file = new Menu("File");
        file.submenu("Recent", recent -> recent.submenu(file));
        assertThrows(IllegalArgumentException.class, () -> EditorShell.builder().menu(file).build());
    }

    /**
     * Measures and positions the shell including its popup overlays.
     *
     * @param shell editor under test
     */
    private static void layoutMenus(EditorShell shell) {
        shell.root().measure(new LayoutContext(600, 400));
        shell.root().arrange(new MutableRect(0, 0, 600, 400));
    }

    /**
     * Finds the currently visible popup in the editor overlay.
     *
     * @param shell editor hosting the menu
     * @param parent menu to exclude when looking up a submenu, or null
     * @return visible popup
     */
    private static ContextMenu openedMenu(EditorShell shell, ContextMenu parent) {
        return shell.overlay().children().stream().filter(ContextMenu.class::isInstance)
                .map(ContextMenu.class::cast).filter(menu -> menu != parent && menu.opened())
                .findFirst().orElseThrow();
    }

    /**
     * Checks the themed row's draw commands for its blue selection background.
     *
     * @param button row to render
     * @return whether the theme drew the highlight
     */
    private static boolean highlighted(Button button) {
        DefaultRenderContext context = new DefaultRenderContext(new DrawList());
        button.renderCached(context);
        return context.drawList().commands().stream().anyMatch(command ->
                command.type() == DrawCommandType.ROUNDED_RECT && command.paint().color().toArgbInt() == 0xFF2C5D88);
    }

    /**
     * Moves the pointer to a menu item without clicking it.
     *
     * @param input editor input dispatcher
     * @param button laid-out menu item
     */
    private static void hoverMenuItem(InputHandle input, Button button) {
        var bounds = button.layoutBounds();
        input.pointerMoved(bounds.x() + bounds.width() * 0.5f, bounds.y() + bounds.height() * 0.5f, 0);
    }

    /**
     * Activates a menu row through pointer input.
     *
     * @param input editor input dispatcher
     * @param button laid-out menu item
     */
    private static void clickMenuItem(InputHandle input, Button button) {
        var bounds = button.layoutBounds();
        float x = bounds.x() + bounds.width() * 0.5f;
        float y = bounds.y() + bounds.height() * 0.5f;
        input.pointerPressed(x, y, 0, PointerButton.PRIMARY);
        input.pointerReleased(x, y, 0, PointerButton.PRIMARY);
    }
}

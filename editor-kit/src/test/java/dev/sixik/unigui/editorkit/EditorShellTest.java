package dev.sixik.unigui.editorkit;

import dev.sixik.unigui.api.editor.CommandManager;
import dev.sixik.unigui.api.input.InputHandle;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.docking.DockColor;
import dev.sixik.unigui.widgets.docking.DockLayoutSnapshot;
import dev.sixik.unigui.widgets.docking.DockingRoot;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.TextInput;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EditorShellTest {
    /** The shared dark preset applies to new shells and each dock can be customized locally. */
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

    /** An application can still supply its own visual defaults. */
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
}

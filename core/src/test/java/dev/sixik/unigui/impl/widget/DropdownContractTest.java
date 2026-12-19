package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.widgets.interaction.DropDownBox;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DropdownContractTest {
    @Test
    void replacingOptionsRefreshesTheHeaderEvenWhenTheSelectedIndexIsUnchanged() {
        var combo = new ComboBox().placeholder("Choose").items("GUI Scale").silentSelectedIndex(0);
        int[] events = {0};
        combo.onSelectionChanged(event -> events[0]++);
        combo.items("GUI Auto: 4|GUI 1");
        assertEquals("GUI Auto: 4", combo.headerButton().text());
        combo.removeItem(0);
        assertEquals("GUI 1", combo.headerButton().text());
        combo.richItems(java.util.List.of(dev.sixik.unigui.api.text.RichText.plain("GUI Off")));
        assertEquals("GUI Off", combo.headerButton().text());
        combo.items(java.util.List.of());
        assertEquals("Choose", combo.headerButton().text());
        assertEquals(0, events[0]);
    }

    @Test
    void headerUsesOneChevronAcrossOpenAndClose() {
        var dropdown = new DropDownBox().headerText("Options");
        for (var mode : ComboBox.DropDownMode.values()) {
            dropdown.dropDownMode(mode);
            for (boolean opened : new boolean[]{false, true, false}) {
                dropdown.opened(opened);
                var button = dropdown.headerButton();
                assertTrue(button.chevronVisible());
                assertEquals(opened, button.chevronUp());
                assertEquals("Options", button.text());
            }
        }
    }

    @Test
    void contentFollowsTheActualScrollSlotAcrossFailureAndTransfer() {
        var dropdown = new DropDownBox();
        var child = new Box();
        dropdown.content(child);
        assertThrows(IllegalArgumentException.class, () -> dropdown.content(dropdown.contentScroll()));
        assertSame(child, dropdown.content());
        var next = new Box();
        next.addChild(child);
        next.applyQueuedMutations();
        assertNull(dropdown.content());
        assertSame(next, child.parent());
    }

    @Test
    void inlineIndicatorCanBeHiddenAndResetWhileOpen() {
        var combo = new ComboBox().placeholder("Select");
        assertNull(combo.headerIndicator());
        assertTrue(combo.headerButton().chevronVisible());
        combo.headerIndicator("!").opened(true);
        assertEquals("Select!", combo.headerButton().text());
        assertFalse(combo.headerButton().chevronVisible());
        combo.headerIndicator("");
        assertEquals("Select", combo.headerButton().text());
        assertFalse(combo.headerButton().chevronVisible());
        combo.headerIndicator((String) null);
        assertTrue(combo.headerButton().chevronVisible());
        assertTrue(combo.headerButton().chevronUp());
        combo.opened(false);
        assertFalse(combo.headerButton().chevronUp());
    }
}

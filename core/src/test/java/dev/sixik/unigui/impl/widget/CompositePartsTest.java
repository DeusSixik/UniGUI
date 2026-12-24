package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.event.PointerEnteredEvent;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.widgets.navigation.TreeView;
import dev.sixik.unigui.xaml.Xaml;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.sixik.unigui.api.style.StyleKeys.*;
import static dev.sixik.unigui.api.style.WidgetState.*;
import static org.junit.jupiter.api.Assertions.*;

class CompositePartsTest {
    private static final String XML = """
            <StylePack id="shop">
              <Style target="ComboBox" id="list">
                <Part name="Header"><Setter property="background" value="#FF0000"/></Part>
                <Part name="Arrow"><Setter property="color" value="#00FF00"/></Part>
                <Part name="Popup"><Setter property="background" value="#0000FF"/></Part>
                <Part name="Option">
                  <State name="CHECKED+HOVERED"><Setter property="background" value="#FF00FF"/></State>
                </Part>
              </Style>
              <Style target="TreeView" id="files">
                <Part name="Row">
                  <State name="SELECTED+HOVERED">
                    <Setter property="selectedColor" value="#FF0000"/>
                    <Setter property="radius" value="7"/>
                  </State>
                </Part>
                <Part name="Expander">
                  <State name="SELECTED+HOVERED"><Setter property="color" value="#00FF00"/></State>
                </Part>
              </Style>
            </StylePack>""";

    private final DrawList list = new DrawList();
    private final DefaultRenderContext render = new DefaultRenderContext(list);
    private final DefaultUIContext ui = new DefaultUIContext().theme(StylePack.from(
            StylePackXml.toXmlString(StylePack.from(XML))));

    private void layout(WidgetBase widget) {
        widget.measure(new LayoutContext(180, 140));
        widget.arrange(new MutableRect(0, 0, 180, 140));
    }

    private long drawn(WidgetBase widget, String hex) {
        list.clear();
        widget.renderCached(render);
        var color = MutableColor.fromHex(hex);
        return list.commands().stream().filter(c -> c.paint() != null && c.paint().color() != null)
                .map(c -> c.paint().color())
                .filter(c -> c.r() == color.r() && c.g() == color.g() && c.b() == color.b()).count();
    }

    @Test
    void dropdownUsesTheOutermostLayerWithinItsScreenUnlessExplicitlyOverridden() {
        for (boolean isolated : List.of(false, true)) {
            var combo = new ComboBox().items(List.of("A", "B"));
            var inner = new OverlayLayer(combo);
            var screen = isolated ? OverlayLayer.isolated(inner) : new OverlayLayer(inner);
            var editor = new OverlayLayer(screen);
            editor.setUiContextInternal(ui);
            combo.open();
            layout(editor);
            assertSame(isolated ? screen : editor, combo.dropDownPopup().parent());
            combo.useOverlay(inner);
            layout(editor);
            assertSame(inner, combo.dropDownPopup().parent());
            editor.dispose();
        }
    }

    @Test
    void popupAndOptionsKeepTheirOwnerAcrossOverlayAndStyleScope() {
        var parent = new VBox();
        var combo = new ComboBox().items(List.of("A", "B")).silentSelectedIndex(0);
        parent.addChild(combo);
        parent.applyQueuedMutations();
        var layer = new OverlayLayer().content(parent);
        layer.setUiContextInternal(ui);
        combo.useOverlay(layer).open();
        layout(layer);
        assertSame(combo.dropDownPopup(), combo.optionsHost().parent());
        assertEquals(1, drawn(combo.headerButton(), "#FF0000"));
        assertEquals(2, drawn(combo.headerButton(), "#00FF00"));
        assertEquals(1, drawn(combo.optionsHost(), "#0000FF"));
        var first = combo.optionButton(0);
        var second = combo.optionButton(1);
        first.handle(new PointerEnteredEvent(first, 1, 1, 1, 1, 7));
        assertSame(CHECKED.and(HOVERED), first.activeState());
        assertEquals(1, drawn(first, "#FF00FF"));
        assertEquals(0, drawn(second, "#FF00FF"));
        var rule = new MutableStyle().put(COMBO_OPTION_BACKGROUND, MutableColor.fromHex("#00FF00"));
        parent.localStyle("ComboBox", rule);
        assertEquals(1, drawn(first, "#00FF00"));
        rule.put(COMBO_OPTION_BACKGROUND, MutableColor.fromHex("#FFFF00"));
        assertEquals(1, drawn(first, "#FFFF00"));
        combo.styleScope(true);
        assertEquals(1, drawn(first, "#FF00FF"));
        ui.theme(StylePack.from(XML.replace("#FF00FF", "#00FFFF")));
        assertEquals(1, drawn(first, "#00FFFF"));
    }

    @Test
    void directlyCustomizedButtonKeepsPriorityOverOwnerAndShowsItsOrigin() {
        var combo = new ComboBox();
        combo.setUiContextInternal(ui);
        var header = combo.headerButton();
        header.style(style -> style.put(BACKGROUND_COLOR, MutableColor.fromHex("#0000FF")));
        layout(combo);
        assertEquals(1, drawn(header, "#0000FF"));
        var sources = combo.explainPart(COMBO_HEADER_BACKGROUND, header);
        assertEquals("Inline", sources.get(0).layer());
        assertSame(header, sources.get(0).owner());
        assertTrue(sources.stream().anyMatch(s -> s.owner() == combo && s.layer().equals("Theme list")));
        header.styleClear();
        assertEquals(1, drawn(header, "#FF0000"));
    }

    @Test
    void optionPreviewNeverOpensTheModelOrEmitsEvents() {
        for (var mode : ComboBox.DropDownMode.values()) {
            var combo = new ComboBox().items(List.of("A", "B")).dropDownMode(mode).silentSelectedIndex(0);
            var layer = new OverlayLayer().content(combo);
            layer.setUiContextInternal(ui);
            layout(layer);
            int[] changes = {0};
            combo.onSelectionChanged(e -> changes[0]++);
            combo.dropDownPopup().onOpenChanged(() -> changes[0]++);
            var option = combo.optionButton(1);
            option.previewStyleState(CHECKED.and(HOVERED));
            layout(layer);
            assertEquals(1, drawn(option, "#FF00FF"), mode.name());
            assertFalse(combo.opened());
            assertFalse(combo.dropDownPopup().opened());
            assertFalse(option.checked());
            assertTrue(combo.optionButton(0).checked());
            assertSame(CHECKED, combo.optionButton(0).activeState());
            option.previewStyleState(null);
            assertEquals(0, changes[0]);
            assertEquals(0, combo.selectedIndex());
            assertSame(NORMAL, option.activeState());
            assertNotEquals(Visibility.VISIBLE, mode == ComboBox.DropDownMode.INLINE
                    ? combo.optionsHost().visibility() : combo.dropDownPopup().visibility());
        }
    }

    @Test
    void lastOptionIsRevealedAndLiveRestoresTheOriginalScroll() {
        var combo = new ComboBox().items(List.of("A", "B", "C", "D", "E", "F")).maxVisibleOptions(2);
        var layer = new OverlayLayer().content(combo);
        layer.setUiContextInternal(ui);
        combo.open();
        layout(layer);
        var scroll = combo.optionsScroll();
        scroll.scrollTo(0, 10);
        assertEquals(10, scroll.scrollY());
        var last = combo.optionButton(5);
        last.previewStyleState(HOVERED);
        layout(layer);
        assertTrue(scroll.scrollY() > 10);
        assertTrue(last.layoutBounds().bottom() <= scroll.layoutBounds().bottom() + 0.01f);
        last.previewStyleState(null);
        assertEquals(10, scroll.scrollY());
        assertTrue(combo.opened());
    }

    @Test
    void disabledOwnerAndFallbackWithoutOverlayKeepTheRealStates() {
        var combo = new ComboBox().items(List.of("A", "B"));
        combo.enabled(false);
        assertSame(DISABLED, combo.headerButton().activeState());
        var option = combo.optionButton(1);
        assertSame(DISABLED, option.activeState());
        option.previewStyleState(HOVERED);
        layout(combo);
        assertSame(combo, combo.optionsHost().parent());
        assertEquals(Visibility.VISIBLE, combo.optionsHost().visibility());
        assertSame(HOVERED, option.activeState());
        option.previewStyleState(null);
        layout(combo);
        assertSame(DISABLED, option.activeState());
        assertFalse(combo.opened());
        assertThrows(IllegalArgumentException.class, () -> combo.partValue(THUMB_RADIUS, 2f));
    }

    @Test
    void treeUsesActualRowStateForTheHighlightAndExpander() {
        var tree = new TreeView();
        tree.setUiContextInternal(ui);
        var root = tree.addRoot("Folder");
        var leaf = root.addChild("File");
        tree.select(root);
        layout(tree);
        var row = root.rowButton();
        row.handle(new PointerEnteredEvent(row, 1, 1, 1, 1, 7));
        assertSame(SELECTED.and(HOVERED), row.activeState());
        assertEquals(1, drawn(row, "#FF0000"));
        assertTrue(list.commands().stream().anyMatch(command -> command.radius() == 7));
        assertEquals(2, drawn(row, "#00FF00"));
        assertEquals(0, drawn(leaf.rowButton(), "#00FF00"));
        row.previewStyleState(NORMAL);
        assertEquals(0, drawn(row, "#FF0000"));
        assertSame(root, tree.selectedNode());
        assertTrue(root.expanded());
        row.previewStyleState(null);
        assertEquals(1, drawn(row, "#FF0000"));
        assertThrows(IllegalArgumentException.class, () -> row.previewStyleState(CHECKED));
    }

    @Test
    void xamlAndBamlKeepOnlyExplicitPartAttributes() {
        var combo = (ComboBox) Xaml.load("<ComboBox items='A|B' headerBackground='#0000FF' arrowColor='#FF0000'/>");
        var tree = (TreeView) Xaml.load("<TreeView nodes='A/B' expanderShape='triangle' rowRadius='6'/>");
        for (var copy : List.of(combo, (ComboBox) Xaml.load(Xaml.saveBaml(combo)))) {
            copy.setUiContextInternal(ui);
            layout(copy);
            assertEquals(1, drawn(copy.headerButton(), "#0000FF"));
            assertEquals(2, drawn(copy.headerButton(), "#FF0000"));
            copy.partValue(COMBO_HEADER_BACKGROUND, null);
            assertEquals(3, drawn(copy.headerButton(), "#FF0000"));
            assertFalse(Xaml.save(copy).contains("headerBackground="));
        }
        var restored = (TreeView) Xaml.load(Xaml.saveBaml(tree));
        assertEquals(6f, restored.partValue(TREE_ROW_RADIUS));
        assertSame(TreeDisclosureStyle.TRIANGLE, restored.partValue(TREE_DISCLOSURE_STYLE));
        assertNull(restored.partValue(TREE_ICON_COLOR));
    }
}

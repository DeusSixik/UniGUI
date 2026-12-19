package dev.sixik.unigui.demo.basic.main_demo;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawCommandType;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.demo.LabelAssertions;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.navigation.NavigationCategory;
import dev.sixik.unigui.widgets.navigation.NavigationItem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;

import static org.junit.jupiter.api.Assertions.*;

class GalleryNavigationStyleTest {
    @Test
    void dockingDescriptionsFitNarrowArticlesAndToolPanes() {
        var screen = UniGuiDemo.createScreen(new DefaultUIContext(), scale -> {});
        try {
            var gallery = (UniGuiDemo.GalleryTemplate) ((OverlayLayer) screen.root()).content();
            gallery.navigation.selectItem("docking");
            var article = gallery.article;
            article.measure(new LayoutContext(324, 640));
            article.arrange(new MutableRect(0, 0, 324, 640));
            assertTrue(checkDescriptions(article) >= 8, "Expected summary, section hint and three pairs of pane labels");
        } finally {
            screen.closeCallback().run();
            screen.root().dispose();
        }
    }

    private static int checkDescriptions(Widget widget) {
        int count = 0;
        if (widget instanceof Label label && label.wrap()) {
            LabelAssertions.assertFits(label);
            count++;
        }
        for (Widget child : widget.children()) count += checkDescriptions(child);
        return count;
    }

    @Test
    @ResourceLock(Resources.SYSTEM_PROPERTIES)
    void breadcrumbTracksBothStartupPageAndNavigation() {
        String key = "unigui.demo.page";
        String previous = System.setProperty(key, "text");
        try {
            var screen = UniGuiDemo.createScreen(new DefaultUIContext(), scale -> {});
            try {
                var gallery = (UniGuiDemo.GalleryTemplate) ((OverlayLayer) screen.root()).content();
                assertEquals("TEXT", gallery.breadcrumb.text());
                gallery.navigation.selectItem("button");
                assertEquals("BASIC INPUT", gallery.breadcrumb.text());
            } finally {
                screen.closeCallback().run();
                screen.root().dispose();
            }
        } finally {
            if (previous == null) System.clearProperty(key);
            else System.setProperty(key, previous);
        }
    }

    @Test
    void everyGallerySectionUsesFlatRowsAndKeepsItsCategoryHighlight() {
        var ui = new DefaultUIContext();
        var screen = UniGuiDemo.createScreen(ui, scale -> {});
        try {
            var root = (OverlayLayer) screen.root();
            var gallery = (UniGuiDemo.GalleryTemplate) root.content();
            var nav = gallery.navigation;
            nav.categories().forEach(category -> category.expanded(true));
            root.applyQueuedMutations();
            nav.measure(new LayoutContext(240, 4096));
            nav.arrange(new MutableRect(0, 0, 240, nav.desiredSize().height()));
            var list = new DrawList();
            var context = new DefaultRenderContext(list);
            int items = 0;
            int groups = 0;
            for (var node : nav.visibleNodes()) {
                var row = node.rowButton();
                boolean group = node.userData() instanceof NavigationCategory;
                if (group) groups++;
                else {
                    assertInstanceOf(NavigationItem.class, node.userData());
                    items++;
                }
                for (int pass = 0; pass < 2; pass++) {
                    list.clear();
                    row.renderCached(context);
                    assertFalse(row.backgroundVisible(), node.text());
                    assertFalse(row.borderVisible(), node.text());
                    assertTrue(list.commands().stream().anyMatch(c -> c.type() == DrawCommandType.TEXT), node.text());
                    if (group || node == nav.selectedNode()) {
                        var color = group ? UniGuiDemo.GalleryTemplate.NAV_GROUP : UniGuiDemo.GalleryTemplate.NAV_SELECTED;
                        assertTrue(list.commands().stream().anyMatch(c -> c.type() == DrawCommandType.RECT
                                && c.paint().color().r() == color.r() && c.paint().color().g() == color.g()
                                && c.paint().color().b() == color.b()), node.text());
                    }
                }
            }
            assertFalse(nav.items().isEmpty());
            assertEquals(nav.items().size(), items);
            assertEquals(nav.categories().size(), groups);
        } finally {
            screen.closeCallback().run();
            screen.root().dispose();
        }
    }
}

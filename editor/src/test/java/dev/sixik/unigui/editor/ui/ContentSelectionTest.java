package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.xaml.component.UiContract;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.pack.UiMods;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Content Browser: выбор нескольких ячеек, перенос и удаление их разом, меню создания в папке, копирование. */
final class ContentSelectionTest {
    private Project project;
    private DocumentEditor shell;

    @BeforeEach
    void setUp() {
        project = Project.create(new PackManifest("shop", "1.0", "Shop", ""));
        project.createScreen("main");
        project.createComponent("Card");
        project.createComponent("Badge");
        project.createComponent("Icon");
        shell = UiEditor.project(project, null, null);
    }

    private ContentBrowser browser() {
        return (ContentBrowser) shell.panel(UiEditor.CONTENT).orElseThrow();
    }

    private static ContextMenus.Entry entry(List<ContextMenus.Entry> menu, String title) {
        return menu.stream().filter(entry -> title.equals(entry.title())).findFirst()
                .orElseThrow(() -> new AssertionError(title + " in " + menu.stream().map(ContextMenus.Entry::title).toList()));
    }

    private static List<String> titles(List<ContextMenus.Entry> menu) {
        return menu.stream().map(ContextMenus.Entry::title).filter(title -> title != null && !title.isEmpty()).toList();
    }

    @Test
    void ctrlAndShiftSelectSeveralCells() {
        browser().show("components/");
        browser().pick("components/badge.xaml", false, false);
        browser().pick("components/icon.xaml", true, false);
        assertEquals(Set.of("components/badge.xaml", "components/icon.xaml"), browser().chosen());
        browser().pick("components/icon.xaml", true, false);
        assertEquals(Set.of("components/badge.xaml"), browser().chosen(), "Ctrl takes a cell back out");

        browser().pick("components/badge.xaml", false, false);

        browser().pick("components/icon.xaml", false, true);
        assertEquals(Set.of("components/badge.xaml", "components/card.xaml", "components/icon.xaml"), browser().chosen(),
                "Shift selects everything between");
        assertTrue(browser().key(KeyCodes.A, true));
        assertEquals(3, browser().chosen().size());
    }

    @Test
    void selectedFilesMoveAndDeleteTogetherInOneStep() {
        String cards = project.createFolder("components/", "cards");
        browser().show("components/");
        browser().pick("components/badge.xaml", false, false);
        browser().pick("components/card.xaml", true, false);
        browser().move(browser().chosenPaths(), cards);
        assertTrue(project.has("components/cards/badge.xaml") && project.has("components/cards/card.xaml"),
                project.entries().toString());
        assertEquals(Set.of("components/cards/badge.xaml", "components/cards/card.xaml"), browser().chosen(),
                "the moved files stay selected");
        assertTrue(project.undo());
        assertTrue(project.has("components/badge.xaml") && project.has("components/card.xaml"), "one undo brings both back");

        browser().show("components/");
        browser().pick("components/badge.xaml", false, false);
        browser().pick("components/icon.xaml", true, false);
        assertTrue(browser().key(KeyCodes.DELETE, false));
        assertFalse(project.has("components/badge.xaml") || project.has("components/icon.xaml"));
        assertTrue(project.has("components/card.xaml"));
    }

    @Test
    void modRequiredScreensCannotBeDeletedFromTheContentBrowser() throws Exception {
        try (AutoCloseable support = UiMods.register(UiContract.screen("shop:main")
                .protectFromDeletion().build())) {
            browser().show("screens/");
            browser().pick("screens/main.xaml", false, false);

            Project.Entry screen = project.entries().stream().filter(item -> item.path().equals("screens/main.xaml"))
                    .findFirst().orElseThrow();
            assertFalse(entry(browser().menu(screen), "Delete").enabled());
            assertTrue(browser().key(KeyCodes.DELETE, false));
            assertTrue(project.has("screens/main.xaml"));
            assertTrue(browser().statusText().contains("cannot be deleted"));
        }
    }

    @Test
    void modProvidedStructsCannotBeDeletedFromTheContentBrowser() throws Exception {
        project.createStruct("Product");
        try (AutoCloseable support = UiMods.register(UiContract.screen("shop:main")
                .struct("Product", fields -> fields.field("id", "string"))
                .build())) {
            browser().show("structs/");
            browser().pick("structs/product.xaml", false, false);
            Project.Entry product = project.entries().stream().filter(item -> item.path().equals("structs/product.xaml"))
                    .findFirst().orElseThrow();

            assertFalse(entry(browser().menu(product), "Delete").enabled());
            assertTrue(browser().key(KeyCodes.DELETE, false));
            assertTrue(project.has("structs/product.xaml"));
            assertTrue(browser().statusText().contains("cannot be deleted"));
        }
    }

    @Test
    void foldersOfferToCreateWhatBelongsInThem() {
        String cards = project.createFolder("components/", "cards");
        List<ContextMenus.Entry> menu = browser().folderMenu(cards);
        assertTrue(titles(menu).containsAll(List.of("New folder", "New reusable widget", "Copy", "Duplicate", "Paste")),
                titles(menu).toString());
        assertFalse(titles(menu).contains("New screen"), "a widget folder does not offer screens");
        entry(menu, "New reusable widget").action().run();
        assertTrue(project.entries().stream().anyMatch(entry -> entry.path().startsWith(cards)), project.entries().toString());

        browser().show("shaders/");
        assertEquals(List.of("New folder", "New Shader Graph", "Paste"), titles(browser().areaMenu()));
        browser().show(ContentTree.GAME);
        assertEquals(List.of(), browser().areaMenu(), "game assets get no menu");
        assertTrue(titles(browser().newMenu(ContentTree.PROJECT)).containsAll(List.of("New screen", "New struct")));
    }

    @Test
    void filesAreCopiedPastedAndDuplicated() {
        String cards = project.createFolder("components/", "cards");
        browser().show("components/");
        browser().pick("components/card.xaml", false, false);
        assertTrue(browser().key(KeyCodes.C, true));
        browser().show(cards);
        assertTrue(browser().key(KeyCodes.V, true));
        assertTrue(project.has("components/cards/cardCopy.xaml"), project.entries().toString());
        assertEquals(Set.of("components/cards/cardCopy.xaml"), browser().chosen(), "the copy is selected");

        assertTrue(browser().key(KeyCodes.D, true));
        assertTrue(project.has("components/cards/cardCopy2.xaml"), project.entries().toString());
        assertEquals("[]", project.check().toString());

        browser().show("screens/");
        browser().key(KeyCodes.V, true);
        assertTrue(browser().statusText().contains("components/"), "a widget is not pasted among screens: "
                + browser().statusText());
    }
}

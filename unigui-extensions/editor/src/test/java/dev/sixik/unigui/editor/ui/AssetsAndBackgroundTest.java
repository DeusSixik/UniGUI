package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.render.SimpleTextureHandle;
import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.dnd.DragPayload;
import dev.sixik.unigui.widgets.dnd.DropHarness;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.display.RichTextView;
import dev.sixik.unigui.widgets.interaction.TextArea;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.pack.AssetPack;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.GameAssets;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.nio.file.Path;
import java.nio.file.Files;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ассеты игры и проекта в обозревателе, группа фона и значения-ассеты у переменных. */
final class AssetsAndBackgroundTest {
    private static final String MAIN = "screens/main.xaml";
    private static final String STONE = "minecraft:textures/block/stone.png";
    private static final String PLASMA = "unigui:shaders/plasma.fsh";

    private static final class Game implements GameAssets {
        private int calls;

        @Override
        public List<String> ids(Kind kind) {
            calls++;
            return switch (kind) {
                case TEXTURE -> List.of(STONE, "minecraft:textures/gui/panel.png", "mod:textures/icon.png");
                case SHADER -> List.of(PLASMA);
                case ITEM -> List.of("minecraft:apple", "minecraft:stone");
                case BLOCK -> List.of("minecraft:stone");
                case ENTITY -> List.of("Zombie", "minecraft:cow");
            };
        }

        @Override
        public String translate(String key) {
            return key.equals("shop.buy") ? "Купить" : key;
        }

        @Override
        public TextureHandle texture(String id) {
            return new SimpleTextureHandle(id, 32, 48);
        }
    }

    private final Game game = new Game();
    private Project project;
    private DocumentEditor editor;
    private EditorSession session;

    @BeforeEach
    void setUp() {
        GameAssets.install(game);
        project = Project.create(new PackManifest("ui", "1", "UI", ""));
        project.createScreen("main");
        project.addResource("shaders/glow.fsh", "in vec2 uv; void main(){}".getBytes());
        project.session(MAIN).replaceText("<VBox><Button id=\"b\" background=\"#112233\"/><Label id=\"l\" text=\"t\"/></VBox>");
        editor = UiEditor.project(project, null, null);
        EditorPanes.pane(editor, UiEditor.CONTENT).content();
        browser().open(MAIN);
        session = project.session(MAIN);
    }

    @AfterEach
    void tearDown() {
        GameAssets.install(null);
    }

    private ContentBrowser browser() {
        return (ContentBrowser) editor.panel(UiEditor.CONTENT).orElseThrow();
    }

    private InspectorPanel inspector() {
        EditorPanes.pane(editor, UiEditor.INSPECTOR).content();
        return (InspectorPanel) editor.panel(UiEditor.INSPECTOR).orElseThrow();
    }

    private UiNode node(int index) {
        return session.document().root().children().get(index);
    }

    private static Widget find(Widget widget, String id) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        if (id.equals(widget.id())) return widget;
        for (Widget child : widget.children()) {
            Widget found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }

    private Widget inInspector(String id) {
        return find(EditorPanes.pane(editor, UiEditor.INSPECTOR).content(), id);
    }

    private Widget inBrowser(String id) {
        return find(EditorPanes.pane(editor, UiEditor.CONTENT).content(), id);
    }

    // ------------------------------------------------------------------ папки

    @Test
    void theTreeHasProjectFoldersAndGameAssets() {
        ContentTree tree = new ContentTree(project);
        assertEquals(List.of("Scenes", "Widgets", "Structs", "Shaders", "Fonts"),
                tree.folders(ContentTree.PROJECT).stream().map(ContentTree::title).toList());
        assertEquals(List.of("Textures", "Shaders", "Entities", "Items"),
                tree.folders(ContentTree.GAME).stream().map(ContentTree::title).toList());
        assertEquals(List.of("game:Textures/minecraft/", "game:Textures/mod/"), tree.folders("game:Textures/"));
        assertEquals(List.of("stone"), tree.items("game:Textures/minecraft/block/", "").stream().map(ContentTree.Item::title).toList());
        assertEquals(List.of("Zombie"), tree.items("game:Entities/", "").stream().map(ContentTree.Item::title).toList(),
                "1.7.10 names entities without a namespace");
        assertEquals("game:Textures/minecraft/", ContentTree.parent("game:Textures/minecraft/block/").orElseThrow());
        assertEquals(ContentTree.GAME, ContentTree.parent("game:Textures/").orElseThrow());
        assertFalse(tree.exists("textures/"));
    }

    @Test
    void searchLooksIntoNestedFolders() {
        ContentTree tree = new ContentTree(project);
        assertEquals(List.of(STONE, "minecraft:stone"),
                tree.items(ContentTree.GAME, "stone").stream().map(item -> item.asset().id()).toList());
        assertEquals(List.of(), tree.items(ContentTree.PROJECT, "stone"));
    }

    @Test
    void gameAssetsAreReadOnlyWhenTheirFolderIsOpened() {
        game.calls = 0;
        new ContentTree(project).folders(ContentTree.GAME);
        assertEquals(0, game.calls);
    }

    @Test
    void theSmallestSizeIsAListAndFoldersOpenWithTwoClicks() {
        browser().clock = () -> 5_000L;
        browser().show("game:Textures/");
        ((Button) inBrowser("content.open.game:Textures/minecraft/")).click();
        assertEquals("game:Textures/", browser().shownFolder(), "one click only selects");
        ((Button) inBrowser("content.open.game:Textures/minecraft/")).click();
        assertEquals("game:Textures/minecraft/", browser().shownFolder());
        browser().show("game:Textures/minecraft/block/");
        assertNotNull(inBrowser("content.asset.TEXTURE." + STONE));
        var size = (dev.sixik.unigui.widgets.interaction.Slider) inBrowser("content.size");
        var grid = (dev.sixik.unigui.widgets.data.VirtualListView) inBrowser("content.grid");
        size.value(1.0f);
        assertEquals(dev.sixik.unigui.widgets.data.VirtualListView.ViewMode.GRID, grid.viewMode());
        size.value(0.0f);
        assertEquals(dev.sixik.unigui.widgets.data.VirtualListView.ViewMode.LIST, grid.viewMode());
        assertNotNull(inBrowser("content.asset.TEXTURE." + STONE), "the list shows the same files");
    }

    // ------------------------------------------------------------------ фон

    @Test
    void importedFontsReachTheCanvasAndBothPackFormats(@org.junit.jupiter.api.io.TempDir Path temp) throws Exception {
        body("text='Купить'");
        EditorPanes.pane(editor, UiEditor.VIEWPORT).content();
        session.select(node(0));
        inspector();
        assertNotNull(inInspector("inspector.group.Typography"));
        assertNull(inInspector("inspector.color.color"));
        ((Button) inInspector("inspector.font.import")).click();
        assertEquals("fonts/", browser().shownFolder());
        var path = (TextField) inBrowser("content.font.path");
        var add = (Button) inBrowser("content.font.import");
        Path broken = Files.writeString(temp.resolve("invalid.ttf"), "not a font");
        path.text(broken.toString());
        add.click();
        assertFalse(project.has("fonts/invalid.ttf"));
        for (String file : List.of("unigui/fonts/Cuprum-Bold.ttf", "fonts/Neue Haas Grotesk Display Pro 55 Roman.otf")) {
            Path copy = temp.resolve(Path.of(file).getFileName());
            try (var stream = getClass().getResourceAsStream("/" + file)) {
                Files.copy(stream, copy);
            }
            path.text("\"" + copy + "\"");
            add.click();
            assertTrue(project.has("fonts/" + copy.getFileName()));
        }
        var fonts = (ComboBox) inInspector("inspector.resource.font");
        assertTrue(fonts.items().contains("Neue Haas Grotesk Display Pro 55 Roman.otf"));
        String id = "Cuprum-Bold.ttf";
        fonts.selectedIndex(fonts.items().indexOf(id));
        ((TextField) inInspector("inspector.number.fontSize")).text("18");
        var button = (Button) session.previewWidget(node(0));
        assertEquals(id, button.renderedRichText().textRuns().get(0).font().id());
        assertEquals(18f, button.renderedRichText().textRuns().get(0).pixelSize());
        assertTrue(DropActions.drop(session, DragPayload.of(id, DropActions.FONT_TYPE, id, id), node(1)));
        assertEquals(id, ((Label) session.previewWidget(node(1))).fontFace().id());
        assertFalse(session.text().contains(temp.toString()));
        var pack = AssetPack.read(project.toArchive());
        Path saved = temp.resolve("project");
        project.save(saved);
        var reopened = Project.open(saved);
        assertTrue(reopened.check().isEmpty(), reopened.check().toString());
        assertEquals(id, reopened.font(id).id());
        assertEquals(id, reopened.session(MAIN).document().root().children().get(1).attributeText("font", ""));
        for (var version : List.of(pack, AssetPack.read(pack.toBinary()))) {
            var root = version.screen("main", LoadOptions.DEFAULT, null).root();
            var label = (Label) Xaml.get(root, "l");
            assertEquals(id, label.fontFace().id());
            assertEquals(label.fontFace(), ((Button) Xaml.get(root, "b")).fontFace());
        }
        session.undo();
        assertTrue(node(1).property("font").isEmpty());
        session.redo();
        assertEquals(id, node(1).attributeText("font", ""));
        fonts = (ComboBox) inInspector("inspector.resource.font");
        fonts.selectedIndex(0);
        assertTrue(node(0).property("font").isEmpty());
    }

    @Test
    void richTextEditingIsOneUndoStepAndRetainsFontAndSizeAcrossReopen() throws Exception {
        String id = "Cuprum-Bold.ttf";
        try (var stream = getClass().getResourceAsStream("/unigui/fonts/" + id)) {
            project.addResource("fonts/" + id, stream.readAllBytes());
        }
        body("text='Buy 150 coins' fontSize='13'");
        EditorPanes.pane(editor, UiEditor.VIEWPORT).content();
        String before = session.text();
        int history = session.undoCount();
        ((Button) inInspector("inspector.richText")).click();
        var overlay = editor.shell().overlay();
        var input = (TextArea) find(overlay, "rich.text");
        input.select(4, 7);
        var font = (ComboBox) find(overlay, "rich.font");
        font.selectedIndex(font.items().indexOf(id));
        ((TextField) find(overlay, "rich.size")).text("21");
        ((TextField) find(overlay, "rich.color")).text("#FFAA44");
        var preview = (RichTextView) find(overlay, "rich.preview");
        assertEquals(21f, preview.renderedRichText().textRuns().get(1).pixelSize());
        assertEquals(id, preview.renderedRichText().textRuns().get(1).font().id());
        assertEquals(before, session.text());
        input.editorModel().replace(4, 7, "250");
        assertEquals("Buy 250 coins", preview.text());
        assertTrue(input.undo());
        assertEquals("Buy 150 coins", preview.text());
        assertTrue(input.redo());
        ((Button) find(overlay, "rich.apply")).click();
        assertEquals(history + 1, session.undoCount());
        assertTrue(session.text().contains("<Button.RichText>"), session.text());
        assertNull(inInspector("inspector.text.text"));
        var pack = AssetPack.read(project.toArchive());
        var root = AssetPack.read(pack.toBinary()).screen("main", LoadOptions.DEFAULT, null).root();
        var text = ((Button) Xaml.get(root, "b")).renderedRichText();
        assertEquals("Buy 250 coins", text.plainText());
        assertEquals(3, text.textRuns().size());
        assertEquals(13, text.textRuns().get(0).pixelSize());
        assertEquals(21, text.textRuns().get(1).pixelSize());
        assertEquals(id, text.textRuns().get(1).font().id());
        assertEquals(0xAA / 255f, text.textRuns().get(1).color().g(), 0.001);
        assertTrue(session.undo());
        assertEquals("Buy 150 coins", node(0).attributeText("text", ""));
        assertNotNull(inInspector("inspector.text.text"));
        session.redo();
        ((Button) inInspector("inspector.richText")).click();
        ((Button) find(overlay, "rich.reset")).click();
        ((Button) find(overlay, "rich.apply")).click();
        assertEquals("Buy 250 coins", node(0).attributeText("text", ""));
        assertFalse(session.text().contains(".RichText"));
    }

    @Test
    void formattingOverlappingSelectionsKeepsTheOtherAttributesAndInlineTextCanBeRestored() {
        session.replaceText("<VBox><Label>Hi 🙂!</Label></VBox>");
        session.select(node(0));
        inspector();
        ((Button) inInspector("inspector.richText")).click();
        var overlay = editor.shell().overlay();
        var input = (TextArea) find(overlay, "rich.text");
        input.select(0, 2);
        ((TextField) find(overlay, "rich.size")).text("15");
        input.select(1, 5);
        ((TextField) find(overlay, "rich.color")).text("#11AA33");
        var preview = (RichTextView) find(overlay, "rich.preview");
        var runs = preview.richText().textRuns();
        assertEquals(List.of("H", "i", " 🙂", "!"), runs.stream().map(r -> r.text()).toList());
        assertTrue(runs.get(1).explicitSize());
        assertNotNull(runs.get(1).color());
        assertFalse(runs.get(2).explicitSize());
        assertNotNull(runs.get(2).color());
        var size = (TextField) find(overlay, "rich.size");
        size.text("-1");
        ((TextField) find(overlay, "rich.color")).text("#223344");
        var apply = (Button) find(overlay, "rich.apply");
        assertFalse(apply.enabled());
        size.text("16");
        assertTrue(apply.enabled());
        apply.click();
        assertTrue(session.text().contains("Label.RichText"));
        assertEquals("", node(0).text().trim());
        assertTrue(session.undo());
        assertEquals("Hi 🙂!", node(0).text());
    }

    @Test
    void insertsAndEditsExpressionsWithoutFlatteningThePreview() {
        body("text='Shop: '");
        var overlay = editor.shell().overlay();
        ((Button) inInspector("inspector.richText")).click();
        var kind = (ComboBox) find(overlay, "rich.kind");
        var key = (TextField) find(overlay, "rich.key");
        var insert = (Button) find(overlay, "rich.insert");
        var input = (TextArea) find(overlay, "rich.text");
        var preview = (RichTextView) find(overlay, "rich.preview");
        assertFalse(kind.items().contains("Var"));
        kind.selectedIndex(kind.items().indexOf("Translate"));
        assertFalse(insert.enabled());
        key.text("shop.buy");
        insert.click();
        assertEquals("Shop: Купить", preview.text());
        kind.selectedIndex(kind.items().indexOf("Binding"));
        key.text("shop.cost");
        insert.click();
        key.text("shop.price");
        ((Button) find(overlay, "rich.replace")).click();
        assertEquals("Shop: {Translate shop.buy}{Binding shop.price}", input.text());
        assertTrue(input.undo());
        assertTrue(input.text().endsWith("{Binding shop.cost}"));
        assertTrue(input.redo());
        int end = input.text().length();
        input.select(end - 5, end - 1);
        ((TextField) find(overlay, "rich.color")).text("#11AA33");
        assertEquals("Shop: Купить{Binding shop.price}", preview.text());
        kind.selectedIndex(kind.items().indexOf("Icon"));
        var icon = (AssetField) find(overlay, "rich.icon");
        icon.click();
        icon.picker().search(STONE);
        ((Button) icon.picker().row(0)).click();
        insert.click();
        ((TextField) find(overlay, "rich.size")).text("19");
        assertTrue(preview.richText().hasInlineContent());
        ((Button) find(overlay, "rich.apply")).click();
        assertTrue(session.text().contains("{Translate shop.buy}"), session.text());
        assertTrue(session.text().contains("{Icon " + STONE + "}"));
        var bindings = dev.sixik.unigui.xaml.bind.XamlBindingContext.empty();
        var price = bindings.mutable("shop.price", Integer.class, 30);
        var pack = AssetPack.read(project.toArchive());
        try (var screen = AssetPack.read(pack.toBinary()).screen("main", LoadOptions.DEFAULT.bindingContext(bindings), null)) {
            var button = (Button) Xaml.get(screen.root(), "b");
            price.set(45);
            var text = button.renderedRichText();
            assertTrue(text.plainText().startsWith("Shop: Купить45"));
            assertNotNull(text.textRuns().get(2).color());
            var image = (dev.sixik.unigui.api.text.InlineContentSpan) text.spans().get(3);
            assertEquals(19f, image.width());
        }
    }

    @Test
    void contractOffersDeclaredNamesAndPreviewsTheirValues() {
        session.replaceText("""
                <Component xmlns:x="https://unigui.dev/xaml" x:Name="Cost">
                    <Component.Contract>
                        <Param Name="Label" Type="string" Default="Price "/>
                        <Var Name="Price" Type="int" Default="25"/>
                    </Component.Contract>
                    <Label text="$"/>
                </Component>""");
        session.select(node(0));
        inspector();
        ((Button) inInspector("inspector.richText")).click();
        var overlay = editor.shell().overlay();
        var kind = (ComboBox) find(overlay, "rich.kind");
        var name = (ComboBox) find(overlay, "rich.name");
        var insert = (Button) find(overlay, "rich.insert");
        assertEquals("Param", kind.selectedItem());
        assertEquals(List.of("Label"), name.items());
        insert.click();
        kind.selectedIndex(kind.items().indexOf("Var"));
        assertEquals(List.of("Price"), name.items());
        insert.click();
        var preview = (RichTextView) find(overlay, "rich.preview");
        assertEquals("$Price 25", preview.text());
        var input = (TextArea) find(overlay, "rich.text");
        int end = input.text().length();
        input.editorModel().replace(end - 1, end, "");
        assertEquals("$Price ", preview.text());
        assertTrue(input.undo());
        assertEquals("$Price 25", preview.text());
        ((Button) find(overlay, "rich.reset")).click();
        ((Button) find(overlay, "rich.apply")).click();
        assertTrue(session.text().contains("{Param Label}"));
        assertTrue(session.text().contains("{Var Price}"));
    }

    @Test
    void richEditorCancelsAndLeavesBoundOrEditableTextAlone() {
        session.replaceText("<VBox><Label text='Hi'/><TextField/><Button text='{Binding title}'/></VBox>");
        session.select(node(0));
        inspector();
        var original = session.text();
        ((Button) inInspector("inspector.richText")).click();
        var overlay = editor.shell().overlay();
        ((TextField) find(overlay, "rich.color")).text("#FFBB22");
        ((Button) find(overlay, "rich.cancel")).click();
        assertEquals(original, session.text());
        session.select(node(1));
        assertNull(inInspector("inspector.richText"));
        session.select(node(2));
        assertNull(inInspector("inspector.richText"));
        assertNotNull(inInspector("inspector.binding.text"));
    }

    @Test
    void missingAndInvalidFontFilesHaveActionableDiagnostics() {
        body("font='ui.ttf'");
        assertTrue(project.check().stream().anyMatch(p -> p.message().contains("ui.ttf")));
        project.addResource("fonts/ui.ttf", new byte[]{1, 2});
        assertTrue(project.check().stream().anyMatch(p -> p.message().contains("fonts/ui.ttf")));
    }

    private void choose(String title) {
        ComboBox type = (ComboBox) inInspector("inspector.background.type");
        type.selectedIndex(type.items().indexOf(title));
    }

    @Test
    void theBackgroundShowsOnlyTheFieldsOfItsType() {
        session.select(node(0));
        inspector();
        assertEquals("Color", ((ComboBox) inInspector("inspector.background.type")).selectedItem());
        assertNotNull(inInspector("inspector.color.background"));
        assertNull(inInspector("inspector.resource.backgroundTexture"));
        assertNull(inInspector("inspector.text.backgroundShaderUniforms"));
        assertNull(inInspector("inspector.text.backgroundShaderOptions"));
        assertNotNull(inInspector("inspector.text.overlayTextures"));

        choose("Shader");
        assertEquals("shader", node(0).attributeText("backgroundKind", ""));
        assertNotNull(inInspector("inspector.resource.backgroundShader"));
        assertNotNull(inInspector("inspector.text.backgroundShaderUniforms"));
        assertNotNull(inInspector("inspector.text.backgroundShaderOptions"));
        assertNotNull(inInspector("inspector.text.overlayTextures"));
        assertNull(inInspector("inspector.color.background"));

        choose("None");
        assertEquals("none", node(0).attributeText("backgroundKind", ""));
        assertNull(inInspector("inspector.text.overlayTextures"));
        assertNull(inInspector("inspector.text.backgroundShaderUniforms"));
        assertNull(inInspector("inspector.resource.backgroundShader"));
        assertEquals("#112233", node(0).attributeText("background", ""), "the color is kept for later");

        choose("Color");
        assertNotNull(inInspector("inspector.color.background"));

        choose("Default");
        assertEquals("", node(0).attributeText("background", "") + node(0).attributeText("backgroundKind", ""));
        session.undo();
        assertEquals("#112233", node(0).attributeText("background", ""), "one undo step brings everything back");
    }

    @Test
    void aDroppedTextureChoosesTheTypeAndItsRealSize() {
        session.select(node(0));
        assertTrue(inspector().dropBackground(new Assets.Ref(GameAssets.Kind.TEXTURE, STONE)));
        assertEquals("texture", node(0).attributeText("backgroundKind", ""));
        assertEquals(STONE, node(0).attributeText("backgroundTexture", ""));
        assertEquals("32", node(0).attributeText("backgroundTextureWidth", ""));
        assertEquals("48", node(0).attributeText("backgroundTextureHeight", ""));
        assertEquals(STONE, ((AssetField) inInspector("inspector.resource.backgroundTexture")).value());

        assertTrue(inspector().dropBackground(new Assets.Ref(GameAssets.Kind.SHADER, PLASMA)));
        assertEquals("shader", node(0).attributeText("backgroundKind", ""));
        assertEquals(PLASMA, node(0).attributeText("backgroundShader", ""));
        session.undo();
        assertEquals("texture", node(0).attributeText("backgroundKind", ""));
    }

    @Test
    void aLabelSupportsShaderAndPreservesOtherBackgrounds() {
        session.select(node(1));
        inspector();
        ComboBox type = (ComboBox) inInspector("inspector.background.type");
        assertEquals(List.of("Default", "None", "Color", "Texture", "Shader"), List.copyOf(type.items()));
        assertTrue(inspector().dropBackground(new Assets.Ref(GameAssets.Kind.SHADER, PLASMA)));
        assertEquals("shader", node(1).attributeText("backgroundKind", ""));
        assertEquals(PLASMA, node(1).attributeText("backgroundShader", ""));
        choose("Texture");
        assertNotNull(inInspector("inspector.resource.backgroundTexture"), "the field is shown before a texture is chosen");
        assertTrue(inspector().dropBackground(new Assets.Ref(GameAssets.Kind.TEXTURE, STONE)));
        assertEquals("Texture", ((ComboBox) inInspector("inspector.background.type")).selectedItem());
        choose("None");
        assertEquals("none", node(1).attributeText("backgroundKind", ""));
        choose("Color");
        assertEquals("color", node(1).attributeText("backgroundKind", ""));
        assertEquals(STONE, node(1).attributeText("backgroundTexture", ""));
        assertEquals(PLASMA, node(1).attributeText("backgroundShader", ""));
    }

    private ComboBox interaction(String control) {
        return (ComboBox) inInspector("inspector.stateBackground." + control);
    }

    private void selectInteraction(String control, String value) {
        ComboBox choice = interaction(control);
        assertTrue(choice.items().contains(value), value);
        choice.selectedIndex(choice.items().indexOf(value));
    }

    @Test
    void buttonInteractionBackgroundsAreEditedByStateAndExclusiveType() {
        body("hoverBackground='#112233' hoverTexture='textures/old.png' hoverShader='old.fsh' pressedBackground='#445566'");
        assertEquals(List.of("Hover", "Pressed"), List.copyOf(interaction("state").items()));
        assertEquals("Shader", interaction("type").selectedItem());
        assertNotNull(inInspector("inspector.resource.hoverShader"));
        assertNull(inInspector("inspector.resource.hoverTexture"));
        assertNull(inInspector("inspector.color.hoverBackground"));
        assertNull(inInspector("inspector.group.Assets"));

        int before = session.undoCount();
        selectInteraction("type", "Color");
        assertEquals(before, session.undoCount());
        assertNull(inInspector("inspector.resource.hoverShader"));
        var color = (TextField) inInspector("inspector.color.hoverBackground");
        color.text("#778899");
        assertTrue(node(0).property("hoverTexture").isEmpty());
        assertTrue(node(0).property("hoverShader").isEmpty());
        assertEquals(before + 1, session.undoCount());
        session.undo();
        assertEquals("Shader", interaction("type").selectedItem());
        assertEquals("textures/old.png", node(0).attributeText("hoverTexture", ""));
        assertEquals("#112233", node(0).attributeText("hoverBackground", ""));
        session.redo();
        assertEquals("Color", interaction("type").selectedItem());

        selectInteraction("state", "Pressed");
        assertEquals(List.of("Default", "Color", "Texture"), List.copyOf(interaction("type").items()));
        selectInteraction("type", "Texture");
        assertNull(inInspector("inspector.color.pressedBackground"));
        assertEquals("#445566", node(0).attributeText("pressedBackground", ""));
        DropHarness.drop(inInspector("inspector.resource.pressedTexture"),
                new Assets.Ref(GameAssets.Kind.TEXTURE, STONE).payload());
        assertEquals(STONE, node(0).attributeText("pressedTexture", ""));
        assertTrue(node(0).property("pressedBackground").isEmpty());
        assertTrue(node(0).property("hoverBackground").isPresent());
        session.undo();
        assertEquals("#445566", node(0).attributeText("pressedBackground", ""));
        assertEquals("Pressed", interaction("state").selectedItem());
        assertEquals("Color", interaction("type").selectedItem());
        assertNotNull(inInspector("inspector.color.pressedBackground"));
        selectInteraction("type", "Default");
        assertTrue(node(0).property("pressedBackground").isEmpty());
        assertNull(inInspector("inspector.color.pressedBackground"));
    }

    @Test
    void optionHoverUsesTheSameSelectorAndChangingWidgetsDropsAnUnfinishedChoice() {
        session.replaceText("<VBox><ComboBox optionHoverTexture='old.png'/><Button/><Label/></VBox>");
        session.select(node(0));
        inspector();
        assertNull(interaction("state"));
        assertEquals("Texture", interaction("type").selectedItem());
        assertNull(inInspector("inspector.color.optionHoverBackground"));
        assertNotNull(inInspector("inspector.resource.optionHoverTexture"));
        selectInteraction("type", "Shader");
        assertNotNull(inInspector("inspector.resource.optionHoverShader"));
        assertNull(inInspector("inspector.resource.optionHoverTexture"));
        session.select(node(1));
        assertEquals("Default", interaction("type").selectedItem());
        assertEquals("old.png", node(0).attributeText("optionHoverTexture", ""));
        session.select(node(2));
        assertNull(interaction("type"));
    }

    @Test
    void defaultClearsAFreshlyTypedColorWithoutChangingTheOtherState() {
        body("pressedBackground='#123456'");
        selectInteraction("type", "Color");
        ((TextField) inInspector("inspector.color.hoverBackground")).text("#998877");
        assertTrue(node(0).property("hoverBackground").isPresent());
        selectInteraction("type", "Default");
        assertTrue(node(0).property("hoverBackground").isEmpty());
        assertEquals("#123456", node(0).attributeText("pressedBackground", ""));
        assertEquals("Default", interaction("type").selectedItem());
        session.undo();
        assertEquals("Color", interaction("type").selectedItem());
    }

    @Test
    void searchingForAnInactiveFieldKeepsTheSelectorsVisibleAndBindingsIntact() {
        body("hoverBackground='{Binding accent}'");
        assertEquals(List.of("Color"), List.copyOf(interaction("type").items()));
        assertNotNull(inInspector("inspector.binding.hoverBackground"));
        ((TextField) inInspector("inspector.search")).text("pressedTexture");
        assertEquals(dev.sixik.unigui.api.widget.Visibility.VISIBLE,
                inInspector("inspector.group.Interaction background").visibility());
        selectInteraction("state", "Pressed");
        selectInteraction("type", "Texture");
        assertNotNull(inInspector("inspector.resource.pressedTexture"));
        assertEquals("{Binding accent}", node(0).attributeText("hoverBackground", ""));
    }

    @Test
    void mixedInteractionTypesCanBeResetAndRestoredTogether() {
        session.replaceText("<VBox><Button hoverTexture='one.png'/><Checkbox hoverBackground='#334455'/></VBox>");
        session.selectAll(List.of(node(0), node(1)));
        inspector();
        assertEquals("Multiple values", interaction("type").selectedItem());
        selectInteraction("type", "Default");
        assertTrue(node(0).property("hoverTexture").isEmpty());
        assertTrue(node(1).property("hoverBackground").isEmpty());
        session.undo();
        assertEquals("Multiple values", interaction("type").selectedItem());
        assertEquals("one.png", node(0).attributeText("hoverTexture", ""));
        assertEquals("#334455", node(1).attributeText("hoverBackground", ""));
    }

    // ------------------------------------------------------------------ рамка

    private void border(String title) {
        ComboBox type = (ComboBox) inInspector("inspector.border.type");
        type.selectedIndex(type.items().indexOf(title));
    }

    private void body(String attributes) {
        session.replaceText("<VBox><Button id=\"b\" " + attributes + "/><Label id=\"l\" text=\"t\"/></VBox>");
        session.select(node(0));
        inspector();
    }

    @Test
    void theBorderHasOneColorThatTurnsItOn() {
        for (int index = 0; index < 2; index++) {
            session.select(node(index));
            inspector();
            assertEquals("Default", ((ComboBox) inInspector("inspector.border.type")).selectedItem());
            assertNull(inInspector("inspector.color.border"));
            assertNull(inInspector("inspector.color.borderColor"), "the second color is not offered");
            assertNull(inInspector("inspector.number.borderWidth"));
            assertNotNull(inInspector("inspector.number.radius"), "the radius rounds the background too");

            border("Color");
            assertEquals("#FFFFFF", node(index).attributeText("border", ""));
            assertNotNull(inInspector("inspector.color.border"));
            assertNotNull(inInspector("inspector.number.borderWidth"));

            border("None");
            assertEquals("false", node(index).attributeText("borderVisible", ""));
            assertEquals("#FFFFFF", node(index).attributeText("border", ""), "the color is kept for later");
            assertNull(inInspector("inspector.color.border"));

            border("Default");
            assertTrue(node(index).property("border").isEmpty() && node(index).property("borderVisible").isEmpty());
            session.undo();
            assertEquals("None", ((ComboBox) inInspector("inspector.border.type")).selectedItem(), "one undo step");
        }
    }

    @Test
    void aBorderColorAlreadyInTheDocumentIsReadAndMovedWhenATypeIsChosen() {
        body("borderColor=\"#FF0000\" radius=\"3\"");
        assertEquals("Default", ((ComboBox) inInspector("inspector.border.type")).selectedItem(), "it does not turn the border on");
        assertNotNull(inInspector("inspector.color.borderColor"), "a written value can be changed and removed");
        border("Color");
        assertEquals("#FF0000", node(0).attributeText("border", ""));
        assertTrue(node(0).property("borderColor").isEmpty());
        border("Default");
        assertEquals("3", node(0).attributeText("radius", ""));

        body("borderColor=\"#FF0000\" borderVisible=\"true\"");
        assertEquals("Color", ((ComboBox) inInspector("inspector.border.type")).selectedItem());
        assertNotNull(inInspector("inspector.color.borderColor"));
        assertNull(inInspector("inspector.color.border"));

        body("borderVisible=\"false\" border=\"#00FF00\"");
        assertEquals("Color", ((ComboBox) inInspector("inspector.border.type")).selectedItem(), "the later border wins, as at run time");
    }

    @Test
    void aTexturePinOfTheGraphIsAnAssetField() {
        project.createComponent("Card");
        EditorSession card = project.session("components/card.xaml");
        card.replaceText("""
                <Component xmlns:x="https://unigui.dev/xaml" x:Name="Card">
                    <Component.Contract>
                        <Var Name="Icon" Type="texture" Default="%s"/>
                    </Component.Contract>
                    <Component.Graph>
                        <Node Id="start" Type="Event.Construct" X="0" Y="0"/>
                        <Node Id="set" Type="Var.Set" Name="Icon" X="200" Y="0"/>
                        <Wire From="start.then" To="set.exec"/>
                    </Component.Graph>
                    <VBox/>
                </Component>
                """.formatted(STONE));
        browser().open("components/card.xaml");
        var pane = EditorPanes.pane(editor, UiEditor.GRAPH);
        pane.content();
        var graph = graphIn(pane.content());
        assertNotNull(graph);
        AssetField field = (AssetField) graph.item("set").editor("value").widget();
        field.click();
        assertTrue(field.picker().values().contains(STONE));
        ((Button) field.picker().row(0)).click();
        assertTrue(card.text().contains("value=\"" + STONE + "\""), card.text());
    }

    /** Превью Minecraft живёт в модуле игры; здесь его заменяет такой же тип в том же пространстве имён. */
    private static AutoCloseable minecraftPreview() {
        String ns = dev.sixik.unigui.xaml.XamlNamespaces.MINECRAFT;
        return dev.sixik.unigui.xaml.schema.SchemaContributions.register(schema -> schema.define(ns, "ItemPreview",
                () -> dev.sixik.unigui.xaml.schema.TypeInfo.of(new dev.sixik.unigui.xaml.UiName(ns, "ItemPreview", "mc"),
                                dev.sixik.unigui.widgets.display.Label.class, () -> new dev.sixik.unigui.widgets.display.Label(""))
                        .describe("Minecraft Item Preview", "Minecraft", "Test stand-in.")
                        .property("item", dev.sixik.unigui.xaml.schema.Converters.STRING, (label, value) -> label.text(value),
                                dev.sixik.unigui.xaml.schema.Meta.category("Minecraft")
                                        .kind(dev.sixik.unigui.xaml.schema.ValueKind.RESOURCE_ID))
                        .property("entityType", dev.sixik.unigui.xaml.schema.Converters.STRING, (label, value) -> { },
                                dev.sixik.unigui.xaml.schema.Meta.category("Minecraft")
                                        .kind(dev.sixik.unigui.xaml.schema.ValueKind.RESOURCE_ID))
                        .build()));
    }

    @Test
    void aMinecraftPreviewIsSetFromTheGraphWithAnAssetField() throws Exception {
        try (AutoCloseable ignored = minecraftPreview()) {
            project.createComponent("Card");
            EditorSession card = project.session("components/card.xaml");
            card.replaceText("""
                    <Component xmlns:x="https://unigui.dev/xaml" xmlns:mc="https://unigui.dev/minecraft" x:Name="Card">
                        <Component.Graph>
                            <Node Id="start" Type="Event.Construct" X="0" Y="0"/>
                            <Node Id="ref" Type="Widget.Reference" Target="icon" X="0" Y="120"/>
                            <Node Id="set" Type="Widget.Set" Property="item" X="200" Y="0"/>
                            <Wire From="start.then" To="set.exec"/>
                            <Wire From="ref.value" To="set.target"/>
                        </Component.Graph>
                        <VBox><mc:ItemPreview id="icon"/></VBox>
                    </Component>
                    """);
            var contract = dev.sixik.unigui.xaml.component.ComponentDefinition.parse("ui:card", card.text()).contract();
            assertEquals("mc:ItemPreview", contract.widget("icon").orElseThrow());
            String reference = dev.sixik.unigui.xaml.component.WidgetMembers.referenceType("mc:ItemPreview");
            assertEquals("widget:mc:ItemPreview", reference);
            var offered = dev.sixik.unigui.xaml.logic.NodeCatalog.forWire(contract, "", reference).stream()
                    .map(dev.sixik.unigui.xaml.logic.NodeCatalog.Entry::title).toList();
            assertTrue(offered.contains("Set Item") && offered.contains("Set Entity Type"), offered.toString());

            browser().open("components/card.xaml");
            var pane = EditorPanes.pane(editor, UiEditor.GRAPH);
            var graph = graphIn(pane.content());
            assertNotNull(graph);
            AssetField field = (AssetField) graph.item("set").editor("value").widget();
            field.click();
            assertTrue(field.picker().values().contains("minecraft:apple"), field.picker().values().toString());
            assertTrue(Assets.dropped(new Assets.Ref(GameAssets.Kind.ITEM, "minecraft:stone").payload(),
                    field.kind()).isPresent(), "an item from the Content Browser can be dropped on it");
            ((Button) field.picker().row(0)).click();
            assertTrue(card.text().contains("value=\"minecraft:apple\""), card.text());

            // В инспекторе у того же виджета поле предмета тоже принимает ассет из Content Browser. Схему проект
            // берёт при создании, поэтому для этой проверки нужен проект, созданный уже с типом превью.
            project = Project.create(new PackManifest("mc", "1", "MC", ""));
            project.createScreen("main");
            project.session(MAIN).replaceText("<VBox xmlns:mc=\"https://unigui.dev/minecraft\"><mc:ItemPreview id=\"icon\"/></VBox>");
            editor = UiEditor.project(project, null, null);
            EditorPanes.pane(editor, UiEditor.CONTENT).content();
            browser().open(MAIN);
            session = project.session(MAIN);
            session.select(node(0));
            inspector();
            java.util.List<String> ids = new java.util.ArrayList<>();
            collectIds(EditorPanes.pane(editor, UiEditor.INSPECTOR).content(), ids);
            AssetField item = (AssetField) inInspector("inspector.resource.item");
            assertNotNull(item, ids.toString());
            assertEquals(GameAssets.Kind.ITEM, item.kind());
            AssetField entity = (AssetField) inInspector("inspector.resource.entityType");
            assertEquals(GameAssets.Kind.ENTITY, entity.kind());
        }
    }

    private static void collectIds(Widget widget, java.util.List<String> ids) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        if (widget.id() != null && !widget.id().isEmpty()) ids.add(widget.id() + ":" + widget.getClass().getSimpleName());
        for (Widget child : widget.children()) collectIds(child, ids);
    }

    private static dev.sixik.unigui.widgets.graph.NodeGraph graphIn(Widget widget) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        if (widget instanceof dev.sixik.unigui.widgets.graph.NodeGraph graph) return graph;
        for (Widget child : widget.children()) {
            var found = graphIn(child);
            if (found != null) return found;
        }
        return null;
    }

    // ------------------------------------------------------------------ перетаскивание

    @Test
    void fieldsAcceptOnlyTheirKind() {
        DragPayload stone = new Assets.Ref(GameAssets.Kind.ITEM, "minecraft:stone").payload();
        assertEquals("minecraft:stone", Assets.dropped(stone, GameAssets.Kind.ITEM).orElseThrow());
        assertEquals("minecraft:stone", Assets.dropped(stone, GameAssets.Kind.BLOCK).orElseThrow(), "an item of a block is that block");
        assertTrue(Assets.dropped(stone, GameAssets.Kind.TEXTURE).isEmpty());
        assertTrue(Assets.dropped(new Assets.Ref(GameAssets.Kind.ITEM, "minecraft:apple").payload(), GameAssets.Kind.BLOCK).isEmpty());
    }

    @Test
    void projectShadersAreOfferedBeforeGameOnes() {
        session.select(node(0));
        inspector();
        choose("Shader");
        AssetField field = (AssetField) inInspector("inspector.resource.backgroundShader");
        field.click();
        assertEquals(List.of("glow.fsh", PLASMA), field.picker().values());
        ((Button) field.picker().row(0)).click();
        assertEquals("glow.fsh", node(0).attributeText("backgroundShader", ""));
        field = (AssetField) inInspector("inspector.resource.backgroundShader");
        field.click();
        assertEquals("", field.picker().values().get(0), "a chosen value can be cleared");
        field.picker().search("mymod:shaders/own.fsh");
        ((Button) field.picker().row(0)).click();
        assertEquals("mymod:shaders/own.fsh", node(0).attributeText("backgroundShader", ""), "an unknown id can be typed");
    }
}

package dev.sixik.unigui.demo.snapshot;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.demo.ui.editor.UiEditorScreen;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.XamlEditorDocument;
import dev.sixik.unigui.editor.ui.UiEditor;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.DocumentSource;
import dev.sixik.unigui.xaml.edit.EditorSession;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Сохраняет снимки редакторов в {@code unigui-app/demo/build/snapshots} для проверки оформления без запуска игры.
 * Размер окна соответствует снимкам из игры: примерно 1036×550 логических пикселей при масштабе около двух.
 */
class EditorSnapshotsTest {
    /** Папка настроек: тесты не должны ни читать, ни писать настоящую. */
    @org.junit.jupiter.api.io.TempDir
    static Path config;

    /** Каждый снимок начинает с чистых настроек игрока: вид, запомненный одним тестом, не должен попасть в другой. */
    @org.junit.jupiter.api.BeforeEach
    void freshEditorSettings() throws IOException {
        Path settings = dev.sixik.unigui.xaml.pack.PackLibrary.open(config).settingsFile();
        dev.sixik.unigui.editor.ui.EditorSettings.forget(settings);
        Files.deleteIfExists(settings);
    }

    private static final float WIDTH = 1036.0f;
    private static final float HEIGHT = 550.0f;
    private static final float SCALE = 2.0f;
    private static final Path OUT = Path.of("build", "snapshots");

    private static void snap(Widget root, String name, String... clicks) throws IOException {
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        for (String id : clicks) {
            ((dev.sixik.unigui.widgets.interaction.Button) byId(root, id)).click();
            renderer.settle(2);
        }
        renderer.settle(3);
        Path file = OUT.resolve(name + ".png");
        renderer.write(file);
        assertTrue(Files.size(file) > 0, "the snapshot was written");
    }

    @Test
    void screenEditor() throws IOException {
        snap(UiEditorScreen.createScreen().root(), "screen");
    }

    private static UiNode find(UiNode node, String id) {
        if (id.equals(node.attributeText("id", ""))) return node;
        for (UiNode child : node.children()) {
            UiNode found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }

    private static void snapSelected(String text, String nodeId, String name, java.util.function.Function<XamlEditorDocument, DocumentEditor> shell)
            throws IOException {
        XamlEditorDocument document = new XamlEditorDocument("demo", "demo.xaml",
                EditorSession.open(DocumentSource.memory("demo", "demo.xaml", text)));
        DocumentEditor editor = shell.apply(document);
        document.session().select(find(document.session().document().root(), nodeId));
        snap(editor.root(), name);
    }

    @Test
    void screenSelection() throws IOException {
        snapSelected(UiEditorScreen.SAMPLE, "volume", "screen-selected", UiEditor::shell);
    }

    @Test
    void componentSelection() throws IOException {
        snapSelected(UiEditorScreen.COMPONENT_SAMPLE, "buy", "component-selected", UiEditor::shell);
    }

    @Test
    void boundProperty() throws IOException {
        XamlEditorDocument document = new XamlEditorDocument("demo", "demo.xaml",
                EditorSession.open(DocumentSource.memory("demo", "demo.xaml", UiEditorScreen.COMPONENT_SAMPLE)));
        DocumentEditor editor = UiEditor.shell(document);
        UiNode buy = find(document.session().document().root(), "buy");
        dev.sixik.unigui.xaml.component.Promotions.promote(document.session(), buy, "text",
                dev.sixik.unigui.xaml.component.Promotions.Kind.VARIABLE).orElseThrow();
        dev.sixik.unigui.xaml.component.Promotions.promote(document.session(), buy, "width",
                dev.sixik.unigui.xaml.component.Promotions.Kind.VARIABLE).orElseThrow();
        dev.sixik.unigui.xaml.component.Promotions.promote(document.session(), buy, "padding",
                dev.sixik.unigui.xaml.component.Promotions.Kind.PARAM).orElseThrow();
        dev.sixik.unigui.xaml.component.Promotions.promote(document.session(), buy, "flexDirection",
                dev.sixik.unigui.xaml.component.Promotions.Kind.VARIABLE).orElseThrow();
        document.session().select(buy);
        SnapshotRenderer renderer = new SnapshotRenderer(editor.root(), WIDTH, 900.0f, SCALE);
        renderer.settle(4);
        renderer.write(OUT.resolve("component-tall.png"));
    }

    private static Widget byId(Widget widget, String id) {
        if (id.equals(widget.id())) return widget;
        for (Widget child : widget.children()) {
            Widget found = byId(child, id);
            if (found != null) return found;
        }
        return null;
    }

    private static void snapEntry(String entry, String name) throws IOException {
        Widget root = UiEditorScreen.createComponentScreen().root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        ((dev.sixik.unigui.widgets.interaction.Button) byId(root, "toolbar.mode.Graph")).click();
        renderer.settle(3);
        ((dev.sixik.unigui.widgets.interaction.Button) byId(root, entry)).click();
        renderer.settle(3);
        renderer.write(OUT.resolve(name + ".png"));
    }

    @Test
    void contractVariable() throws IOException {
        snapEntry("entry.Param.Title", "contract-param");
    }

    @Test
    void contractEvent() throws IOException {
        snapEntry("entry.Event.Buy", "contract-event");
    }

    @Test
    void openMenuAndList() throws IOException {
        XamlEditorDocument document = new XamlEditorDocument("demo", "demo.xaml",
                EditorSession.open(DocumentSource.memory("demo", "demo.xaml", UiEditorScreen.SAMPLE)));
        DocumentEditor editor = UiEditor.shell(document);
        document.session().select(find(document.session().document().root(), "title"));
        SnapshotRenderer renderer = new SnapshotRenderer(editor.root(), WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        editor.shell().openMenu("Edit", new dev.sixik.unigui.api.math.MutableRect(62.0f, 4.0f, 30.0f, 20.0f));
        renderer.settle(3);
        renderer.write(OUT.resolve("menu.png"));
    }

    @Test
    void projectStyles() throws IOException {
        snap(UiEditorScreen.createProjectScreen(config).root(), "project-styles", "toolbar.mode.Styles (WIP)");
    }

    @Test
    void screenEditorCode() throws IOException {
        snap(UiEditorScreen.createScreen().root(), "screen-code", "toolbar.mode.XAML");
    }

    /** Набор XAML: список подсказок с описанием выбранного свойства. */
    @Test
    void xamlCompletion() throws IOException {
        snapCode("code-completion", "<VBox id=\"root\" spacing=\"4\">\n    <Label text=\"Shop\"/>\n    <Button \n</VBox>\n",
                "<Button ", (editor, renderer) -> "ali".chars().forEach(c -> renderer.context().routedEvents()
                        .dispatch(new dev.sixik.unigui.api.event.TextInputEvent(editor, c, 0))));
    }

    /** Значения перечисления и параметры: список открывается сразу внутри кавычек. */
    @Test
    void xamlValues() throws IOException {
        snapCode("code-values", "<Component xmlns:x=\"https://unigui.dev/xaml\" x:Name=\"Card\">\n    <Component.Contract>\n"
                        + "        <Param Name=\"Open\" Type=\"bool\" Description=\"Whether the card is expanded\"/>\n"
                        + "    </Component.Contract>\n    <Button enabled=\"\"/>\n</Component>\n",
                "enabled=\"", (editor, renderer) -> editor.showCompletionPopup().selectedCompletionIndex(2));
    }

    /** Ошибка: подчёркивание, отметка у номера строки и окно с исправлениями. */
    @Test
    void xamlProblem() throws IOException {
        snapCode("code-problem", "<VBox id=\"root\" spacing=\"4\">\n    <Label txet=\"Shop\"/>\n    <Button enabled=\"maybe\"/>\n</VBox>\n",
                "<VBox", (editor, renderer) -> renderer.context().routedEvents().dispatch(
                        new dev.sixik.unigui.api.event.KeyPressedEvent(editor, dev.sixik.unigui.api.input.KeyCodes.F8, 0, 0)));
    }

    private static void snapCode(String name, String text, String caretAfter,
                                 java.util.function.BiConsumer<dev.sixik.unigui.widgets.interaction.XmlCodeEditor, SnapshotRenderer> action)
            throws IOException {
        Widget root = UiEditorScreen.createScreen().root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        ((dev.sixik.unigui.widgets.interaction.Button) byId(root, "toolbar.mode.XAML")).click();
        renderer.settle(3);
        var editor = find(root, dev.sixik.unigui.widgets.interaction.XmlCodeEditor.class);
        renderer.context().focusManager().requestFocus(editor);
        editor.text(text);
        editor.cursorIndex(text.indexOf(caretAfter) + caretAfter.length());
        renderer.settle(3);
        action.accept(editor, renderer);
        renderer.settle(3);
        assertTrue(editor.completionPopupOpened() || editor.hintPopupOpened());
        Path file = OUT.resolve(name + ".png");
        renderer.write(file);
        assertTrue(Files.size(file) > 0, "the snapshot was written");
    }

    private static <T extends Widget> T find(Widget widget, Class<T> type) {
        if (type.isInstance(widget)) return type.cast(widget);
        for (Widget child : widget.children()) {
            T found = find(child, type);
            if (found != null) return found;
        }
        return null;
    }

    /** Сфокусированный редактор кода: подсветка текущей строки и рамки вокруг парных скобок у каретки. */
    @Test
    void codeEditorFocused() throws IOException {
        String code = String.join("\n", "void main() {", "    if (ready(items[0])) {", "        run(\"go\", 42); // start",
                "    }", "}", "");
        dev.sixik.unigui.widgets.interaction.CodeEditor editor = new dev.sixik.unigui.widgets.interaction.CodeEditor(code);
        editor.language(dev.sixik.unigui.widgets.interaction.KeywordLanguage.builder("snapshot-script")
                .keywords("if", "return").types("void").lineComment("//").build());
        SnapshotRenderer renderer = new SnapshotRenderer(editor, 420.0f, 140.0f, SCALE);
        renderer.settle(2);
        renderer.context().focusManager().requestFocus(editor);
        // Каретка между "))": скобка после каретки важнее, поэтому подсвечивается пара условия if.
        editor.cursorIndex(code.indexOf("])") + 2);
        renderer.settle(2);
        Path file = OUT.resolve("code-editor-focused.png");
        renderer.write(file);
        assertTrue(Files.size(file) > 0, "the snapshot was written");
    }

    /** JSON через реестр языков: ключи, строки, числа, константы и ошибка автопроверки на висячей запятой. */
    @Test
    void codeEditorJson() throws IOException {
        String code = String.join("\n", "{", "  // pack settings", "  \"name\": \"Recipe Machine\",",
                "  \"version\": 3,", "  \"enabled\": true,", "  \"tags\": [\"ui\", null],", "}", "");
        dev.sixik.unigui.widgets.interaction.CodeEditor editor = new dev.sixik.unigui.widgets.interaction.CodeEditor(code);
        editor.validationDelayMs(0);
        editor.languageName("json");
        SnapshotRenderer renderer = new SnapshotRenderer(editor, 420.0f, 150.0f, SCALE);
        renderer.settle(3);
        assertTrue(!editor.diagnostics().isEmpty(), "the trailing comma is reported without validateCode()");
        Path file = OUT.resolve("code-editor-json.png");
        renderer.write(file);
        assertTrue(Files.size(file) > 0, "the snapshot was written");
    }

    @Test
    void componentEditor() throws IOException {
        snap(UiEditorScreen.createComponentScreen().root(), "component");
    }

    @Test
    void componentGraph() throws IOException {
        snap(UiEditorScreen.createComponentScreen().root(), "component-graph", "toolbar.mode.Graph");
    }

    @Test
    void projectEditor() throws IOException {
        snap(UiEditorScreen.createProjectScreen(config).root(), "project");
    }

    /** События виджета в Details: направленное в граф показано кнопкой, у свободного — плюс. */
    @Test
    void widgetEvents() throws IOException {
        XamlEditorDocument document = new XamlEditorDocument("demo", "demo.xaml",
                EditorSession.open(DocumentSource.memory("demo", "demo.xaml", UiEditorScreen.COMPONENT_SAMPLE)));
        DocumentEditor editor = UiEditor.shell(document);
        document.session().select(find(document.session().document().root(), "buy"));
        SnapshotRenderer renderer = new SnapshotRenderer(editor.root(), WIDTH, HEIGHT, SCALE);
        renderer.settle(4);
        renderer.write(OUT.resolve("widget-events.png"));
        ((dev.sixik.unigui.widgets.interaction.Button) byId(editor.root(), "inspector.bind.text")).click();
        renderer.settle(3);
        renderer.write(OUT.resolve("widget-bind.png"));
    }

    /** Счётчик на чистом экране: событие кнопки показано в середине графа, виджеты стоят рядом с переменными. */
    @Test
    void handledEventInGraph() throws IOException {
        XamlEditorDocument document = new XamlEditorDocument("demo", "demo.xaml",
                EditorSession.open(DocumentSource.memory("demo", "demo.xaml",
                        "<VBox><Label id=\"count\" text=\"0\"/><Button id=\"plus\" text=\"+\"/><Slider id=\"speed\"/></VBox>")));
        DocumentEditor editor = UiEditor.shell(document);
        var session = document.session();
        dev.sixik.unigui.xaml.component.Promotions.promote(session, find(session.document().root(), "count"), "text",
                dev.sixik.unigui.xaml.component.Promotions.Kind.VARIABLE, dev.sixik.unigui.xaml.component.ParamType.INT);
        dev.sixik.unigui.xaml.component.Promotions.handler(session, find(session.document().root(), "speed"), "onValueChanged");
        session.select(find(session.document().root(), "plus"));
        SnapshotRenderer renderer = new SnapshotRenderer(editor.root(), WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        ((dev.sixik.unigui.widgets.interaction.Button) byId(editor.root(), "inspector.event.onClick")).click();
        renderer.settle(4);
        renderer.write(OUT.resolve("handled-event.png"));
        session.apply(dev.sixik.unigui.xaml.logic.GraphEdits.addNode(session.document().root(), "show", "Widget.Set",
                java.util.Map.of("Target", "plus", "Property", "text"), 260.0f, 0.0f));
        editor.context().commands().run("edit.delete", editor.context());
        renderer.settle(3);
        renderer.write(OUT.resolve("delete-used.png"));
    }

    /** Экран мода: члены из Java в My Blueprint с замком, их детали, а в предпросмотре — образцы данных. */
    @Test
    void modScreen() throws Exception {
        try (AutoCloseable registration = dev.sixik.unigui.xaml.pack.UiMods.register(
                dev.sixik.unigui.xaml.component.UiContract.screen("modsnap:shop")
                        .param("Balance", "int", "100", "Coins of the player")
                        .param("Title", "string", "Shop", "Caption of the window")
                        .var("Selected", "string", null, "Product chosen by the player")
                        .event("BalanceChanged", dev.sixik.unigui.xaml.component.Contract.Direction.IN)
                        .function("Buy", f -> f.input("title", "string").description("Sends the purchase to the server"))
                        .function("PriceText", f -> f.input("price", "int").output("text", "string").pure().overridable())
                        .sample("Balance", 42)
                        .build())) {
            dev.sixik.unigui.xaml.project.Project project = dev.sixik.unigui.xaml.project.Project.create(
                    new dev.sixik.unigui.xaml.pack.PackManifest("modsnap", "1", "Shop", ""));
            project.createScreen("shop");
            project.session("screens/shop.xaml").replaceText("""
                    <VBox id="root" spacing="6" padding="10">
                      <Label id="title" text="{Param Title}"/>
                      <Label id="balance" text="{Param Balance}"/>
                    </VBox>
                    """);
            DocumentEditor editor = UiEditor.project(project, null, null);
            SnapshotRenderer renderer = new SnapshotRenderer(editor.root(), WIDTH, HEIGHT, SCALE);
            renderer.settle(3);
            for (String id : new String[]{"content.folder.screens/", "content.file.screens/shop.xaml", "content.file.screens/shop.xaml"}) {
                ((dev.sixik.unigui.widgets.interaction.Button) byId(editor.root(), id)).click();
                renderer.settle(2);
            }
            renderer.settle(3);
            renderer.write(OUT.resolve("mod-screen.png"));
            ((dev.sixik.unigui.widgets.interaction.Button) byId(editor.root(), "toolbar.mode.Graph")).click();
            renderer.settle(3);
            ((dev.sixik.unigui.widgets.interaction.Button) byId(editor.root(), "entry.Param.Balance")).click();
            renderer.settle(3);
            renderer.write(OUT.resolve("mod-contract.png"));
            ((dev.sixik.unigui.widgets.interaction.Button) byId(editor.root(), "entry.Native.PriceText")).click();
            renderer.settle(3);
            renderer.write(OUT.resolve("mod-function.png"));
        }
    }

    /** Библиотека редактора: проекты, пак без проекта и пример. */
    @Test
    void library(@org.junit.jupiter.api.io.TempDir Path own) throws Exception {
        var library = dev.sixik.unigui.xaml.pack.PackLibrary.open(own);
        library.createProject(new dev.sixik.unigui.xaml.pack.PackManifest("my_hud", "1.2", "My HUD", "Health and hunger bars"));
        library.createProject(new dev.sixik.unigui.xaml.pack.PackManifest("shop_ui", "1.0", "Shop", ""));
        var shared = dev.sixik.unigui.xaml.project.Project.create(
                new dev.sixik.unigui.xaml.pack.PackManifest("quests", "2.0", "Quest book", "Sent by a friend"));
        shared.createScreen("book");
        java.nio.file.Files.createDirectories(library.packs());
        java.nio.file.Files.write(library.packs().resolve("quests.zip"), shared.toArchive());
        Widget root = UiEditorScreen.createLibraryScreen(own).root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(4);
        renderer.write(OUT.resolve("library.png"));
        ((dev.sixik.unigui.widgets.interaction.Button) byId(root, "browser.remove.shop_ui")).click();
        renderer.settle(4);
        renderer.write(OUT.resolve("library-remove.png"));
    }

    /** Проект поверх пака мода: файлы мода отмечены MOD, изменённые — EDITED, свои — без отметки. */
    @Test
    void modDefaults() throws Exception {
        var modPack = dev.sixik.unigui.xaml.pack.AssetPack.read(new dev.sixik.unigui.xaml.pack.AssetPackWriter(
                new dev.sixik.unigui.xaml.pack.PackManifest("sdm_shop", "1", "Shop", ""))
                .add("screens/shop.xaml", "<VBox><Label text=\"Shop\"/></VBox>")
                .add("screens/cart.xaml", "<VBox><Label text=\"Cart\"/></VBox>")
                .add("screens/history.xaml", "<VBox/>").toBytes());
        var project = dev.sixik.unigui.xaml.project.Project.of(modPack);
        project.defaults(modPack);
        project.session("screens/cart.xaml").replaceText("<VBox><Label text=\"My cart\"/></VBox>");
        project.createScreen("bonus");
        DocumentEditor editor = UiEditor.project(project, null, null);
        SnapshotRenderer renderer = new SnapshotRenderer(editor.root(), WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        ((dev.sixik.unigui.widgets.interaction.Button) byId(editor.root(), "content.folder.screens/")).click();
        renderer.settle(3);
        renderer.write(OUT.resolve("mod-defaults.png"));
    }

    /** Три вкладки: у структуры свой режим, а изменённые документы отмечены точкой. */
    @Test
    void projectStruct() throws IOException {
        project("project-struct", "structs/product.xaml");
    }

    @Test
    void projectWidgetGraph() throws IOException {
        project("project-graph", "components/productCard.xaml", "toolbar.mode.Graph");
    }

    @Test
    void shopScreens() throws IOException {
        project("shop-designer", "screens/shop.xaml");
        project("shop-graph", "screens/shop.xaml", "toolbar.mode.Graph");
        project("shop-function", "screens/shop.xaml", "toolbar.mode.Graph", "entry.Function.Matches");
        project("shop-list-variable", "screens/shop.xaml", "toolbar.mode.Graph", "entry.Var.Items");
    }

    /** Анимация окна: пустая панель, выбранный кадр с ключом и запись, в которой инспектор показывает этот кадр. */
    @Test
    void animationScreens() throws IOException {
        DocumentEditor editor = UiEditor.project(UiEditorScreen.sampleProject(), null, null);
        Widget root = editor.root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        for (String id : new String[]{"content.folder.screens/", "content.file.screens/window.xaml", "content.file.screens/window.xaml"}) {
            ((dev.sixik.unigui.widgets.interaction.Button) byId(root, id)).click();
            renderer.settle(2);
        }
        // Панель анимаций открывается своей вкладкой рядом с файлами.
        editor.shell().openPanel(UiEditor.ANIMATIONS);
        renderer.settle(3);
        renderer.write(OUT.resolve("animation-list.png"));
        ((dev.sixik.unigui.widgets.interaction.Button) byId(root, "animations.item.Appear")).click();
        renderer.settle(3);
        var rows = byId(root, "timeline.rows");
        press(rows, 246.0f, 42.0f); // ключ scale на 0.35 с
        renderer.settle(3);
        renderer.write(OUT.resolve("animation-key.png"));
        ((dev.sixik.unigui.widgets.interaction.Button) byId(root, "animations.record")).click();
        renderer.settle(3);
        renderer.write(OUT.resolve("animation-record.png"));
        project("animation-graph", "screens/window.xaml", "toolbar.mode.Graph");
    }

    private static void press(Widget widget, float x, float y) {
        var at = widget.layoutBounds();
        widget.handle(new dev.sixik.unigui.api.event.PointerPressedEvent(widget, at.x() + x, at.y() + y, x, y, 0,
                dev.sixik.unigui.api.input.PointerButton.PRIMARY));
        widget.handle(new dev.sixik.unigui.api.event.PointerReleasedEvent(widget, at.x() + x, at.y() + y, x, y, 0,
                dev.sixik.unigui.api.input.PointerButton.PRIMARY));
    }

    /** Палитра, открытая протянутым в пустоту проводом: только ноды, в которые он войдёт. */
    @Test
    void paletteFromAWire() throws IOException {
        Widget root = UiEditorScreen.createComponentScreen().root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        ((dev.sixik.unigui.widgets.interaction.Button) byId(root, "toolbar.mode.Graph")).click();
        renderer.settle(4);
        var graph = graphIn(root);
        assertTrue(graph.openNodePaletteFromPort(new dev.sixik.unigui.widgets.graph.NodeGraphPortRef("price", "value"),
                480.0f, 220.0f));
        renderer.settle(4);
        renderer.write(OUT.resolve("wire-palette.png"));
    }

    /** Новая переменная сразу переименовывается: поле ввода высотой в строку. */
    @Test
    void contractRename() throws IOException {
        Widget root = UiEditorScreen.createProjectScreen(config).root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        for (String id : new String[]{"content.folder.screens/", "content.file.screens/shop.xaml", "content.file.screens/shop.xaml",
                "toolbar.mode.Graph", "add.Var"}) {
            ((dev.sixik.unigui.widgets.interaction.Button) byId(root, id)).click();
            renderer.settle(4);
        }
        renderer.write(OUT.resolve("contract-rename.png"));

        var project = dev.sixik.unigui.xaml.project.Project.create(new dev.sixik.unigui.xaml.pack.PackManifest("fx", "1", "FX", ""));
        project.createScreen("main");
        DocumentEditor editor = UiEditor.project(project, null, null);
        SnapshotRenderer small = new SnapshotRenderer(editor.root(), WIDTH, HEIGHT, SCALE);
        small.settle(3);
        for (String id : new String[]{"content.folder.screens/", "content.file.screens/main.xaml", "content.file.screens/main.xaml",
                "toolbar.mode.Graph", "add.Var"}) {
            ((dev.sixik.unigui.widgets.interaction.Button) byId(editor.root(), id)).click();
            small.settle(4);
        }
        small.write(OUT.resolve("contract-rename-small.png"));
    }

    /** Граф магазина один к одному: выбранная группа, затем палитра и меню ноды по правой кнопке. */
    @Test
    void blueprintGraph() throws IOException {
        Widget root = UiEditorScreen.createProjectScreen(config).root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        for (String id : new String[]{"content.folder.screens/", "content.file.screens/shop.xaml", "content.file.screens/shop.xaml", "toolbar.mode.Graph"}) {
            ((dev.sixik.unigui.widgets.interaction.Button) byId(root, id)).click();
            renderer.settle(4);
        }
        var graph = graphIn(root);
        var first = graph.regions().get(1);
        graph.viewport(24.0f - first.x() * 0.75f, 30.0f - first.y() * 0.75f, 0.75f);
        for (var item : first.containedItems(graph).subList(1, 4)) graph.selectItem(item, true);
        graph.item(first.containedItems(graph).get(0).id()).issues(1, java.util.List.of("Breakpoint"));
        renderer.settle(3);
        renderer.write(OUT.resolve("blueprint-graph.png"));

        graph.openNodePalette(260.0f, 170.0f);
        renderer.settle(4);
        renderer.write(OUT.resolve("blueprint-palette.png"));
        typeInto(graph.nodePalette(), "set");
        renderer.settle(4);
        renderer.write(OUT.resolve("blueprint-palette-search.png"));
        graph.nodePalette().close();
        graph.openNodeMenu(420.0f, 190.0f);
        renderer.settle(4);
        renderer.write(OUT.resolve("blueprint-menu.png"));
    }

    /** Компактные операторы, точка на проводе, рамка выделения и нода с ошибкой. */
    /** Группа рамки: вид, один цвет, толщина и скругление. */
    @Test
    void borderGroup() throws IOException {
        var project = UiEditorScreen.sampleProject();
        Widget root = UiEditor.project(project, null, null).root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        click(root, renderer, "content.file.screens/window.xaml");
        click(root, renderer, "content.file.screens/window.xaml");
        var session = project.session("screens/window.xaml");
        session.select(node(session.document().root(), "window"));
        renderer.settle(3);
        ((dev.sixik.unigui.widgets.interaction.TextField) byId(root, "inspector.search")).text("border");
        renderer.settle(3);
        ((dev.sixik.unigui.widgets.interaction.ComboBox) byId(root, "inspector.border.type")).selectedIndex(2);
        renderer.settle(3);
        renderer.write(OUT.resolve("border-group.png"));
    }

    /** Рамка выбора, несколько выбранных виджетов, изменение размера за маркер и меню — настоящей мышью. */
    @Test
    void severalWidgets() throws IOException {
        var session = dev.sixik.unigui.xaml.edit.EditorSession.open(dev.sixik.unigui.xaml.edit.DocumentSource.memory("s", "S", """
                <StackPanel width="360" height="240">
                  <Button id="buy" text="Buy" horizontalAlignment="start" verticalAlignment="start" width="90" height="30" margin="30 0 0 30"/>
                  <Button id="sell" text="Sell" horizontalAlignment="start" verticalAlignment="start" width="90" height="30" margin="80 0 0 30"/>
                  <Label id="price" text="Price: 100" horizontalAlignment="center" verticalAlignment="center"/>
                  <ProgressBar id="stock" value="0.6" horizontalAlignment="end" verticalAlignment="end" width="140" height="12" margin="0 20 20 0"/>
                </StackPanel>"""));
        Widget root = UiEditor.shell(new XamlEditorDocument("s", "S", session)).root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(4);
        var input = new dev.sixik.unigui.api.input.InputHandle(root, renderer.context());
        var left = dev.sixik.unigui.api.input.PointerButton.PRIMARY;
        Widget surface = byId(root, "viewport.surface");
        Widget buy = byId(surface.parent(), "buy");
        Widget sell = byId(surface.parent(), "sell");
        assertTrue(buy != null && sell != null, "the preview is in the tree");
        Widget frame = byId(root, "viewport.frame");
        float zoom = frame.transform().scale().x();
        float x = canvasBounds(buy).x();
        float y = canvasBounds(buy).y();
        input.pointerPressed(x - 12.0f, y - 12.0f, 0, left);
        input.pointerMoved(x + 60.0f, y + 40.0f, 0);
        input.pointerMoved(x + 130.0f * zoom, y + 92.0f * zoom, 0);
        renderer.settle(2);
        renderer.write(OUT.resolve("several-marquee.png"));
        input.pointerReleased(x + 130.0f * zoom, y + 92.0f * zoom, 0, left);
        assertEquals(2, session.selection().size());
        renderer.settle(3);
        renderer.write(OUT.resolve("several-selected.png"));

        session.select(session.document().root().children().get(2));
        renderer.settle(3);
        Widget price = byId(surface.parent(), "price");
        var priceBounds = canvasBounds(price);
        x = priceBounds.x() + 10.0f;
        y = priceBounds.y() + priceBounds.height() * 0.5f;
        input.pointerPressed(x, y, 0, left);
        input.pointerMoved(x + 2.0f, y + 30.0f, 0);
        renderer.settle(3);
        renderer.write(OUT.resolve("snap-center.png"));
        input.pointerReleased(x + 2.0f, y + 30.0f, 0, left);
        session.undo();
        renderer.settle(3);

        session.select(session.document().root().children().get(0));
        renderer.settle(3);
        var buyBounds = canvasBounds(byId(surface.parent(), "buy"));
        float right = buyBounds.right();
        float bottom = buyBounds.bottom();
        input.pointerMoved(right, bottom, 0);
        input.pointerPressed(right, bottom, 0, left);
        input.pointerMoved(right + 40.0f * zoom, bottom + 12.0f * zoom, 0);
        renderer.settle(3);
        renderer.write(OUT.resolve("resize-widget.png"));
        input.pointerReleased(right + 40.0f * zoom, bottom + 12.0f * zoom, 0, left);
        assertEquals("130", session.document().root().children().get(0).attributeText("width", ""));
        renderer.settle(3);

        input.pointerPressed(right, bottom, 0, dev.sixik.unigui.api.input.PointerButton.SECONDARY);
        input.pointerReleased(right, bottom, 0, dev.sixik.unigui.api.input.PointerButton.SECONDARY);
        renderer.settle(3);
        renderer.write(OUT.resolve("widget-menu.png"));
    }

    /** Последняя кнопка с этим текстом: меню лежит поверх панелей. */
    private static Widget byText(Widget widget, String text) {
        for (int i = widget.children().size() - 1; i >= 0; i--) {
            Widget found = byText(widget.children().get(i), text);
            if (found != null) return found;
        }
        return widget instanceof dev.sixik.unigui.widgets.interaction.Button button && text.equals(button.text()) ? widget : null;
    }

    private static dev.sixik.unigui.api.math.RectView canvasBounds(Widget target) {
        for (Widget owner = target; owner != null; owner = owner.parent()) {
            if ("viewport.frame".equals(owner.id())) {
                return dev.sixik.unigui.api.math.TransformGeometry.transformedBounds(
                        target.layoutBounds(), owner.layoutBounds(), owner.transform());
            }
        }
        return target.layoutBounds();
    }

    private static void press(Widget root, SnapshotRenderer renderer, Widget target, dev.sixik.unigui.api.input.PointerButton button) {
        var input = new dev.sixik.unigui.api.input.InputHandle(root, renderer.context());
        var bounds = canvasBounds(target);
        float x = bounds.x() + bounds.width() * 0.5f;
        float y = bounds.y() + bounds.height() * 0.5f;
        input.pointerMoved(x, y, 0);
        input.pointerPressed(x, y, 0, button);
        input.pointerReleased(x, y, 0, button);
        renderer.settle(3);
    }

    /** Wrap With и Extract to Widget настоящей мышью: меню, вопрос об имени и новый виджет в списке файлов. */
    @Test
    void wrapAndExtract() throws IOException {
        var project = UiEditorScreen.sampleProject();
        project.session("components/productCard.xaml").replaceText(UiEditorScreen.COMPONENT_SAMPLE);
        DocumentEditor editor = UiEditor.project(project, null, null);
        Widget root = editor.root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        click(root, renderer, "content.folder.components/");
        click(root, renderer, "content.file.components/productCard.xaml");
        click(root, renderer, "content.file.components/productCard.xaml");
        renderer.settle(4);
        var left = dev.sixik.unigui.api.input.PointerButton.PRIMARY;
        press(root, renderer, byId(root, "buy"), dev.sixik.unigui.api.input.PointerButton.SECONDARY);
        press(root, renderer, byText(root, "Wrap With"), left);
        renderer.write(OUT.resolve("wrap-menu.png"));
        press(root, renderer, byText(root, "HBox"), left);
        assertTrue(project.session("components/productCard.xaml").text().contains("<HBox>"), "the button is wrapped");
        press(root, renderer, byId(root, "buy"), dev.sixik.unigui.api.input.PointerButton.SECONDARY);
        press(root, renderer, byText(root, "Extract to Widget..."), left);
        renderer.write(OUT.resolve("extract-question.png"));
        click(root, renderer, "extract.accept");
        renderer.settle(4);
        renderer.write(OUT.resolve("extract-done.png"));
        assertEquals(java.util.List.of(), project.check());
    }

    private static String textOf(Widget widget, String part) {
        if (widget instanceof dev.sixik.unigui.widgets.display.Label label && label.text().contains(part)) return label.text();
        for (Widget child : widget.children()) {
            String found = textOf(child, part);
            if (found != null) return found;
        }
        return null;
    }

    /** Окно игры и GUI Scale: на 2 окно магазина помещается, на 4 ему не хватает места. */
    @Test
    void guiScale() throws IOException {
        var session = dev.sixik.unigui.xaml.edit.EditorSession.open(dev.sixik.unigui.xaml.edit.DocumentSource.memory("s", "S", """
                <StackPanel>
                  <Box id="shop" horizontalAlignment="center" verticalAlignment="center" width="520" height="220" padding="8" background="#335577">
                    <Label text="Shop"/>
                  </Box>
                </StackPanel>"""));
        Widget root = UiEditor.shell(new XamlEditorDocument("s", "S", session)).root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        var screens = (dev.sixik.unigui.widgets.interaction.ComboBox) byId(root, "viewport.screen");
        screens.selectedIndex(screens.items().indexOf("1920x1080"));
        var scales = (dev.sixik.unigui.widgets.interaction.ComboBox) byId(root, "viewport.guiScale");
        scales.selectedIndex(2);
        renderer.settle(4);
        renderer.write(OUT.resolve("gui-scale-2.png"));
        assertTrue(textOf(root, "does not fit") == null, "it fits");
        scales.selectedIndex(4);
        renderer.settle(4);
        renderer.write(OUT.resolve("gui-scale-4.png"));
        assertTrue(textOf(root, "Box #shop does not fit") != null, "the author is told what does not fit");
    }

    private static String backupLabel(Widget root) {
        return ((dev.sixik.unigui.widgets.display.Label) byId(root, "status.autosave")).text();
    }

    /** Закрыли с правками и открыли снова: вопрос о копии, затем строка состояния после восстановления. */
    @Test
    void autosave(@org.junit.jupiter.api.io.TempDir Path own) throws IOException {
        var project = UiEditorScreen.sampleProject();
        var closed = UiEditor.project(project, own.resolve("demo"), null);
        project.session("screens/profile.xaml").replaceText(UiEditorScreen.SAMPLE.replace("<VBox", "<VBox tooltip=\"edited\""));
        project.createStruct("Order");
        closed.root().dispose();

        Widget root = UiEditorScreen.createProjectScreen(own).root();
        assertTrue(byId(root, "recovery.files") == null, "another folder has no backup");
        DocumentEditor editor = UiEditor.project(UiEditorScreen.sampleProject(), own.resolve("demo"), null);
        UiEditor.openFirst(editor);
        root = editor.root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(5);
        renderer.write(OUT.resolve("autosave-question.png"));
        click(root, renderer, "recovery.restore");
        for (int i = 0; i < 400 && backupLabel(root).isBlank(); i++) renderer.settle(1);
        renderer.write(OUT.resolve("autosave-restored.png"));
        assertTrue(backupLabel(root).startsWith("Backup at"), backupLabel(root));
    }

    /** Output Log после Play: события, Print, ошибка графа и остановка. */
    @Test
    void outputLog() throws IOException {
        var session = dev.sixik.unigui.xaml.edit.EditorSession.open(dev.sixik.unigui.xaml.edit.DocumentSource.memory("s", "S", """
                <Component Name="ProductCard">
                  <Component.Contract>
                    <Event Name="Bought" Direction="Out" Args="id:string"/><Event Name="Refresh" Direction="In"/>
                  </Component.Contract>
                  <VBox><Button id="buy" text="Buy"/></VBox>
                </Component>"""));
        Widget root = UiEditor.shell(new XamlEditorDocument("s", "S", session)).root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(4);
        var doc = session.document().root();
        session.apply(dev.sixik.unigui.xaml.logic.GraphEdits.addNode(doc, "start", "Event.Construct", java.util.Map.of(), 0, 0));
        session.apply(dev.sixik.unigui.xaml.logic.GraphEdits.addNode(doc, "print", "Debug.Print",
                java.util.Map.of("value", "Card is ready"), 200, 0));
        session.apply(dev.sixik.unigui.xaml.logic.GraphEdits.connect(doc, "start.then", "print.exec"));
        renderer.settle(3);
        for (int i = 0; i < 2; i++) {
            click(root, renderer, "viewport.play");
            click(root, renderer, "viewport.play");
        }
        click(root, renderer, "viewport.play");
        renderer.settle(4);
        renderer.write(OUT.resolve("output-log.png"));

        session.replaceText(session.text().replace("<Button id=\"buy\"", "<Button id=\"buy\" aVeryLongAttributeNameThatDoesNotExistOnThisButtonAndMakesTheMessageWiderThanThePanelOfTheLog=\"red\""));
        renderer.settle(4);
        click(root, renderer, "viewport.play");
        renderer.settle(4);
        var log = (dev.sixik.unigui.widgets.interaction.CodeEditor) byId(root, "log.lines");
        float x = log.layoutBounds().x() + 60.0f;
        float y = log.layoutBounds().y() + 10.0f;
        var input = new dev.sixik.unigui.api.input.InputHandle(root, renderer.context());
        var left = dev.sixik.unigui.api.input.PointerButton.PRIMARY;
        input.pointerPressed(x, y, 0, left);
        input.pointerMoved(x + 90.0f, y + 24.0f, 0);
        input.pointerReleased(x + 90.0f, y + 24.0f, 0, left);
        renderer.settle(2);
        renderer.write(OUT.resolve("output-log-selected.png"));

        // Меню забирает фокус, но выделение остаётся, а Copy возвращает фокус тексту.
        String selected = log.selectedText();
        var right = dev.sixik.unigui.api.input.PointerButton.SECONDARY;
        input.pointerPressed(x, y, 0, right);
        input.pointerReleased(x, y, 0, right);
        renderer.settle(2);
        input.pointerMoved(x + 20.0f, y + 10.0f, 0);
        renderer.settle(2);
        renderer.write(OUT.resolve("output-log-menu.png"));
        org.junit.jupiter.api.Assertions.assertEquals(selected, log.selectedText());
        input.pointerPressed(x + 20.0f, y + 10.0f, 0, left);
        input.pointerReleased(x + 20.0f, y + 10.0f, 0, left);
        renderer.settle(2);
        org.junit.jupiter.api.Assertions.assertEquals(selected, renderer.context().clipboard().getText());
        renderer.context().clipboard().setText("");
        input.keyPressed(dev.sixik.unigui.api.input.KeyCodes.C, 0, dev.sixik.unigui.api.input.KeyModifiers.CONTROL);
        org.junit.jupiter.api.Assertions.assertEquals(selected, renderer.context().clipboard().getText());

        // Обе полосы берутся мышью у самого края поля.
        var bounds = log.layoutBounds();
        float edgeX = bounds.x() + bounds.width() - 0.5f;
        float edgeY = bounds.y() + bounds.height() - 0.5f;
        log.scrollTo(0.0f, 0.0f);
        input.pointerPressed(edgeX, bounds.y() + 8.0f, 0, left);
        input.pointerMoved(edgeX, bounds.y() + 60.0f, 0);
        input.pointerReleased(edgeX, bounds.y() + 60.0f, 0, left);
        org.junit.jupiter.api.Assertions.assertTrue(log.scrollY() > 0.0f);
        input.pointerPressed(bounds.x() + 20.0f, edgeY, 0, left);
        input.pointerMoved(bounds.x() + 200.0f, edgeY, 0);
        renderer.settle(2);
        renderer.write(OUT.resolve("output-log-scrolled.png"));
        input.pointerReleased(bounds.x() + 200.0f, edgeY, 0, left);
        org.junit.jupiter.api.Assertions.assertTrue(log.scrollX() > 0.0f);
    }

    /** Нода Print из палитры: поле значения и выход потока. */
    @Test
    void printNode() throws IOException {
        Widget root = UiEditorScreen.createComponentScreen().root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        ((dev.sixik.unigui.widgets.interaction.Button) byId(root, "toolbar.mode.Graph")).click();
        renderer.settle(4);
        var graph = graphIn(root);
        graph.viewport(-10.0f, 20.0f, 1.0f);
        String key = graph.nodeTypes().all().stream().map(type -> type.id()).filter(id -> id.contains("Print")).findFirst().orElseThrow();
        graph.spawn(key, 60.0f, 20.0f);
        renderer.settle(3);
        renderer.write(OUT.resolve("print-node.png"));
    }

    @Test
    void blueprintNodes() throws IOException {
        Widget root = UiEditorScreen.createComponentScreen().root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        ((dev.sixik.unigui.widgets.interaction.Button) byId(root, "toolbar.mode.Graph")).click();
        renderer.settle(4);
        var graph = graphIn(root);
        graph.viewport(-10.0f, 20.0f, 1.0f);
        String[] types = {"Math_Add", "Math_Multiply", "Logic_And", "Logic_Not", "Math_Max", "Text_Concat"};
        for (int i = 0; i < types.length; i++) graph.spawn(types[i], 40.0f + i % 3 * 170.0f, 10.0f + i / 3 * 100.0f);
        var items = graph.items();
        int last = items.size();
        var sum = items.get(last - 6);
        var product = items.get(last - 5);
        graph.addConnection("sum", new dev.sixik.unigui.widgets.graph.NodeGraphPortRef(sum.id(), "result"),
                new dev.sixik.unigui.widgets.graph.NodeGraphPortRef(product.id(), "b"));
        graph.insertReroute("sum", 180.0f, 70.0f);
        items = graph.items();
        items.get(last - 1).issues(2, java.util.List.of("Broken"));
        renderer.settle(3);
        var at = graph.layoutBounds();
        graph.handle(new dev.sixik.unigui.api.event.PointerPressedEvent(graph, at.x() + 8, at.y() + 10, 8, 10, 0,
                dev.sixik.unigui.api.input.PointerButton.PRIMARY));
        graph.handle(new dev.sixik.unigui.api.event.PointerMovedEvent(graph, at.x() + 240, at.y() + 130, 240, 130, 0));
        renderer.settle(2);
        renderer.write(OUT.resolve("blueprint-nodes.png"));
    }

    /** Виджет на полотне — ссылка: из неё тянут провод и выбирают Get или Set нужного свойства. */
    @Test
    void widgetReference() throws IOException {
        Widget root = UiEditorScreen.createComponentScreen().root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        click(root, renderer, "toolbar.mode.Graph");
        var graph = graphIn(root);
        graph.viewport(-10.0f, 280.0f, 1.0f);
        graph.spawn("Widget_Reference_price", 40.0f, -230.0f);
        renderer.settle(3);
        var items = graph.items();
        var pin = new dev.sixik.unigui.widgets.graph.NodeGraphPortRef(items.get(items.size() - 1).id(), "value");
        float[][] places = {{430.0f, 170.0f}, {430.0f, 240.0f}, {430.0f, 330.0f}};
        String[] searches = {"get text", "set text", "set visibility"};
        for (int i = 0; i < searches.length; i++) {
            assertTrue(graph.openNodePaletteFromPort(pin, places[i][0], places[i][1]));
            renderer.settle(3);
            if (i == 0) renderer.write(OUT.resolve("widget-reference-palette.png"));
            typeInto(root, searches[i]);
            renderer.settle(2);
            assertTrue(pickOpened(root), searches[i]);
            renderer.settle(3);
        }
        renderer.write(OUT.resolve("widget-reference.png"));
    }

    private static boolean pickOpened(Widget widget) {
        if (widget instanceof dev.sixik.unigui.widgets.graph.NodePalette palette) return palette.pickSelected();
        for (Widget child : java.util.List.copyOf(widget.children())) if (pickOpened(child)) return true;
        return false;
    }

    /** Пины коллекций на нодах и списки типов прямо в ноде. */
    @Test
    void collectionNodes() throws IOException {
        Widget root = UiEditorScreen.createComponentScreen().root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        click(root, renderer, "toolbar.mode.Graph");
        var graph = graphIn(root);
        graph.viewport(-10.0f, 280.0f, 1.0f);
        String[] types = {"Map_Make", "Map_Find", "Flow_ForEachMap", "Set_Make", "Set_Union", "List_Make"};
        for (int i = 0; i < types.length; i++) {
            String prefix = types[i]; // ключ записи каталога содержит и её атрибуты
            String key = graph.nodeTypes().all().stream().map(dev.sixik.unigui.widgets.graph.node.NodeType::id)
                    .filter(id -> id.startsWith(prefix)).findFirst().orElseThrow();
            graph.spawn(key, new float[]{30.0f, 220.0f, 425.0f}[i % 3], -260.0f + i / 3 * 140.0f);
            renderer.settle(2);
        }
        renderer.write(OUT.resolve("type-nodes.png"));
    }

    private static String texts(Widget widget) {
        return ((dev.sixik.unigui.widgets.interaction.Button) widget).text();
    }

    private static void closePalettes(Widget widget) {
        for (Widget child : java.util.List.copyOf(widget.children())) closePalettes(child);
        if (widget instanceof dev.sixik.unigui.widgets.graph.NodePalette palette) palette.close();
    }

    private static void click(Widget root, SnapshotRenderer renderer, String id) {
        ((dev.sixik.unigui.widgets.interaction.Button) byId(root, id)).click();
        renderer.settle(3);
    }

    /** Выбор типа: дерево с поиском, вид коллекции, словарь и перетаскивание структуры настоящей мышью. */
    @Test
    void typePicker() throws IOException {
        Widget root = UiEditorScreen.createProjectScreen(config).root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        click(root, renderer, "content.folder.structs/");
        click(root, renderer, "content.file.structs/product.xaml");
        click(root, renderer, "content.file.structs/product.xaml");
        renderer.settle(3);
        for (int i = 0; i < 3; i++) click(root, renderer, "struct.add");
        renderer.write(OUT.resolve("type-struct.png"));
        click(root, renderer, "struct.field.field1.type.Element");
        renderer.write(OUT.resolve("type-list.png"));
        typeInto(root, "in");
        renderer.settle(3);
        renderer.write(OUT.resolve("type-search.png"));
        closePalettes(root);
        renderer.settle(2);
        click(root, renderer, "struct.field.field1.type.Container");
        renderer.write(OUT.resolve("type-container.png"));
        click(root, renderer, "struct.field.field1.type.Container.Map");
        Widget file = byId(root, "content.file.structs/item.xaml");
        Widget field = byId(root, "struct.field.field1.type.Value");
        {
            var from = file.layoutBounds();
            var to = field.layoutBounds();
            var input = new dev.sixik.unigui.api.input.InputHandle(root, renderer.context());
            var left = dev.sixik.unigui.api.input.PointerButton.PRIMARY;
            float x = from.x() + 20.0f;
            float y = from.y() + 8.0f;
            input.pointerPressed(x, y, 0, left);
            for (int i = 1; i <= 8; i++) {
                input.pointerMoved(x + (to.x() + 20.0f - x) * i / 8.0f, y + (to.y() + 6.0f - y) * i / 8.0f, 0);
                renderer.settle(1);
            }
            renderer.write(OUT.resolve("type-drag.png"));
            input.pointerReleased(to.x() + 20.0f, to.y() + 6.0f, 0, left);
            renderer.settle(3);
        }
        renderer.write(OUT.resolve("type-map.png"));
        assertTrue(texts(byId(root, "struct.field.field1.type.Value")).contains("Item"), "the dropped struct is the value type");
    }

    /** Ассеты игры для снимков: настоящие картинки, нарисованные в тесте. */
    private static final class SampleAssets implements dev.sixik.unigui.xaml.edit.GameAssets {
        private static final java.util.List<String> TEXTURES = java.util.List.of("minecraft:textures/block/amethyst.png",
                "minecraft:textures/block/copper_grate_weathered_waxed.png", "minecraft:textures/block/stone.png",
                "minecraft:textures/block/water_still.png", "minecraft:textures/gui/button.png", "minecraft:textures/item/apple.png",
                "minecraft:textures/item/sword.png");

        @Override
        public java.util.List<String> ids(Kind kind) {
            return switch (kind) {
                case TEXTURE -> TEXTURES;
                case SHADER -> java.util.List.of("unigui:shaders/plasma.fsh");
                case ITEM -> java.util.List.of("minecraft:apple", "minecraft:diamond_sword");
                case ENTITY -> java.util.List.of("minecraft:cow", "minecraft:zombie");
                default -> java.util.List.of();
            };
        }

        @Override
        public Widget preview(Kind kind, String id, float size) {
            return kind == Kind.ITEM ? new ItemStandIn(size) : null;
        }

        @Override
        public dev.sixik.unigui.api.render.TextureHandle texture(String id) {
            if (!TEXTURES.contains(id)) return null;
            int height = id.contains("water") ? 64 : 16;
            var image = new java.awt.image.BufferedImage(16, height, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < height; y++) for (int x = 0; x < 16; x++) {
                image.setRGB(x, y, java.awt.Color.HSBtoRGB((id.hashCode() & 255) / 255.0f, 0.5f,
                        0.45f + ((x / 4 + y / 4) % 2) * 0.25f + (x == 0 || y == 0 ? 0.25f : 0.0f)));
            }
            return new dev.sixik.unigui.api.render.SimpleTextureHandle(id, 16, height, image,
                    dev.sixik.unigui.api.render.TextureOptions.defaults());
        }

        @Override
        public dev.sixik.unigui.api.render.TextureHandle load(String id, byte[] png,
                                                              dev.sixik.unigui.api.render.TextureOptions options) {
            try {
                var image = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
                return new dev.sixik.unigui.api.render.SimpleTextureHandle(id, image.getWidth(), image.getHeight(), image, options);
            } catch (IOException broken) {
                return null;
            }
        }
    }

    private static dev.sixik.unigui.xaml.UiNode node(dev.sixik.unigui.xaml.UiNode node, String id) {
        if (node.attributeText("id", "").equals(id)) return node;
        for (var child : node.children()) {
            var found = node(child, id);
            if (found != null) return found;
        }
        return null;
    }

    /** Вложенные папки в Content Browser и окно настроек пака. */
    @Test
    void foldersAndPackSettings() throws IOException {
        var project = UiEditorScreen.sampleProject();
        String menus = project.createFolder("screens/", "menus");
        project.createFolder(menus, "dialogs");
        project.createScreenIn(menus, "settings");
        project.createScreenIn(menus, "inventory");
        DocumentEditor editor = UiEditor.project(project, null, null);
        Widget root = editor.root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        click(root, renderer, "content.folder.screens/");
        click(root, renderer, "content.folder.screens/menus/");
        renderer.settle(3);
        renderer.write(OUT.resolve("content-folders.png"));
        click(root, renderer, "content.settings");
        renderer.settle(3);
        renderer.write(OUT.resolve("pack-settings.png"));
    }

    /** Content Browser сеткой и списком, ассеты игры и группа фона с каждым видом. */
    @Test
    void contentBrowserAndBackground() throws IOException {
        dev.sixik.unigui.xaml.edit.GameAssets.install(new SampleAssets());
        try {
            var project = UiEditorScreen.sampleProject();
            var png = new java.io.ByteArrayOutputStream();
            var image = new java.awt.image.BufferedImage(48, 24, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            var paint = image.createGraphics();
            paint.setPaint(new java.awt.GradientPaint(0, 0, java.awt.Color.ORANGE, 48, 24, java.awt.Color.MAGENTA));
            paint.fillRoundRect(0, 0, 48, 24, 8, 8);
            paint.dispose();
            javax.imageio.ImageIO.write(image, "png", png);
            project.addResource("textures/ui/banner.png", png.toByteArray());
            DocumentEditor editor = UiEditor.project(project, null, null);
            Widget root = editor.root();
            SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
            renderer.settle(3);
            click(root, renderer, "content.file.screens/window.xaml");
            click(root, renderer, "content.file.screens/window.xaml");
            click(root, renderer, "content.folder.");
            renderer.write(OUT.resolve("content-grid.png"));
            click(root, renderer, "content.folder.game:");
            click(root, renderer, "content.toggle.game:Textures/");
            click(root, renderer, "content.toggle.game:Textures/minecraft/");
            click(root, renderer, "content.folder.game:Textures/minecraft/block/");
            renderer.write(OUT.resolve("content-game.png"));
            var size = (dev.sixik.unigui.widgets.interaction.Slider) byId(root, "content.size");
            size.value(0.0f);
            renderer.settle(3);
            renderer.write(OUT.resolve("content-list.png"));
            size.value(0.35f);

            var session = project.session("screens/window.xaml");
            session.select(node(session.document().root(), "window"));
            renderer.settle(3);
            ((dev.sixik.unigui.widgets.interaction.TextField) byId(root, "inspector.search")).text("background");
            renderer.settle(3);
            var type = (dev.sixik.unigui.widgets.interaction.ComboBox) byId(root, "inspector.background.type");
            for (String name : new String[]{"color", "texture", "shader"}) {
                type = (dev.sixik.unigui.widgets.interaction.ComboBox) byId(root, "inspector.background.type");
                type.selectedIndex(java.util.List.of("default", "none", "color", "texture", "shader").indexOf(name));
                renderer.settle(3);
                if (name.equals("texture")) {
                    click(root, renderer, "inspector.resource.backgroundTexture");
                    renderer.write(OUT.resolve("asset-picker.png"));
                    var picked = byId(root, "asset.pick.ui/banner.png");
                    ((dev.sixik.unigui.widgets.interaction.Button) picked).click();
                    renderer.settle(3);
                }
                if (name.equals("shader")) {
                    click(root, renderer, "inspector.resource.backgroundShader");
                    click(root, renderer, "asset.pick.unigui:shaders/plasma.fsh");
                }
                renderer.write(OUT.resolve("background-" + name + ".png"));
            }
        } finally {
            dev.sixik.unigui.xaml.edit.GameAssets.install(null);
        }
    }

    /** Ведёт мышь от одного виджета к другому; снимок делается перед отпусканием. */
    private static void drag(Widget root, SnapshotRenderer renderer, Widget source, Widget target, String snapshot)
            throws IOException {
        assertTrue(source != null && target != null, "both ends of the drag are on the screen");
        var from = source.layoutBounds();
        var to = target.layoutBounds();
        var input = new dev.sixik.unigui.api.input.InputHandle(root, renderer.context());
        var left = dev.sixik.unigui.api.input.PointerButton.PRIMARY;
        float x = from.x() + 20.0f;
        float y = from.y() + 8.0f;
        input.pointerPressed(x, y, 0, left);
        for (int i = 1; i <= 8; i++) {
            input.pointerMoved(x + (to.x() + 20.0f - x) * i / 8.0f, y + (to.y() + 6.0f - y) * i / 8.0f, 0);
            renderer.settle(1);
        }
        if (snapshot != null) renderer.write(OUT.resolve(snapshot + ".png"));
        input.pointerReleased(to.x() + 20.0f, to.y() + 6.0f, 0, left);
        renderer.settle(3);
    }

    private static boolean tooltip(Widget widget, String text) {
        if (widget instanceof dev.sixik.unigui.widgets.feedback.Tooltip tooltip
                && tooltip.visibility() == dev.sixik.unigui.api.widget.Visibility.VISIBLE && text.equals(tooltip.text())) return true;
        for (Widget child : widget.children()) if (tooltip(child, text)) return true;
        return false;
    }

    /** Текстура из обозревателя мышью: на фон виджета, в переменные и на строку готовой переменной. */
    @Test
    void assetsAreDraggedIntoFields() throws IOException {
        dev.sixik.unigui.xaml.edit.GameAssets.install(new SampleAssets());
        try {
            var project = UiEditorScreen.sampleProject();
            DocumentEditor editor = UiEditor.project(project, null, null);
            Widget root = editor.root();
            SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
            renderer.settle(3);
            click(root, renderer, "content.file.screens/window.xaml");
            click(root, renderer, "content.file.screens/window.xaml");
            click(root, renderer, "content.folder.game:");
            click(root, renderer, "content.toggle.game:Textures/");
            click(root, renderer, "content.toggle.game:Textures/minecraft/");
            click(root, renderer, "content.folder.game:Textures/minecraft/block/");
            String stone = "minecraft:textures/block/stone.png";
            String copper = "minecraft:textures/block/copper_grate_weathered_waxed.png";

            var session = project.session("screens/window.xaml");
            session.select(node(session.document().root(), "window"));
            ((dev.sixik.unigui.widgets.interaction.TextField) byId(root, "inspector.search")).text("background");
            renderer.settle(3);
            drag(root, renderer, byId(root, "content.asset.TEXTURE." + stone), byId(root, "inspector.group.Background"), "asset-drag");
            assertTrue(stone.equals(node(session.document().root(), "window").attributeText("backgroundTexture", "")),
                    "the dropped texture is the background");

            var tile = byId(root, "content.asset.TEXTURE." + copper).layoutBounds();
            new dev.sixik.unigui.api.input.InputHandle(root, renderer.context())
                    .pointerMoved(tile.x() + 20.0f, tile.y() + 10.0f, 0);
            renderer.settle(4);
            renderer.write(OUT.resolve("content-tooltip.png"));
            assertTrue(tooltip(root, "copper_grate_weathered_waxed"), "the full name is in the tooltip");

            click(root, renderer, "toolbar.mode.Graph");
            renderer.settle(3);
            drag(root, renderer, byId(root, "content.asset.TEXTURE." + stone), byId(root, "group.VARIABLES"), "asset-variable-drag");
            renderer.write(OUT.resolve("asset-variable.png"));
            assertTrue(session.text().contains("<Var Name=\"Var1\" Type=\"texture\" Default=\"" + stone + "\""), session.text());
            ((dev.sixik.unigui.editor.style.FlatField) byId(root, "name.Var.Var1")).commit();
            renderer.settle(3);
            drag(root, renderer, byId(root, "content.asset.TEXTURE." + copper), byId(root, "entry.Var.Var1"), null);
            assertTrue(session.text().contains("Default=\"" + copper + "\""), "a drop on the variable changes its default");
        } finally {
            dev.sixik.unigui.xaml.edit.GameAssets.install(null);
        }
    }

    private static void press(Widget root, SnapshotRenderer renderer, String id) {
        var bounds = byId(root, id).layoutBounds();
        var input = new dev.sixik.unigui.api.input.InputHandle(root, renderer.context());
        var left = dev.sixik.unigui.api.input.PointerButton.PRIMARY;
        float x = bounds.x() + bounds.width() * 0.5f;
        float y = bounds.y() + bounds.height() * 0.5f;
        input.pointerMoved(x, y, 0);
        input.pointerPressed(x, y, 0, left);
        input.pointerReleased(x, y, 0, left);
        renderer.settle(3);
    }

    /** Предмет игры рисует сам себя внутри полей, как {@code MinecraftItemPreviewWidget}. */
    private static final class ItemStandIn extends dev.sixik.unigui.widgets.containers.Box {
        private final float size;

        private ItemStandIn(float size) {
            this.size = size;
        }

        @Override
        public void measure(dev.sixik.unigui.api.layout.LayoutContext context) {
            setDesiredSize(size + 12.0f, size + 12.0f);
        }
    }

    private static ItemStandIn standIn(Widget widget) {
        if (widget instanceof ItemStandIn found) return found;
        for (Widget child : widget.children()) {
            ItemStandIn found = standIn(child);
            if (found != null) return found;
        }
        return null;
    }

    /** Картинка предмета занимает свой размер сразу после движения ползунка, а не со следующей раскладки. */
    @Test
    void gameItemsKeepTheirSizeWhenTheScaleChanges() {
        dev.sixik.unigui.xaml.edit.GameAssets.install(new SampleAssets());
        try {
            Widget root = UiEditor.project(UiEditorScreen.sampleProject(), null, null).root();
            SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
            renderer.settle(3);
            press(root, renderer, "content.folder.game:Items/");
            press(root, renderer, "content.folder.game:Items/minecraft/");
            for (float value : new float[]{0.35f, 0.8f, 0.2f, 0.0f, 0.5f}) {
                ((dev.sixik.unigui.widgets.interaction.Slider) byId(root, "content.size")).value(value);
                renderer.settle(1);
                ItemStandIn item = standIn(root);
                org.junit.jupiter.api.Assertions.assertEquals(item.size + 12.0f, item.layoutBounds().width(), 0.01f,
                        "the size of the item at " + value);
            }
        } finally {
            dev.sixik.unigui.xaml.edit.GameAssets.install(null);
        }
    }

    /** Щелчок по образцу открывает палитру, а перетаскивание в ней меняет документ одним шагом отмены. */
    @Test
    void aColorIsPickedFromThePalette() throws IOException {
        var project = UiEditorScreen.sampleProject();
        Widget root = UiEditor.project(project, null, null).root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        click(root, renderer, "content.file.screens/window.xaml");
        click(root, renderer, "content.file.screens/window.xaml");
        var session = project.session("screens/window.xaml");
        var window = node(session.document().root(), "window");
        session.select(window);
        renderer.settle(3);
        ((dev.sixik.unigui.widgets.interaction.TextField) byId(root, "inspector.search")).text("background");
        renderer.settle(3);
        var type = (dev.sixik.unigui.widgets.interaction.ComboBox) byId(root, "inspector.background.type");
        type.selectedIndex(2);
        renderer.settle(3);
        var picker = (dev.sixik.unigui.widgets.interaction.ColorPicker) byId(root, "inspector.color.background.pick").parent();
        press(root, renderer, "inspector.color.background.pick");
        assertTrue(picker.popup().opened(), "the swatch opens the palette");
        renderer.write(OUT.resolve("color-picker.png"));

        String before = window.attributeText("background", "");
        var popup = picker.popup().layoutBounds();
        var input = new dev.sixik.unigui.api.input.InputHandle(root, renderer.context());
        var left = dev.sixik.unigui.api.input.PointerButton.PRIMARY;
        float x = popup.x() + 60.0f;
        float y = popup.y() + popup.height() * 0.5f;
        input.pointerPressed(x, y, 0, left);
        int steps = session.undoCount();
        for (int i = 1; i <= 5; i++) {
            input.pointerMoved(x + i * 15.0f, y - i * 8.0f, 0);
            renderer.settle(1);
        }
        input.pointerReleased(x + 75.0f, y - 40.0f, 0, left);
        renderer.settle(3);
        renderer.write(OUT.resolve("color-picked.png"));
        assertTrue(picker.popup().opened(), "the palette stays open while a color is chosen");
        String after = window.attributeText("background", "");
        assertTrue(!after.equals(before), "the document has the picked color");
        org.junit.jupiter.api.Assertions.assertEquals(after,
                ((dev.sixik.unigui.widgets.interaction.TextField) byId(root, "inspector.color.background")).text());
        org.junit.jupiter.api.Assertions.assertEquals(steps, session.undoCount(), "a drag is one undo step");
        input.keyPressed(dev.sixik.unigui.api.input.KeyCodes.ESCAPE, 0, 0);
        renderer.settle(1);
        assertTrue(!picker.popup().opened(), "Escape closes the palette");
    }

    /** Раскрытую папку игры сворачивают и стрелка, и щелчок по имени уже показанной папки. */
    @Test
    void gameFoldersAreClosedWithTheMouse() {
        dev.sixik.unigui.xaml.edit.GameAssets.install(new SampleAssets());
        try {
            Widget root = UiEditor.project(UiEditorScreen.sampleProject(), null, null).root();
            SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
            renderer.settle(3);
            String nested = "content.folder.game:Textures/minecraft/";
            press(root, renderer, "content.folder.game:Textures/");
            assertTrue(byId(root, nested) != null, "the opened folder shows its folders");
            press(root, renderer, "content.toggle.game:Textures/");
            assertTrue(byId(root, nested) == null, "the arrow closes the folder");
            press(root, renderer, "content.toggle.game:Textures/");
            assertTrue(byId(root, nested) != null, "the arrow opens it again");
            press(root, renderer, "content.folder.game:Textures/");
            assertTrue(byId(root, nested) == null, "a click on the shown folder closes it");
            press(root, renderer, "content.toggle.game:");
            assertTrue(byId(root, "content.folder.game:Textures/") == null, "the whole Game Assets is closed");
        } finally {
            dev.sixik.unigui.xaml.edit.GameAssets.install(null);
        }
    }

    private static void typeInto(Widget widget, String text) {
        if (widget instanceof dev.sixik.unigui.widgets.interaction.SearchField field) field.text(text);
        for (Widget child : widget.children()) typeInto(child, text);
    }

    private static dev.sixik.unigui.widgets.graph.NodeGraph graphIn(Widget widget) {
        if (widget instanceof dev.sixik.unigui.widgets.graph.NodeGraph graph) return graph;
        for (Widget child : widget.children()) {
            var found = graphIn(child);
            if (found != null) return found;
        }
        return null;
    }

    @Test
    void goToLineAndWordOccurrences() throws IOException {
        Widget root = UiEditorScreen.createScreen().root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        click(root, renderer, "toolbar.mode.XAML");
        renderer.settle(3);
        var editor = find(root, dev.sixik.unigui.widgets.interaction.XmlCodeEditor.class);
        StringBuilder text = new StringBuilder("<VBox id=\"root\" spacing=\"6\">\n");
        for (int i = 1; i <= 60; i++) {
            text.append("  <HBox id=\"row").append(i).append("\" spacing=\"6\">\n")
                    .append("    <Label text=\"Item ").append(i).append("\"/>\n")
                    .append(i % 7 == 0 ? "    <Button id=\"buy" + i + "\" text=\"Buy\"/>\n" : "")
                    .append("  </HBox>\n");
        }
        editor.text(text.append("</VBox>\n").toString());
        renderer.context().focusManager().requestFocus(editor);
        editor.cursorIndex(editor.text().indexOf("Button") + 2);
        renderer.settle(3);
        assertTrue(editor.occurrenceCount() >= 8, "Button: " + editor.occurrenceCount());
        renderer.write(OUT.resolve("code-occurrences.png"));

        var input = new dev.sixik.unigui.api.input.InputHandle(root, renderer.context());
        input.keyPressed(dev.sixik.unigui.api.input.KeyCodes.G, 0, dev.sixik.unigui.api.input.KeyModifiers.CONTROL);
        renderer.settle(2);
        for (char c : "150:5".toCharArray()) input.textInput(c, 0);
        renderer.settle(3);
        assertTrue(editor.goToLineOpened() && editor.goToLineFocused());
        renderer.write(OUT.resolve("code-goto.png"));
        input.keyPressed(dev.sixik.unigui.api.input.KeyCodes.ENTER, 0, 0);
        renderer.settle(3);
        assertTrue(!editor.goToLineOpened() && editor.focused(), "Enter returns to the text");
        assertEquals(editor.text().split("\n", -1)[149].substring(0, 4),
                editor.text().substring(editor.cursorIndex() - 4, editor.cursorIndex()));
    }

    @Test
    void foldBlocksInXaml() throws IOException {
        Widget root = UiEditorScreen.createScreen().root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        click(root, renderer, "toolbar.mode.XAML");
        renderer.settle(3);
        var editor = find(root, dev.sixik.unigui.widgets.interaction.XmlCodeEditor.class);
        assertTrue(editor.folds().size() >= 3, "XAML blocks: " + editor.folds());
        editor.fold(3).fold(10);
        float y = editor.layoutBounds().y() + editor.layoutBounds().height() * 0.5f;
        float x = editor.layoutBounds().x() + 8.0f;
        editor.handle(new dev.sixik.unigui.api.event.PointerMovedEvent(editor, x, y, x, y, 0));
        renderer.settle(3);
        assertTrue(editor.isLineHidden(4) && !editor.isLineHidden(6));
        renderer.write(OUT.resolve("code-folding.png"));
    }

    @Test
    void findAndReplaceInXaml() throws IOException {
        Widget root = UiEditorScreen.createScreen().root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        click(root, renderer, "toolbar.mode.XAML");
        renderer.settle(3);
        var editor = find(root, dev.sixik.unigui.widgets.interaction.XmlCodeEditor.class);
        renderer.context().focusManager().requestFocus(editor);
        editor.cursorIndex(0);
        var input = new dev.sixik.unigui.api.input.InputHandle(root, renderer.context());
        int control = dev.sixik.unigui.api.input.KeyModifiers.CONTROL;
        input.keyPressed(dev.sixik.unigui.api.input.KeyCodes.H, 0, control);
        renderer.settle(2);
        for (char c : "label".toCharArray()) input.textInput(c, 0);
        renderer.settle(3);
        int count = editor.matchCount();
        assertTrue(count > 1 && editor.searchFocused(), "typing goes to the bar: " + count);
        String before = editor.text();
        input.keyPressed(dev.sixik.unigui.api.input.KeyCodes.ENTER, 0, 0);
        assertEquals(before, editor.text());
        renderer.settle(3);
        renderer.write(OUT.resolve("code-search.png"));

        input.keyPressed(dev.sixik.unigui.api.input.KeyCodes.TAB, 0, 0);
        for (char c : "Text".toCharArray()) input.textInput(c, 0);
        renderer.settle(2);
        input.keyPressed(dev.sixik.unigui.api.input.KeyCodes.ENTER, 0, 0);
        renderer.settle(2);
        assertEquals(count - 1, editor.matchCount());
        click(root, renderer, "code.search.all");
        renderer.settle(3);
        assertEquals(0, editor.matchCount());
        renderer.write(OUT.resolve("code-search-replaced.png"));
        input.keyPressed(dev.sixik.unigui.api.input.KeyCodes.ESCAPE, 0, 0);
        renderer.settle(3);
        assertTrue(editor.focused() && !editor.searchOpened(), "Escape returns to the text");
    }

    @Test
    void findInProject() throws IOException {
        DocumentEditor editor = UiEditor.project(UiEditorScreen.sampleProject(), null, null);
        Widget root = editor.root();
        SnapshotRenderer renderer = new SnapshotRenderer(root, WIDTH, HEIGHT, SCALE);
        renderer.settle(4);
        editor.context().commands().run("edit.find", editor.context());
        renderer.settle(3);
        ((dev.sixik.unigui.widgets.interaction.TextField) byId(root, "find.search")).text("price");
        renderer.settle(3);
        renderer.write(OUT.resolve("find.png"));

        var input = new dev.sixik.unigui.api.input.InputHandle(root, renderer.context());
        for (int i = 0; i < 3; i++) input.keyPressed(dev.sixik.unigui.api.input.KeyCodes.DOWN, 0, 0);
        input.keyPressed(dev.sixik.unigui.api.input.KeyCodes.ENTER, 0, 0);
        renderer.settle(5);
        renderer.write(OUT.resolve("find-opened.png"));
    }

    @Test
    void projectWithoutDocuments() throws IOException {
        DocumentEditor editor = UiEditor.project(UiEditorScreen.sampleProject(), null, null);
        snap(editor.root(), "project-start");
    }

    /** Граф шейдера в своей вкладке: настройки слева, полотно, предпросмотр с кодом справа. */
    @Test
    void shaderGraph() throws IOException {
        var project = dev.sixik.unigui.xaml.project.Project.create(new dev.sixik.unigui.xaml.pack.PackManifest("fx", "1", "FX", ""));
        project.createScreen("main");
        project.createShaderGraphIn("shaders/", "glow", dev.sixik.unigui.xaml.shader.ShaderTargets.find("ui.background").orElseThrow());
        project.session("shaders/glow.shadergraph").replaceText("""
                <ShaderGraph x:Name="glow" Target="ui.background" Version="150" Fallback="#203040FF" xmlns:x="https://unigui.dev/xaml">
                  <ShaderGraph.Parameters>
                    <Parameter Name="Tint" Type="color" Default="#66CCFFFF"/>
                    <Parameter Name="Speed" Type="float" Default="1"/>
                  </ShaderGraph.Parameters>
                  <ShaderGraph.Graph>
                    <Node Id="time" Type="Input.Time" X="-560" Y="0"/>
                    <Node Id="speed" Type="Parameter.Speed" X="-560" Y="60"/>
                    <Node Id="scroll" Type="Math.Multiply" X="-400" Y="20"/>
                    <Node Id="tile" Type="UV.TilingOffset" tiling="4" X="-240" Y="20"/>
                    <Node Id="noise" Type="Procedural.Noise" Kind="gradient" scale="3" X="-60" Y="20"/>
                    <Node Id="tint" Type="Parameter.Tint" X="-60" Y="-80"/>
                    <Node Id="tinted" Type="Math.Multiply" X="140" Y="-40"/>
                    <Node Id="box" Type="SDF.RoundedRectangle" radius="6" X="-60" Y="160"/>
                    <Node Id="fill" Type="SDF.Fill" X="140" Y="160"/>
                    <Node Id="cut" Type="Texture.Sample" X="140" Y="260"/>
                    <Node Id="paint" Type="Color.SetAlpha" X="330" Y="40"/>
                    <Node Id="Output" Type="Output" X="500" Y="40"/>
                    <Wire From="time.value" To="scroll.a"/>
                    <Wire From="speed.value" To="scroll.b"/>
                    <Wire From="scroll.result" To="tile.offset"/>
                    <Wire From="tile.out" To="noise.uv"/>
                    <Wire From="tint.value" To="tinted.a"/>
                    <Wire From="noise.out" To="tinted.b"/>
                    <Wire From="tinted.result" To="paint.rgb"/>
                    <Wire From="box.distance" To="fill.distance"/>
                    <Wire From="fill.mask" To="paint.alpha"/>
                    <Wire From="paint.out" To="Output.Color"/>
                  </ShaderGraph.Graph>
                </ShaderGraph>
                """);
        DocumentEditor editor = UiEditor.project(project, null, null);
        snap(editor.root(), "shader-graph", "content.folder.shaders/", "content.file.shaders/glow.shadergraph",
                "content.file.shaders/glow.shadergraph");
    }

    private static dev.sixik.unigui.widgets.graph.NodeGraph graphWith(Widget widget, String item) {
        if (widget instanceof dev.sixik.unigui.widgets.graph.NodeGraph graph && graph.item(item) != null) return graph;
        for (Widget child : widget.children()) {
            var found = graphWith(child, item);
            if (found != null) return found;
        }
        return null;
    }

    /** Провод из vec2, отпущенный на пустом месте: палитра предлагает ноды, которые его примут. */
    @Test
    void shaderWirePalette() throws IOException {
        var project = dev.sixik.unigui.xaml.project.Project.create(new dev.sixik.unigui.xaml.pack.PackManifest("fx", "1", "FX", ""));
        project.createScreen("main");
        project.createShaderGraphIn("shaders/", "glow", dev.sixik.unigui.xaml.shader.ShaderTargets.find("ui.background").orElseThrow());
        project.session("shaders/glow.shadergraph").replaceText("""
                <ShaderGraph x:Name="glow" Target="ui.background" Version="150" xmlns:x="https://unigui.dev/xaml">
                  <ShaderGraph.Graph>
                    <Node Id="uv" Type="Input.UV" X="-300" Y="0"/>
                    <Node Id="Output" Type="Output" X="200" Y="0"/>
                  </ShaderGraph.Graph>
                </ShaderGraph>
                """);
        DocumentEditor editor = UiEditor.project(project, null, null);
        SnapshotRenderer renderer = new SnapshotRenderer(editor.root(), WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        for (String id : java.util.List.of("content.folder.shaders/", "content.file.shaders/glow.shadergraph",
                "content.file.shaders/glow.shadergraph")) {
            ((dev.sixik.unigui.widgets.interaction.Button) byId(editor.root(), id)).click();
            renderer.settle(2);
        }
        var graph = graphWith(editor.root(), "uv");
        org.junit.jupiter.api.Assertions.assertNotNull(graph);
        var bounds = graph.layoutBounds();
        assertTrue(graph.openNodePaletteFromPort(new dev.sixik.unigui.widgets.graph.NodeGraphPortRef("uv", "value"),
                bounds.x() + bounds.width() * 0.45f, bounds.y() + 60.0f));
        renderer.settle(3);
        Path file = OUT.resolve("shader-wire-palette.png");
        renderer.write(file);
        assertTrue(Files.size(file) > 0);
    }

    /** Пины с ассетом на нодах: поле картинки и шейдера по размеру пина. */
    @Test
    void assetPins() throws IOException {
        var project = dev.sixik.unigui.xaml.project.Project.create(new dev.sixik.unigui.xaml.pack.PackManifest("fx", "1", "FX", ""));
        project.createScreen("main");
        project.createShaderGraphIn("shaders/", "glow", dev.sixik.unigui.xaml.shader.ShaderTargets.find("ui.background").orElseThrow());
        project.createComponent("Card");
        project.session("components/card.xaml").replaceText("""
                <Component xmlns:x="https://unigui.dev/xaml" x:Name="Card">
                    <Component.Contract>
                        <Var Name="Look" Type="shader" Default="glow"/>
                        <Var Name="Empty" Type="shader"/>
                    </Component.Contract>
                    <Component.Graph>
                        <Node Id="start" Type="Event.Construct" X="0" Y="0"/>
                        <Node Id="set" Type="Var.Set" Name="Look" X="200" Y="0"/>
                        <Node Id="none" Type="Var.Set" Name="Empty" X="200" Y="120"/>
                        <Wire From="start.then" To="set.exec"/>
                    </Component.Graph>
                    <VBox/>
                </Component>
                """);
        DocumentEditor editor = UiEditor.project(project, null, null);
        SnapshotRenderer renderer = new SnapshotRenderer(editor.root(), WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        for (String id : new String[]{"content.folder.components/", "content.file.components/card.xaml", "content.file.components/card.xaml",
                "toolbar.mode.Graph"}) {
            ((dev.sixik.unigui.widgets.interaction.Button) byId(editor.root(), id)).click();
            renderer.settle(4);
        }
        var graph = graphWith(editor.root(), "set");
        org.junit.jupiter.api.Assertions.assertNotNull(graph);
        graph.viewport(40.0f, 60.0f, 1.5f);
        renderer.settle(3);
        renderer.write(OUT.resolve("asset-pins.png"));
    }

    /** Глубокое дерево папок шире панели: внизу появляется полоса прокрутки вбок, и её можно прокрутить. */
    @Test
    void contentTreeScrollsSideways() throws Exception {
        var project = dev.sixik.unigui.xaml.project.Project.create(new dev.sixik.unigui.xaml.pack.PackManifest("fx", "1", "FX", ""));
        project.createScreen("main");
        String folder = "components/";
        for (String name : new String[]{"shop", "categories", "weapons_and_tools", "legendary_items", "enchanted", "very_long_folder_name_here"}) {
            folder = project.createFolder(folder, name);
        }
        DocumentEditor editor = UiEditor.project(project, null, null);
        SnapshotRenderer renderer = new SnapshotRenderer(editor.root(), WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        Object browser = editor.panel(UiEditor.CONTENT).orElseThrow();
        var show = browser.getClass().getDeclaredMethod("show", String.class);
        show.setAccessible(true);
        show.invoke(browser, folder);
        renderer.settle(3);
        renderer.write(OUT.resolve("content-tree-scroll.png"));
        var tree = (dev.sixik.unigui.widgets.containers.ScrollView) byId(editor.root(), "content.tree");
        assertTrue(tree.maxScrollX() > 0.0f, "the tree is wider than its panel");
        tree.scrollTo(tree.maxScrollX(), 0.0f);
        renderer.settle(2);
        renderer.write(OUT.resolve("content-tree-scrolled.png"));
    }

    /** Цветные папки в дереве, ячейках и пути, и окно выбора цвета. */
    @Test
    void folderColors() throws Exception {
        var project = dev.sixik.unigui.xaml.project.Project.create(new dev.sixik.unigui.xaml.pack.PackManifest("fx", "1", "FX", ""));
        project.createScreen("main");
        String[] names = {"cards", "icons", "menus", "shop", "plain"};
        String[] colors = {"#E5534B", "#3FB950", "#4C7FE0", "#D9B43B", null};
        for (int i = 0; i < names.length; i++) {
            String folder = project.createFolder("components/", names[i]);
            if (colors[i] != null) project.folderColor(java.util.List.of(folder), colors[i]);
        }
        project.folderColor(java.util.List.of("components/"), "#A371F7");
        DocumentEditor editor = UiEditor.project(project, null, null);
        SnapshotRenderer renderer = new SnapshotRenderer(editor.root(), WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        Object browser = editor.panel(UiEditor.CONTENT).orElseThrow();
        var show = browser.getClass().getDeclaredMethod("show", String.class);
        show.setAccessible(true);
        show.invoke(browser, "components/");
        renderer.settle(3);
        renderer.write(OUT.resolve("folder-colors.png"));
        var color = browser.getClass().getDeclaredMethod("colorFolders", java.util.List.class);
        color.setAccessible(true);
        color.invoke(browser, java.util.List.of("components/cards/"));
        renderer.settle(3);
        renderer.write(OUT.resolve("folder-colors-window.png"));
    }

    /** Несколько выбранных ячеек Content Browser и меню папки с созданием и копированием. */
    @Test
    void contentSelection() throws Exception {
        var project = dev.sixik.unigui.xaml.project.Project.create(new dev.sixik.unigui.xaml.pack.PackManifest("fx", "1", "FX", ""));
        project.createScreen("main");
        project.createFolder("components/", "cards");
        for (String name : new String[]{"Card", "Badge", "Icon", "Price"}) project.createComponent(name);
        DocumentEditor editor = UiEditor.project(project, null, null);
        SnapshotRenderer renderer = new SnapshotRenderer(editor.root(), WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        Object browser = editor.panel(UiEditor.CONTENT).orElseThrow();
        Class<?> type = browser.getClass();
        var show = type.getDeclaredMethod("show", String.class);
        show.setAccessible(true);
        show.invoke(browser, "components/");
        renderer.settle(3);
        var pick = type.getDeclaredMethod("pick", String.class, boolean.class, boolean.class);
        pick.setAccessible(true);
        pick.invoke(browser, "components/badge.xaml", false, false);
        pick.invoke(browser, "components/icon.xaml", true, false);
        renderer.settle(2);
        var menu = type.getDeclaredMethod("folderMenu", String.class);
        menu.setAccessible(true);
        @SuppressWarnings("unchecked")
        java.util.List<dev.sixik.unigui.editor.ContextMenus.Entry> entries =
                (java.util.List<dev.sixik.unigui.editor.ContextMenus.Entry>) menu.invoke(browser, "components/cards/");
        Widget tile = byId(editor.root(), "content.open.components/cards/");
        dev.sixik.unigui.editor.ContextMenus.open(editor.context(), tile.layoutBounds().x() + 20.0f,
                tile.layoutBounds().y() + 30.0f, entries);
        renderer.settle(3);
        renderer.write(OUT.resolve("content-selection.png"));
    }

    /** Путь папки в Content Browser: глубокая папка в широком окне и в узком, где начало пути прячется за «…». */
    @Test
    void contentPath() throws IOException {
        for (float width : new float[]{WIDTH, 640.0f}) {
            var project = dev.sixik.unigui.xaml.project.Project.create(new dev.sixik.unigui.xaml.pack.PackManifest("fx", "1", "FX", ""));
            project.createScreen("main");
            String folder = project.createFolder("components/", "shop");
            folder = project.createFolder(folder, "cards");
            folder = project.createFolder(folder, "rare_items");
            project.createComponentIn(folder, "Card");
            DocumentEditor editor = UiEditor.project(project, null, null);
            SnapshotRenderer renderer = new SnapshotRenderer(editor.root(), width, HEIGHT, SCALE);
            renderer.settle(3);
            ((dev.sixik.unigui.widgets.interaction.Button) byId(editor.root(), "content.folder.components/")).click();
            renderer.settle(3);
            editor.panel(dev.sixik.unigui.editor.ui.UiEditor.CONTENT).ifPresent(panel -> { });
            for (String id : new String[]{"content.open.components/shop/", "content.open.components/shop/",
                    "content.open.components/shop/cards/", "content.open.components/shop/cards/",
                    "content.open.components/shop/cards/rare_items/", "content.open.components/shop/cards/rare_items/"}) {
                ((dev.sixik.unigui.widgets.interaction.Button) byId(editor.root(), id)).click();
                renderer.settle(3);
            }
            renderer.write(OUT.resolve(width == WIDTH ? "content-path.png" : "content-path-narrow.png"));
        }
    }

    /** Параметры шейдера в графе виджета: ноды Set Shader и палитра провода от виджета с графом шейдера. */
    @Test
    void shaderParameterNodes() throws IOException {
        var project = dev.sixik.unigui.xaml.project.Project.create(new dev.sixik.unigui.xaml.pack.PackManifest("fx", "1", "FX", ""));
        project.createScreen("main");
        project.createShaderGraphIn("shaders/", "glow", dev.sixik.unigui.xaml.shader.ShaderTargets.find("ui.background").orElseThrow());
        var shader = project.session("shaders/glow.shadergraph");
        for (var parameter : new dev.sixik.unigui.xaml.shader.ShaderParameter[]{
                new dev.sixik.unigui.xaml.shader.ShaderParameter("Speed", "float", "1", ""),
                new dev.sixik.unigui.xaml.shader.ShaderParameter("Tint", "color", "#FF8800", ""),
                new dev.sixik.unigui.xaml.shader.ShaderParameter("Offset", "vec2", "0, 0", "")}) {
            shader.apply(dev.sixik.unigui.xaml.shader.ShaderGraphEdits.addParameter(shader.document().root(), parameter));
        }
        project.createComponent("Card");
        project.session("components/card.xaml").replaceText("""
                <Component xmlns:x="https://unigui.dev/xaml" x:Name="Card">
                    <Component.Graph>
                        <Node Id="start" Type="Event.Construct" X="0" Y="0"/>
                        <Node Id="ref" Type="Widget.Reference" Target="glowing" X="0" Y="110"/>
                        <Node Id="speed" Type="Widget.SetShaderParameter" Parameter="Speed" ShaderType="float" value="2.5" X="220" Y="0"/>
                        <Node Id="tint" Type="Widget.SetShaderParameter" Parameter="Tint" ShaderType="color" value="#FF000080" X="460" Y="0"/>
                        <Wire From="start.then" To="speed.exec"/>
                        <Wire From="speed.then" To="tint.exec"/>
                        <Wire From="ref.value" To="speed.target"/>
                        <Wire From="ref.value" To="tint.target"/>
                    </Component.Graph>
                    <VBox><Box id="glowing" backgroundShader="glow"/></VBox>
                </Component>
                """);
        DocumentEditor editor = UiEditor.project(project, null, null);
        SnapshotRenderer renderer = new SnapshotRenderer(editor.root(), WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        for (String id : new String[]{"content.folder.components/", "content.file.components/card.xaml",
                "content.file.components/card.xaml", "toolbar.mode.Graph"}) {
            ((dev.sixik.unigui.widgets.interaction.Button) byId(editor.root(), id)).click();
            renderer.settle(4);
        }
        var graph = graphWith(editor.root(), "speed");
        org.junit.jupiter.api.Assertions.assertNotNull(graph);
        graph.viewport(30.0f, 40.0f, 1.0f);
        renderer.settle(3);
        renderer.write(OUT.resolve("shader-parameter-graph.png"));
        var bounds = graph.layoutBounds();
        assertTrue(graph.openNodePaletteFromPort(new dev.sixik.unigui.widgets.graph.NodeGraphPortRef("ref", "value"),
                bounds.x() + 260.0f, bounds.y() + 190.0f));
        renderer.settle(4);
        renderer.write(OUT.resolve("shader-parameter-nodes.png"));
    }

    /** Параметры шейдера из графа в группе фона виджета: у каждого поле своего типа. */
    @Test
    void shaderParameters() throws IOException {
        var project = dev.sixik.unigui.xaml.project.Project.create(new dev.sixik.unigui.xaml.pack.PackManifest("fx", "1", "FX", ""));
        project.createScreen("main");
        project.createShaderGraphIn("shaders/", "glow", dev.sixik.unigui.xaml.shader.ShaderTargets.find("ui.background").orElseThrow());
        var graph = project.session("shaders/glow.shadergraph");
        for (var parameter : java.util.List.of(
                new dev.sixik.unigui.xaml.shader.ShaderParameter("Tint", "color", "#66CCFFFF", ""),
                new dev.sixik.unigui.xaml.shader.ShaderParameter("Speed", "float", "1", ""),
                new dev.sixik.unigui.xaml.shader.ShaderParameter("Offset", "vec2", "0, 0", ""),
                new dev.sixik.unigui.xaml.shader.ShaderParameter("Noise", "texture", "", ""))) {
            graph.apply(dev.sixik.unigui.xaml.shader.ShaderGraphEdits.addParameter(graph.document().root(), parameter));
        }
        project.session("screens/main.xaml").replaceText("""
                <VBox padding="12">
                    <Box id="card" width="220" height="90" backgroundShader="glow" Shader.Tint="#FF8844FF" Shader.Speed="2.5" Shader.Offset="1"/>
                </VBox>
                """);
        DocumentEditor editor = UiEditor.project(project, null, null);
        SnapshotRenderer renderer = new SnapshotRenderer(editor.root(), WIDTH, HEIGHT, SCALE);
        renderer.settle(3);
        for (String id : java.util.List.of("content.folder.screens/", "content.file.screens/main.xaml", "content.file.screens/main.xaml")) {
            ((dev.sixik.unigui.widgets.interaction.Button) byId(editor.root(), id)).click();
            renderer.settle(2);
        }
        var session = project.session("screens/main.xaml");
        session.select(find(session.document().root(), "card"));
        renderer.settle(3);
        for (String group : java.util.List.of("Common", "Layout", "Appearance")) {
            ((dev.sixik.unigui.widgets.interaction.Button) byId(editor.root(), "inspector.group." + group)).click();
            renderer.settle(2);
        }
        renderer.settle(3);
        renderer.write(OUT.resolve("shader-parameters.png"));
    }

    private static void project(String name, String path, String... clicks) throws IOException {
        Widget root = UiEditorScreen.createProjectScreen(config).root();
        String[] all = new String[clicks.length + 3];
        all[0] = "content.folder." + path.substring(0, path.lastIndexOf('/') + 1);
        all[1] = "content.file." + path;
        all[2] = all[1];
        System.arraycopy(clicks, 0, all, 3, clicks.length);
        snap(root, name, all);
    }
}

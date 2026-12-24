package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.PointerReleasedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.input.MemoryClipboardService;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.*;
import dev.sixik.unigui.xaml.pack.AssetPack;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;

import static dev.sixik.unigui.api.style.StyleKeys.*;
import static dev.sixik.unigui.api.style.WidgetState.*;
import static org.junit.jupiter.api.Assertions.*;

class StylePackEditorTest {
    private static final String PATH = "styles/shop.xml";
    private static final String XML = """
            <StylePack id="shop" xmlns:x="https://unigui.dev/xaml">
              <StylePack.Resources><x:Color x:Key="Accent">#2468AC</x:Color></StylePack.Resources>
              <Style id="base" target="Slider">
                <Setter property="thumb.color" value="{StaticResource Accent}"/>
                <Part name="Thumb"><State name="HOVERED"><Setter property="color" value="#334455"/></State></Part>
              </Style>
              <!-- preserve this -->
              <Style id="card" target="Box"><Setter property="radius" value="6"/></Style>
            </StylePack>""";
    @TempDir Path work;
    private final Project project = Project.create(new PackManifest("demo", "1", "Demo", ""));
    private final DefaultUIContext context = new DefaultUIContext(new MemoryClipboardService());
    private DocumentEditor shell;
    private ViewportPanel viewport;
    private Widget panel;

    @BeforeEach
    void open() {
        project.createScreen("main");
        var session = project.session("screens/main.xaml");
        session.replaceText("<Slider class='sale' value='0.3'/>");
        shell = UiEditor.project(project, work, null);
        var content = (ContentBrowser) shell.panel(UiEditor.CONTENT).orElseThrow();
        EditorPanes.pane(shell, UiEditor.CONTENT);
        content.open("screens/main.xaml");
        shell.context().require(DocumentModes.class).show(DocumentModes.Mode.STYLES);
        session.select(session.document().root());
        viewport = (ViewportPanel) shell.panel(UiEditor.VIEWPORT).orElseThrow();
        panel = EditorPanes.pane(shell, UiEditor.STYLES).content();
        ((WidgetBase) panel).setUiContextInternal(context);
        ((WidgetBase) EditorPanes.pane(shell, UiEditor.VIEWPORT).content()).setUiContextInternal(context);
    }

    private static Widget find(Widget node, String id) {
        if (id.equals(node.id())) return node;
        if (node instanceof ChildContainer container) container.applyQueuedMutations();
        for (var child : node.children()) {
            var result = find(child, id);
            if (result != null) return result;
        }
        return null;
    }

    private Widget control(String id) {
        var found = find(panel, "pack." + id);
        assertNotNull(found, "pack." + id + " " + ((Label) find(panel, "pack.message")).text());
        return found;
    }

    private void click(String name) { ((Button) control(name)).click(); }
    private void text(String name, String value) { ((TextField) control(name)).text(value); }

    private void choose(String name, String value) {
        var combo = (ComboBox) control(name);
        assertTrue(combo.items().contains(value), name + " " + combo.items());
        combo.selectedIndex(combo.items().indexOf(value));
    }

    private StylePack theme() { return shell.context().require(StylePackPanel.class).selected(); }
    private String color(Widget slider) {
        return new MutableColor().set(((Slider) slider).renderedKnobColor()).toHexString(false);
    }

    private void load() {
        if (theme() != null) click("files");
        context.clipboard().setText(XML);
        click("import");
        assertNotNull(theme(), ((Label) control("message")).text());
    }

    @Test
    void namedTextStyleSurvivesStateChangesSelectionAndBinaryExport() throws Exception {
        String id = "Cuprum-Bold.ttf";
        try (var stream = getClass().getResourceAsStream("/unigui/fonts/" + id)) {
            project.addResource("fonts/" + id, stream.readAllBytes());
        }
        var session = project.session("screens/main.xaml");
        session.replaceText("<Button class='sale' text='Buy'/>");
        session.select(session.document().root());
        click("quick");
        click("text.new");
        text("text.name", "Price");
        choose("font", id);
        text("text.size", "16");
        text("text.color", "#FFC560");
        var sample = (Label) control("text.sample");
        assertEquals(16, sample.fontSize());
        assertSame(project.font(id), sample.fontFace());
        assertEquals("#FFC560", sample.color().toHexString(false));
        click("text.add");
        assertEquals("Price", ((ComboBox) control("rule")).selectedItem());
        assertEquals(id, ((ComboBox) control("font")).selectedItem());
        var inspector = EditorPanes.pane(shell, UiEditor.INSPECTOR).content();
        var picker = (ComboBox) find(inspector, "inspector.textStyle");
        picker.selectedIndex(picker.items().indexOf("Price"));
        assertEquals("sale type-Price", session.document().root().attributeText("class", ""));
        assertTrue(session.document().root().property("font").isEmpty());
        var normal = ((Button) viewport.previewRoot()).renderedRichText().textRuns().get(0);
        assertSame(project.font(id), normal.font());
        assertEquals(16, normal.pixelSize());
        choose("state", "Hover");
        choose("property", "Text size");
        text("value", "23");
        click("apply");
        assertEquals(23, ((Button) viewport.previewRoot()).renderedRichText().textRuns().get(0).pixelSize());
        click("undo");
        assertNull(theme().styles().get("Price").style().values().get(HOVERED));
        click("redo");
        click("variables");
        assertEquals(16, ((Button) viewport.previewRoot()).renderedRichText().textRuns().get(0).pixelSize());
        var pack = AssetPack.read(AssetPack.read(project.toArchive()).toBinary());
        var styles = pack.screenStyle("main").orElseThrow();
        try (var screen = pack.screen("main", dev.sixik.unigui.xaml.load.LoadOptions.DEFAULT, null)) {
            var button = (Button) screen.root();
            button.setUiContextInternal(new DefaultUIContext().theme(styles));
            button.previewStyleState(HOVERED);
            var run = button.renderedRichText().textRuns().get(0);
            assertEquals(23, run.pixelSize());
            assertEquals(id, run.font().id());
            assertNotSame(project.font(id), run.font());
        }
        picker = (ComboBox) find(inspector, "inspector.textStyle");
        picker.selectedIndex(0);
        assertEquals("sale", session.document().root().attributeText("class", ""));
        assertTrue(session.undo());
        assertEquals("sale type-Price", session.document().root().attributeText("class", ""));
        ((Button) find(inspector, "inspector.richText")).click();
        var preview = (dev.sixik.unigui.widgets.display.RichTextView) find(shell.shell().overlay(), "rich.preview");
        var inherited = preview.renderedRichText().textRuns().get(0);
        assertSame(project.font(id), inherited.font());
        assertEquals(16, inherited.pixelSize());
        ((Button) find(shell.shell().overlay(), "rich.cancel")).click();
    }

    @Test
    void applyToSelectionKeepsExplicitRunsAndReleasesStateWhenLeavingStyles() {
        var session = project.session("screens/main.xaml");
        session.replaceText("""
                <Label styleClass="sale">
                    <Label.RichText><Run text="Price "/><Run text="150" fontSize="9" color="#0099FF"/></Label.RichText>
                </Label>""");
        session.select(session.document().root());
        click("quick");
        click("text.new");
        text("text.name", "Cost");
        assertEquals("Inherit", ((ComboBox) control("font")).selectedItem());
        text("text.size", "18");
        click("text.add");
        click("rule.selection");
        assertEquals("sale type-Cost", session.document().root().attributeText("styleClass", ""));
        assertTrue(session.document().root().property("class").isEmpty());
        choose("state", "Disabled");
        choose("property", "Text size");
        text("value", "13");
        click("apply");
        var label = (Label) viewport.previewRoot();
        assertEquals(13, label.renderedRichText().textRuns().get(0).pixelSize());
        assertEquals(9, label.renderedRichText().textRuns().get(1).pixelSize());
        assertTrue(label.enabled());
        click("variables");
        assertEquals(18, ((Label) viewport.previewRoot()).renderedRichText().textRuns().get(0).pixelSize());
        click("rules");
        click("rule.duplicate");
        text("rule.name", "Alternate");
        click("rule.copy");
        var alternate = theme().styles().get("Alternate");
        assertEquals("type-alternate", alternate.selector().styleClass());
        assertEquals(13, alternate.style().get(TEXT_SIZE, DISABLED, null));
        click("variables");
        assertEquals(18, ((Label) viewport.previewRoot()).renderedRichText().textRuns().get(0).pixelSize());
    }

    @Test
    void missingStateFontIsReportedWithItsRule() {
        project.addResource(PATH, """
                <StylePack id="shop"><Style id="Card" target="Button">
                    <Part name="Label"><State name="PRESSED"><Setter property="font" value="missing.ttf"/></State></Part>
                </Style></StylePack>""".getBytes(StandardCharsets.UTF_8));
        assertTrue(project.check().stream().anyMatch(p -> p.path().equals(PATH) && p.message().contains("Card / PRESSED")
                && p.message().contains("missing.ttf")));
    }

    @Test
    void createScreenStyleFromCanvasAndReopenItWithoutOverwritingTheRule() {
        var session = project.session("screens/main.xaml");
        String xml = session.text();
        session.selectAll(java.util.List.of());
        assertEquals("Create screen styles", ((Button) control("quick")).text());
        session.select(session.document().root());
        assertEquals("Style Slider", ((Button) control("quick")).text());
        click("quick");
        assertEquals("Slider", ((ComboBox) control("rule")).selectedItem());
        assertEquals("Thumb", ((ComboBox) control("part")).selectedItem());
        assertEquals("color", ((ComboBox) control("property")).selectedItem());
        text("value", "#C56212");
        click("apply");
        assertEquals("#C56212", color(viewport.previewRoot()));
        String path = Project.screenStylePath("screens/main.xaml");
        String saved = project.text(path).orElseThrow();
        choose("source", "Document styles");
        assertEquals("Open screen styles", ((Button) control("quick")).text());
        click("quick");
        assertEquals(saved, project.text(path).orElseThrow());
        assertEquals(xml, session.text());
        assertTrue(control("undo").enabled());
        assertEquals("#C56212", color(viewport.previewRoot()));
    }

    @Test
    void ruleLinksSelectTheActualStateAndVariableAndLeavePreviewWhenSwitchingTabs() {
        load();
        assertEquals("Accent", ((ComboBox) control("link")).selectedItem());
        var swatch = (ColorPicker) control("pick").parent();
        assertEquals(0xFF2468AC, swatch.argb());
        click("override.HOVERED.thumb.color");
        assertEquals("Hover", ((ComboBox) control("state")).selectedItem());
        assertEquals("#334455", color(viewport.previewRoot()));
        assertTrue(((Label) control("preview")).text().contains("Slider"));
        click("variables");
        assertEquals("#2468AC", color(viewport.previewRoot()));
        assertNull(find(panel, "pack.apply"));
        click("rules");
        assertEquals("#334455", color(viewport.previewRoot()));
        click("override.NORMAL.thumb.color");
        choose("link", "Custom value");
        assertEquals("#2468AC", ((TextField) control("value")).text());
        assertFalse(control("undo").enabled());
    }

    @Test
    void canvasSelectionCanOpenAnotherRuleAndExplainLocalColors() {
        var session = project.session("screens/main.xaml");
        session.replaceText("<VBox><Slider knobColor='#22AA33'/><Box/><Button/></VBox>");
        var nodes = session.document().root().children();
        session.select(nodes.get(0));
        load();
        assertTrue(control("priority").visible());
        assertTrue(((Label) control("priority")).text().contains("knobColor"));
        session.select(nodes.get(1));
        assertFalse(control("priority").visible());
        assertEquals("Edit Box", ((Button) control("rule.selection")).text());
        click("rule.selection");
        assertEquals("card", ((ComboBox) control("rule")).selectedItem());
        session.select(nodes.get(2));
        click("rule.selection");
        assertEquals("Button", ((ComboBox) control("target")).selectedItem());
        click("rule.cancel");
        click("template");
        assertEquals("Button", ((ComboBox) template("target")).selectedItem());
    }

    @Test
    void creationAndEditingAreSeparateAndInvalidInputKeepsTheDraft() {
        load();
        click("rule.create");
        text("rule.name", "base");
        click("rule.add");
        assertTrue(((Label) control("message")).text().contains("already exists"));
        assertEquals("base", ((TextField) control("rule.name")).text());
        text("rule.name", "alternate");
        click("rule.add");
        assertEquals("alternate", ((ComboBox) control("rule")).selectedItem());
        click("rule.edit");
        text("class", "hot");
        click("retarget");
        assertEquals("hot", theme().styles().get("alternate").selector().styleClass());
        click("undo");
        assertEquals("", theme().styles().get("alternate").selector().styleClass());
        for (String action : java.util.List.of("apply", "reset", "undo", "redo", "template", "variables", "rules", "screen"))
            assertInstanceOf(dev.sixik.unigui.editor.style.ToolButton.class, control(action));
    }

    @Test
    void editingOnePartKeepsAliasesAndOtherRulesThroughClipboardArchiveAndDisk(@TempDir Path folder) throws IOException {
        load();
        String screen = project.text("screens/main.xaml").orElseThrow();
        choose("part", "Thumb");
        choose("state", "Hover");
        assertEquals("#334455", color(viewport.previewRoot()));
        text("value", "#FF8855");
        click("apply");
        assertEquals("#FF8855", color(viewport.previewRoot()));
        click("undo");
        assertEquals("#334455", color(viewport.previewRoot()));
        click("redo");
        assertEquals("#FF8855", color(viewport.previewRoot()));
        click("reset");
        assertEquals("#2468AC", color(viewport.previewRoot()));
        click("variables");
        text("variable.value", "#77CC55");
        click("variable.apply");
        assertEquals("#77CC55", color(viewport.previewRoot()));
        click("export");
        String saved = context.clipboard().getText();
        assertTrue(saved.contains("{StaticResource Accent}"));
        assertTrue(saved.contains("preserve this"));
        assertEquals(6f, StylePack.from(saved).styleFor("Box").get(RADIUS, NORMAL, null));
        assertEquals(saved, AssetPack.read(project.toArchive()).text(PATH).orElseThrow());
        project.save(folder);
        assertEquals(saved, new StylePackDocument(Project.open(folder), PATH).xml());
        assertEquals(screen, project.text("screens/main.xaml").orElseThrow());
    }

    @Test
    void copyClassOverrideResetAndPreviewAreIsolatedFromTheEditor() {
        load();
        click("rule.duplicate");
        text("rule.name", "sale");
        text("class", "sale");
        click("rule.copy");
        choose("part", "Thumb");
        text("value", "#998877");
        click("apply");
        assertEquals("#998877", color(viewport.previewRoot()));
        assertEquals("#2468AC", new MutableColor().set(theme().styleFor("Slider").get(THUMB_COLOR, NORMAL, null)).toHexString(false));
        assertSame(context.theme(), panel.uiContext().theme());
        viewport.screen("1280x720");
        viewport.guiScale(2);
        var ui = (ComboBox) find(EditorPanes.pane(shell, UiEditor.VIEWPORT).content(), "viewport.uiScale");
        assertTrue(ui.items().contains("UI 1.5x"));
        ui.selectedIndex(ui.items().indexOf("UI 1.5x"));
        assertEquals("UI 1.5x", ui.selectedItem());
        viewport.playing(true);
        assertEquals("#998877", color(viewport.playRoot()));
        assertSame(context.focusManager(), viewport.playRoot().uiContext().focusManager());
        viewport.playing(false);
        click("reset");
        assertEquals("#2468AC", color(viewport.previewRoot()));
        choose("source", "Document styles");
        assertSame(context.theme(), viewport.previewRoot().uiContext().theme());
    }

    @Test
    void rejectedInputKeepsTheValidPackAndTheUndoStack() {
        load();
        var original = theme();
        choose("part", "Thumb");
        text("value", "{StaticResource Missing}");
        click("apply");
        assertSame(original, theme());
        assertTrue(((Label) control("message")).text().contains("Missing"));
        assertEquals(XML, project.text(PATH).orElseThrow());
        assertFalse(control("undo").enabled());
        click("files");
        context.clipboard().setText("<broken");
        click("import");
        assertSame(original, theme());
        assertEquals("#2468AC", color(viewport.previewRoot()));
        text("value", "#AABBCC");
        click("apply");
        assertTrue(control("undo").enabled());
        project.session("screens/main.xaml").replaceText("<Slider value='0.6'/>");
        click("undo");
        assertEquals(0.6f, ((Slider) viewport.previewRoot()).value());
        assertEquals(XML, project.text(PATH).orElseThrow());
    }

    @Test
    void newPackHasTypedFieldsForSurfaceLayersShadersAndEffects() {
        text("name", "surface");
        click("new");
        choose("target", "Box");
        text("rule.name", "card");
        click("rule.add");
        choose("property", "background.texture");
        assertInstanceOf(AssetField.class, control("asset"));
        text("value", "test:paper 32 64");
        click("apply");
        choose("property", "background.texture.source");
        text("field.U", "0.25");
        text("field.Width", "0.5");
        click("apply");
        choose("property", "background.texture.slice-borders");
        text("field.Top", "4");
        click("apply");
        choose("property", "background.overlays");
        click("item.add");
        text("field.Texture", "test:badge");
        text("field.SliceR", "2");
        click("apply");
        choose("property", "background.shader.inputs");
        click("item.add");
        text("field.Name", "Speed");
        text("field.Value", "3.5");
        click("apply");
        choose("category", "Effects");
        choose("property", "background.gradient");
        choose("field.Axis", "vertical");
        click("apply");
        choose("property", "surface.glow");
        text("field.Period", "2");
        click("apply");
        var style = StylePack.from(project.text("styles/surface.xml").orElseThrow()).styleFor("Box");
        assertEquals(32, style.get(BACKGROUND_TEXTURE, NORMAL, null).width());
        assertEquals(0.25f, style.get(BACKGROUND_TEXTURE_SOURCE, NORMAL, null).x());
        assertEquals(4f, style.get(SLICE_BORDERS, NORMAL, null).top());
        assertEquals(2f, style.get(OVERLAY_TEXTURES, NORMAL, null).layers().get(0).sliceBorders().right());
        assertEquals(3.5f, style.get(SHADER_INPUTS, NORMAL, null).parameter("Speed"));
        assertTrue(style.get(BACKGROUND_GRADIENT, NORMAL, null).vertical());
        assertEquals(2f, style.get(GLOW, NORMAL, null).period());
    }

    @Test
    void shortcutsTargetOnlyTheOpenPackAndPollingProtectsEdits() throws IOException {
        load();
        project.save(work);
        var commands = shell.context().commands();
        var session = project.session("screens/main.xaml");
        session.replaceText("<Slider value='0.7'/>");
        choose("part", "Thumb");
        text("value", "#336699");
        click("apply");
        assertTrue(commands.run("edit.undo", shell.context()));
        assertEquals(XML, project.text(PATH).orElseThrow());
        assertTrue(commands.run("edit.redo", shell.context()));
        assertEquals("#336699", color(viewport.previewRoot()));
        assertTrue(commands.run("file.save", shell.context()));
        assertTrue(Files.readString(work.resolve(PATH)).contains("#336699"));
        assertTrue(session.dirty());
        assertFalse(project.unsaved(PATH));
        text("value", "#113344");
        click("apply");
        Files.writeString(work.resolve(PATH), XML);
        assertTrue(project.refreshFrom(work).conflicts().contains(PATH));
        assertEquals("#113344", color(viewport.previewRoot()));
        assertTrue(commands.run("edit.undo", shell.context()));
        project.refreshFrom(work);
        assertEquals("#2468AC", color(viewport.previewRoot()));
        assertFalse(control("undo").enabled());
        assertEquals(0.7f, ((Slider) viewport.previewRoot()).value());
    }

    @Test
    void sharedVariableCanBeCreatedUsedAndReopenedInAnotherPackSelection() {
        text("name", "palette");
        click("new");
        click("variables");
        click("variable.new");
        text("variable.name", "Signal");
        text("variable.initial", "#55AAEE");
        click("variable.add");
        assertEquals("#55AAEE", theme().resources().find("Signal").orElseThrow());
        click("rules");
        choose("target", "Slider");
        text("rule.name", "one");
        click("rule.add");
        choose("part", "Thumb");
        choose("link", "Signal");
        click("apply");
        assertEquals("#55AAEE", color(viewport.previewRoot()));
        load();
        choose("source", "styles/palette.xml");
        assertEquals("#55AAEE", color(viewport.previewRoot()));
        assertTrue(control("undo").enabled());
        click("variables");
        text("variable.value", "#FAB123");
        click("variable.apply");
        assertEquals("#FAB123", color(viewport.previewRoot()));
    }

    @Test
    void contentBrowserOpensStyleFilesAndKeepsTheValidPreviewOnInvalidXml() {
        project.addResource(PATH, XML.getBytes(StandardCharsets.UTF_8));
        project.addResource("styles/bad.xml", "<broken".getBytes(StandardCharsets.UTF_8));
        var browser = shell.context().require(ContentBrowser.class);
        shell.context().require(DocumentModes.class).show(DocumentModes.Mode.DESIGNER);
        browser.open(PATH);
        assertEquals(DocumentModes.Mode.STYLES, shell.context().require(DocumentModes.class).current());
        assertEquals("#2468AC", color(viewport.previewRoot()));
        browser.open("styles/bad.xml");
        assertEquals(PATH, ((ComboBox) control("source")).selectedItem());
        assertEquals("#2468AC", color(viewport.previewRoot()));
        assertFalse(((Label) control("message")).text().isBlank());
        assertTrue(project.check().stream().anyMatch(problem -> problem.path().equals("styles/bad.xml")));
    }

    private Widget template(String name) {
        var widget = find(panel, "template." + name);
        assertNotNull(widget, () -> "No template control " + name + " · " + ((Label) control("message")).text());
        return widget;
    }

    private void press(String name) {
        ((Button) template(name)).click();
    }

    private void pick(String name, String value) {
        var combo = (ComboBox) template(name);
        assertTrue(combo.items().contains(value), () -> value + " missing from " + combo.items());
        combo.selectedIndex(combo.items().indexOf(value));
    }

    @Test
    void buttonPresetsAndBindingsKeepTheSliderTemplateAcrossFormatsAndUndo() {
        load();
        click("template");
        press("compact");
        pick("target", "Button");
        press("filled");
        var canvas = EditorPanes.pane(shell, UiEditor.VIEWPORT).content();
        for (String format : java.util.List.of("XAML", "BAML")) {
            pick("format", format);
            var button = (Button) find(canvas, "template.primary");
            assertNull(button.templateProblem());
            assertEquals("Add to cart", ((Label) button.children().get(0).children().get(1)).text());
            assertNotNull(theme().buttonTemplate());
            assertNotNull(theme().sliderTemplate());
        }
        pick("binding", "borderColor");
        press("apply");
        assertTrue(project.text(PATH).orElseThrow().contains("{TemplateBinding borderColor}"));
        press("outline");
        assertTrue(project.text(PATH).orElseThrow().contains("borderWidth"));
        press("reset");
        assertNull(theme().buttonTemplate());
        assertNotNull(theme().sliderTemplate());
        click("undo");
        assertNotNull(theme().buttonTemplate());
        pick("target", "Slider");
        assertEquals(10, thumb(example("low")).layoutBounds().width());
    }

    private Slider example(String name) {
        var canvas = EditorPanes.pane(shell, UiEditor.VIEWPORT).content();
        var slider = (Slider) find(canvas, "template." + name);
        assertNotNull(slider);
        slider.arrange(new dev.sixik.unigui.api.math.MutableRect(0, 0, 200, 36));
        assertNull(slider.templateProblem());
        return slider;
    }

    private static Widget thumb(Slider slider) {
        return slider.children().get(0).children().get(2);
    }

    @Test
    void presetsAndBindingsWorkOnTwoIndependentSamplesInBothFormats() throws IOException {
        load();
        String screen = project.text("screens/main.xaml").orElseThrow();
        click("template");
        press("numbered");
        for (String format : java.util.List.of("XAML", "BAML")) {
            pick("format", format);
            var low = example("low");
            var high = example("high");
            assertNotSame(thumb(low), thumb(high));
            var first = (Label) thumb(low).children().get(0);
            var second = (Label) thumb(high).children().get(0);
            assertEquals("25", first.text());
            assertEquals("75", second.text());
            var events = new java.util.concurrent.atomic.AtomicInteger();
            low.onValueChanged(event -> events.incrementAndGet());
            low.handle(new PointerPressedEvent(low, 90, 18, 90, 18, 1, PointerButton.PRIMARY));
            low.handle(new PointerReleasedEvent(low, 90, 18, 90, 18, 1, PointerButton.PRIMARY));
            assertEquals("45", first.text());
            low.handle(new KeyPressedEvent(low, KeyCodes.RIGHT, 0, 0));
            assertEquals("50", first.text());
            assertEquals(2, events.get());
            assertEquals("75", second.text());
        }
        press("node.4");
        pick("property", "text");
        pick("binding", "max");
        press("apply");
        assertEquals("100", ((Label) thumb(example("low")).children().get(0)).text());
        click("undo");
        assertEquals("25", ((Label) thumb(example("low")).children().get(0)).text());
        click("redo");
        assertTrue(project.text(PATH).orElseThrow().contains("{TemplateBinding max}"));
        press("compact");
        assertEquals(10, thumb(example("high")).layoutBounds().width());
        assertTrue(thumb(example("high")).children().isEmpty());
        press("reset");
        assertNull(theme().sliderTemplate());
        assertTrue(example("low").children().isEmpty());
        click("undo");
        click("rules");
        click("screen");
        String path = "styles/screens/main.xml";
        var archive = AssetPack.read(project.toArchive());
        var linked = archive.screenStyle("demo:main").orElseThrow();
        assertEquals("10", linked.sliderTemplate().declaration().children().get(0).children().get(2).attributeText("width", ""));
        assertTrue(archive.text(path).orElseThrow().contains("{StaticResource Accent}"));
        assertTrue(archive.text(path).orElseThrow().contains("HOVERED"));
        assertEquals(screen, project.text("screens/main.xaml").orElseThrow());
        project.save(work);
        var reopened = Project.open(work);
        assertEquals(archive.text(path), reopened.text(path));
        var next = UiEditor.project(reopened, work, null);
        UiEditor.openFirst(next);
        next.context().require(DocumentModes.class).show(DocumentModes.Mode.STYLES);
        var loaded = next.context().require(StylePackPanel.class).selected();
        assertNotNull(loaded);
        assertNotNull(loaded.sliderTemplate());
        assertEquals("#2468AC", loaded.resources().find("Accent").orElseThrow());
        assertNotNull(loaded.styleFor("Slider").get(THUMB_COLOR, HOVERED, null));
    }

    @Test
    void invalidDraftFocusesTheBadPropertyAndKeepsTheLastValidSample() {
        load();
        click("template");
        press("numbered");
        String saved = project.text(PATH).orElseThrow();
        press("node.3");
        pick("property", "width");
        ((TextField) template("value")).text("{TemplateBinding value}");
        press("apply");
        assertTrue(((Label) template("problem")).text().contains("TemplateBinding"));
        assertEquals("width", ((ComboBox) template("property")).selectedItem());
        assertEquals(saved, project.text(PATH).orElseThrow());
        assertEquals(42, thumb(example("low")).layoutBounds().width());
        ((TextField) template("value")).text("52");
        press("apply");
        assertEquals(52, thumb(example("low")).layoutBounds().width());
        assertNull(find(panel, "template.problem"));
        press("remove");
        assertTrue(((Label) template("problem")).text().contains("Thumb"));
        assertEquals(52, thumb(example("high")).layoutBounds().width());
        press("discard");
        assertNotNull(template("node.3"));
    }

    @Test
    void treeSupportsReassigningPartsReplacingBranchesAndEditingNamedSlots() {
        load();
        click("template");
        press("compact");
        press("node.1");
        press("down");
        assertEquals("Track", theme().sliderTemplate().declaration().children().get(0).children().get(1).attributeText("Part", ""));
        press("up");
        pick("part", "Fill");
        var root = theme().sliderTemplate().declaration().children().get(0);
        assertEquals("Fill", root.children().get(0).attributeText("Part", ""));
        assertEquals("Track", root.children().get(1).attributeText("Part", ""));
        press("node.3");
        pick("type", "ScrollView");
        press("replace");
        pick("slot", "Content");
        pick("type", "Label");
        press("add");
        assertTrue(project.text(PATH).orElseThrow().contains("ScrollView.Content"));
        pick("property", "text");
        pick("binding", "value");
        press("apply");
        assertTrue(project.text(PATH).orElseThrow().contains("{TemplateBinding value}"));
        press("remove");
        assertFalse(project.text(PATH).orElseThrow().contains("ScrollView.Content"));
        assertNotNull(thumb(example("low")));
    }

    @Test
    void externalReplacementCannotBeOverwrittenByAStaleEdit() {
        load();
        var stale = new StylePackDocument(project, PATH);
        project.editStylePack(PATH, XML.replace("#2468AC", "#DEADBE").getBytes(StandardCharsets.UTF_8));
        assertThrows(IllegalStateException.class, () -> stale.set("base", null, NORMAL, THUMB_COLOR, "#FFFFFF"));
        assertEquals("#DEADBE", color(viewport.previewRoot()));
    }
}

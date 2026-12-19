package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.UiDocument;
import dev.sixik.unigui.xaml.component.Contract;
import dev.sixik.unigui.xaml.component.ContractEdits;
import dev.sixik.unigui.xaml.component.FunctionEdits;
import dev.sixik.unigui.xaml.component.Renames;
import dev.sixik.unigui.xaml.component.UiContract;
import dev.sixik.unigui.xaml.component.WidgetRoot;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.load.XamlLoader;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.pack.UiMods;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Экран мода в редакторе: члены из Java видны с замком, не удаляются, а значения и замены функций правятся. */
final class ModContractEditorTest {
    private static final String PATH = "screens/shop.xaml";

    private AutoCloseable registration;
    private Project project;
    private DocumentEditor shell;

    @BeforeEach
    void setUp() {
        registration = UiMods.register(UiContract.screen("modedit:shop")
                .struct("ModEditProduct", s -> s.field("title", "string").field("price", "int"))
                .param("Products", "list:struct:ModEditProduct", "Goods for sale")
                .param("Balance", "int", "100", "Coins of the player")
                .event("BalanceChanged", Contract.Direction.IN)
                .function("Buy", f -> f.input("title", "string"))
                .function("PriceText", f -> f.input("price", "int").output("text", "string").pure().overridable())
                .sample("Balance", 42)
                .sample("Products", List.of(Map.of("title", "Sword", "price", 60)))
                .build());
        project = Project.create(new PackManifest("modedit", "1", "Shop", ""));
        project.createScreen("shop");
        shell = UiEditor.project(project, null, null);
        ContentBrowser files = (ContentBrowser) shell.panel(UiEditor.CONTENT).orElseThrow();
        EditorPanes.pane(shell, UiEditor.CONTENT).content();
        files.open(PATH);
    }

    @AfterEach
    void tearDown() throws Exception {
        registration.close();
    }

    private EditorSession session() {
        return project.session(PATH);
    }

    private Widget content(String panel) {
        Widget widget = EditorPanes.pane(shell, panel).content();
        applyAll(widget);
        return widget;
    }

    private static void applyAll(Widget widget) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        for (Widget child : widget.children()) applyAll(child);
    }

    private static Widget find(Widget widget, String id) {
        if (id.equals(widget.id())) return widget;
        for (Widget child : widget.children()) {
            Widget found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }

    private ContractPanel panel() {
        content(UiEditor.CONTRACT);
        return (ContractPanel) shell.panel(UiEditor.CONTRACT).orElseThrow();
    }

    private ContextMenus.Entry menu(String kind, String name, String title) {
        return panel().menuOf(new ComponentView.Entry(kind, name)).stream().filter(entry -> title.equals(entry.title()))
                .findFirst().orElseThrow(() -> new AssertionError("no menu item " + title));
    }

    @Test
    void canvasResizesTheModScreenWithoutChangingItsContractOrMarkup() {
        var session = session();
        assertTrue(session.replaceText("""
                <Component xmlns:x="https://unigui.dev/xaml" x:Name="Shop">
                  <Screen uiScale="1">
                    <StackPanel>
                      <Box id="shop" width="408" height="148">
                        <Label id="balance" text="{Param Balance}"/>
                      </Box>
                    </StackPanel>
                  </Screen>
                </Component>
                """));
        String original = session.text();
        int edits = session.undoCount();
        var contract = session.provided();
        assertNotNull(contract);
        var canvas = content(UiEditor.VIEWPORT);
        var modes = (dev.sixik.unigui.widgets.interaction.ComboBox) find(canvas, "viewport.uiScale");
        var info = (dev.sixik.unigui.widgets.display.Label) find(canvas, "viewport.info");
        for (String scale : List.of("UI File", "UI 1.5x", "UI File")) {
            modes.selectedIndex(modes.items().indexOf(scale));
            applyAll(canvas);
            canvas.measure(new dev.sixik.unigui.api.layout.LayoutContext(680, 420));
            canvas.arrange(new dev.sixik.unigui.api.math.MutableRect(0, 0, 680, 420));
            assertEquals(scale.equals("UI 1.5x"), info.text().contains("#shop does not fit"), info.text());
            assertNotNull(find(canvas, "balance"));
            assertSame(contract, session.provided());
            assertEquals(original, session.text());
            assertEquals(edits, session.undoCount());
        }
    }

    @Test
    void theModMembersAreListedWithALockEvenIfTheFileDoesNotDeclareThem() {
        assertNotNull(session().provided());
        Widget contract = content(UiEditor.CONTRACT);
        ContractRow products = (ContractRow) find(contract, "entry.Param.Products");
        assertNotNull(products, "a member of the mod is shown");
        assertEquals("modedit", products.provider());
        assertEquals("modedit", ((ContractRow) find(contract, "entry.Event.BalanceChanged")).provider());
        assertNotNull(find(contract, "entry.Native.Buy"), "functions of the mod have their own group");
        assertNotNull(find(contract, "group.MODEDIT FUNCTIONS"));
        assertFalse(menu("Param", "Products", "Rename").enabled());
        assertFalse(menu("Param", "Products", "Delete").enabled());
        assertFalse(menu("Native", "Buy", "Override").enabled(), "Buy is not overridable");
        assertTrue(menu("Native", "PriceText", "Override").enabled());
        assertTrue(WidgetRoot.contract(session().document().root()).nativeFunction("Buy").isPresent());
    }

    @Test
    void theCoreRefusesToRenameOrRemoveAMember() {
        session().apply(dev.sixik.unigui.xaml.component.WidgetRoot.wrap(session().document().root(), "Shop"));
        assertTrue(session().apply(ContractEdits.addParam(session().document().root(), "Balance", "int", "5")));
        assertFalse(Renames.param(session(), "Balance", "Coins"));
        assertTrue(session().diagnostics(EditorSession.Channel.EDIT).get(0).message().contains("provided by modedit"));
        assertFalse(session().apply(ContractEdits.remove(session().document().root(), "Param", "Balance")));
        assertFalse(session().apply(ContractEdits.setType(session().document().root(), "Param", "Balance", "string")),
                "the type comes from Java");
    }

    @Test
    void aDefaultOfAnUndeclaredMemberDeclaresItInOneStep() {
        content(UiEditor.CONTRACT);
        ((Button) find(content(UiEditor.CONTRACT), "entry.Param.Balance")).click();
        Widget inspector = content(UiEditor.INSPECTOR);
        assertEquals("int", ((Label) find(inspector, "param.Balance.Type")).text(), "the type is shown, not chosen");
        assertEquals("modedit", ((Label) find(inspector, "entry.provider")).text());
        TextField value = (TextField) find(inspector, "param.Balance.Default");
        value.text("7");
        String text = session().text();
        assertTrue(text.contains("<Param Name=\"Balance\" Type=\"int\" Default=\"7\""), text);
        assertTrue(WidgetRoot.isComponent(session().document().root()));
        session().undo();
        assertFalse(WidgetRoot.isComponent(session().document().root()), "one undo step: " + session().text());
    }

    @Test
    void overridingAFunctionKeepsTheJavaBehaviourThroughParent() {
        ContractPanel panel = panel();
        menu("Native", "PriceText", "Override").action().run();
        assertTrue(FunctionEdits.find(session().document().root(), "PriceText").isPresent());
        assertTrue(session().text().contains("Type=\"Native.Parent\""), session().text());
        Contract contract = WidgetRoot.contract(session().document().root());
        assertTrue(contract.function("PriceText").isPresent());
        assertFalse(Renames.function(session(), "PriceText", "Other"), "the override keeps the name of the mod");
        assertEquals("Remove Override", panel.menuOf(new ComponentView.Entry("Native", "PriceText")).stream()
                .filter(ContextMenus.Entry::enabled).map(ContextMenus.Entry::title)
                .filter(title -> title.startsWith("Remove")).findFirst().orElse(""));
    }

    @Test
    void thePreviewShowsTheSamplesOfTheMod() {
        session().replaceText("""
                <VBox id="root"><Label id="balance" text="{Param Balance}"/></VBox>""");
        UiDocument document = UiDocument.of(session().document().root().copy());
        try (var loaded = new XamlLoader(project.schema(), dev.sixik.unigui.xaml.load.LoadOptions.DEFAULT).loadScreen(document)) {
            assertEquals("42", ((Label) find(loaded.root(), "balance")).text());
        }
    }

    @Test
    void aModScreenThatUsesTheModMembersHasNoProblems() {
        session().replaceText("""
                <VBox id="root"><Label id="balance" text="{Param Balance}"/></VBox>""");
        project.sync();
        assertEquals(List.of(), project.check());
        assertEquals(List.of(), session().allDiagnostics(), "the status bar has nothing to show");
    }
}

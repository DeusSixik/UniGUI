package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.XamlEditorDocument;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.DocumentSource;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Find in Project: находка открывает свой документ в нужном режиме. */
final class FindPanelTest {
    private static final String CARD = """
            <Component Name="Card">
              <Component.Contract><Var Name="Price" Type="int"/></Component.Contract>
              <Component.Graph><Node Id="n1" Type="Var.Set" Name="Price"/></Component.Graph>
              <Component.Functions>
                <Function Name="Total"><Comment Id="c1" Text="price of all" X="0" Y="0" Width="90" Height="40"/></Function>
              </Component.Functions>
              <Component.Animations><Animation Name="PriceJump" Duration="1"/></Component.Animations>
              <VBox><!-- price row --><Label id="price"/></VBox>
            </Component>""";

    private Project project;
    private DocumentEditor shell;
    private ContentBrowser browser;

    @BeforeEach
    void setUp() {
        project = Project.create(new PackManifest("shop", "1.0", "Shop", ""));
        project.createScreen("main");
        project.createComponent("Card");
        project.addResource("textures/price.png", new byte[]{1});
        project.session("screens/main.xaml").replaceText("<VBox><Button id=\"buy\" text=\"Price\"/></VBox>");
        project.session("components/card.xaml").replaceText(CARD);
        shell = UiEditor.project(project, null, null);
        browser = (ContentBrowser) shell.panel(UiEditor.CONTENT).orElseThrow();
    }

    private FindPanel panel() {
        return (FindPanel) shell.panel(UiEditor.FIND).orElseThrow();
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

    private Widget results() {
        Widget list = find(EditorPanes.pane(shell, UiEditor.FIND).content(), "find.results");
        list.measure(new dev.sixik.unigui.api.layout.LayoutContext(600.0f, 600.0f));
        list.arrange(new dev.sixik.unigui.api.math.MutableRect(0.0f, 0.0f, 600.0f, 600.0f));
        return list;
    }

    private void search(String query) {
        shell.context().commands().run("edit.find", shell.context());
        ((TextField) find(EditorPanes.pane(shell, UiEditor.FIND).content(), "find.search")).text(query);
        panel().refresh();
    }

    /** Щёлкает по строке с такой подписью; {@code nth} различает одинаковые. */
    private void choose(String title, int nth) {
        List<String> shown = panel().shown();
        int index = -1;
        for (int i = 0; i < shown.size() && nth >= 0; i++) if (shown.get(i).strip().equals(title) && nth-- == 0) index = i;
        assertTrue(index >= 0, () -> title + " is not in " + shown);
        ((Button) find(results(), "find.row." + index)).click();
    }

    private String mode() {
        return shell.shell().currentLayout();
    }

    private EditorSession session() {
        return UiEditor.sessionOf(shell.context());
    }

    private String path() {
        return ((ProjectDocument) shell.context().document().orElseThrow()).path();
    }

    @Test
    void hitsAreGroupedByFile() {
        search("price");
        List<String> shown = panel().shown();
        assertEquals(List.of("components/card.xaml", "  Price", "  Set Price", "  price of all", "  PriceJump"), shown.subList(0, 5));
        assertTrue(shown.containsAll(List.of("  Label #price", "screens/main.xaml", "  Button #buy", "textures/price.png")), shown::toString);
    }

    @Test
    void aWidgetOfAnotherFileIsSelectedInTheDesigner() {
        browser.open("components/card.xaml");
        search("price");
        choose("Button #buy", 0);
        assertEquals("screens/main.xaml", path());
        assertEquals("Designer", mode());
        assertEquals("buy", session().selected().orElseThrow().attributeText("id", ""));
        assertTrue(shell.shell().isOpen(UiEditor.FIND), "the list stays to open the next hit");
    }

    @Test
    void nodesCommentsVariablesAndAnimationsOpenWhereTheyAreEdited() {
        search("price");
        ComponentView view = shell.context().service(DocumentModes.class).orElseThrow().componentView();
        choose("Set Price", 0);
        assertEquals("components/card.xaml", path());
        assertEquals("Graph", mode());
        assertEquals("", view.graph());
        assertEquals("n1", view.revealing().orElseThrow(), "the canvas has no size in a test: the request waits");

        choose("price of all", 0);
        assertEquals("Total", view.graph());

        choose("Price", 0);
        assertEquals(new ComponentView.Entry("Var", "Price"), view.entry().orElseThrow());

        choose("PriceJump", 0);
        assertEquals("Designer", mode());
        assertEquals("PriceJump", view.animation().name());
    }

    @Test
    void textAndBrokenDocumentsOpenInXaml() {
        search("price row");
        choose("<VBox><!-- price row --><Label id=\"price\"/></VBox>", 0);
        assertEquals("XAML", mode());

        browser.open("screens/main.xaml");
        session().replaceText("<VBox><Label id=\"fresh\"/><Button id=\"buy\"");
        search("fresh");
        choose("Label #fresh", 0);
        assertEquals("XAML", mode());
    }

    @Test
    void aTextureIsShownInTheContentBrowser() {
        search("price.png");
        choose("textures/price.png", 0);
        assertTrue(shell.context().document().isEmpty());
        assertTrue(shell.shell().isOpen(UiEditor.CONTENT));
    }

    @Test
    void filtersHideKinds() {
        search("price");
        Widget content = EditorPanes.pane(shell, UiEditor.FIND).content();
        for (String filter : List.of("Widgets", "Variables", "Text")) ((Button) find(content, "find.filter." + filter)).click();
        assertEquals(List.of("components/card.xaml", "  Set Price", "  price of all", "textures/price.png"), panel().shown());
    }

    @Test
    void aSingleFileIsSearchedToo() {
        EditorSession session = EditorSession.open(DocumentSource.memory("s", "S", "<VBox><Button id=\"buy\"/></VBox>"));
        shell = UiEditor.shell(new XamlEditorDocument("s", "S", session));
        search("buy");
        choose("Button #buy", 0);
        UiNode selected = session.selected().orElseThrow();
        assertEquals("Button", selected.type().local());
    }
}

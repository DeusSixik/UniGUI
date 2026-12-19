package dev.sixik.unigui.xaml;

import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.containers.StackPanel;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.xaml.bind.XamlBindingContext;
import dev.sixik.unigui.xaml.bind.XamlMutableObservableValue;
import dev.sixik.unigui.xaml.component.ComponentHost;
import dev.sixik.unigui.xaml.component.Promotions;
import dev.sixik.unigui.xaml.component.WidgetRoot;
import dev.sixik.unigui.xaml.component.ContractEdits;
import dev.sixik.unigui.xaml.edit.DocumentSource;
import dev.sixik.unigui.xaml.edit.Edits;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.logic.GraphEdits;
import dev.sixik.unigui.xaml.load.DocumentValidator;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.load.LoadedScreen;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Экран получает граф, оставаясь экраном: обёртка в Component отменяема, а загрузчик её принимает. */
final class WidgetRootTest {
    private static final String SCREEN = """
            <!-- main menu -->
            <VBox id="root" spacing="6" padding="10">
              <!-- title -->
              <Label id="title" text="Shop"/>
              <Button id="buy" text="Buy"/>
            </VBox>
            """;

    private static Widget find(Widget widget, String id) {
        if (id.equals(widget.id())) return widget;
        for (Widget child : widget.children()) {
            Widget found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }

    private static boolean addVariable(EditorSession session, String name) {
        return WidgetRoot.ensure(session, "Add variable",
                () -> session.apply(ContractEdits.addVar(session.document().root(), name, "string", null)));
    }

    @Test
    void theFirstVariableWrapsTheScreenAndOneUndoRestoresItsText() {
        EditorSession session = EditorSession.create(SCREEN);
        UiNode title = session.document().root().children().get(0);
        session.apply(Edits.setProperty(session.document().root(), "spacing", "8"));
        String before = session.text();
        session.select(session.document().root());

        assertTrue(addVariable(session, "Count"));
        assertTrue(WidgetRoot.isComponent(session.document().root()));
        assertTrue(session.text().contains("<Var Name=\"Count\""), session.text());
        assertTrue(session.text().contains("<!-- title -->"), session.text());
        assertEquals("VBox", session.selected().orElseThrow().type().local(), "the selected widget is still selected");
        assertSame(title, WidgetRoot.body(session.document().root()).orElseThrow().children().get(0));
        assertTrue(new DocumentValidator(session.schema()).validate(session.text()).valid());

        assertTrue(session.undo());
        assertEquals(before, session.text());
        assertTrue(session.undo(), "edits made before the wrap still undo");
        assertTrue(session.text().contains("spacing=\"6\""), session.text());
        assertTrue(session.redo());
        assertTrue(session.redo());
        assertTrue(WidgetRoot.isComponent(session.document().root()));
        assertTrue(addVariable(session, "Other"), "a component is not wrapped twice");
        assertEquals(1, session.text().split("<Component ", -1).length - 1, session.text());
    }

    @Test
    void aRejectedEditLeavesTheScreenAsItWasAndKeepsTheReason() {
        EditorSession session = EditorSession.create(SCREEN);
        String before = session.text();
        assertFalse(addVariable(session, "not a name"));
        assertEquals(before, session.text());
        assertEquals(0, session.undoCount());
        assertFalse(session.diagnostics(EditorSession.Channel.EDIT).isEmpty());

        EditorSession struct = EditorSession.create("<Struct x:Name=\"Product\" xmlns:x=\"https://unigui.dev/xaml\"/>");
        assertFalse(addVariable(struct, "Count"));
        assertFalse(WidgetRoot.canHaveGraph(struct.document().root()));
    }

    @Test
    void aScreenWithAGraphLoadsAndRuns() {
        EditorSession session = EditorSession.create(SCREEN);
        assertTrue(WidgetRoot.ensure(session, "Add graph", () -> {
            UiNode root = session.document().root();
            UiNode body = WidgetRoot.body(root).orElseThrow();
            return session.apply(ContractEdits.addEvent(root, "Buy", "Out", null, false))
                    && session.apply(Edits.setProperty(body.children().get(1), "onClick", "{Raise Buy}"))
                    && session.apply(GraphEdits.addNode(root, "start", "Event.Construct", Map.of(), 0, 0))
                    && session.apply(GraphEdits.addNode(root, "set", "Widget.Set",
                            Map.of("Target", "title", "Property", "text", "value", "From graph"), 0, 0))
                    && session.apply(GraphEdits.connect(root, "start.then", "set.exec"));
        }), () -> session.diagnostics(EditorSession.Channel.EDIT).toString());

        LoadedScreen<Widget> screen = Xaml.loadScreen(session.text());
        assertEquals("From graph", ((Label) find(screen.root(), "title")).text());
        List<String> events = new ArrayList<>();
        ComponentHost host = assertInstanceOf(ComponentHost.class, screen.root());
        host.instance().onEvent("Buy", args -> events.add("Buy"));
        ((Button) find(screen.root(), "buy")).click();
        assertEquals(List.of("Buy"), events);
        screen.close();
        assertTrue(host.instance().disposed());
    }

    @Test
    void aButtonOfAPlainScreenIsLinkedToTheGraphInOneStep() {
        EditorSession session = EditorSession.open(DocumentSource.memory("s", "shop_screen.xaml", SCREEN));
        UiNode buy = session.document().root().children().get(1);
        assertTrue(Promotions.canHandle(session, buy, "onClick"));
        assertEquals("BuyClick", Promotions.handle(session, buy, "onClick").orElseThrow());
        assertTrue(session.text().contains("x:Name=\"Shop_screen\""), session.text());
        assertTrue(session.text().contains("onClick=\"{Raise BuyClick}\""), session.text());
        assertTrue(new DocumentValidator(session.schema()).validate(session.text()).valid(), session.text());

        UiNode root = session.document().root();
        String event = GraphEdits.read(root).nodes().get(0).id();
        assertTrue(session.apply(GraphEdits.addNode(root, "set", "Widget.Set",
                Map.of("Target", "title", "Property", "text", "value", "Sold"), 200, 0)));
        assertTrue(session.apply(GraphEdits.connect(root, event + ".then", "set.exec")));
        LoadedScreen<Widget> screen = Xaml.loadScreen(session.text());
        ((Button) find(screen.root(), "buy")).click();
        ((ComponentHost) screen.root()).instance().flush();
        assertEquals("Sold", ((Label) find(screen.root(), "title")).text());

        session.undo();
        session.undo();
        session.undo();
        assertEquals("VBox", session.document().root().type().local());
        assertFalse(session.text().contains("Raise"), session.text());
        assertEquals(0, session.undoCount());
    }

    @Test
    void aStructIsCheckedAsAStructAndCannotGetAGraph() {
        EditorSession struct = EditorSession.create("<Struct x:Name=\"Item\" xmlns:x=\"https://unigui.dev/xaml\"><Field Name=\"id\" Type=\"string\"/></Struct>");
        assertTrue(struct.allDiagnostics().isEmpty(), struct.allDiagnostics().toString());
        assertFalse(WidgetRoot.canHaveGraph(struct.document().root()));
        struct.replaceText("<Struct x:Name=\"Item\" xmlns:x=\"https://unigui.dev/xaml\"><Field Name=\"id\" Type=\"nope\"/></Struct>");
        assertEquals(1, struct.allDiagnostics().size());
    }

    @Test
    void theRootWidgetOfAPlainScreenKeepsItsPromotedProperty() {
        EditorSession session = EditorSession.create(SCREEN);
        assertEquals("RootSpacing", Promotions.promote(session, session.document().root(), "spacing",
                Promotions.Kind.VARIABLE).orElseThrow());
        assertEquals("{Var RootSpacing}", WidgetRoot.body(session.document().root()).orElseThrow()
                .attributeText("spacing").orElseThrow());
        assertEquals(1, session.undoCount());
    }

    @Test
    void aWrappedScreenKeepsItsBindingsScaleAndLayout() {
        String plain = """
                <Screen scaleProvider="Fixed" scale="2">
                  <VBox id="root" width="100%" height="50%"><Label id="title" text="{Binding name}"/></VBox>
                </Screen>
                """;
        EditorSession session = EditorSession.create(plain);
        assertTrue(addVariable(session, "Count"), session.diagnostics(EditorSession.Channel.EDIT).toString());
        assertTrue(new DocumentValidator(session.schema()).validate(session.text()).valid(),
                () -> new DocumentValidator(session.schema()).validate(session.text()).diagnostics().toString());

        XamlBindingContext bindings = XamlBindingContext.empty();
        XamlMutableObservableValue<String> name = bindings.mutable("name", String.class, "Anna");
        LoadOptions options = LoadOptions.DEFAULT.bindingContext(bindings);
        LoadedScreen<Widget> before = Xaml.loadScreen(plain, options);
        LoadedScreen<Widget> after = Xaml.loadScreen(session.text(), options);
        assertEquals("Anna", ((Label) find(after.root(), "title")).text());
        name.set("Boris");
        assertEquals("Boris", ((Label) find(after.root(), "title")).text());
        assertEquals(before.scaleProvider().getClass(), after.scaleProvider().getClass());
        assertEquals(before.scaleWithMinecraftGui(), after.scaleWithMinecraftGui());
        assertEquals(bounds(before.root()), bounds(after.root()), "the wrapper takes no space of its own");
        after.close();
        name.set("Clara");
        assertEquals("Boris", ((Label) find(after.root(), "title")).text(), "closing the screen unbinds it");
    }

    private static String bounds(Widget screen) {
        StackPanel root = new StackPanel();
        root.addChild(screen);
        apply(root);
        root.measure(new LayoutContext(320.0f, 200.0f));
        root.arrange(new MutableRect(0.0f, 0.0f, 320.0f, 200.0f));
        RectView body = find(root, "root").layoutBounds();
        RectView title = find(root, "title").layoutBounds();
        return body.x() + " " + body.y() + " " + body.width() + " " + body.height() + " / " + title.x() + " "
                + title.y() + " " + title.width() + " " + title.height();
    }

    private static void apply(Widget widget) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        for (Widget child : widget.children()) apply(child);
    }
}

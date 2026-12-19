package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.style.FlatField;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.graph.NodeGraphPortRef;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.component.WidgetRoot;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.Edits;
import dev.sixik.unigui.xaml.logic.GraphDefinition;
import dev.sixik.unigui.xaml.logic.GraphEdits;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.preview.ComponentPreview;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Приёмка этапа: магазин собирается теми же действиями, что и мышью в редакторе, без единой строки разметки.
 * Список товаров — из структуры, карточка — отдельный виджет, есть поиск по имени, а кнопка покупки меняет баланс и
 * выключается, когда денег не хватает.
 */
final class ShopByHandTest {
    @TempDir
    Path temp;

    private Project project;
    private DocumentEditor shell;

    @BeforeEach
    void setUp() {
        project = Project.create(new PackManifest("shop", "1.0", "Shop", ""));
        shell = UiEditor.project(project, temp.resolve("project"), temp.resolve("out/shop.zip"));
    }

    // ------------------------------------------------------------------ действия мышью

    private <T> T panel(String id, Class<T> type) {
        EditorPanes.pane(shell, id).content();
        return type.cast(shell.panel(id).orElseThrow());
    }

    private GraphPanel graph() {
        return panel(UiEditor.GRAPH, GraphPanel.class);
    }

    private InspectorPanel inspector() {
        return panel(UiEditor.INSPECTOR, InspectorPanel.class);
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

    private <T> T widget(String panel, String id, Class<T> type) {
        Widget found = find(EditorPanes.pane(shell, panel).content(), id);
        assertNotNull(found, id);
        return type.cast(found);
    }

    private void contract(String id) {
        widget(UiEditor.CONTRACT, id, Button.class).click();
    }

    private static void choose(List<ContextMenus.Entry> menu, String title) {
        menu.stream().filter(entry -> title.equals(entry.title())).findFirst().orElseThrow(() -> new AssertionError(title
                + " is not in " + menu.stream().map(ContextMenus.Entry::title).filter(Objects::nonNull).toList())).action().run();
    }

    private void create(String kind, String name) {
        ContentBrowser browser = panel(UiEditor.CONTENT, ContentBrowser.class);
        choose(browser.newMenu(), kind);
        FlatField field = widget(UiEditor.CONTENT, "content.name", FlatField.class);
        field.text(name);
        field.commit();
        browser.open(browser.selectedPath());
    }

    private EditorSession session() {
        return ((dev.sixik.unigui.editor.XamlEditorDocument) shell.context().document().orElseThrow()).session();
    }

    private UiNode root() {
        return session().document().root();
    }

    /** Виджет из палитры, брошенный на контейнер. */
    private UiNode drop(String type, UiNode into, String name, String... look) {
        var info = session().schema().types().stream().filter(found -> found.name().local().equals(type)).findFirst().orElseThrow();
        UiNode made = UiEdits.insertInto(session(), info, into).orElseThrow();
        session().select(made);
        if (!name.isEmpty()) assertTrue(inspector().rename(name));
        for (int i = 0; i < look.length; i += 2) assertTrue(session().apply(Edits.setProperty(made, look[i], look[i + 1])));
        return made;
    }

    private void pickType(String id, String type) {
        List<String> types = TypePicker.names(root().library(), TypePicker.Scope.ANY);
        assertTrue(types.contains(type), type + " is not in " + types);
        widget(UiEditor.INSPECTOR, id, TypePicker.class).choose(type);
    }

    private void write(String id, String text) {
        widget(UiEditor.INSPECTOR, id, TextField.class).text(text);
    }

    private void nameEntry(String name) {
        FlatField field = widget(UiEditor.INSPECTOR, "entry.name", FlatField.class);
        field.text(name);
        field.commit();
        assertEquals("", graph().problemText());
    }

    /** Переменная или параметр с типом и значением по умолчанию. */
    private void value(String kind, String name, String type, String initial) {
        contract("add." + kind);
        nameEntry(name);
        String id = (kind.equals("Param") ? "param." : "var.") + name + ".";
        if (!type.equals("string")) pickType(id + "Type", type);
        if (!initial.isEmpty()) write(id + "Default", initial);
    }

    private String graphName = "";

    private List<GraphDefinition.Node> nodes() {
        return GraphEdits.read(root(), graphName).nodes();
    }

    /** Нода из палитры полотна. */
    private String spawn(String key, float x, float y) {
        var made = graph().view().spawn(key, x, y);
        assertNotNull(made, key + " " + graph().problemText());
        return made.id();
    }

    /** Провод, протянутый в пустое место, и нода, выбранная в открывшейся палитре. */
    private String pull(String from, String title, float x, float y) {
        NodeGraphPortRef port = ref(from);
        List<GraphPanel.Match> matches = graph().matches(port);
        GraphPanel.Match match = matches.stream().filter(found -> found.entry().title().equals(title)).findFirst()
                .orElseThrow(() -> new AssertionError(title + " is not offered for " + from + ": "
                        + matches.stream().map(found -> found.entry().title()).toList()));
        return graph().addFromWire(match, port, x, y).orElseThrow(() -> new AssertionError(graph().problemText()));
    }

    private static NodeGraphPortRef ref(String pin) {
        int dot = pin.indexOf('.');
        return new NodeGraphPortRef(pin.substring(0, dot), pin.substring(dot + 1));
    }

    private int wires;

    private void wire(String from, String to) {
        int before = GraphEdits.read(root(), graphName).wires().size();
        graph().view().addConnection("hand" + wires++, ref(from), ref(to));
        var now = GraphEdits.read(root(), graphName).wires();
        assertTrue(now.stream().anyMatch(w -> (w.toNode() + "." + w.toPort()).equals(to)
                && (w.fromNode() + "." + w.fromPort()).equals(from)), from + " → " + to + " (" + before + ") " + graph().problemText());
    }

    private void pin(String node, String pin, String text) {
        assertTrue(session().apply(GraphEdits.setAttribute(root(), graphName, node, pin, text)), session().allDiagnostics().toString());
    }

    private String node(String type) {
        return nodes().stream().filter(node -> node.type().equals(type)).findFirst().orElseThrow().id();
    }

    // ------------------------------------------------------------------ магазин

    private void item() {
        create("Struct", "Item");
        for (String[] field : new String[][]{{"title", "string"}, {"price", "int"}}) {
            widget(StructPanelAccess.ID, "struct.add", Button.class).click();
            String fresh = root().children().get(root().children().size() - 1).attributeText("Name", "");
            widget(StructPanelAccess.ID, "struct.field." + fresh + ".type", TypePicker.class).choose(field[1]);
            widget(StructPanelAccess.ID, "struct.field." + fresh + ".name", TextField.class).text(field[0]);
        }
    }

    private void card() {
        create("Reusable widget", "ItemCard");
        for (UiNode old : List.copyOf(WidgetRoot.body(root()).orElseThrow().children())) {
            session().select(old);
            UiEdits.deleteSelected(session());
        }
        UiNode body = WidgetRoot.body(root()).orElseThrow();
        value("Param", "Title", "string", "Item");
        value("Param", "Price", "int", "10");
        value("Param", "Affordable", "bool", "");
        contract("add.Event.Out");
        nameEntry("Buy");

        UiNode row = drop("HBox", body, "", "spacing", "8", "alignItems", "center", "padding", "4");
        UiNode title = drop("Label", row, "title", "flexGrow", "1");
        choose(inspector().bindMenu("text"), "Title");
        drop("Label", row, "price");
        assertTrue(inspector().createFunction("text"));
        graphName = root().children().isEmpty() ? "" : functionOf("price");
        String price = spawn("Param_Get_Price", 0, 120);
        String text = pull(price + ".value", "Concat", 180, 120);
        pin(text, "b", " coins");
        wire(text + ".result", "result.value");
        graphName = "";

        UiNode buy = drop("Button", row, "buy", "text", "Buy");
        choose(inspector().bindMenu("enabled"), "Affordable");
        assertTrue(inspector().dropped(new ComponentView.Entry("Event", "Buy"), "onClick"));
        assertEquals(List.of(), session().allDiagnostics(), session().text());
        assertNotNull(title);
        assertNotNull(buy);
    }

    private String functionOf(String widget) {
        return dev.sixik.unigui.xaml.component.Promotions.binding(session().selected().orElseGet(() ->
                dev.sixik.unigui.xaml.component.WidgetVariables.find(root(), widget).orElseThrow()), "text").orElseThrow();
    }

    private void shop() {
        create("Screen", "shop");
        UiNode body = WidgetRoot.body(root()).orElse(root());
        for (UiNode old : List.copyOf(body.children())) {
            session().select(old);
            UiEdits.deleteSelected(session());
        }
        UiNode head = drop("HBox", WidgetRoot.body(root()).orElse(root()), "", "spacing", "8", "alignItems", "center");
        drop("TextField", head, "search", "placeholder", "Search", "width", "160");
        drop("Label", head, "balance");
        drop("VBox", WidgetRoot.body(root()).orElse(root()), "cards", "spacing", "4");

        value("Var", "Balance", "int", "100");
        value("Var", "Items", "struct:Item", "");
        widget(UiEditor.INSPECTOR, "var.Items.Type", TypePicker.class).kind("list");

        // Надпись с балансом — функция.
        session().select(dev.sixik.unigui.xaml.component.WidgetVariables.find(root(), "balance").orElseThrow());
        assertTrue(inspector().createFunction("text"));
        graphName = functionOf("balance");
        String money = spawn("Var_Get_Balance", 0, 120);
        String label = pull(money + ".value", "Concat", 180, 120);
        pin(label, "b", " coins");
        wire(label + ".result", "result.value");

        // Показывать ли товар: имя содержит текст из строки поиска.
        contract("add.Function");
        nameEntry("Matches");
        graphName = "Matches";
        widget(UiEditor.INSPECTOR, "function.Matches.Pure", dev.sixik.unigui.widgets.interaction.Checkbox.class).click();
        widget(UiEditor.INSPECTOR, "arg.add.Matches.in", Button.class).click();
        rename("arg.Matches.in", "title");
        widget(UiEditor.INSPECTOR, "arg.add.Matches.out", Button.class).click();
        rename("arg.Matches.out", "shown");
        pickType("arg.Matches.out.shown.type", "bool");
        String contains = pull("entry.title", "Contains text", 180, 100);
        String query = pull(spawn("Widget_Reference_search", -180, 160) + ".value", "Get Text", 0, 160);
        wire(query + ".value", contains + ".part");
        wire(contains + ".result", "result.shown");
        contract("entry.graph");
        graphName = "";

        // Обновление списка — пользовательское событие.
        String refresh = spawn("Event_Custom_CustomEvent", 0, 300);
        contract("entry.Custom.CustomEvent");
        nameEntry("Refresh");
        String clear = pull(spawn("Widget_Reference_cards", 0, 400) + ".value", "Clear children", 180, 300);
        wire(refresh + ".then", clear + ".exec");
        String each = pull(clear + ".then", "For each", 360, 300);
        String items = spawn("Var_Get_Items", 180, 400);
        wire(items + ".value", each + ".list");
        String open = pull(each + ".item", "Break Item", 540, 420);
        String matches = pull(open + ".title", "Matches", 720, 420);
        String branch = pull(each + ".body", "Branch", 720, 300);
        wire(matches + ".shown", branch + ".condition");
        String card = pull(branch + ".true", "Create ItemCard", 900, 300);
        wire(open + ".title", card + ".Title");
        wire(open + ".price", card + ".Price");
        String balance = spawn("Var_Get_Balance", 540, 540);
        String enough = pull(balance + ".value", "Compare", 720, 540);
        pin(enough, "Op", ">=");
        wire(open + ".price", enough + ".b");
        wire(enough + ".result", card + ".Affordable");
        String add = pull(card + ".instance", "Add child", 1100, 300);
        wire(card + ".then", add + ".exec");
        wire(spawn("Widget_Reference_cards", 900, 500) + ".value", add + ".target");

        // Подписка сама заводит обработчик, а недостающий в событии товар становится входом подписки.
        String bind = pull(card + ".instance", "Bind Buy", 1300, 300);
        wire(add + ".then", bind + ".exec");
        contract("entry.Custom.OnBuy");
        widget(UiEditor.INSPECTOR, "arg.add.OnBuy", Button.class).click();
        rename("arg.OnBuy", "item");
        pickType("arg.OnBuy.item.type", "struct:Item");
        wire(each + ".item", bind + ".item");

        String handler = nodes().stream().filter(node -> "OnBuy".equals(node.attributes().get("Name"))).findFirst().orElseThrow().id();
        String pay = pull(handler + ".then", "Set Balance", 400, 700);
        String bought = pull(handler + ".item", "Break Item", 180, 760);
        String had = spawn("Var_Get_Balance", 0, 840);
        String left = pull(had + ".value", "Subtract", 280, 820);
        wire(bought + ".price", left + ".b");
        wire(left + ".result", pay + ".value");
        pull(pay + ".then", "Raise Refresh", 600, 700);

        // Товары и первый показ.
        String start = spawn("Event_Construct", 0, 0);
        String fill = pull(start + ".then", "Set Items", 600, 0);
        pull(fill + ".then", "Raise Refresh", 800, 0);
        String list = spawn("List_Make_string_2", 400, 80);
        pin(list, "Of", "struct:Item");
        pin(list, "Count", "3");
        String[][] goods = {{"Iron Sword", "60"}, {"Wooden Sword", "15"}, {"Shield", "45"}};
        for (int i = 0; i < goods.length; i++) {
            String make = spawn("Struct_Make_Item", 180, 60 + i * 80);
            pin(make, "title", goods[i][0]);
            pin(make, "price", goods[i][1]);
            wire(make + ".value", list + ".item" + i);
        }
        wire(list + ".list", fill + ".value");

        session().select(dev.sixik.unigui.xaml.component.WidgetVariables.find(root(), "search").orElseThrow());
        assertTrue(inspector().handle("onTextChanged"));
        pull(graph().view().selectedItemIds().get(0) + ".then", "Raise Refresh", 400, 960);
        assertEquals(List.of(), session().allDiagnostics(), session().text());
    }

    private void rename(String argument, String name) {
        Widget content = EditorPanes.pane(shell, UiEditor.INSPECTOR).content();
        FlatField field = (FlatField) findPrefix(content, argument + ".", ".name");
        field.text(name);
        field.commit();
    }

    private static Widget findPrefix(Widget widget, String start, String end) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        if (widget.id() != null && widget.id().startsWith(start) && widget.id().endsWith(end)) return widget;
        for (Widget child : widget.children()) {
            Widget found = findPrefix(child, start, end);
            if (found != null) return found;
        }
        return null;
    }

    @Test
    void theShopIsBuiltWithTheMouseAndSells() {
        item();
        card();
        shop();
        assertEquals(List.of(), project.check());

        ComponentPreview preview = new ComponentPreview(project.schema(), null);
        var shown = preview.show(project.session("screens/shop.xaml").document());
        assertTrue(shown.shown(), shown.message());
        Widget screen = preview.host().orElseThrow();
        ChildContainer cards = (ChildContainer) Xaml.find(screen, "cards").orElseThrow();
        assertEquals("[Iron Sword 60 coins, Wooden Sword 15 coins, Shield 45 coins]", describe(cards));
        assertEquals("100 coins", text(screen, "balance"));

        ((Button) Xaml.find(cards.children().get(0), "buy").orElseThrow()).click();
        preview.advance(0.05f);
        assertEquals("40 coins", text(screen, "balance"));
        assertEquals("[Iron Sword 60 coins off, Wooden Sword 15 coins, Shield 45 coins off]", describe(cards));

        ((TextField) Xaml.find(screen, "search").orElseThrow()).text("sword");
        preview.advance(0.05f);
        assertEquals("[Iron Sword 60 coins off, Wooden Sword 15 coins]", describe(cards));
        preview.close();
    }

    private static String text(Widget root, String id) {
        return ((Label) Xaml.find(root, id).orElseThrow()).text();
    }

    private static String describe(ChildContainer cards) {
        cards.applyQueuedMutations();
        return cards.children().stream().map(card -> text(card, "title") + " " + text(card, "price")
                + (Xaml.find(card, "buy").orElseThrow().enabled() ? "" : " off")).toList().toString();
    }
}

package dev.sixik.unigui.xaml;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.FramePhase;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.xaml.component.WidgetExtraction;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.preview.ComponentPreview;
import dev.sixik.unigui.xaml.project.Project;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class WidgetExtractionTest {
    private static final String SHOP = "components/shop.xaml";
    private final Project project = Project.create(new PackManifest("shop", "1.0", "Shop", ""));

    private EditorSession open(String text) {
        project.createComponent("Shop", text);
        EditorSession session = project.session(SHOP);
        session.replaceText(dev.sixik.unigui.xaml.format.XamlFormat.INSTANCE.write(session.document())); // отмена пишет документ в обычном виде
        return session;
    }

    private static UiNode byId(UiNode node, String id) {
        if (id.equals(node.attributeText("id", ""))) return node;
        for (UiNode child : node.children()) {
            UiNode found = byId(child, id);
            if (found != null) return found;
        }
        return null;
    }

    private static WidgetExtraction of(EditorSession session, String id) {
        return WidgetExtraction.of(session, byId(session.document().root(), id)).orElseThrow();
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

    private static String component(String contract, String rest, String body) {
        return "<Component x:Name=\"Shop\" xmlns:x=\"https://unigui.dev/xaml\"><Component.Contract>" + contract
                + "</Component.Contract>" + rest + body + "</Component>";
    }

    /** Значения доходят до вынесенного виджета, а его событие — наружу с теми же данными. */
    @Test
    void valuesComeInAndEventsGoOut() {
        EditorSession session = open(component("""
                <Param Name="Title" Type="string" Default="Sword"/><Param Name="item" Type="string" Default="s1"/>
                <Event Name="Buy" Direction="Out" Args="item:string"/>""", "", """
                <VBox id="root"><Label id="first"/><HBox id="row" margin="4" spacing="2">
                  <Label id="name" text="{Param Title}"/><Button id="buy" text="{Param Title}" onClick="{Raise Buy}"/>
                </HBox></VBox>"""));
        String before = session.text();
        WidgetExtraction extraction = of(session, "row");
        assertEquals(List.of(), extraction.obstacles());
        assertEquals("Row", extraction.suggestedName());
        assertEquals("", extraction.extract(project, "Row"));
        assertEquals(List.of(), project.check());

        UiNode tag = byId(session.document().root(), "row");
        assertSame(tag, session.selected().orElseThrow());
        assertEquals("Row", tag.type().local());
        assertTrue(session.text().contains("<Row id=\"row\" margin=\"4\" Title=\"{Param Title}\" Buy=\"{Raise Buy}\""), session.text());
        String row = project.text("components/row.xaml").orElseThrow();
        assertFalse(row.contains("margin"), row);

        List<Object> bought = new ArrayList<>();
        try (ComponentPreview preview = new ComponentPreview(session.schema(), LoadOptions.DEFAULT)) {
            assertTrue(preview.show(session.document()).shown(), preview.error());
            Widget root = preview.root().orElseThrow();
            assertEquals("Sword", ((Label) find(root, "name")).text());
            preview.host().orElseThrow().instance().onEvent("Buy", args -> bought.add(args.asMap()));
            ((Button) find(root, "buy")).click();
        }
        assertEquals(List.of(java.util.Map.of("item", "s1")), bought);

        session.undo();
        assertEquals(before, session.text());
        assertTrue(project.has("components/row.xaml"), "the new widget stays in the project");
    }

    @Test
    void extractionCopiesTransitiveVariablesAndFallbackReferences() {
        EditorSession session = open(component("", "", """
                <VBox id="root"><VBox.Resources>
                  <x:Color x:Key="Accent">#226699</x:Color>
                  <x:Color x:Key="Ink">{StaticResource Optional, Fallback={StaticResource Accent}}</x:Color>
                  <x:Size x:Key="Unused">8</x:Size>
                </VBox.Resources><HBox id="row"><Label text="Hi" color="{StaticResource Ink}"/></HBox></VBox>"""));
        assertEquals("", of(session, "row").extract(project, "Row"));
        assertEquals(List.of(), project.check());
        String row = project.text("components/row.xaml").orElseThrow();
        assertTrue(row.contains("#226699") && row.contains("{StaticResource Accent}"), row);
        assertFalse(row.contains("Unused"), row);
    }

    @Test
    void stylesAndResourcesOfTheParentsAreCopied() {
        EditorSession session = open(component("", "", """
                <VBox id="root"><VBox.Resources><x:String x:Key="ink">#FF0000</x:String><x:String x:Key="other">1</x:String>
                  <Style x:Key="Base" TargetType="Label"><Setter Property="color" Value="{StaticResource ink}"/></Style>
                  <Style x:Key="Title" TargetType="Label" BasedOn="Base"><Setter Property="opacity" Value="0.5"/></Style>
                </VBox.Resources><HBox id="row"><Label id="name" Style="{StaticResource Title}" text="Hi"/></HBox></VBox>"""));
        assertEquals("", of(session, "row").extract(project, "Row"));
        assertEquals(List.of(), project.check());
        String row = project.text("components/row.xaml").orElseThrow();
        assertTrue(row.contains("\"Base\"") && row.contains("\"Title\"") && row.contains("\"ink\""), row);
        assertFalse(row.contains("other"), row);
        try (ComponentPreview preview = new ComponentPreview(session.schema(), LoadOptions.DEFAULT)) {
            assertTrue(preview.show(session.document()).shown(), preview.error());
            assertEquals(0.5f, ((Label) find(preview.root().orElseThrow(), "name")).opacity());
        }
    }

    /** Имя параметра не должно закрыть свойство, которое есть у любого виджета. */
    @Test
    void parameterNamesDoNotHideWidgetProperties() {
        EditorSession session = open(component("<Var Name=\"opacity\" Type=\"float\" Default=\"0.25\"/>", "",
                "<VBox id=\"root\"><HBox id=\"row\"><Label id=\"name\" opacity=\"{Var opacity}\"/></HBox></VBox>"));
        assertEquals("", of(session, "row").extract(project, "Row"));
        assertTrue(session.text().contains("opacity2=\"{Var opacity}\""), session.text());
        assertEquals(List.of(), project.check());
    }

    @Test
    void functionsAndVariablesBecomeParameters() {
        EditorSession session = open(component("<Var Name=\"Count\" Type=\"int\" Default=\"3\"/>", """
                <Component.Functions><Function Name="GetLabel" Pure="true" Outputs="Text:string">
                  <Node Id="in" Type="Function.Entry"/><Node Id="end" Type="Function.Return" Text="done"/><Wire From="in.then" To="end.exec"/></Function></Component.Functions>""", """
                <VBox id="root"><HBox id="row"><Label id="a" text="{Function GetLabel}"/><Label id="b" text="{Var Count}"/></HBox></VBox>"""));
        WidgetExtraction extraction = of(session, "row");
        assertEquals("", extraction.extract(project, "Row"));
        assertTrue(session.text().contains("Label=\"{Function GetLabel}\"") && session.text().contains("Count=\"{Var Count}\""), session.text());
        try (ComponentPreview preview = new ComponentPreview(session.schema(), LoadOptions.DEFAULT)) {
            assertTrue(preview.show(session.document()).shown(), preview.error());
            Widget root = preview.root().orElseThrow();
            root.tick(new FrameContext(1, 0.1f, 0.0f, FramePhase.ANIMATION));
            assertEquals("3", ((Label) find(root, "b")).text());
        }
    }

    @Test
    void bindingsAndListItemsArePassedToo() {
        EditorSession session = open(component("", "", """
                <VBox id="root"><HBox id="row"><Label id="a" text="{Binding player.name}"/><TextField text="{Binding note, Mode=TwoWay}"/></HBox>
                <HBox id="plain"><Label text="{Binding player.name}"/></HBox></VBox>"""));
        assertTrue(of(session, "row").obstacles().stream().anyMatch(o -> o.reason().contains("note")), "two-way values cannot pass");
        assertEquals("", of(session, "plain").extract(project, "Plain"));
        assertTrue(session.text().contains("PlayerName=\"{Binding player.name}\""), session.text());
    }

    @Test
    void widgetsUsedByTheGraphAndAnimationsStay() {
        EditorSession session = open(component("", """
                <Component.Animations><Animation Name="Blink"><Track Target="name" Property="opacity"><Key Time="0" Value="0"/></Track>
                  <Track Target="row" Property="opacity"><Key Time="0" Value="0"/></Track></Animation></Component.Animations>
                <Component.Graph><Node Id="g" Type="Widget.Get" Target="name" Property="text"/></Component.Graph>""",
                "<VBox id=\"root\"><HBox id=\"row\"><Label id=\"name\"/></HBox><HBox id=\"free\"><Label/></HBox></VBox>"));
        List<WidgetExtraction.Obstacle> obstacles = of(session, "row").obstacles();
        assertEquals(2, obstacles.size(), obstacles.toString());
        assertEquals("g", obstacles.get(0).usage().node().id());
        assertFalse(of(session, "row").extract(project, "Row").isEmpty());
        assertFalse(project.has("components/row.xaml"));
        assertEquals(List.of(), of(session, "free").obstacles());
        assertTrue(WidgetExtraction.of(session, byId(session.document().root(), "root")).isEmpty(), "the body is the widget itself");
    }

    /** Общие свойства самого виджета есть и у тега: граф и анимация продолжают работать. */
    @Test
    void theWidgetItselfKeepsItsNameForAnimations() {
        EditorSession session = open(component("", """
                <Component.Animations><Animation Name="Blink"><Track Target="row" Property="opacity"><Key Time="0" Value="0"/></Track></Animation></Component.Animations>""",
                "<VBox id=\"root\"><HBox id=\"row\"><Label/></HBox></VBox>"));
        assertEquals("", of(session, "row").extract(project, "Row"));
        assertEquals(List.of(), project.check());
    }

    @Test
    void namesAreChecked() {
        EditorSession session = open(component("", "", "<VBox id=\"root\"><Button id=\"button\"/><Label id=\"shop\"/></VBox>"));
        WidgetExtraction extraction = of(session, "button");
        assertEquals("ButtonWidget", extraction.suggestedName());
        assertEquals("ShopWidget", of(session, "shop").suggestedName());
        for (String bad : List.of("", "1a", "a b", "Button", "Shop", "Component")) assertNotEquals("", extraction.checkName(bad), bad);
        assertEquals("", extraction.checkName("BuyButton"));
    }
}

package dev.sixik.unigui.xaml;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.xaml.component.Args;
import dev.sixik.unigui.xaml.component.ComponentDefinition;
import dev.sixik.unigui.xaml.component.ComponentHost;
import dev.sixik.unigui.xaml.component.ComponentInstance;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.load.DocumentValidator;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.logic.GraphCompiler;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.preview.ComponentPreview;
import dev.sixik.unigui.xaml.project.Project;
import dev.sixik.unigui.xaml.schema.LoadContext;
import dev.sixik.unigui.xaml.schema.Schema;
import dev.sixik.unigui.xaml.struct.Structs;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Списки, циклы, функции, ссылки на виджеты и структуры проекта: то, чего графу не хватало до полноценной логики.
 */
final class BlueprintNodesTest {
    private static String component(String contract, String body, String functions, String graph) {
        return "<Component x:Name=\"Probe\" xmlns:x=\"https://unigui.dev/xaml\">\n<Component.Contract>\n" + contract
                + "\n<Event Name=\"Go\" Direction=\"In\"/>\n</Component.Contract>\n<Component.Functions>\n" + functions
                + "\n</Component.Functions>\n" + body + "\n<Component.Graph>\n<Node Id=\"go\" Type=\"Event.Go\"/>\n" + graph
                + "\n</Component.Graph>\n</Component>";
    }

    private static ComponentInstance run(String source) {
        ComponentInstance made = load(source);
        made.send("Go", Args.empty());
        made.flush();
        return made;
    }

    private static ComponentInstance load(String source) {
        ComponentHost host = new ComponentHost(ComponentDefinition.parse("probe", source), Schema.builtIns());
        host.build(LoadContext.DEFAULT);
        return host.instance();
    }

    private static String message(String source) {
        return assertThrows(XamlLoadException.class, () -> ComponentDefinition.parse("probe", source).program()).getMessage();
    }

    private static final String LABEL = "<Label id=\"label\" text=\"x\"/>";
    private static final String OUT = "<Param Name=\"Out\" Type=\"string\" Default=\"\"/>";

    @Test
    void forEachVisitsEveryItemAndThenCompletes() {
        ComponentInstance made = run(component(OUT + "<Param Name=\"Items\" Type=\"list:string\"/><Var Name=\"Text\" Type=\"string\"/>",
                LABEL, "", """
                        <Node Id="make" Type="List.Make" Count="3" item0="a" item1="b" item2="c"/>
                        <Node Id="each" Type="Flow.ForEach"/>
                        <Node Id="get" Type="Var.Get" Name="Text"/>
                        <Node Id="line" Type="Text.Concat"/>
                        <Node Id="with" Type="Text.Concat"/>
                        <Node Id="set" Type="Var.Set" Name="Text"/>
                        <Node Id="done" Type="Param.Set" Name="Out"/>
                        <Wire From="go.then" To="each.exec"/>
                        <Wire From="make.list" To="each.list"/>
                        <Wire From="each.body" To="set.exec"/>
                        <Wire From="get.value" To="line.a"/>
                        <Wire From="each.item" To="line.b"/>
                        <Wire From="line.result" To="with.a"/>
                        <Wire From="each.index" To="with.b"/>
                        <Wire From="with.result" To="set.value"/>
                        <Wire From="each.completed" To="done.exec"/>
                        <Wire From="get.value" To="done.value"/>"""));
        assertEquals("a0b1c2", made.get("Out"));
    }

    @Test
    void nestedLoopsStartOverForEachOuterRound() {
        ComponentInstance made = run(component(OUT + "<Var Name=\"N\" Type=\"int\" Default=\"0\"/>", LABEL, "", """
                <Node Id="outer" Type="Flow.Repeat" count="3"/>
                <Node Id="inner" Type="Flow.Repeat" count="4"/>
                <Node Id="get" Type="Var.Get" Name="N"/>
                <Node Id="add" Type="Math.Add" b="1"/>
                <Node Id="set" Type="Var.Set" Name="N"/>
                <Node Id="done" Type="Param.Set" Name="Out"/>
                <Wire From="go.then" To="outer.exec"/>
                <Wire From="outer.body" To="inner.exec"/>
                <Wire From="inner.body" To="set.exec"/>
                <Wire From="get.value" To="add.a"/>
                <Wire From="add.result" To="set.value"/>
                <Wire From="outer.completed" To="done.exec"/>
                <Wire From="get.value" To="done.value"/>"""));
        assertEquals("12", made.get("Out"));
    }

    @Test
    void aWhileLoopThatNeverEndsStopsWithAnExplanation() {
        RuntimeException failure = assertThrows(RuntimeException.class, () -> run(component("", LABEL, "", """
                <Node Id="loop" Type="Flow.While" condition="true"/>
                <Wire From="go.then" To="loop.exec"/>""")));
        assertTrue(failure.getMessage().contains("'loop'") && failure.getMessage().contains("rounds"), failure.getMessage());
    }

    private static String chain(String... nodes) {
        StringBuilder wires = new StringBuilder("<Wire From=\"go.then\" To=\"" + nodes[0] + ".exec\"/>");
        for (int i = 1; i < nodes.length; i++) {
            wires.append("<Wire From=\"").append(nodes[i - 1]).append(".then\" To=\"").append(nodes[i]).append(".exec\"/>");
        }
        return wires.toString();
    }

    @Test
    void aWidgetReferenceIsReadChangedAndStored() {
        ComponentInstance made = run(component(OUT + "<Param Name=\"Shown\" Type=\"string\"/><Var Name=\"Kept\" Type=\"widget:Label\"/>",
                "<VBox id=\"box\"><Label id=\"label\" text=\"x\"/></VBox>", "", """
                <Node Id="ref" Type="Widget.Reference" Target="label"/>
                <Node Id="keep" Type="Var.Set" Name="Kept"/>
                <Node Id="kept" Type="Var.Get" Name="Kept"/>
                <Node Id="write" Type="Widget.Set" Property="text" value="new"/>
                <Node Id="hide" Type="Widget.Set" Property="visibility" value="hidden"/>
                <Node Id="read" Type="Widget.Get" Property="text"/>
                <Node Id="state" Type="Widget.Get" Property="visibility"/>
                <Node Id="out" Type="Param.Set" Name="Out"/>
                <Node Id="shown" Type="Param.Set" Name="Shown"/>
                <Node Id="box" Type="Widget.Reference" Target="box"/>
                <Node Id="clear" Type="Widget.Clear"/>
                <Wire From="ref.value" To="keep.value"/><Wire From="kept.value" To="write.target"/>
                <Wire From="ref.value" To="hide.target"/><Wire From="ref.value" To="read.target"/>
                <Wire From="ref.value" To="state.target"/><Wire From="box.value" To="clear.target"/>
                <Wire From="read.value" To="out.value"/><Wire From="state.value" To="shown.value"/>"""
                + chain("keep", "write", "hide", "out", "shown", "clear")));
        assertEquals("new", made.get("Out"));
        assertEquals("hidden", made.get("Shown"));
        assertTrue(Xaml.find(made.widget(), "label").isEmpty());
    }

    @Test
    void aShaderParameterIsSetOnTheWidget() {
        ComponentInstance made = run(component("", "<VBox><Box id=\"glow\" backgroundShader=\"mypack:glow\"/></VBox>", "", """
                <Node Id="ref" Type="Widget.Reference" Target="glow"/>
                <Node Id="speed" Type="Widget.SetShaderParameter" Parameter="Speed" ShaderType="float" value="2.5"/>
                <Node Id="offset" Type="Widget.SetShaderParameter" Parameter="Offset" ShaderType="vec2" value="1, 0.5"/>
                <Node Id="tint" Type="Widget.SetShaderParameter" Parameter="Tint" ShaderType="color" value="#FF000080"/>
                <Wire From="ref.value" To="speed.target"/><Wire From="ref.value" To="offset.target"/>
                <Wire From="ref.value" To="tint.target"/>""" + chain("speed", "offset", "tint")));
        var box = (dev.sixik.unigui.widgets.containers.Box) Xaml.find(made.widget(), "glow").orElseThrow();
        assertArrayEquals(new float[]{2.5f}, box.shaderUniforms().values().get("Speed").floats());
        assertArrayEquals(new float[]{1.0f, 0.5f}, box.shaderUniforms().values().get("Offset").floats());
        assertArrayEquals(new float[]{1.0f, 0.0f, 0.0f, 128 / 255.0f}, box.shaderUniforms().values().get("Tint").floats(), 0.001f);
        assertEquals("Set Shader glow.Speed", dev.sixik.unigui.xaml.logic.NodeCatalog.titleOf(dev.sixik.unigui.xaml.component.Contract.empty(), "Widget.SetShaderParameter",
                java.util.Map.of("Target", "glow", "Parameter", "Speed")));
    }

    @Test
    void aRequiredInputWithAFieldTakesWhatTheFieldShows() {
        // Новая нода: поле показывает 0 и пустой текст, атрибутов ещё нет — граф всё равно запускается.
        ComponentInstance made = run(component("", "<VBox><Box id=\"glow\" backgroundShader=\"mypack:glow\"/>"
                + LABEL + "</VBox>", "", """
                <Node Id="ref" Type="Widget.Reference" Target="glow"/>
                <Node Id="label" Type="Widget.Reference" Target="label"/>
                <Node Id="speed" Type="Widget.SetShaderParameter" Parameter="Speed" ShaderType="float"/>
                <Node Id="text" Type="Widget.Set" Property="text"/>
                <Wire From="ref.value" To="speed.target"/><Wire From="label.value" To="text.target"/>""" + chain("speed", "text")));
        var box = (dev.sixik.unigui.widgets.containers.Box) Xaml.find(made.widget(), "glow").orElseThrow();
        assertArrayEquals(new float[]{0.0f}, box.shaderUniforms().values().get("Speed").floats());
        assertEquals("", ((Label) Xaml.find(made.widget(), "label").orElseThrow()).text());
    }

    @Test
    void aWidgetReferenceKnowsItsProperties() {
        String reference = "<Node Id=\"ref\" Type=\"Widget.Reference\" Target=\"label\"/>";
        assertTrue(message(component("", LABEL, "", reference + "<Node Id=\"a\" Type=\"Widget.Set\" Property=\"checked\" value=\"true\"/>"
                + "<Wire From=\"ref.value\" To=\"a.target\"/>")).contains("Label has no property 'checked'"));
        assertTrue(message(component("", LABEL, "", "<Node Id=\"a\" Type=\"Widget.Set\" Property=\"text\" value=\"x\"/>"))
                .contains("target"), "the widget must be connected");
        assertTrue(GraphCompiler.connects("component:Card", "widget"));
        assertFalse(GraphCompiler.connects("widget:Label", "component"));
        assertFalse(GraphCompiler.connects("widget:Label", "widget:Button"));
        assertFalse(GraphCompiler.connects("widget:Label", "string"));
    }

    @Test
    void setVariablesKeepEachValueOnce() {
        ComponentInstance made = run(component("""
                <Param Name="Count" Type="int"/><Param Name="Has" Type="bool"/><Param Name="Common" Type="list:int"/>
                <Var Name="Seen" Type="set:int"/>""", LABEL, "", """
                <Node Id="a" Type="Var.AddItem" Name="Seen" item="1"/>
                <Node Id="b" Type="Var.AddItem" Name="Seen" item="2"/>
                <Node Id="c" Type="Var.AddItem" Name="Seen" item="1"/>
                <Node Id="d" Type="Var.AddItem" Name="Seen" item="3"/>
                <Node Id="e" Type="Var.RemoveItem" Name="Seen" item="2"/>
                <Node Id="get" Type="Var.Get" Name="Seen"/>
                <Node Id="sum" Type="Math.Add" a="1" b="2"/>
                <Node Id="has" Type="Set.Contains"/>
                <Node Id="size" Type="Set.Length"/>
                <Node Id="other" Type="Set.Make" Of="int" Count="2" item0="3" item1="4"/>
                <Node Id="both" Type="Set.Intersection"/>
                <Node Id="list" Type="Set.ToList"/>
                <Node Id="f" Type="Param.Set" Name="Count"/>
                <Node Id="g" Type="Param.Set" Name="Has"/>
                <Node Id="h" Type="Param.Set" Name="Common"/>
                <Wire From="get.value" To="size.set"/><Wire From="size.result" To="f.value"/>
                <Wire From="get.value" To="has.set"/><Wire From="sum.result" To="has.item"/>
                <Wire From="has.result" To="g.value"/>
                <Wire From="get.value" To="both.a"/><Wire From="other.set" To="both.b"/>
                <Wire From="both.result" To="list.set"/><Wire From="list.result" To="h.value"/>"""
                + chain("a", "b", "c", "d", "e", "f", "g", "h")));
        assertEquals(2, made.get("Count"));
        assertEquals(true, made.get("Has"), "a calculated 3.0 is the stored 3");
        assertEquals(List.of(3), made.get("Common"));
    }

    @Test
    void mapVariablesAreFilledFoundAndWalked() {
        ComponentInstance made = run(component(OUT + """
                <Param Name="Price" Type="int"/><Param Name="Missing" Type="bool"/><Param Name="Keys" Type="list:string"/>
                <Var Name="Prices" Type="map:string:int"/><Var Name="Text" Type="string"/>""", LABEL, "", """
                <Node Id="a" Type="Var.AddItem" Name="Prices" key="sword" value="5"/>
                <Node Id="b" Type="Var.AddItem" Name="Prices" key="bow" value="7"/>
                <Node Id="c" Type="Var.AddItem" Name="Prices" key="sword" value="9"/>
                <Node Id="d" Type="Var.AddItem" Name="Prices" key="old" value="1"/>
                <Node Id="e" Type="Var.RemoveItem" Name="Prices" key="old"/>
                <Node Id="get" Type="Var.Get" Name="Prices"/>
                <Node Id="find" Type="Map.Find" key="sword"/>
                <Node Id="none" Type="Map.Find" key="axe"/>
                <Node Id="keys" Type="Map.Keys"/>
                <Node Id="f" Type="Param.Set" Name="Price"/>
                <Node Id="g" Type="Param.Set" Name="Missing"/>
                <Node Id="h" Type="Param.Set" Name="Keys"/>
                <Node Id="not" Type="Logic.Not"/>
                <Wire From="get.value" To="find.map"/><Wire From="find.value" To="f.value"/>
                <Wire From="get.value" To="none.map"/><Wire From="none.found" To="not.value"/>
                <Wire From="not.result" To="g.value"/>
                <Wire From="get.value" To="keys.map"/><Wire From="keys.result" To="h.value"/>
                <Node Id="i" Type="Flow.ForEachMap"/>
                <Node Id="text" Type="Var.Get" Name="Text"/>
                <Node Id="one" Type="Text.Concat"/><Node Id="two" Type="Text.Concat"/>
                <Node Id="set" Type="Var.Set" Name="Text"/>
                <Node Id="done" Type="Param.Set" Name="Out"/>
                <Wire From="get.value" To="i.map"/><Wire From="i.body" To="set.exec"/>
                <Wire From="text.value" To="one.a"/><Wire From="i.key" To="one.b"/>
                <Wire From="one.result" To="two.a"/><Wire From="i.value" To="two.b"/>
                <Wire From="two.result" To="set.value"/>
                <Wire From="i.completed" To="done.exec"/><Wire From="text.value" To="done.value"/>"""
                + chain("a", "b", "c", "d", "e", "f", "g", "h", "i")));
        assertEquals(9, made.get("Price"));
        assertEquals(true, made.get("Missing"));
        assertEquals(List.of("sword", "bow"), made.get("Keys"), "a replaced value keeps its place");
        assertEquals("sword9bow7", made.get("Out"));
    }

    @Test
    void pureMapNodesLeaveTheSourceAlone() {
        ComponentInstance made = run(component("""
                <Param Name="Before" Type="int"/><Param Name="After" Type="map:int:string"/>""", LABEL, "", """
                <Node Id="make" Type="Map.Make" KeyType="int" Of="string" Count="2" key0="1" value0="a" key1="2" value1="b"/>
                <Node Id="add" Type="Map.Add" key="3" value="c"/>
                <Node Id="cut" Type="Map.Remove" key="1"/>
                <Node Id="size" Type="Map.Length"/>
                <Node Id="x" Type="Param.Set" Name="Before"/><Node Id="y" Type="Param.Set" Name="After"/>
                <Wire From="make.map" To="add.map"/><Wire From="add.result" To="cut.map"/>
                <Wire From="make.map" To="size.map"/><Wire From="size.result" To="x.value"/>
                <Wire From="cut.result" To="y.value"/>""" + chain("x", "y")));
        assertEquals(2, made.get("Before"));
        assertEquals(java.util.Map.of(2, "b", 3, "c"), made.get("After"));
        assertTrue(message(component("", LABEL, "", "<Node Id=\"m\" Type=\"Map.Make\" KeyType=\"color\"/>")).contains("key"));
    }

    @Test
    void listVariablesAreChangedInPlaceAndListNodesReturnNewLists() {
        ComponentInstance made = run(component("<Param Name=\"Size\" Type=\"int\"/><Param Name=\"Has\" Type=\"bool\"/>"
                + "<Param Name=\"First\" Type=\"int\"/><Var Name=\"Items\" Type=\"list:int\"/>", LABEL, "", """
                <Node Id="a" Type="Var.AddItem" Name="Items" item="5"/>
                <Node Id="b" Type="Var.AddItem" Name="Items" item="7"/>
                <Node Id="c" Type="Var.RemoveItem" Name="Items" item="5"/>
                <Node Id="items" Type="Var.Get" Name="Items"/>
                <Node Id="more" Type="List.Add" item="9"/>
                <Node Id="size" Type="List.Length"/>
                <Node Id="has" Type="List.Contains" item="5"/>
                <Node Id="first" Type="List.Get" index="0"/>
                <Node Id="s" Type="Param.Set" Name="Size"/>
                <Node Id="h" Type="Param.Set" Name="Has"/>
                <Node Id="f" Type="Param.Set" Name="First"/>
                <Wire From="go.then" To="a.exec"/><Wire From="a.then" To="b.exec"/><Wire From="b.then" To="c.exec"/>
                <Wire From="c.then" To="s.exec"/><Wire From="s.then" To="h.exec"/><Wire From="h.then" To="f.exec"/>
                <Wire From="items.value" To="more.list"/><Wire From="more.result" To="size.list"/>
                <Wire From="items.value" To="has.list"/><Wire From="items.value" To="first.list"/>
                <Wire From="size.result" To="s.value"/><Wire From="has.result" To="h.value"/>
                <Wire From="first.result" To="f.value"/>"""));
        assertEquals(2, made.get("Size"));
        assertEquals(false, made.get("Has"));
        assertEquals(7, made.get("First"));
    }

    @Test
    void theItemPinTakesTheTypeOfTheConnectedList() {
        ComponentDefinition definition = ComponentDefinition.parse("probe", component("<Var Name=\"Items\" Type=\"list:int\"/>",
                LABEL, "", """
                        <Node Id="items" Type="Var.Get" Name="Items"/>
                        <Node Id="bend" Type="Value.Reroute"/>
                        <Node Id="each" Type="Flow.ForEach"/>
                        <Wire From="items.value" To="bend.in"/>
                        <Wire From="bend.out" To="each.list"/>"""));
        var each = definition.graph().nodes().stream().filter(node -> node.id().equals("each")).findFirst().orElseThrow();
        var item = GraphCompiler.shape(definition.contract(), definition.graph(), each).pins().stream()
                .filter(pin -> pin.id().equals("item")).findFirst().orElseThrow();
        assertEquals("int", item.type());
        assertTrue(GraphCompiler.connects("int", "string"));
        assertFalse(GraphCompiler.connects("list:int", "string"));
        assertFalse(GraphCompiler.connects("exec", "any"));
    }

    private static final String FACTORIAL = """
            <Function Name="Factorial" Inputs="n:int" Outputs="value:int" Pure="true">
              <Node Id="in" Type="Function.Entry"/>
              <Node Id="small" Type="Math.Compare" Op="&lt;=" b="1"/>
              <Node Id="if" Type="Flow.Branch"/>
              <Node Id="one" Type="Function.Return" value="1"/>
              <Node Id="less" Type="Math.Subtract" b="1"/>
              <Node Id="again" Type="Function.Call" Name="Factorial"/>
              <Node Id="times" Type="Math.Multiply"/>
              <Node Id="out" Type="Function.Return"/>
              <Wire From="in.then" To="if.exec"/>
              <Wire From="in.n" To="small.a"/>
              <Wire From="small.result" To="if.condition"/>
              <Wire From="if.true" To="one.exec"/>
              <Wire From="if.false" To="out.exec"/>
              <Wire From="in.n" To="less.a"/>
              <Wire From="less.result" To="again.n"/>
              <Wire From="again.value" To="times.a"/>
              <Wire From="in.n" To="times.b"/>
              <Wire From="times.result" To="out.value"/>
            </Function>""";

    @Test
    void aFunctionCallsItselfAndKeepsItsOwnArguments() {
        ComponentInstance made = run(component(OUT, LABEL, FACTORIAL, """
                <Node Id="call" Type="Function.Call" Name="Factorial" n="5"/>
                <Node Id="set" Type="Param.Set" Name="Out"/>
                <Wire From="go.then" To="set.exec"/>
                <Wire From="call.value" To="set.value"/>"""));
        assertEquals("120", made.get("Out"));
    }

    @Test
    void returnLeavesALoopAndLocalVariablesStartOverOnEveryCall() {
        String function = """
                <Function Name="Find" Inputs="limit:int" Outputs="at:int">
                  <Var Name="steps" Type="int" Default="0"/>
                  <Node Id="in" Type="Function.Entry"/>
                  <Node Id="loop" Type="Flow.Repeat" count="100"/>
                  <Node Id="get" Type="Var.Get" Name="steps"/>
                  <Node Id="add" Type="Math.Add" b="1"/>
                  <Node Id="set" Type="Var.Set" Name="steps"/>
                  <Node Id="big" Type="Math.Compare" Op="&gt;="/>
                  <Node Id="if" Type="Flow.Branch"/>
                  <Node Id="out" Type="Function.Return"/>
                  <Wire From="in.then" To="loop.exec"/>
                  <Wire From="loop.body" To="set.exec"/>
                  <Wire From="get.value" To="add.a"/><Wire From="add.result" To="set.value"/>
                  <Wire From="set.then" To="if.exec"/>
                  <Wire From="get.value" To="big.a"/><Wire From="in.limit" To="big.b"/>
                  <Wire From="big.result" To="if.condition"/>
                  <Wire From="if.true" To="out.exec"/>
                  <Wire From="get.value" To="out.at"/>
                </Function>""";
        ComponentInstance made = run(component(OUT, LABEL, function, """
                <Node Id="one" Type="Function.Call" Name="Find" limit="7"/>
                <Node Id="two" Type="Function.Call" Name="Find" limit="3"/>
                <Node Id="text" Type="Text.Concat"/>
                <Node Id="set" Type="Param.Set" Name="Out"/>
                <Wire From="go.then" To="one.exec"/><Wire From="one.then" To="two.exec"/><Wire From="two.then" To="set.exec"/>
                <Wire From="one.at" To="text.a"/><Wire From="two.at" To="text.b"/><Wire From="text.result" To="set.value"/>"""));
        assertEquals("73", made.get("Out"));
    }

    @Test
    void aPropertyBoundToAFunctionFollowsItsResult() {
        String function = """
                <Function Name="Title" Outputs="text:string" Pure="true">
                  <Node Id="in" Type="Function.Entry"/>
                  <Node Id="money" Type="Param.Get" Name="Money"/>
                  <Node Id="text" Type="Text.Concat" b=" coins"/>
                  <Node Id="out" Type="Function.Return"/>
                  <Wire From="in.then" To="out.exec"/>
                  <Wire From="money.value" To="text.a"/><Wire From="text.result" To="out.text"/>
                </Function>""";
        ComponentInstance made = load(component("<Param Name=\"Money\" Type=\"int\" Default=\"3\"/>",
                "<Label id=\"label\" text=\"{Function Title}\"/>", function, ""));
        Label label = (Label) Xaml.find(made.widget(), "label").orElseThrow();
        assertEquals("3 coins", label.text());
        made.set("Money", 8);
        made.advance(0.1f);
        assertEquals("8 coins", label.text());
    }

    @Test
    void functionMistakesAreReportedWithTheFunctionName() {
        assertTrue(message(component("", LABEL, "<Function Name=\"F\"/>", "")).contains("function 'F'"));
        assertTrue(message(component("", LABEL, """
                <Function Name="F"><Node Id="in" Type="Function.Entry"/><Node Id="d" Type="Flow.Delay"/></Function>""", ""))
                .contains("belongs to the event graph"));
        assertTrue(message(component("", LABEL, "", "<Node Id=\"r\" Type=\"Function.Return\"/>"))
                .contains("can only stand in a function"));
        var problems = new DocumentValidator(Schema.builtIns(), null, true).validate(component("",
                "<Label text=\"{Function Factorial}\"/>", FACTORIAL, "")).diagnostics();
        assertTrue(problems.toString().contains("cannot be bound"), problems.toString());
    }

    @Test
    void valuesOfEarlierNodesSurviveADelay() {
        ComponentInstance made = run(component(OUT, LABEL, "", """
                <Node Id="loop" Type="Flow.Repeat" count="1"/>
                <Node Id="wait" Type="Flow.Delay" seconds="1"/>
                <Node Id="set" Type="Param.Set" Name="Out"/>
                <Wire From="go.then" To="loop.exec"/><Wire From="loop.body" To="wait.exec"/>
                <Wire From="wait.then" To="set.exec"/><Wire From="loop.index" To="set.value"/>"""));
        made.advance(1.5f);
        assertEquals("0", made.get("Out"));
    }

    // ------------------------------------------------------------------ проект

    private static Project shop() {
        Project project = Project.create(new PackManifest("shop", "1", "Shop", ""));
        project.createStruct("Item");
        project.session("structs/item.xaml").replaceText("""
                <Struct x:Name="Item" xmlns:x="https://unigui.dev/xaml">
                  <Field Name="title" Type="string"/><Field Name="price" Type="int"/>
                </Struct>""");
        project.createComponent("Card");
        project.session("components/card.xaml").replaceText("""
                <Component x:Name="Card" xmlns:x="https://unigui.dev/xaml">
                  <Component.Contract>
                    <Param Name="Title" Type="string" Default=""/><Event Name="Buy" Direction="Out"/>
                  </Component.Contract>
                  <Button id="buy" text="{Param Title}" onClick="{Raise Buy}"/>
                </Component>""");
        project.createScreen("Shop");
        project.session("screens/Shop.xaml").replaceText("""
                <Component x:Name="Shop" xmlns:x="https://unigui.dev/xaml">
                  <Component.Contract>
                    <Var Name="Items" Type="list:struct:Item"/><Var Name="Money" Type="int" Default="10"/>
                  </Component.Contract>
                  <VBox><Label id="money" text="{Var Money}"/><VBox id="cards"/></VBox>
                  <Component.Graph>
                    <Node Id="start" Type="Event.Construct"/>
                    <Node Id="sword" Type="Struct.Make" Struct="Item" title="Sword" price="4"/>
                    <Node Id="shield" Type="Struct.Make" Struct="Item" title="Shield" price="5"/>
                    <Node Id="list" Type="List.Make" Of="struct:Item" Count="2"/>
                    <Node Id="each" Type="Flow.ForEach"/>
                    <Node Id="open" Type="Struct.Break" Struct="Item"/>
                    <Node Id="card" Type="Component.Create" Component="Card"/>
                    <Node Id="put" Type="Widget.AddChild" Target="cards"/>
                    <Node Id="bind" Type="Dispatcher.Bind" Event="Buy" Handler="OnBuy"/>
                    <Node Id="buy" Type="Event.Custom" Name="OnBuy" Args="item:struct:Item"/>
                    <Node Id="bought" Type="Struct.Break" Struct="Item"/>
                    <Node Id="money" Type="Var.Get" Name="Money"/>
                    <Node Id="left" Type="Math.Subtract"/>
                    <Node Id="pay" Type="Var.Set" Name="Money"/>
                    <Node Id="sold" Type="Component.Set" Name="Title" value="sold"/>
                    <Wire From="start.then" To="each.exec"/>
                    <Wire From="sword.value" To="list.item0"/><Wire From="shield.value" To="list.item1"/>
                    <Wire From="list.list" To="each.list"/><Wire From="each.item" To="open.value"/>
                    <Wire From="each.body" To="card.exec"/><Wire From="open.title" To="card.Title"/>
                    <Wire From="card.then" To="put.exec"/><Wire From="card.instance" To="put.child"/>
                    <Wire From="put.then" To="bind.exec"/><Wire From="card.instance" To="bind.target"/>
                    <Wire From="each.item" To="bind.item"/>
                    <Wire From="buy.then" To="pay.exec"/><Wire From="buy.item" To="bought.value"/>
                    <Wire From="money.value" To="left.a"/><Wire From="bought.price" To="left.b"/>
                    <Wire From="left.result" To="pay.value"/>
                    <Wire From="pay.then" To="sold.exec"/><Wire From="buy.sender" To="sold.target"/>
                  </Component.Graph>
                </Component>""");
        return project;
    }

    @Test
    void cardsCreatedInALoopRememberTheirOwnItem() {
        Project project = shop();
        EditorSession session = project.session("screens/Shop.xaml");
        assertEquals(List.of(), session.allDiagnostics());
        ComponentPreview preview = new ComponentPreview(project.schema(), null);
        var shown = preview.show(session.document());
        assertTrue(shown.shown(), shown.message());
        Widget root = preview.host().orElseThrow();
        ChildContainer cards = (ChildContainer) Xaml.find(root, "cards").orElseThrow();
        assertEquals(2, cards.children().size());
        Button second = (Button) Xaml.find(cards.children().get(1), "buy").orElseThrow();
        assertEquals("Shield", second.text());
        second.click();
        assertEquals("5", ((Label) Xaml.find(root, "money").orElseThrow()).text());
        assertEquals("sold", second.text());
        assertTrue(Structs.find("Item").isEmpty(), "структура проекта не должна попадать в общий реестр");
        preview.close();
    }

    @Test
    void renamingTheCardUpdatesTheGraphThatCreatesIt() {
        Project project = shop();
        assertEquals("", project.rename("components/card.xaml", "Offer"));
        EditorSession session = project.session("screens/Shop.xaml");
        assertTrue(session.text().contains("Component=\"Offer\""), session.text());
        assertEquals(List.of(), session.allDiagnostics());
        assertFalse(project.usages("components/offer.xaml").isEmpty());
    }

    @Test
    void theInstalledProjectWorksTheSameWay() {
        Project project = shop();
        try (var installed = project.install().requireClean()) {
            assertEquals(List.of(), installed.problems());
            Widget root = Xaml.loadScreen(project.text("screens/Shop.xaml").orElseThrow()).root();
            assertEquals(2, ((ChildContainer) Xaml.find(root, "cards").orElseThrow()).children().size());
        }
    }
}

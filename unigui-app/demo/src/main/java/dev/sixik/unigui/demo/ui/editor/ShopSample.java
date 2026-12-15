package dev.sixik.unigui.demo.ui.editor;

/**
 * Магазин из демо редактора. Собран в редакторе мышью, без правки разметки: товары лежат в структуре, карточка товара —
 * отдельный виджет, есть поиск по имени, а кнопка покупки меняет баланс и выключается, когда денег не хватает.
 */
public final class ShopSample {
    /** Структура товара. */
    public static final String ITEM = """
            <Struct xmlns:x="https://unigui.dev/xaml" x:Name="Item">
                <Field Name="title" Type="string"/>
                <Field Name="price" Type="int"/>
            </Struct>
            """;

    /** Карточка товара: показывает имя и цену, о покупке сообщает событием. */
    public static final String CARD = """
            <Component xmlns:x="https://unigui.dev/xaml" x:Name="ItemCard">
                <Component.Contract>
                    <Param Name="Title" Type="string" Default="Item"/>
                    <Param Name="Price" Type="int" Default="10"/>
                    <Param Name="Affordable" Type="bool"/>
                    <Event Name="Buy" Direction="Out"/>
                </Component.Contract>
                <Component.Functions>
                    <Function Name="GetPriceText" Pure="true" Outputs="value:string">
                        <Node Id="entry" Type="Function.Entry" X="0" Y="0"/>
                        <Node Id="result" Type="Function.Return" X="360" Y="0"/>
                        <Wire From="entry.then" To="result.exec"/>
                        <Node Id="Param_Get_1" Type="Param.Get" Name="Price" X="0" Y="120"/>
                        <Node Id="Text_Concat_1" Type="Text.Concat" X="180" Y="120" b=" coins"/>
                        <Wire From="Param_Get_1.value" To="Text_Concat_1.a"/>
                        <Wire From="Text_Concat_1.result" To="result.value"/>
                    </Function>
                </Component.Functions>
                <VBox id="root">
                    <HBox spacing="8" alignItems="center" padding="4">
                        <Label id="title" flexGrow="1" text="{Param Title}"/>
                        <Label id="price" text="{Function GetPriceText}"/>
                        <Button id="buy" text="Buy" enabled="{Param Affordable}" onClick="{Raise Buy}"/>
                    </HBox>
                </VBox>
            </Component>
            """;

    /** Экран магазина: список, поиск и баланс. */
    public static final String SHOP = """
            <Component xmlns:x="https://unigui.dev/xaml" x:Name="Shop">
                <Component.Contract>
                    <Var Name="Balance" Type="int" Default="100"/>
                    <Var Name="Items" Type="list:struct:Item"/>
                    <Event Name="SearchTextChanged" Direction="Out" Args="text:string"/>
                </Component.Contract>
                <Component.Functions>
                    <Function Name="GetBalanceText" Pure="true" Outputs="value:string">
                        <Node Id="entry" Type="Function.Entry" X="0" Y="0"/>
                        <Node Id="result" Type="Function.Return" X="360" Y="0"/>
                        <Wire From="entry.then" To="result.exec"/>
                        <Node Id="Var_Get_1" Type="Var.Get" Name="Balance" X="0" Y="120"/>
                        <Node Id="Text_Concat_1" Type="Text.Concat" X="180" Y="120" b=" coins"/>
                        <Wire From="Var_Get_1.value" To="Text_Concat_1.a"/>
                        <Wire From="Text_Concat_1.result" To="result.value"/>
                    </Function>
                    <Function Name="Matches" Pure="true" Inputs="title:string" Outputs="shown:bool">
                        <Node Id="entry" Type="Function.Entry" X="0" Y="0"/>
                        <Node Id="result" Type="Function.Return" X="360" Y="0"/>
                        <Wire From="entry.then" To="result.exec"/>
                        <Node Id="Text_Contains_1" Type="Text.Contains" X="180" Y="100"/>
                        <Wire From="entry.title" To="Text_Contains_1.text"/>
                        <Node Id="Widget_Reference_1" Type="Widget.Reference" Target="search" X="-190" Y="160"/>
                        <Node Id="Widget_Get_1" Type="Widget.Get" Property="text" X="0" Y="160"/>
                        <Wire From="Widget_Reference_1.value" To="Widget_Get_1.target"/>
                        <Wire From="Widget_Get_1.value" To="Text_Contains_1.part"/>
                        <Wire From="Text_Contains_1.result" To="result.shown"/>
                    </Function>
                </Component.Functions>
                <Component.Graph>
                    <Comment Id="fill" Text="Goods of the shop" X="-20" Y="-50" Width="960" Height="600"/>
                    <Comment Id="refresh" Text="Show a card for every item that matches the search" X="-20" Y="590" Width="1900" Height="470"/>
                    <Comment Id="buying" Text="Pay for the item and show the list again" X="-20" Y="1110" Width="1160" Height="390"/>
                    <Comment Id="searching" Text="Search" X="-20" Y="1530" Width="520" Height="180"/>
                    <Node Id="Event_Custom_1" Type="Event.Custom" Name="Refresh" X="0" Y="640"/>
                    <Node Id="Widget_Clear_1" Type="Widget.Clear" X="220" Y="640"/>
                    <Node Id="Flow_ForEach_1" Type="Flow.ForEach" X="470" Y="640"/>
                    <Node Id="Var_Get_1" Type="Var.Get" Name="Items" X="220" Y="760"/>
                    <Node Id="Struct_Break_1" Type="Struct.Break" Struct="Item" X="700" Y="800"/>
                    <Node Id="Function_Call_1" Type="Function.Call" Name="Matches" X="930" Y="760"/>
                    <Node Id="Flow_Branch_1" Type="Flow.Branch" X="930" Y="640"/>
                    <Node Id="Component_Create_1" Type="Component.Create" Component="ItemCard" X="1170" Y="640"/>
                    <Node Id="Var_Get_2" Type="Var.Get" Name="Balance" X="700" Y="940"/>
                    <Node Id="Math_Compare_1" Type="Math.Compare" Op=">=" X="930" Y="880"/>
                    <Node Id="Widget_Reference_1" Type="Widget.Reference" Target="cards" X="0" Y="760"/>
                    <Node Id="Widget_Reference_2" Type="Widget.Reference" Target="cards" X="1170" Y="880"/>
                    <Node Id="Widget_AddChild_1" Type="Widget.AddChild" X="1410" Y="640"/>
                    <Node Id="Event_Custom_2" Type="Event.Custom" Name="OnBuy" X="0" Y="1160" Args="item:struct:Item"/>
                    <Node Id="Dispatcher_Bind_1" Type="Dispatcher.Bind" Event="Buy" Handler="OnBuy" X="1660" Y="640"/>
                    <Node Id="Var_Set_1" Type="Var.Set" Name="Balance" X="700" Y="1160"/>
                    <Node Id="Struct_Break_2" Type="Struct.Break" Struct="Item" X="220" Y="1260"/>
                    <Node Id="Var_Get_3" Type="Var.Get" Name="Balance" X="220" Y="1380"/>
                    <Node Id="Math_Subtract_1" Type="Math.Subtract" X="450" Y="1290"/>
                    <Node Id="Event_Call_1" Type="Event.Call" Name="Refresh" X="930" Y="1160"/>
                    <Node Id="Event_Construct_1" Type="Event.Construct" X="0" Y="0"/>
                    <Node Id="Var_Set_2" Type="Var.Set" Name="Items" X="500" Y="0"/>
                    <Node Id="Event_Call_2" Type="Event.Call" Name="Refresh" X="730" Y="0"/>
                    <Node Id="List_Make_1" Type="List.Make" Of="struct:Item" Count="3" X="250" Y="150"/>
                    <Node Id="Struct_Make_1" Type="Struct.Make" Struct="Item" X="0" Y="110" title="Iron Sword" price="60"/>
                    <Node Id="Struct_Make_2" Type="Struct.Make" Struct="Item" X="0" Y="250" title="Wooden Sword" price="15"/>
                    <Node Id="Struct_Make_3" Type="Struct.Make" Struct="Item" X="0" Y="390" title="Shield" price="45"/>
                    <Node Id="Event_SearchTextChanged_1" Type="Event.SearchTextChanged" X="0" Y="1580"/>
                    <Node Id="Event_Call_3" Type="Event.Call" Name="Refresh" X="260" Y="1580"/>
                    <Wire From="Event_Custom_1.then" To="Widget_Clear_1.exec"/>
                    <Wire From="Widget_Reference_1.value" To="Widget_Clear_1.target"/>
                    <Wire From="Widget_Reference_2.value" To="Widget_AddChild_1.target"/>
                    <Wire From="Widget_Clear_1.then" To="Flow_ForEach_1.exec"/>
                    <Wire From="Var_Get_1.value" To="Flow_ForEach_1.list"/>
                    <Wire From="Flow_ForEach_1.item" To="Struct_Break_1.value"/>
                    <Wire From="Struct_Break_1.title" To="Function_Call_1.title"/>
                    <Wire From="Flow_ForEach_1.body" To="Flow_Branch_1.exec"/>
                    <Wire From="Function_Call_1.shown" To="Flow_Branch_1.condition"/>
                    <Wire From="Flow_Branch_1.true" To="Component_Create_1.exec"/>
                    <Wire From="Struct_Break_1.title" To="Component_Create_1.Title"/>
                    <Wire From="Struct_Break_1.price" To="Component_Create_1.Price"/>
                    <Wire From="Var_Get_2.value" To="Math_Compare_1.a"/>
                    <Wire From="Struct_Break_1.price" To="Math_Compare_1.b"/>
                    <Wire From="Math_Compare_1.result" To="Component_Create_1.Affordable"/>
                    <Wire From="Component_Create_1.then" To="Widget_AddChild_1.exec"/>
                    <Wire From="Component_Create_1.instance" To="Widget_AddChild_1.child"/>
                    <Wire From="Component_Create_1.instance" To="Dispatcher_Bind_1.target"/>
                    <Wire From="Widget_AddChild_1.then" To="Dispatcher_Bind_1.exec"/>
                    <Wire From="Flow_ForEach_1.item" To="Dispatcher_Bind_1.item"/>
                    <Wire From="Event_Custom_2.then" To="Var_Set_1.exec"/>
                    <Wire From="Event_Custom_2.item" To="Struct_Break_2.value"/>
                    <Wire From="Var_Get_3.value" To="Math_Subtract_1.a"/>
                    <Wire From="Struct_Break_2.price" To="Math_Subtract_1.b"/>
                    <Wire From="Math_Subtract_1.result" To="Var_Set_1.value"/>
                    <Wire From="Var_Set_1.then" To="Event_Call_1.exec"/>
                    <Wire From="Event_Construct_1.then" To="Var_Set_2.exec"/>
                    <Wire From="Var_Set_2.then" To="Event_Call_2.exec"/>
                    <Wire From="Struct_Make_1.value" To="List_Make_1.item0"/>
                    <Wire From="Struct_Make_2.value" To="List_Make_1.item1"/>
                    <Wire From="Struct_Make_3.value" To="List_Make_1.item2"/>
                    <Wire From="List_Make_1.list" To="Var_Set_2.value"/>
                    <Wire From="Event_SearchTextChanged_1.then" To="Event_Call_3.exec"/>
                </Component.Graph>
                <VBox id="root" spacing="6" padding="10">
                    <HBox spacing="8" alignItems="center">
                        <TextField
                            id="search"
                            placeholder="Search"
                            width="160"
                            onTextChanged="{Raise SearchTextChanged}"/>
                        <Label id="balance" text="{Function GetBalanceText}"/>
                    </HBox>
                    <VBox id="cards" spacing="4"/>
                </VBox>
            </Component>
            """;

    private ShopSample() {
    }
}

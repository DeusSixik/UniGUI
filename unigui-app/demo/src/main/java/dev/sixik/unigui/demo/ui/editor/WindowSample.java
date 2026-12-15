package dev.sixik.unigui.demo.ui.editor;

/**
 * Окно с анимациями из демо редактора. Собрано в редакторе записью ключей, без правки разметки: окно проявляется при
 * открытии и уходит назад при закрытии, а кнопки отвечают на наведение.
 */
public final class WindowSample {
    /** Экран с окном. */
    public static final String WINDOW = """
            <Component xmlns:x="https://unigui.dev/xaml" x:Name="Window">
                <Component.Animations>
                    <Animation Name="Appear">
                        <Track Target="window" Property="opacity">
                            <Key Time="0" Value="0"/>
                            <Key Time="0.25" Value="1" Easing="cubic-out"/>
                        </Track>
                        <Track Target="window" Property="scale">
                            <Key Time="0" Value="0.8"/>
                            <Key Time="0.35" Value="1" Easing="back-out"/>
                        </Track>
                        <Track Target="title" Property="opacity">
                            <Key Time="0" Value="0"/>
                            <Key Time="0.2" Value="0"/>
                            <Key Time="0.5" Value="1"/>
                        </Track>
                        <Track Target="title" Property="y">
                            <Key Time="0.2" Value="8"/>
                            <Key Time="0.5" Value="0" Easing="cubic-out"/>
                        </Track>
                    </Animation>
                    <Animation Name="Hover">
                        <Track Target="open" Property="scale">
                            <Key Time="0" Value="1"/>
                            <Key Time="0.12" Value="1.08" Easing="cubic-out"/>
                        </Track>
                    </Animation>
                </Component.Animations>
                <Component.Graph>
                    <Comment Id="opening" Text="The window appears on start and on Open" X="-20" Y="-50" Width="520" Height="300"/>
                    <Comment Id="closing" Text="Close plays the same animation backwards" X="-20" Y="290" Width="980" Height="330"/>
                    <Comment Id="hover" Text="The button reacts to the cursor" X="-20" Y="660" Width="520" Height="300"/>
                    <Node Id="Event_Construct_1" Type="Event.Construct" X="0" Y="0"/>
                    <Node Id="Event_OpenClick_1" Type="Event.OpenClick" X="0" Y="120"/>
                    <Node Id="Animation_Play_1" Type="Animation.Play" Name="Appear" X="260" Y="0"/>
                    <Node Id="Event_CloseClick_1" Type="Event.CloseClick" X="0" Y="340"/>
                    <Node Id="Animation_Reverse_1" Type="Animation.Reverse" Name="Appear" speed="1.5" X="260" Y="340"/>
                    <Node Id="Animation_Finished_1" Type="Animation.Finished" Name="Appear" X="0" Y="480"/>
                    <Node Id="Flow_Branch_1" Type="Flow.Branch" X="260" Y="480"/>
                    <Node
                        Id="Widget_Set_1"
                        Type="Widget.Set"
                        Property="text"
                        value="Opened again"
                        X="500"
                        Y="480"/>
                    <Node Id="Widget_Reference_1" Type="Widget.Reference" Target="title" X="260" Y="590"/>
                    <Node Id="Event_OpenHovered_1" Type="Event.OpenHovered" X="0" Y="710"/>
                    <Node Id="Animation_Play_2" Type="Animation.Play" Name="Hover" X="260" Y="710"/>
                    <Node Id="Event_OpenUnhovered_1" Type="Event.OpenUnhovered" X="0" Y="840"/>
                    <Node Id="Animation_Reverse_2" Type="Animation.Reverse" Name="Hover" X="260" Y="840"/>
                    <Wire From="Event_Construct_1.then" To="Animation_Play_1.exec"/>
                    <Wire From="Event_OpenClick_1.then" To="Animation_Play_1.exec"/>
                    <Wire From="Event_CloseClick_1.then" To="Animation_Reverse_1.exec"/>
                    <Wire From="Animation_Finished_1.then" To="Flow_Branch_1.exec"/>
                    <Wire From="Animation_Finished_1.reversed" To="Flow_Branch_1.condition"/>
                    <Wire From="Flow_Branch_1.true" To="Widget_Set_1.exec"/>
                    <Wire From="Widget_Reference_1.value" To="Widget_Set_1.target"/>
                    <Wire From="Event_OpenHovered_1.then" To="Animation_Play_2.exec"/>
                    <Wire From="Event_OpenUnhovered_1.then" To="Animation_Reverse_2.exec"/>
                </Component.Graph>
                <Component.Contract>
                    <Event Name="OpenClick" Direction="Out"/>
                    <Event Name="CloseClick" Direction="Out"/>
                    <Event Name="OpenHovered" Direction="Out"/>
                    <Event Name="OpenUnhovered" Direction="Out"/>
                </Component.Contract>
                <VBox id="root" spacing="12" padding="16" alignItems="center">
                    <Button
                        id="open"
                        text="Open"
                        width="120"
                        transformOrigin="center"
                        onClick="{Raise OpenClick}"
                        onHovered="{Raise OpenHovered}"
                        onUnhovered="{Raise OpenUnhovered}"/>
                    <Box id="window" width="240" transformOrigin="center" padding="12" background="#2B2D33FF">
                        <VBox spacing="8">
                            <Label id="title" text="A window that fades in"/>
                            <Label text="Press Close and it plays backwards."/>
                            <Button id="close" text="Close" onClick="{Raise CloseClick}"/>
                        </VBox>
                    </Box>
                </VBox>
            </Component>
            """;

    private WindowSample() {
    }
}

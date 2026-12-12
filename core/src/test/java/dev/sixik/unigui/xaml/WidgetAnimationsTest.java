package dev.sixik.unigui.xaml;

import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.xaml.animation.AnimationDefinition;
import dev.sixik.unigui.xaml.animation.AnimationEdits;
import dev.sixik.unigui.xaml.animation.AnimationTracks;
import dev.sixik.unigui.xaml.animation.Curves;
import dev.sixik.unigui.xaml.animation.WidgetAnimations;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.component.Renames;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.Hierarchy;
import dev.sixik.unigui.xaml.load.DocumentValidator;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.logic.NodeCatalog;
import dev.sixik.unigui.xaml.preview.ComponentPreview;
import dev.sixik.unigui.xaml.schema.LoadContext;
import dev.sixik.unigui.xaml.schema.Schema;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Анимации виджета: запись в документе, проигрывание, ноды графа, правки и переименования.
 */
class WidgetAnimationsTest {
    private static final String WINDOW = """
            <Component Name="Window">
                <Component.Contract>
                    <Event Name="Open" Direction="In"/>
                    <Event Name="Close" Direction="In"/>
                    <Event Name="Closed"/>
                </Component.Contract>
                <Component.Animations>
                    <Animation Name="Appear">
                        <Track Target="panel" Property="opacity">
                            <Key Time="0" Value="0"/>
                            <Key Time="1" Value="1"/>
                        </Track>
                        <Track Target="title" Property="color">
                            <Key Time="0" Value="#000000FF"/>
                            <Key Time="1" Value="#FFFFFFFF"/>
                        </Track>
                        <Track Target="title" Property="text">
                            <Key Time="0" Value="Opening"/>
                            <Key Time="0.5" Value="Ready"/>
                        </Track>
                        <Track Target="panel" Property="width">
                            <Key Time="0" Value="100"/>
                            <Key Time="0.5" Value="300" Easing="step"/>
                        </Track>
                    </Animation>
                </Component.Animations>
                <Component.Graph>
                    <Node Id="open" Type="Event.Open"/>
                    <Node Id="play" Type="Animation.Play" Name="Appear"/>
                    <Wire From="open.then" To="play.exec"/>
                    <Node Id="close" Type="Event.Close"/>
                    <Node Id="back" Type="Animation.Reverse" Name="Appear" speed="2"/>
                    <Wire From="close.then" To="back.exec"/>
                    <Node Id="done" Type="Animation.Finished" Name="Appear"/>
                    <Node Id="if" Type="Flow.Branch"/>
                    <Node Id="closed" Type="Raise.Closed"/>
                    <Wire From="done.then" To="if.exec"/>
                    <Wire From="done.reversed" To="if.condition"/>
                    <Wire From="if.true" To="closed.exec"/>
                </Component.Graph>
                <VBox id="panel">
                    <Label id="title" text="Shop"/>
                </VBox>
            </Component>
            """;

    private static ComponentPreview shown(String xaml) {
        ComponentPreview preview = new ComponentPreview(Schema.builtIns(), LoadOptions.DEFAULT);
        var result = preview.show(XamlFormat.INSTANCE.read(xaml));
        assertTrue(result.shown(), result.message());
        return preview;
    }

    private static WidgetBase widget(ComponentPreview preview, String id) {
        return (WidgetBase) Xaml.find(preview.root().orElseThrow(), id).orElseThrow();
    }

    private static String problems(String xaml) {
        return new DocumentValidator(Schema.builtIns()).validate(xaml).diagnostics().toString();
    }

    @Test
    void theWindowAppearsAndLeavesFromTheGraph() {
        ComponentPreview preview = shown(WINDOW);
        WidgetBase panel = widget(preview, "panel");
        assertEquals(1.0f, panel.opacity(), "анимация не меняет виджет, пока её не запустили");

        preview.send("Open", null);
        assertEquals(0.0f, panel.opacity(), "первый кадр виден сразу");
        preview.advance(0.25f);
        assertEquals(0.25f, panel.opacity(), 0.001f);
        var title = (dev.sixik.unigui.widgets.display.Label) widget(preview, "title");
        assertEquals(0.25f, title.color().r(), 0.01f);
        assertEquals("Opening", title.text());
        assertEquals(100.0f, panel.layoutStyle().width().value());
        preview.advance(0.25f);
        assertEquals("Ready", title.text(), "не число меняется в момент ключа");
        assertEquals(300.0f, panel.layoutStyle().width().value());
        preview.advance(5.0f);
        assertEquals(1.0f, panel.opacity());
        assertEquals(List.of(), preview.events(), "вперёд окно не закрывается");

        preview.send("Close", null);
        preview.advance(0.25f);
        assertEquals(0.5f, panel.opacity(), 0.001f, "вдвое быстрее");
        preview.advance(0.3f);
        assertEquals(0.0f, panel.opacity());
        assertEquals(List.of("Closed"), preview.events());
    }

    @Test
    void theDirectionTurnsHalfway() {
        ComponentPreview preview = shown(WINDOW);
        WidgetAnimations animations = preview.host().orElseThrow().instance().animations();
        WidgetBase panel = widget(preview, "panel");
        List<Boolean> finished = new ArrayList<>();
        animations.onFinished("Appear", finished::add);
        animations.play("Appear");
        animations.advance(0.6f);
        animations.reverse("Appear", 1.0f);
        assertEquals(0.6f, panel.opacity(), 0.001f, "разворот не прыгает в конец");
        animations.advance(0.2f);
        animations.play("Appear");
        assertEquals(0.4f, panel.opacity(), 0.001f, "и обратно — с того же места");
        animations.advance(1.0f);
        assertEquals(List.of(false), finished);
        animations.play("Appear");
        assertEquals(0.0f, panel.opacity(), "законченная анимация играет с начала");
        animations.advance(0.3f);
        animations.stop("Appear");
        animations.advance(1.0f);
        assertEquals(0.3f, panel.opacity(), 0.001f);
        assertEquals(List.of(false), finished, "остановка — не конец");
    }

    @Test
    void loopsAreCountedAndZeroMeansForever() {
        ComponentPreview preview = shown(WINDOW);
        WidgetAnimations animations = preview.host().orElseThrow().instance().animations();
        List<Boolean> finished = new ArrayList<>();
        animations.onFinished("Appear", finished::add);
        animations.play("Appear", 1.0f, 2);
        animations.advance(1.25f);
        assertEquals(0.25f, animations.time("Appear"), 0.001f);
        assertTrue(finished.isEmpty());
        animations.advance(0.8f);
        assertEquals(List.of(false), finished);
        assertEquals(1.0f, widget(preview, "panel").opacity());

        animations.play("Appear", 1.0f, 0);
        animations.advance(10.5f);
        assertTrue(animations.playing("Appear"));
        assertEquals(0.5f, animations.time("Appear"), 0.001f);
    }

    @Test
    void aHeldFrameDoesNotListenToTheGraph() {
        ComponentPreview preview = shown(WINDOW);
        WidgetAnimations animations = preview.host().orElseThrow().instance().animations();
        animations.hold("Appear", 0.5f);
        preview.send("Open", null);
        preview.advance(0.4f);
        assertEquals(0.5f, widget(preview, "panel").opacity(), 0.001f);
    }

    @Test
    void problemsOfTracksAreReported() {
        assertEquals("[]", problems(WINDOW));
        assertTrue(problems(WINDOW.replace("Target=\"title\" Property=\"text\"", "Target=\"gone\" Property=\"text\""))
                .contains("refers to widget 'gone'"));
        assertTrue(problems(WINDOW.replace("Property=\"opacity\"", "Property=\"speed\"")).contains("no property 'speed'"));
        assertTrue(problems(WINDOW.replace("Time=\"1\" Value=\"1\"", "Time=\"1\" Value=\"lots\""))
                .contains("'lots' is not a valid value of panel.opacity"));
        assertTrue(problems(WINDOW.replace("Easing=\"step\"", "Easing=\"bouncy\"")).contains("Unknown easing 'bouncy'"));
        assertTrue(problems(WINDOW.replace("Type=\"Animation.Play\" Name=\"Appear\"", "Type=\"Animation.Play\" Name=\"Gone\""))
                .contains("refers to animation 'Gone'"));
        assertTrue(problems(WINDOW.replace("Time=\"1\" Value=\"1\"", "Time=\"0\" Value=\"1\"")).contains("two keys"));
    }

    @Test
    void aBrokenTrackDoesNotStopTheOthers() {
        ComponentPreview preview = shown(WINDOW.replace("Target=\"title\" Property=\"text\"", "Target=\"gone\" Property=\"text\""));
        preview.send("Open", null);
        preview.advance(0.5f);
        assertEquals(0.5f, widget(preview, "panel").opacity(), 0.001f);
    }

    @Test
    void curvesAreNamedOrWrittenAsBezier() {
        assertEquals(1.0f, Curves.parse("cubic-bezier(0.2, 0, 0, 1)").apply(1.0f));
        assertTrue(Curves.parse("back-out").apply(0.6f) > 1.0f, "выброс за край");
        for (String name : Curves.names()) Curves.parse(name);
        assertThrows(IllegalArgumentException.class, () -> Curves.parse("cubic-bezier(1, 2)"));
    }

    @Test
    void keysAreEditedAndUndone() {
        EditorSession session = EditorSession.create("""
                <Component Name="Card"><VBox id="panel" opacity="1"/></Component>
                """);
        UiNode root = session.document().root();
        assertTrue(session.apply(AnimationEdits.add(root, AnimationEdits.freshName(root, "Animation"))));
        assertTrue(session.apply(AnimationEdits.setKey(root, "Animation1", "panel", "opacity", 0.5f, "1")));
        assertTrue(session.apply(AnimationEdits.setKey(root, "Animation1", "panel", "opacity", 0.0f, "0")));
        int before = session.undoCount();
        assertTrue(session.apply(AnimationEdits.setKey(root, "Animation1", "panel", "opacity", 0.25f, "0.")));
        assertTrue(session.apply(AnimationEdits.setKey(root, "Animation1", "panel", "opacity", 0.25f, "0.9")));
        assertEquals(before + 1, session.undoCount(), "набор значения — один шаг отмены");
        AnimationDefinition animation = AnimationEdits.find(root, "Animation1").orElseThrow();
        assertEquals(List.of(0.0f, 0.25f, 0.5f),
                animation.tracks().get(0).keys().stream().map(AnimationDefinition.Key::time).toList());
        assertTrue(session.text().indexOf("Time=\"0.25\"") > session.text().indexOf("Time=\"0\""), session.text());

        assertTrue(session.apply(AnimationEdits.moveKey(root, "Animation1", "panel", "opacity", 0.25f, 0.5f)));
        assertTrue(session.apply(AnimationEdits.setEasing(root, "Animation1", "panel", "opacity", 0.5f, "cubic-out")));
        AnimationDefinition.Track track = AnimationEdits.find(root, "Animation1").orElseThrow().tracks().get(0);
        assertEquals(2, track.keys().size(), "ключ на новом месте заменяется");
        assertEquals("0.9", track.keys().get(1).value());
        assertEquals("cubic-out", track.keys().get(1).easing());
        assertFalse(session.apply(AnimationEdits.setEasing(root, "Animation1", "panel", "opacity", 0.5f, "bouncy")));

        assertTrue(session.apply(AnimationEdits.removeKey(root, "Animation1", "panel", "opacity", 0.0f)));
        assertTrue(session.apply(AnimationEdits.removeKey(root, "Animation1", "panel", "opacity", 0.5f)));
        assertTrue(AnimationEdits.find(root, "Animation1").orElseThrow().tracks().isEmpty());
        while (session.undo()) { }
        assertFalse(session.text().contains("Animation"), session.text());
    }

    @Test
    void renamesFollowTheGraphAndTheTracks() {
        EditorSession session = EditorSession.create(WINDOW);
        UiNode root = session.document().root();
        assertTrue(Renames.animation(session, "Appear", "Show"));
        assertFalse(session.text().contains("Appear"), session.text());
        assertTrue(session.allDiagnostics().isEmpty(), session.allDiagnostics().toString());
        UiNode title = dev.sixik.unigui.xaml.component.WidgetVariables.find(root, "title").orElseThrow();
        assertTrue(Renames.widget(session, title, "caption"));
        assertTrue(session.allDiagnostics().isEmpty(), session.allDiagnostics().toString());
        assertEquals(2, AnimationEdits.find(root, "Show").orElseThrow().tracks().stream()
                .filter(track -> track.target().equals("caption")).count());
        assertEquals(List.of("Show"), AnimationEdits.using(root, List.of("caption")));
        assertTrue(session.apply(AnimationEdits.removeTracks(root, List.of("caption"))));
        assertEquals(List.of(), AnimationEdits.using(root, List.of("caption")));
    }

    @Test
    void theValueBetweenKeysIsWrittenLikeTheProperty() {
        UiNode root = XamlFormat.INSTANCE.read(WINDOW).root();
        AnimationDefinition animation = AnimationEdits.find(root, "Appear").orElseThrow();
        List<String> middle = new ArrayList<>();
        for (AnimationDefinition.Track track : animation.tracks()) {
            var property = AnimationTracks.property(root.children().get(0), Schema.builtIns(), track).orElseThrow();
            middle.add(AnimationTracks.textAt(track, property, 0.25f, LoadContext.DEFAULT).orElseThrow());
        }
        assertEquals(List.of("0.25", "#404040FF", "Opening", "100"), middle);
    }

    @Test
    void thePaletteAndTheTreeKnowAnimations() {
        var document = XamlFormat.INSTANCE.read(WINDOW);
        assertFalse(Hierarchy.rows(document, Schema.builtIns()).toString().contains("Track"));
        var contract = dev.sixik.unigui.xaml.component.ComponentDefinition.parse("w", document).contract();
        List<String> titles = NodeCatalog.entries(contract).stream().filter(entry -> entry.category().equals("Animations"))
                .map(NodeCatalog.Entry::title).toList();
        assertEquals(List.of("Play Appear", "Play Appear backwards", "Stop Appear", "Is Appear playing",
                "On Appear finished"), titles);
    }

    @Test
    void aButtonAnswersToThePointer() {
        ComponentPreview preview = shown("""
                <Component Name="B">
                    <Component.Contract><Event Name="Over"/><Event Name="Out"/></Component.Contract>
                    <Button id="buy" text="Buy" onHovered="{Raise Over}" onUnhovered="{Raise Out}" transformOrigin="center"/>
                </Component>
                """);
        WidgetBase button = widget(preview, "buy");
        assertEquals(dev.sixik.unigui.api.animation.TransformOrigin.CENTER, button.transformOrigin());
        button.handle(new dev.sixik.unigui.api.event.PointerEnteredEvent(button, 1, 1, 1, 1, 0));
        button.handle(new dev.sixik.unigui.api.event.PointerExitedEvent(button, 1, 1, 1, 1, 0));
        assertEquals(List.of("Over", "Out"), preview.events());
    }
}

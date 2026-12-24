package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.FramePhase;
import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.EdgeInsets;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.*;
import dev.sixik.unigui.api.style.MutableStyle;
import dev.sixik.unigui.api.style.Theme;
import dev.sixik.unigui.api.text.*;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.visual.BackgroundKind;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.widgets.containers.SurfaceWidget;
import dev.sixik.unigui.widgets.display.*;
import dev.sixik.unigui.widgets.interaction.*;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.load.DocumentValidator;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.sixik.unigui.api.render.DrawCommandType.*;
import static dev.sixik.unigui.api.style.StyleKeys.*;
import static dev.sixik.unigui.api.style.WidgetState.*;
import static org.junit.jupiter.api.Assertions.*;

class TextWidgetContractTest {
    private final DrawList commands = new DrawList();
    private final DefaultRenderContext context = new DefaultRenderContext(commands);
    private final LayoutContext layout = new LayoutContext(500, 200);
    private final MutableRect bounds = new MutableRect(0, 0, 200, 40);
    private final MutableColor red = MutableColor.rgba(1, 0, 0, 1);
    private final MutableColor blue = MutableColor.rgba(0, 0, 1, 1);

    private void draw(WidgetBase widget) {
        widget.measure(layout);
        widget.arrange(bounds);
        commands.clear();
        widget.render(context);
        assertEquals(ofType(PUSH_CLIP).size(), ofType(POP_CLIP).size());
    }

    private List<DrawCommand> ofType(DrawCommandType type) {
        return commands.commands().stream().filter(c -> c.type() == type).toList();
    }

    private DrawCommand text() {
        return ofType(TEXT).get(0);
    }

    private void press(EditableText<?> widget, float x, int id) {
        widget.handle(new PointerPressedEvent(widget, x, 8, x, 8, id, PointerButton.PRIMARY));
    }

    @Test
    void oneSurfacePerWidgetAndContentSurvivesDisablingIt() {
        for (SurfaceWidget<?> widget : List.of(new TextWidget("a"), new Text("a"), new Label("a"),
                new TextBlock("a"), new RichTextView(RichText.plain("a")), new TextInput("a"),
                new TextField("a"), new TextArea("a"), new CodeEditor("a").lineNumbersVisible(false))) {
            String type = widget.getClass().getSimpleName();
            widget.background(blue).border(red).borderWidth(2).radius(4);
            draw(widget);
            var surface = ofType(ROUNDED_RECT);
            assertEquals(2, surface.size(), type);
            assertFalse(surface.get(0).paint().isStroke(), type);
            assertTrue(surface.get(1).paint().isStroke(), type);
            assertEquals(2, surface.get(1).paint().strokeWidth(), type);
            assertEquals(4, surface.get(0).radius(), type);
            widget.backgroundVisible(false).borderVisible(false);
            draw(widget);
            assertTrue(ofType(ROUNDED_RECT).isEmpty(), type);
            assertEquals("a", text().richText().plainText(), type);
        }
    }

    @Test
    void customRendererReplacesSurfaceAndContentButKeepsFocusRing() {
        var field = new TextField("x");
        field.handle(new FocusGainedEvent(field, null));
        int[] calls = {0};
        field.renderer((draw, widget) -> calls[0]++);
        draw(field);
        assertEquals(1, calls[0]);
        assertTrue(ofType(TEXT).isEmpty());
        assertEquals(1, ofType(ROUNDED_RECT).size());
        assertTrue(ofType(ROUNDED_RECT).get(0).bounds().width() > bounds.width());
    }

    @Test
    void legacySurfaceFlagIsImportOnlyAndWinsOverExplicitColors() {
        var validator = new DocumentValidator(Xaml.defaultSchema());
        String xml = "<TextField boxVisualEnabled='false' background='#FF0000' border='#0000FF'/>";
        assertTrue(validator.validate(xml).valid());
        var field = Xaml.load(xml, TextField.class);
        draw(field);
        assertTrue(ofType(ROUNDED_RECT).isEmpty());
        String saved = Xaml.save(field);
        assertFalse(saved.contains("boxVisualEnabled"));
        draw(Xaml.load(saved, TextField.class));
        assertTrue(ofType(ROUNDED_RECT).isEmpty());
        var shown = Xaml.load(xml.replace("false", "true"), TextField.class);
        draw(shown);
        assertEquals(2, ofType(ROUNDED_RECT).size());
        String invalid = xml.replace("false", "sometimes");
        assertFalse(validator.validate(invalid).valid());
        var error = assertThrows(XamlLoadException.class, () -> Xaml.load(invalid));
        assertTrue(error.getMessage().contains("backgroundVisible"));
        assertTrue(error.getMessage().contains("borderVisible"));
    }

    @Test
    void snapshotsKeepTheDifferenceBetweenUnsetAndExplicitDefaultInsets() {
        var field = new TextField("text");
        field.layoutStyle().padding(18, 0, 19, 0);
        field.textPaddingLeft(8);
        for (var copy : List.of(Xaml.load(Xaml.save(field)), Xaml.load(Xaml.saveBaml(field)))) {
            var restored = assertInstanceOf(TextField.class, copy);
            restored.layoutStyle().padding(25, 0, 30, 0);
            assertEquals(8, restored.textPaddingLeft());
            assertEquals(30, restored.textPaddingRight());
        }
    }

    @Test
    void editingOneTextInsetKeepsTheOtherSideLive() {
        var field = new TextField("text");
        field.layoutStyle().padding(15, 0, 20, 0);
        field.textPaddingLeft(2);
        field.measure(new LayoutContext(500, 60));
        float width = field.desiredSize().width();
        assertEquals(2, field.textPaddingLeft());
        assertEquals(20, field.textPaddingRight());
        field.layoutStyle().padding(19, 0, 25, 0);
        field.measure(new LayoutContext(500, 60));
        assertEquals(width + 5, field.desiredSize().width());
        field.textPaddingLeft(Float.NaN);
        assertEquals(19, field.textPaddingLeft());
        field.textPaddingX(0);
        assertEquals(0, field.textPaddingLeft());
        assertEquals(0, field.textPaddingRight());
    }

    @Test
    void richTextViewAndFieldRoundTripThroughXmlAndBaml() {
        var view = Xaml.load("<RichTextView text='title' fontSize='17' themeEnabled='false' backgroundKind='none'/>",
                RichTextView.class);
        for (var copy : List.of(view, Xaml.load(Xaml.save(view)), Xaml.load(Xaml.saveBaml(view)))) {
            var restored = assertInstanceOf(RichTextView.class, copy);
            assertFalse(restored.themeEnabled());
            assertEquals(BackgroundKind.NONE, restored.backgroundKind());
            draw(restored);
            assertEquals("title", text().richText().plainText());
            assertEquals(17, text().richText().textRuns().get(0).pixelSize());
        }
        var field = Xaml.load("<TextField text='edit' fontSize='18' boxVisualEnabled='false'/>", TextField.class);
        for (var copy : List.of(field, Xaml.load(Xaml.save(field)), Xaml.load(Xaml.saveBaml(field)))) {
            var restored = assertInstanceOf(TextField.class, copy);
            assertFalse(restored.backgroundVisible());
            assertFalse(restored.borderVisible());
            draw(restored);
            assertEquals(18, text().richText().textRuns().get(0).pixelSize());
        }
    }

    @Test
    void textureUsesTheSameBackgroundKindSwitchAsOtherSurfaces() {
        var label = new Label("a");
        label.backgroundTexture(new SimpleTextureHandle("test", 12, 12));
        draw(label);
        assertEquals(1, ofType(TEXTURE).size());
        label.backgroundKind(BackgroundKind.NONE);
        draw(label);
        assertTrue(ofType(TEXTURE).isEmpty());
        assertEquals(1, ofType(TEXT).size());
    }

    @Test
    void styleChangesPreserveInlineContentAndRevertToSource() {
        var source = RichText.builder().color(red).append("a")
                .icon("icon", new SimpleTextureHandle("t", 8, 8), 8).append("b").build();
        var view = new RichTextView(source);
        view.style(s -> s.put(TEXT_SIZE, 18f).put(TEXT_TRANSFORM, TextTransform.UPPERCASE));
        view.color(blue);
        var prepared = view.renderedRichText();
        assertSame(source, view.richText());
        assertSame(source.spans().get(1), prepared.spans().get(1));
        assertEquals(1f, prepared.textRuns().get(0).color().r());
        assertEquals("A", prepared.textRuns().get(0).text());
        assertEquals(18f, prepared.textRuns().get(0).pixelSize());
        view.styleClear();
        assertEquals(source, view.renderedRichText());
    }

    @Test
    void localColorOverridesThemeAndFontAppliesToReplacementText() {
        var label = new Label("old");
        var theme = new MutableStyle().put(TEXT_COLOR, red).put(TEXT_SIZE, 24f);
        label.setUiContextInternal(new DefaultUIContext().theme(type -> theme));
        draw(label);
        assertEquals(1f, text().paint().color().r());
        assertEquals(0f, text().paint().color().b());
        label.color().set(blue);
        label.font(Fonts.defaultFace(), 13).text("new");
        draw(label);
        assertEquals(1f, text().paint().color().b());
        assertEquals(0f, text().paint().color().r());
        assertEquals(13, text().richText().textRuns().get(0).pixelSize());
        assertEquals("new", text().richText().plainText());
    }

    @Test
    void richTextKeepsLocalFontAndSizeWhenTheStyleFontChanges() {
        try (var fonts = new dev.sixik.unigui.impl.text.DefaultFontRegistry()) {
            var accent = fonts.registerSystem("accent", "Monospaced");
            var body = fonts.registerSystem("body", "Serif");
            var label = (Label) Xaml.load("""
                    <Label><Label.RichText>
                        <Run text="Price "/>
                        <Run text="150" font="accent" fontSize="9"/>
                    </Label.RichText></Label>""", dev.sixik.unigui.xaml.load.LoadOptions.strict().fontResolver(fonts::find));
            label.style(style -> style.put(TEXT_FONT, "body").put(TEXT_SIZE, 16f)
                    .put(TEXT_FONT, DISABLED, "broken.ttf"));
            label.styleFontResolver(id -> {
                if (id.equals("broken.ttf")) throw new IllegalArgumentException("Invalid font");
                return fonts.find(id);
            });
            assertSame(body, label.renderedRichText().textRuns().get(0).font());
            label.enabled(false);
            var runs = label.renderedRichText().textRuns();
            assertNull(runs.get(0).font());
            assertEquals(16, runs.get(0).pixelSize());
            assertSame(accent, runs.get(1).font());
            assertEquals(9, runs.get(1).pixelSize());
            label.enabled(true);
            assertSame(body, label.renderedRichText().textRuns().get(0).font());
        }
    }

    @Test
    void stateFontsAffectLayoutAndDrawingButDoNotBecomeLocalValues() {
        try (var fonts = new dev.sixik.unigui.impl.text.DefaultFontRegistry()) {
            var base = fonts.registerSystem("body", "Serif");
            var emphasis = fonts.registerSystem("accent", "Monospaced");
            var pack = dev.sixik.unigui.api.style.StylePack.from("""
                    <StylePack id="shop"><Style id="Title" class="type-Title">
                        <Setter property="text.font" value="body"/>
                        <Setter property="text.size" value="14"/>
                        <State name="HOVERED"><Setter property="text.font" value="accent"/></State>
                    </Style></StylePack>""");
            var options = dev.sixik.unigui.xaml.load.LoadOptions.strict().fontResolver(fonts::find);
            for (var type : List.of("Label", "TextBlock", "Button", "TextField", "TextArea", "CodeEditor")) {
                var widget = (WidgetBase) Xaml.load("<" + type + " class='type-Title' text='WWW'/>", options);
                if (widget instanceof CodeEditor code) code.lineNumbersVisible(false);
                widget.setUiContextInternal(new DefaultUIContext().theme(pack));
                var target = (FontTarget) widget;
                var preview = (dev.sixik.unigui.api.style.StylePart.Preview) widget;
                draw(widget);
                assertSame(base, text().richText().textRuns().get(0).font(), type);
                float width = widget.desiredSize().width();
                preview.previewStyleState(HOVERED);
                draw(widget);
                assertSame(emphasis, text().richText().textRuns().get(0).font(), type);
                if (type.equals("Label")) assertNotEquals(width, widget.desiredSize().width());
                assertNull(target.fontFace());
                assertTrue(Xaml.snapshot(widget).document().root().property("font").isEmpty());
                target.fontFace(base);
                draw(widget);
                assertSame(base, text().richText().textRuns().get(0).font(), type);
                target.fontFace(null);
                draw(widget);
                assertSame(emphasis, text().richText().textRuns().get(0).font(), type);
                preview.previewStyleState(null);
                draw(widget);
                assertSame(base, text().richText().textRuns().get(0).font(), type);
            }
        }
    }

    @Test
    void combinedStateRebuildsTextAndMetricsWithoutEditingTheModel() {
        for (EditableText<?> field : List.of(new TextField("hello world"), new TextArea("hello world"),
                new CodeEditor("hello world").lineNumbersVisible(false))) {
            var active = FOCUSED.and(HOVERED);
            field.style(s -> s.put(TEXT_SIZE, active, 21f).put(TEXT_TRACKING, active, 0.15f)
                    .put(TEXT_TRANSFORM, active, TextTransform.UPPERCASE));
            draw(field);
            var initial = field.desiredSize();
            field.handle(new FocusGainedEvent(field, null));
            field.handle(new PointerEnteredEvent(field, 1, 1, 1, 1, 7));
            draw(field);
            var run = text().richText().textRuns().get(0);
            assertEquals(21, run.pixelSize());
            assertEquals(0.15f, run.tracking());
            assertEquals("HELLO WORLD", run.text());
            assertEquals("hello world", field.text());
            assertNotEquals(initial, field.desiredSize());
            field.handle(new PointerExitedEvent(field, 1, 1, 1, 1, 7));
            draw(field);
            assertEquals("hello world", text().richText().plainText());
            assertEquals(initial, field.desiredSize());
        }
    }

    @Test
    void syntaxCacheFollowsTextMetrics() {
        var code = new CodeEditor("<Box/>").languagePreset(CodeLanguagePreset.XAML).lineNumbersVisible(false);
        draw(code);
        assertTrue(text().richText().textRuns().size() > 1);
        code.fontSize(15);
        draw(code);
        for (var run : text().richText().textRuns()) assertEquals(15, run.pixelSize());
        code.style(s -> s.put(TEXT_TRANSFORM, TextTransform.UPPERCASE));
        draw(code);
        assertEquals("<BOX/>", text().richText().plainText());
        assertEquals("<Box/>", code.text());
    }

    @Test
    void tabsTrackingAndExpandedUppercaseUseSourceSelectionIndices() {
        var area = new TextArea("a\tßb");
        area.style(s -> s.put(TEXT_TRACKING, 0.125f).put(TEXT_TRANSFORM, TextTransform.UPPERCASE));
        area.handle(new FocusGainedEvent(area, null));
        area.select(0, 3);
        draw(area);
        var line = text().richText();
        assertEquals("A    SSB", line.plainText());
        float width = TextEngine.measureLineWidth(line.slice(0, 7));
        var rects = ofType(RECT);
        assertEquals(width, rects.get(0).bounds().width(), 0.01f);
        assertEquals(text().bounds().x() + width, rects.get(1).bounds().x(), 0.01f);
        assertEquals("a\tß", area.selectedText());
    }

    @Test
    void passwordSelectionAndHitTestingUseCodePointsBeforeFirstFrame() {
        var field = new PasswordField("A😀B").mask('*').textPaddingX(0);
        field.arrange(bounds);
        float two = TextEngine.measureLineWidth(RichText.plain("**"));
        press(field, two, 7);
        assertEquals(3, field.cursorIndex());
        field.select(1, 3);
        draw(field);
        assertEquals("***", text().richText().plainText());
        assertEquals(two / 2, ofType(RECT).get(0).bounds().width(), 0.01f);
        assertEquals(two, ofType(RECT).get(1).bounds().x(), 0.01f);
    }

    @Test
    void selectionBelongsToThePressingPointerAndReleasesOnInterruption() {
        for (EditableText<?> field : List.of(new TextField("abcdef"), new TextArea("abcdef"))) {
            var ui = new DefaultUIContext().theme(Theme.EMPTY);
            field.setUiContextInternal(ui);
            draw(field);
            press(field, 1, 7);
            assertSame(field, ui.capturedPointer(7));
            press(field, 100, 3);
            field.handle(new PointerMovedEvent(field, 100, 8, 100, 8, 3));
            field.handle(new PointerReleasedEvent(field, 100, 8, 100, 8, 3, PointerButton.PRIMARY));
            assertNull(ui.capturedPointer(3));
            assertSame(field, ui.capturedPointer(7));
            assertFalse(field.hasSelection());
            field.handle(new PointerMovedEvent(field, 100, 8, 100, 8, 7));
            assertEquals("abcdef", field.selectedText());
            field.handle(new FocusLostEvent(field, null));
            assertNull(ui.capturedPointer(7));
            press(field, 1, 7);
            field.enabled(false);
            assertNull(ui.capturedPointer(7));
            field.enabled(true);
            press(field, 1, 7);
            field.visibility(Visibility.HIDDEN);
            assertNull(ui.capturedPointer(7));
            field.visibility(Visibility.VISIBLE);
            press(field, 1, 7);
            field.setUiContextInternal(null);
            assertNull(ui.capturedPointer(7));
        }
    }

    @Test
    void editingReleasesTheOldDragAnchorAndRestartsCaretBlinking() {
        for (EditableText<?> field : List.of(new TextField("abc"), new TextArea("abc"))) {
            var ui = new DefaultUIContext().theme(Theme.EMPTY);
            field.setUiContextInternal(ui);
            draw(field);
            press(field, 4, 7);
            field.tick(new FrameContext(1, 0.6f, 0, FramePhase.ANIMATION));
            assertFalse(field.caretVisible(), field.getClass().getName());
            field.handle(new TextInputEvent(field, 'x', 0));
            assertEquals("xabc", field.text());
            assertTrue(field.caretVisible());
            assertNull(ui.capturedPointer(7));
            press(field, 100, 8);
            assertSame(field, ui.capturedPointer(8));
            field.dispose();
            assertNull(ui.capturedPointer(8));
        }
    }

    @Test
    void fieldUsesDistinctDefaultBorderColorsAndRestoresNormalOnBlur() {
        var field = new TextField();
        draw(field);
        float normal = ofType(ROUNDED_RECT).get(1).paint().color().b();
        field.handle(new FocusGainedEvent(field, null));
        draw(field);
        float focus = ofType(ROUNDED_RECT).get(1).paint().color().b();
        assertEquals(field.focusBorderColor().b(), focus);
        assertNotEquals(normal, focus);
        field.handle(new FocusLostEvent(field, null));
        draw(field);
        assertEquals(normal, ofType(ROUNDED_RECT).get(1).paint().color().b());
    }

    @Test
    void clippedOverflowKeepsStyledTextAndRestoresTheClip() {
        var label = new Label("abcdefghijklmnopqrstuvwxyz");
        label.fontSize(16);
        bounds.set(0, 0, 100, 28);
        label.overflowMode(TextOverflowMode.ELLIPSIS);
        draw(label);
        assertTrue(text().richText().plainText().endsWith("..."));
        assertTrue(TextEngine.measureLineWidth(text().richText()) <= bounds.width());
        assertEquals(16, text().richText().textRuns().get(0).pixelSize());
        label.marqueeOnHover().marqueeActive(true);
        draw(label);
        assertEquals(2, ofType(TEXT).size());
        assertEquals(1, ofType(PUSH_CLIP).size());
        label.shrinkToFit();
        draw(label);
        assertEquals(1, ofType(TEXT).size());
        assertEquals(1, ofType(PUSH_CLIP).size());
        assertEquals(label.text(), text().richText().plainText());
    }

    @Test
    void searchClearZoneRespectsDisabledStateAndSelectionOwner() {
        var search = new SearchField("keep");
        draw(search);
        search.enabled(false);
        press(search, 197, 3);
        assertEquals("keep", search.text());
        search.enabled(true);
        press(search, 1, 7);
        press(search, 197, 3);
        assertEquals("keep", search.text());
        search.handle(new PointerReleasedEvent(search, 1, 8, 1, 8, 7, PointerButton.PRIMARY));
        press(search, 197, 3);
        assertEquals("", search.text());
    }

    @Test
    void wrappingWithoutABackendUsesTheSameFallbackAsWidthMeasurement() {
        var source = RichText.plain("abcdefghijklmnopqrstuvwx");
        float limit = TextEngine.measureLineWidth(source.slice(0, 10));
        var lines = TextEngine.wrapLines(source, limit, null);
        assertEquals(List.of("abcdefghij", "klmnopqrst", "uvwx"), lines.stream().map(RichText::plainText).toList());
        for (var line : lines) assertTrue(TextEngine.measureLineWidth(line) <= limit);
    }

    @Test
    void wrapUsesPaddedWidthAndSharesGradientAcrossLines() {
        var block = new TextBlock("one two three");
        block.textGradient(red, blue, 90);
        block.layoutStyle().padding(EdgeInsets.symmetric(12, 2));
        float width = TextEngine.measureLineWidth(RichText.plain("one two")) + 1;
        block.measure(new LayoutContext(width, 200));
        var lines = TextEngine.wrapLines(null, block.renderedRichText(), width - 24);
        assertEquals(TextEngine.linesHeight(lines) + 4, block.desiredSize().height(), 0.01f);
        block.arrange(new MutableRect(0, 0, width, 200));
        block.render(context);
        assertEquals(lines.size(), ofType(TEXT).size());
        for (var command : ofType(TEXT)) {
            assertTrue(command.hasBrushBounds());
            assertEquals(text().brushBounds().height(), command.brushBounds().height());
        }
    }
}

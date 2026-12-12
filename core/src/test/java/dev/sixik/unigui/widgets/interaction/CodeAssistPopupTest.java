package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.event.FocusLostEvent;
import dev.sixik.unigui.api.input.InputHandle;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Окна редактора кода: подсказки при наборе, описание под указателем, переход по проблемам и исправления. */
class CodeAssistPopupTest {
    private static XmlCodeEditor editor(String marked) {
        int caret = marked.indexOf('|');
        XmlCodeEditor editor = new XmlCodeEditor(marked.replace("|", ""));
        OverlayLayer overlay = new OverlayLayer();
        overlay.measure(new LayoutContext(EditorInput.WIDTH, EditorInput.HEIGHT));
        overlay.arrange(new MutableRect(0.0f, 0.0f, EditorInput.WIDTH, EditorInput.HEIGHT));
        editor.completionOverlayLayer(overlay);
        EditorInput.ready(editor);
        editor.cursorIndex(Math.max(0, caret));
        return editor;
    }

    private static void wait(CodeEditor editor, float seconds) {
        for (float time = 0.0f; time < seconds; time += 0.05f) editor.tick(new FrameContext(0L, 0.05f, 0.0f, dev.sixik.unigui.api.core.FramePhase.values()[0]));
    }

    private static List<String> offered(CodeEditor editor) {
        return editor.activeCompletionItems().stream().map(CompletionItem::labelPlainText).toList();
    }

    private static String marked(CodeEditor editor) {
        return new StringBuilder(editor.text()).insert(editor.cursorIndex(), '|').toString();
    }

    @Test
    void elementIsWrittenWithSuggestions() {
        XmlCodeEditor editor = editor("<VBox>|</VBox>");
        EditorInput.type(editor, "<");
        assertTrue(editor.completionPopupOpened());
        EditorInput.type(editor, "Butt");
        assertEquals("Button", offered(editor).get(0));
        EditorInput.key(editor, KeyCodes.ENTER);
        assertFalse(editor.completionPopupOpened());
        EditorInput.type(editor, " ena");
        assertEquals("enabled", offered(editor).get(0));
        EditorInput.key(editor, KeyCodes.TAB);
        // Каретка встала между кавычками, и сразу открылись значения.
        assertEquals("<VBox><Button enabled=\"|\"</VBox>", marked(editor));
        assertEquals(List.of("true", "false"), offered(editor).subList(0, 2));
        EditorInput.key(editor, KeyCodes.DOWN);
        EditorInput.key(editor, KeyCodes.ENTER);
        assertEquals("<VBox><Button enabled=\"false|\"</VBox>", marked(editor));
    }

    @Test
    void acceptedItemIsOneUndoStep() {
        XmlCodeEditor editor = editor("<VBox><Bu|</VBox>");
        EditorInput.key(editor, KeyCodes.SPACE, KeyModifiers.CONTROL);
        editor.selectedCompletionIndex(0).acceptSelectedCompletion();
        assertEquals("<VBox><Button</VBox>", editor.text());
        editor.undo();
        assertEquals("<VBox><Bu</VBox>", editor.text());
    }

    @Test
    void finishedWordClosesTheList() {
        XmlCodeEditor editor = editor("<VBox>|</VBox>");
        EditorInput.type(editor, "<VBo");
        assertTrue(editor.completionPopupOpened());
        EditorInput.type(editor, "x");
        assertFalse(editor.completionPopupOpened());
        EditorInput.key(editor, KeyCodes.BACKSPACE);
        assertFalse(editor.completionPopupOpened());
        EditorInput.key(editor, KeyCodes.SPACE, KeyModifiers.CONTROL);
        assertTrue(editor.completionPopupOpened());
        EditorInput.key(editor, KeyCodes.LEFT);
        assertFalse(editor.completionPopupOpened());
    }

    @Test
    void explicitListOffersOtherValuesOfFinishedWord() {
        XmlCodeEditor editor = editor("<Button enabled=\"true|\"/>");
        EditorInput.key(editor, KeyCodes.SPACE, KeyModifiers.CONTROL);
        assertTrue(offered(editor).containsAll(List.of("true", "false")));
        assertEquals("true", offered(editor).get(editor.selectedCompletionIndex()));
        EditorInput.key(editor, KeyCodes.DOWN);
        EditorInput.key(editor, KeyCodes.ENTER);
        assertEquals("<Button enabled=\"false\"/>", editor.text());
    }

    @Test
    void listClosesWithFocusAndEscape() {
        XmlCodeEditor editor = editor("<VBox>|</VBox>");
        EditorInput.type(editor, "<");
        EditorInput.key(editor, KeyCodes.ESCAPE);
        assertFalse(editor.completionPopupOpened());
        assertTrue(editor.focused());
        EditorInput.type(editor, "B");
        assertTrue(editor.completionPopupOpened());
        editor.handle(new FocusLostEvent(editor, null));
        assertFalse(editor.completionPopupOpened());
    }

    @Test
    void closingTagsAreAdded() {
        XmlCodeEditor editor = editor("|");
        EditorInput.type(editor, "<VBox>");
        assertEquals("<VBox>|</VBox>", marked(editor));
        EditorInput.type(editor, "<VBox>");
        assertEquals("<VBox><VBox>|</VBox></VBox>", marked(editor));
        XmlCodeEditor slash = editor("<VBox><Label/>|");
        EditorInput.type(slash, "</");
        assertEquals("<VBox><Label/></VBox>|", marked(slash));
        XmlCodeEditor single = editor("<Label |");
        EditorInput.type(single, "/>");
        assertEquals("<Label />|", marked(single));
    }

    @Test
    void restingPointerExplainsTheErrorAndOffersFixes() {
        XmlCodeEditor editor = editor("<VBox>\n  <Button txet=\"a\"/>\n</VBox>");
        wait(editor, 0.5f);
        assertEquals(1, editor.diagnostics().size());
        float[] point = EditorInput.pointAt(editor, editor.text().indexOf("txet"));
        EditorInput.move(editor, point[0], point[1]);
        wait(editor, 0.2f);
        assertFalse(editor.hintPopupOpened());
        wait(editor, 0.4f);
        assertTrue(editor.hintPopupOpened());
        assertEquals("Change to 'text'", editor.activeActions().get(0).title());

        float[] empty = EditorInput.pointAt(editor, 2);
        EditorInput.move(editor, empty[0], empty[1] + 60.0f);
        wait(editor, 0.4f);
        assertFalse(editor.hintPopupOpened());
    }

    @Test
    void problemsAreVisitedAndFixedFromTheKeyboard() {
        XmlCodeEditor editor = editor("|<VBox>\n  <Buton/>\n  <Label foo=\"1\"/>\n</VBox>");
        // Проверка ещё не прошла: переход запускает её сам.
        EditorInput.key(editor, KeyCodes.F8);
        assertTrue(marked(editor).contains("|<Buton"), marked(editor));
        assertTrue(editor.hintPopupOpened());
        EditorInput.key(editor, KeyCodes.F8);
        assertTrue(marked(editor).contains("|foo"), marked(editor));
        EditorInput.key(editor, KeyCodes.F8, KeyModifiers.SHIFT);
        EditorInput.key(editor, KeyCodes.ENTER);
        assertTrue(editor.text().contains("<Button/>"), editor.text());
        assertFalse(editor.hintPopupOpened());
        editor.undo();
        assertTrue(editor.text().contains("<Buton/>"));
    }

    @Test
    void altEnterFixesTheCaretLine() {
        XmlCodeEditor editor = editor("<VBox>\n  <Label foo=\"1\"/>|\n</VBox>");
        wait(editor, 0.5f);
        EditorInput.key(editor, KeyCodes.ENTER, KeyModifiers.ALT);
        assertEquals("Remove 'foo'", editor.activeActions().get(0).title());
        EditorInput.key(editor, KeyCodes.ENTER);
        assertEquals("<VBox>\n  <Label/>|\n</VBox>", marked(editor));
    }

    /** Настоящий путь мыши: нажатие на окно забирает фокус у текста раньше, чем строка узнаёт о щелчке. */
    @Test
    void rowsWorkWithTheMouse() {
        XmlCodeEditor editor = new XmlCodeEditor("<VBox>\n  <Button txet=\"a\"/>\n</VBox>");
        OverlayLayer overlay = new OverlayLayer();
        overlay.addChild(editor);
        DefaultUIContext context = new DefaultUIContext();
        overlay.setUiContextInternal(context);
        InputHandle input = new InputHandle(overlay, context);
        frame(overlay, editor);
        context.focusManager().requestFocus(editor);
        wait(editor, 0.5f);

        float[] point = EditorInput.pointAt(editor, editor.text().indexOf("txet"));
        input.pointerMoved(point[0], point[1], 0);
        wait(editor, 0.5f);
        assertTrue(editor.hintPopupOpened());
        frame(overlay, editor);
        var hint = editor.hintPopup().content().layoutBounds();
        float row = hint.y() + 2.0f + 10.0f + CodePopup.ROW_HEIGHT * 0.5f;
        input.pointerMoved(hint.x() + 10.0f, row, 0);
        wait(editor, 0.5f);
        assertTrue(editor.hintPopupOpened(), "the window stays while the pointer is on it");
        input.pointerPressed(hint.x() + 10.0f, row, 0, PointerButton.PRIMARY);
        input.pointerReleased(hint.x() + 10.0f, row, 0, PointerButton.PRIMARY);
        assertTrue(editor.text().contains("text=\"a\""), editor.text());
        assertTrue(editor.focused());
        assertFalse(editor.hintPopupOpened());

        editor.cursorIndex(editor.text().indexOf("</VBox>"));
        EditorInput.type(editor, "<Lab");
        frame(overlay, editor);
        var list = editor.completionPopup().content().layoutBounds();
        input.pointerPressed(list.x() + 10.0f, list.y() + 5.0f, 0, PointerButton.PRIMARY);
        assertTrue(editor.text().contains("<Label"), editor.text());
        assertTrue(editor.focused());
        assertFalse(editor.completionPopupOpened());
    }

    private static void frame(OverlayLayer overlay, CodeEditor editor) {
        overlay.applyQueuedMutations();
        overlay.measure(new LayoutContext(EditorInput.WIDTH, EditorInput.HEIGHT));
        overlay.arrange(new MutableRect(0.0f, 0.0f, EditorInput.WIDTH, EditorInput.HEIGHT));
        EditorInput.layout(editor);
        EditorInput.render(editor);
        editor.hintPopup().applyQueuedMutations();
        editor.completionPopup().applyQueuedMutations();
        overlay.arrange(new MutableRect(0.0f, 0.0f, EditorInput.WIDTH, EditorInput.HEIGHT));
        EditorInput.layout(editor);
    }

    @Test
    void readOnlyTextOffersNoFixes() {
        XmlCodeEditor editor = editor("<VBox>\n  <Label foo=\"1\"/>|\n</VBox>");
        wait(editor, 0.5f);
        editor.readOnly(true);
        EditorInput.key(editor, KeyCodes.ENTER, KeyModifiers.ALT);
        assertTrue(editor.activeActions().isEmpty());
    }

    @Test
    void lettersFindWordStarts() {
        CompletionItem item = new CompletionItem("horizontalAlignment", "horizontalAlignment", "", 0, 2);
        assertEquals(2, CodeMatcher.match(item, "hA").rank());
        assertEquals(3, CodeMatcher.match(item, "zon").rank());
        assertEquals(null, CodeMatcher.match(item, "hx"));
    }
}

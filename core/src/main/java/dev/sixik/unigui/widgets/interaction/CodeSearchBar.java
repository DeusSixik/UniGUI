package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Полоса поиска и замены над текстом {@link CodeEditor}. Цвета берёт у редактора.
 */
final class CodeSearchBar {
    static final float ROW = 18.0f;
    static final float PAD = 3.0f;
    private static final float FIELD = 190.0f;

    private final CodeEditor editor;
    private final VBox root = new VBox();
    private final TextField find = new TextField();
    private final TextField replace = new TextField();
    private final Label status = new Label("");
    private final HBox replaceRow = row();
    private final Key expand;
    private String shownStatus = "";
    private boolean matchCase;
    private boolean wholeWord;
    private boolean regex;
    private boolean syncing;

    CodeSearchBar(CodeEditor editor) {
        this.editor = editor;
        root.id("code.search");
        root.spacing(PAD);
        root.layout(style -> style.padding(PAD + 1.0f, PAD));
        find.id("code.search.find");
        find.placeholder("Find");
        replace.id("code.search.replace");
        replace.placeholder("Replace");
        for (TextField field : List.of(find, replace)) styleField(editor, field);
        find.onTextChanged(event -> {
            if (!syncing) changed();
        });

        HBox findRow = row();
        expand = key(Glyph.RIGHT, "expand", 12.0f, () -> editor.openSearch(!replaceShown()));
        findRow.addChild(expand);
        findRow.addChild(find);
        findRow.addChild(option("Aa", "case", () -> matchCase, () -> matchCase = !matchCase));
        findRow.addChild(option("W", "word", () -> wholeWord, () -> wholeWord = !wholeWord));
        findRow.addChild(option(".*", "regex", () -> regex, () -> regex = !regex));
        status.id("code.search.status");
        status.wrap(false);
        status.layout(style -> style.width(78.0f).flexShrink(0.0f).margin(4.0f, 0.0f));
        findRow.addChild(status);
        findRow.addChild(key(Glyph.UP, "previous", 16.0f, editor::findPrevious));
        findRow.addChild(key(Glyph.DOWN, "next", 16.0f, editor::findNext));
        findRow.addChild(key(Glyph.CLOSE, "close", 16.0f, editor::closeSearch));
        findRow.applyQueuedMutations();

        HBox space = new HBox();
        space.layout(style -> style.width(12.0f).flexShrink(0.0f));
        replaceRow.addChild(space);
        replaceRow.addChild(replace);
        replaceRow.addChild(text("Replace", "one", 46.0f, () -> editor.replaceCurrent(replace.text())));
        replaceRow.addChild(text("All", "all", 26.0f, () -> editor.replaceAll(replace.text())));
        replaceRow.applyQueuedMutations();
        root.addChild(findRow);
        root.addChild(replaceRow);
        root.applyQueuedMutations();
        root.on(KeyPressedEvent.TYPE, event -> {
            // Поле само забирает Enter и стрелки, поэтому полоса смотрит клавиши раньше.
            if (event.phase() == EventPhase.CAPTURE && pressed(event.keyCode(), event.modifiers())) event.cancel();
        });
    }

    /**
     * Поле ввода в цветах редактора.
     */
    static void styleField(CodeEditor editor, TextField field) {
        field.themeEnabled(false);
        field.backgroundVisible(true);
        field.background().set(0.0f, 0.0f, 0.0f, 0.35f);
        field.borderVisible(true);
        field.borderWidth(1.0f);
        field.borderColor().set(CodeCompletionList.faded(editor.lineNumberColor(), 0.5f));
        field.radius(2.0f);
        field.textColor().set(editor.textColor());
        field.textPaddingX(5.0f);
        field.layout(style -> style.width(FIELD).height(ROW).flexShrink(1.0f).minWidth(40.0f));
    }

    /**
     * Кнопка-крестик полосы.
     */
    static Button closeKey(CodeEditor editor, String id, Runnable action) {
        Key key = new Key(editor, "", 16.0f, action);
        key.id(id);
        key.glyph = Glyph.CLOSE;
        return key;
    }

    static HBox row() {
        HBox row = new HBox();
        row.spacing(PAD);
        row.layout(style -> style.widthPercent(100.0f).height(ROW).flexShrink(0.0f).alignItems(Align.CENTER));
        return row;
    }

    private Key option(String label, String id, BooleanSupplier on, Runnable toggle) {
        Key key = text(label, id, 18.0f, () -> {
            toggle.run();
            changed();
        });
        key.on = on;
        return key;
    }

    private Key text(String label, String id, float width, Runnable action) {
        Key key = new Key(editor, label, width, action);
        key.id("code.search." + id);
        return key;
    }

    private Key key(Glyph glyph, String id, float width, Runnable action) {
        Key key = text("", id, width, action);
        key.glyph = glyph;
        return key;
    }

    private void changed() {
        editor.searchTyped(new CodeSearchQuery(find.text(), matchCase, wholeWord, regex));
    }

    /**
     * @return виджет полосы
     */
    VBox root() {
        return root;
    }

    /**
     * Показывает запрос, поставленный программно.
     */
    void show(CodeSearchQuery query) {
        syncing = true;
        try {
            if (!find.text().equals(query.text())) find.text(query.text());
        } finally {
            syncing = false;
        }
        matchCase = query.matchCase();
        wholeWord = query.wholeWord();
        regex = query.regex();
        root.invalidate(InvalidationFlags.VISUAL);
    }

    void replaceShown(boolean shown) {
        replaceRow.visibility(shown ? Visibility.VISIBLE : Visibility.COLLAPSED);
        expand.glyph = shown ? Glyph.DOWN : Glyph.RIGHT;
        expand.enabled(!editor.readOnly());
    }

    boolean replaceShown() {
        return replaceRow.visibility() == Visibility.VISIBLE;
    }

    float height() {
        return PAD * 2.0f + ROW + (replaceShown() ? PAD + ROW : 0.0f);
    }

    /**
     * Ставит курсор в поле поиска или замены и выделяет набранное.
     */
    void focus(boolean replacing) {
        if (editor.uiContext() == null) return;
        TextField field = replacing ? replace : find;
        editor.uiContext().focusManager().requestFocus(field);
        field.selectAll();
    }

    boolean focusInside() {
        return find.focused() || replace.focused();
    }

    /**
     * @param text   число совпадений или причина, по которой их нет
     * @param failed искать не удалось или ничего не нашлось
     */
    void status(String text, boolean failed) {
        if (shownStatus.equals(text)) return;
        shownStatus = text;
        status.text(text);
        status.color(failed ? editor.errorColor() : editor.lineNumberColor());
    }

    private boolean pressed(int code, int modifiers) {
        boolean shift = KeyModifiers.has(modifiers, KeyModifiers.SHIFT);
        if (KeyModifiers.has(modifiers, KeyModifiers.CONTROL)) {
            if (shift || KeyModifiers.has(modifiers, KeyModifiers.ALT)) return false;
            if (code == KeyCodes.F) {
                focus(false);
            } else if (code == KeyCodes.H) {
                editor.openSearch(true);
                focus(replaceShown());
            } else {
                return false;
            }
            return true;
        }
        switch (code) {
            case KeyCodes.ENTER, KeyCodes.KEYPAD_ENTER -> {
                if (replace.focused() && !shift) editor.replaceCurrent(replace.text());
                else step(shift);
            }
            case KeyCodes.F3 -> step(shift);
            case KeyCodes.DOWN -> step(false);
            case KeyCodes.UP -> step(true);
            case KeyCodes.TAB -> focus(replaceShown() && !replace.focused());
            case KeyCodes.ESCAPE -> editor.closeSearch();
            default -> {
                return false;
            }
        }
        return true;
    }

    private void step(boolean back) {
        if (back) editor.findPrevious();
        else editor.findNext();
    }

    private enum Glyph {NONE, UP, DOWN, RIGHT, CLOSE}

    /**
     * Кнопка полосы: подпись или значок линиями, без темы, чтобы не зависеть от шрифта и цветов окна.
     */
    private static final class Key extends Button {
        private static final WidgetRender RENDERER = WidgetRender.of(Button.class, (draw, button) -> {
            if (button instanceof Key key) key.paint(draw);
        });

        private final CodeEditor editor;
        private Glyph glyph = Glyph.NONE;
        private BooleanSupplier on = () -> false;

        private Key(CodeEditor editor, String text, float width, Runnable action) {
            super(text);
            this.editor = editor;
            themeEnabled(false);
            focusRingVisible(false);
            focusable(false);
            renderer(RENDERER);
            layout(style -> style.size(width, ROW - 2.0f).flexShrink(0.0f));
            onClick(click -> {
                action.run();
                invalidate(InvalidationFlags.VISUAL);
            });
        }

        private void paint(DrawScope draw) {
            if (!enabled()) return;
            RectView b = layoutBounds();
            boolean active = on.getAsBoolean();
            if (active || hovered()) {
                draw.roundedRectFilled(b.x(), b.y(), b.width(), b.height(), 2.0f,
                        CodeCompletionList.faded(active ? editor.infoColor() : editor.lineNumberColor(), 0.3f));
            }
            ColorView color = active || hovered() ? editor.textColor() : editor.lineNumberColor();
            if (glyph == Glyph.NONE) {
                RichText label = RichText.plain(text());
                float width = TextEngine.measureLineWidth(draw.context(), label);
                CodePopup.text(draw, label, b.x() + Math.max(0.0f, b.width() - width) * 0.5f, b.y(), b.width(), b.height(), color);
                return;
            }
            float x = b.x() + b.width() * 0.5f;
            float y = b.y() + b.height() * 0.5f;
            Paint paint = Paint.stroke(color, 1.2f);
            switch (glyph) {
                case UP -> chevron(draw, x - 3.5f, y + 2.0f, x, y - 2.0f, x + 3.5f, y + 2.0f, paint);
                case DOWN -> chevron(draw, x - 3.5f, y - 2.0f, x, y + 2.0f, x + 3.5f, y - 2.0f, paint);
                case RIGHT -> chevron(draw, x - 2.0f, y - 3.5f, x + 2.0f, y, x - 2.0f, y + 3.5f, paint);
                default -> {
                    draw.line(x - 3.0f, y - 3.0f, x + 3.0f, y + 3.0f, paint);
                    draw.line(x + 3.0f, y - 3.0f, x - 3.0f, y + 3.0f, paint);
                }
            }
        }

        private static void chevron(DrawScope draw, float x1, float y1, float x2, float y2, float x3, float y3, Paint paint) {
            draw.line(x1, y1, x2, y2, paint);
            draw.line(x2, y2, x3, y3, paint);
        }
    }
}

package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.event.FocusGainedEvent;
import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.event.PointerMovedEvent;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.PointerReleasedEvent;
import dev.sixik.unigui.api.event.TextInputEvent;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.impl.render.DefaultRenderContext;

/** Ввод в текстовое поле без экрана: фокус, клавиши, символы и щелчки отправляются прямо в {@code handle}. */
final class EditorInput {
    static final float WIDTH = 400.0f;
    static final float HEIGHT = 200.0f;

    private EditorInput() {
    }

    /** Раскладывает поле, рисует кадр (кэш метрик получает бэкенд) и даёт ему фокус. */
    static <T extends TextArea> T ready(T area) {
        layout(area);
        render(area);
        area.handle(new FocusGainedEvent(area, null));
        return area;
    }

    static void layout(TextArea area) {
        area.measure(new LayoutContext(WIDTH, HEIGHT));
        area.arrange(new MutableRect(0.0f, 0.0f, WIDTH, HEIGHT));
    }

    static DrawList render(TextArea area) {
        DrawList list = new DrawList();
        area.render(new DefaultRenderContext(list).backend(new TextAreaLineCacheTest.VariableWidthBackend()));
        return list;
    }

    static void key(TextArea area, int keyCode, int modifiers) {
        area.handle(new KeyPressedEvent(area, keyCode, 0, modifiers));
    }

    static void key(TextArea area, int keyCode) {
        key(area, keyCode, 0);
    }

    static void type(TextArea area, String text) {
        text.codePoints().forEach(codePoint -> area.handle(new TextInputEvent(area, codePoint, 0)));
    }

    /** Нажимает и отпускает левую кнопку в точке поля. */
    static void click(TextArea area, float x, float y) {
        press(area, x, y);
        release(area, x, y);
    }

    static void press(TextArea area, float x, float y) {
        area.handle(new PointerPressedEvent(area, x, y, x, y, 0, PointerButton.PRIMARY));
    }

    static void move(TextArea area, float x, float y) {
        area.handle(new PointerMovedEvent(area, x, y, x, y, 0));
    }

    static void release(TextArea area, float x, float y) {
        area.handle(new PointerReleasedEvent(area, x, y, x, y, 0, PointerButton.PRIMARY));
    }

    /** Точка в середине символа {@code index} по высоте строки. */
    static float[] pointAt(TextArea area, int index) {
        float x = area.textIndexX(index) + 1.0f;
        float y = area.textIndexY(index) + area.effectiveLineHeight() * 0.5f;
        return new float[]{x, y};
    }
}

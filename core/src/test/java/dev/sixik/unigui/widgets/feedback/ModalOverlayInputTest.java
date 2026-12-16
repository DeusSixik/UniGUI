package dev.sixik.unigui.widgets.feedback;

import dev.sixik.unigui.api.input.InputHandle;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.interaction.Button;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Модальное окно отсекает ввод только у того, что под ним: всплывающий слой, открытый поверх окна (палитра цвета
 * из поля окна), получает щелчки.
 */
class ModalOverlayInputTest {
    private final Box content = new Box();
    private final OverlayLayer layer = new OverlayLayer(content);
    private final DefaultUIContext context = new DefaultUIContext();
    private final InputHandle input = new InputHandle(layer, context);

    private void frame() {
        layer.applyQueuedMutations();
        layer.measure(new LayoutContext(400.0f, 300.0f));
        layer.arrange(new MutableRect(0.0f, 0.0f, 400.0f, 300.0f));
    }

    private void click(RectView at) {
        float x = at.x() + at.width() * 0.5f;
        float y = at.y() + at.height() * 0.5f;
        input.pointerMoved(x, y, 0);
        input.pointerPressed(x, y, 0, PointerButton.PRIMARY);
        input.pointerReleased(x, y, 0, PointerButton.PRIMARY);
        frame();
    }

    @Test
    void aPopupOpenedOverAModalWindowTakesClicksAndWhatIsUnderTheWindowDoesNot() {
        layer.setUiContextInternal(context);
        AtomicInteger behind = new AtomicInteger();
        Button under = new Button("Under");
        under.layout(style -> style.size(60.0f, 20.0f));
        under.onClick(click -> behind.incrementAndGet());
        content.addChild(under);

        Button anchor = new Button("Pick");
        WindowWidget window = new WindowWidget("Dialog", anchor);
        window.layout(style -> style.size(120.0f, 80.0f));
        layer.addOverlay(window);
        frame();
        window.openModal();
        window.position(200.0f, 150.0f);
        frame();

        AtomicInteger picked = new AtomicInteger();
        Button inside = new Button("Swatch");
        inside.layout(style -> style.size(50.0f, 20.0f));
        inside.onClick(click -> picked.incrementAndGet());
        Popup popup = new Popup();
        popup.anchor(anchor);
        popup.content(inside);
        layer.addOverlay(popup);
        frame();
        popup.open();
        frame();
        assertTrue(popup.opened());

        click(inside.layoutBounds());
        assertEquals(1, picked.get(), "the popup over the modal window is clickable");
        click(under.layoutBounds());
        assertEquals(0, behind.get(), "what lies under the modal window stays blocked");
    }
}

package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.event.FocusGainedEvent;
import dev.sixik.unigui.api.event.FocusLostEvent;
import dev.sixik.unigui.api.event.TextInputEvent;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Набор дробей в числовом поле: промежуточный текст («0.», «1.0», «-») не переписывается, пока его печатают. */
class NumberFieldTypingTest {
    private static NumberField focused() {
        NumberField field = new NumberField();
        field.handle(new FocusGainedEvent(field, null));
        field.text("");
        return field;
    }

    private static void type(NumberField field, String text) {
        text.codePoints().forEach(codePoint -> field.handle(new TextInputEvent(field, codePoint, 0)));
    }

    @Test
    void aFractionAfterZeroCanBeTyped() {
        NumberField field = focused();
        List<Double> changes = new ArrayList<>();
        field.onValueChanged(event -> changes.add(event.newValue()));
        type(field, "0.5");
        assertEquals("0.5", field.text());
        assertEquals(0.5, field.value());
        assertEquals(List.of(0.5), changes, "'0' and '0.' are the value it already had");
    }

    @Test
    void zerosAfterThePointAndAMinusStay() {
        NumberField field = focused();
        type(field, "1.05");
        assertEquals("1.05", field.text());
        assertEquals(1.05, field.value());

        NumberField negative = focused();
        type(negative, "-.5");
        assertEquals("-.5", negative.text());
        assertEquals(-0.5, negative.value());

        NumberField minusZero = focused();
        type(minusZero, "-0.25");
        assertEquals("-0.25", minusZero.text());
        assertEquals(-0.25, minusZero.value());
    }

    @Test
    void anOwnerRepaintingTheSameValueKeepsTheTypedText() {
        NumberField field = focused();
        type(field, "2.");
        field.silentValue(2.0); // так инспектор показывает значение после правки
        assertEquals("2.", field.text());
        type(field, "5");
        assertEquals(2.5, field.value());
    }

    @Test
    void leavingTheFieldTidiesTheText() {
        NumberField field = focused();
        type(field, "3.");
        field.handle(new FocusLostEvent(field, null));
        assertEquals("3", field.text());
        field.silentValue(7.0);
        assertEquals("7", field.text(), "a field without focus shows the value as is");
    }

    @Test
    void aValueOutsideTheRangeIsStillClamped() {
        NumberField field = focused();
        field.min(0.0).max(1.0);
        type(field, "5");
        assertEquals("1", field.text());
        assertEquals(1.0, field.value());
    }
}

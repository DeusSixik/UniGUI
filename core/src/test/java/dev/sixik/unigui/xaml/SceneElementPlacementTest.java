package dev.sixik.unigui.xaml;

import dev.sixik.unigui.xaml.load.DocumentValidator;
import dev.sixik.unigui.xaml.schema.Schema;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Элементы 3D-сцены ({@code Item}, {@code Block}, {@code Entity}) вне {@code Scene3D} ничего не рисуют: проверка
 * документа говорит об этом и подсказывает виджет-превью.
 */
class SceneElementPlacementTest {
    private static String problems(String body) {
        return new DocumentValidator(Schema.builtIns()).validate(body).diagnostics().toString();
    }

    @Test
    void aSceneItemOutsideAScene3DIsReported() {
        String problems = problems("<HBox><Item item=\"minecraft:acacia_fence\"/><Block/></HBox>");
        assertTrue(problems.contains("'Item' is a 3D scene element and shows only inside Scene3D. "
                + "To show an item in the UI, use mc:ItemPreview."), problems);
        assertTrue(problems.contains("use mc:BlockPreview"), problems);
    }

    @Test
    void insideAScene3DItIsFine() {
        assertEquals("[]", problems("<Scene3D><Item item=\"minecraft:diamond\"/></Scene3D>"));
    }
}

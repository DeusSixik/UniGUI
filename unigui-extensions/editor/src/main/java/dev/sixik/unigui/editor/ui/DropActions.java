package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.widgets.dnd.DragPayload;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.Edits;
import dev.sixik.unigui.xaml.pack.PackFonts;
import dev.sixik.unigui.xaml.schema.TypeInfo;

/**
 * Что значит «бросить» перетаскиваемое на узел документа: новый тип из палитры добавляется, существующий узел
 * переносится. Одно правило для предпросмотра и иерархии.
 */
final class DropActions {
    /**
     * Тип данных перетаскивания узла иерархии: в {@link DragPayload#data} лежит {@link UiNode}.
     */
    static final String NODE_TYPE = "unigui.node";
    static final String FONT_TYPE = "unigui.font";
    /**
     * Типы, которые принимают зоны сброса редактора.
     */
    static final String ACCEPTED = PalettePanel.PAYLOAD_TYPE + " " + NODE_TYPE + " " + FONT_TYPE;

    private DropActions() {
    }

    /**
     * Применяет перетаскивание к узлу.
     *
     * @param session сессия
     * @param payload то, что бросили
     * @param target  узел под указателем
     * @return {@code true}, если документ изменился
     */
    static boolean drop(EditorSession session, DragPayload payload, UiNode target) {
        if (session == null || payload == null || target == null) return false;
        if (payload.matchesType(FONT_TYPE) && payload.data() instanceof String id && PackFonts.supported(id)) {
            if (session.schema().type(target.type()).flatMap(type -> type.property("font")).isEmpty()
                    || target.property("font").filter(p -> p.value() instanceof dev.sixik.unigui.xaml.UiValue.Extension).isPresent())
                return false;
            return session.apply(Edits.setProperty(target, "font", id));
        }
        if (payload.matchesType(PalettePanel.PAYLOAD_TYPE) && payload.data() instanceof TypeInfo<?> type) {
            return UiEdits.insertInto(session, type, target).isPresent();
        }
        if (payload.matchesType(NODE_TYPE) && payload.data() instanceof UiNode node) {
            return UiEdits.moveAllOnto(session, node, target);
        }
        return false;
    }
}

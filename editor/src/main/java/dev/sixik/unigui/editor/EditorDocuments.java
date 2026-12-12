package dev.sixik.unigui.editor;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Открытые документы редактора в порядке вкладок и всё, что окно помнит о каждом из них.
 *
 * <p>Документ становится открытым, когда его делают текущим ({@link EditorContext#document(EditorDocument)}), и
 * остаётся открытым после переключения на другой. Состояние вида (масштаб, режим, выбор) хранится здесь, а не в
 * панелях: панель одна на все документы, а состояние у каждого своё. Вместе с закрытием документа оно забывается.</p>
 */
public final class EditorDocuments {
    /**
     * Набор открытых документов изменился.
     *
     * @param open документы в порядке вкладок
     */
    public record Changed(List<EditorDocument> open) {
        public Changed {
            open = List.copyOf(open);
        }
    }

    private final EditorContext context;
    private final List<EditorDocument> open = new ArrayList<>();
    private final Map<EditorDocument, Map<Class<?>, Object>> states = new IdentityHashMap<>();

    EditorDocuments(EditorContext context) {
        this.context = context;
    }

    /** @return открытые документы в порядке вкладок */
    public List<EditorDocument> open() {
        return List.copyOf(open);
    }

    /**
     * Закрывает документ без вопросов о сохранении. Если он был текущим, текущим становится сосед справа, а у
     * последнего — сосед слева.
     *
     * @param document документ; неоткрытый пропускается
     */
    public void close(EditorDocument document) {
        int index = open.indexOf(document);
        if (index < 0) return;
        open.remove(index);
        if (context.document().orElse(null) == document) {
            context.document(open.isEmpty() ? null : open.get(Math.min(index, open.size() - 1)));
        }
        states.remove(document);
        changed();
    }

    /**
     * Ставит другой документ на место открытого: вкладка и состояние вида сохраняются. Нужно, когда файл
     * переименовали или перечитали и у него появилась новая сессия правки.
     *
     * @param document открытый документ
     * @param next     замена
     */
    public void replace(EditorDocument document, EditorDocument next) {
        int index = open.indexOf(document);
        if (index < 0) return;
        open.set(index, Objects.requireNonNull(next, "next"));
        Map<Class<?>, Object> state = states.remove(document);
        if (state != null) states.put(next, state);
        if (context.document().orElse(null) == document) context.document(next);
        changed();
    }

    /**
     * Состояние вида документа.
     *
     * @param document документ или {@code null}, когда ничего не открыто
     * @param type     класс состояния
     * @param create   создаёт состояние при первом обращении
     * @param <T>      тип состояния
     * @return состояние; одно и то же, пока документ открыт
     */
    public <T> T state(EditorDocument document, Class<T> type, Supplier<T> create) {
        return type.cast(states.computeIfAbsent(document, key -> new IdentityHashMap<>())
                .computeIfAbsent(type, key -> create.get()));
    }

    void add(EditorDocument document) {
        if (open.contains(document)) return;
        open.add(document);
        changed();
    }

    private void changed() {
        context.events().post(new Changed(open));
    }
}

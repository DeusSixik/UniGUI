package dev.sixik.unigui.xaml.logic.node;

import dev.sixik.unigui.xaml.component.Contract;
import dev.sixik.unigui.xaml.logic.FunctionDefinition;
import dev.sixik.unigui.xaml.logic.NodeCatalog;

import java.util.*;

/**
 * Записи палитры, которые собирает {@link BaseNode#palette(NodePalette)}: нода, зависящая от документа, предлагает
 * себя по разу на каждый параметр, событие или анимацию.
 */
public final class NodePalette {
    private final Contract contract;
    private final FunctionDefinition function;
    private final List<NodeCatalog.Target> widgets;
    private final List<String> customEvents;
    private final List<NodeCatalog.Entry> entries = new ArrayList<>();
    NodeType current;

    /**
     * @param contract     контракт документа
     * @param function     функция, для графа которой собирается палитра; {@code null} для графа событий
     * @param widgets      именованные виджеты тела
     * @param customEvents пользовательские события графа
     */
    public NodePalette(Contract contract, FunctionDefinition function, List<NodeCatalog.Target> widgets,
                       List<String> customEvents) {
        this.contract = contract;
        this.function = function;
        this.widgets = List.copyOf(widgets);
        this.customEvents = List.copyOf(customEvents);
    }

    /**
     * @return контракт документа
     */
    public Contract contract() {
        return contract;
    }

    /**
     * @return функция или {@code null} для графа событий
     */
    public FunctionDefinition function() {
        return function;
    }

    /**
     * @return {@code true} в графе событий
     */
    public boolean events() {
        return function == null;
    }

    /**
     * @return именованные виджеты тела
     */
    public List<NodeCatalog.Target> widgets() {
        return widgets;
    }

    /**
     * @return пользовательские события графа
     */
    public List<String> customEvents() {
        return customEvents;
    }

    /**
     * Добавляет саму ноду: её заголовок, группу и начальные атрибуты.
     *
     * @return эта же палитра
     */
    public NodePalette addSelf() {
        return add(new NodeCatalog.Entry(current.id(), current.title(), current.category(), current.initialAttributes()));
    }

    /**
     * @param type       тип ноды
     * @param title      подпись
     * @param category   группа
     * @param attributes пары имя, значение
     * @return эта же палитра
     */
    public NodePalette add(String type, String title, String category, String... attributes) {
        Map<String, String> values = new LinkedHashMap<>();
        for (int i = 0; i + 1 < attributes.length; i += 2) values.put(attributes[i], attributes[i + 1]);
        return add(new NodeCatalog.Entry(type, title, category, values));
    }

    /**
     * @param entry запись
     * @return эта же палитра
     */
    public NodePalette add(NodeCatalog.Entry entry) {
        entries.add(entry);
        return this;
    }

    /**
     * @return записи в порядке добавления
     */
    public List<NodeCatalog.Entry> entries() {
        return Collections.unmodifiableList(entries);
    }
}

package dev.sixik.unigui.xaml.logic.node.builtin;

import dev.sixik.unigui.xaml.component.ParamType;
import dev.sixik.unigui.xaml.logic.GraphRuntime;
import dev.sixik.unigui.xaml.logic.node.GraphNode;
import dev.sixik.unigui.xaml.logic.node.InputPort;
import dev.sixik.unigui.xaml.logic.node.NodeAttribute;
import dev.sixik.unigui.xaml.logic.node.NodePorts;
import dev.sixik.unigui.xaml.logic.node.OutputPort;
import dev.sixik.unigui.xaml.logic.node.PureNode;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static dev.sixik.unigui.xaml.logic.node.CollectionValues.find;
import static dev.sixik.unigui.xaml.logic.node.CollectionValues.indexOf;
import static dev.sixik.unigui.xaml.logic.node.CollectionValues.put;
import static dev.sixik.unigui.xaml.logic.node.CollectionValues.remove;

/**
 * Списки, множества и словари. Коллекции неизменяемы: {@code List.Add}, {@code Map.Add} и подобные отдают новую.
 * Тип элемента автор не выбирает: он выводится из подключённой коллекции ({@code list:T}).
 */
public final class CollectionNodes {
    private CollectionNodes() {
    }

    private static Object convert(ParamType type, Object value) {
        return value == null ? type.defaultValue() : GraphRuntime.convert(type, value);
    }

    @GraphNode(id = "List.Make", title = "Make list", category = "Lists")
    public static final class MakeList extends PureNode {
        @NodeAttribute(initial = "string")
        public ParamType of = ParamType.STRING;
        @NodeAttribute(min = 0, max = 64, initial = "2")
        public int count = 1;

        @Override
        protected void ports(NodePorts ports) {
            for (int i = 0; i < count; i++) ports.input("item" + i, of.name());
            ports.output("list", of.list().name());
        }

        @Override
        protected void compute() {
            List<Object> items = new ArrayList<>(count);
            for (int i = 0; i < count; i++) items.add(convert(of, input("item" + i)));
            output("list", Collections.unmodifiableList(items));
        }
    }

    /**
     * Общая часть нод, которые принимают список.
     */
    public abstract static class ListNode extends PureNode {
        @InputPort(type = "list:T")
        public List<?> list;
    }

    @GraphNode(id = "List.Get", title = "Get item", category = "Lists")
    public static final class Get extends ListNode {
        @InputPort
        public int index;
        @OutputPort(type = "T")
        public Object result;

        @Override
        protected void compute() {
            result = index >= 0 && index < list.size() ? list.get(index) : null;
        }
    }

    @GraphNode(id = "List.Length", title = "Length", category = "Lists")
    public static final class Length extends ListNode {
        @OutputPort
        public int result;

        @Override
        protected void compute() {
            result = list.size();
        }
    }

    @GraphNode(id = "List.Contains", title = "Contains item", category = "Lists")
    public static final class Contains extends ListNode {
        @InputPort(type = "T")
        public Object item;
        @OutputPort
        public boolean result;

        @Override
        protected void compute() {
            result = indexOf(list, item) >= 0;
        }
    }

    @GraphNode(id = "List.IndexOf", title = "Find item", category = "Lists")
    public static final class IndexOf extends ListNode {
        @InputPort(type = "T")
        public Object item;
        @OutputPort
        public int result;

        @Override
        protected void compute() {
            result = indexOf(list, item);
        }
    }

    /**
     * Нода, которая отдаёт изменённую копию списка.
     */
    public abstract static class ListChange extends ListNode {
        @OutputPort(type = "list:T")
        public List<Object> result;

        @Override
        protected final void compute() {
            List<Object> copy = new ArrayList<>(list);
            change(copy);
            result = Collections.unmodifiableList(copy);
        }

        protected abstract void change(List<Object> items);
    }

    @GraphNode(id = "List.Add", title = "Add item", category = "Lists")
    public static final class Add extends ListChange {
        @InputPort(type = "T")
        public Object item;

        @Override
        protected void change(List<Object> items) {
            items.add(item);
        }
    }

    @GraphNode(id = "List.Remove", title = "Remove item", category = "Lists")
    public static final class Remove extends ListChange {
        @InputPort(type = "T")
        public Object item;

        @Override
        protected void change(List<Object> items) {
            remove(items, item);
        }
    }

    @GraphNode(id = "List.RemoveAt", title = "Remove at index", category = "Lists")
    public static final class RemoveAt extends ListChange {
        @InputPort
        public int index;

        @Override
        protected void change(List<Object> items) {
            if (index >= 0 && index < items.size()) items.remove(index);
        }
    }

    @GraphNode(id = "List.Set", title = "Replace item", category = "Lists")
    public static final class Replace extends ListChange {
        @InputPort
        public int index;
        @InputPort(type = "T")
        public Object item;

        @Override
        protected void change(List<Object> items) {
            if (index >= 0 && index < items.size()) items.set(index, item);
        }
    }

    @GraphNode(id = "List.ToSet", title = "List to set", category = "Lists")
    public static final class ToSet extends ListNode {
        @OutputPort(type = "set:T")
        public Set<Object> result;

        @Override
        protected void compute() {
            Set<Object> copy = new LinkedHashSet<>();
            for (Object item : list) if (find(copy, item) == null) copy.add(item);
            result = Collections.unmodifiableSet(copy);
        }
    }

    @GraphNode(id = "Set.Make", title = "Make set", category = "Sets")
    public static final class MakeSet extends PureNode {
        @NodeAttribute(initial = "string")
        public ParamType of = ParamType.STRING;
        @NodeAttribute(min = 0, max = 64, initial = "2")
        public int count = 1;

        @Override
        protected void ports(NodePorts ports) {
            for (int i = 0; i < count; i++) ports.input("item" + i, of.name());
            ports.output("set", of.set().name());
        }

        @Override
        protected void compute() {
            Set<Object> items = new LinkedHashSet<>();
            for (int i = 0; i < count; i++) items.add(convert(of, input("item" + i)));
            output("set", Collections.unmodifiableSet(items));
        }
    }

    /**
     * Общая часть нод, которые принимают множество.
     */
    public abstract static class SetNode extends PureNode {
        @InputPort(type = "set:T")
        public Collection<?> set;
    }

    @GraphNode(id = "Set.Add", title = "Add to set", category = "Sets")
    public static final class SetAdd extends SetNode {
        @InputPort(type = "T")
        public Object item;
        @OutputPort(type = "set:T")
        public Set<Object> result;

        @Override
        protected void compute() {
            Set<Object> copy = new LinkedHashSet<>(set);
            if (find(copy, item) == null) copy.add(item);
            result = Collections.unmodifiableSet(copy);
        }
    }

    @GraphNode(id = "Set.Remove", title = "Remove from set", category = "Sets")
    public static final class SetRemove extends SetNode {
        @InputPort(type = "T")
        public Object item;
        @OutputPort(type = "set:T")
        public Set<Object> result;

        @Override
        protected void compute() {
            Set<Object> copy = new LinkedHashSet<>(set);
            Object[] found = find(copy, item);
            if (found != null) copy.remove(found[0]);
            result = Collections.unmodifiableSet(copy);
        }
    }

    @GraphNode(id = "Set.Contains", title = "Set contains", category = "Sets")
    public static final class SetContains extends SetNode {
        @InputPort(type = "T")
        public Object item;
        @OutputPort
        public boolean result;

        @Override
        protected void compute() {
            result = find(set, item) != null;
        }
    }

    @GraphNode(id = "Set.Length", title = "Set length", category = "Sets")
    public static final class SetLength extends SetNode {
        @OutputPort
        public int result;

        @Override
        protected void compute() {
            result = set.size();
        }
    }

    @GraphNode(id = "Set.ToList", title = "Set to list", category = "Sets")
    public static final class SetToList extends SetNode {
        @OutputPort(type = "list:T")
        public List<Object> result;

        @Override
        protected void compute() {
            result = Collections.unmodifiableList(new ArrayList<>(set));
        }
    }

    /**
     * Действие над двумя множествами.
     */
    public abstract static class SetPair extends PureNode {
        @InputPort(type = "set:T")
        public Collection<?> a;
        @InputPort(type = "set:T")
        public Collection<?> b;
        @OutputPort(type = "set:T")
        public Set<Object> result;

        @Override
        protected final void compute() {
            Set<Object> copy = new LinkedHashSet<>();
            combine(copy);
            result = Collections.unmodifiableSet(copy);
        }

        protected abstract void combine(Set<Object> into);
    }

    @GraphNode(id = "Set.Union", title = "Union", category = "Sets")
    public static final class Union extends SetPair {
        @Override
        protected void combine(Set<Object> into) {
            into.addAll(a);
            for (Object item : b) if (find(into, item) == null) into.add(item);
        }
    }

    @GraphNode(id = "Set.Intersection", title = "Intersection", category = "Sets")
    public static final class Intersection extends SetPair {
        @Override
        protected void combine(Set<Object> into) {
            for (Object item : a) if (find(b, item) != null) into.add(item);
        }
    }

    @GraphNode(id = "Set.Difference", title = "Difference", category = "Sets")
    public static final class Difference extends SetPair {
        @Override
        protected void combine(Set<Object> into) {
            for (Object item : a) if (find(b, item) == null) into.add(item);
        }
    }

    @GraphNode(id = "Map.Make", title = "Make map", category = "Maps")
    public static final class MakeMap extends PureNode {
        @NodeAttribute(initial = "string")
        public ParamType keyType = ParamType.STRING;
        @NodeAttribute(initial = "string")
        public ParamType of = ParamType.STRING;
        @NodeAttribute(min = 0, max = 64, initial = "2")
        public int count = 1;

        @Override
        protected void ports(NodePorts ports) {
            ParamType map = ParamType.map(keyType, of); // тип, который ключом быть не может, отклоняется здесь
            for (int i = 0; i < count; i++) {
                ports.input("key" + i, keyType.name());
                ports.input("value" + i, of.name());
            }
            ports.output("map", map.name());
        }

        @Override
        protected void compute() {
            Map<Object, Object> entries = new LinkedHashMap<>();
            for (int i = 0; i < count; i++)
                entries.put(convert(keyType, input("key" + i)), convert(of, input("value" + i)));
            output("map", Collections.unmodifiableMap(entries));
        }
    }

    /**
     * Общая часть нод, которые принимают словарь.
     */
    public abstract static class MapNode extends PureNode {
        @InputPort(type = "map:K:V")
        public Map<?, ?> map;

        /**
         * Ключ с пина; пустой пин — это пустая строка, ноль или «ложь», а не отсутствие ключа.
         */
        protected final Object key() {
            Object value = typed("key");
            return value == null ? "" : value;
        }
    }

    @GraphNode(id = "Map.Find", title = "Find in map", category = "Maps")
    public static final class Find extends MapNode {
        @InputPort(type = "K")
        public Object key;
        @OutputPort(type = "V")
        public Object value;
        @OutputPort
        public boolean found;

        @Override
        protected void compute() {
            Object[] match = find(map.keySet(), key());
            value = match == null ? null : map.get(match[0]);
            found = match != null;
        }
    }

    @GraphNode(id = "Map.Add", title = "Add to map", category = "Maps")
    public static final class MapAdd extends MapNode {
        @InputPort(type = "K")
        public Object key;
        @InputPort(type = "V")
        public Object value;
        @OutputPort(type = "map:K:V")
        public Map<Object, Object> result;

        @Override
        protected void compute() {
            Map<Object, Object> copy = new LinkedHashMap<>(map);
            put(copy, key(), value);
            result = Collections.unmodifiableMap(copy);
        }
    }

    @GraphNode(id = "Map.Remove", title = "Remove from map", category = "Maps")
    public static final class MapRemove extends MapNode {
        @InputPort(type = "K")
        public Object key;
        @OutputPort(type = "map:K:V")
        public Map<Object, Object> result;

        @Override
        protected void compute() {
            Map<Object, Object> copy = new LinkedHashMap<>(map);
            Object[] match = find(copy.keySet(), key());
            if (match != null) copy.remove(match[0]);
            result = Collections.unmodifiableMap(copy);
        }
    }

    @GraphNode(id = "Map.Contains", title = "Map contains", category = "Maps")
    public static final class MapContains extends MapNode {
        @InputPort(type = "K")
        public Object key;
        @OutputPort
        public boolean result;

        @Override
        protected void compute() {
            result = find(map.keySet(), key()) != null;
        }
    }

    @GraphNode(id = "Map.Length", title = "Map length", category = "Maps")
    public static final class MapLength extends MapNode {
        @OutputPort
        public int result;

        @Override
        protected void compute() {
            result = map.size();
        }
    }

    @GraphNode(id = "Map.Keys", title = "Keys", category = "Maps")
    public static final class Keys extends MapNode {
        @OutputPort(type = "list:K")
        public List<Object> result;

        @Override
        protected void compute() {
            result = Collections.unmodifiableList(new ArrayList<>(map.keySet()));
        }
    }

    @GraphNode(id = "Map.Values", title = "Values", category = "Maps")
    public static final class Values extends MapNode {
        @OutputPort(type = "list:V")
        public List<Object> result;

        @Override
        protected void compute() {
            result = Collections.unmodifiableList(new ArrayList<>(map.values()));
        }
    }
}

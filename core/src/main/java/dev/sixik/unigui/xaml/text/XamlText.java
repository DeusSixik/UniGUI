package dev.sixik.unigui.xaml.text;

import dev.sixik.unigui.xaml.edit.NodePath;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Разметка документа с границами в тексте: где начинается тег, имя, атрибут и значение.
 *
 * <p>{@code XamlFormat} останавливается на первой ошибке и границ не хранит, а пока человек печатает, текст почти
 * всегда не закончен. Этот разбор никогда не падает: незакрытый тег считается закрытым там, где начинается
 * следующий или закрывается родитель, лишний закрывающий тег пропускается. По нему работают подсказки, описания под
 * курсором, исправления и связь каретки с узлом документа.</p>
 *
 * <p>Все позиции — смещения в тексте в {@code char}, конец не входит в диапазон. Объект иммутабелен.</p>
 */
public final class XamlText {
    private final String text;
    private final List<Element> elements = new ArrayList<>();
    /**
     * Диапазоны комментариев, CDATA и инструкций: внутри них разметки нет.
     */
    private final List<int[]> opaque = new ArrayList<>();

    private XamlText(String text) {
        this.text = text;
    }

    /**
     * Разбирает текст.
     *
     * @param text текст документа, в том числе незаконченный
     * @return разметка
     */
    public static XamlText scan(String text) {
        XamlText result = new XamlText(text == null ? "" : text);
        result.read();
        return result;
    }

    /**
     * @return исходный текст
     */
    public String text() {
        return text;
    }

    /**
     * @return все элементы в порядке открывающих тегов
     */
    public List<Element> elements() {
        return List.copyOf(elements);
    }

    /**
     * @return корневой элемент
     */
    public Optional<Element> root() {
        return elements.isEmpty() ? Optional.empty() : Optional.of(elements.get(0));
    }

    /**
     * Самый вложенный элемент, внутри которого стоит позиция.
     *
     * @param offset позиция в тексте
     * @return элемент
     */
    public Optional<Element> elementAt(int offset) {
        Element found = null;
        for (Element element : elements) {
            if (element.start >= offset) break;
            // Незакрытый тег «держит» каретку и сразу за собой: его ещё дописывают.
            if (offset < element.end || offset == element.end && !element.closed()) found = element;
        }
        return Optional.ofNullable(found);
    }

    /**
     * Элемент, чей открывающий тег начинается в позиции.
     *
     * @param offset позиция символа {@code <}
     * @return элемент
     */
    public Optional<Element> elementStartingAt(int offset) {
        return elements.stream().filter(element -> element.start == offset).findFirst();
    }

    /**
     * Атрибут, в который попадает позиция.
     *
     * @param offset позиция в тексте
     * @return атрибут
     */
    public Optional<Attribute> attributeAt(int offset) {
        for (Element element : elements) {
            for (Attribute attribute : element.attributes) {
                if (offset >= attribute.start && offset <= attribute.end) return Optional.of(attribute);
            }
        }
        return Optional.empty();
    }

    /**
     * Определяет, что можно написать в позиции.
     *
     * @param offset позиция каретки
     * @return место
     */
    public Place placeAt(int offset) {
        int caret = Math.max(0, Math.min(offset, text.length()));
        for (int[] range : opaque) {
            if (caret > range[0] && caret < range[1]) return new Place(Place.Kind.NONE, null, null, caret);
        }
        int word = caret;
        while (word > 0 && isNameChar(text.charAt(word - 1))) word--;
        Element around = elementAt(word).orElse(null);
        if (text.startsWith("</", word - 2)) {
            return new Place(Place.Kind.CLOSING_NAME, elementAt(word - 2).orElse(null), null, word);
        }
        if (around == null || caret <= around.start) return new Place(Place.Kind.CONTENT, around, null, word);
        if (caret <= around.nameEnd) return new Place(Place.Kind.ELEMENT_NAME, around, null, around.start + 1);
        if (caret > around.tagEnd || caret == around.tagEnd && around.terminated) {
            return new Place(around.closeStart >= 0 && caret > around.closeStart
                    ? Place.Kind.NONE : Place.Kind.CONTENT, around, null, word);
        }
        for (Attribute attribute : around.attributes) {
            if (attribute.valueStart >= 0 && caret >= attribute.valueStart && caret <= attribute.valueEnd) {
                return new Place(Place.Kind.ATTRIBUTE_VALUE, around, attribute, attribute.valueStart);
            }
            if (caret >= attribute.start && caret <= attribute.nameEnd) {
                return new Place(Place.Kind.ATTRIBUTE_NAME, around, attribute, attribute.start);
            }
        }
        boolean separated = Character.isWhitespace(text.charAt(caret - 1));
        return new Place(separated ? Place.Kind.ATTRIBUTE_NAME : Place.Kind.NONE, around, null, caret);
    }

    /**
     * Чего не хватает, чтобы закрыть тег у каретки сразу после {@code >} или {@code </}.
     *
     * @param caret позиция каретки
     * @return {@code </Name>} после {@code >}, {@code Name>} после {@code </} или пустая строка
     */
    public String closingAt(int caret) {
        boolean closing = text.startsWith("</", caret - 2);
        Element element = closing ? elementAt(caret - 2).orElse(null)
                : elements.stream().filter(item -> item.terminated && !item.selfClosing && item.tagEnd == caret)
                .findFirst().orElse(null);
        if (element == null || element.name.isEmpty()) return "";
        if (closing && caret < text.length() && isNameChar(text.charAt(caret))) return "";
        // Новый <A> внутри <A> забирает чужой закрывающий тег, и незакрытым выглядит внешний.
        boolean open = false;
        for (Element current = element; current != null; current = current.parent) {
            open |= current.name.equals(element.name) && !current.closed();
        }
        if (!open) return "";
        return closing ? element.name + ">" : "</" + element.name + ">";
    }

    /**
     * Переводит строку и колонку, как их сообщает разбор документа, в позицию.
     *
     * @param line   строка с единицы
     * @param column колонка с единицы, в {@code char}
     * @return позиция, не дальше конца строки
     */
    public int offset(int line, int column) {
        int start = 0;
        for (int current = 1; current < line; current++) {
            int next = text.indexOf('\n', start);
            if (next < 0) return text.length();
            start = next + 1;
        }
        int end = text.indexOf('\n', start);
        return Math.min(start + Math.max(0, column - 1), end < 0 ? text.length() : end);
    }

    /**
     * Отступ строки, на которой стоит позиция.
     *
     * @param offset позиция
     * @return пробелы и табуляции в начале строки
     */
    public String indentAt(int offset) {
        int start = text.lastIndexOf('\n', Math.max(0, offset - 1)) + 1;
        if (offset == 0) start = 0;
        int end = start;
        while (end < text.length() && (text.charAt(end) == ' ' || text.charAt(end) == '\t')) end++;
        return text.substring(start, end);
    }

    /**
     * @return единица отступа документа: отступ первого вложенного элемента или четыре пробела
     */
    public String indentUnit() {
        for (Element element : elements) {
            if (element.parent == null) continue;
            String outer = indentAt(element.parent.start);
            String inner = indentAt(element.start);
            if (inner.length() > outer.length() && inner.startsWith(outer)) return inner.substring(outer.length());
        }
        return "    ";
    }

    /**
     * Находит элемент по адресу узла документа.
     *
     * @param path адрес узла
     * @return элемент
     */
    public Optional<Element> find(NodePath path) {
        Element current = root().orElse(null);
        for (NodePath.Step step : path.steps()) {
            if (current == null) return Optional.empty();
            List<Element> children = step.slot() == null ? current.nodes() : current.children.stream()
                    .filter(child -> child.property() && child.member().equals(step.slot())).findFirst()
                    .map(Element::nodes).orElse(List.of());
            current = step.index() < children.size() ? children.get(step.index()) : null;
        }
        return Optional.ofNullable(current);
    }

    private static boolean isNameChar(char c) {
        return !Character.isWhitespace(c) && "/><=\"'{},".indexOf(c) < 0;
    }

    private void read() {
        List<Element> open = new ArrayList<>();
        int pos = 0;
        while (pos < text.length()) {
            int tag = text.indexOf('<', pos);
            if (tag < 0) break;
            if (text.startsWith("<!--", tag)) {
                pos = skip(tag, "-->");
            } else if (text.startsWith("<![CDATA[", tag)) {
                pos = skip(tag, "]]>");
            } else if (text.startsWith("<?", tag)) {
                pos = skip(tag, "?>");
            } else if (text.startsWith("</", tag)) {
                pos = readClosing(tag, open);
            } else {
                pos = readOpening(tag, open);
            }
        }
        for (Element element : open) element.end = text.length();
    }

    private int skip(int from, String terminator) {
        int close = text.indexOf(terminator, from);
        int end = close < 0 ? text.length() : close + terminator.length();
        // Незакрытый комментарий занимает и самый конец текста, где стоит каретка.
        opaque.add(new int[]{from, close < 0 ? end + 1 : end});
        return end;
    }

    private int readClosing(int tag, List<Element> open) {
        int nameEnd = readName(tag + 2);
        String name = text.substring(tag + 2, nameEnd);
        int end = nameEnd;
        while (end < text.length() && Character.isWhitespace(text.charAt(end))) end++;
        boolean complete = end < text.length() && text.charAt(end) == '>';
        end = complete ? end + 1 : nameEnd;
        for (int i = open.size() - 1; i >= 0; i--) {
            if (!open.get(i).name.equals(name)) continue;
            while (open.size() > i + 1) open.remove(open.size() - 1).end = tag;
            Element element = open.remove(i);
            element.closeStart = tag;
            element.end = end;
            break;
        }
        return Math.max(end, tag + 2);
    }

    private int readOpening(int tag, List<Element> open) {
        int nameEnd = readName(tag + 1);
        Element parent = open.isEmpty() ? null : open.get(open.size() - 1);
        Element element = new Element(text.substring(tag + 1, nameEnd), tag, nameEnd, parent);
        elements.add(element);
        if (parent != null) parent.children.add(element);
        int pos = nameEnd;
        while (true) {
            while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) pos++;
            if (pos >= text.length() || text.charAt(pos) == '<') {
                // Тег не дописан: следующие элементы ему не дети.
                element.tagEnd = pos;
                element.end = pos;
                return pos;
            }
            char c = text.charAt(pos);
            if (c == '>' || text.startsWith("/>", pos)) {
                element.terminated = true;
                element.selfClosing = c == '/';
                element.tagEnd = pos + (element.selfClosing ? 2 : 1);
                element.end = element.tagEnd;
                if (!element.selfClosing) open.add(element);
                return element.tagEnd;
            }
            int next = readAttribute(pos, element);
            pos = next > pos ? next : pos + 1;
        }
    }

    private int readAttribute(int start, Element element) {
        int nameEnd = readName(start);
        if (nameEnd == start) return start;
        int pos = nameEnd;
        while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) pos++;
        Attribute attribute = new Attribute(element, text.substring(start, nameEnd), start, nameEnd);
        element.attributes.add(attribute);
        if (pos >= text.length() || text.charAt(pos) != '=') {
            attribute.end = nameEnd;
            return nameEnd;
        }
        pos++;
        while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) pos++;
        if (pos >= text.length() || text.charAt(pos) != '"' && text.charAt(pos) != '\'') {
            // Значение без кавычек: запоминается до пробела, чтобы исправление могло его обернуть.
            int end = pos;
            while (end < text.length() && !Character.isWhitespace(text.charAt(end))
                    && "<>\"'".indexOf(text.charAt(end)) < 0 && !text.startsWith("/>", end)) end++;
            attribute.bareStart = pos;
            attribute.end = Math.max(end, nameEnd);
            return attribute.end;
        }
        char quote = text.charAt(pos);
        int close = text.indexOf(quote, pos + 1);
        int foreign = text.indexOf('<', pos + 1);
        attribute.valueStart = pos + 1;
        // "abc⏎ id="b": найденная кавычка открывает следующий атрибут, а не закрывает этот.
        boolean next = close > 0 && text.charAt(close - 1) == '=' && text.substring(pos, close).indexOf('\n') >= 0;
        if (close < 0 || next || foreign >= 0 && foreign < close) {
            // Кавычка не закрыта: дальше своей строки значение не тянется.
            int line = text.indexOf('\n', pos);
            int end = text.length();
            if (line >= 0) end = Math.min(end, line);
            if (foreign >= 0) end = Math.min(end, foreign);
            attribute.valueEnd = end;
            attribute.end = end;
        } else {
            attribute.quoted = true;
            attribute.valueEnd = close;
            attribute.end = close + 1;
        }
        return attribute.end;
    }

    private int readName(int from) {
        int end = from;
        while (end < text.length() && isTagNameChar(text.charAt(end))) end++;
        return end;
    }

    private static boolean isTagNameChar(char c) {
        return !Character.isWhitespace(c) && "/><=\"'".indexOf(c) < 0;
    }

    /**
     * Элемент разметки.
     */
    public static final class Element {
        private final String name;
        private final int start;
        private final int nameEnd;
        private final Element parent;
        private final List<Element> children = new ArrayList<>();
        private final List<Attribute> attributes = new ArrayList<>();
        private int tagEnd;
        private int closeStart = -1;
        private int end;
        private boolean terminated;
        private boolean selfClosing;

        private Element(String name, int start, int nameEnd, Element parent) {
            this.name = name;
            this.start = start;
            this.nameEnd = nameEnd;
            this.parent = parent;
        }

        /**
         * @return имя, как написано, с префиксом
         */
        public String name() {
            return name;
        }

        /**
         * @return имя без префикса
         */
        public String local() {
            return name.substring(name.indexOf(':') + 1);
        }

        /**
         * @return позиция символа {@code <}
         */
        public int start() {
            return start;
        }

        /**
         * @return позиция за именем
         */
        public int nameEnd() {
            return nameEnd;
        }

        /**
         * @return позиция за {@code >} открывающего тега
         */
        public int tagEnd() {
            return tagEnd;
        }

        /**
         * @return позиция закрывающего тега или {@code -1}
         */
        public int closeStart() {
            return closeStart;
        }

        /**
         * @return позиция за элементом
         */
        public int end() {
            return end;
        }

        /**
         * @return есть ли у открывающего тега {@code >}
         */
        public boolean terminated() {
            return terminated;
        }

        /**
         * @return записан ли элемент как {@code <A/>}
         */
        public boolean selfClosing() {
            return selfClosing;
        }

        /**
         * @return закрыт ли элемент
         */
        public boolean closed() {
            return selfClosing || closeStart >= 0;
        }

        /**
         * @return это property-элемент {@code <Owner.Member>}, а не узел
         */
        public boolean property() {
            return local().indexOf('.') > 0;
        }

        /**
         * @return это виджет, а не часть языка: не контракт, граф, анимация, стиль или property-элемент
         */
        public boolean widget() {
            return !property() && XamlVocabulary.of(this).isEmpty();
        }

        /**
         * @return имя свойства property-элемента
         */
        public String member() {
            return local().substring(local().indexOf('.') + 1);
        }

        /**
         * @return элемент, внутри которого лежит этот, или {@code null}
         */
        public Element parent() {
            return parent;
        }

        /**
         * @return вложенные элементы вместе с property-элементами
         */
        public List<Element> children() {
            return List.copyOf(children);
        }

        /**
         * @return вложенные элементы без property-элементов
         */
        public List<Element> nodes() {
            return children.stream().filter(child -> !child.property()).toList();
        }

        /**
         * @return атрибуты в порядке записи
         */
        public List<Attribute> attributes() {
            return List.copyOf(attributes);
        }

        /**
         * @param attributeName имя атрибута, как написано
         * @return его значение
         */
        public Optional<String> value(String attributeName) {
            return attribute(attributeName).map(Attribute::value);
        }

        /**
         * @param attributeName имя атрибута, как написано
         * @return атрибут
         */
        public Optional<Attribute> attribute(String attributeName) {
            return attributes.stream().filter(attribute -> attribute.name.equals(attributeName)).findFirst();
        }

        /**
         * @param attributeName имя без префикса
         * @return значение атрибута с префиксом или без него
         */
        public Optional<String> localValue(String attributeName) {
            return attributes.stream().filter(attribute -> attribute.local().equals(attributeName)).findFirst()
                    .map(Attribute::value);
        }

        /**
         * @return адрес узла документа; для property-элемента — адрес его владельца
         */
        public NodePath path() {
            List<NodePath.Step> steps = new ArrayList<>();
            Element current = property() ? parent : this;
            while (current != null && current.parent != null) {
                Element owner = current.parent;
                int index = owner.nodes().indexOf(current);
                steps.add(0, new NodePath.Step(owner.property() ? owner.member() : null, index));
                current = owner.property() ? owner.parent : owner;
            }
            return new NodePath(steps);
        }

        @Override
        public String toString() {
            return "<" + name + ">@" + start;
        }
    }

    /**
     * Атрибут.
     */
    public final class Attribute {
        private final Element element;
        private final String name;
        private final int start;
        private final int nameEnd;
        private int valueStart = -1;
        private int valueEnd = -1;
        private int bareStart = -1;
        private int end;
        private boolean quoted;

        private Attribute(Element element, String name, int start, int nameEnd) {
            this.element = element;
            this.name = name;
            this.start = start;
            this.nameEnd = nameEnd;
        }

        /**
         * @return элемент, которому принадлежит атрибут
         */
        public Element element() {
            return element;
        }

        /**
         * @return имя, как написано
         */
        public String name() {
            return name;
        }

        /**
         * @return имя без префикса
         */
        public String local() {
            return name.substring(name.indexOf(':') + 1);
        }

        /**
         * @return начало имени
         */
        public int start() {
            return start;
        }

        /**
         * @return позиция за именем
         */
        public int nameEnd() {
            return nameEnd;
        }

        /**
         * @return начало значения за кавычкой или {@code -1}, если кавычки нет
         */
        public int valueStart() {
            return valueStart;
        }

        /**
         * @return конец значения перед кавычкой или {@code -1}
         */
        public int valueEnd() {
            return valueEnd;
        }

        /**
         * @return начало значения, записанного без кавычек, или {@code -1}
         */
        public int bareStart() {
            return bareStart;
        }

        /**
         * @return позиция за атрибутом
         */
        public int end() {
            return end;
        }

        /**
         * @return закрыта ли кавычка значения
         */
        public boolean quoted() {
            return quoted;
        }

        /**
         * @return значение, как написано; пустая строка, если его нет
         */
        public String value() {
            if (valueStart >= 0) return text.substring(valueStart, valueEnd);
            return bareStart >= 0 ? text.substring(bareStart, end) : "";
        }
    }

    /**
     * Что пишут в позиции.
     *
     * @param kind      вид места
     * @param element   элемент вокруг: для {@link Kind#ELEMENT_NAME} и атрибутов — тот, чей это тег, для остальных —
     *                  тот, внутри которого стоит каретка; может быть {@code null}
     * @param attribute атрибут под кареткой или {@code null}
     * @param start     начало слова, имени или значения
     */
    public record Place(Kind kind, Element element, Attribute attribute, int start) {
        /**
         * Вид места.
         */
        public enum Kind {
            /**
             * Комментарий, закрытое значение и другие места, где подсказать нечего.
             */
            NONE,
            /**
             * Между тегами.
             */
            CONTENT,
            /**
             * Имя открываемого элемента.
             */
            ELEMENT_NAME,
            /**
             * Имя в закрывающем теге.
             */
            CLOSING_NAME,
            /**
             * Имя атрибута, в том числе ещё не начатое.
             */
            ATTRIBUTE_NAME,
            /**
             * Значение атрибута.
             */
            ATTRIBUTE_VALUE
        }
    }
}

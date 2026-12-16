package dev.sixik.unigui.xaml.format;

import dev.sixik.unigui.xaml.*;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * BAML: двоичный вид документа XAML. Хранит то же дерево разметки ({@link UiDocument}), что и текст, поэтому всё, что
 * читает XAML, читает и BAML: загрузчик, компоненты, структуры, паки.
 *
 * <p>Зачем: документ короче (каждое имя и значение записано один раз в таблице строк, отступов и кавычек нет) и
 * читается без разбора текста. Удобно передавать интерфейс по сети и класть в пак.</p>
 *
 * <p>Раскладка, версия 1. Числа — беззнаковые varint (по 7 бит, старший бит — «дальше ещё байт»).</p>
 * <pre>
 * "BAML" версия:u8 флаги:u8          флаги: 1 — есть позиции в исходнике
 * строки: n, затем n × (длина, байты UTF-8)
 * имена:  n, затем n × (пространство:строка, локальное:строка, префикс:строка)
 * пролог: n, n × строка               (комментарии перед корнем)
 * узел
 *
 * узел     = имя, [строка, столбец], n × (префикс:строка, uri:строка), n × свойство, n × содержимое
 * свойство = заголовок:u8, [имя владельца], имя, [строка, столбец], тело значения
 *            заголовок: бит 1 — есть владелец, бит 2 — записано элементом, биты 3–4 — вид значения
 * значение = вид:u8, тело значения
 * тело     = вид 0 литерал: строка | 1 расширение: имя, n × значение, n × (ключ:строка, значение)
 *          | 2 элементы: n × содержимое
 * содержимое = 0 узел | 1 текст:строка | 2 комментарий:строка
 * </pre>
 * <p>Строка — индекс в таблице строк, имя — в таблице имён. Позиции записаны со сдвигом на 1, чтобы «неизвестно»
 * было нулём.</p>
 *
 * <p>Чтение рассчитано на данные из чужих рук: число элементов не может превысить число оставшихся байтов, индексы
 * строк проверяются, глубина ограничена ({@link UiFormat.ReadOptions#maxDepth()}). Ошибка — {@link UiParseException}.</p>
 */
public final class Baml {
    /**
     * Версия формата.
     */
    public static final int VERSION = 1;
    /**
     * Первые байты BAML.
     */
    private static final byte[] MAGIC = {'B', 'A', 'M', 'L'};
    private static final int FLAG_LOCATIONS = 1;
    private static final int PROPERTY_OWNER = 1;
    private static final int PROPERTY_ELEMENT = 2;
    private static final int PROPERTY_KIND_SHIFT = 2;
    private static final int VALUE_LITERAL = 0;
    private static final int VALUE_EXTENSION = 1;
    private static final int VALUE_ELEMENTS = 2;
    private static final int CONTENT_NODE = 0;
    private static final int CONTENT_TEXT = 1;
    private static final int CONTENT_COMMENT = 2;

    private Baml() {
    }

    /**
     * @param data байты
     * @return {@code true}, если байты начинаются как BAML
     */
    public static boolean isBaml(byte[] data) {
        if (data == null || data.length < MAGIC.length) return false;
        for (int i = 0; i < MAGIC.length; i++) if (data[i] != MAGIC[i]) return false;
        return true;
    }

    /**
     * Записывает документ в самом коротком виде ({@link Options#COMPACT}).
     *
     * @param document документ
     * @return байты BAML
     */
    public static byte[] write(UiDocument document) {
        return write(document, Options.COMPACT);
    }

    /**
     * Записывает документ.
     *
     * @param document документ
     * @param options  что записывать
     * @return байты BAML
     */
    public static byte[] write(UiDocument document, Options options) {
        Objects.requireNonNull(document, "document");
        Options effective = options == null ? Options.COMPACT : options;
        Writer writer = new Writer(effective);
        writer.collect(document);
        return writer.finish(document);
    }

    /**
     * Превращает текст XAML в BAML.
     *
     * @param xaml текст
     * @return байты BAML
     * @throws UiParseException если текст неверен
     */
    public static byte[] compile(CharSequence xaml) {
        return write(XamlFormat.INSTANCE.read(xaml));
    }

    /**
     * Превращает текст XAML в BAML.
     *
     * @param xaml    текст
     * @param options что записывать
     * @return байты BAML
     * @throws UiParseException если текст неверен
     */
    public static byte[] compile(CharSequence xaml, Options options) {
        return write(XamlFormat.INSTANCE.read(xaml), options);
    }

    /**
     * Читает документ.
     *
     * @param data байты BAML
     * @return документ
     * @throws UiParseException если байты не BAML или повреждены
     */
    public static UiDocument read(byte[] data) {
        return read(data, UiFormat.ReadOptions.DEFAULT);
    }

    /**
     * Читает документ.
     *
     * @param data    байты BAML
     * @param options предел глубины
     * @return документ
     * @throws UiParseException если байты не BAML или повреждены
     */
    public static UiDocument read(byte[] data, UiFormat.ReadOptions options) {
        Objects.requireNonNull(data, "data");
        return new Reader(data, options == null ? UiFormat.ReadOptions.DEFAULT : options).document();
    }

    /**
     * Превращает BAML обратно в текст XAML.
     *
     * @param data байты BAML
     * @return текст
     * @throws UiParseException если байты не BAML или повреждены
     */
    public static String decompile(byte[] data) {
        return XamlFormat.INSTANCE.write(read(data));
    }

    /**
     * Читает документ из байтов, где может лежать и BAML, и текст XAML в UTF-8.
     *
     * @param data байты
     * @return документ
     * @throws UiParseException если документ неверен
     */
    public static UiDocument readAny(byte[] data) {
        if (isBaml(data)) return read(data);
        return XamlFormat.INSTANCE.read(new String(data, StandardCharsets.UTF_8));
    }

    /**
     * Текст XAML из байтов, где может лежать и BAML, и текст XAML: BAML превращается в текст, текст отдаётся как есть.
     *
     * @param data байты
     * @return текст XAML
     * @throws UiParseException если это повреждённый BAML
     */
    public static String textOf(byte[] data) {
        return isBaml(data) ? decompile(data) : new String(data, StandardCharsets.UTF_8);
    }

    /**
     * Настройки записи.
     *
     * @param locations записывать ли строку и столбец исходника: с ними ошибки загрузки указывают место в XAML
     * @param comments  записывать ли комментарии
     */
    public record Options(boolean locations, boolean comments) {
        /**
         * Самый короткий вид: без позиций и комментариев. Для сети и паков.
         */
        public static final Options COMPACT = new Options(false, false);
        /**
         * Всё, что есть в дереве: обратное превращение в XAML даёт тот же документ с комментариями.
         */
        public static final Options EXACT = new Options(true, true);
    }

    private static final class Writer {
        private final Options options;
        private final Map<String, Integer> strings = new LinkedHashMap<>();
        /**
         * Имена с префиксом: {@link UiName#equals} префикс не сравнивает, а в документе он нужен.
         */
        private final Map<List<String>, Integer> names = new LinkedHashMap<>();
        private final ByteArrayOutputStream body = new ByteArrayOutputStream();

        Writer(Options options) {
            this.options = options;
        }

        private static List<String> key(UiName name) {
            return List.of(name.namespace(), name.local(), name.prefix());
        }

        private static int kind(UiValue value) {
            if (value instanceof UiValue.Literal) return VALUE_LITERAL;
            return value instanceof UiValue.Extension ? VALUE_EXTENSION : VALUE_ELEMENTS;
        }

        private static void varint(ByteArrayOutputStream out, int value) {
            int rest = value;
            while ((rest & ~0x7F) != 0) {
                out.write((rest & 0x7F) | 0x80);
                rest >>>= 7;
            }
            out.write(rest);
        }

        /**
         * Первый проход: собрать строки в порядке появления, чтобы частые имена получили короткие номера.
         */
        void collect(UiDocument document) {
            if (options.comments()) for (String comment : document.prologComments()) string(comment);
            collect(document.root());
        }

        private void collect(UiNode node) {
            name(node.type());
            node.namespaces().forEach((prefix, uri) -> {
                string(prefix);
                string(uri);
            });
            for (UiProperty property : node.properties()) {
                if (property.owner() != null) name(property.owner());
                name(property.name());
                collect(property.value());
            }
            for (UiContent item : node.content()) collect(item);
        }

        private void collect(UiValue value) {
            if (value instanceof UiValue.Literal matchedLiteral1) {
                string(matchedLiteral1.text());
            } else if (value instanceof UiValue.Extension matchedExtension2) {
                name(matchedExtension2.name());
                for (UiValue item : matchedExtension2.positional()) collect(item);
                matchedExtension2.named().forEach((key, item) -> {
                    string(key);
                    collect(item);
                });
            } else if (value instanceof UiValue.Elements matchedElements3) {
                for (UiContent item : matchedElements3.content()) collect(item);
            }
        }

        private void collect(UiContent item) {
            if (item instanceof UiNode node) collect(node);
            else if (item instanceof UiContent.Text matchedText4) string(matchedText4.value());
            else if (item instanceof UiContent.Comment matchedComment5 && options.comments())
                string(matchedComment5.value());
        }

        private void name(UiName name) {
            string(name.namespace());
            string(name.local());
            string(name.prefix());
            names.computeIfAbsent(key(name), ignored -> names.size());
        }

        private int string(String text) {
            return strings.computeIfAbsent(text, ignored -> strings.size());
        }

        byte[] finish(UiDocument document) {
            List<String> prolog = options.comments() ? document.prologComments() : List.of();
            varint(prolog.size());
            for (String comment : prolog) varint(strings.get(comment));
            node(document.root());

            ByteArrayOutputStream out = new ByteArrayOutputStream(body.size() + strings.size() * 8 + 16);
            out.writeBytes(MAGIC);
            out.write(VERSION);
            out.write(options.locations() ? FLAG_LOCATIONS : 0);
            varint(out, strings.size());
            for (String text : strings.keySet()) {
                byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
                varint(out, bytes.length);
                out.writeBytes(bytes);
            }
            varint(out, names.size());
            for (List<String> name : names.keySet()) for (String part : name) varint(out, strings.get(part));
            out.writeBytes(body.toByteArray());
            return out.toByteArray();
        }

        private void node(UiNode node) {
            writeName(node.type());
            location(node.location());
            varint(node.namespaces().size());
            node.namespaces().forEach((prefix, uri) -> {
                varint(strings.get(prefix));
                varint(strings.get(uri));
            });
            varint(node.properties().size());
            for (UiProperty property : node.properties()) {
                int flags = (property.owner() != null ? PROPERTY_OWNER : 0)
                        | (property.form() == UiProperty.Form.ELEMENT ? PROPERTY_ELEMENT : 0)
                        | kind(property.value()) << PROPERTY_KIND_SHIFT;
                body.write(flags);
                if (property.owner() != null) writeName(property.owner());
                writeName(property.name());
                location(property.location());
                valueBody(property.value());
            }
            content(node.content());
        }

        private void content(List<UiContent> content) {
            int count = 0;
            for (UiContent item : content) if (options.comments() || !(item instanceof UiContent.Comment)) count++;
            varint(count);
            for (UiContent item : content) {
                if (item instanceof UiNode child) {
                    body.write(CONTENT_NODE);
                    node(child);
                } else if (item instanceof UiContent.Text matchedText6) {
                    body.write(CONTENT_TEXT);
                    varint(strings.get(matchedText6.value()));
                } else if (item instanceof UiContent.Comment matchedComment7 && options.comments()) {
                    body.write(CONTENT_COMMENT);
                    varint(strings.get(matchedComment7.value()));
                }
            }
        }

        private void value(UiValue value) {
            body.write(kind(value));
            valueBody(value);
        }

        private void valueBody(UiValue value) {
            if (value instanceof UiValue.Literal matchedLiteral8) {
                varint(strings.get(matchedLiteral8.text()));
            } else if (value instanceof UiValue.Extension matchedExtension9) {
                writeName(matchedExtension9.name());
                varint(matchedExtension9.positional().size());
                for (UiValue item : matchedExtension9.positional()) value(item);
                varint(matchedExtension9.named().size());
                matchedExtension9.named().forEach((key, item) -> {
                    varint(strings.get(key));
                    value(item);
                });
            } else if (value instanceof UiValue.Elements matchedElements10) {
                content(matchedElements10.content());
            }
        }

        private void writeName(UiName name) {
            varint(names.get(key(name)));
        }

        private void location(SourceLocation location) {
            if (!options.locations()) return;
            varint(location.known() ? location.line() + 1 : 0);
            varint(location.known() ? location.column() + 1 : 0);
        }

        private void varint(int value) {
            varint(body, value);
        }
    }

    private static final class Reader {
        private final byte[] data;
        private final int maxDepth;
        private int position;
        private boolean locations;
        private String[] strings;
        private UiName[] names;

        Reader(byte[] data, UiFormat.ReadOptions options) {
            this.data = data;
            this.maxDepth = options.maxDepth();
        }

        UiDocument document() {
            if (!isBaml(data)) throw fail("The data is not BAML.");
            position = MAGIC.length;
            int version = u8();
            if (version != VERSION)
                throw fail("BAML version " + version + " is not supported; expected " + VERSION + ".");
            int flags = u8();
            if ((flags & ~FLAG_LOCATIONS) != 0) throw fail("Unknown BAML flags " + flags + ".");
            locations = (flags & FLAG_LOCATIONS) != 0;
            int count = count();
            strings = new String[count];
            for (int i = 0; i < count; i++) {
                int length = count();
                strings[i] = new String(data, position, length, StandardCharsets.UTF_8);
                position += length;
            }
            int nameCount = count();
            names = new UiName[nameCount];
            for (int i = 0; i < nameCount; i++) {
                String namespace = string();
                String local = string();
                String prefix = string();
                if (local.isEmpty()) throw fail("A name has an empty local part.");
                names[i] = new UiName(namespace, local, prefix);
            }
            int prologSize = count();
            List<String> prolog = new ArrayList<>(prologSize);
            for (int i = 0; i < prologSize; i++) prolog.add(string());
            UiNode root = node(0);
            if (position != data.length) throw fail("Unexpected bytes after the root element.");
            return new UiDocument(root, prolog);
        }

        private UiNode node(int depth) {
            if (depth > maxDepth) throw fail("Elements are nested deeper than " + maxDepth + " levels.");
            UiNode node = new UiNode(name());
            node.location(location());
            int namespaces = count();
            for (int i = 0; i < namespaces; i++) node.declareNamespace(string(), string());
            int properties = count();
            for (int i = 0; i < properties; i++) {
                int flags = u8();
                if ((flags & ~(PROPERTY_OWNER | PROPERTY_ELEMENT | 3 << PROPERTY_KIND_SHIFT)) != 0) {
                    throw fail("Unknown property flags " + flags + ".");
                }
                UiName owner = (flags & PROPERTY_OWNER) != 0 ? name() : null;
                UiName name = name();
                SourceLocation location = location();
                UiValue value = valueBody(flags >> PROPERTY_KIND_SHIFT, depth);
                node.set(new UiProperty(name, owner, value,
                        (flags & PROPERTY_ELEMENT) != 0 ? UiProperty.Form.ELEMENT : UiProperty.Form.ATTRIBUTE, location));
            }
            for (UiContent item : content(depth)) node.add(item);
            return node;
        }

        private List<UiContent> content(int depth) {
            int count = count();
            List<UiContent> content = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                int kind = u8();
                content.add(switch (kind) {
                    case CONTENT_NODE -> node(depth + 1);
                    case CONTENT_TEXT -> new UiContent.Text(string());
                    case CONTENT_COMMENT -> new UiContent.Comment(string());
                    default -> throw fail("Unknown content kind " + kind + ".");
                });
            }
            return content;
        }

        private UiValue value(int depth) {
            return valueBody(u8(), depth);
        }

        private UiValue valueBody(int kind, int depth) {
            if (depth > maxDepth) throw fail("Values are nested deeper than " + maxDepth + " levels.");
            return switch (kind) {
                case VALUE_LITERAL -> new UiValue.Literal(string());
                case VALUE_EXTENSION -> {
                    UiName name = name();
                    int positionalCount = count();
                    List<UiValue> positional = new ArrayList<>(positionalCount);
                    for (int i = 0; i < positionalCount; i++) positional.add(value(depth + 1));
                    int namedCount = count();
                    Map<String, UiValue> named = new LinkedHashMap<>();
                    for (int i = 0; i < namedCount; i++) {
                        String key = string();
                        if (named.put(key, value(depth + 1)) != null)
                            throw fail("Argument '" + key + "' is given twice.");
                    }
                    yield new UiValue.Extension(name, positional, named);
                }
                case VALUE_ELEMENTS -> new UiValue.Elements(content(depth));
                default -> throw fail("Unknown value kind " + kind + ".");
            };
        }

        private UiName name() {
            int index = varint();
            if (index >= names.length)
                throw fail("Name index " + index + " is out of the table of " + names.length + ".");
            return names[index];
        }

        private SourceLocation location() {
            if (!locations) return SourceLocation.UNKNOWN;
            int line = varint();
            int column = varint();
            return line == 0 ? SourceLocation.UNKNOWN : new SourceLocation(line - 1, column - 1);
        }

        private String string() {
            int index = varint();
            if (index >= strings.length)
                throw fail("String index " + index + " is out of the table of " + strings.length + ".");
            return strings[index];
        }

        /**
         * Число элементов: каждый занимает хотя бы байт, поэтому больше оставшихся байтов быть не может.
         */
        private int count() {
            int count = varint();
            if (count > data.length - position) throw fail("A count of " + count + " is larger than the data left.");
            return count;
        }

        private int u8() {
            if (position >= data.length) throw fail("The data ends too early.");
            return data[position++] & 0xFF;
        }

        private int varint() {
            int value = 0;
            for (int shift = 0; shift < 32; shift += 7) {
                int next = u8();
                value |= (next & 0x7F) << shift;
                if ((next & 0x80) == 0) {
                    if (value < 0) throw fail("A number is out of range.");
                    return value;
                }
            }
            throw fail("A number is too long.");
        }

        private UiParseException fail(String reason) {
            return new UiParseException("Bad BAML at byte " + position + ": " + reason, SourceLocation.UNKNOWN);
        }
    }
}

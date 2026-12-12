package dev.sixik.unigui.xaml.project;

import dev.sixik.unigui.xaml.component.Contract;
import dev.sixik.unigui.xaml.component.WidgetRoot;
import dev.sixik.unigui.xaml.edit.NodePath;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.logic.NodeCatalog;
import dev.sixik.unigui.xaml.text.XamlText;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Поиск по документам проекта: виджеты, записи контракта, функции, анимации, ноды графов и остальной текст.
 *
 * <p>Ищется подстрока без учёта регистра. Одно место документа даёт одну находку: виджет, у которого совпали и имя, и
 * текст, встречается в списке один раз. Документ с ошибкой разбора тоже просматривается, потому что поиск идёт по
 * разметке текста, а не по дереву.</p>
 *
 * <p>Разбор документов запоминается до смены их текста, поэтому один объект служит всё время работы окна.</p>
 */
public final class ProjectSearch {
    /**
     * Сколько находок возвращается: длиннее список всё равно не просматривают.
     */
    public static final int LIMIT = 500;

    private static final Set<String> PLACEMENT = Set.of("X", "Y", "Width", "Height");

    /**
     * Вид находки.
     */
    public enum Kind {
        /**
         * Файл проекта.
         */
        FILE,
        /**
         * Виджет.
         */
        WIDGET,
        /**
         * Параметр, переменная, событие или поле структуры.
         */
        VARIABLE,
        /**
         * Функция графа.
         */
        FUNCTION,
        /**
         * Анимация.
         */
        ANIMATION,
        /**
         * Нода графа.
         */
        NODE,
        /**
         * Рамка с комментарием в графе.
         */
        COMMENT,
        /**
         * Остальной текст: стили, комментарии XAML.
         */
        TEXT
    }

    /**
     * Что просматривается.
     *
     * @param path путь файла
     * @param text текст документа или {@code null}, если это ресурс: у него ищется только имя
     */
    public record Source(String path, String text) {
    }

    /**
     * Найденное место.
     *
     * @param path    файл
     * @param kind    вид
     * @param title   подпись: тег с идентификатором, имя записи, заголовок ноды, строка текста
     * @param match   где совпало, если не в подписи: {@code text="Buy"}; иначе пустая строка
     * @param element имя элемента XAML: {@code Param}, {@code Node}, {@code Button}; у файла пустое
     * @param name    имя записи или идентификатор ноды; у остальных пустое
     * @param graph   функция, в которой лежит находка; пустая строка для графа событий и всего вне графов
     * @param widget  адрес виджета; у остальных {@code null}
     * @param line    строка с единицы
     * @param column  колонка с единицы
     */
    public record Hit(String path, Kind kind, String title, String match, String element, String name, String graph,
                      NodePath widget, int line, int column) {
    }

    /**
     * Итог поиска.
     *
     * @param hits      находки: по файлам, внутри файла сверху вниз
     * @param truncated {@code true}, если нашлось больше {@link #LIMIT}
     */
    public record Result(List<Hit> hits, boolean truncated) {
        public Result {
            hits = List.copyOf(hits);
        }
    }

    private record Parsed(String text, XamlText markup, Contract contract) {
    }

    private final Map<String, Parsed> parsed = new HashMap<>();

    /**
     * @param project проект
     * @return все его файлы; документы с учётом несохранённых правок
     */
    public static List<Source> sources(Project project) {
        return project.entries().stream().map(entry -> new Source(entry.path(),
                entry.kind().document() ? project.text(entry.path()).orElse("") : null)).toList();
    }

    /**
     * Ищет подстроку.
     *
     * @param sources что просматривать
     * @param query   искомый текст; пробелы по краям не учитываются
     * @return находки; пусто, если искать нечего
     */
    public Result search(List<Source> sources, String query) {
        return search(sources, query, EnumSet.allOf(Kind.class));
    }

    /**
     * Ищет подстроку среди мест нужных видов.
     *
     * @param sources что просматривать
     * @param query   искомый текст; пробелы по краям не учитываются
     * @param kinds   какие виды находок нужны
     * @return находки; пусто, если искать нечего
     */
    public Result search(List<Source> sources, String query, Set<Kind> kinds) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) return new Result(List.of(), false);
        List<Hit> hits = new ArrayList<>();
        for (Source source : sources) {
            String file = source.path().substring(source.path().lastIndexOf('/') + 1);
            if (kinds.contains(Kind.FILE) && contains(file, needle)) {
                hits.add(new Hit(source.path(), Kind.FILE, file, "", "", "", "", null, 1, 1));
            }
            if (source.text() != null) new Scan(source.path(), parse(source), needle, kinds, hits).run();
            if (hits.size() > LIMIT) return new Result(hits.subList(0, LIMIT), true);
        }
        return new Result(hits, false);
    }

    private Parsed parse(Source source) {
        Parsed known = parsed.get(source.path());
        if (known != null && known.text().equals(source.text())) return known;
        Contract contract;
        try {
            contract = WidgetRoot.contract(XamlFormat.INSTANCE.read(source.text()).root());
        } catch (RuntimeException unreadable) {
            contract = Contract.empty(); // без контракта у нод остаются общие заголовки
        }
        Parsed next = new Parsed(source.text(), XamlText.scan(source.text()), contract);
        parsed.put(source.path(), next);
        return next;
    }

    private static boolean contains(String text, String needle) {
        return text.toLowerCase(Locale.ROOT).contains(needle);
    }

    /**
     * Просмотр одного документа.
     */
    private static final class Scan {
        private final String path;
        private final Parsed document;
        private final String needle;
        private final Set<Kind> kinds;
        private final List<Hit> hits;
        private final Set<XamlText.Element> animations = new HashSet<>();

        private Scan(String path, Parsed document, String needle, Set<Kind> kinds, List<Hit> hits) {
            this.path = path;
            this.document = document;
            this.needle = needle;
            this.kinds = kinds;
            this.hits = hits;
        }

        private void run() {
            for (XamlText.Element element : document.markup().elements()) {
                if (hits.size() > LIMIT) return;
                if (!element.property()) visit(element);
                comments(element);
            }
        }

        private void visit(XamlText.Element element) {
            String section = section(element);
            String tag = element.local();
            String name = element.localValue("Name").orElse("");
            switch (section) {
                case "Contract" -> entry(element, Kind.VARIABLE, name, "");
                case "Functions" -> {
                    if (tag.equals("Function")) entry(element, Kind.FUNCTION, name, "");
                    else if (tag.equals("Var")) entry(element, Kind.VARIABLE, name, function(element));
                    else graph(element, function(element));
                }
                case "Graph" -> graph(element, "");
                case "Animations" -> animation(element);
                default -> {
                    if (tag.equals("Field") && element.parent() != null && element.parent().local().equals("Struct")) {
                        entry(element, Kind.VARIABLE, name, "");
                    } else if (element.widget()) widget(element);
                    else plain(element);
                }
            }
        }

        private void graph(XamlText.Element element, String function) {
            if (element.local().equals("Comment")) {
                String text = element.localValue("Text").orElse("");
                if (contains(text, needle)) {
                    add(element, Kind.COMMENT, text, "", element.localValue("Id").orElse(""), function, null);
                }
                return;
            }
            // Провод только повторяет имена нод, которые он соединяет.
            if (!element.local().equals("Node")) return;
            Map<String, String> attributes = new LinkedHashMap<>();
            for (XamlText.Attribute attribute : element.attributes())
                attributes.put(attribute.local(), attribute.value());
            String type = attributes.getOrDefault("Type", "");
            String title = NodeCatalog.titleOf(document.contract(), type, attributes);
            Optional<String> match = contains(title, needle) ? Optional.of("") : inValues(element);
            match.ifPresent(where -> add(element, Kind.NODE, title, where, attributes.getOrDefault("Id", ""), function, null));
        }

        private void entry(XamlText.Element element, Kind kind, String name, String function) {
            Optional<String> match = contains(name, needle) ? Optional.of("") : inValues(element);
            match.ifPresent(where -> add(element, kind, name, where, name, function, null));
        }

        /**
         * Дорожки и ключи показывает их анимация: находка одна на всю анимацию.
         */
        private void animation(XamlText.Element element) {
            XamlText.Element owner = element;
            while (owner != null && !owner.local().equals("Animation")) owner = owner.parent();
            if (owner == null || animations.contains(owner)) return;
            String name = owner.localValue("Name").orElse("");
            Optional<String> match = owner == element && contains(name, needle) ? Optional.of("") : inValues(element);
            if (match.isEmpty()) return;
            animations.add(owner);
            add(owner, Kind.ANIMATION, name, match.get(), name, "", null);
        }

        private void widget(XamlText.Element element) {
            String id = element.localValue("id").orElse("");
            String title = id.isBlank() ? element.local() : element.local() + " #" + id;
            Optional<String> match = contains(title, needle) ? Optional.of("") : inAttributes(element);
            if (match.isEmpty()) match = literal(element);
            match.ifPresent(where -> add(element, Kind.WIDGET, title, where, "", "", element.path()));
        }

        private void plain(XamlText.Element element) {
            // Имя корня повторяет имя файла, а остальные разделы названий без атрибутов не имеют.
            Optional<String> match = inAttributes(element);
            if (match.isEmpty()) match = literal(element);
            match.ifPresent(where -> text(element.start()));
        }

        private void text(int offset) {
            String all = document.text();
            int from = all.lastIndexOf('\n', Math.max(0, offset - 1)) + 1;
            int to = all.indexOf('\n', offset);
            add(offset, Kind.TEXT, all.substring(from, to < 0 ? all.length() : to).strip(), "", "", "", "", null);
        }

        /**
         * Имена и значения атрибутов; {@code id} виджета уже есть в его подписи.
         */
        private Optional<String> inAttributes(XamlText.Element element) {
            for (XamlText.Attribute attribute : element.attributes()) {
                if (attribute.name().startsWith("xmlns") || attribute.local().equals("id")) continue;
                String written = written(attribute);
                if (contains(attribute.value(), needle) || contains(attribute.local(), needle)
                        || needle.indexOf('=') >= 0 && contains(written, needle)) return Optional.of(written);
            }
            return Optional.empty();
        }

        /**
         * Только значения: имена атрибутов языка одинаковы у всех нод и записей.
         */
        private Optional<String> inValues(XamlText.Element element) {
            for (XamlText.Attribute attribute : element.attributes()) {
                if (element.local().equals("Node") && PLACEMENT.contains(attribute.local())) continue;
                if (contains(attribute.value(), needle)) return Optional.of(written(attribute));
            }
            return Optional.empty();
        }

        private static String written(XamlText.Attribute attribute) {
            return attribute.name() + "=\"" + attribute.value() + "\"";
        }

        /**
         * Текст между тегами самого элемента и его property-элементов.
         */
        private Optional<String> literal(XamlText.Element element) {
            for (String part : gaps(element, false).values()) {
                if (contains(part, needle)) return Optional.of(line(part));
            }
            for (XamlText.Element child : element.children()) {
                if (!child.property()) continue;
                Optional<String> inside = literal(child);
                if (inside.isPresent()) return inside;
            }
            return Optional.empty();
        }

        private void comments(XamlText.Element element) {
            gaps(element, true).forEach((start, comment) -> {
                int at = comment.toLowerCase(Locale.ROOT).indexOf(needle);
                if (at >= 0) text(start + at);
            });
        }

        /**
         * Куски между вложенными элементами: комментарии или, наоборот, всё кроме них. Ключ — позиция в тексте.
         */
        private Map<Integer, String> gaps(XamlText.Element element, boolean comments) {
            Map<Integer, String> parts = new LinkedHashMap<>();
            if (element.selfClosing() || !element.terminated()) return parts;
            int from = element.tagEnd();
            for (XamlText.Element child : element.children()) {
                split(from, child.start(), comments, parts);
                from = Math.max(from, child.end());
            }
            split(from, element.closeStart() >= 0 ? element.closeStart() : element.end(), comments, parts);
            return parts;
        }

        private void split(int from, int to, boolean comments, Map<Integer, String> parts) {
            String all = document.text();
            while (from < to) {
                int open = all.indexOf("<!--", from);
                if (open < 0 || open >= to) open = to;
                if (!comments && open > from) parts.put(from, all.substring(from, open));
                if (open == to) return;
                int close = all.indexOf("-->", open);
                int end = close < 0 || close > to ? to : close;
                if (comments) parts.put(open + 4, all.substring(Math.min(open + 4, end), end));
                from = end == to ? to : end + 3;
            }
        }

        private String line(String part) {
            for (String line : part.split("\n")) if (contains(line, needle)) return line.strip();
            return part.strip();
        }

        /**
         * @return раздел компонента, в котором лежит элемент, или пустая строка для виджетов
         */
        private static String section(XamlText.Element element) {
            for (XamlText.Element up = element.parent(); up != null; up = up.parent()) {
                if (up.property() && up.local().startsWith("Component.")) return up.member();
            }
            return "";
        }

        private static String function(XamlText.Element element) {
            XamlText.Element up = element;
            while (up != null && !up.local().equals("Function")) up = up.parent();
            return up == null ? "" : up.localValue("Name").orElse("");
        }

        private void add(XamlText.Element element, Kind kind, String title, String match, String name, String graph,
                         NodePath widget) {
            add(element.start(), kind, title, match, element.local(), name, graph, widget);
        }

        private void add(int offset, Kind kind, String title, String match, String element, String name, String graph,
                         NodePath widget) {
            if (!kinds.contains(kind)) return;
            int line = 1;
            int start = 0;
            String all = document.text();
            for (int next = all.indexOf('\n'); next >= 0 && next < offset; next = all.indexOf('\n', start)) {
                line++;
                start = next + 1;
            }
            hits.add(new Hit(path, kind, title, match, element, name, graph, widget, line, offset - start + 1));
        }
    }
}

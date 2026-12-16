package dev.sixik.unigui.widgets.interaction;

import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Совпадения с запросом в одном тексте; пустые совпадения регулярного выражения не считаются.
 */
final class CodeSearch {
    private static final String WORD = "[\\p{L}\\p{N}_]";
    /**
     * Сколько ищет регулярное выражение, прежде чем поиск прервётся, нс.
     */
    private static final long TIME_LIMIT = 250_000_000L;

    private final String text;
    private final CodeSearchQuery query;
    private final Pattern pattern;
    private final String problem;
    private int[] starts = new int[16];
    private int[] ends = new int[16];
    private int count;

    private CodeSearch(String text, CodeSearchQuery query) {
        this.text = text;
        this.query = query;
        Pattern compiled = null;
        String failure = "";
        try {
            compiled = compile(query);
            Matcher matcher = compiled.matcher(new Limited(text));
            while (matcher.find()) if (matcher.end() > matcher.start()) add(matcher.start(), matcher.end());
        } catch (PatternSyntaxException invalid) {
            failure = "Bad expression";
        } catch (TooSlow | StackOverflowError slow) {
            count = 0;
            failure = "Too slow";
        }
        pattern = compiled;
        problem = failure;
    }

    /**
     * @param text  где искать
     * @param query что искать
     * @return совпадения; у пустого запроса их нет
     */
    static CodeSearch run(String text, CodeSearchQuery query) {
        return new CodeSearch(query.text().isEmpty() ? "" : text, query);
    }

    private static Pattern compile(CodeSearchQuery query) {
        int flags = Pattern.MULTILINE | (query.matchCase() ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        String source = query.regex() ? query.text() : Pattern.quote(query.text());
        Pattern plain = Pattern.compile(source, flags);
        // Границы добавляются после проверки: лишняя скобка в выражении не должна сойтись с нашей.
        return query.wholeWord() ? Pattern.compile("(?<!" + WORD + ")(?:" + source + ")(?!" + WORD + ")", flags) : plain;
    }

    /**
     * Подставляет группы сам, а не через {@code appendReplacement}: тот заодно дописывает весь текст до совпадения.
     */
    private static String expand(Matcher matcher, String template) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < template.length(); i++) {
            char c = template.charAt(i);
            if (c == '\\' && i + 1 < template.length()) {
                char next = template.charAt(++i);
                out.append(next == 'n' ? '\n' : next == 't' ? '\t' : next);
            } else if (c == '$' && i + 1 < template.length() && isDigit(template.charAt(i + 1))) {
                int group = template.charAt(++i) - '0';
                if (group > matcher.groupCount()) throw new IllegalArgumentException("No group $" + group);
                // $12 — группа 12, только если она есть; иначе группа 1 и цифра 2.
                while (i + 1 < template.length() && isDigit(template.charAt(i + 1))
                        && group * 10 + template.charAt(i + 1) - '0' <= matcher.groupCount()) {
                    group = group * 10 + template.charAt(++i) - '0';
                }
                if (matcher.group(group) != null) out.append(matcher.group(group));
            } else if (c == '$' && template.startsWith("{", i + 1) && template.indexOf('}', i) > 0) {
                int close = template.indexOf('}', i);
                String value = matcher.group(template.substring(i + 2, close)); // чужое имя — IllegalArgumentException
                if (value != null) out.append(value);
                i = close;
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private void add(int start, int end) {
        if (count == starts.length) {
            starts = Arrays.copyOf(starts, count * 2);
            ends = Arrays.copyOf(ends, count * 2);
        }
        starts[count] = start;
        ends[count++] = end;
    }

    /**
     * @return число совпадений
     */
    int count() {
        return count;
    }

    int start(int index) {
        return starts[index];
    }

    int end(int index) {
        return ends[index];
    }

    /**
     * @return почему искать не удалось, или пустая строка
     */
    String problem() {
        return problem;
    }

    /**
     * @return первое совпадение, которое начинается не раньше позиции, или {@link #count()}
     */
    int firstFrom(int position) {
        int found = Arrays.binarySearch(starts, 0, count, position);
        return found >= 0 ? found : -found - 1;
    }

    /**
     * @return совпадение с такими границами или {@code -1}
     */
    int at(int start, int end) {
        int found = Arrays.binarySearch(starts, 0, count, start);
        return found >= 0 && ends[found] == end ? found : -1;
    }

    /**
     * Чем заменить совпадение. При поиске по выражению работают {@code $1}, <code>${имя}</code>, {@code \n} и
     * {@code \t}.
     *
     * @param index    совпадение
     * @param template шаблон замены
     * @return готовый текст
     * @throws IllegalArgumentException если шаблон ссылается на группу, которой в выражении нет
     */
    String replacement(int index, String template) {
        if (!query.regex()) return template;
        Matcher matcher = pattern.matcher(new Limited(text));
        return matcher.find(starts[index]) ? expand(matcher, template) : template;
    }

    /**
     * Текст от первого до последнего совпадения, в котором они заменены.
     *
     * @param template шаблон замены
     * @param position позиция в исходном тексте
     * @param moved    получает в нулевой элемент место этой позиции после замены
     * @return новый текст
     * @throws IllegalArgumentException если шаблон ссылается на группу, которой в выражении нет
     */
    String replaceAll(String template, int position, int[] moved) {
        Matcher matcher = query.regex() ? pattern.matcher(new Limited(text)) : null;
        StringBuilder out = new StringBuilder(ends[count - 1] - starts[0]);
        int shift = 0;
        moved[0] = position;
        for (int i = 0; i < count; i++) {
            if (i > 0) out.append(text, ends[i - 1], starts[i]);
            String value = template;
            if (matcher != null) {
                // Те же совпадения, что и при поиске: пустые пропускаются.
                boolean found = matcher.find();
                while (found && matcher.end() == matcher.start()) found = matcher.find();
                if (found) value = expand(matcher, template);
            }
            out.append(value);
            int change = value.length() - (ends[i] - starts[i]);
            if (position >= ends[i]) moved[0] = position + shift + change;
            else if (position > starts[i]) moved[0] = starts[i] + shift + value.length();
            shift += change;
        }
        return out.toString();
    }

    private static final class TooSlow extends RuntimeException {
        private TooSlow() {
            super("The expression takes too long", null, false, false);
        }
    }

    /**
     * Текст, который прерывает слишком долгий разбор: неудачное выражение иначе остановило бы игру.
     */
    private static final class Limited implements CharSequence {
        private final String text;
        private final long deadline = System.nanoTime() + TIME_LIMIT;
        private int reads;

        private Limited(String text) {
            this.text = text;
        }

        @Override
        public int length() {
            return text.length();
        }

        @Override
        public char charAt(int index) {
            if ((++reads & 0xFFFF) == 0 && System.nanoTime() > deadline) throw new TooSlow();
            return text.charAt(index);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            return text.substring(start, end);
        }

        @Override
        public String toString() {
            return text;
        }
    }
}

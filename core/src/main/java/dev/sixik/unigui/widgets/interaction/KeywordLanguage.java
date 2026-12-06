package dev.sixik.unigui.widgets.interaction;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Простой язык по спискам слов, например для скриптов модов. Подсвечивает ключевые слова, константы, типы,
 * числа, строки, комментарии, операторы и имена перед {@code (} как вызовы функций.
 *
 * <pre>{@code
 * CodeLanguage script = KeywordLanguage.builder("myscript")
 *         .displayName("My Script")
 *         .keywords("if", "else", "while", "return", "fn")
 *         .constants("true", "false", "nil")
 *         .lineComment("#")
 *         .build();
 * CodeLanguages.register(script);
 * }</pre>
 */
public final class KeywordLanguage implements CodeLanguage {
    private static final String OPERATORS = "+-*/%=<>!&|^~?:";
    private static final String PUNCTUATION = "()[]{},;.";
    private static final TokenStyle ANNOTATION = TokenStyle.of(TokenKind.TYPE + ".annotation");
    private static final int NORMAL = 0;
    private static final int BLOCK_COMMENT = 1;

    private final String id;
    private final String displayName;
    private final List<String> fileExtensions;
    private final Set<String> keywords;
    private final Set<String> constants;
    private final Set<String> types;
    private final boolean caseSensitive;
    private final boolean highlightCalls;
    private final boolean capitalizedTypes;
    /** Префикс аннотаций ({@code '@'}) или {@code 0}. */
    private final char annotationPrefix;
    private final String quotes;
    private final CodeEditingRules rules;
    private final CodeValidator validator;
    private final CompletionProvider completionProvider;
    private final Tokenizer tokenizer = new Tokenizer();

    private KeywordLanguage(Builder builder) {
        id = builder.id;
        displayName = builder.displayName == null ? builder.id : builder.displayName;
        fileExtensions = List.copyOf(builder.fileExtensions);
        caseSensitive = builder.caseSensitive;
        keywords = normalize(builder.keywords);
        constants = normalize(builder.constants);
        types = normalize(builder.types);
        highlightCalls = builder.highlightCalls;
        capitalizedTypes = builder.capitalizedTypes;
        annotationPrefix = builder.annotationPrefix;
        quotes = builder.quotes;
        StringBuilder autoClose = new StringBuilder("()[]{}");
        for (char quote : quotes.toCharArray()) autoClose.append(quote).append(quote);
        rules = new CodeEditingRules(builder.lineComment, builder.blockCommentStart, builder.blockCommentEnd,
                "()[]{}", autoClose.toString(), CodeEditingRules.IndentRule.NONE);
        validator = builder.validator;
        completionProvider = builder.completionProvider;
    }

    /**
     * @param id идентификатор языка
     * @return построитель языка
     */
    public static Builder builder(String id) {
        return new Builder(id);
    }

    private Set<String> normalize(Collection<String> words) {
        Set<String> result = new HashSet<>();
        for (String word : words) {
            if (word != null && !word.isBlank()) result.add(caseSensitive ? word.trim() : word.trim().toLowerCase(Locale.ROOT));
        }
        return Set.copyOf(result);
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String displayName() {
        return displayName;
    }

    @Override
    public List<String> fileExtensions() {
        return fileExtensions;
    }

    @Override
    public CodeLineTokenizer tokenizer() {
        return tokenizer;
    }

    @Override
    public CodeEditingRules editingRules() {
        return rules;
    }

    @Override
    public CodeValidator validator() {
        return validator;
    }

    @Override
    public CompletionProvider completionProvider() {
        return completionProvider;
    }

    /** Построчная подсветка. Состояние {@code 1}: строка продолжает блочный комментарий. */
    private final class Tokenizer implements CodeLineTokenizer, CodeTokenizer {
        @Override
        public List<CodeToken> tokenize(CodeTokenizationContext context) {
            return CodeLineTokenizer.tokenizeDocument(this, context == null ? "" : context.text());
        }

        @Override
        public int tokenizeLine(String line, int startState, TokenSink sink) {
            int length = line.length();
            String blockStart = rules.blockCommentStart();
            String blockEnd = rules.blockCommentEnd();
            String lineComment = rules.lineComment();
            int i = 0;
            if (startState == BLOCK_COMMENT && rules.hasBlockComment()) {
                int end = line.indexOf(blockEnd);
                if (end < 0) {
                    sink.token(0, length, TokenStyle.COMMENT);
                    return BLOCK_COMMENT;
                }
                sink.token(0, end + blockEnd.length(), TokenStyle.COMMENT);
                i = end + blockEnd.length();
            }
            while (i < length) {
                char c = line.charAt(i);
                if (!lineComment.isEmpty() && line.startsWith(lineComment, i)) {
                    sink.token(i, length, TokenStyle.COMMENT);
                    return NORMAL;
                }
                if (rules.hasBlockComment() && line.startsWith(blockStart, i)) {
                    int end = line.indexOf(blockEnd, i + blockStart.length());
                    if (end < 0) {
                        sink.token(i, length, TokenStyle.COMMENT);
                        return BLOCK_COMMENT;
                    }
                    sink.token(i, end + blockEnd.length(), TokenStyle.COMMENT);
                    i = end + blockEnd.length();
                } else if (quotes.indexOf(c) >= 0) {
                    int end = stringEnd(line, i, c);
                    sink.token(i, end, TokenStyle.STRING);
                    i = end;
                } else if (annotationPrefix != 0 && c == annotationPrefix && i + 1 < length
                        && Character.isJavaIdentifierStart(line.charAt(i + 1))) {
                    int end = i + 2;
                    while (end < length && (Character.isJavaIdentifierPart(line.charAt(end)) || line.charAt(end) == '.')) end++;
                    sink.token(i, end, ANNOTATION);
                    i = end;
                } else if (Character.isDigit(c)) {
                    int end = i + 1;
                    while (end < length && (Character.isLetterOrDigit(line.charAt(end)) || line.charAt(end) == '_'
                            || (line.charAt(end) == '.' && end + 1 < length && Character.isDigit(line.charAt(end + 1))))) {
                        end++;
                    }
                    sink.token(i, end, TokenStyle.NUMBER);
                    i = end;
                } else if (Character.isLetter(c) || c == '_' || c == '$') {
                    int end = i + 1;
                    while (end < length && (Character.isLetterOrDigit(line.charAt(end)) || line.charAt(end) == '_'
                            || line.charAt(end) == '$')) {
                        end++;
                    }
                    TokenStyle style = wordStyle(line.substring(i, end), line, end);
                    if (style != null) sink.token(i, end, style);
                    i = end;
                } else if (OPERATORS.indexOf(c) >= 0) {
                    int end = i + 1;
                    while (end < length && OPERATORS.indexOf(line.charAt(end)) >= 0
                            && !(lineComment.length() > 0 && line.startsWith(lineComment, end))
                            && !(rules.hasBlockComment() && line.startsWith(blockStart, end))) {
                        end++;
                    }
                    sink.token(i, end, TokenStyle.OPERATOR);
                    i = end;
                } else if (PUNCTUATION.indexOf(c) >= 0) {
                    sink.token(i, i + 1, TokenStyle.PUNCTUATION);
                    i++;
                } else {
                    i++;
                }
            }
            return NORMAL;
        }

        private TokenStyle wordStyle(String word, String line, int end) {
            String key = caseSensitive ? word : word.toLowerCase(Locale.ROOT);
            if (keywords.contains(key)) return TokenStyle.KEYWORD;
            if (constants.contains(key)) return TokenStyle.CONSTANT;
            if (types.contains(key)) return TokenStyle.TYPE;
            if (capitalizedTypes && Character.isUpperCase(word.charAt(0))) {
                // Константы в верхнем регистре (MAX_SIZE) — не типы.
                return word.length() > 1 && word.equals(word.toUpperCase(Locale.ROOT)) ? TokenStyle.CONSTANT : TokenStyle.TYPE;
            }
            if (highlightCalls) {
                int next = end;
                while (next < line.length() && line.charAt(next) == ' ') next++;
                if (next < line.length() && line.charAt(next) == '(') return TokenStyle.FUNCTION;
            }
            return null;
        }

        private int stringEnd(String line, int open, char quote) {
            int i = open + 1;
            while (i < line.length()) {
                char c = line.charAt(i);
                if (c == '\\') {
                    i += 2;
                } else if (c == quote) {
                    return i + 1;
                } else {
                    i++;
                }
            }
            return line.length();
        }
    }

    /** Построитель {@link KeywordLanguage}. */
    public static final class Builder {
        private final String id;
        private String displayName;
        private final List<String> fileExtensions = new ArrayList<>();
        private final List<String> keywords = new ArrayList<>();
        private final List<String> constants = new ArrayList<>();
        private final List<String> types = new ArrayList<>();
        private boolean caseSensitive = true;
        private boolean highlightCalls = true;
        private boolean capitalizedTypes;
        private char annotationPrefix;
        private String quotes = "\"'";
        private String lineComment = "";
        private String blockCommentStart = "";
        private String blockCommentEnd = "";
        private CodeValidator validator = CodeValidator.NONE;
        private CompletionProvider completionProvider = CompletionProvider.NONE;

        private Builder(String id) {
            String normalized = Objects.requireNonNull(id, "id").trim().toLowerCase(Locale.ROOT);
            if (normalized.isEmpty()) throw new IllegalArgumentException("language id must not be blank");
            this.id = normalized;
        }

        public Builder displayName(String value) {
            displayName = value;
            return this;
        }

        public Builder fileExtensions(String... values) {
            for (String value : values) {
                if (value != null && !value.isBlank()) fileExtensions.add(value.trim().replaceFirst("^\\.", ""));
            }
            return this;
        }

        public Builder keywords(String... values) {
            keywords.addAll(List.of(values));
            return this;
        }

        public Builder constants(String... values) {
            constants.addAll(List.of(values));
            return this;
        }

        public Builder types(String... values) {
            types.addAll(List.of(values));
            return this;
        }

        /** Слова сравниваются без учёта регистра; по умолчанию с учётом. */
        public Builder caseInsensitive() {
            caseSensitive = false;
            return this;
        }

        /** Не подсвечивать имя перед {@code (} как вызов функции. */
        public Builder noCallHighlight() {
            highlightCalls = false;
            return this;
        }

        /** Слова с заглавной буквы считаются типами ({@code String}, {@code List}), как принято в Java. */
        public Builder capitalizedTypes() {
            capitalizedTypes = true;
            return this;
        }

        /**
         * @param prefix символ перед именем аннотации, например {@code '@'}; аннотация помечается видом
         *               {@code type.annotation} и без своего цвета в теме окрашивается как тип
         */
        public Builder annotations(char prefix) {
            annotationPrefix = prefix;
            return this;
        }

        /** @param value символы кавычек строк, по умолчанию {@code "'} */
        public Builder quotes(String value) {
            quotes = value == null ? "" : value;
            return this;
        }

        public Builder lineComment(String value) {
            lineComment = value == null ? "" : value;
            return this;
        }

        public Builder blockComment(String start, String end) {
            blockCommentStart = start == null ? "" : start;
            blockCommentEnd = end == null ? "" : end;
            return this;
        }

        public Builder validator(CodeValidator value) {
            validator = value == null ? CodeValidator.NONE : value;
            return this;
        }

        public Builder completionProvider(CompletionProvider value) {
            completionProvider = value == null ? CompletionProvider.NONE : value;
            return this;
        }

        public KeywordLanguage build() {
            return new KeywordLanguage(this);
        }
    }
}

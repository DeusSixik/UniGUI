package dev.sixik.unigui.widgets.interaction;

import java.util.ArrayList;
import java.util.List;

/**
 * JSON с комментариями {@code //} и {@code /* *\/} (как в конфигах). Ключи объектов подсвечиваются как
 * {@link TokenKind#PROPERTY}, строки-значения — как {@link TokenKind#STRING}. Проверка находит первую
 * синтаксическую ошибку; комментарии и висячие запятые считаются ошибкой только в строгом JSON — здесь
 * комментарии разрешены, висячая запятая нет.
 */
final class JsonLanguage implements CodeLanguage {
    static final JsonLanguage INSTANCE = new JsonLanguage();

    private static final CodeEditingRules RULES = new CodeEditingRules("//", "/*", "*/", "[]{}", "\"\"[]{}",
            CodeEditingRules.IndentRule.NONE);

    private final Tokenizer tokenizer = new Tokenizer();

    private JsonLanguage() {
    }

    @Override
    public String id() {
        return "json";
    }

    @Override
    public String displayName() {
        return "JSON";
    }

    @Override
    public List<String> fileExtensions() {
        return List.of("json", "jsonc", "mcmeta");
    }

    @Override
    public CodeLineTokenizer tokenizer() {
        return tokenizer;
    }

    @Override
    public CodeEditingRules editingRules() {
        return RULES;
    }

    @Override
    public FoldingProvider foldingProvider() {
        return FoldingProvider.BRACKETS;
    }

    @Override
    public CodeValidator validator() {
        return context -> new Parser(context.text()).validate();
    }

    /**
     * Построчная подсветка. Состояние: {@code 1} — строка продолжает блочный комментарий.
     */
    static final class Tokenizer implements CodeLineTokenizer, CodeTokenizer {
        private static final int NORMAL = 0;
        private static final int BLOCK_COMMENT = 1;

        @Override
        public List<CodeToken> tokenize(CodeTokenizationContext context) {
            return CodeLineTokenizer.tokenizeDocument(this, context == null ? "" : context.text());
        }

        @Override
        public int tokenizeLine(String line, int startState, TokenSink sink) {
            int length = line.length();
            int i = 0;
            if (startState == BLOCK_COMMENT) {
                int end = line.indexOf("*/");
                if (end < 0) {
                    sink.token(0, length, TokenStyle.COMMENT);
                    return BLOCK_COMMENT;
                }
                sink.token(0, end + 2, TokenStyle.COMMENT);
                i = end + 2;
            }
            while (i < length) {
                char c = line.charAt(i);
                if (c == '/' && i + 1 < length && line.charAt(i + 1) == '/') {
                    sink.token(i, length, TokenStyle.COMMENT);
                    return NORMAL;
                }
                if (c == '/' && i + 1 < length && line.charAt(i + 1) == '*') {
                    int end = line.indexOf("*/", i + 2);
                    if (end < 0) {
                        sink.token(i, length, TokenStyle.COMMENT);
                        return BLOCK_COMMENT;
                    }
                    sink.token(i, end + 2, TokenStyle.COMMENT);
                    i = end + 2;
                } else if (c == '"') {
                    int end = stringEnd(line, i);
                    sink.token(i, end, isKey(line, end) ? TokenStyle.PROPERTY : TokenStyle.STRING);
                    i = end;
                } else if (c == '-' || Character.isDigit(c)) {
                    int end = numberEnd(line, i);
                    if (end > i) {
                        sink.token(i, end, TokenStyle.NUMBER);
                        i = end;
                    } else {
                        i++;
                    }
                } else if (Character.isLetter(c)) {
                    int end = i;
                    while (end < length && Character.isLetterOrDigit(line.charAt(end))) end++;
                    String word = line.substring(i, end);
                    if (word.equals("true") || word.equals("false") || word.equals("null")) {
                        sink.token(i, end, TokenStyle.CONSTANT);
                    }
                    i = end;
                } else if ("{}[],:".indexOf(c) >= 0) {
                    sink.token(i, i + 1, TokenStyle.PUNCTUATION);
                    i++;
                } else {
                    i++;
                }
            }
            return NORMAL;
        }

        /**
         * @return индекс после закрывающей кавычки или конец строки, если строка не закрыта
         */
        static int stringEnd(String line, int open) {
            int i = open + 1;
            while (i < line.length()) {
                char c = line.charAt(i);
                if (c == '\\') {
                    i += 2;
                } else if (c == '"') {
                    return i + 1;
                } else {
                    i++;
                }
            }
            return line.length();
        }

        private static boolean isKey(String line, int after) {
            int i = after;
            while (i < line.length() && Character.isWhitespace(line.charAt(i))) i++;
            return i < line.length() && line.charAt(i) == ':';
        }

        /**
         * @return конец числа или {@code start}, если числа здесь нет
         */
        static int numberEnd(String line, int start) {
            int i = start;
            int length = line.length();
            if (i < length && line.charAt(i) == '-') i++;
            int digits = i;
            while (i < length && Character.isDigit(line.charAt(i))) i++;
            if (i == digits) return start;
            if (i < length && line.charAt(i) == '.') {
                int fraction = ++i;
                while (i < length && Character.isDigit(line.charAt(i))) i++;
                if (i == fraction) return fraction - 1;
            }
            if (i < length && (line.charAt(i) == 'e' || line.charAt(i) == 'E')) {
                int mark = i++;
                if (i < length && (line.charAt(i) == '+' || line.charAt(i) == '-')) i++;
                int exponent = i;
                while (i < length && Character.isDigit(line.charAt(i))) i++;
                if (i == exponent) return mark;
            }
            return i;
        }
    }

    /**
     * Рекурсивный разбор JSON до первой ошибки. Позиции в диагностике — строка и столбец с единицы.
     */
    static final class Parser {
        private static final int MAX_DEPTH = 512;

        private final String text;
        private int position;

        Parser(String text) {
            this.text = text == null ? "" : text;
        }

        List<CodeDiagnostic> validate() {
            List<CodeDiagnostic> result = new ArrayList<>(1);
            try {
                skipSpace();
                if (position >= text.length()) return result; // пустой документ не ошибка: его только начали
                value(0);
                skipSpace();
                if (position < text.length()) throw error("Unexpected text after the JSON value");
            } catch (SyntaxError error) {
                result.add(error.diagnostic);
            }
            return result;
        }

        private void value(int depth) {
            if (depth > MAX_DEPTH) throw error("JSON is nested too deeply");
            skipSpace();
            if (position >= text.length()) throw error("Expected a value");
            char c = text.charAt(position);
            switch (c) {
                case '{' -> object(depth);
                case '[' -> array(depth);
                case '"' -> string();
                default -> {
                    if (c == '-' || Character.isDigit(c)) {
                        int end = Tokenizer.numberEnd(text, position);
                        if (end == position) throw error("Invalid number");
                        position = end;
                    } else if (!literal("true") && !literal("false") && !literal("null")) {
                        throw error("Expected a value");
                    }
                }
            }
        }

        private void object(int depth) {
            position++;
            skipSpace();
            if (peek('}')) {
                position++;
                return;
            }
            while (true) {
                skipSpace();
                if (!peek('"')) throw error("Expected a property name in double quotes");
                string();
                skipSpace();
                if (!peek(':')) throw error("Expected ':' after the property name");
                position++;
                value(depth + 1);
                skipSpace();
                if (peek(',')) {
                    position++;
                    skipSpace();
                    if (peek('}')) throw error("Trailing comma before '}'");
                } else if (peek('}')) {
                    position++;
                    return;
                } else {
                    throw error("Expected ',' or '}'");
                }
            }
        }

        private void array(int depth) {
            position++;
            skipSpace();
            if (peek(']')) {
                position++;
                return;
            }
            while (true) {
                value(depth + 1);
                skipSpace();
                if (peek(',')) {
                    position++;
                    skipSpace();
                    if (peek(']')) throw error("Trailing comma before ']'");
                } else if (peek(']')) {
                    position++;
                    return;
                } else {
                    throw error("Expected ',' or ']'");
                }
            }
        }

        private void string() {
            int start = position++;
            while (position < text.length()) {
                char c = text.charAt(position);
                if (c == '\n') break;
                if (c == '\\') {
                    position += 2;
                } else if (c == '"') {
                    position++;
                    return;
                } else {
                    position++;
                }
            }
            position = start;
            throw error("Unterminated string");
        }

        private boolean literal(String word) {
            if (!text.startsWith(word, position)) return false;
            position += word.length();
            return true;
        }

        private boolean peek(char c) {
            return position < text.length() && text.charAt(position) == c;
        }

        private void skipSpace() {
            while (position < text.length()) {
                char c = text.charAt(position);
                if (Character.isWhitespace(c)) {
                    position++;
                } else if (text.startsWith("//", position)) {
                    int end = text.indexOf('\n', position);
                    position = end < 0 ? text.length() : end;
                } else if (text.startsWith("/*", position)) {
                    int end = text.indexOf("*/", position + 2);
                    if (end < 0) throw error("Unterminated comment");
                    position = end + 2;
                } else {
                    return;
                }
            }
        }

        private SyntaxError error(String message) {
            int at = Math.min(position, text.length());
            int line = 1;
            int lineStart = 0;
            for (int i = 0; i < at; i++) {
                if (text.charAt(i) == '\n') {
                    line++;
                    lineStart = i + 1;
                }
            }
            return new SyntaxError(new CodeDiagnostic(CodeEditor.Severity.ERROR, line, at - lineStart + 1, message));
        }
    }

    private static final class SyntaxError extends RuntimeException {
        private final transient CodeDiagnostic diagnostic;

        SyntaxError(CodeDiagnostic diagnostic) {
            super(diagnostic.message(), null, false, false);
            this.diagnostic = diagnostic;
        }
    }
}

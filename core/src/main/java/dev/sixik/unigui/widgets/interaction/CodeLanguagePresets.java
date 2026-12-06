package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.math.MutableColor;

import java.util.List;
import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiExample;
import dev.sixik.unigui.api.docs.WikiMethod;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiParameter;
import dev.sixik.unigui.api.docs.WikiReturn;
import dev.sixik.unigui.api.docs.WikiSection;

/** Built-in tokenizer presets for {@link CodeEditor}. */
@AiDoc(
        summary = "Factory registry supplying tokenizers and validators for language presets.",
        purpose = "Provides static helper methods to apply preconfigured language presets to CodeEditor.",
        useWhen = {
                "Setting up tokenizers and validators for known languages.",
                "Extending or retrieving built-in tokenizer implementations."
        },
        criticalRules = {
                "apply() registers default styles and tokenizers on the specified CodeEditor."
        },
        related = {"CodeLanguagePreset", "CodeEditor", "CodeTokenizer"})
@WikiPage(
        title = "<key:code.language.presets.title>",
        slug = "code-language-presets",
        category = "<key:core.widgets.interaction.support.category>",
        summary = "<key:code.language.presets.summary>",
        order = 290)
@WikiSection(
        title = "<key:code.language.presets.section.overview.title>",
        markdown = "<key:code.language.presets.section.overview.body>",
        order = 10)
public final class CodeLanguagePresets {
    private static final XamlTokenizer XAML_TOKENIZER = new XamlTokenizer();

    /*
     * Виды токенов XAML. Цвета берёт тема редактора (CodeTheme), поэтому здесь только виды.
     */
    static final TokenStyle XAML_TAG_PUNCTUATION = TokenStyle.PUNCTUATION;
    static final TokenStyle XAML_ELEMENT_NAME = TokenStyle.TAG;
    static final TokenStyle XAML_ATTRIBUTE_NAME = TokenStyle.ATTRIBUTE;
    static final TokenStyle XAML_ATTRIBUTE_VALUE = TokenStyle.STRING;
    static final TokenStyle XAML_COMMENT = TokenStyle.COMMENT;
    static final TokenStyle XAML_ENTITY = TokenStyle.ENTITY;
    static final TokenStyle XAML_EQUALS = TokenStyle.OPERATOR;

    private CodeLanguagePresets() {
    }

    @WikiMethod(
            title = "<key:code.language.presets.method.apply.title>",
            summary = "<key:code.language.presets.method.apply.summary>")
    public static void apply(CodeEditor editor, CodeLanguagePreset preset) {
        if (editor == null) return;
        CodeLanguagePreset normalized = preset == null ? CodeLanguagePreset.NONE : preset;
        switch (normalized) {
            case NONE -> editor.applyLanguage(CodeLanguages.PLAIN, "", CodeTokenizer.NONE);
            case XAML -> editor.language(CodeLanguages.XAML);
        }
    }

    public static CodeTokenizer xamlTokenizer() {
        return XAML_TOKENIZER;
    }

    static CodeLineTokenizer xamlLineTokenizer() {
        return XAML_TOKENIZER;
    }

    /**
     * Построчный токенизатор XAML. Состояние между строками: режим (обычный текст, комментарий, CDATA, тег,
     * значение атрибута в двойных или одинарных кавычках) и для тега — признаки processing instruction и
     * ожидания имени элемента. Разметка совпадает с прежним разбором документа целиком, только токены не
     * переходят через перевод строки.
     */
    private static final class XamlTokenizer implements CodeTokenizer, CodeLineTokenizer {
        private static final int NORMAL = 0;
        private static final int COMMENT = 1;
        private static final int CDATA = 2;
        private static final int TAG = 3;
        private static final int TAG_DOUBLE_QUOTE = 4;
        private static final int TAG_SINGLE_QUOTE = 5;
        private static final int MODE_MASK = 0xFF;
        private static final int PROCESSING_INSTRUCTION = 1 << 8;
        private static final int EXPECT_ELEMENT_NAME = 1 << 9;

        @Override
        public List<CodeToken> tokenize(CodeTokenizationContext context) {
            return CodeLineTokenizer.tokenizeDocument(this, context == null ? "" : context.text());
        }

        @Override
        public int tokenizeLine(String line, int startState, TokenSink sink) {
            int length = line.length();
            int mode = startState & MODE_MASK;
            boolean processingInstruction = (startState & PROCESSING_INSTRUCTION) != 0;
            boolean expectElementName = (startState & EXPECT_ELEMENT_NAME) != 0;
            int i = 0;
            while (true) {
                switch (mode) {
                    case COMMENT, CDATA -> {
                        String terminator = mode == COMMENT ? "-->" : "]]>";
                        int end = line.indexOf(terminator, i);
                        if (end < 0) {
                            emit(sink, i, length, XAML_COMMENT);
                            return mode;
                        }
                        emit(sink, i, end + terminator.length(), XAML_COMMENT);
                        i = end + terminator.length();
                        mode = NORMAL;
                    }
                    case TAG_DOUBLE_QUOTE, TAG_SINGLE_QUOTE -> {
                        char quote = mode == TAG_DOUBLE_QUOTE ? '"' : '\'';
                        int close = line.indexOf(quote, i);
                        if (close < 0) {
                            emit(sink, i, length, XAML_ATTRIBUTE_VALUE);
                            return tagState(mode, processingInstruction, expectElementName);
                        }
                        emit(sink, i, close + 1, XAML_ATTRIBUTE_VALUE);
                        i = close + 1;
                        mode = TAG;
                    }
                    case TAG -> {
                        int result = tokenizeTag(line, i, sink, processingInstruction, expectElementName);
                        if (result >= 0) {
                            i = result;
                            mode = NORMAL;
                        } else {
                            // Строка кончилась внутри тега: код возврата несёт режим и флаги.
                            int state = -result - 1;
                            expectElementName = (state & EXPECT_ELEMENT_NAME) != 0;
                            return state;
                        }
                    }
                    default -> {
                        boolean tagOpened = false;
                        while (i < length && !tagOpened) {
                            if (startsWith(line, i, "<!--")) {
                                int end = line.indexOf("-->", i + 4);
                                if (end < 0) {
                                    emit(sink, i, length, XAML_COMMENT);
                                    return COMMENT;
                                }
                                emit(sink, i, end + 3, XAML_COMMENT);
                                i = end + 3;
                            } else if (startsWith(line, i, "<![CDATA[")) {
                                int end = line.indexOf("]]>", i + 9);
                                if (end < 0) {
                                    emit(sink, i, length, XAML_COMMENT);
                                    return CDATA;
                                }
                                emit(sink, i, end + 3, XAML_COMMENT);
                                i = end + 3;
                            } else if (startsWith(line, i, "<?")) {
                                emit(sink, i, i + 2, XAML_TAG_PUNCTUATION);
                                i += 2;
                                processingInstruction = true;
                                tagOpened = true;
                            } else if (startsWith(line, i, "</") || startsWith(line, i, "<!")) {
                                emit(sink, i, i + 2, XAML_TAG_PUNCTUATION);
                                i += 2;
                                processingInstruction = false;
                                tagOpened = true;
                            } else if (line.charAt(i) == '<') {
                                emit(sink, i, i + 1, XAML_TAG_PUNCTUATION);
                                i += 1;
                                processingInstruction = false;
                                tagOpened = true;
                            } else if (line.charAt(i) == '&') {
                                int entityEnd = entityEnd(line, i);
                                if (entityEnd > i) {
                                    emit(sink, i, entityEnd, XAML_ENTITY);
                                    i = entityEnd;
                                } else {
                                    i++;
                                }
                            } else {
                                i++;
                            }
                        }
                        if (!tagOpened) return NORMAL;
                        expectElementName = true;
                        mode = TAG;
                    }
                }
            }
        }

        /**
         * Разбирает тег от {@code index}. Возвращает индекс после закрывающей скобки или, если строка кончилась
         * внутри тега, {@code -(state + 1)}.
         */
        private static int tokenizeTag(String line, int index, TokenSink sink,
                                       boolean processingInstruction, boolean expectElementName) {
            int i = index;
            int length = line.length();
            while (i < length) {
                char c = line.charAt(i);
                if (processingInstruction && startsWith(line, i, "?>")) {
                    emit(sink, i, i + 2, XAML_TAG_PUNCTUATION);
                    return i + 2;
                }
                if (!processingInstruction && startsWith(line, i, "/>")) {
                    emit(sink, i, i + 2, XAML_TAG_PUNCTUATION);
                    return i + 2;
                }
                if (c == '>') {
                    emit(sink, i, i + 1, XAML_TAG_PUNCTUATION);
                    return i + 1;
                }
                if (Character.isWhitespace(c)) {
                    i++;
                    continue;
                }
                if (c == '=') {
                    emit(sink, i, i + 1, XAML_EQUALS);
                    i++;
                    continue;
                }
                if (c == '\'' || c == '"') {
                    int close = line.indexOf(c, i + 1);
                    if (close < 0) {
                        emit(sink, i, length, XAML_ATTRIBUTE_VALUE);
                        int mode = c == '"' ? TAG_DOUBLE_QUOTE : TAG_SINGLE_QUOTE;
                        return -(tagState(mode, processingInstruction, expectElementName) + 1);
                    }
                    emit(sink, i, close + 1, XAML_ATTRIBUTE_VALUE);
                    i = close + 1;
                    continue;
                }
                if (c == '&') {
                    int entityEnd = entityEnd(line, i);
                    if (entityEnd > i) {
                        emit(sink, i, entityEnd, XAML_ENTITY);
                        i = entityEnd;
                        continue;
                    }
                }
                if (isNameCodePoint(c)) {
                    int start = i;
                    i = readName(line, i);
                    emit(sink, start, i, expectElementName ? XAML_ELEMENT_NAME : XAML_ATTRIBUTE_NAME);
                    expectElementName = false;
                    continue;
                }
                emit(sink, i, i + 1, XAML_TAG_PUNCTUATION);
                i++;
            }
            return -(tagState(TAG, processingInstruction, expectElementName) + 1);
        }

        private static int tagState(int mode, boolean processingInstruction, boolean expectElementName) {
            return mode
                    | (processingInstruction ? PROCESSING_INSTRUCTION : 0)
                    | (expectElementName ? EXPECT_ELEMENT_NAME : 0);
        }

        private static void emit(TokenSink sink, int start, int end, TokenStyle style) {
            if (end > start) sink.token(start, end, style);
        }
    }

    private static int entityEnd(String text, int start) {
        int i = start + 1;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == ';') return i + 1;
            if (Character.isWhitespace(c) || c == '<' || c == '>' || c == '&' || c == '"' || c == '\'') return -1;
            i++;
        }
        return -1;
    }

    private static int readName(String text, int start) {
        int i = start;
        while (i < text.length()) {
            int codePoint = text.codePointAt(i);
            if (!isNameCodePoint(codePoint)) break;
            i += Character.charCount(codePoint);
        }
        return i;
    }

    private static boolean isNameCodePoint(int codePoint) {
        return Character.isLetterOrDigit(codePoint)
                || codePoint == '_'
                || codePoint == '-'
                || codePoint == '.'
                || codePoint == ':';
    }

    private static boolean startsWith(String text, int index, String needle) {
        return index >= 0 && index + needle.length() <= text.length() && text.startsWith(needle, index);
    }
}

package dev.sixik.unigui.widgets.interaction;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Random;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Построчный токенизатор XAML должен раскрашивать каждый символ так же, как прежний разбор документа целиком
 * ({@link LegacyXamlTokenizer}). Переводы строк не сравниваются: построчные токены через них не переходят.
 */
class XamlLineTokenizerTest {

    static Stream<String> documents() {
        return Stream.of(
                "",
                "<Panel id=\"root\" text='a &amp; b'>\n  <Button/>\n</Panel>",
                "<?xml version=\"1.0\"?>\n<!-- comment -->\n<A/>",
                "<!-- multi\nline\ncomment -->\n<B x=\"1\"/>",
                "<![CDATA[ raw <not> a tag\n still raw ]]>tail &lt;",
                "<Item\n   name=\"multi\nline value\"\n   other='x'\n/>",
                "<A attr=\"unterminated\n<B/>\n",
                "<?pi\n data ?>\n<C/>",
                "text & more &amp; <D a=1 b = \"2\" />",
                "<Э имя=\"значение\" " + new String(Character.toChars(0x1F600)) + "=\"x\"/>",
                "<-->\n<!-->x-->\n<",
                "< / >\n</End\n>"
        );
    }

    @ParameterizedTest
    @MethodSource("documents")
    void tokenize_document_matchesLegacyStylePerCharacter(String document) {
        assertSameStyles(document);
    }

    @ParameterizedTest
    @ValueSource(longs = {5L, 17L, 123L, 4096L})
    void tokenize_randomMarkup_matchesLegacyStylePerCharacter(long seed) {
        Random random = new Random(seed);
        String[] pieces = {"<", ">", "/>", "<!--", "-->", "<?", "?>", "<![CDATA[", "]]>", "\"", "'", "=", "&amp;",
                "&", ";", "name", " ", "\n", "\t", "x", "Э"};
        for (int sample = 0; sample < 200; sample++) {
            StringBuilder builder = new StringBuilder();
            for (int i = random.nextInt(40); i > 0; i--) builder.append(pieces[random.nextInt(pieces.length)]);
            assertSameStyles(builder.toString());
        }
    }

    @ParameterizedTest
    @MethodSource("documents")
    void tokenizeLine_tokensStayInsideLine(String document) {
        CodeLineTokenizer tokenizer = (CodeLineTokenizer) CodeLanguagePresets.xamlTokenizer();
        int state = CodeLineTokenizer.INITIAL_STATE;
        for (String line : document.split("\n", -1)) {
            state = tokenizer.tokenizeLine(line, state, (start, end, style) ->
                    assertTrue(start >= 0 && end <= line.length() && start < end, "token outside line: " + line));
        }
    }

    private static void assertSameStyles(String document) {
        TokenStyle[] legacy = styles(document, LegacyXamlTokenizer.INSTANCE.tokenize(new CodeTokenizationContext(document, "xaml")));
        TokenStyle[] current = styles(document, CodeLanguagePresets.xamlTokenizer().tokenize(new CodeTokenizationContext(document, "xaml")));
        for (int i = 0; i < document.length(); i++) {
            if (document.charAt(i) == '\n') continue;
            assertEquals(legacy[i], current[i], "style at " + i + " in " + document.replace("\n", "\\n"));
        }
    }

    private static TokenStyle[] styles(String document, List<CodeToken> tokens) {
        TokenStyle[] styles = new TokenStyle[document.length()];
        for (CodeToken token : tokens) {
            for (int i = Math.max(0, token.startIndex()); i < Math.min(document.length(), token.endIndex()); i++) {
                styles[i] = token.style();
            }
        }
        return styles;
    }
}

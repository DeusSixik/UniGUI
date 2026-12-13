package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CodeLanguageTest {
    /** Токены строки в виде {@code "текст:вид"} для коротких сравнений. */
    private static List<String> tokens(CodeLineTokenizer tokenizer, String line, int state) {
        List<String> result = new ArrayList<>();
        tokenizer.tokenizeLine(line, state, (start, end, style) -> result.add(line.substring(start, end) + ":" + style.kind()));
        return result;
    }

    private static List<String> tokens(CodeLineTokenizer tokenizer, String line) {
        return tokens(tokenizer, line, CodeLineTokenizer.INITIAL_STATE);
    }

    // ------------------------------------------------------------------ реестр

    @Test
    void registry_findsBuiltInsIgnoringCase() {
        assertSame(CodeLanguages.XAML, CodeLanguages.get("XAML"));
        assertSame(CodeLanguages.JSON, CodeLanguages.get(" json "));
        assertSame(CodeLanguages.PLAIN, CodeLanguages.get("plain"));
        assertSame(CodeLanguages.PLAIN, CodeLanguages.get("no-such-language"));
        assertTrue(CodeLanguages.find("no-such-language").isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"ui/screen.xaml, xaml", "pack.MCMETA, json", "notes.txt, plain", "README, plain", "file., plain"})
    void forFileName_picksLanguageByExtension(String fileName, String language) {
        assertEquals(language, CodeLanguages.forFileName(fileName).id());
    }

    @Test
    void register_customLanguage_isFoundById_andReplacesSameId() {
        KeywordLanguage first = KeywordLanguage.builder("test-script-a").fileExtensions(".tsa").build();
        CodeLanguages.register(first);
        assertSame(first, CodeLanguages.get("Test-Script-A"));
        assertSame(first, CodeLanguages.forFileName("x.tsa"));
        KeywordLanguage second = KeywordLanguage.builder("test-script-a").build();
        CodeLanguages.register(second);
        assertSame(second, CodeLanguages.get("test-script-a"));
    }

    @Test
    void glsl_marksDirectivesTypesBuiltinsAndCalls() {
        assertSame(CodeLanguages.GLSL, CodeLanguages.forFileName("shaders/glow.fsh"));
        assertEquals(List.of("#version:type.annotation", "150:number"), tokens(CodeLanguages.GLSL.tokenizer(), "#version 150"));
        assertEquals(List.of("uniform:keyword", "vec4:type", ";:punctuation"),
                tokens(CodeLanguages.GLSL.tokenizer(), "uniform vec4 Tint;"));
        assertEquals(List.of("gl_FragColor:constant", "=:operator", "texture2D:function", "(:punctuation",
                        ",:punctuation", "):punctuation", ";:punctuation", "// rgba:comment"),
                tokens(CodeLanguages.GLSL.tokenizer(), "gl_FragColor = texture2D(Image, uv); // rgba"));
    }

    // ------------------------------------------------------------------ JSON

    @Test
    void json_tokenizer_marksKeysValuesAndPunctuation() {
        assertEquals(List.of("{:punctuation", "\"name\":property", "::punctuation", "\"Steve\":string", ",:punctuation",
                        "\"age\":property", "::punctuation", "-1.5e3:number", ",:punctuation", "\"ok\":property",
                        "::punctuation", "true:constant", "}:punctuation"),
                tokens(CodeLanguages.JSON.tokenizer(), "{\"name\": \"Steve\", \"age\": -1.5e3, \"ok\": true}"));
    }

    @Test
    void json_tokenizer_escapedQuoteStaysInsideString() {
        assertEquals(List.of("\"a\\\"b\":string"), tokens(CodeLanguages.JSON.tokenizer(), "\"a\\\"b\""));
    }

    @Test
    void json_tokenizer_blockCommentContinuesOnNextLine() {
        CodeLineTokenizer tokenizer = CodeLanguages.JSON.tokenizer();
        int[] state = new int[1];
        state[0] = tokenizer.tokenizeLine("1 /* open", 0, (s, e, style) -> { });
        assertNotEquals(CodeLineTokenizer.INITIAL_STATE, state[0]);
        assertEquals(List.of("still */:comment", "2:number"), tokens(tokenizer, "still */ 2", state[0]));
        assertEquals(List.of("// all:comment"), tokens(tokenizer, "// all"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "{}", "[]", "0", "\"x\"", "{\"a\": [1, 2.5, -3e2, true, false, null], \"b\": {}}",
            "// comment\n{\"a\": 1 /* inline */}"})
    void json_validator_acceptsValidDocuments(String text) {
        assertEquals(List.of(), CodeLanguages.JSON.validator().validate(new CodeValidationContext(text, "json")));
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
            "'{\"a\": 1,}'; 1; 9; Trailing comma",
            "'{\\n  \"a\" 1\\n}'; 2; 7; Expected ':'",
            "'[1 2]'; 1; 4; Expected ','",
            "'{\"a\": \"open\\n}'; 1; 7; Unterminated string",
            "'{a: 1}'; 1; 2; property name",
            "'{} x'; 1; 4; after the JSON value",
            "'[-]'; 1; 2; Invalid number"
    })
    void json_validator_reportsFirstErrorWithPosition(String text, int line, int column, String message) {
        List<CodeDiagnostic> found = CodeLanguages.JSON.validator()
                .validate(new CodeValidationContext(text.replace("\\n", "\n"), "json"));
        assertEquals(1, found.size(), found::toString);
        CodeDiagnostic diagnostic = found.get(0);
        assertEquals(line, diagnostic.line(), diagnostic::toString);
        assertEquals(column, diagnostic.column(), diagnostic::toString);
        assertTrue(diagnostic.message().contains(message), diagnostic::toString);
    }

    @Test
    void json_validator_deepNesting_reportsInsteadOfOverflowing() {
        String text = "[".repeat(10_000);
        List<CodeDiagnostic> found = CodeLanguages.JSON.validator().validate(new CodeValidationContext(text, "json"));
        assertTrue(found.get(0).message().contains("too deeply"));
    }

    // ------------------------------------------------------------------ язык по словам

    private static final KeywordLanguage SCRIPT = KeywordLanguage.builder("script")
            .keywords("if", "return")
            .constants("true", "nil")
            .types("int")
            .lineComment("#")
            .blockComment("--[[", "]]")
            .build();

    @Test
    void keywordLanguage_marksWordsCallsAndOperators() {
        assertEquals(List.of("if:keyword", "(:punctuation", "count:function", "(:punctuation", "):punctuation",
                        ">=:operator", "10:number", "):punctuation", "return:keyword", "nil:constant",
                        "# done:comment"),
                tokens(SCRIPT.tokenizer(), "if (count() >= 10) return nil # done"));
        assertEquals(List.of("int:type", "=:operator", "'it\\'s':string"),
                tokens(SCRIPT.tokenizer(), "int x = 'it\\'s'"));
    }

    @Test
    void keywordLanguage_blockCommentSpansLines() {
        int state = SCRIPT.tokenizer().tokenizeLine("x --[[ start", 0, (s, e, style) -> { });
        assertEquals(List.of("end ]]:comment", "true:constant"), tokens(SCRIPT.tokenizer(), "end ]] true", state));
    }

    @Test
    void keywordLanguage_caseInsensitive_andEditingRulesFollowBuilder() {
        KeywordLanguage basic = KeywordLanguage.builder("basic").keywords("PRINT").caseInsensitive()
                .lineComment("'").quotes("\"").noCallHighlight().build();
        assertEquals(List.of("print:keyword", "\"hi\":string"), tokens(basic.tokenizer(), "print \"hi\""));
        assertEquals(List.of(), tokens(basic.tokenizer(), "foo(1)").stream().filter(t -> t.endsWith("function")).toList());
        assertEquals("'", basic.editingRules().lineComment());
        assertEquals("()[]{}\"\"", basic.editingRules().autoClosePairs());
    }

    @Test
    void keywordLanguage_annotationsAndCapitalizedTypes() {
        KeywordLanguage java = KeywordLanguage.builder("java-like").keywords("public", "new")
                .capitalizedTypes().annotations('@').lineComment("//").build();
        assertEquals(List.of("@Override:type.annotation", "public:keyword", "List:type", "<:operator", "String:type",
                        ">:operator", "=:operator", "new:keyword", "ArrayList:type", "<>:operator", "(:punctuation",
                        "):punctuation", ";:punctuation"),
                tokens(java.tokenizer(), "@Override public List<String> names = new ArrayList<>();"));
        assertEquals(List.of("MAX_SIZE:constant", "=:operator", "10:number"), tokens(java.tokenizer(), "MAX_SIZE = 10"));
        assertEquals(List.of(".:punctuation"), tokens(java.tokenizer(), "x @ ."), "a lone @ is not an annotation");
        assertEquals(CodeTheme.DARK.color(TokenKind.TYPE), CodeTheme.DARK.color("type.annotation"),
                "annotation falls back to the type color");
    }

    // ------------------------------------------------------------------ тема

    @Test
    void theme_refinedKind_fallsBackToGeneralKind() {
        ColorView red = MutableColor.rgba(1.0f, 0.0f, 0.0f, 1.0f);
        CodeTheme theme = CodeTheme.empty().with(TokenKind.KEYWORD, red);
        assertEquals(1.0f, theme.color("keyword.control.flow").r(), 0.0f);
        assertNull(theme.color("string"));
        assertNull(theme.with(TokenKind.KEYWORD, null).color(TokenKind.KEYWORD));
    }

    @Test
    void theme_isImmutable_andComparedByColors() {
        MutableColor color = MutableColor.rgba(0.1f, 0.2f, 0.3f, 1.0f);
        CodeTheme theme = CodeTheme.empty().with(TokenKind.TAG, color);
        color.set(0.9f, 0.9f, 0.9f, 1.0f);
        assertEquals(0.1f, theme.color(TokenKind.TAG).r(), 0.0f, "the theme keeps a snapshot");
        assertEquals(theme, CodeTheme.empty().with(TokenKind.TAG, MutableColor.rgba(0.1f, 0.2f, 0.3f, 1.0f)));
        assertNotEquals(theme, CodeTheme.DARK);
    }

    @Test
    void darkTheme_coversEveryStandardKind() {
        for (String kind : TokenKind.STANDARD) {
            assertTrue(CodeTheme.DARK.color(kind) != null, kind);
            assertTrue(dev.sixik.unigui.api.style.StyleKeys.codeTokenColor(kind) != null, kind);
        }
    }
}

package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.xaml.text.XamlAssist;

import java.util.*;

/**
 * Реестр языков {@link CodeLanguage} по идентификатору. Встроены {@link #PLAIN}, {@link #XAML}, {@link #JSON} и {@link #GLSL};
 * свои языки (например {@link KeywordLanguage}) добавляются через {@link #register}. Реестр общий для процесса
 * и потокобезопасен.
 */
public final class CodeLanguages {
    /**
     * Обычный текст: без подсветки, скобки и автозакрытие по умолчанию.
     */
    public static final CodeLanguage PLAIN = new CodeLanguage() {
        @Override
        public String id() {
            return "plain";
        }

        @Override
        public String displayName() {
            return "Plain text";
        }

        @Override
        public List<String> fileExtensions() {
            return List.of("txt");
        }

        @Override
        public CodeLineTokenizer tokenizer() {
            return PlainTokenizer.INSTANCE;
        }
    };

    /**
     * XAML/XML: подсветка, отступ после открывающего тега, подсказки и исправления по встроенным виджетам.
     */
    public static final CodeLanguage XAML = new CodeLanguage() {
        @Override
        public String id() {
            return "xaml";
        }

        @Override
        public String displayName() {
            return "XAML";
        }

        @Override
        public List<String> fileExtensions() {
            return List.of("xaml", "xml");
        }

        @Override
        public CodeLineTokenizer tokenizer() {
            return CodeLanguagePresets.xamlLineTokenizer();
        }

        @Override
        public CodeEditingRules editingRules() {
            return CodeEditingRules.XAML;
        }

        @Override
        public CompletionProvider completionProvider() {
            return XamlAssist.DEFAULT;
        }

        @Override
        public CodeHoverProvider hoverProvider() {
            return XamlAssist.DEFAULT;
        }

        @Override
        public CodeActionProvider actionProvider() {
            return XamlAssist.DEFAULT;
        }

        @Override
        public FoldingProvider foldingProvider() {
            return FoldingProvider.TAGS;
        }
    };

    /**
     * JSON с комментариями; проверка синтаксиса до первой ошибки.
     */
    public static final CodeLanguage JSON = JsonLanguage.INSTANCE;

    /**
     * GLSL: шейдеры {@code .fsh}, {@code .vsh}, {@code .glsl}.
     */
    public static final CodeLanguage GLSL = GlslLanguage.INSTANCE;

    private static final Map<String, CodeLanguage> LANGUAGES = new LinkedHashMap<>();

    static {
        register(PLAIN);
        register(XAML);
        register(JSON);
        register(GLSL);
    }

    private CodeLanguages() {
    }

    /**
     * Регистрирует язык; язык с тем же идентификатором заменяется.
     *
     * @param language язык
     * @return тот же язык
     */
    public static CodeLanguage register(CodeLanguage language) {
        String id = key(language.id());
        if (id.isEmpty()) throw new IllegalArgumentException("language id must not be blank");
        synchronized (LANGUAGES) {
            LANGUAGES.put(id, language);
        }
        return language;
    }

    /**
     * @param id идентификатор, регистр не важен
     * @return язык или пусто
     */
    public static Optional<CodeLanguage> find(String id) {
        synchronized (LANGUAGES) {
            return Optional.ofNullable(LANGUAGES.get(key(id)));
        }
    }

    /**
     * @param id идентификатор
     * @return язык или {@link #PLAIN}, если такого нет
     */
    public static CodeLanguage get(String id) {
        return find(id).orElse(PLAIN);
    }

    /**
     * @param fileName имя или путь файла
     * @return язык по расширению или {@link #PLAIN}
     */
    public static CodeLanguage forFileName(String fileName) {
        if (fileName == null) return PLAIN;
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) return PLAIN;
        String extension = fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
        for (CodeLanguage language : all()) {
            for (String candidate : language.fileExtensions()) {
                if (candidate.equalsIgnoreCase(extension)) return language;
            }
        }
        return PLAIN;
    }

    /**
     * @return зарегистрированные языки в порядке регистрации
     */
    public static List<CodeLanguage> all() {
        synchronized (LANGUAGES) {
            return List.copyOf(new ArrayList<>(LANGUAGES.values()));
        }
    }

    private static String key(String id) {
        return id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Токенизатор без токенов.
     */
    private static final class PlainTokenizer implements CodeLineTokenizer, CodeTokenizer {
        static final PlainTokenizer INSTANCE = new PlainTokenizer();

        @Override
        public int tokenizeLine(String line, int startState, TokenSink sink) {
            return INITIAL_STATE;
        }

        @Override
        public List<CodeToken> tokenize(CodeTokenizationContext context) {
            return List.of();
        }
    }
}

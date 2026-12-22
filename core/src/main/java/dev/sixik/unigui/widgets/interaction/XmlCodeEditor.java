package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.style.StylePart;
import dev.sixik.unigui.xaml.*;
import dev.sixik.unigui.xaml.edit.ResourceCatalog;
import dev.sixik.unigui.xaml.format.UiFormat;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.load.DocumentValidator;
import dev.sixik.unigui.xaml.schema.Schema;
import dev.sixik.unigui.xaml.text.XamlAssist;
import dev.sixik.unigui.xaml.text.XamlText;

import java.util.List;

/**
 * XML-aware code editor shell for the widget editor code view.
 */
@AiDoc(
        summary = "Specialized XML and UI layout code editor with schema validation, formatting, and tag autocompletion.",
        purpose = "Provides specialized tooling for authoring UniGUI XML layout files with instant error checking and formatting.",
        useWhen = {
                "Live in-game UI designer and XML document preview.",
                "Custom UI file editor screens."
        },
        criticalRules = {
                "Automatically registers XML tokenizers and schema validators.",
                "formatXml() safely normalizes tags and indentation."
        },
        related = {"CodeEditor", "CodeTokenizer", "CodeValidator"})
@WikiPage(
        title = "<key:xml.code.editor.title>",
        slug = "xml-code-editor",
        category = "<key:core.widgets.interaction.category>",
        summary = "<key:xml.code.editor.summary>",
        order = 270)
@WikiSection(
        title = "<key:xml.code.editor.section.overview.title>",
        markdown = "<key:xml.code.editor.section.overview.body>",
        order = 10)
@WikiExample(
        title = "<key:xml.code.editor.example.basic.title>",
        code = "<key:xml.code.editor.example.basic.code>",
        order = 10)
@XamlWidget("XmlCodeEditor")
public class XmlCodeEditor extends CodeEditor {
    public static final String STYLE_TYPE = dev.sixik.unigui.api.style.StyleIds.Widget.XML_CODE_EDITOR;

    private Schema schema = Xaml.defaultSchema();
    private DocumentValidator.Result lastResult;
    /**
     * Последний разобранный документ: по нему подсказываются пины нод, пока текст не закончен.
     */
    private volatile UiDocument parsed;
    /**
     * Проверка по текущей схеме; ставится вместе с языком XAML и запускается автоматически после паузы.
     */
    private final CodeValidator schemaValidator = context -> {
        DocumentValidator.Result result = new DocumentValidator(schema()).validate(context.text());
        if (result.document() != null) parsed = result.document();
        return XamlAssist.locate(context.text(), result.diagnostics());
    };
    private final XamlAssist assist = new XamlAssist(this::schema, () -> parsed, () -> ResourceCatalog.NONE);

    @Override
    List<StylePart> editorParts() {
        return StylePart.XML_CODE_EDITOR;
    }

    public XmlCodeEditor() {
        languagePreset(CodeLanguagePreset.XAML);
        placeholder("<VBox>...</VBox>");
    }

    public XmlCodeEditor(String xml) {
        super(xml);
        languagePreset(CodeLanguagePreset.XAML);
        placeholder("<VBox>...</VBox>");
    }

    /**
     * Язык XAML здесь ещё и проверяет документ по {@link #schema()}.
     */
    @Override
    CodeEditor applyLanguage(CodeLanguage language, String id, CodeTokenizer tokenizer) {
        super.applyLanguage(language, id, tokenizer);
        if (language == CodeLanguages.XAML && schemaValidator != null) {
            validator(schemaValidator);
            assist(assist);
        }
        return this;
    }

    /**
     * Меняет источник подсказок, описаний и исправлений, например на знающий ресурсы проекта.
     *
     * @param next помощь при наборе
     * @return этот редактор
     */
    public XmlCodeEditor assist(XamlAssist next) {
        completionProvider(next).hoverProvider(next).actionProvider(next);
        return this;
    }

    /**
     * Дописывает закрывающий тег: после {@code >} — за кареткой, после {@code </} — перед ней.
     *
     * @param typed набранный символ
     */
    @Override
    protected void typeText(String typed) {
        super.typeText(typed);
        if (!autoClosePairs() || !typed.equals(">") && !typed.equals("/")) return;
        int cursor = cursorIndex();
        String closing = XamlText.scan(text()).closingAt(cursor);
        if (closing.isEmpty()) return;
        replaceRange(cursor, cursor, closing);
        if (typed.equals(">")) editorModel().cursorIndex(cursor);
    }

    /**
     * @return проверка по схеме, которую редактор ставит для языка XAML
     */
    public CodeValidator schemaValidator() {
        return schemaValidator;
    }

    @Override
    @XamlProperty(value = "text", category = "Content", defaultValue = "", description = "Editable XML source text.")
    public XmlCodeEditor text(String text) {
        super.text(text);
        return this;
    }

    @Override
    public XmlCodeEditor loadText(String text) {
        super.loadText(text);
        return this;
    }

    @Override
    public XmlCodeEditor markClean() {
        super.markClean();
        return this;
    }

    /**
     * @return реестр типов, по которому проверяется документ
     */
    public Schema schema() {
        return schema;
    }

    @WikiMethod(
            title = "<key:xml.code.editor.method.registry.title>",
            summary = "<key:xml.code.editor.method.registry.summary>")
    public XmlCodeEditor schema(Schema schema) {
        Schema next = schema == null ? Xaml.defaultSchema() : schema;
        if (this.schema == next) return this;
        this.schema = next;
        if (validator() == schemaValidator) autoValidate(autoValidate());
        return this;
    }

    /**
     * @return результат последней проверки или {@code null}, если она ещё не выполнялась
     */
    public DocumentValidator.Result lastResult() {
        return lastResult;
    }

    @WikiMethod(
            title = "<key:xml.code.editor.method.validate_xml.title>",
            summary = "<key:xml.code.editor.method.validate_xml.summary>")
    public boolean validateXml() {
        lastResult = new DocumentValidator(schema).validate(text());
        xmlDiagnostics(lastResult.diagnostics());
        return lastResult.valid();
    }

    @WikiMethod(
            title = "<key:xml.code.editor.method.format_xml.title>",
            summary = "<key:xml.code.editor.method.format_xml.summary>")
    public boolean formatXml() {
        lastResult = new DocumentValidator(schema).validate(text());
        xmlDiagnostics(lastResult.diagnostics());
        if (lastResult.document() == null) return false;
        text(XamlFormat.INSTANCE.write(lastResult.document(), new UiFormat.WriteOptions(4, false, 100)));
        return true;
    }

    public XmlCodeEditor xmlDiagnostics(List<UiDiagnostic> diagnostics) {
        if (diagnostics == null || diagnostics.isEmpty()) {
            clearDiagnostics();
            return this;
        }
        codeDiagnostics(XamlAssist.locate(text(), diagnostics));
        return this;
    }
}
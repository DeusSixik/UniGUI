package dev.sixik.unigui.xaml.text;

import dev.sixik.unigui.widgets.interaction.CodeAction;
import dev.sixik.unigui.widgets.interaction.CodeActionProvider;
import dev.sixik.unigui.widgets.interaction.CodeDiagnostic;
import dev.sixik.unigui.widgets.interaction.CodeEditor;
import dev.sixik.unigui.widgets.interaction.CodeHover;
import dev.sixik.unigui.widgets.interaction.CodeHoverProvider;
import dev.sixik.unigui.widgets.interaction.CompletionContext;
import dev.sixik.unigui.widgets.interaction.CompletionItem;
import dev.sixik.unigui.widgets.interaction.CompletionProvider;
import dev.sixik.unigui.xaml.UiDiagnostic;
import dev.sixik.unigui.xaml.UiDocument;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.edit.ResourceCatalog;
import dev.sixik.unigui.xaml.schema.Schema;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Помощь при наборе XAML: подсказки продолжения, описания под указателем и исправления ошибок.
 *
 * <pre>{@code
 * XamlAssist assist = new XamlAssist(session::schema, session::document, project::resources);
 * editor.completionProvider(assist).hoverProvider(assist).actionProvider(assist);
 * }</pre>
 *
 * <p>Работает и по незаконченному тексту ({@link XamlText}). Класс рассчитан на поток интерфейса.</p>
 */
public final class XamlAssist implements CompletionProvider, CodeHoverProvider, CodeActionProvider {
    /**
     * Помощь по встроенным виджетам, без проекта.
     */
    public static final XamlAssist DEFAULT = new XamlAssist(Xaml::defaultSchema, () -> null, () -> ResourceCatalog.NONE);

    private final Supplier<Schema> schema;
    private final Supplier<UiDocument> document;
    private final Supplier<ResourceCatalog> resources;
    private XamlText scanned = XamlText.scan("");

    /**
     * @param schema    реестр типов документа
     * @param document  последний разобранный документ, может возвращать {@code null}; по нему подсказываются пины нод
     * @param resources ресурсы проекта, может возвращать {@code null}
     */
    public XamlAssist(Supplier<Schema> schema, Supplier<UiDocument> document, Supplier<ResourceCatalog> resources) {
        this.schema = schema;
        this.document = document;
        this.resources = resources;
    }

    /**
     * @return разметка текста; повторный вызов с тем же текстом её не пересчитывает
     */
    public XamlText scan(String text) {
        if (!scanned.text().equals(text)) scanned = XamlText.scan(text);
        return scanned;
    }

    private XamlScope scope(String text) {
        return new XamlScope(scan(text), schema.get(), document.get(), resources.get());
    }

    @Override
    public List<CompletionItem> complete(CompletionContext context) {
        return new XamlCompletion(scope(context.text())).complete(context.cursorIndex());
    }

    @Override
    public boolean triggers(CompletionContext context, char typed) {
        XamlText.Place place = scan(context.text()).placeAt(context.cursorIndex());
        return switch (place.kind()) {
            case ELEMENT_NAME, CLOSING_NAME -> true;
            // После пробела в теге часто нажимают Enter, и открытый список вставил бы ненужный атрибут.
            case ATTRIBUTE_NAME -> !Character.isWhitespace(typed);
            // Заготовки {Binding } и {Command } есть почти у всех свойств; ради них одних список не открывается.
            case ATTRIBUTE_VALUE -> typed == '{' || complete(context).stream().anyMatch(item -> item.caretOffset() < 0);
            default -> false;
        };
    }

    @Override
    public Optional<CodeHover> hover(CompletionContext context) {
        return new XamlHover(scope(context.text())).at(context.cursorIndex());
    }

    @Override
    public List<CodeAction> actions(CompletionContext context, List<CodeEditor.Diagnostic> problems) {
        XamlScope scope = scope(context.text());
        Map<String, CodeAction> result = new LinkedHashMap<>();
        for (CodeEditor.Diagnostic problem : problems) {
            if (!problem.hasLocation()) continue;
            for (CodeAction action : new XamlFixes(scope).at(scope.text.offset(problem.line(), problem.column()))) {
                result.putIfAbsent(action.title(), action);
            }
        }
        return List.copyOf(result.values());
    }

    /**
     * Переводит замечания к документу в замечания к тексту: вместо одной точки — всё слово или атрибут, к которому
     * замечание относится.
     *
     * @param text     текст, к которому относятся позиции
     * @param problems замечания
     * @return замечания с диапазонами, в том же порядке
     */
    public static List<CodeDiagnostic> locate(String text, List<UiDiagnostic> problems) {
        if (problems.isEmpty()) return List.of();
        XamlText scan = XamlText.scan(text);
        return problems.stream().map(problem -> locate(scan, problem)).toList();
    }

    private static CodeDiagnostic locate(XamlText scan, UiDiagnostic problem) {
        if (!problem.hasLocation()) {
            return new CodeDiagnostic(CodeEditor.Severity.ERROR, 1, 1, problem.message());
        }
        int start = scan.offset(problem.line(), problem.column());
        int end = scan.elementStartingAt(start).map(XamlText.Element::nameEnd)
                .or(() -> scan.attributeAt(start).map(XamlText.Attribute::end))
                .orElseGet(() -> closingTagEnd(scan.text(), start));
        int line = scan.text().indexOf('\n', start);
        if (line >= 0) end = Math.min(end, line); // подчёркивание не выходит за свою строку
        return new CodeDiagnostic(CodeEditor.Severity.ERROR, problem.line(), problem.column(), problem.line(),
                problem.column() + Math.max(1, end - start), problem.message());
    }

    private static int closingTagEnd(String text, int start) {
        if (!text.startsWith("</", start)) return start + 1;
        int end = text.indexOf('>', start);
        return end < 0 ? start + 2 : end + 1;
    }
}

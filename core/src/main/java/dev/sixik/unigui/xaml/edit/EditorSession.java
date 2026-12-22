package dev.sixik.unigui.xaml.edit;

import dev.sixik.unigui.api.event.EventSubscription;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.xaml.*;
import dev.sixik.unigui.xaml.bind.XamlBindingContext;
import dev.sixik.unigui.xaml.bind.XamlObservableValue;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.load.DocumentValidator;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.schema.Schema;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Сессия редактирования одного документа: дерево разметки, текст, выбор, история отмены и диагностика.
 *
 * <p>Сессия держит две согласованные формы документа: дерево ({@link #document()}) для визуального редактора и
 * текст ({@link #text()}) для режима кода. Правки через {@link #apply(Edit)} меняют дерево и пересобирают текст;
 * {@link #replaceText(String)} разбирает текст заново. Если текст синтаксически некорректен, сессия сохраняет
 * последнее корректное дерево, а сам текст остаётся в буфере, поэтому пользователь не теряет набранное.</p>
 *
 * <p>Диагностика разделена на каналы ({@link Channel}): ошибки разбора, проверки по схеме и отклонённых правок
 * показываются независимо.</p>
 *
 * <p>Класс не потокобезопасен: сессию ведёт поток интерфейса.</p>
 */
public final class EditorSession {
    private final Schema schema;
    private final DocumentSource source;
    private final EditHistory history = new EditHistory();
    private final List<Consumer<SessionChange>> listeners = new CopyOnWriteArrayList<>();
    private final Map<Channel, List<UiDiagnostic>> diagnostics = new EnumMap<>(Channel.class);
    private UiDocument document;
    private Function<UiNode, Widget> layoutPreview;
    private XamlBindingContext previewBindings;
    private String text;
    private String savedText;
    /**
     * Текст новее дерева: он набран через {@link #deferText} и ещё не разобран.
     */
    private boolean textPending;
    /**
     * Выбранные узлы по порядку выбора; последний — главный, его показывает инспектор.
     */
    private List<UiNode> selection = List.of();
    private Mode mode = Mode.VISUAL;
    /**
     * Контракт мода, если документ — экран мода.
     */
    private dev.sixik.unigui.xaml.component.UiContract provided;

    private EditorSession(Schema schema, DocumentSource source, String initialText) {
        this.schema = schema == null ? Xaml.defaultSchema() : schema;
        this.source = source;
        this.document = owned(parseOrThrow(initialText));
        this.text = initialText;
        this.savedText = initialText;
        for (Channel channel : Channel.values()) diagnostics.put(channel, List.of());
        revalidate();
    }

    /**
     * Создаёт сессию для документа в памяти.
     *
     * @param xaml текст документа
     * @return сессия
     * @throws XamlLoadException если текст синтаксически некорректен
     */
    public static EditorSession create(String xaml) {
        return create(xaml, Xaml.defaultSchema());
    }

    /**
     * Создаёт сессию с собственным реестром типов.
     *
     * @param xaml   текст документа
     * @param schema реестр типов
     * @return сессия
     * @throws XamlLoadException если текст синтаксически некорректен
     */
    public static EditorSession create(String xaml, Schema schema) {
        return new EditorSession(schema, null, xaml);
    }

    /**
     * Открывает документ из источника.
     *
     * @param source источник
     * @return сессия, у которой {@link #save()} пишет обратно в источник
     * @throws XamlLoadException если сохранённый текст синтаксически некорректен
     */
    public static EditorSession open(DocumentSource source) {
        return open(source, Xaml.defaultSchema());
    }

    /**
     * Открывает документ из источника с собственным реестром типов.
     *
     * @param source источник
     * @param schema реестр типов
     * @return сессия
     */
    public static EditorSession open(DocumentSource source, Schema schema) {
        return new EditorSession(schema, source, source.readText());
    }

    private static UiDocument parseOrThrow(String xaml) {
        try {
            return XamlFormat.INSTANCE.read(xaml);
        } catch (UiParseException failure) {
            throw new XamlLoadException("Cannot parse XAML source: " + failure.reason(), failure.location(), failure);
        }
    }

    private static boolean same(List<UiNode> first, List<UiNode> second) {
        if (first.size() != second.size()) return false;
        for (int i = 0; i < first.size(); i++) if (first.get(i) != second.get(i)) return false;
        return true;
    }

    /**
     * Документ проекта видит структуры и виджеты этого проекта.
     */
    private UiDocument owned(UiDocument parsed) {
        parsed.root().library(dev.sixik.unigui.xaml.component.Library.providing(schema.library(), provided));
        return parsed;
    }

    /**
     * Делает документ экраном мода: граф, палитра и проверка видят члены контракта мода.
     *
     * @param contract контракт мода или {@code null}
     * @return эта сессия
     */
    public EditorSession provided(dev.sixik.unigui.xaml.component.UiContract contract) {
        this.provided = contract;
        document.root().library(dev.sixik.unigui.xaml.component.Library.providing(schema.library(), contract));
        // Документ уже проверили при открытии без членов мода: та проверка устарела.
        List<UiDiagnostic> before = diagnostics.get(Channel.VALIDATION);
        revalidate();
        if (!before.equals(diagnostics.get(Channel.VALIDATION))) emit(SessionChange.Kind.DIAGNOSTICS_CHANGED);
        return this;
    }

    /**
     * @return контракт мода этого документа или {@code null}
     */
    public dev.sixik.unigui.xaml.component.UiContract provided() {
        return provided;
    }

    /**
     * @return последнее корректное дерево документа
     */
    public UiDocument document() {
        return document;
    }

    /**
     * @return имя источника документа (обычно имя файла) или пустая строка, если источника нет
     */
    public String title() {
        return source == null ? "" : source.title();
    }

    /**
     * @return текст документа; при ошибке разбора это то, что набрал пользователь
     */
    public String text() {
        return text;
    }

    /**
     * @return {@code true}, если текст отличается от сохранённого
     */
    public boolean dirty() {
        return !text.equals(savedText);
    }

    /**
     * @return реестр типов, по которому проверяется документ
     */
    public Schema schema() {
        return schema;
    }

    /**
     * Supplies live widgets and their binding sources for layout inspection.
     * A lookup must return null for nodes outside the current preview.
     */
    public void layoutPreview(Function<UiNode, Widget> lookup, XamlBindingContext bindings) {
        layoutPreview = Objects.requireNonNull(lookup);
        previewBindings = bindings;
    }

    /** Detaches the current preview when the document is closed or cannot be reloaded. */
    public void clearLayoutPreview() {
        layoutPreview = null;
        previewBindings = null;
    }

    /** Источник данных текущего предпросмотра для диагностики привязок в Inspector. */
    public Optional<XamlObservableValue<?>> previewBinding(String path) {
        return previewBindings == null || path.isBlank() ? Optional.empty() : previewBindings.value(path);
    }

    boolean hasPreviewBinding(String path, Class<?> type) {
        var source = previewBinding(path).orElse(null);
        return source != null && type.isAssignableFrom(source.valueType());
    }

    /** Текущий экземпляр на холсте или null, если узел не представлен в предпросмотре. */
    public Widget previewWidget(UiNode node) {
        return layoutPreview == null ? null : layoutPreview.apply(node);
    }

    /**
     * @return текущий режим представления
     */
    public Mode mode() {
        return mode;
    }

    /**
     * Переключает режим представления.
     *
     * @param next новый режим
     */
    public void mode(Mode next) {
        if (next == null || next == mode) return;
        mode = next;
        emit(SessionChange.Kind.MODE_CHANGED);
    }

    /**
     * @return главный выбранный узел: единственный или выбранный последним
     */
    public Optional<UiNode> selected() {
        return selection.isEmpty() ? Optional.empty() : Optional.of(selection.get(selection.size() - 1));
    }

    /**
     * @return все выбранные узлы по порядку выбора; главный ({@link #selected()}) последний
     */
    public List<UiNode> selection() {
        return selection;
    }

    /**
     * @return адрес выбранного узла
     */
    public Optional<NodePath> selectedPath() {
        return NodePath.find(document, selected().orElse(null));
    }

    /**
     * Выбирает узел. Повторный выбор того же узла событий не вызывает.
     *
     * @param node узел документа или {@code null}, чтобы снять выбор
     */
    public void select(UiNode node) {
        selectAll(node == null ? List.of() : List.of(node));
    }

    /**
     * Выбирает несколько узлов. Повторы отбрасываются; тот же выбор событий не вызывает.
     *
     * @param nodes узлы документа; последний становится главным
     */
    public void selectAll(Collection<UiNode> nodes) {
        Set<UiNode> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        List<UiNode> next = new ArrayList<>();
        for (UiNode node : nodes) if (node != null && seen.add(node)) next.add(node);
        if (same(selection, next)) return;
        selection = List.copyOf(next);
        emit(SessionChange.Kind.SELECTION_CHANGED);
    }

    /**
     * Добавляет узел к выбору, а выбранный убирает из него (Ctrl и щелчок).
     *
     * @param node узел документа
     */
    public void toggleSelection(UiNode node) {
        List<UiNode> next = new ArrayList<>(selection);
        if (!next.removeIf(selected -> selected == node)) next.add(node);
        selectAll(next);
    }

    /**
     * Выбирает узел по адресу.
     *
     * @param path адрес или {@code null}, чтобы снять выбор
     */
    public void select(NodePath path) {
        select(path == null ? null : path.resolve(document).orElse(null));
    }

    /**
     * Применяет правку, если она допустима.
     *
     * @param edit правка
     * @return {@code true}, если правка применена; иначе документ не изменён, а причина доступна в
     * {@link Channel#EDIT}
     */
    public boolean apply(Edit edit) {
        return apply(edit, null);
    }

    /**
     * Применяет правку как часть непрерывного жеста: все правки с одним и тем же объектом {@code gesture}, идущие
     * подряд, отменяются одним шагом. Так перетаскивание мышью меняет документ на каждом движении, а в истории
     * остаётся один шаг.
     *
     * @param edit    правка, которая только задаёт свойства
     * @param gesture метка жеста, своя у каждого перетаскивания, или {@code null}
     * @return то же, что {@link #apply(Edit)}
     */
    public boolean apply(Edit edit, Object gesture) {
        flushText();
        Optional<String> problem = edit.check(schema);
        if (problem.isPresent()) {
            setDiagnostics(Channel.EDIT, List.of(new UiDiagnostic(problem.get())));
            return false;
        }
        int undoBefore = history.undoCount();
        int redoBefore = history.redoCount();
        history.execute(edit, gesture);
        afterDocumentChange(undoBefore, redoBefore);
        return true;
    }

    /**
     * Выполняет несколько правок как одну: один шаг отмены на всё действие. Если тело вернуло {@code false} или
     * бросило исключение, всё уже применённое внутри откатывается, и документ остаётся прежним.
     *
     * <p>Действие внутри другого действия становится его частью: шаг отмены один, а откатывает всё внешнее. Поэтому
     * внешнее тело обязано вернуть {@code false}, если не вышло вложенное.</p>
     *
     * @param label описание шага отмены
     * @param body  правки; внутри вызывается {@link #apply}; {@code false} означает «не вышло»
     * @return {@code true}, если все правки применены
     */
    public boolean transaction(String label, java.util.function.BooleanSupplier body) {
        if (history.grouping()) return body.getAsBoolean();
        flushText();
        String before = text;
        history.beginGroup();
        boolean done;
        try {
            done = body.getAsBoolean();
        } catch (RuntimeException failure) {
            history.abortGroup();
            afterDocumentChange(history.undoCount(), history.redoCount(), before);
            throw failure;
        }
        if (!done) {
            // Причина отказа последней правки переживает откат: без неё автор увидел бы только «правка отклонена».
            List<UiDiagnostic> reason = diagnostics(Channel.EDIT);
            history.abortGroup();
            afterDocumentChange(history.undoCount(), history.redoCount(), before);
            if (!reason.isEmpty()) setDiagnostics(Channel.EDIT, reason);
            return false;
        }
        history.endGroup(label);
        emit(SessionChange.Kind.UNDO_STACK_CHANGED);
        return true;
    }

    /**
     * Отменяет последнюю правку.
     *
     * @return {@code true}, если было что отменять
     */
    public boolean undo() {
        flushText();
        int undoBefore = history.undoCount();
        int redoBefore = history.redoCount();
        if (history.undo().isEmpty()) return false;
        afterDocumentChange(undoBefore, redoBefore);
        return true;
    }

    /**
     * Повторяет последнюю отменённую правку.
     *
     * @return {@code true}, если было что повторять
     */
    public boolean redo() {
        flushText();
        int undoBefore = history.undoCount();
        int redoBefore = history.redoCount();
        if (history.redo().isEmpty()) return false;
        afterDocumentChange(undoBefore, redoBefore);
        return true;
    }

    /**
     * @return число шагов отмены
     */
    public int undoCount() {
        return history.undoCount();
    }

    /**
     * @return число шагов повтора
     */
    public int redoCount() {
        return history.redoCount();
    }

    /**
     * @return описание правки, которую отменит {@link #undo()}
     */
    public Optional<String> undoLabel() {
        return history.undoLabel();
    }

    /**
     * @return описание правки, которую повторит {@link #redo()}
     */
    public Optional<String> redoLabel() {
        return history.redoLabel();
    }

    private void afterDocumentChange(int undoBefore, int redoBefore) {
        afterDocumentChange(undoBefore, redoBefore, XamlFormat.INSTANCE.write(document));
    }

    /**
     * Откат группы возвращает и прежний текст: отклонённая правка не должна переформатировать документ.
     */
    private void afterDocumentChange(int undoBefore, int redoBefore, String newText) {
        text = newText;
        textPending = false;
        setDiagnosticsQuietly(Channel.PARSE, List.of());
        setDiagnosticsQuietly(Channel.EDIT, List.of());
        keepSelectionInDocument();
        revalidate();
        emit(SessionChange.Kind.DOCUMENT_CHANGED);
        if (history.undoCount() != undoBefore || history.redoCount() != redoBefore) {
            emit(SessionChange.Kind.UNDO_STACK_CHANGED);
        }
    }

    /**
     * Узел, исчезнувший из документа (удалён или откат вставки), уходит и из выбора.
     */
    private void keepSelectionInDocument() {
        if (selection.isEmpty()) return;
        List<UiNode> kept = selection.stream().filter(node -> NodePath.find(document, node).isPresent()).toList();
        if (kept.size() == selection.size()) return;
        selection = kept;
        emit(SessionChange.Kind.SELECTION_CHANGED);
    }

    /**
     * Запоминает набираемый текст, не разбирая его. {@link #text()}, {@link #dirty()} и {@link #save()} сразу видят
     * новый текст, а дерево и диагностика обновятся при {@link #flushText()}; любая правка документа вызывает его сама.
     *
     * @param newText текст на экране
     */
    public void deferText(String newText) {
        String value = newText == null ? "" : newText;
        if (value.equals(text)) return;
        text = value;
        textPending = true;
        emit(SessionChange.Kind.TEXT_CHANGED);
    }

    /**
     * Разбирает текст, отложенный {@link #deferText}, так же, как {@link #replaceText}.
     *
     * @return {@code false}, если текст не разобрался
     */
    public boolean flushText() {
        return textPending ? replaceText(text) : diagnostics(Channel.PARSE).isEmpty();
    }

    /**
     * Заменяет текст документа (режим кода).
     *
     * <p>Корректный текст заменяет дерево и очищает историю отмены, потому что старые правки ссылались на узлы
     * прежнего дерева. Выбор переносится на узел с тем же адресом. Некорректный текст остаётся в буфере, дерево
     * не меняется, ошибка попадает в {@link Channel#PARSE}.</p>
     *
     * @param newText новый текст
     * @return {@code true}, если текст разобран и принят как документ
     */
    public boolean replaceText(String newText) {
        String value = newText == null ? "" : newText;
        textPending = false;
        UiDocument parsed;
        try {
            parsed = XamlFormat.INSTANCE.read(value);
        } catch (UiParseException failure) {
            text = value;
            // Позиции прежних замечаний относятся к тексту, которого больше нет.
            setDiagnosticsQuietly(Channel.VALIDATION, List.of());
            setDiagnostics(Channel.PARSE, List.of(new UiDiagnostic(
                    "Cannot parse XAML source: " + failure.reason(), failure.location())));
            return false;
        }
        install(parsed, value);
        return true;
    }

    private void install(UiDocument parsed, String newText) {
        List<NodePath> kept = selection.stream().flatMap(node -> NodePath.find(document, node).stream()).toList();
        boolean hadHistory = history.undoCount() > 0 || history.redoCount() > 0;
        history.clear();
        document = owned(parsed);
        text = newText;
        setDiagnosticsQuietly(Channel.PARSE, List.of());
        setDiagnosticsQuietly(Channel.EDIT, List.of());
        List<UiNode> before = selection;
        selection = kept.stream().flatMap(path -> path.resolve(document).stream()).toList();
        revalidate();
        emit(SessionChange.Kind.DOCUMENT_CHANGED);
        if (hadHistory) emit(SessionChange.Kind.UNDO_STACK_CHANGED);
        if (!same(before, selection)) emit(SessionChange.Kind.SELECTION_CHANGED);
    }

    /**
     * @return {@code true}, если у сессии есть источник и он принимает запись
     */
    public boolean canSave() {
        return source != null && source.writable();
    }

    /**
     * Записывает текст в источник.
     *
     * @return {@code true}, если источник доступен для записи и запись выполнена
     */
    public boolean save() {
        if (source == null || !source.writable()) return false;
        source.writeText(text);
        savedText = text;
        emit(SessionChange.Kind.SAVED);
        return true;
    }

    /**
     * Возвращает документ к сохранённому состоянию.
     *
     * @return {@code true}, если сохранённый текст разобран
     */
    public boolean revert() {
        String saved = source != null ? source.readText() : savedText;
        textPending = false;
        UiDocument parsed;
        try {
            parsed = XamlFormat.INSTANCE.read(saved);
        } catch (UiParseException failure) {
            text = saved;
            savedText = saved;
            setDiagnostics(Channel.PARSE, List.of(new UiDiagnostic(
                    "Cannot parse XAML source: " + failure.reason(), failure.location())));
            return false;
        }
        savedText = saved;
        install(parsed, saved);
        emit(SessionChange.Kind.REVERTED);
        return true;
    }

    /**
     * Считает текущий текст сохранённым, не обращаясь к источнику.
     */
    public void markClean() {
        savedText = text;
    }

    /**
     * Диагностика одного канала.
     *
     * @param channel канал
     * @return неизменяемый список
     */
    public List<UiDiagnostic> diagnostics(Channel channel) {
        return diagnostics.get(channel);
    }

    /**
     * @return диагностика всех каналов в порядке: разбор, проверка, правка
     */
    public List<UiDiagnostic> allDiagnostics() {
        List<UiDiagnostic> all = new ArrayList<>();
        for (Channel channel : Channel.values()) all.addAll(diagnostics.get(channel));
        return all;
    }

    private void revalidate() {
        List<UiDiagnostic> found = new DocumentValidator(schema).validate(document).diagnostics();
        if (!found.isEmpty()) {
            // Узлы помнят место, где их прочли; после правок дерева оно устарело, а новые узлы места не имеют.
            try {
                UiDocument current = owned(XamlFormat.INSTANCE.read(text));
                List<UiDiagnostic> located = new DocumentValidator(schema).validate(current).diagnostics();
                if (!located.isEmpty()) found = located;
            } catch (UiParseException impossible) {
                // записанный документ обязан читаться; если нет, остаются прежние позиции
            }
        }
        setDiagnosticsQuietly(Channel.VALIDATION, found);
    }

    private void setDiagnostics(Channel channel, List<UiDiagnostic> next) {
        if (setDiagnosticsQuietly(channel, next)) emit(SessionChange.Kind.DIAGNOSTICS_CHANGED);
    }

    private boolean setDiagnosticsQuietly(Channel channel, List<UiDiagnostic> next) {
        List<UiDiagnostic> copy = List.copyOf(next);
        if (diagnostics.get(channel).equals(copy)) return false;
        diagnostics.put(channel, copy);
        return true;
    }

    /**
     * Подписывается на изменения сессии.
     *
     * @param listener обработчик, вызывается в потоке, который меняет сессию
     * @return подписка; закрытие её отменяет
     */
    public EventSubscription onChanged(Consumer<SessionChange> listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    private void emit(SessionChange.Kind kind) {
        SessionChange change = new SessionChange(kind);
        for (Consumer<SessionChange> listener : listeners) listener.accept(change);
    }

    /**
     * Режим представления документа.
     */
    public enum Mode {
        /**
         * Визуальный редактор.
         */
        VISUAL,
        /**
         * Текст документа.
         */
        CODE,
        /**
         * Оба представления рядом.
         */
        SPLIT
    }

    /**
     * Источник диагностики.
     */
    public enum Channel {
        /**
         * Синтаксические ошибки текста.
         */
        PARSE,
        /**
         * Проверка документа по схеме.
         */
        VALIDATION,
        /**
         * Причина, по которой последняя правка была отклонена.
         */
        EDIT
    }
}

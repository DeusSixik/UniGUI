package dev.sixik.unigui.editor;

import dev.sixik.unigui.api.event.EventSubscription;
import dev.sixik.unigui.editorkit.EditorSelection;

import java.util.*;

/**
 * Общие службы одного редактора: шина событий, команды, открытые документы с их выбором и реестр сервисов.
 *
 * <p>Панели получают контекст при создании и общаются только через него. Контекст не зависит от виджетов, поэтому
 * его можно создавать и проверять без экрана.</p>
 */
public final class EditorContext {
    private final EditorEvents events = new EditorEvents();
    private final EditorDocuments documents = new EditorDocuments(this);
    private final EditorCommands commands = new EditorCommands(this);
    private final Map<Class<?>, Object> services = new LinkedHashMap<>();
    private List<Object> announced = List.of();
    private EditorDocument document;
    private EventSubscription documentSubscription;
    private Optional<EditorDocument> commandOverride = Optional.empty();

    /** Документ активной панели для команд Save, Undo и Redo. */
    public Optional<EditorDocument> commandTarget() {
        return commandOverride.isPresent() ? commandOverride : document();
    }

    /** Передача null возвращает команды открытой вкладке. */
    public void commandTarget(EditorDocument override) {
        commandOverride = Optional.ofNullable(override);
    }

    /**
     * Создаёт пустой контекст.
     */
    public EditorContext() {
    }

    /**
     * @return шина событий
     */
    public EditorEvents events() {
        return events;
    }

    /**
     * @return открытые документы
     */
    public EditorDocuments documents() {
        return documents;
    }

    /**
     * Выбор принадлежит документу: у каждого открытого документа он свой и возвращается вместе с ним.
     *
     * @return выбор текущего документа; без документа — отдельный выбор окна
     */
    public EditorSelection<Object> selection() {
        return documents.state(document, DocumentSelection.class, () -> new DocumentSelection(this)).items;
    }

    private void announceSelection() {
        List<Object> items = selection().state().items();
        if (items.equals(announced)) return;
        announced = items;
        events.post(new SelectionChanged(items));
    }

    /**
     * @return реестр команд
     */
    public EditorCommands commands() {
        return commands;
    }

    /**
     * @return текущий документ
     */
    public Optional<EditorDocument> document() {
        return Optional.ofNullable(document);
    }

    /**
     * Делает документ текущим и, если он ещё не открыт, добавляет его к открытым. Прежний документ остаётся
     * открытым; закрывает документы {@link EditorDocuments#close}.
     *
     * @param next документ или {@code null}, чтобы не показывать ни одного
     */
    public void document(EditorDocument next) {
        if (next == document) return;
        if (documentSubscription != null) documentSubscription.unsubscribe();
        documentSubscription = null;
        EditorDocument previous = document;
        document = next;
        if (next != null) documents.add(next);
        if (next != null) documentSubscription = next.onChanged(() -> events.post(new DocumentEdited(next)));
        events.post(new DocumentChanged(previous, next));
        announceSelection();
    }

    /**
     * Публикует сервис для панелей.
     *
     * @param type    ключ — класс или интерфейс сервиса
     * @param service реализация
     * @param <T>     тип сервиса
     * @return этот контекст
     * @throws IllegalArgumentException если сервис этого типа уже опубликован
     */
    public <T> EditorContext provide(Class<T> type, T service) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(service, "service");
        if (services.putIfAbsent(type, service) != null) {
            throw new IllegalArgumentException("Service already provided: " + type.getName());
        }
        return this;
    }

    /**
     * @param type класс сервиса
     * @param <T>  тип
     * @return сервис или пусто
     */
    public <T> Optional<T> service(Class<T> type) {
        return Optional.ofNullable(type.cast(services.get(type)));
    }

    /**
     * @param type класс сервиса
     * @param <T>  тип
     * @return сервис
     * @throws IllegalStateException если сервис не опубликован
     */
    public <T> T require(Class<T> type) {
        return service(type).orElseThrow(
                () -> new IllegalStateException("Editor service is not provided: " + type.getName()));
    }

    /**
     * Текущий документ сменился.
     *
     * @param previous прежний документ или {@code null}
     * @param current  новый документ или {@code null}
     */
    public record DocumentChanged(EditorDocument previous, EditorDocument current) {
    }

    /**
     * Текущий документ изменился (правка, отмена, сохранение).
     *
     * @param document документ
     */
    public record DocumentEdited(EditorDocument document) {
    }

    /**
     * Выбор текущего документа изменился или текущим стал документ с другим выбором.
     *
     * @param items выбранные объекты
     */
    public record SelectionChanged(List<Object> items) {
        public SelectionChanged {
            items = List.copyOf(items);
        }
    }

    /**
     * Выбор одного документа; об изменениях текущего узнают подписчики {@link SelectionChanged}.
     */
    private static final class DocumentSelection {
        private final EditorSelection<Object> items = new EditorSelection<>();
        private boolean ready;

        private DocumentSelection(EditorContext context) {
            // Подписка сразу отдаёт исходное пустое состояние: сообщать о нём незачем.
            items.subscribe(state -> {
                if (ready) context.announceSelection();
            });
            ready = true;
        }
    }
}

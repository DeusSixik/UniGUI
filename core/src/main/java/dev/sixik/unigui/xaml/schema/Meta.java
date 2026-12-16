package dev.sixik.unigui.xaml.schema;

/**
 * Редакторские метаданные свойства: то, что инспектор показывает рядом с полем ввода.
 *
 * <p>Все поля необязательны. Что не задано, {@link PropertyInfo} выводит сам: заголовок — из имени
 * ({@code backgroundTexture → Background Texture}), категорию — из смысла имени, тип редактора — из
 * конвертера. Класс иммутабелен, каждый метод возвращает новый экземпляр.</p>
 */
public final class Meta {
    private static final Meta EMPTY = new Meta(null, null, null, null, null, null);

    private final String displayName;
    private final String category;
    private final String defaultValue;
    private final String description;
    private final ValueKind kind;
    private final String payload;

    private Meta(String displayName, String category, String defaultValue, String description, ValueKind kind,
                 String payload) {
        this.displayName = displayName;
        this.category = category;
        this.defaultValue = defaultValue;
        this.description = description;
        this.kind = kind;
        this.payload = payload;
    }

    /**
     * Возвращает пустые метаданные.
     *
     * @return общий неизменяемый экземпляр
     */
    public static Meta of() {
        return EMPTY;
    }

    /**
     * Создаёт метаданные с категорией.
     *
     * @param category категория («Layout», «Appearance», «Behavior», «Content» …)
     * @return метаданные
     */
    public static Meta category(String category) {
        return EMPTY.withCategory(category);
    }

    public Meta displayName(String value) {
        return new Meta(value, category, defaultValue, description, kind, payload);
    }

    public Meta withCategory(String value) {
        return new Meta(displayName, value, defaultValue, description, kind, payload);
    }

    public Meta defaultValue(String value) {
        return new Meta(displayName, category, value, description, kind, payload);
    }

    public Meta description(String value) {
        return new Meta(displayName, category, defaultValue, value, kind, payload);
    }

    /**
     * Явно задаёт тип редактора, когда конвертер его не определяет (например, строка, которая на самом деле
     * имя команды).
     *
     * @param value тип редактора
     * @return метаданные
     */
    public Meta kind(ValueKind value) {
        return new Meta(displayName, category, defaultValue, description, value, payload);
    }

    /**
     * Данные, которые действие передаёт событию компонента, в записи аргументов контракта: {@code value:float}. Имя
     * аргумента совпадает с именем свойства виджета, откуда берётся значение.
     *
     * @param value список аргументов
     * @return метаданные
     */
    public Meta payload(String value) {
        return new Meta(displayName, category, defaultValue, description, kind, value);
    }

    String payload() {
        return payload;
    }

    String displayName() {
        return displayName;
    }

    String category() {
        return category;
    }

    String defaultValue() {
        return defaultValue;
    }

    String description() {
        return description;
    }

    ValueKind kind() {
        return kind;
    }
}

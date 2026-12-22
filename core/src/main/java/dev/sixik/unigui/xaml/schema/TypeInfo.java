package dev.sixik.unigui.xaml.schema;

import dev.sixik.unigui.api.style.StylePart;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.api.text.FontTarget;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.xaml.UiName;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Схема одного типа виджета: имя в документе, фабрика, свойства и правила для вложенных виджетов.
 *
 * <p>Экземпляр иммутабелен и строится лениво при первом обращении к типу в {@link Schema}, поэтому экран,
 * которому нужны десять виджетов, не платит за остальные шестьдесят.</p>
 *
 * @param <T> runtime-тип виджета
 */
public final class TypeInfo<T extends Widget> {
    /** Identifies who consumes a property in the current parent and child relationship. */
    public enum LayoutRole { GENERAL, CONTAINER, SLOT, INACTIVE }

    /** Placement of document children, which can differ from the layout of a control's internal parts. */
    public enum ContentLayout { FLEX, GRID, STACK, OTHER }

    /** Returns the layout that arranges direct children. */
    public ContentLayout contentLayout() {
        return contentLayout;
    }

    /** Returns the layout of a named slot, or the direct content layout for a null slot. */
    public ContentLayout contentLayout(String slot) {
        if (slot == null) return contentLayout;
        SlotInfo<T> info = slots.get(slot);
        if (info == null || info.template() != null) return ContentLayout.OTHER;
        return slotLayouts.getOrDefault(slot, contentLayout);
    }

    /** Whether this slot can switch layout while its owner is visible in the preview. */
    public boolean dynamicLayout(String slot) {
        if (liveLayout == null) return false;
        SlotInfo<T> info = slot == null ? null : slots.get(slot);
        return slot == null || (info != null && info.template() == null);
    }

    /** Falls back to the declared slot when there is no matching instance or the resolver defers. */
    public ContentLayout contentLayout(String slot, Widget owner) {
        if (dynamicLayout(slot) && javaType.isInstance(owner)) {
            ContentLayout layout = liveLayout.apply(javaType.cast(owner), slot);
            if (layout != null) return layout;
        }
        return contentLayout(slot);
    }

    /**
     * Classifies a property for editing without removing it from the serialization schema.
     * Pass a null parent for a root or for a child outside normal flow.
     */
    public LayoutRole layoutRole(PropertyInfo<?, ?> property, TypeInfo<?> parent) {
        return layoutRoleIn(property, parent == null ? ContentLayout.OTHER : parent.contentLayout());
    }

    /** Classifies a property in the slot that actually hosts the widget. */
    public LayoutRole layoutRoleIn(PropertyInfo<?, ?> property, ContentLayout layout) {
        return CommonProperties.layoutRole(property, javaType, layout);
    }

    private final UiName name;
    private final Class<T> javaType;
    private final Supplier<T> factory;
    private final String displayName;
    private final String category;
    private final String description;
    private final Map<String, PropertyInfo<? super T, ?>> properties;
    private final Map<String, Integer> order;
    private final ChildSink<T> content;
    private final ContentLayout contentLayout;
    private final BiFunction<? super T, String, ContentLayout> liveLayout;
    private final Map<String, ContentLayout> slotLayouts;
    private final BiConsumer<? super T, LoadContext> afterLoad;
    private final Function<? super T, List<Widget>> childSource;
    private final boolean childrenNotExportable;
    private final Map<String, SlotInfo<T>> slots;
    private final List<StylePart> styleParts;

    /** Части виджета, для которых Inspector может редактировать локальные свойства. */
    public List<StylePart> styleParts() {
        return styleParts;
    }

    private TypeInfo(Builder<T> builder, Map<String, PropertyInfo<? super T, ?>> properties) {
        this.childSource = builder.childSource;
        this.styleParts = builder.styleParts;
        if (!styleParts.isEmpty()) validateParts(builder.name, properties);
        this.afterLoad = builder.afterLoad;
        this.childrenNotExportable = builder.childrenNotExportable;
        Map<String, Integer> positions = new java.util.HashMap<>(properties.size() * 2);
        for (String propertyName : properties.keySet()) positions.put(propertyName, positions.size());
        this.order = positions;
        this.name = builder.name;
        this.javaType = builder.javaType;
        this.factory = builder.factory;
        this.displayName = builder.displayName != null ? builder.displayName : builder.name.local();
        this.category = builder.category != null && !builder.category.isBlank()
                ? builder.category : defaultCategory(builder.name.local());
        this.description = builder.description == null ? "" : builder.description;
        this.properties = Collections.unmodifiableMap(properties);
        this.content = builder.content;
        this.contentLayout = builder.contentLayout;
        this.liveLayout = builder.liveLayout;
        this.slotLayouts = Map.copyOf(builder.slotLayouts);
        this.slots = Collections.unmodifiableMap(new LinkedHashMap<>(builder.slots));
    }

    private void validateParts(UiName target, Map<String, PropertyInfo<? super T, ?>> properties) {
        Set<String> names = new HashSet<>();
        Set<String> attributes = new HashSet<>();
        for (StylePart part : styleParts) {
            if (!part.target().equals(target.local()) || !names.add(part.name())) {
                throw new IllegalArgumentException("Invalid part " + part.target() + "." + part.name() + " for " + target);
            }
            for (StylePart.Property property : part.properties()) {
                for (String attribute : property.attributes()) {
                    if (!attributes.add(attribute)) throw new IllegalArgumentException("Duplicate part attribute " + attribute);
                    if (!properties.containsKey(attribute)) {
                        throw new IllegalArgumentException("Missing XAML property " + part.target() + "." + attribute);
                    }
                }
            }
        }
    }

    /**
     * Начинает описание типа.
     *
     * @param name     имя типа в документе
     * @param javaType runtime-класс виджета; по нему сканируются аннотации
     * @param factory  фабрика экземпляров
     * @param <T>      тип виджета
     * @return билдер
     */
    public static <T extends Widget> Builder<T> of(UiName name, Class<T> javaType, Supplier<T> factory) {
        return new Builder<>(name, javaType, factory);
    }

    private static String defaultCategory(String typeName) {
        return switch (typeName) {
            case "Panel", "Box", "VBox", "HBox", "StackPanel", "WrapPanel", "ScrollView" -> "Containers";
            case "TextWidget", "Text", "TextBlock", "Label", "TextureWidget", "ImageView", "Separator" -> "Display";
            case "Button", "ToggleButton", "Checkbox", "Slider", "ProgressBar" -> "Controls";
            default -> "Widgets";
        };
    }

    /**
     * @return имя типа в документе
     */
    public UiName name() {
        return name;
    }

    /**
     * @return runtime-класс виджета
     */
    public Class<T> javaType() {
        return javaType;
    }

    /**
     * @return заголовок для палитры редактора
     */
    public String displayName() {
        return displayName;
    }

    /**
     * @return категория для палитры редактора
     */
    public String category() {
        return category;
    }

    /**
     * @return описание типа
     */
    public String description() {
        return description;
    }

    /**
     * Создаёт новый экземпляр виджета.
     *
     * @return виджет в начальном состоянии
     */
    public T create() {
        return factory.get();
    }

    /**
     * @return все свойства типа в порядке: общие, из аннотаций, ручные
     */
    public Collection<PropertyInfo<? super T, ?>> properties() {
        return properties.values();
    }

    /**
     * Ищет свойство по имени.
     *
     * @param propertyName имя свойства
     * @return свойство, если оно есть у типа
     */
    @SuppressWarnings("unchecked")
    public Optional<PropertyInfo<? super T, ?>> property(String propertyName) {
        PropertyInfo<? super T, ?> found = properties.get(propertyName);
        if (found == null && ShaderParameterProperties.isParameter(propertyName)) {
            // Параметры шейдера фона заранее не известны: свойство создаётся по имени.
            return ShaderParameterProperties.property(javaType, propertyName).map(info -> (PropertyInfo<? super T, ?>) info);
        }
        return Optional.ofNullable(found);
    }

    /**
     * Возвращает позицию свойства в порядке применения.
     *
     * <p>Загрузчик применяет свойства в порядке схемы, а не в порядке записи в документе: так {@code min} и
     * {@code max} слайдера всегда выставляются до {@code value}, как бы автор ни расположил атрибуты.</p>
     *
     * @param propertyName имя свойства
     * @return индекс или {@code -1}, если свойства нет
     */
    public int order(String propertyName) {
        Integer index = order.get(propertyName);
        // Apply dynamic named inputs after the raw uniform block regardless of XML attribute order.
        if (index == null && ShaderParameterProperties.isParameter(propertyName)) return Integer.MAX_VALUE;
        return index == null ? -1 : index;
    }

    /**
     * @return {@code true}, если тип принимает вложенные виджеты напрямую (без property-элемента)
     */
    public boolean acceptsChildren() {
        return content != null;
    }

    /**
     * Показывает, умеет ли схема перечислить логических детей виджета. Без этого нельзя сохранить дерево:
     * {@code children()} у вкладок, окон и всплывающих слоёв отдаёт их внутренние части, а не содержимое.
     *
     * @return {@code true} для контейнеров и типов с явным источником детей
     */
    public boolean canExportChildren() {
        if (childrenNotExportable) return false;
        return content == null || childSource != null || ChildContainer.class.isAssignableFrom(javaType);
    }

    /**
     * Перечисляет детей, которые документ должен записать внутри элемента.
     *
     * @param widget виджет этого типа
     * @return дети в порядке документа; пусто, если тип не принимает детей
     */
    public List<Widget> exportChildren(T widget) {
        if (childSource != null) return childSource.apply(widget);
        if (content == null) return List.of();
        return widget.children();
    }

    /**
     * @return все слоты типа
     */
    public Collection<SlotInfo<T>> slots() {
        return slots.values();
    }

    /**
     * Ищет слот по имени.
     *
     * @param slotName имя после точки в {@code <Type.Slot>}
     * @return слот, если он есть
     */
    public Optional<SlotInfo<T>> slot(String slotName) {
        return Optional.ofNullable(slots.get(slotName));
    }

    /**
     * Добавляет ребёнка, записанного прямо внутри элемента.
     *
     * @param parent родитель
     * @param child  ребёнок
     * @throws IllegalArgumentException если тип не принимает детей или отказал в этом конкретном
     */
    public void addChild(T parent, Widget child) {
        if (content == null) {
            throw new IllegalArgumentException("Widget " + name.local() + " cannot contain child "
                    + child.getClass().getSimpleName() + ".");
        }
        content.add(parent, child);
    }

    /**
     * Завершает загрузку виджета этого типа.
     *
     * @param widget  загруженный виджет
     * @param context контекст загрузки
     */
    public void finishLoad(T widget, LoadContext context) {
        if (afterLoad != null) afterLoad.accept(widget, context);
    }

    /**
     * Накопитель описания типа. Свойства, добавленные вручную, перекрывают одноимённые общие и найденные в
     * аннотациях; результат не зависит от порядка вызовов.
     *
     * @param <T> тип виджета
     */
    public static final class Builder<T extends Widget> {
        private final UiName name;
        private final Class<T> javaType;
        private final Supplier<T> factory;
        private final Map<String, PropertyInfo<? super T, ?>> manual = new LinkedHashMap<>();
        private final List<String> bindable = new ArrayList<>();
        private final Map<String, Function<? super T, ?>> getters = new LinkedHashMap<>();
        private final Map<String, ChangeNotifier<? super T>> notifiers = new LinkedHashMap<>();
        private final Map<String, SlotInfo<T>> slots = new LinkedHashMap<>();
        private List<StylePart> styleParts = List.of();

        /** Связывает части стиля с редактируемыми атрибутами этого типа. */
        public Builder<T> styleParts(Collection<StylePart> parts) {
            styleParts = List.copyOf(parts);
            return this;
        }
        private String displayName;
        private String category;
        private String description;
        private boolean common;
        private boolean scan = true;
        private ChildSink<T> content;
        private ContentLayout contentLayout;
        private BiFunction<? super T, String, ContentLayout> liveLayout;
        private final Map<String, ContentLayout> slotLayouts = new HashMap<>();
        private BiConsumer<? super T, LoadContext> afterLoad;
        private Function<? super T, List<Widget>> childSource;
        private boolean childrenNotExportable;

        private Builder(UiName name, Class<T> javaType, Supplier<T> factory) {
            if (name == null || javaType == null || factory == null) {
                throw new IllegalArgumentException("type name, class and factory are required");
            }
            this.name = name;
            this.javaType = javaType;
            this.contentLayout = CommonProperties.contentLayout(javaType);
            this.factory = factory;
            this.common = WidgetBase.class.isAssignableFrom(javaType);
        }

        /**
         * Задаёт сведения для палитры редактора.
         *
         * @param displayName заголовок
         * @param category    категория
         * @param description описание
         * @return этот билдер
         */
        public Builder<T> describe(String displayName, String category, String description) {
            this.displayName = displayName;
            this.category = category;
            this.description = description;
            return this;
        }

        /**
         * Отключает общий набор свойств {@code WidgetBase} (по умолчанию он включён для всех его наследников).
         *
         * @return этот билдер
         */
        public Builder<T> withoutCommonProperties() {
            this.common = false;
            return this;
        }

        /**
         * Отключает автоматический поиск {@code @XamlProperty} на классе виджета.
         *
         * @return этот билдер
         */
        public Builder<T> withoutAnnotations() {
            this.scan = false;
            return this;
        }

        /**
         * Добавляет свойство с простым setter-ом.
         *
         * @param propertyName имя свойства
         * @param converter    конвертер текста
         * @param setter       применение значения
         * @param <V>          тип значения
         * @return этот билдер
         */
        public <V> Builder<T> property(String propertyName, ValueConverter<V> converter,
                                       BiConsumer<? super T, ? super V> setter) {
            return property(propertyName, converter, setter, Meta.of());
        }

        /**
         * Добавляет свойство с простым setter-ом и метаданными.
         *
         * @param propertyName имя свойства
         * @param converter    конвертер текста
         * @param setter       применение значения
         * @param meta         метаданные для инспектора
         * @param <V>          тип значения
         * @return этот билдер
         */
        public <V> Builder<T> property(String propertyName, ValueConverter<V> converter,
                                       BiConsumer<? super T, ? super V> setter, Meta meta) {
            return propertyWithContext(propertyName, converter, (target, value, context) -> setter.accept(target, value), meta);
        }

        /**
         * Добавляет свойство, setter которого использует контекст загрузки (команды, текстуры).
         *
         * @param propertyName имя свойства
         * @param converter    конвертер текста
         * @param setter       применение значения
         * @param meta         метаданные для инспектора
         * @param <V>          тип значения
         * @return этот билдер
         */
        public <V> Builder<T> propertyWithContext(String propertyName, ValueConverter<V> converter,
                                                  PropertySetter<? super T, ? super V> setter, Meta meta) {
            PropertyInfo<T, V> info = new PropertyInfo<>(propertyName, converter, setter, null, null, meta);
            manual.put(info.name(), info);
            return this;
        }

        /**
         * Добавляет свойство, которое можно и записать, и прочитать обратно.
         *
         * @param propertyName имя свойства
         * @param converter    двусторонний конвертер
         * @param setter       применение значения
         * @param getter       чтение значения с виджета
         * @param meta         метаданные для инспектора
         * @param <V>          тип значения
         * @return этот билдер
         */
        public <V> Builder<T> property(String propertyName, ValueConverter<V> converter,
                                       BiConsumer<? super T, ? super V> setter,
                                       Function<? super T, ?> getter, Meta meta) {
            PropertyInfo<T, V> info = new PropertyInfo<>(propertyName, converter,
                    (target, value, context) -> setter.accept(target, value), getter, null, meta);
            manual.put(info.name(), info);
            return this;
        }

        /**
         * Сообщает, как узнать, что пользователь изменил значение свойства в виджете. Такое свойство можно
         * привязать в обе стороны.
         *
         * @param propertyName имя существующего свойства
         * @param notifier     подписка на правки
         * @return этот билдер
         */
        public Builder<T> notifies(String propertyName, ChangeNotifier<? super T> notifier) {
            notifiers.put(propertyName, notifier);
            return this;
        }

        /**
         * Задаёт, как прочитать с виджета уже объявленное свойство (аннотацией или таблицей общих свойств).
         * Нужно там, где одноимённого геттера нет и значение берётся из другого места.
         *
         * @param propertyName имя существующего свойства
         * @param getter       чтение значения
         * @return этот билдер
         */
        public Builder<T> reads(String propertyName, Function<? super T, ?> getter) {
            getters.put(propertyName, getter);
            return this;
        }

        /**
         * Задаёт, как перечислить логических детей виджета, когда {@code children()} возвращает внутренние части
         * (вкладки, окна, всплывающие слои).
         *
         * @param source источник детей
         * @return этот билдер
         */
        public Builder<T> exportsChildren(Function<? super T, List<Widget>> source) {
            this.childSource = source;
            return this;
        }

        /**
         * Объявляет, что детей этого типа нельзя восстановить с живого виджета (например, документы и панели
         * инструментов docking различаются только служебным состоянием). Snapshot сообщит об этом диагностикой,
         * а не запишет неверное дерево молча.
         *
         * @return этот билдер
         */
        public Builder<T> withoutChildExport() {
            this.childrenNotExportable = true;
            return this;
        }

        /**
         * Разрешает привязку {@code {Binding}} для свойства (оно должно быть добавлено любым способом).
         *
         * @param propertyNames имена свойств
         * @return этот билдер
         */
        public Builder<T> bindable(String... propertyNames) {
            bindable.addAll(List.of(propertyNames));
            return this;
        }

        /**
         * Задаёт правило для детей, записанных прямо внутри элемента.
         *
         * @param sink правило
         * @return этот билдер
         */
        public Builder<T> content(ChildSink<T> sink) {
            this.content = sink;
            return this;
        }

        /**
         * Describes the container that lays out direct children and equivalent slots in the editor.
         * The child sink still determines where the widget is attached at runtime.
         */
        public Builder<T> contentLayout(ContentLayout layout) {
            this.contentLayout = Objects.requireNonNull(layout);
            return this;
        }

        /**
         * Reads the active layout from a preview instance. The resolver receives the slot name
         * or null for direct content. Return null to use the declared layout. The editor may
         * call this each frame for the selection, so the resolver must not change the widget.
         */
        public Builder<T> liveLayout(BiFunction<? super T, String, ContentLayout> resolver) {
            this.liveLayout = Objects.requireNonNull(resolver);
            return this;
        }

        /** Registers a named slot whose children are arranged separately from the direct content. */
        public Builder<T> slot(SlotInfo<T> slot, ContentLayout layout) {
            Objects.requireNonNull(layout);
            if (slot.template() != null) throw new IllegalArgumentException("Template slots do not host widgets");
            slot(slot);
            slotLayouts.put(slot.name(), layout);
            return this;
        }

        /**
         * Задаёт действие, которое загрузчик выполняет над виджетом, когда все его свойства и дети применены.
         * Нужно типам, которые собирают своё содержимое из уже заданных свойств (компоненты).
         *
         * @param action действие; получает виджет и контекст загрузки
         * @return этот билдер
         */
        public Builder<T> afterLoad(BiConsumer<? super T, LoadContext> action) {
            this.afterLoad = action;
            return this;
        }

        /**
         * Добавляет именованный слот {@code <Type.Slot>}.
         *
         * @param slot слот
         * @return этот билдер
         */
        public Builder<T> slot(SlotInfo<T> slot) {
            if (slots.putIfAbsent(slot.name(), slot) != null) {
                throw new IllegalArgumentException("Duplicate slot '" + slot.name() + "' on " + name.local());
            }
            return this;
        }

        /**
         * Завершает описание.
         *
         * @return иммутабельная схема типа
         * @throws IllegalArgumentException если {@link #bindable} ссылается на неизвестное свойство
         */
        @SuppressWarnings("unchecked")
        public TypeInfo<T> build() {
            Map<String, PropertyInfo<? super T, ?>> all = new LinkedHashMap<>();
            if (common) {
                for (PropertyInfo<WidgetBase, ?> property : CommonProperties.all()) {
                    putOverriding(all, (PropertyInfo<? super T, ?>) property);
                }
            }
            if (scan) {
                if (FontTarget.class.isAssignableFrom(javaType)) {
                    // В документе и при проверке схемы достаточно идентификатора. Файл нужен только при загрузке.
                    all.put("font", new PropertyInfo<T, String>("font", Converters.STRING,
                            (widget, id, context) -> ((FontTarget) widget).fontFace(context.font(id)),
                            widget -> {
                                var face = ((FontTarget) widget).fontFace();
                                return face == null ? null : face.id();
                            }, null, Meta.category("Typography").kind(ValueKind.RESOURCE_ID)
                            .description("Font file in fonts/ or a registered font ID.")));
                }
                for (PropertyInfo<Widget, ?> property : AnnotationScanner.scan(javaType)) {
                    putOverriding(all, property);
                }
            }
            for (PropertyInfo<? super T, ?> property : manual.values()) putOverriding(all, property);
            for (String bindableName : bindable) {
                PropertyInfo<? super T, ?> property = all.get(bindableName);
                if (property == null) {
                    throw new IllegalArgumentException("Unknown property '" + bindableName + "' on " + name.local());
                }
                all.put(bindableName, property.withBindingType(property.valueType()));
            }
            for (Map.Entry<String, Function<? super T, ?>> entry : getters.entrySet()) {
                PropertyInfo<? super T, ?> property = all.get(entry.getKey());
                if (property == null) {
                    throw new IllegalArgumentException("Unknown property '" + entry.getKey() + "' on " + name.local());
                }
                all.put(entry.getKey(), withGetter(property, entry.getValue()));
            }
            for (Map.Entry<String, ChangeNotifier<? super T>> entry : notifiers.entrySet()) {
                PropertyInfo<? super T, ?> property = all.get(entry.getKey());
                if (property == null) {
                    throw new IllegalArgumentException("Unknown property '" + entry.getKey() + "' on " + name.local());
                }
                all.put(entry.getKey(), withNotifier(property, entry.getValue()));
            }
            return new TypeInfo<>(this, all);
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private PropertyInfo<? super T, ?> withNotifier(PropertyInfo<? super T, ?> property,
                                                        ChangeNotifier<? super T> notifier) {
            return ((PropertyInfo) property).withNotifier(notifier);
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private PropertyInfo<? super T, ?> withGetter(PropertyInfo<? super T, ?> property, Function<? super T, ?> getter) {
            return ((PropertyInfo) property).withGetter(getter);
        }

        /**
         * Кладёт свойство; если такое имя уже есть, новое перекрывает старое, наследуя незаданные метаданные.
         */
        private void putOverriding(Map<String, PropertyInfo<? super T, ?>> into, PropertyInfo<? super T, ?> property) {
            PropertyInfo<? super T, ?> previous = into.get(property.name());
            into.put(property.name(), previous == null ? property : property.overriding(previous));
        }
    }
}

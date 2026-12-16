package dev.sixik.unigui.xaml.component;

import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.schema.PropertyInfo;
import dev.sixik.unigui.xaml.schema.Schema;
import dev.sixik.unigui.xaml.schema.TypeInfo;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Что граф умеет делать с виджетом по ссылке на него: какие свойства читать и писать и какого они типа. Отсюда палитра
 * узнаёт, что предложить, когда провод тянут из виджета ({@code Get Text}, {@code Set Visibility}), а компилятор —
 * типы пинов этих нод.
 *
 * <p>Типы ссылок: {@code widget:Label} — встроенный виджет, {@code component:ItemCard} — виджет, собранный автором,
 * {@code widget} и {@code component} — без уточнения.</p>
 */
public final class WidgetMembers {
    /**
     * Префикс ссылки на встроенный виджет.
     */
    public static final String WIDGET = "widget:";
    /**
     * Префикс ссылки на виджет, собранный автором.
     */
    public static final String COMPONENT = "component:";

    private WidgetMembers() {
    }

    /**
     * @param type тип пина
     * @return {@code true}, если это ссылка на виджет любого вида
     */
    public static boolean isReference(String type) {
        return type.equals("widget") || type.equals("component") || type.startsWith(WIDGET) || type.startsWith(COMPONENT);
    }

    /**
     * @param type тип ссылки
     * @return тег виджета; пустая строка, если ссылка без уточнения
     */
    public static String tag(String type) {
        return type.contains(":") && isReference(type) ? type.substring(type.indexOf(':') + 1) : "";
    }

    /**
     * Тип ссылки на виджет, который стоит в документе.
     *
     * @param tag тег виджета
     * @return {@code component:Тег} для виджета автора, {@code widget:Тег} для встроенного; псевдоним заменяется именем
     */
    public static String referenceType(String tag) {
        if (Components.find(tag).isPresent()) return COMPONENT + tag;
        return lookup(tag).map(type -> WIDGET + tagOf(type.name())).orElse("widget");
    }

    /**
     * Тег виджета для ссылок и контракта: локальное имя для встроенных, {@code префикс:имя} для виджетов из другого
     * пространства имён ({@code mc:ItemPreview}). Префикс берётся из регистрации типа, а не из документа: автор может
     * объявить своё.
     *
     * @param name имя узла документа
     * @return тег
     */
    public static String tagOf(dev.sixik.unigui.xaml.UiName name) {
        String namespace = name.namespace();
        if (namespace == null || namespace.isEmpty() || namespace.equals(Schema.UI_NAMESPACE)) return name.local();
        String prefix = schema().type(name).map(type -> type.name().prefix()).filter(each -> !each.isEmpty())
                .orElse(name.prefix());
        return prefix.isEmpty() ? name.local() : prefix + ":" + name.local();
    }

    /**
     * Тип по тегу из {@link #tagOf}: {@code mc:ItemPreview} ищется по префиксу, под которым тип зарегистрирован.
     */
    private static Optional<TypeInfo<?>> lookup(String tag) {
        int colon = tag.indexOf(':');
        if (colon < 0) return schema().type(tag);
        String prefix = tag.substring(0, colon);
        String local = tag.substring(colon + 1);
        return schema().types().stream()
                .filter(type -> type.name().local().equals(local) && type.name().prefix().equals(prefix))
                .<TypeInfo<?>>map(type -> type).findFirst();
    }

    /**
     * Свойства, доступные по ссылке. Параметров и событий виджета автора здесь нет: для них есть {@code Component.*}.
     *
     * @param type тип ссылки
     * @return свойства в порядке имён; у ссылки без уточнения — общие для всех виджетов
     */
    public static List<Member> of(String type) {
        TypeInfo<?> found = info(type).orElse(null);
        if (found == null) return List.of();
        Contract contract = Components.find(tag(type)).map(ComponentDefinition::contract).orElse(Contract.empty());
        List<Member> members = new ArrayList<>();
        for (PropertyInfo<?, ?> property : found.properties()) {
            String name = property.name();
            if (property.action() || name.equals("id") || name.equals("class") || contract.param(name).isPresent()
                    || contract.event(name).isPresent()) continue;
            members.add(member(property));
        }
        members.sort(Comparator.comparing(Member::name));
        return List.copyOf(members);
    }

    /**
     * @param type     тип ссылки
     * @param property имя свойства
     * @return свойство; пусто, если у виджета его нет
     */
    public static Optional<Member> find(String type, String property) {
        return info(type).flatMap(found -> found.property(property)).map(WidgetMembers::member);
    }

    /**
     * Вид ассета, который принимает свойство: картинка, шейдер, предмет, блок или сущность игры.
     *
     * @param type     тип ссылки
     * @param property имя свойства
     * @return вид; пусто, если значение свойства не ассет
     */
    public static Optional<dev.sixik.unigui.xaml.edit.GameAssets.Kind> asset(String type, String property) {
        return info(type).flatMap(found -> found.property(property))
                .flatMap(info -> dev.sixik.unigui.xaml.edit.ValueEditing.assetOfProperty(info.name(), info.kind()));
    }

    /**
     * @param type тип ссылки
     * @return {@code true}, если такому виджету можно добавлять детей
     */
    public static boolean container(String type) {
        return type.startsWith(WIDGET) && info(type).map(TypeInfo::acceptsChildren).orElse(false);
    }

    /**
     * @return встроенные виджеты и виджеты модов, на которые можно сослаться, по алфавиту; без виджетов автора
     */
    public static List<String> tags() {
        return schema().types().stream().map(type -> tagOf(type.name()))
                .filter(tag -> Components.find(tag).isEmpty()).sorted().toList();
    }

    private static Member member(PropertyInfo<?, ?> property) {
        return new Member(property.name(), pinType(property.valueType()), property.readable(), property.category(),
                property.valueType().isEnum() && property.converter().canFormat() ? names(property) : List.of());
    }

    private static List<String> names(PropertyInfo<?, ?> property) {
        List<String> names = new ArrayList<>();
        for (Object constant : property.valueType().getEnumConstants())
            names.add(property.converter().format(constant));
        return names;
    }

    private static String pinType(Class<?> value) {
        if (value == Object.class) return "any";
        if (ParamType.needsText(value)) return "string";
        for (String name : ParamType.textualNames()) {
            if (value.isAssignableFrom(ParamType.parse(name).javaType())) return name;
        }
        return "any";
    }

    private static Optional<TypeInfo<?>> info(String type) {
        if (type.startsWith(WIDGET)) {
            Optional<TypeInfo<?>> exact = lookup(tag(type));
            if (exact.isPresent()) return exact;
        }
        return isReference(type) ? Optional.of(Common.TYPE) : Optional.empty();
    }

    private static Schema schema() {
        return Xaml.defaultSchema();
    }

    /**
     * Свойство виджета глазами графа.
     *
     * @param name     имя свойства в разметке
     * @param type     тип пина; свойства без своего типа в графе (перечисления, размеры) задаются текстом
     * @param readable свойство можно прочитать
     * @param category категория свойства: группа в палитре
     * @param options  допустимые значения, если их набор известен
     */
    public record Member(String name, String type, boolean readable, String category, List<String> options) {
        public Member {
            options = List.copyOf(options);
        }
    }

    /**
     * Свойства, которые есть у любого виджета.
     */
    private static final class Common {
        private static final TypeInfo<?> TYPE = TypeInfo.of(Schema.name("Widget"), CommonWidget.class, CommonWidget::new)
                .withoutChildExport().build();
    }

    private static final class CommonWidget extends WidgetBase {
    }
}

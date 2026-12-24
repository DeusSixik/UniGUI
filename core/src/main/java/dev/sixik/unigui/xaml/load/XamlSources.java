package dev.sixik.unigui.xaml.load;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.xaml.UiValue;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.UiContent;
import dev.sixik.unigui.xaml.XamlNamespaces;

import java.util.*;

/**
 * Запоминает, каким выражением свойство было задано в документе, чтобы живой виджет можно было сохранить обратно без
 * потери смысла.
 *
 * <p>Привязка {@code {Binding user.name}} в виджете превращается в текущее значение и подписку: выражения в нём
 * не остаётся. Команда {@code onClick="shop.buy"} превращается в обработчик. Без этой памяти сохранение записало бы
 * значение привязки на момент сохранения, а команду потеряло бы совсем. Здесь хранится только то, что иначе не
 * восстановить: выражения привязок и команд и значения свойств, которые нельзя прочитать с виджета.</p>
 *
 * <p>Таблица слабая: запись живёт, пока жив виджет.</p>
 */
public final class XamlSources {
    private static final Map<Widget, Map<String, UiValue>> SOURCES = Collections.synchronizedMap(new WeakHashMap<>());

    // Snapshotter сохраняет корень Screen как виджет. При слиянии побеждает словарь самого виджета.
    static void recordResources(Widget widget, UiNode owner) {
        var entries = new LinkedHashMap<String, UiContent>();
        for (var property : owner.properties()) {
            if (!property.name().local().equals("Resources") || !(property.value() instanceof UiValue.Elements items)) continue;
            for (var item : items.content()) {
                if (item instanceof UiNode entry && XamlNamespaces.isLanguage(entry.type().namespace())) {
                    entries.put(resourceKey(entry), entry.copy());
                }
            }
        }
        if (entries.isEmpty()) return;
        if (find(widget, "Resources").orElse(null) instanceof UiValue.Elements local) {
            for (var item : local.content()) if (item instanceof UiNode entry) entries.put(resourceKey(entry), entry);
        }
        record(widget, "Resources", new UiValue.Elements(List.copyOf(entries.values())));
    }

    private static String resourceKey(UiNode entry) {
        for (var property : entry.properties()) {
            if (property.name().local().equals("Key") && XamlNamespaces.isLanguage(property.name().namespace())
                    && property.value() instanceof UiValue.Literal key) return key.text().trim();
        }
        throw new IllegalArgumentException("Missing x:Key");
    }

    private XamlSources() {
    }

    /**
     * Запоминает исходное значение свойства.
     *
     * @param widget   виджет
     * @param property имя свойства
     * @param value    исходная запись из документа
     */
    public static void record(Widget widget, String property, UiValue value) {
        SOURCES.computeIfAbsent(widget, key -> new LinkedHashMap<>()).put(property, value);
    }

    /**
     * Забывает исходное значение: свойство задали из кода, и прежнее выражение больше не верно.
     *
     * @param widget   виджет
     * @param property имя свойства
     */
    public static void forget(Widget widget, String property) {
        Map<String, UiValue> found = SOURCES.get(widget);
        if (found != null) found.remove(property);
    }

    /**
     * @param widget   виджет
     * @param property имя свойства
     * @return исходная запись или пусто
     */
    public static Optional<UiValue> find(Widget widget, String property) {
        Map<String, UiValue> found = SOURCES.get(widget);
        return found == null ? Optional.empty() : Optional.ofNullable(found.get(property));
    }

    /** Names of recorded expressions, including dynamic properties with no current value. */
    public static Set<String> names(Widget widget) {
        Map<String, UiValue> found = SOURCES.get(widget);
        return found == null ? Set.of() : Set.copyOf(found.keySet());
    }

    /**
     * Нужно ли запоминать значение: выражения привязок и команд, а также любые значения, которые с виджета не
     * прочитать.
     *
     * @param value    значение из документа
     * @param readable {@code true}, если свойство можно прочитать с виджета
     * @return {@code true}, если значение стоит запомнить
     */
    static boolean worthKeeping(UiValue value, boolean readable) {
        if (value instanceof UiValue.Extension extension) {
            String name = extension.name().local();
            return name.equals("Binding") || name.equals("Command") || name.equals("StaticResource");
        }
        return value instanceof UiValue.Literal && !readable;
    }
}

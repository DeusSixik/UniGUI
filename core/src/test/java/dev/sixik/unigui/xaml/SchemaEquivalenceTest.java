package dev.sixik.unigui.xaml;

import dev.sixik.unigui.xaml.schema.Schema;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Доказывает, что новая схема не потеряла ничего из прежнего реестра ({@code golden/registry-schema.txt}), а
 * все отличия — осознанные улучшения.
 *
 * <p>Допустимые отличия: тип редактора теперь берётся из конвертера (прежняя эвристика по имени ошибалась,
 * например считала {@code interactionTransitions} командой из-за подстроки «action»), атрибуты, объявленные
 * аннотациями на самом виджете, теперь видны, а метаданные могут только пополняться.</p>
 */
final class SchemaEquivalenceTest {
    /**
     * Атрибуты, которых не было в прежнем реестре из-за неполной ручной регистрации; список проверен вручную.
     */
    private static final Set<String> NEWLY_EXPOSED = Set.of(
            "Button.focusRingVisible", "Button.hoverShader",
            "Checkbox.focusRingVisible", "Checkbox.hoverShader",
            "ToggleButton.focusRingVisible", "ToggleButton.hoverShader",
            "ProgressBar.orientation", "Slider.orientation",
            "CodeEditor.overlayScrollBars", "TextArea.overlayScrollBars", "XmlCodeEditor.overlayScrollBars",
            "ScrollView.overlayInset", "ScrollView.overlayScrollBars", "ScrollView.scrollbarSize",
            "ScrollView.tickCulling",
            // Список с шаблоном строки (этап шаблонов): данные приходят привязкой, строка описывается ItemTemplate.
            "VirtualListView.items", "VirtualListView..ItemTemplate",
            // Редактор кода, этап 2: автоотступ по Enter и автозакрытие пар.
            "CodeEditor.autoIndent", "CodeEditor.autoClosePairs",
            "XmlCodeEditor.autoIndent", "XmlCodeEditor.autoClosePairs",
            // Этап 3: язык из реестра и автопроверка с задержкой.
            "CodeEditor.language", "CodeEditor.autoValidate", "CodeEditor.validationDelayMs",
            "XmlCodeEditor.language", "XmlCodeEditor.autoValidate", "XmlCodeEditor.validationDelayMs",
            // Адаптивная сетка: число колонок по доступной ширине (auto-fill).
            "GridBox.minColumnWidth", "GridBox.maxColumns");

    /**
     * Типы, добавленные после прежнего реестра: в нём их нет, сверять не с чем.
     */
    private static final Set<String> NEW_TYPES = Set.of("RenderToTexture", "Scene3D", "Block", "Item", "Entity",
            "Structure");

    /**
     * Значения по умолчанию, изменённые осознанно: размер текста приведён к ванильному шрифту (9 вместо 10),
     * отступы полей и высота строки выпадающего списка — к общей шкале {@code ControlMetrics}.
     */
    private static final Set<String> CHANGED_DEFAULTS = changedDefaults();

    private static Set<String> changedDefaults() {
        Set<String> result = new TreeSet<>(Set.of(
                "TextArea.@fontSize", "CodeEditor.@fontSize", "XmlCodeEditor.@fontSize",
                "ComboBox.@optionRowHeight", "TreeListPicker.@optionRowHeight"));
        for (String field : new String[]{"TextInput", "TextField", "NumberField", "PasswordField", "SearchField",
                "TimeSpanField"}) {
            for (String property : new String[]{"textPaddingX", "textPaddingLeft", "textPaddingRight"}) {
                result.add(field + ".@" + property);
            }
        }
        return result;
    }

    private static final Map<String, Type> LEGACY = parse(Golden.read("registry-schema.txt"));
    private static final Map<String, Type> CURRENT = parse(SchemaDump.dump(Schema.builtIns()));

    /**
     * Имя без суффикса типа редактора: {@code @flexBasis:STRING -> @flexBasis}; слоты остаются как есть.
     */
    private static Set<String> names(Set<String> keys) {
        Set<String> result = new TreeSet<>();
        for (String key : keys) {
            int colon = key.indexOf(':');
            result.add(colon > 0 ? key.substring(0, colon) : key);
        }
        return result;
    }

    private static Map<String, String> byName(Map<String, String> lines) {
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, String> line : lines.entrySet()) {
            String key = line.getKey();
            int colon = key.indexOf(':');
            result.put(colon > 0 ? key.substring(0, colon) : key, line.getValue());
        }
        return result;
    }

    private static String field(String line, String name) {
        int start = line.indexOf(name);
        if (start < 0) return "";
        start += name.length();
        int end = line.indexOf(" category=", start);
        if (name.equals("category=")) end = line.length();
        return end < 0 ? line.substring(start) : line.substring(start, end);
    }

    private static Map<String, Type> parse(String text) {
        Map<String, Type> result = new TreeMap<>();
        Type current = null;
        for (String line : text.replace("\r\n", "\n").split("\n")) {
            if (line.isBlank()) continue;
            if (line.startsWith("alias ")) {
                result.computeIfAbsent("alias", key -> new Type("", new LinkedHashMap<>())).lines.put(line, "");
            } else if (line.startsWith("  ")) {
                int space = line.indexOf(' ', 3);
                String key = space < 0 ? line.trim() : line.substring(0, space).trim();
                current.lines.put(key, space < 0 ? "" : line.substring(space + 1));
            } else {
                int space = line.indexOf(' ');
                current = new Type(line.substring(space + 1), new LinkedHashMap<>());
                result.put(line.substring(0, space), current);
            }
        }
        return result;
    }

    @Test
    void newSchemaMatchesItsOwnGolden() {
        Golden.assertMatches("schema.txt", SchemaDump.dump(Schema.builtIns()));
    }

    // ------------------------------------------------------------------ разбор снимков

    @Test
    void sameTypesCategoriesAndChildRules() {
        Set<String> current = new TreeSet<>(CURRENT.keySet());
        assertTrue(current.containsAll(NEW_TYPES), "new types must be registered: " + NEW_TYPES);
        current.removeAll(NEW_TYPES);
        assertEquals(new TreeSet<>(LEGACY.keySet()), current, "set of types (and the alias block)");
        for (String name : LEGACY.keySet()) {
            assertEquals(LEGACY.get(name).header, CURRENT.get(name).header, name + ": category/children flag");
        }
    }

    @Test
    void noAttributeOrSlotIsLost() {
        List<String> lost = new ArrayList<>();
        for (Map.Entry<String, Type> type : LEGACY.entrySet()) {
            Set<String> now = names(CURRENT.get(type.getKey()).lines.keySet());
            for (String name : names(type.getValue().lines.keySet())) {
                if (!now.contains(name)) lost.add(type.getKey() + "." + name);
            }
        }
        assertTrue(lost.isEmpty(), "attributes/slots present in the legacy registry but missing now: " + lost);
    }

    @Test
    void onlyReviewedAttributesAreNew() {
        Set<String> added = new TreeSet<>();
        for (Map.Entry<String, Type> type : LEGACY.entrySet()) {
            Set<String> before = names(type.getValue().lines.keySet());
            for (String name : names(CURRENT.get(type.getKey()).lines.keySet())) {
                String bare = name.replaceFirst("^@", "");
                // Якоря в слоте (редактор UI): общие свойства всех виджетов, добавленные осознанно и целиком.
                if (bare.equals("horizontalAlignment") || bare.equals("verticalAlignment")) continue;
                // Точка поворота и масштаба: без неё анимация размера растёт из угла.
                if (bare.equals("transformOrigin")) continue;
                // Наведение на кнопку: на него отвечают анимацией.
                if (bare.equals("onHovered") || bare.equals("onUnhovered")) continue;
                // События «значение изменилось»: ими граф узнаёт о правках пользователя.
                if (Set.of("onValueChanged", "onTextChanged", "onCheckedChanged", "onSelectionChanged").contains(bare)) continue;
                if (!before.contains(name)) added.add(type.getKey() + "." + bare);
            }
        }
        assertEquals(new TreeSet<>(NEWLY_EXPOSED), added,
                "attributes that appeared compared to the legacy registry must be reviewed and listed");
    }

    @Test
    void metadataIsNeverPoorerThanBefore() {
        List<String> poorer = new ArrayList<>();
        for (Map.Entry<String, Type> type : LEGACY.entrySet()) {
            Map<String, String> now = byName(CURRENT.get(type.getKey()).lines);
            for (Map.Entry<String, String> line : byName(type.getValue().lines).entrySet()) {
                String after = now.get(line.getKey());
                if (after == null) continue;
                String oldDefault = field(line.getValue(), "default=");
                String newDefault = field(after, "default=");
                String oldCategory = field(line.getValue(), "category=");
                String newCategory = field(after, "category=");
                if (!oldDefault.isEmpty() && !oldDefault.equals(newDefault)
                        && !CHANGED_DEFAULTS.contains(type.getKey() + "." + line.getKey())) {
                    poorer.add(type.getKey() + "." + line.getKey() + " default '" + oldDefault + "' -> '" + newDefault + "'");
                }
                if (!newCategory.equals(oldCategory) && newCategory.equals("Common")) {
                    poorer.add(type.getKey() + "." + line.getKey() + " category " + oldCategory + " -> Common");
                }
            }
        }
        assertTrue(poorer.isEmpty(), "metadata regressed: " + poorer);
    }

    private record Type(String header, Map<String, String> lines) {
    }
}

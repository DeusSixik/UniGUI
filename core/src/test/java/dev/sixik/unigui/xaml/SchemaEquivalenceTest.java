package dev.sixik.unigui.xaml;

import dev.sixik.unigui.widgets.containers.SurfaceWidget;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.xaml.load.DocumentValidator;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.schema.Schema;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Сверяет схему с прежним реестром {@code golden/registry-schema.txt}.
 * Добавления и удаления проверяются по точным спискам изменений.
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
            "NumberField.textColor", "PasswordField.textColor", "SearchField.textColor", "TextArea.textColor",
            "TextField.textColor", "TextInput.textColor", "TimeSpanField.textColor", "CodeEditor.textColor", "XmlCodeEditor.textColor",
            "Label.font", "Text.font", "TextBlock.font", "TextWidget.font",
            "TextArea.font", "TextInput.font", "TextField.font", "SearchField.font", "PasswordField.font",
            "NumberField.font", "TimeSpanField.font", "CodeEditor.font", "XmlCodeEditor.font",
            "Button.font", "Button.fontSize", "Checkbox.font", "Checkbox.fontSize",
            "IconButton.font", "IconButton.fontSize", "RadioButton.font", "RadioButton.fontSize",
            "ToggleButton.font", "ToggleButton.fontSize", "ToggleSwitch.font", "ToggleSwitch.fontSize",
            "ToggleToolButton.font", "ToggleToolButton.fontSize", "ToolButton.font", "ToolButton.fontSize",
            "ComboBox.arrowColor", "ComboBox.headerBackground", "ComboBox.headerTextColor",
            "ComboBox.optionBackground", "ComboBox.optionTextColor", "ComboBox.popupBackground",
            "TreeView.disabledTextColor", "TreeView.expanderColor", "TreeView.expanderShape",
            "TreeView.rowHoverColor", "TreeView.rowIconColor", "TreeView.rowRadius", "TreeView.rowSelectedColor",
            "TreeView.rowTextColor", "TreeView.selectedTextColor",
            "Button.focusRingColor", "Checkbox.focusRingColor", "Checkbox.markShape", "ToggleButton.focusRingColor",
            "Button.focusRingVisible", "Button.hoverShader",
            "Checkbox.focusRingVisible", "Checkbox.hoverShader",
            "ToggleButton.focusRingVisible", "ToggleButton.hoverShader",
            "ProgressBar.orientation", "Slider.orientation",
            "ProgressBar.trackThickness",
            "Slider.trackThickness", "Slider.thumbThickness", "Slider.thumbRadius", "Slider..Template", "Button..Template",
            "LoadingIndicator.accentColor", "LoadingIndicator.trackColor", "LoadingIndicator.secondaryColor",
            "Spinner.accentColor", "Spinner.trackColor", "Spinner.secondaryColor",
            "CodeEditor.overlayScrollBars", "TextArea.overlayScrollBars", "XmlCodeEditor.overlayScrollBars",
            "ScrollView.overlayInset", "ScrollView.overlayScrollBars", "ScrollView.scrollbarSize",
            "ScrollView.tickCulling",
            // Список с шаблоном строки (этап шаблонов): данные приходят привязкой, строка описывается ItemTemplate.
            "VirtualListView.rowBackground", "VirtualListView.rowFocusColor", "VirtualListView.selectionColor",
            "VirtualTableView.alternateRowBackground", "VirtualTableView.cellBackground",
            "VirtualTableView.cellFocusColor", "VirtualTableView.cellTextColor", "VirtualTableView.headerBackground",
            "VirtualTableView.headerHoverColor", "VirtualTableView.headerTextColor", "VirtualTableView.rowBackground",
            "VirtualTableView.rowHoverColor", "VirtualTableView.selectionColor", "VirtualTableView.sortIndicatorColor",
            "VirtualTableView.sortIndicatorShape",
            "VirtualListView.items", "VirtualListView..ItemTemplate",
            // Редактор кода, этап 2: автоотступ по Enter и автозакрытие пар.
            "CodeEditor.gutterColor", "CodeEditor.lineNumberColor", "CodeEditor.selectionColor",
            "CodeEditor.caretColor", "CodeEditor.completionBackground", "CodeEditor.popupSelectionColor",
            "CodeEditor.completionTextColor", "CodeEditor.completionDetailColor", "CodeEditor.completionMatchColor",
            "XmlCodeEditor.gutterColor", "XmlCodeEditor.lineNumberColor", "XmlCodeEditor.selectionColor",
            "XmlCodeEditor.caretColor", "XmlCodeEditor.completionBackground", "XmlCodeEditor.popupSelectionColor",
            "XmlCodeEditor.completionTextColor", "XmlCodeEditor.completionDetailColor", "XmlCodeEditor.completionMatchColor",
            "CodeEditor.autoIndent", "CodeEditor.autoClosePairs",
            "XmlCodeEditor.autoIndent", "XmlCodeEditor.autoClosePairs",
            // Этап 3: язык из реестра и автопроверка с задержкой.
            "CodeEditor.language", "CodeEditor.autoValidate", "CodeEditor.validationDelayMs",
            "XmlCodeEditor.language", "XmlCodeEditor.autoValidate", "XmlCodeEditor.validationDelayMs",
            // Адаптивная сетка: число колонок по доступной ширине (auto-fill).
            "GridBox.minColumnWidth", "GridBox.maxColumns",
            "ToolBar..Children", "SettingRow..Control",
            "Label.backgroundKind", "Label.backgroundShader", "Label.themeEnabled", "Label.fontSize",
            "Text.backgroundKind", "Text.backgroundShader", "Text.themeEnabled", "Text.fontSize",
            "TextBlock.backgroundKind", "TextBlock.backgroundShader", "TextBlock.themeEnabled", "TextBlock.fontSize",
            "TextWidget.backgroundKind", "TextWidget.backgroundShader", "TextWidget.themeEnabled", "TextWidget.fontSize",
            "NumberField.fontSize", "PasswordField.fontSize", "SearchField.fontSize",
            "TextField.fontSize", "TextInput.fontSize", "TimeSpanField.fontSize");

    private static final Set<String> REMOVED = removedAttributes();

    private static Set<String> removedAttributes() {
        Set<String> removed = new TreeSet<>(Set.of("SettingRow.@leftGap", "SettingRow.@rightGap"));
        for (String type : List.of("Slider", "ProgressBar", "LoadingIndicator", "Spinner")) {
            for (String property : List.of("background", "backgroundKind", "backgroundShader", "backgroundVisible",
                    "backgroundTexture", "backgroundTextureFit", "backgroundTextureHeight", "backgroundTextureWidth",
                    "backgroundTextureMipmaps", "backgroundTexturePremultipliedAlpha", "backgroundTextureSampling",
                    "backgroundTextureSource", "backgroundTextureTint", "backgroundTextureWrap", "sliceBorders",
                    "border", "borderColor", "borderVisible", "borderWidth", "boxVisualEnabled")) {
                removed.add(type + ".@" + property);
            }
        }
        for (String type : List.of(
                "Accordion", "Box", "Button", "Carousel", "Checkbox", "CodeEditor",
                "ColorPicker", "ComboBox", "ContextMenu", "DatePicker", "DockingRoot", "DropDownBox",
                "ExpandablePanel", "HBox", "IconButton", "Label", "MenuBar", "NotificationView",
                "NumberField", "PasswordField", "Popup", "RadioButton", "SearchField", "TabControl",
                "Text", "TextArea", "TextBlock", "TextField", "TextInput", "TextWidget",
                "TimeSpanField", "Toast", "ToggleButton", "ToggleSwitch", "ToggleToolButton", "ToolBar",
                "ToolButton", "Tooltip", "TreeList", "TreeListPicker", "TreeView", "VBox",
                "WindowWidget", "XmlCodeEditor")) {
            removed.add(type + ".@boxVisualEnabled");
        }
        removed.add("Slider.@radius");
        removed.add("ProgressBar.@radius");
        return removed;
    }

    @Test
    void legacyPropertiesHaveTheSameMigrationInAttributesAndNamedStyles() {
        var validator = new DocumentValidator(Xaml.defaultSchema());
        var cases = new TreeSet<>(REMOVED);
        for (String type : List.of("Checkbox", "RadioButton", "ToggleSwitch")) {
            for (String name : List.of("chevronVisible", "chevronUp", "textAlignment")) {
                cases.add(type + ".@" + name);
            }
        }
        for (String entry : cases) {
            String type = entry.substring(0, entry.indexOf(".@"));
            String name = entry.substring(entry.indexOf('@') + 1);
            boolean imported = name.equals("boxVisualEnabled")
                    && !Set.of("Slider", "ProgressBar", "LoadingIndicator", "Spinner").contains(type);
            String hint = switch (type) {
                case "SettingRow" -> "Use gap";
                case "Checkbox", "RadioButton", "ToggleSwitch" -> "Button";
                default -> "Box";
            };
            for (String xml : List.of("<VBox><" + type + " " + name + "='false'/></VBox>",
                    styled(type, name, "false", ""))) {
                var result = validator.validate(xml);
                if (imported) {
                    assertTrue(result.valid(), () -> xml + result.diagnostics());
                    var surface = assertInstanceOf(SurfaceWidget.class, Xaml.load(xml, VBox.class).children().get(0), xml);
                    assertFalse(surface.backgroundVisible(), xml);
                    assertFalse(surface.borderVisible(), xml);
                } else {
                    assertFalse(result.valid(), xml);
                    String errors = result.diagnostics().toString();
                    assertTrue(errors.contains(name) && errors.contains(hint), () -> xml + errors);
                    var failure = assertThrows(XamlLoadException.class, () -> Xaml.load(xml), xml);
                    assertTrue(failure.getMessage().contains(hint), failure::getMessage);
                }
            }
        }
    }

    @Test
    void legacyStyleFlagRespectsOverridesAndTheEffectiveTarget() {
        var validator = new DocumentValidator(Xaml.defaultSchema());
        String xml = styled("Button", "boxVisualEnabled", "false",
                "boxVisualEnabled='true' backgroundVisible='true' borderVisible='false'");
        assertTrue(validator.validate(xml).valid());
        var button = assertInstanceOf(SurfaceWidget.class, Xaml.load(xml, VBox.class).children().get(0));
        assertTrue(button.backgroundVisible());
        assertFalse(button.borderVisible());
        String untyped = styled("Button", "boxVisualEnabled", "false", "").replace("TargetType='Button'", "");
        assertTrue(validator.validate(untyped).valid());
        String inherited = untyped.replace("</VBox.Resources>",
                "<Style x:Key='Derived' TargetType='Slider' BasedOn='Legacy'/></VBox.Resources>")
                .replace("<Button Style=\"Legacy\"", "<Slider Style=\"Derived\"");
        for (String invalid : List.of(untyped.replace("<Button ", "<Slider "), inherited,
                xml.replace("<Button ", "<TextField "),
                styled("Button", "boxVisualEnabled", "sometimes", ""))) {
            assertFalse(validator.validate(invalid).valid(), invalid);
            assertThrows(XamlLoadException.class, () -> Xaml.load(invalid));
        }
    }

    private static String styled(String type, String name, String value, String attributes) {
        return """
                <VBox xmlns:x="https://unigui.dev/xaml">
                    <VBox.Resources>
                        <Style x:Key="Legacy" TargetType='%s'>
                            <Setter Property="%s" Value="%s"/>
                        </Style>
                    </VBox.Resources>
                    <%s Style="Legacy" %s/>
                </VBox>
                """.formatted(type, name, value, type, attributes);
    }

    /**
     * Типы, добавленные после прежнего реестра: в нём их нет, сверять не с чем.
     */
    private static final Set<String> NEW_TYPES = Set.of("NodeGraph", "RenderToTexture", "Scene3D", "Block", "Item", "Entity",
            "Structure", "SplitPanel", "RichTextView", "ScrollBar", "Outline");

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
            String expected = LEGACY.get(name).header;
            if (name.equals("ToolBar")) expected = expected.replace("children=false", "children=true");
            assertEquals(expected, CURRENT.get(name).header, name + ": category/children flag");
        }
    }

    @Test
    void onlyReviewedAttributesAreRemoved() {
        List<String> lost = new ArrayList<>();
        for (Map.Entry<String, Type> type : LEGACY.entrySet()) {
            Set<String> now = names(CURRENT.get(type.getKey()).lines.keySet());
            for (String name : names(type.getValue().lines.keySet())) {
                if (!now.contains(name)) lost.add(type.getKey() + "." + name);
            }
        }
        assertEquals(REMOVED, Set.copyOf(lost), "Review missing attributes and slots against the legacy registry");
    }

    @Test
    void onlyReviewedAttributesAreNew() {
        Set<String> added = new TreeSet<>();
        Schema builtIns = Schema.builtIns();
        for (Map.Entry<String, Type> type : LEGACY.entrySet()) {
            Set<String> before = names(type.getValue().lines.keySet());
            for (String name : names(CURRENT.get(type.getKey()).lines.keySet())) {
                String bare = name.replaceFirst("^@", "");
                if (Set.of("backgroundGradient", "shadow", "glow").contains(bare)
                        && builtIns.type(type.getKey()).map(info -> SurfaceWidget.class.isAssignableFrom(info.javaType())).orElse(false)) continue;
                if (Set.of("backgroundShaderUniforms", "backgroundShaderOptions", "overlayTextures").contains(bare)
                        && REMOVED.contains(type.getKey() + ".@boxVisualEnabled")
                        && !Set.of("Slider", "ProgressBar", "LoadingIndicator", "Spinner").contains(type.getKey())) continue;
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

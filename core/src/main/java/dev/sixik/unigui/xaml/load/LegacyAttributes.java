package dev.sixik.unigui.xaml.load;

import dev.sixik.unigui.widgets.containers.SurfaceWidget;
import dev.sixik.unigui.xaml.UiProperty;
import dev.sixik.unigui.xaml.UiValue;
import dev.sixik.unigui.xaml.schema.TypeInfo;

/** Import-only rules shared by the validator and loader for properties removed from the schema. */
final class LegacyAttributes {
    private LegacyAttributes() {}

    static boolean accepts(TypeInfo<?> type, UiProperty property) {
        return surfaceFlag(type, property) && literalFlag(property) != null;
    }

    static boolean surfaceFlag(TypeInfo<?> type, UiProperty property) {
        return property.owner() == null && property.name().namespace().isEmpty()
                && property.name().local().equals("boxVisualEnabled")
                && SurfaceWidget.class.isAssignableFrom(type.javaType());
    }

    static Boolean literalFlag(UiProperty property) {
        if (property.value() instanceof UiValue.Literal literal) {
            String value = literal.text().trim();
            if ("true".equalsIgnoreCase(value)) return true;
            if ("false".equalsIgnoreCase(value)) return false;
        }
        return null;
    }

    static String diagnostic(TypeInfo<?> type, UiProperty property) {
        return "Unknown attribute '" + property.displayName() + "' on " + type.name().local() + "."
                + migrationHint(type, property);
    }

    static String migrationHint(TypeInfo<?> type, UiProperty property) {
        String name = property.displayName();
        String target = type.name().local();
        if ("boxVisualEnabled".equals(name)) {
            return surfaceFlag(type, property)
                    ? " Use backgroundVisible and borderVisible for dynamic values."
                    : " Wrap the widget in a Box to configure its background and border.";
        }
        if ("SettingRow".equals(target) && ("leftGap".equals(name) || "rightGap".equals(name))) {
            return " Remove the side gap. Use gap to separate the label and control.";
        }
        if (("Checkbox".equals(target) || "RadioButton".equals(target) || "ToggleSwitch".equals(target))
                && ("chevronVisible".equals(name) || "chevronUp".equals(name) || "textAlignment".equals(name))) {
            return " Remove this Button property or use a Button for this layout.";
        }
        if (("Slider".equals(target) || "ProgressBar".equals(target)
                || "LoadingIndicator".equals(target) || "Spinner".equals(target))
                && (name.startsWith("background") || name.startsWith("border")
                || "sliceBorders".equals(name) || "radius".equals(name))) {
            return " Move surface properties to an enclosing Box.";
        }
        return "";
    }
}

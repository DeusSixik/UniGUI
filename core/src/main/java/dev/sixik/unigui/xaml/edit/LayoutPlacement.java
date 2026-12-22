package dev.sixik.unigui.xaml.edit;

import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.UiValue;
import dev.sixik.unigui.xaml.format.MarkupExtensions;
import dev.sixik.unigui.xaml.load.ResourceScope;
import dev.sixik.unigui.xaml.load.StyleDef;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.schema.TypeInfo.ContentLayout;

import java.util.List;
import java.util.function.Supplier;

/** Placement of a document node, with style defaults kept separate from editable attributes. */
record LayoutPlacement(EditorSession session, UiNode node, ContentLayout declared, Supplier<ContentLayout> live, boolean root,
                       ResourceScope resources, List<StyleDef.Setter> setters) {

    ContentLayout parent() {
        return live == null ? declared : live.get();
    }

    static LayoutPlacement find(EditorSession session, UiNode node) {
        var path = NodePath.find(session.document(), node).orElse(null);
        if (path == null) return null;
        var reference = node.property("Style").orElse(null);
        boolean needsScope = reference != null || node.properties().stream()
                .anyMatch(p -> p.value() instanceof UiValue.Extension e && e.name().local().equals("StaticResource"));
        UiNode current = session.document().root();
        UiNode owner = null;
        String slot = null;
        ResourceScope scope = ResourceScope.EMPTY;
        for (var step : path.steps()) {
            if (needsScope) scope = resourcesAt(current, scope);
            owner = current;
            slot = step.slot();
            current = NodePath.nodesAt(current, slot).get(step.index());
        }
        var parent = owner == null ? null : session.schema().type(owner.type()).orElse(null);
        ContentLayout layout = parent == null ? ContentLayout.OTHER : parent.contentLayout(slot);
        Supplier<ContentLayout> live = null;
        if (parent != null && parent.dynamicLayout(slot)) {
            UiNode host = owner;
            String name = slot;
            live = () -> parent.contentLayout(name, session.previewWidget(host));
        }
        if (needsScope) scope = resourcesAt(node, scope);
        List<StyleDef.Setter> setters = List.of();
        if (reference != null) {
            var type = session.schema().type(node.type()).orElse(null);
            if (type != null) {
                try {
                    setters = scope.resolveStyle(reference, session.schema(), type, type.javaType());
                } catch (XamlLoadException invalidStyle) {
                    // Validation reports missing or cyclic styles. Local attributes remain editable.
                }
            }
        }
        return new LayoutPlacement(session, node, layout, live, path.isRoot(), scope, setters);
    }

    private static ResourceScope resourcesAt(UiNode node, ResourceScope outer) {
        try {
            return outer.withResources(node);
        } catch (XamlLoadException incomplete) {
            // A document being edited may contain a partially written resource.
            return outer;
        }
    }

    String inherited(String name) {
        UiValue value = styleValue(name);
        return value == null ? null : text(value);
    }

    private UiValue styleValue(String name) {
        for (var setter : setters) if (setter.name().equals(name)) return setter.value();
        return null;
    }

    String bindingPath(String name) {
        var local = node.property(name).orElse(null);
        var value = local == null ? styleValue(name) : local.value();
        if (value instanceof UiValue.Extension use && use.name().local().equals("Binding")
                && use.argument("Path", 0) instanceof UiValue.Literal path) return path.text().trim();
        return null;
    }

    String value(UiNode source, String name, String fallback) {
        var local = source.property(name).orElse(null);
        if (local != null && !(local.value() instanceof UiValue.Elements)) return text(local.value());
        String styled = inherited(name);
        return styled == null ? fallback : styled;
    }

    private String text(UiValue value) {
        if (value instanceof UiValue.Extension use && use.name().local().equals("StaticResource")) {
            try {
                return resources.resolve(use, Object.class);
            } catch (IllegalArgumentException invalid) {
                // Ошибку показывает валидатор. В поле остаётся исходная ссылка.
            }
        }
        return MarkupExtensions.write(value);
    }

    boolean absolute() {
        String position = value(node, "position", "relative").trim();
        return position.equalsIgnoreCase("absolute") || position.equalsIgnoreCase("fixed");
    }
}

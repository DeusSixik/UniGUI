package dev.sixik.unigui.api.animation;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.containers.ChildContainer;
import dev.sixik.unigui.widgets.containers.ScrollView;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;

/**
 * One-time index of runtime widgets keyed by {@link Widget#id()}.
 *
 * <p>The registry uses the same IDs as XML markup and {@code Xaml.get(...)},
 * allowing a storyboard to resolve all targets once when creating the player instead of traversing
 * the widget tree on every tick.</p>
 */
public final class NamedWidgetRegistry {
    private final Widget root;
    private final Object2ObjectOpenHashMap<String, Widget> widgets = new Object2ObjectOpenHashMap<>();

    public NamedWidgetRegistry(Widget root) {
        if (root == null) throw new IllegalArgumentException("Корневой виджет не должен быть null.");
        this.root = root;
        index(root);
    }

    public static NamedWidgetRegistry from(Widget root) {
        return new NamedWidgetRegistry(root);
    }

    /**
     * Returns the root widget of this registry.
     */
    public Widget root() {
        return root;
    }

    /**
     * Returns the widget with the given ID or {@code null}. An empty name resolves to the root widget.
     */
    public Widget find(String name) {
        if (name == null || name.isBlank()) return root;
        return widgets.get(name.trim());
    }

    /**
     * Returns the required widget with the given ID.
     */
    public Widget require(String name) {
        Widget widget = find(name);
        if (widget != null) return widget;
        throw new IllegalArgumentException("Storyboard target не найден: " + name);
    }

    public int size() {
        return widgets.size();
    }

    private void index(Widget root) {
        ObjectArrayList<Widget> stack = new ObjectArrayList<>();
        ReferenceOpenHashSet<Widget> visited = new ReferenceOpenHashSet<>();
        stack.push(root);
        while (!stack.isEmpty()) {
            Widget widget = stack.pop();
            if (widget == null || !visited.add(widget)) continue;

            if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();

            String id = widget.id();
            if (id != null && !id.isBlank()) {
                String normalized = id.trim();
                Widget previous = widgets.putIfAbsent(normalized, widget);
                if (previous != null && previous != widget) {
                    throw new IllegalArgumentException("Повторяющийся Widget.id в storyboard registry: " + normalized);
                }
            }

            if (widget instanceof ScrollView scrollView && scrollView.content() != null) {
                stack.push(scrollView.content());
            }
            for (int i = widget.children().size() - 1; i >= 0; i--) {
                Widget child = widget.children().get(i);
                if (child != null) stack.push(child);
            }
        }
    }
}

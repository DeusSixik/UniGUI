package dev.sixik.unigui.impl.widget;

import dev.sixik.unigui.api.style.*;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.widget.WidgetBase.StyleSource;

import java.util.ArrayList;
import java.util.List;

/**
 * Разбор одного ключа по запросу Inspector. Первое подходящее объявление задаёт значение.
 * Пропущенные правила хранятся отдельно, чтобы при отсутствии совпадений работал резерв контрола.
 */
public record StyleTrace(List<StyleSource> sources, List<Skipped> skipped) {
    public StyleTrace {
        sources = List.copyOf(sources);
        skipped = List.copyOf(skipped);
    }

    /** Причина, по которой объявление не участвует в выборе значения. */
    public enum Reason { STATE, LESS_SPECIFIC, STATE_ORDER, SCOPE, CLASS, STYLE_ID, UNBOUND }

    /** Для селектора условие содержит требуемый класс или идентификатор стиля. */
    public record Skipped(StyleSource source, Reason reason, String condition) {}

    static final class Builder {
        final List<StyleSource> sources = new ArrayList<>();
        final List<Skipped> skipped;
        private final StyleKey<?> key;
        private final WidgetState state;

        Builder(StyleKey<?> key, WidgetState state, boolean details) {
            this.key = key;
            this.state = state;
            skipped = details ? new ArrayList<>() : null;
        }

        void layer(String name, Widget owner, Style style) {
            layer(name, owner, style, null, "");
        }

        private String label(String name, Style style, WidgetState rule) {
            if (style instanceof MutableStyle mutable) {
                String reference = mutable.reference(key, rule);
                if (reference != null) return name + " " + reference;
            }
            return name;
        }

        private void layer(String name, Widget owner, Style style, Reason excluded, String condition) {
            if (style == Style.EMPTY) return;
            // values() объединённого стиля содержит синтетические пересечения условий.
            if (style instanceof ResolvedStyle resolved) {
                var layers = resolved.layers();
                for (int i = layers.size() - 1; i >= 0; i--) {
                    layer(name, owner, layers.get(i), excluded, condition);
                }
                return;
            }
            Object value = excluded == null ? style.get(key, state, null) : null;
            WidgetState winner = value == null ? null : state.matchingRule(style, key);
            if (value != null) sources.add(new StyleSource(label(name, style, winner), owner, winner, value));
            if (skipped == null) return;
            for (var entry : style.values().entrySet()) {
                WidgetState rule = entry.getKey();
                Object other = entry.getValue().get(key);
                if (rule == winner || other == null) continue;
                Reason reason = excluded;
                if (reason == null) {
                    if (winner == null || (state.mask() & rule.mask()) != rule.mask()) reason = Reason.STATE;
                    else if (Integer.bitCount(rule.mask()) < Integer.bitCount(winner.mask())) reason = Reason.LESS_SPECIFIC;
                    else reason = Reason.STATE_ORDER;
                }
                skipped.add(new Skipped(new StyleSource(label(name, style, rule), owner, rule, other), reason, condition));
            }
        }

        void outsideScope(Widget boundary, String type) {
            for (Widget node = boundary.parent(); node != null; node = node.parent()) {
                Style exact = node.localStyle(type);
                Style wildcard = node.localStyle(Theme.WILDCARD);
                if (exact != wildcard) layer("Parent " + type, node, exact, Reason.SCOPE, boundary.id());
                layer("Parent *", node, wildcard, Reason.SCOPE, boundary.id());
            }
        }

        void selectors(StylePack pack, List<StyleDefinition> matched, Widget owner, String type) {
            for (var rule : pack.styles().values()) {
                if (matched.contains(rule) || rule.style() == pack.fallback()) continue;
                var selector = rule.selector();
                // Не показываем стили других типов, даже если ключ переиспользован.
                if (!selector.target().isEmpty() && !selector.target().equals(type)) continue;
                Reason reason;
                String condition;
                if (selector.empty()) {
                    reason = Reason.UNBOUND;
                    condition = rule.id();
                } else if (!selector.widgetId().isEmpty() && !selector.widgetId().equals(owner.styleId())) {
                    reason = Reason.STYLE_ID;
                    condition = selector.widgetId();
                } else {
                    reason = Reason.CLASS;
                    condition = selector.styleClass();
                }
                layer("Theme " + rule.id(), owner, rule.style(), reason, condition);
            }
        }
    }
}

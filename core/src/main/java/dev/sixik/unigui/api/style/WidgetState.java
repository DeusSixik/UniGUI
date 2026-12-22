package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiLink;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiSection;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;

/**
 * Неизменяемый набор состояний виджета или условий правила стиля.
 * Комбинации разделяют готовые экземпляры. Например,
 * {@code CHECKED.and(FOCUSED)} соответствует XML {@code CHECKED+FOCUSED}.
 * Сначала проверяются более конкретные правила, затем старшие флаги.
 * В выключенном состоянии нажатие и наведение подавляются.
 */
@AiDoc(
        summary = "Interaction and visual states used to look up per-state style property overrides.",
        purpose = "Allows a single `Style` or `StylePack` rule to vary colors, borders, and other properties across hover, press, focus, selection, and disabled states.",
        useWhen = {
                "Read a state-dependent property via `Style.get(key, state, fallback)`.",
                "Store a state override in `MutableStyle.put(key, state, value)` or XML `<State>`."
        },
        criticalRules = {
                "Widgets select the active `WidgetState` before resolving style properties.",
                "Lookups typically fall back to `NORMAL` when no override is defined for the requested state."
        },
        related = {"Style", "MutableStyle", "StylePack"})
@WikiPage(
        title = "WidgetState",
        slug = "widget-state",
        category = "<key:core.styling.category>",
        summary = "<key:widget.state.summary>",
        order = 70)
@WikiSection(title = "<key:widget.state.section.overview.title>", markdown = "<key:widget.state.section.overview.body>", order = 10)
@WikiLink(label = "Style", target = "page:style")
@WikiLink(label = "MutableStyle", target = "page:mutable-style")
@WikiLink(label = "StylePack", target = "page:style-pack")
public final class WidgetState {
    // От младшего приоритета к старшему. Порядок битов разрешает ничьи при равной специфичности.
    private static final String[] FLAGS = {
            "HOVERED", "FOCUSED", "SELECTED", "CHECKED", "INDETERMINATE", "PRESSED", "DISABLED"
    };
    private static final int DISABLED_BIT = 1 << 6;
    private static final int POINTER_BITS = (1 << 5) | 1;
    private static final WidgetState[] BY_MASK = new WidgetState[1 << FLAGS.length];

    static {
        for (int mask = 0; mask < BY_MASK.length; mask++) {
            if ((mask & DISABLED_BIT) != 0 && (mask & POINTER_BITS) != 0) continue;
            BY_MASK[mask] = new WidgetState(mask);
        }
    }

    public static final WidgetState NORMAL = BY_MASK[0];
    public static final WidgetState HOVERED = BY_MASK[1];
    public static final WidgetState FOCUSED = BY_MASK[1 << 1];
    public static final WidgetState SELECTED = BY_MASK[1 << 2];
    public static final WidgetState CHECKED = BY_MASK[1 << 3];
    public static final WidgetState INDETERMINATE = BY_MASK[1 << 4];
    public static final WidgetState PRESSED = BY_MASK[1 << 5];
    public static final WidgetState DISABLED = BY_MASK[DISABLED_BIT];

    private final int mask;
    private final String name;
    private final int[] matches;

    private WidgetState(int mask) {
        this.mask = mask;
        var builder = new StringBuilder();
        for (int bit = FLAGS.length - 1; bit >= 0; bit--) {
            if ((mask & (1 << bit)) == 0) continue;
            if (builder.length() != 0) builder.append('+');
            builder.append(FLAGS[bit]);
        }
        name = mask == 0 ? "NORMAL" : builder.toString();

        int count = Integer.bitCount(mask);
        matches = new int[1 << count];
        int index = 0;
        for (int size = count; size > 0; size--) {
            for (int subset = mask; subset != 0; subset = (subset - 1) & mask) {
                if (Integer.bitCount(subset) == size) matches[index++] = subset;
            }
        }
        // Последний элемент равен нулю и соответствует NORMAL.
    }

    /** Добавляет флаги. DISABLED подавляет PRESSED и HOVERED независимо от порядка вызовов. */
    public WidgetState and(WidgetState flags) {
        int combined = mask | flags.mask;
        if ((combined & DISABLED_BIT) != 0) combined &= ~POINTER_BITS;
        return BY_MASK[combined];
    }

    public WidgetState without(WidgetState flags) {
        return BY_MASK[mask & ~flags.mask];
    }

    /** Для NORMAL проверяет отсутствие флагов, иначе наличие всех указанных флагов. */
    public boolean contains(WidgetState flags) {
        return flags.mask == 0 ? mask == 0 : (mask & flags.mask) == flags.mask;
    }

    /** Числовой ключ кэша. Для хранения в документах используйте {@link #name()}. */
    public int mask() {
        return mask;
    }

    public String name() {
        return name;
    }

    @Override
    public String toString() {
        return name;
    }

    /** Все допустимые наборы. Подмножества всегда предшествуют наборам, в которые они входят. */
    public static WidgetState[] values() {
        return Arrays.stream(BY_MASK).filter(java.util.Objects::nonNull).toArray(WidgetState[]::new);
    }

    /** Читает правило вида CHECKED+FOCUSED. Противоречивые и повторные условия запрещены. */
    public static WidgetState valueOf(String name) {
        String normalized = name.trim().toUpperCase(Locale.ROOT);
        if ("NORMAL".equals(normalized)) return NORMAL;
        int bits = 0;
        for (String part : normalized.split("[+]", -1)) {
            int bit = Arrays.asList(FLAGS).indexOf(part.trim());
            if (bit < 0 || (bits & (1 << bit)) != 0) throw new IllegalArgumentException("Invalid widget state: " + name);
            bits |= 1 << bit;
        }
        if (BY_MASK[bits] == null) throw new IllegalArgumentException("Conflicting widget states: " + name);
        return BY_MASK[bits];
    }

    /** Условие, которое дало значение ключу. Используется в диагностике каскада. */
    public WidgetState matchingRule(Style style, StyleKey<?> key) {
        var declarations = style.values();
        for (int candidate : matches) {
            var values = declarations.get(BY_MASK[candidate]);
            if (values != null && values.get(key) != null) return BY_MASK[candidate];
        }
        return null;
    }

    Object lookup(Map<WidgetState, Map<StyleKey<?>, Object>> declarations, StyleKey<?> key) {
        for (int candidate : matches) {
            var values = declarations.get(BY_MASK[candidate]);
            if (values == null) continue;
            Object value = values.get(key);
            if (value != null) return value;
        }
        return null;
    }
}

package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.xaml.component.Contract;
import dev.sixik.unigui.xaml.logic.NodeCatalog;

import java.util.Optional;

/**
 * Значки нод графа: событие, управление потоком, вызов, переменная. Одни и те же в палитре и в шапке ноды, поэтому вид
 * ноды узнаётся до чтения названия, как в Blueprint.
 */
final class GraphIcons {
    /**
     * «f»: вызов функции и вычисление.
     */
    private static final UiIcon FUNCTION = (draw, x, y, size, tint) -> {
        float u = size / 12.0f;
        Paint pen = Paint.stroke(tint, Math.max(1.0f, 1.5f * u));
        draw.line(x + 8.8f * u, y + 1.8f * u, x + 6.9f * u, y + 1.9f * u, pen);
        draw.line(x + 6.9f * u, y + 1.9f * u, x + 4.9f * u, y + 10.2f * u, pen);
        draw.line(x + 4.9f * u, y + 10.2f * u, x + 3.0f * u, y + 10.3f * u, pen);
        draw.line(x + 3.8f * u, y + 5.2f * u, x + 8.4f * u, y + 5.2f * u, pen);
    };
    /**
     * Пилюля цвета типа: переменная или параметр.
     */
    private static final UiIcon VARIABLE = (draw, x, y, size, tint) ->
            draw.roundedRect(x + size * 0.04f, y + size * 0.27f, size * 0.92f, size * 0.46f, size * 0.23f, Paint.fill(tint));
    /**
     * Ромб со стрелкой: событие.
     */
    private static final UiIcon EVENT = (draw, x, y, size, tint) -> {
        float half = size * 0.5f;
        draw.pathClear();
        draw.pathLineTo(x + half, y + size * 0.06f);
        draw.pathLineTo(x + size * 0.94f, y + half);
        draw.pathLineTo(x + half, y + size * 0.94f);
        draw.pathLineTo(x + size * 0.06f, y + half);
        draw.pathStroke(tint, true, Math.max(1.0f, size * 0.1f));
        draw.addCircleFilled(x + half, y + half, size * 0.14f, tint, 12);
    };
    private static final ColorView RED = MutableColor.rgba255(230, 52, 52, 255);
    private static final ColorView GREEN = MutableColor.rgba255(124, 200, 110, 255);
    private static final ColorView BLUE = MutableColor.rgba255(96, 178, 232, 255);
    private static final ColorView GRAY = MutableColor.rgba255(205, 205, 205, 255);

    private GraphIcons() {
    }

    /**
     * @param type тип ноды
     * @return её значок
     */
    static UiIcon of(String type) {
        if (type.equals("Widget.Reference")) return VARIABLE;
        return switch (group(type)) {
            case "Event" -> type.equals("Event.Call") ? FUNCTION : EVENT;
            case "Flow" -> EditorIcons.GRAPH;
            case "Var", "Param" -> VARIABLE;
            case "Animation" -> EditorIcons.ANIMATION;
            case "Struct" -> EditorIcons.STRUCT;
            default -> FUNCTION;
        };
    }

    /**
     * @param entry    запись каталога
     * @param contract контракт документа или {@code null}
     * @return цвет значка в палитре; у переменной — цвет её типа
     */
    static ColorView tint(NodeCatalog.Entry entry, Contract contract) {
        String name = entry.attributes().getOrDefault("Name", "");
        return switch (group(entry.type())) {
            case "Event" -> entry.type().equals("Event.Call") ? BLUE : RED;
            case "Flow" -> GRAY;
            case "Math", "Logic", "Text", "Value", "List", "Set", "Map" -> GREEN;
            case "Var" -> color(contract == null ? Optional.empty() : contract.var(name));
            case "Param" -> color(contract == null ? Optional.empty() : contract.param(name));
            default -> BLUE;
        };
    }

    private static ColorView color(Optional<Contract.Param> found) {
        MutableColor color = new MutableColor();
        color.setArgb(found.map(param -> EditorStyles.pinColor(param.type().toString())).orElse(0xFF8C8383));
        return color;
    }

    private static String group(String type) {
        int dot = type.indexOf('.');
        return dot < 0 ? type : type.substring(0, dot);
    }
}

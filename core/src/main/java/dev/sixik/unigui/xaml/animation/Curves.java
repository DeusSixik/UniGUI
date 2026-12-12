package dev.sixik.unigui.xaml.animation;

import dev.sixik.unigui.api.animation.AnimationEasing;
import dev.sixik.unigui.api.animation.Easing;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Кривые ключей анимации, какими их пишут в документе: имя ({@code cubic-out}) или своя кривая
 * {@code cubic-bezier(0.2, 0, 0, 1)}. Имя {@link #STEP} значит «держать прошлое значение до самого ключа».
 */
public final class Curves {
    /**
     * Имя кривой по умолчанию.
     */
    public static final String LINEAR = "linear";
    /**
     * Без перехода: прошлое значение держится до времени ключа.
     */
    public static final String STEP = "step";

    private static final String BEZIER = "cubic-bezier(";
    private static final Map<String, Easing> NAMED = named();

    private Curves() {
    }

    private static Map<String, Easing> named() {
        Map<String, Easing> curves = new LinkedHashMap<>();
        curves.put(LINEAR, AnimationEasing.LINEAR);
        curves.put(STEP, AnimationEasing.LINEAR);
        for (AnimationEasing easing : AnimationEasing.values()) {
            // EASE_* — прежние имена QUAD_*: в списке выбора второе имя той же кривой только мешает.
            if (easing == AnimationEasing.LINEAR || easing.name().startsWith("EASE_")) continue;
            curves.put(easing.name().toLowerCase(Locale.ROOT).replace('_', '-'), easing);
        }
        curves.put("back-in", Easing.cubicBezier(0.36f, 0.0f, 0.66f, -0.56f));
        curves.put("back-out", Easing.cubicBezier(0.34f, 1.56f, 0.64f, 1.0f));
        return curves;
    }

    /**
     * @return имена готовых кривых в порядке для списка выбора
     */
    public static List<String> names() {
        return List.copyOf(NAMED.keySet());
    }

    /**
     * @param text имя кривой или {@code cubic-bezier(x1, y1, x2, y2)}; пустая строка — {@link #LINEAR}
     * @return кривая
     * @throws IllegalArgumentException если такой кривой нет
     */
    public static Easing parse(String text) {
        String name = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        if (name.isEmpty()) return AnimationEasing.LINEAR;
        Easing found = NAMED.get(name);
        if (found != null) return found;
        if (name.startsWith(BEZIER) && name.endsWith(")")) {
            String[] parts = name.substring(BEZIER.length(), name.length() - 1).split(",");
            float[] points = new float[4];
            try {
                if (parts.length != 4) throw new NumberFormatException();
                for (int i = 0; i < 4; i++) points[i] = Float.parseFloat(parts[i].trim());
            } catch (NumberFormatException failure) {
                throw new IllegalArgumentException("cubic-bezier takes four numbers, got '" + text + "'.");
            }
            return Easing.cubicBezier(points[0], points[1], points[2], points[3]);
        }
        throw new IllegalArgumentException("Unknown easing '" + text + "'. Known: " + String.join(", ", names())
                + " and cubic-bezier(x1, y1, x2, y2).");
    }

    /**
     * @param text запись кривой
     * @return {@code true}, если значение меняется скачком
     */
    public static boolean step(String text) {
        return text != null && text.trim().equalsIgnoreCase(STEP);
    }
}

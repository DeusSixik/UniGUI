package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.math.MutableColor;

import java.util.Locale;

/**
 * Независимые эффекты поверхности. Цвета хранятся как RRGGBBAA, размеры задаются
 * в логических единицах. Значение NONE выключает унаследованный эффект.
 */
public final class SurfaceEffects {
    private SurfaceEffects() {}

    /** Линейный переход слева направо или сверху вниз. */
    public record Gradient(boolean vertical, int startRgba, int endRgba, boolean enabled) {
        public static final Gradient NONE = new Gradient(false, 0, 0, false);

        public Gradient(boolean vertical, int startRgba, int endRgba) {
            this(vertical, startRgba, endRgba, true);
        }

        public static Gradient parse(String text) {
            String[] fields = fields(text, "horizontal|vertical #start #end", 3, 3);
            if (fields == null) return NONE;
            boolean vertical = switch (fields[0].toLowerCase(Locale.ROOT)) {
                case "horizontal" -> false;
                case "vertical" -> true;
                default -> throw new IllegalArgumentException("Expected horizontal or vertical gradient");
            };
            return new Gradient(vertical, color(fields[1]), color(fields[2]));
        }

        public String format() {
            return !enabled ? "none" : (vertical ? "vertical " : "horizontal ") + hex(startRgba) + " " + hex(endRgba);
        }
    }

    /** Смещение тени относительно тела, ширина мягкого края и цвет. */
    public record Shadow(float x, float y, float radius, int rgba) {
        public static final Shadow NONE = new Shadow(0, 0, 0, 0);

        public Shadow {
            if (!Float.isFinite(x) || !Float.isFinite(y)) throw new IllegalArgumentException("Invalid shadow offset");
            checkSize(radius, "shadow radius");
        }

        public static Shadow parse(String text) {
            String[] f = fields(text, "x y radius #color", 4, 4);
            return f == null ? NONE : new Shadow(number(f[0]), number(f[1]), number(f[2]), color(f[3]));
        }

        public String format() {
            return equals(NONE) ? "none" : x + " " + y + " " + radius + " " + hex(rgba);
        }
    }

    /** Период пульсации в секундах. Ноль означает постоянное свечение. */
    public record Glow(float radius, int rgba, float period) {
        public static final Glow NONE = new Glow(0, 0, 0);

        public Glow {
            checkSize(radius, "glow radius");
            checkSize(period, "glow period");
        }

        public static Glow parse(String text) {
            String[] f = fields(text, "radius #color [period]", 2, 3);
            return f == null ? NONE : new Glow(number(f[0]), color(f[1]), f.length == 3 ? number(f[2]) : 0);
        }

        public String format() {
            return equals(NONE) ? "none" : radius + " " + hex(rgba) + (period == 0 ? "" : " " + period);
        }
    }

    private static String[] fields(String text, String syntax, int min, int max) {
        if ("none".equalsIgnoreCase(text.trim())) return null;
        String[] fields = text.trim().split("\\s+");
        if (fields.length < min || fields.length > max) throw new IllegalArgumentException("Expected " + syntax + " or none");
        return fields;
    }

    private static void checkSize(float value, String name) {
        if (!Float.isFinite(value) || value < 0) throw new IllegalArgumentException("Invalid " + name + ": " + value);
    }

    private static float number(String text) {
        return Float.parseFloat(text);
    }

    private static int color(String text) {
        for (int i = text.startsWith("#") ? 1 : 0; i < text.length(); i++) {
            if (Character.digit(text.charAt(i), 16) < 0) throw new IllegalArgumentException("Invalid color: " + text);
        }
        return MutableColor.fromHex(text).toRgbaInt();
    }

    private static String hex(int rgba) {
        return MutableColor.fromRgba(rgba).toHexString();
    }
}

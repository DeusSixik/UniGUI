package dev.sixik.unigui.xaml.load;

import dev.sixik.unigui.api.layout.SizeValue;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.api.render.shaders.ShaderHandle;
import dev.sixik.unigui.api.style.ThemeTokens;

/**
 * Объявление ресурса XAML или его вычисленное значение. Типы Color, Size и Resource
 * проверяются до передачи конвертеру свойства. Для старых x:String сохраняется текстовая подстановка.
 */
public record StyleVariable(String type, String text) {
    void validate(String key) {
        try {
            switch (type) {
                case "Color" -> {
                    int start = text.startsWith("#") ? 1 : 0;
                    for (int i = start; i < text.length(); i++) {
                        if (Character.digit(text.charAt(i), 16) < 0) throw new IllegalArgumentException("Expected hex color");
                    }
                    MutableColor.fromHex(text);
                }
                case "Size" -> {
                    if (!Float.isFinite(Float.parseFloat(text))) throw new IllegalArgumentException("Expected finite size");
                }
                case "Resource" -> {
                    if (text.isBlank()) throw new IllegalArgumentException("Expected resource id");
                }
            }
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid " + type + " resource '" + key + "': " + e.getMessage(), e);
        }
    }

    boolean typed() {
        return type.equals("Color") || type.equals("Size") || type.equals("Resource");
    }

    /** Проверяет, подходит ли объявленный тип свойству, в том числе для подсказок редактора. */
    public boolean accepts(Class<?> target) {
        return switch (type) {
            case "Color" -> ColorView.class.isAssignableFrom(target);
            case "Size" -> target == Float.class || target == float.class || target == SizeValue.class;
            case "Resource" -> TextureHandle.class.isAssignableFrom(target) || ShaderHandle.class.isAssignableFrom(target);
            default -> true;
        };
    }

    IllegalArgumentException mismatch(String key, String target) {
        return new IllegalArgumentException("Resource '" + key + "' has type " + type + ", expected " + target);
    }

    private static StyleVariable color(ColorView value) {
        return new StyleVariable("Color", new MutableColor().set(value).toHexString());
    }

    private static StyleVariable size(float value) {
        return new StyleVariable("Size", Float.toString(value));
    }

    static StyleVariable token(ThemeTokens tokens, String key) {
        return switch (key) {
            case "Theme.colors.surface" -> color(tokens.colors().surface());
            case "Theme.colors.surfaceHover" -> color(tokens.colors().surfaceHover());
            case "Theme.colors.surfacePressed" -> color(tokens.colors().surfacePressed());
            case "Theme.colors.surfaceSelected" -> color(tokens.colors().surfaceSelected());
            case "Theme.colors.surfaceDisabled" -> color(tokens.colors().surfaceDisabled());
            case "Theme.colors.border" -> color(tokens.colors().border());
            case "Theme.colors.borderStrong" -> color(tokens.colors().borderStrong());
            case "Theme.colors.borderDisabled" -> color(tokens.colors().borderDisabled());
            case "Theme.colors.textPrimary" -> color(tokens.colors().textPrimary());
            case "Theme.colors.textSecondary" -> color(tokens.colors().textSecondary());
            case "Theme.colors.textMuted" -> color(tokens.colors().textMuted());
            case "Theme.colors.textOnAccent" -> color(tokens.colors().textOnAccent());
            case "Theme.colors.accent" -> color(tokens.colors().accent());
            case "Theme.colors.accentHover" -> color(tokens.colors().accentHover());
            case "Theme.colors.accentDim" -> color(tokens.colors().accentDim());
            case "Theme.colors.success" -> color(tokens.colors().success());
            case "Theme.shapes.radiusSm" -> size(tokens.shapes().radiusSm());
            case "Theme.shapes.radiusMd" -> size(tokens.shapes().radiusMd());
            case "Theme.shapes.radiusLg" -> size(tokens.shapes().radiusLg());
            case "Theme.shapes.borderWidth" -> size(tokens.shapes().borderWidth());
            case "Theme.spacing.controlHeight" -> size(tokens.spacing().controlHeight());
            case "Theme.spacing.controlPaddingX" -> size(tokens.spacing().controlPaddingX());
            case "Theme.spacing.controlGap" -> size(tokens.spacing().controlGap());
            case "Theme.spacing.popupGap" -> size(tokens.spacing().popupGap());
            case "Theme.typography.bodySize" -> size(tokens.typography().bodySize());
            case "Theme.typography.smallSize" -> size(tokens.typography().smallSize());
            case "Theme.typography.titleSize" -> size(tokens.typography().titleSize());
            default -> null;
        };
    }
}

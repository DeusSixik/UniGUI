package dev.sixik.unigui.xaml.preview;

import dev.sixik.unigui.api.core.UIScaleProvider;
import dev.sixik.unigui.xaml.load.LoadedScreen;

/**
 * Окно игры, в котором покажут интерфейс: размер окна в пикселях монитора и настройка GUI Scale. Считает так же, как
 * Minecraft, поэтому предпросмотр получает ровно столько места, сколько будет в игре.
 *
 * @param width    ширина окна в пикселях
 * @param height   высота окна в пикселях
 * @param guiScale настройка GUI Scale; {@link #AUTO} — наибольший подходящий масштаб
 */
public record GameWindow(int width, int height, int guiScale) {
    /**
     * Значение настройки «Auto».
     */
    public static final int AUTO = 0;
    /**
     * Меньше такого интерфейса игра масштаб не увеличивает.
     */
    private static final int MIN_WIDTH = 320;
    private static final int MIN_HEIGHT = 240;

    public GameWindow {
        if (width < 1 || height < 1)
            throw new IllegalArgumentException("The window must not be empty: " + width + "x" + height);
        if (guiScale < AUTO) throw new IllegalArgumentException("GUI Scale must not be negative: " + guiScale);
    }

    /**
     * Масштаб, который поставит игра: слишком большое для этого окна значение она уменьшает.
     *
     * @return масштаб от 1
     */
    public int effectiveScale() {
        int scale = 1;
        while (scale != guiScale && width / (scale + 1) >= MIN_WIDTH && height / (scale + 1) >= MIN_HEIGHT) scale++;
        return scale;
    }

    /**
     * @return наибольший масштаб для окна такого размера
     */
    public int largestScale() {
        return new GameWindow(width, height, AUTO).effectiveScale();
    }

    /**
     * Место под экран с учётом его собственного масштаба: {@code <Screen>} может задать множитель, подстраиваться под
     * размер окна или не зависеть от GUI Scale.
     *
     * @param screen загруженный экран или {@code null}, если своего масштаба нет
     * @return размер корня интерфейса
     */
    public Size size(LoadedScreen<?> screen) {
        return size(screen, 0.0f);
    }

    /**
     * Computes the logical canvas size using a temporary UI scale. Zero keeps the screen's
     * scale provider. The override does not change the screen's Minecraft GUI scale policy.
     */
    public Size size(LoadedScreen<?> screen, float uiScale) {
        float gui = effectiveScale();
        float guiWidth = (float) Math.ceil(width / gui);
        float guiHeight = (float) Math.ceil(height / gui);
        float scale = uiScale;
        if (!(scale > 0.0f) || !Float.isFinite(scale)) {
            if (screen == null) return new Size(guiWidth, guiHeight);
            screen.scaleProvider().viewportSize(width, height);
            scale = UIScaleProvider.sanitize(screen.scaleProvider().scale());
        }
        // Игра считает свой масштаб по уже округлённой ширине, поэтому и здесь делитель такой же.
        if (screen != null && !screen.scaleWithMinecraftGui()) scale /= width / guiWidth;
        return new Size(guiWidth / scale, guiHeight / scale);
    }

    /**
     * Место под интерфейс в его собственных пикселях.
     *
     * @param width  ширина
     * @param height высота
     */
    public record Size(float width, float height) {
    }
}

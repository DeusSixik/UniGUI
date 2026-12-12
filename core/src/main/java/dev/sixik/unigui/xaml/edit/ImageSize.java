package dev.sixik.unigui.xaml.edit;

import java.util.Optional;

/**
 * Размер картинки PNG из её заголовка, без распаковки пикселей.
 *
 * @param width  ширина в пикселях
 * @param height высота в пикселях
 */
public record ImageSize(int width, int height) {
    /**
     * Сколько первых байтов файла нужно, чтобы узнать размер.
     */
    public static final int HEADER = 24;
    private static final int[] SIGNATURE = {0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    /**
     * @param data начало файла, не меньше {@link #HEADER} байтов
     * @return размер; пусто, если это не PNG
     */
    public static Optional<ImageSize> png(byte[] data) {
        if (data == null || data.length < HEADER) return Optional.empty();
        for (int i = 0; i < SIGNATURE.length; i++) if ((data[i] & 0xFF) != SIGNATURE[i]) return Optional.empty();
        int width = number(data, 16);
        int height = number(data, 20);
        return width <= 0 || height <= 0 ? Optional.empty() : Optional.of(new ImageSize(width, height));
    }

    private static int number(byte[] data, int at) {
        return (data[at] & 0xFF) << 24 | (data[at + 1] & 0xFF) << 16 | (data[at + 2] & 0xFF) << 8 | data[at + 3] & 0xFF;
    }
}

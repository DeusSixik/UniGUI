package dev.sixik.unigui.impl.text;

/**
 * CPU-generated single-channel SDF glyph data used by a render backend.
 */
public record SdfGlyph(int codePoint, int width, int height, float advance, float bearingX, float bearingY, int spread,
                       byte[] pixels) {
}

package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.ImageFit;
import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.api.render.TexturePlacement;
import dev.sixik.unigui.api.render.shaders.ShaderDrawOptions;
import dev.sixik.unigui.api.render.shaders.ShaderHandle;
import dev.sixik.unigui.api.render.shaders.ShaderUniforms;
import dev.sixik.unigui.editor.style.EditorStyles;

/**
 * Картинка ассета в квадрате: текстура целиком без искажений, шейдер вживую, остальное — значок вида.
 */
final class AssetPreview extends Picture {
    private static final MutableRect WHOLE = new MutableRect(0.0f, 0.0f, 1.0f, 1.0f);
    private final Assets assets;
    private final Assets.Ref ref;
    private TextureHandle texture;
    private boolean asked;

    AssetPreview(Assets assets, Assets.Ref ref) {
        this.assets = assets;
        this.ref = ref;
    }

    @Override
    void paint(DrawScope draw, RectView b) {
        switch (ref.kind()) {
            case TEXTURE -> {
                if (!asked) {
                    asked = true; // чтение файла одно на виджет, а не на кадр
                    texture = assets.texture(ref.id());
                }
                TexturePlacement placement = texture == null ? null
                        : TexturePlacement.fit(texture, frame(texture), b, ImageFit.CONTAIN);
                if (placement != null) {
                    draw.textureTinted(texture, placement, 0.0f, EditorStyles.WHITE);
                    return;
                }
            }
            case SHADER -> {
                draw.pushClip(b.x(), b.y(), b.width(), b.height()); // шейдер игры может закрашивать весь экран
                try {
                    draw.shader(ShaderHandle.resource(ref.id()), b.x(), b.y(), b.width(), b.height(),
                            ShaderUniforms.empty(), ShaderDrawOptions.defaults());
                } finally {
                    draw.popClip();
                }
                return;
            }
            default -> {
            }
        }
        float size = Math.min(b.width(), b.height()) * 0.6f;
        Assets.icon(ref.kind()).draw(draw, b.x() + (b.width() - size) * 0.5f, b.y() + (b.height() - size) * 0.5f, size,
                EditorStyles.TEXT_MUTED);
    }

    /**
     * У анимированной текстуры игры кадры стоят столбиком: показываем первый.
     */
    private RectView frame(TextureHandle image) {
        boolean frames = ref.id().indexOf(':') > 0 && image.height() > image.width() && image.height() % image.width() == 0;
        return frames ? new MutableRect(0.0f, 0.0f, 1.0f, (float) image.width() / image.height()) : WHOLE;
    }
}

package dev.sixik.unigui.xaml.schema;

import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.api.render.TextureOptions;
import dev.sixik.unigui.api.render.shaders.ShaderInputs;
import dev.sixik.unigui.api.render.shaders.ShaderUniforms;
import dev.sixik.unigui.api.style.StyleKey;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.widgets.containers.SurfaceWidget;
import dev.sixik.unigui.widgets.display.TextureWidget;
import dev.sixik.unigui.widgets.map.MapMarker;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Способы прочитать аннотированное свойство, когда одноимённого геттера у виджета нет.
 *
 * <p>Типичный случай — текстуры: setter-ы {@code backgroundTextureWidth}, {@code textureSampling} и подобные
 * перепривязывают уже заданную текстуру, а читать эти значения нужно из самого {@link TextureHandle}. Другой
 * случай — setter-ы с побочным эффектом: {@code background} и {@code border} заодно включают отрисовку, поэтому
 * записывать их можно только тогда, когда отрисовка уже включена, иначе перезагрузка изменила бы состояние.</p>
 *
 * <p>Ключ — класс, в котором объявлен setter, и имя атрибута; так одна запись покрывает все типы-наследники.</p>
 */
final class ReadAccessors {
    private static final Map<Class<?>, Map<String, Function<Object, Object>>> TABLE = new HashMap<>();

    static {
        textureFamily(SurfaceWidget.class, "backgroundTexture", widget -> local(widget, StyleKeys.BACKGROUND_TEXTURE));
        register(SurfaceWidget.class, "backgroundTexture", widget -> local(widget, StyleKeys.BACKGROUND_TEXTURE));
        register(SurfaceWidget.class, "backgroundTextureSource", widget -> local(widget, StyleKeys.BACKGROUND_TEXTURE_SOURCE));
        register(SurfaceWidget.class, "backgroundShader", widget -> local(widget, StyleKeys.BACKGROUND_SHADER));
        register(SurfaceWidget.class, "overlayTextures", widget -> local(widget, StyleKeys.OVERLAY_TEXTURES));
        register(SurfaceWidget.class, "backgroundShaderOptions", widget -> local(widget, StyleKeys.SHADER_OPTIONS));
        register(SurfaceWidget.class, "backgroundShaderUniforms", widget -> {
            ShaderInputs inputs = local(widget, StyleKeys.SHADER_INPUTS);
            if (inputs == null) return null;
            return inputs == ShaderInputs.EMPTY ? ShaderUniforms.create() : inputs.rawUniforms();
        });
        textureFamily(TextureWidget.class, "texture", widget -> ((TextureWidget) widget).texture());

        register(MapMarker.class, "label", widget -> {
            var label = ((MapMarker) widget).label();
            return label == null ? null : label.text();
        });
        register(SurfaceWidget.class, "background", widget -> {
            SurfaceWidget<?> surface = (SurfaceWidget<?>) widget;
            return surface.backgroundVisible() ? surface.background() : null;
        });
        register(SurfaceWidget.class, "border", widget -> {
            SurfaceWidget<?> surface = (SurfaceWidget<?>) widget;
            return surface.borderVisible() ? surface.borderColor() : null;
        });
    }

    private ReadAccessors() {
    }

    private static <T> T local(Object widget, StyleKey<T> key) {
        return ((SurfaceWidget<?>) widget).boxStyle().get(key, WidgetState.NORMAL, null);
    }

    /**
     * Ищет особый способ чтения свойства.
     *
     * @param declaringClass класс, в котором объявлен setter
     * @param attribute      имя атрибута
     * @return геттер или {@code null}, если действует соглашение «одноимённый метод без аргументов»
     */
    static Function<Object, Object> find(Class<?> declaringClass, String attribute) {
        Map<String, Function<Object, Object>> byName = TABLE.get(declaringClass);
        return byName == null ? null : byName.get(attribute);
    }

    private static void register(Class<?> owner, String attribute, Function<Object, Object> accessor) {
        TABLE.computeIfAbsent(owner, key -> new HashMap<>()).put(attribute, accessor);
    }

    /**
     * Шесть свойств, описывающих текстуру: размеры и параметры выборки.
     */
    private static void textureFamily(Class<?> owner, String prefix, Function<Object, TextureHandle> texture) {
        register(owner, prefix + "Width", widget -> {
            TextureHandle handle = texture.apply(widget);
            return handle == null ? null : handle.width();
        });
        register(owner, prefix + "Height", widget -> {
            TextureHandle handle = texture.apply(widget);
            return handle == null ? null : handle.height();
        });
        register(owner, prefix + "Sampling", widget -> options(texture.apply(widget)).minFilter());
        register(owner, prefix + "Wrap", widget -> options(texture.apply(widget)).wrapS());
        register(owner, prefix + "Mipmaps", widget -> options(texture.apply(widget)).mipmaps());
        register(owner, prefix + "PremultipliedAlpha", widget -> options(texture.apply(widget)).premultipliedAlpha());
    }

    private static TextureOptions options(TextureHandle handle) {
        return handle == null || handle.options() == null ? TextureOptions.defaults() : handle.options();
    }
}

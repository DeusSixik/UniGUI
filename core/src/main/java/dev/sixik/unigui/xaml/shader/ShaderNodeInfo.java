package dev.sixik.unigui.xaml.shader;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Требования ноды графа шейдера. Без аннотации нода работает с GLSL 120 в любой цели.
 *
 * <pre>{@code
 * @GraphNode(id = "Texture.Size", title = "Texture Size", category = "Texture", providers = ShaderGraphNodes.class)
 * @ShaderNodeInfo(version = 130)
 * public static final class TextureSize extends ShaderNode { ... }
 * }</pre>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface ShaderNodeInfo {
    /**
     * @return наименьшая версия GLSL; палитра гасит ноду в шейдере ниже, генератор пишет ошибку
     */
    int version() default 120;

    /**
     * @return цели, в которых нода имеет смысл ({@code scene.surface}); пусто — во всех
     */
    String[] targets() default {};
}

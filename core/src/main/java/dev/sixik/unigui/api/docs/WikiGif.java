package dev.sixik.unigui.api.docs;

import java.lang.annotation.*;

/**
 * Associates an animated demonstration asset with a generated wiki page.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Repeatable(WikiGifs.class)
public @interface WikiGif {
    String src();

    String alt();

    String caption() default "";
}

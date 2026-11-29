package dev.sixik.unigui.api.docs;

import java.lang.annotation.*;

/**
 * Adds a source example to a generated wiki page.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD, ElementType.CONSTRUCTOR})
@Repeatable(WikiExamples.class)
public @interface WikiExample {
    String title();

    String code();

    String language() default "java";

    int order() default 0;
}

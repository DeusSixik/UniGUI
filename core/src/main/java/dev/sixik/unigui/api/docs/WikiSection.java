package dev.sixik.unigui.api.docs;

import java.lang.annotation.*;

/**
 * Adds authored Markdown content to a generated wiki page.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Repeatable(WikiSections.class)
public @interface WikiSection {
    String title();

    String markdown();

    int order() default 0;
}

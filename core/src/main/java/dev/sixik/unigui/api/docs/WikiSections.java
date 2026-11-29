package dev.sixik.unigui.api.docs;

import java.lang.annotation.*;

@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface WikiSections {
    WikiSection[] value();
}

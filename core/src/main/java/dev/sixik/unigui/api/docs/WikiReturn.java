package dev.sixik.unigui.api.docs;

import java.lang.annotation.*;

/**
 * Describes the result of a documented wiki method.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface WikiReturn {
    String value();
}

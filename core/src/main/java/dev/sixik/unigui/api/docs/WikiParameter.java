package dev.sixik.unigui.api.docs;

import java.lang.annotation.*;

/**
 * Describes one parameter of a documented wiki method or constructor.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PARAMETER)
public @interface WikiParameter {
    String name() default "";

    String description();
}

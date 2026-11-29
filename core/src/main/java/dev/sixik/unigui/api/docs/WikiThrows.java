package dev.sixik.unigui.api.docs;

import java.lang.annotation.*;

/**
 * Describes an exception contract of a documented wiki method or constructor.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.CONSTRUCTOR})
@Repeatable(WikiThrowsList.class)
public @interface WikiThrows {
    Class<? extends Throwable> type();

    String description();
}

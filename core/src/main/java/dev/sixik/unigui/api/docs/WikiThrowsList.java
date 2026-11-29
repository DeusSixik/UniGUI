package dev.sixik.unigui.api.docs;

import java.lang.annotation.*;

@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.CONSTRUCTOR})
public @interface WikiThrowsList {
    WikiThrows[] value();
}

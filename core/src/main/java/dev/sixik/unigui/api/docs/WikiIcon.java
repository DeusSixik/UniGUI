package dev.sixik.unigui.api.docs;

import java.lang.annotation.*;

/**
 * Associates a static icon asset with a generated wiki page.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface WikiIcon {
    String src();

    String alt();
}

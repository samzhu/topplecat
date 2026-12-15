package io.github.samzhu.topplecat.junit;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** One declared field in a {@link SpecTable}. */
@Retention(RetentionPolicy.RUNTIME)
@Target({})
public @interface SpecColumn {
  String name();

  String type();

  boolean nullable();

  String description();

  String rule() default "";

  String defaultValue() default "";

  String generation() default "";
}

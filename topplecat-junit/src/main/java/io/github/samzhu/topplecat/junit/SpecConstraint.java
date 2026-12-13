package io.github.samzhu.topplecat.junit;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** A named key or relationship constraint in a {@link SpecTable}. */
@Retention(RetentionPolicy.RUNTIME)
@Target({})
public @interface SpecConstraint {
  String name();

  Kind kind();

  String[] columns();

  String referencedTable() default "";

  String[] referencedColumns() default {};

  enum Kind {
    PRIMARY_KEY,
    UNIQUE,
    FOREIGN_KEY
  }
}

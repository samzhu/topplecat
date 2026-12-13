package io.github.samzhu.topplecat.junit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** A structured data table shown in the acceptance class's Spec Review document. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Repeatable(SpecTable.List.class)
public @interface SpecTable {
  String name();

  String title();

  SpecColumn[] columns();

  SpecConstraint[] constraints() default {};

  @Retention(RetentionPolicy.RUNTIME)
  @Target(ElementType.TYPE)
  @interface List {
    SpecTable[] value();
  }
}

package io.github.samzhu.topplecat.junit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Declares one operation performed by a Stage Step. It does not prove transport behavior. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
@Repeatable(Operation.List.class)
public @interface Operation {
  String id();

  String target();

  String method();

  String uri() default "";

  String uriFrom() default "";

  String contentType() default "";

  String[] expected() default {};

  /** Selects a 1-based occurrence when this Step method appears more than once in one AC. */
  int onCall() default 0;

  @Retention(RetentionPolicy.RUNTIME)
  @Target(ElementType.METHOD)
  @interface List {
    Operation[] value();
  }
}

package io.github.samzhu.topplecat.junit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Declares an executable comparison against an operation's observed projection. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
@Repeatable(OperationCheck.List.class)
public @interface OperationCheck {
  String operation();

  String field() default "";

  Operator operator();

  String otherOperation() default "";

  String otherField() default "";

  String otherInput() default "";

  String pattern() default "";

  String patternInput() default "";

  int flags() default 0;

  boolean negated() default false;

  int onCall() default 0;

  enum Operator {
    EQUAL,
    NON_BLANK,
    MATCHES,
    FIND,
    LOOKING_AT
  }

  @Retention(RetentionPolicy.RUNTIME)
  @Target(ElementType.METHOD)
  @interface List {
    OperationCheck[] value();
  }
}

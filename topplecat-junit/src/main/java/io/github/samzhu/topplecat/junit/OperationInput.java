package io.github.samzhu.topplecat.junit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Binds a Step parameter to a named operation input location. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PARAMETER)
@Repeatable(OperationInput.List.class)
public @interface OperationInput {
  String name();

  In in();

  String operation() default "";

  int onCall() default 0;

  enum In {
    FORM,
    QUERY,
    HEADER,
    BODY,
    PATH,
    ARGUMENT
  }

  @Retention(RetentionPolicy.RUNTIME)
  @Target(ElementType.PARAMETER)
  @interface List {
    OperationInput[] value();
  }
}

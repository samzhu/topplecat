# Cart order acceptance rules

This synthetic draft illustrates the business rules before Java authoring.
The sample runs the corresponding Java Acceptance Methods and Typed Case Rows.

## SAVE100 reduces the order subtotal

An order with the SAVE100 coupon receives the stated discount.

Acceptance condition `AC-CART-COUPON`.

## Orders without a coupon keep their subtotal

An order without a coupon keeps its original subtotal.

Acceptance condition `AC-CART-NO-COUPON`.

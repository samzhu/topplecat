# Authoring format

## Acceptance binding

Put public acceptance source under `src/test/java`. Bind each AC in the
human-selected delivery scope to exactly one public Acceptance Method with a
literal `AC-...` ID. For class-based delivery, the declaring class's exact
binary name selects its ACs. With no selection, every bound AC is in scope.

```java
@ToppleAcceptanceTest("AC-CHECKOUT-001")
@DisplayName("Create an order from an accepted cart")
void createsOrder(ToppleCase c, ToppleScenario scenario, CheckoutStage checkout) {
    scenario.given(checkout).an_accepted_cart(c.input("cart", Cart.class));
    scenario.when(checkout).creates_the_order();
    scenario.then(checkout).receipt_matches(c);
}
```

Keep the acceptance method as short Scenario orchestration. Its parameters are
`ToppleCase`, exactly one non-generic `ToppleScenario`, then one or more
distinct concrete, non-private, non-final `ToppleStage` types with accessible
no-argument constructors. A nested Stage is static. The same fresh proxy
carries ordinary per-row state across its selected Given, When, Then, and And
calls.

Each statement must be a direct
`scenario.given|when|then|and(stage).step(...)` call. Put setup, service calls,
branching, and assertions inside Step methods declared directly on that
concrete Stage. A selected Step is a non-private, non-static, non-final `void`
method. Use `step().attach(...)` only for an attachment belonging to the
active compiled Step.

Use stable, business-readable method names and give every selected acceptance
method a `@DisplayName` that states what the Reviewer is checking. Give every
selected Step an `@As` sentence that states its
business-visible state, action, or observable result. Do not merely replace
underscores in a Java method name or expose placeholders such as `<scenario>`,
Java types, signatures, or technical parameter names as Reviewer prose. Use
named `@As` placeholders only when a case value makes the sentence more
specific without exposing implementation structure.

`@DisplayName` and `@As` are human-authored display prose. Keep the chosen text
exact, including Traditional Chinese and named `@As` placeholders: ToppleCat
preserves it through the compiler contract and Reviewer reports. Do not
translate it or create a second language field. Reviewer HTML presentation may
be chosen per invocation with `--language en` or `--language zh-TW`; that
localizes only ToppleCat-owned report prose, not authored values or canonical
machine outcomes.

## BDD acceptance scenarios

Start with a human-confirmed behavior and stable AC ID. Preserve approved
Scenario wording. Use class Javadoc for feature purpose, shared prerequisites,
and references. Use method Javadoc for the reason behind an individual Scenario
or a clearly labelled reference example. Put each runnable input and expected
result in its Typed Case Row. Express what the test checks in its Step sentences
and Java assertions.

- **Given** states the business precondition, such as an unauthenticated caller
  or an existing order.
- **When** names the action. Include the API method, path or operation, and only
  the inputs and headers that affect the outcome.
- **Then** states the expected HTTP status and response checks. Specify whether
  a field must exist, have a given type, or equal a given value. For a protocol
  with a response-level error, check it separately from the HTTP status.
- **And** states an additional observable outcome. When the AC covers persisted
  state, read back the record after the request using its returned ID or business
  key. Check the stated values or absence in a separate Step.

For an unauthenticated `GET /api/me`, the approved rule might require status
`401` and the presence of `title`, `status`, `detail`, `instance`, and `code`.
For those checks, use `c.verify(...)` on the actual status and presence checks
derived from the response. Allow extra fields unless the confirmed rule limits
the field set. Keep illustrative strings in a labelled Javadoc example. For
order creation, add a database readback Step if the approved rule requires
that the persisted order has status `CREATED`.

## Annotations and Javadoc

| Where | What to write | How ToppleCat uses it |
| --- | --- | --- |
| Acceptance Method | `@ToppleAcceptanceTest("AC-…")` with a literal approved ID | Joins the method to its Typed Case Rows and Properties. The Given/When/Then calls define the Step order. |
| Test class and Acceptance Method | JUnit `@DisplayName` | Supplies the page or AC title. Without the annotation, ToppleCat uses the simple class name or a title derived from the method name. `--test-class` uses the full binary class name. |
| Stage method | `@As("Prepare a cart")` | Supplies the Step sentence. Named placeholders such as `{cart.subtotal}` refer to a Step parameter or its property. The Java method still performs the action or assertion. |
| Optional Property method | `@ToppleProperty("AC-…")` and a readable `@DisplayName` | Binds a separately executed invariant to the same AC. |
| Class Javadoc | Purpose, scope, and shared prerequisites | Appears once at the top of the class page. |
| Acceptance Method Javadoc | Scenario rationale and clearly labelled examples | Appears alongside that method's Steps and cases. |

Use ordinary `/** ... */` Javadoc immediately before the declaration and its
annotations. Use `{@code ...}` for inline identifiers, `<pre>{@code ...}</pre>`
for example code, and paragraphs, lists, tables, or safe links as needed.
Ordinary `//` or `/* ... */` comments stay with the source. Put expected values
in Typed Case Rows and enforce them in executable Step code. Review displays
Javadoc as context and uses the checked Java bindings for the executable material.

## Complete checkout example

The confirmed behavior is that SAVE100 deducts 100 from an eligible cart. This
example uses the sample project's `Cart`, `OrderService`, and `OrderReceipt`.
In an adopting project, replace those types and the service call with the
project's own public API. Write the test in `src/test/java/sample/cartorders/CouponAcceptanceTest.java`.

```java
package sample.cartorders;

import io.github.samzhu.topplecat.junit.As;
import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
import io.github.samzhu.topplecat.junit.ToppleCase;
import io.github.samzhu.topplecat.junit.ToppleScenario;
import io.github.samzhu.topplecat.junit.ToppleStage;
import org.junit.jupiter.api.DisplayName;

/** Reviews coupon behavior at checkout. Each cart contains at least one item. */
@DisplayName("Checkout discounts")
class CouponAcceptanceTest {
  /**
   * Checks the discount shown on the receipt for an eligible cart.
   *
   * <p>Illustrative receipt for a subtotal of 750:
   * <pre>{@code {"discount": 100, "discountedSubtotal": 650}}</pre>
   */
  @ToppleAcceptanceTest("AC-CART-COUPON")
  @DisplayName("SAVE100 reduces the order subtotal by 100")
  void appliesCoupon(ToppleCase c, ToppleScenario scenario, CouponStage checkout) {
    scenario.given(checkout).prepareCart(c.input("cart", Cart.class));
    scenario.when(checkout).checkOut();
    scenario.then(checkout).checkReceipt(c);
  }

  static class CouponStage extends ToppleStage {
    private final OrderService orders = new OrderService();
    private Cart cart;
    private OrderReceipt receipt;

    @As("Prepare a cart with subtotal {cart.subtotal}")
    void prepareCart(Cart cart) {
      this.cart = cart;
    }

    @As("Check out the cart")
    void checkOut() {
      receipt = orders.createOrder(cart);
    }

    @As("Compare the discount and discounted subtotal on the receipt")
    void checkReceipt(ToppleCase c) {
      c.verify("receipt", receipt);
    }
  }
}
```

Put the runnable public example in `src/test/resources/topplecat/cases/coupon.yml`.

```yaml
- caseId: coupon-public-500
  acId: AC-CART-COUPON
  inputs:
    cart:
      customerId: customer-1
      lines: [{sku: BOOK, quantity: 2, unitPrice: 250}]
      subtotal: 500
      coupon: SAVE100
  expected:
    receipt: {discount: 100, discountedSubtotal: 400}
```

The runnable case uses 500 and expects 400 after the discount. The 750 in the
Javadoc is a reference example displayed by Review. For an independent reviewer
case, use the same AC ID and schema under `src/hiddenTest/resources/topplecat/cases/`.
For example, a reviewer might use an eligible cart with a subtotal of 800 and
assert a receipt with a discount of 100 and a discounted subtotal of 700.
Keep that case out of the Implementation Agent's handoff.

The [report commands](reports.md#prepare-commands) explain Check, Review, Seal,
and Verify. For this example, the class selector is
`sample.cartorders.CouponAcceptanceTest`.

## Typed case rows

Put public JSON or YAML rows under
`src/test/resources/topplecat/cases/`. Put reviewer-only rows under
`src/hiddenTest/resources/topplecat/cases/`.

Every row contains exactly:

```yaml
- caseId: checkout-public-card
  acId: AC-CHECKOUT-001
  inputs:
    cart: {items: [{sku: BOOK, quantity: 1, unitPrice: 250}]}
  expected:
    receipt: {accepted: true, total: 250}
```

Use `c.input(...)` for typed inputs. Use `c.verify("receipt", actual)` to compare
and consume each top-level expected value. Reading `c.expected(...)` without an
assertion does not satisfy expected consumption.

Prefer one `c.verify("receipt", projection)` for a complete observable result.
When several independent top-level expected values are necessary, put their
`verify` calls in JUnit `assertAll` so each receives an assertion opportunity.
A mismatching `verify` remains `ASSERTED`; a later call that never runs remains
`UNTOUCHED`. ToppleCat has no `verifyAll` API.

A reviewer row reuses an existing public AC and exercises a different value,
boundary, or rule combination. It never creates a rule absent from the public
Spec.

## Transfer a supplied Spec draft to Java

Read the human-provided draft as prose. Keep its approved rule meaning and
AC IDs. Confirm ambiguous outcomes and proposed IDs with the human before
binding them. Put feature purpose, shared prerequisites, and references in
class Javadoc. Use the optional class-level JUnit `@DisplayName` to title
the Spec Review page. Put Scenario rationale and labeled illustrative
examples in method Javadoc. Give each checked input and expected result a
Typed Case Row and a Java assertion. Pass the Java selection to Gradle.

## Property declarations

Put optional Properties under `src/test` and tie each one to an existing AC:

```java
@ToppleProperty("AC-CHECKOUT-001")
@DisplayName("合法購物車的應付金額不得小於 0")
void payableTotalNeverBecomesNegative(PropertyTrials trials) {
    trials.forAll(Generators.integers(0, 10_000))
        .check(total -> assertTrue(checkout.payable(total) >= 0));
}
```

Give each Property a business-readable JUnit `@DisplayName`. State both:

- the generated input or repeated situation, such as legal carts or replaying
  one checkout request with the same idempotency key; and
- the invariant checked for every completed trial, such as a non-negative
  payable total or no second payment and order.

Use the Spec's business language. Do not use only a Java method name, a generic
title such as `checkout property`, generator terminology, or a configured trial
count. The title describes what is checked; Current-run Evidence supplies how
many trials actually completed. Keep one invariant per Property. Good titles
include `合法購物車的應付金額不得小於 0` and
`相同結帳識別碼重送時不得重複付款或建立第二張訂單`.

The method returns `void`, receives exactly one `PropertyTrials`, and calls one
`forAll(...).check(...)`. `tries` must be between 1 and 100,000; discard and
shrink limits are non-negative. The defaults are 200 tries, 1,000 discards, and
500 shrink steps.

Built-in generators cover booleans, bounded integers, longs and decimals,
ordered values and enums, explicit-alphabet strings, lists, optionals, `oneOf`,
`map`, `filter`, and two- or three-input `combine`. Use `classify` and
`requireCoverage` for a named business boundary. Recursive generators,
`flatMap`, custom engines, and custom shrinkers are outside the supported API.

A Property states a recorded invariant. Generated trials are Current-run
Evidence, not Typed Case Rows. ToppleCat preserves the supplied `@DisplayName`
as its Reviewer-facing title so the report can combine that authored meaning
with runtime counts without inferring business meaning from generator code.
Every discarded generator input is retained as canonical JSON Property evidence
with a neutral explanation and may be paginated in the Verification Report; it
does not become a case row or a new rule.

# Authoring format

## Trace the feature flow

Start with the goal, who can act, and what the user can observe. For example,
if a user edits their contact email and signs in again, which email should
they see? Can the external provider change it? Trace the answer before
writing a test.

1. Read the supplied Spec, project glossary, relevant decisions and existing
   contracts. Follow the action from the UI or public caller through access
   checks, external calls, writes and downstream readers. Compare other entry
   points that perform the same operation. Keep today's behavior distinct
   from the approved change.
2. Reuse decisions the owner has already made. If evidence conflicts or a
   decision affects existing records, access or callers, explain one concrete
   consequence and a recommendation in chat. Ask only for the missing decision.
   Continue independent confirmed work while that branch is unresolved.
3. For a discussion, return the findings and questions. For a requested draft,
   follow the project's format, terminology and document location. Keep
   alternatives and unanswered questions in the discussion unless requested
   in the draft. Label confirmed but untested branches explicitly.
4. When asked to bind the rules, put shared context and the flow in class
   Javadoc, individual rationale in method Javadoc, and runnable examples in
   typed rows. Avoid a second hand-maintained copy of the generated report.

### Describe each public operation

Identify the actor, permission scope and resource key. Explain which values
the caller supplies, which the service derives and which system owns each
identifier. Show sanitized requests, responses and errors consistent with
the agreed schema. Distinguish omission, explicit null, empty values,
defaults and units at the API boundary. Database constraints alone cannot
establish what a caller may omit.

For a denial, keep all other inputs valid so the example isolates the reason
for refusal. For example, a GraphQL mutation might return HTTP 200 for both
an accepted edit and a permission error. Check the transport status and the
agreed response fields independently. If the rule requires no writes, compare
the record before and after the rejected operation. Use only confirmed
branches and [document the source of external values](#document-external-data-and-flow).

## Acceptance binding

Put public acceptance source under `src/test/java`. Bind each AC in the
human-selected delivery scope to exactly one public Acceptance Method with a
literal `AC-...` ID. For class-based delivery, the declaring class's exact
binary name selects its ACs. With no selection, every bound AC is in scope.

```java
@ToppleAcceptanceTest("AC-CHECKOUT-001")
@DisplayName("Create an order from an accepted cart")
public void createsOrder(ToppleCase c, ToppleScenario scenario, CheckoutStage checkout) {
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

## Scenario reading order

Choose a sequence that answers the reader's questions. Keep close alternatives
together and change one relevant condition at a time. These fictional examples
illustrate different choices of order. They add no requirements to a Spec.

| Reader's question | What to hold fixed | What to compare |
| --- | --- | --- |
| Can I edit this document? | Document and proposed edit | Signed out, signed in with read access, allowed to edit. Explain each refusal and what changes on success. |
| Will the draft survive? | Draft identity | Start empty, save and reopen, then edit and reopen. Identify the version visible at each point. |
| When is delivery free? | Delivery method and units | For a confirmed inclusive threshold of 500, compare 499, 500 and 501. The middle case catches an exclusive comparison. |
| How can I resume an upload? | File and upload identity | Begin at interruption, find the last confirmed chunk, resume and check the completed file. |

For the threshold example, **Given** a basket worth 500 and an eligible
delivery method, **When** the shopper requests a quote, **Then** the fee
is zero. If the fee below 500 is unknown, leave that amount undecided.
Do not invent a fee to fill a table.

Each row prepares its own starting state. Reading order must never create a
dependency on another test. Preserve approved wording and AC IDs. If the
report order differs from the story, add a short reading guide with method
links in class Javadoc. Read only the headings and first sentences in the
[offline Spec Review](reports.md#inspect-the-offline-spec-review). Can the
Reviewer tell what changed, why it matters and how to observe the result?

## BDD acceptance scenarios

Start with a human-confirmed behavior and stable AC ID. Preserve approved
Scenario wording. Use class Javadoc for feature purpose, shared prerequisites,
and references. Use method Javadoc for the reason behind an individual Scenario
or a clearly labelled reference example. Put each runnable input and expected
result in its Typed Case Row. Express what the test checks in its Step sentences
and Java assertions.

- **Given** states the business precondition, such as an unauthenticated caller
  or an existing order.
- **When** names the public action. For an API, include the method, path or
  operation and only the inputs and headers that affect the outcome.
- **Then** states the observable result in the user's channel, such as file
  contents for an export. For HTTP, check status and response-level errors
  separately. Specify field presence, type or exact value as required.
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

## Document external data and flow

When an expected value depends on an external service, find applicable provider
documentation or sanitized records before drafting the expectation. Cite the
source or record in class Javadoc and state the applicable version,
environment or scope. Exclude credentials and identifying examples.
Label each statement as a provider guarantee, an observation, an internal
transformation, a synthetic example, or unknown. A value in a local response
may come from a fallback. Check the provider contract before claiming the
provider guarantees that value.

Before binding affected Acceptance Conditions, use the flow confirmed by
the human who owns the Spec. Record who owns each action, the branches,
identifier mapping, writes, failure effects, and downstream use. Keep unresolved
decisions in the discussion and mark gaps in executable coverage.
Link a branch to an AC only when that confirmed rule has an executable
Acceptance Method. Do not invent ACs, infer provider guarantees, or present
Javadoc as a passed check.

## Table design checklist

Walk through first use, edits, repeat use and rejected operations as applicable.
For each field, identify its source, initial value, permitted writers, update
and preservation rules, and which value consumers see. Confirm whether earlier
values must remain available before assuming only the latest value is stored.

- Compare the approved model with migrations and column comments. Use one
  [structured declaration](#structured-model-documentation) per table and one
  column per physical field, including audit fields when present. Preserve
  actual names, nullability, lengths, precision and generation rules. Use the project's
  key strategy. Do not add generated IDs or audit columns by convention alone.
- Distinguish an unspecified default from an explicit SQL `DEFAULT NULL`.
  Omit `defaultValue` for the former and use `defaultValue = "NULL"` for
  the latter. Keep SQL examples illustrative. Avoid duplicating the full
  declared schema in a `CREATE TABLE` block.
- Keep keys on the table that declares them. A foreign key belongs to the
  referencing table. Preserve composite column order. Never infer
  relationship cardinality from a name. Reuse confirmed decisions. If
  unclear, ask whether one account may have several external identities
  and whether a link is required.
- If several identities are allowed, two distinct identities may share an
  account. If only one is allowed, confirm the uniqueness constraint and
  how a second link should be handled. Uniqueness of `(issuer, subject)`
  alone says nothing about the number of identities per account.

## Data examples and readback checks

Use distinct values when a wrong source or accidental overwrite could pass
unnoticed. Suppose a user changed the account email after first sign-in and
the approved rule preserves that edit.

- **Given** the stored contact is `edited@example.invalid` and the provider
  supplies `original@example.invalid` for the same identity.
- **When** the user signs in again.
- **Then** the response shows `edited@example.invalid`.
- **And** a fresh lookup by account ID returns `edited@example.invalid`
  and the original identity binding.

Represent the starting record and provider response in `inputs`. Keep the
two expected projections in `expected.response` and `expected.stored`.
Use separate Java Steps with `c.verify("response", response)` and
`c.verify("stored", readback)`. Read state through an independent lookup.
Reusing the response for both checks would miss a failed write. In a
standalone teaching example a synthetic store can demonstrate the lookup.
Adopting projects choose their storage technology and access style, or use no
database. ToppleCat prescribes none; it runs Java/JUnit checks and compares
values with the authored expectations. When a confirmed AC requires
persistence, add a separate observation through the project's chosen access
point.

## Structured model documentation

For the 0.5.0 development API's annotation signatures, required values,
defaults, legal combinations, and report behavior, see the
[0.5.0 Java API reference](java-api.md).
For a definition shared by several Acceptance Classes or for generated table
sources, use [Share table definitions and capture a schema](schema-capture.md).
Keep the reference as the canonical API definition; this section explains how
to apply the declarations to an authored data model.

For example, a confirmed sign-in model stores an account and its external
identities. Put the following declarations above the acceptance class,
after its `///` comment. Import `SpecTable`, `SpecColumn` and `SpecConstraint`
from `io.github.samzhu.topplecat.junit`. Only the table annotation repeats.
Use the actual project schema. This synthetic example declares two tables.

```java
@SpecTable(name = "user_account", title = "User account",
    columns = {
        @SpecColumn(name = "user_id", type = "VARCHAR(64)", nullable = false,
            description = "Account ID", rule = "Assigned once"),
        @SpecColumn(name = "email", type = "VARCHAR(254)", nullable = true,
            description = "Contact email", rule = "Preserve on repeat sign-in"),
        @SpecColumn(name = "created_at", type = "TIMESTAMPTZ", nullable = false,
            description = "Creation time", defaultValue = "CURRENT_TIMESTAMP")
    },
    constraints = {
        @SpecConstraint(name = "pk_account", kind = SpecConstraint.Kind.PRIMARY_KEY,
            columns = {"user_id"})
    })
@SpecTable(name = "user_oauth_identity", title = "External identity",
    columns = {
        @SpecColumn(name = "user_id", type = "VARCHAR(64)", nullable = false,
            description = "Linked account"),
        @SpecColumn(name = "issuer", type = "VARCHAR(255)", nullable = false,
            description = "Identity provider"),
        @SpecColumn(name = "subject", type = "VARCHAR(255)", nullable = false,
            description = "Identifier within that provider")
    },
    constraints = {
        @SpecConstraint(name = "fk_identity_account", kind = SpecConstraint.Kind.FOREIGN_KEY,
            columns = {"user_id"}, referencedTable = "user_account",
            referencedColumns = {"user_id"}),
        @SpecConstraint(name = "uk_identity_subject", kind = SpecConstraint.Kind.UNIQUE,
            columns = {"issuer", "subject"})
    })
```

When migrating handwritten HTML, map each dictionary row to one column and
each key to one named constraint on its owning table. Preserve declaration
order and pair foreign-key columns with their targets in order. Confirm
unknown required fields such as `nullable`. Omit unspecified optional rules
and defaults. Fix duplicate names and missing local columns in Java at the
reported location. Never patch generated HTML. An annotation documents the
model. To check a write, read it back in a Step and compare it to the row.

## Repeat sign-in example

The [Spring Boot cart-orders sample](https://github.com/samzhu/topplecat/tree/main/samples/spring-boot-cart-orders)
shows acceptance tests in a Spring Boot project. The
[synthetic sign-in walkthrough](https://github.com/samzhu/topplecat/tree/main/docs/examples/spec-review-reading)
shows a Java contract and its rendered Review. Read its
[Java Acceptance Methods](https://github.com/samzhu/topplecat/blob/main/docs/examples/spec-review-reading/src/test/java/example/signin/SignInAcceptanceTest.java)
and [YAML Typed Case Rows](https://github.com/samzhu/topplecat/blob/main/docs/examples/spec-review-reading/src/test/resources/topplecat/cases/sign-in.yml).

For the `repeat-synthetic-sign-in-keeps-edited-email` row, the response
contains `new@example.invalid`. The separate stored-state expectation keeps
that value on the account, leaves the identity email null, and expects one
account and one identity row. The Java method checks the response, then reads
the synthetic store independently. Its selected Steps and their `@As` labels
project to the Scenario. Review projects the YAML row to Examples.

From the repository root, generate the offline Review with:

```bash
./gradlew -p docs/examples/spec-review-reading toppleCatReview --language zh-TW
```

Open `docs/examples/spec-review-reading/build/topplecat/reports/review/index.html`.
The full Review bundle works offline. For a standalone installation, use the
example below.

## Annotations and Javadoc

| Where | What to write | How ToppleCat uses it |
| --- | --- | --- |
| Acceptance Method | `@ToppleAcceptanceTest("AC-…")` with a literal approved ID | Joins the method to its Typed Case Rows and Properties. The Given/When/Then calls define the Step order. |
| Test class and Acceptance Method | JUnit `@DisplayName` | Supplies the page or AC title. Without the annotation, ToppleCat uses the simple class name or a title derived from the method name. `--test-class` uses the full binary class name. |
| Stage method | `@As("Prepare a cart")` | Supplies the Step sentence. Named placeholders such as `{cart.subtotal}` refer to a Step parameter or its property. The Java method still performs the action or assertion. |
| Optional Property method | `@ToppleProperty("AC-…")` and a readable `@DisplayName` | Binds a separately executed invariant to the same AC. |
| Class Javadoc | Purpose, scope, and shared prerequisites | Appears once at the top of the class page. |
| Acceptance Method Javadoc | Scenario rationale and clearly labelled examples | Appears alongside that method's Steps and cases. |

Write `///` Markdown immediately above the annotations. Use headings, lists
and fenced SQL or JSON for illustrative material. A resolved same-class
`{@link #appliesCoupon}` points to the corresponding AC. Ambiguous, missing
and cross-class references stay text. Mark uncovered branches as untested.
Existing traditional Javadoc remains readable. Ordinary comments are source
only. Do not hand-code layout, HTML tables, scripts or a second executable DSL.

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

/// ## Checkout
///
/// Each cart contains at least one item.
/// See {@link #appliesCoupon} for the SAVE100 rule.
@DisplayName("Checkout discounts")
class CouponAcceptanceTest {
  /// Check the discount and discounted subtotal on the returned receipt.
  ///
  /// Illustrative receipt for a subtotal of 750:
  /// ```json
  /// {"discount": 100, "discountedSubtotal": 650}
  /// ```
  @ToppleAcceptanceTest("AC-CART-COUPON")
  @DisplayName("SAVE100 reduces the order subtotal by 100")
  public void appliesCoupon(ToppleCase c, ToppleScenario scenario, CouponStage checkout) {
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

Trace `inputs.cart` through `c.input("cart", Cart.class)` to the Given Step.
The When Step calls the service. The Then Step supplies its actual return
value to `c.verify("receipt", receipt)`, which consumes `expected.receipt`.
To add a second example of the same rule, append a row with a new `caseId`
and the same `acId`. Keep one method. Review generates both Examples rows.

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
AC IDs. Resolve ambiguous outcomes and proposed IDs with the owner in chat
before recording them. Put feature purpose, shared prerequisites, and references in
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

# Authoring contracts

ToppleCat 0.5.0 uses JDK 25 for the Gradle daemon and compiles
ToppleCat to Java 25. The adopting project's acceptance source also uses
`--release 25`. The contract compiler uses the daemon's JDK 25 system compiler.

This guide is also available as the [official English technical documentation](https://topplecat.samzhu.dev/docs/authoring-contracts/)
and [Traditional Chinese documentation](https://topplecat.samzhu.dev/docs/zh-TW/authoring-contracts/).

## Acceptance methods and typed rows

Bind each AC to exactly one literal public `@ToppleAcceptanceTest("AC-...")`
method. Give it a business-readable JUnit `@DisplayName` that says what a
reviewer is checking.
The method is a small Scenario orchestration, not a home for setup, assertions,
or business calls.

`@DisplayName` is authored business prose, not ToppleCat interface copy. It
may use Traditional Chinese or other Unicode text and is preserved exactly in
the compiler descriptor, contract, runtime narrative, JSON projection, and
Reviewer HTML. The same rule applies to the recommended JUnit `@DisplayName` on a
`@ToppleProperty`: it is the Property title, never text to be translated.

```java
@ToppleAcceptanceTest("AC-CART-COUPON")
@DisplayName("SAVE100 reduces the order subtotal")
void appliesCoupon(ToppleCase c, ToppleScenario scenario, CouponStage coupon) {
    scenario.given(coupon).a_payable_cart(c.input("cart", Cart.class));
    scenario.when(coupon).checks_out();
    scenario.then(coupon).receipt_shows_discount_and_discounted_subtotal(c);
}
```

`ToppleCase` is first, followed by exactly one non-generic `ToppleScenario`,
then one or more distinct concrete `ToppleStage` parameters. A Stage must be
non-final, proxyable, and have an accessible no-argument constructor.
ToppleCat creates a fresh proxy for each typed row; the same proxy holds
ordinary business state across its Given, When, Then, and And calls.

Each statement is exactly `scenario.given|when|then|and(stage).step(...)`.
The compiler owns phase order, Stage selection, overload identity, and rendered
Step. Put setup, service calls, branching, and assertions inside ordinary Stage
methods. Give business-visible methods `@As` sentences. `step().attach(...)` is available
only while a selected Step runs and cannot rename or otherwise edit the
compiler-described Step.

`@As` is also authored prose and survives unchanged. A named placeholder such
as `@As("準備可結帳的購物車 {cart.customerId}")` is resolved by the compiler to
the recorded argument binding; choosing a Traditional Chinese Reviewer report
only changes the surrounding ToppleCat presentation and its Given/When/Then
labels, never the Step sentence, placeholder, underlying phase, or Step order.

The [JUnit cart-orders learning project](../../samples/junit-cart-orders/) is
an optional, runnable copy of this SDK pattern. It consumes the locally published
0.5.0 artifact (Maven Central publication is a separate maintainer action) and provides five clearly labelled synthetic
lessons. Each route leaves its local HTML Verification Report under
`build/topplecat/demo-reports/` for inspection; readers do not need to run it
to author their own contract.

Public rows are JSON or YAML under `src/test/resources/topplecat/cases/`.
Reviewer-owned rows use the same schema under
`src/hiddenTest/resources/topplecat/cases/`:

```yaml
- caseId: order-public-example
  acId: AC-ORDER-CREATE
  inputs:
    request: {items: [{sku: example-sku, quantity: 1}]}
  expected:
    response: {accepted: true}
```

A row has exactly `caseId`, `acId`, `inputs`, and `expected`. A hidden row must
target an existing public AC; it adds a reviewer-chosen example, not a new rule.

## Expected values

Every top-level `expected` key begins `UNTOUCHED`.

| Action | Result |
| --- | --- |
| `c.verify("response", actual)` | Deep comparison and `ASSERTED`. |
| `c.expected("response", Response.class)` | Deserialization and `READ`. |
| no access | `UNTOUCHED`. |

Only `ASSERTED` fulfils the obligation while expected-consumption enforcement is
enabled. JSON numeric equality is mathematical: `200`, `200.0`, and `200.00`
compare equal. Use a string or another explicit field when presentation scale
is itself a rule.

Prefer projecting a complete receipt into one top-level expected value and
verifying it once, for example `c.verify("receipt", receipt)`. That records one
complete observable result and avoids a partial chain of assertions. When
separate top-level values are genuinely needed, give each one a chance to run:

```java
assertAll(
    () -> c.verify("subtotal", receipt.subtotal()),
    () -> c.verify("total", receipt.total()));
```

`verify()` marks the key `ASSERTED` before comparing it. Therefore a mismatched
first value is truthfully `ASSERTED`, while a later `verify()` never reached
because that assertion threw remains `UNTOUCHED`. An Expected Consumption
failure beside a JUnit failure is not necessarily duplicate reporting: it can
show exactly which later declared values did not receive a verification
attempt. ToppleCat does not provide a `verifyAll` API.

## Property-Based Testing

Use `@ToppleProperty` for a human-approved invariant that examples alone do
not exercise broadly. It is supplementary and has an independent gate; it
cannot create rows, consume expected values, or improve mutation results.

```java
@ToppleProperty("AC-ORDER-CREATE")
@DisplayName("Reordering lines preserves the order total")
void lineOrderDoesNotChangeTotal(PropertyTrials trials) {
    trials.forAll(Generators.lists(Generators.integers(0, 10), 0, 8))
        .check(lines -> assertEquals(total(lines), total(reversed(lines))));
}
```

The method returns `void`, receives exactly one `PropertyTrials`, uses 1 to
100,000 tries and non-negative discard/shrink limits, and calls
`forAll(...).check(...)` once. Built-ins cover bounded scalar values, ordered
values and enums, explicit-alphabet strings, lists, optionals, `oneOf`, `map`,
`filter`, and two/three-input `combine`. Recursive generation, custom engines,
`flatMap`, and custom shrinkers are unsupported.

`@ToppleProperty` defaults to 200 tries, 1,000 discards, and 500 shrink steps.
Authors may set `tries` from 1 through 100,000 and non-negative `maxDiscards`
and `maxShrinks` values on the annotation.

Use `classify` and `requireCoverage` for a named business boundary. An unmet
coverage requirement, exhausted filter, malformed generator, or unstable replay
makes evidence `INCOMPLETE`. Generated trial values are current-run evidence,
not case rows; reports use generator-preserved JSON choices rather than an
arbitrary Java object's `toString()`. The `@DisplayName` must name the
generated input or situation and the invariant being checked. Every discarded
generator input is retained as JSON evidence with a neutral explanation; the
Verification Report paginates that list when it is long.

## Reviewer material and external context

Choose hidden rows from independently derived business boundaries—thresholds,
mixed carts, idempotency, conflicts, validation errors, or nested response
shape—not merely a changed visible literal. Passing hidden rows does not prove
all shortcuts are impossible; it is evidence for Hidden Tests only.

### Document a structured model

Use JDK 25 Markdown Javadoc (`///`) for narrative and Java references. Put
repeatable `@SpecTable` declarations on the acceptance class. Each table names
its `name`, `title`, ordered `columns`, and optional `constraints`.
`@SpecColumn` requires `name`, `type`, `nullable`, and `description`; `rule`,
`defaultValue`, and `generation` default to empty strings. `generation` records
identity separately from the native SQL type. Schema capture uses
`GENERATED ALWAYS AS IDENTITY` or `GENERATED BY DEFAULT AS IDENTITY` when the
source can observe that mode. `@SpecConstraint` requires `name`,
`kind`, and ordered `columns`; `referencedTable` and ordered
`referencedColumns` default to empty values. Constraint kinds are
`PRIMARY_KEY`, `UNIQUE`, and `FOREIGN_KEY`. A foreign key names its target
explicitly, including when that table is not declared on the page.

Review links only a resolved same-class `{@link #methodName}` reference to its
Acceptance Method. It preserves an unresolved reference as text. The compiler
projection keeps the raw Javadoc and adds a `ReviewDocument` with link ranges
and ordered table data. Each `Link` stores UTF-16 `[start, end)` offsets into
the raw Javadoc, the resolved `acId` (empty when unresolved), and authored
label. This metadata does not copy AC data, execute markup, or change delivery
scope.

The [synthetic offline sign-in example](../examples/spec-review-reading/README.md)
shows two model tables, a foreign key, a composite unique constraint, multiple
case rows, and illustrative SQL and JSON blocks.

### Share table definitions and refresh them

When sign-in and account settings use the same `user_account` table, define it
once and reference it from both acceptance classes. If a migration grows
`email` from `VARCHAR(120)` to `VARCHAR(254)`, refresh the table catalog with
the development database stopped, then review the generated Java diff. The
acceptance methods still need to check the API response and read back the
stored email.

Put shared definitions under the module's `src/test/java` tree and reference
them with `@SpecTables`:

```java
@SpecTables(UserAccountTable.class)
class SignInAcceptanceTest {
    // Acceptance Methods and Steps
}
```

Keep `@SpecTable` on the acceptance class for a table used by one Spec. Shared
table classes may also be handwritten. Do not edit generated classes by hand.
The annotation model cannot express every database object, so read the private
report for coverage gaps before sharing generated sources.

Run `./gradlew toppleCatSchema` for the current module or
`./gradlew :backend:toppleCatSchema` for a subproject. No schema block is needed.
The task does not run from Check, test, Review, or Verify. It looks for one
Liquibase main-resource root and declared PostgreSQL driver evidence without
resolving the project's dependencies. For Spring Boot, the default root is
`src/main/resources/db/changelog/db.changelog-master.yaml`. If both signals are
unambiguous, the plugin applies migrations in its own disposable PostgreSQL
instance. A rebuild needs a working Docker-compatible runtime. The plugin
resolves separate Testcontainers, PostgreSQL JDBC, and Liquibase dependencies
with pinned defaults through the project's configured repositories. It does not
resolve the project's test runtime, start Spring, use a project `DataSource`,
run tests, or borrow development infrastructure. If the plugin finds more
than one Liquibase entry point, name the intended module-relative file with
`rebuildSettings["changelog"]`:

```kotlin
toppleCat {
  schema {
    rebuildSettings.put("changelog", "src/main/resources/db/changelog/master.yaml")
  }
}
```

The path is relative to the module and must name an existing file. The plugin
does not resolve placeholders in the changelog path. A migration source also
needs a declared PostgreSQL JDBC driver; a test-only driver declaration does
not count. Fix these inputs before retrying the task. For container startup
problems, start Docker Desktop or the Docker-compatible daemon. Run `docker
info` if you need to check CLI connectivity. Resolve connection or permission
errors before retrying. The runtime must be able to access the pinned
PostgreSQL image.

An empty `namespaces` list discovers application namespaces after migrations.
The returned inventory excludes internal, extension-owned, and Liquibase
bookkeeping tables. The task generates all returned tables by default; set
`shareableTables` to limit generated classes. If there is no changelog and no
explicit snapshot, the task succeeds as unmanaged and does not change table
sources. For a manual offline input, set `snapshotFile`, `namespaces`, and
`shareableTables` explicitly:

```kotlin
toppleCat {
  schema {
    snapshotFile = layout.projectDirectory.file("schema/snapshot.json")
    namespaces = listOf("public")
    shareableTables = listOf("public.user_account")
    packageName = "example.schema"
  }
}
```

The private `inventory.json` and `report.md` stay under
`build/topplecat/schema/`. The task writes `report.md` for an unmanaged module,
a completed refresh, or an inventory with coverage gaps. Discovery, dependency
resolution, container startup, snapshot validation, or source generation can
fail before the task writes a report; read the Gradle diagnostic in those
cases. The task validates before replacing managed Java files, preserves
handwritten and out-of-scope files, and keeps the prior managed set if capture
fails. Inspect tracked and untracked files after a refresh. A structural
difference is for human review; it does not change a Gate verdict. The task
does not stage sources or renew a Mechanical Seal.

### Prepare Java review context

If you start from a human-supplied Spec draft, use the acceptance skill to
transfer confirmed rules and existing AC IDs. Write feature purpose, scope,
shared context, and references in class Javadoc. Write Scenario rationale and
clearly labeled reference examples in method Javadoc. Use the optional
class-level JUnit `@DisplayName` to give the class page a reader-friendly name.
Without it, the page uses the simple Java class name. The complete binary class
name selects the page. Review still shows the acceptance methods and cases when
Javadoc is absent.

Write executable checks in Stage methods and their runnable examples in
JSON/YAML Typed Case Rows. The Reviewer sees these beside Javadoc before any
test runs. A field-presence check uses Java assertions. An illustrative JSON
value belongs in the Javadoc example.

When a rule depends on an external response, find provider documentation or
sanitized records and cite the context in class Javadoc. Label guarantees,
observations, internal transformations, synthetic examples, and unknowns.
Confirm the flow's owners, branches, identifier mapping, writes, failure
effects, and downstream use with the human before binding its ACs. Keep
uncovered branches visible as documentation; only checked Acceptance Methods
and Typed Case Rows establish executable coverage.

Use one captioned table per data dictionary. Keep authored columns and named
constraints explicit, and do not duplicate a complete `CREATE TABLE` block
when captions, columns, and constraints already describe the same schema.
Label Javadoc JSON as illustrative. Put expected response and persisted values
in Typed Case Rows, then check the API response and an independent data-store
readback in separate Steps when both are part of the confirmed rule.

See the [synthetic sign-in example](../examples/spec-review-reading/README.md)
for a runnable Java and YAML contract and its offline Traditional Chinese
Spec Review.
The [Spring Boot cart-orders sample](../../samples/spring-boot-cart-orders/README.md)
uses the same acceptance contract in a Spring test context.

Run `./gradlew toppleCatCheck` to validate the contract. Run
`./gradlew toppleCatReview` for the reviewer-only index. Use
`--test-class example.CheckoutAcceptanceTest` to focus Review or Verify.
The implementation agent receives the public Java contract and rows.

Check can emit a reviewer-only Contract Quality Advisory when a hidden row has
an expected-output shape unlike every public variant, or when public and hidden
rows expose distinct nonblank literals at the same `...Id`, `...Key`, or
`...Token` expected field. This does not say the rule is wrong or incomplete;
it is a prompt to review the approved examples. The advisory contains only its
rule code, AC, expected path, and counts, and never changes the contract,
approval, or verification result.

`EXPECTED_SHAPE_VARIANT_MISSING` compares recursive expected-field paths while
ignoring object-key order, scalar values, and scalar types; arrays are terminal
fields. `EXPECTED_OPAQUE_IDENTIFIER_LITERALS` requires the same suffix-matching
path to have at least two public and two hidden non-empty string values, all
distinct. Blank, duplicate, non-string, array-content, and other field-name
candidates do not produce that advisory.

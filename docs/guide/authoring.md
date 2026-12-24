# Authoring contracts

ToppleCat 0.6.0 uses JDK 25 for the Gradle daemon and compiles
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
an optional, runnable copy of this SDK pattern. Its five synthetic lessons
use the 0.6.0 coordinates. To run them from a source checkout before
publication, use the sample's [local build instructions](../../samples/junit-cart-orders/README.md#requirements). Each route leaves its local HTML Verification Report under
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
enabled. Numeric JSON values use exact mathematical decimal equality, so `200`
equals `200.0`. The string `"200"` remains a string. ToppleCat compares the
values it receives and cannot restore precision already lost before
serialization. Use a string or another explicit field when presentation scale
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

## Declare operations and checks

Bob's form `POST` sends `username=bob` as `application/x-www-form-urlencoded`
to the authorization URL from the sign-in entry point's `Location` response
header. The POST should return `302` with the callback URL in its `Location`
header. After the callback, the application `GET /api/v1/me` carries a session
Cookie, has no username query or request body, and expects `200`. The response
`userId` and `email` are compared
with an independent account lookup keyed by the test's known issuer and
subject. An ID mismatch records unequal observed values and cannot identify
which account the application used. In this synthetic example, `acct-[a-z]+`
means `acct-` followed by one or more lowercase English letters.

The JUnit library includes the operation and check annotations. See the
[operation-check example](../examples/operation-checks/src/test/java/example/oidc/IdentityAcceptanceTest.java),
its [two synthetic case rows](../examples/operation-checks/src/test/resources/topplecat/cases/oidc.yml),
and [composite build settings](../examples/operation-checks/settings.gradle.kts).

An operation belongs to a Java Step method. `@Operation` declares its ID,
receiver, method, URI or prior operation whose `Location` supplies the URI,
content type, and whole-value expected keys. `uri` and `uriFrom` are
alternatives. Omit both URI attributes for a non-HTTP operation. Operation IDs
are unique within the AC. Use `onCall` to identify a specific one-based
occurrence when the same Step method appears more than once in a Scenario. The
default value, `0`, is for a Step method that appears once. Repeated calls need
a matching positive, one-based `onCall` on each operation and input binding. A
binding's `operation` names an operation in that selected Step occurrence. A
check's `onCall` selects the occurrence where its declaring Step runs. The
check may compare observations from earlier operations by naming them in
`operation` or `otherOperation`, as the account readback example does.

ToppleCat rejects recognized credentials in the user information, query, or
fragment of a literal HTTP or HTTPS URI and masks those values in safe text.

Bind a case input to a named operation and a location such as `FORM`, `QUERY`,
`HEADER`, `BODY`, `PATH`, or `ARGUMENT` with `@OperationInput`. Omit `operation`
only when one operation is unambiguous. In the [runnable form Step](../examples/operation-checks/src/test/java/example/oidc/IdentityAcceptanceTest.java),
`username` binds to the form body. The client posts it to the authorization URI
and checks that the response has a `Location` for the callback.

An operation describes the contract. It does not prove that the client sent a
request or used the declared transport. The project test owns that observation.
In `@As`, state only absences that the Step actually checks. An unmentioned
header remains unknown unless the test observes it.
For runtime comparisons, call `step().observe(operationId, selectedJsonProjection)`
inside the operation's active Step. Observe only the fields needed by the
checks, not an entire HTTP message.

`@OperationCheck` declares a predicate over an operation observation. A JSON
Pointer in `field` selects the value. An empty pointer selects the whole
projection. `EQUAL` can compare it with another operation field or a bound case
input. Set `otherOperation` and `otherField` for another operation field, or
`otherOperation` and `otherInput` for a bound case input. `NON_BLANK` requires a
string. A negated `EQUAL` check means the values must differ.
`MATCHES` checks the whole string, `FIND` searches for a match, and `LOOKING_AT`
checks a prefix. Use Java `Pattern` flags and `negated` to describe the Java
predicate. Use `pattern` for a literal regex or `patternInput` for a case input.
`patternInput` names a top-level `inputs` key. Repeat checks to keep each
comparison independent. The complete runnable example declares five checks on
[`verifyLoginAccountReadback`](../examples/operation-checks/src/test/java/example/oidc/IdentityAcceptanceTest.java)
and observes the profile in `getCurrentUserWithSession`.

For this synthetic login, five independent checks require a nonblank profile
ID, an ID different from the form username, a whole-string `acct-[a-z]+` match,
matching profile and account emails, and matching profile and account IDs. The
pattern is only a sample rule.

`verifyLoginAccountReadback` performs the independent account readback and
verifies the complete `accountReadback` expected key before it returns. Its
checks compare the earlier profile observation from `getCurrentUserWithSession`
with the form input and account readback. `verifySession` verifies
`apiResponse` and `profileHttp` after the HTTP Steps. A mapped key can also be
verified in a later Step of the same case, but not before its producer starts.
Whole-key verification needs no `step().observe(...)`. Predicates still need
observations for the fields they read.

Checks run automatically after the declaring Step method returns normally.
Missing observations, missing operands, invalid value types, and invalid
patterns fail safely. Negation cannot turn missing or invalid data into a pass.
The report records each predicate and its operands. A failed check fails the
owning JUnit Step and does not create a new Gate.

Keep expected status codes and literal response values in the Typed Case Row.
Verify each complete expected key with `c.verify(...)` in its producing Step
or a later Step of the same case. Operation checks do not consume expected
keys, and a checked predicate does not infer meaning from a boolean case value.

After changing executable annotations, protected acceptance Java source, case
rows, or a confirmed GraphQL query, run `./gradlew toppleCatCheck` and
`./gradlew toppleCatReview` to rebuild and inspect the contract. The Reviewer
must review an intentional contract or query change before
`./gradlew toppleCatReseal`. Use
`./gradlew toppleCatSeal` for the initial Seal. Old generated data and seals
are not supported by this format. Changing only API description text in
OpenAPI annotations or the GraphQL schema does not change the contract or
require a new Seal.

## Reuse API descriptions in BDD reports

Review lets a reader follow each operation, its declared inputs, each case's
expected result, and sourced API text without opening Java source. The
[synthetic API descriptions example](../examples/api-descriptions/README.md)
shows REST and GraphQL cases. Review still creates one page per acceptance
class. The same URL can therefore appear on different class pages, with text
matched independently for each selected operation.

### OpenAPI and Spring MVC matches

Suppose Spring registers the controller path `/api/v1/me` under `/tenant`.
Declare `GET /tenant/api/v1/me` as the client uses it. Keep the username on
the login POST. Before login the GET can expect 401, and with a session the
same GET can expect 200. Both reads can share one OpenAPI summary. If the
Step already says the same thing, the report shows the authored sentence
once, even if only the final period or `。` differs.

Spec Review reads compiled main classes without starting Spring. During
Verify, a public test using Spring Test's default listeners can also supply
the registered route from its already loaded MVC context. This can identify
a prefixed route that Review could not match. Keep the actual URI in the
test. No extra task, springdoc endpoint, listener configuration or HTTP
interceptor is required. If the registry is unavailable, static matching
still works for controllers. An external form keeps the test's own operation
and input declarations.

For example, before implementing `POST /api/v1/workspaces`, run the usual
`./gradlew toppleCatReview` once the project's Spring MVC interface and
DTOs compile. The report can already explain the `X-Locale` header, JSON
`name` and expected `role`. It names the declaration, such as
`WorkspaceApi#add`, once by the operation. Check that this is the intended
service. A matching path alone cannot confirm ownership or registration.
Keep `role = MANAGER` in the case and compare the actual JSON key in Java.

The project owns generation. Generated classes must be part of this
module's compiled main output. Review does not generate Java, parse raw
OpenAPI files or read other modules' JARs for these descriptions. An
existing compile dependency may run the project's own generator.

Only Review can use a standalone public top-level interface. It needs a
direct Swagger `@Operation` and a single, explicit Spring MVC method and
path. Declare a single request format on a POST. If the method declares
response formats, this fallback accepts JSON alone. Multiple Spring
mappings on one method, competing HTTP service declarations, inherited
methods and conditional routes are excluded.
A controller candidate always takes precedence, even if its descriptions
are missing or conflicting. Adding the controller alone requires no change
to the acceptance test or case data.

The plugin checks these conditions before adding a REST description.

- The operation uses a static `GET` or `POST` URI, and its method, full path,
  and declared content type match one Spring MVC route. A registered prefix
  can extend the compiled path only when the exact controller method matches.
  With overlapping patterns or conflicting registrations, omit the summary.
- For an unambiguous direct controller interface, match its mapped method by
  name and JVM descriptor to read interface text. Spring registration identity
  remains the concrete handler method. The interface supplies the operation
  summary and declared header text. The request or response DTO supplies field
  text.
- If a class has `@OpenAPIDefinition(info = @Info(title = ...))`, the title
  matches the operation's `target`. Without a title, the module must have one
  candidate route and one target for that route. Multiple candidates,
  services, conditional routes, hidden routes, or dynamic URIs are omitted.
- Swagger `@Operation.summary` supplies the route summary. A matching `HEADER`,
  a `QUERY` on `GET`, or `FORM` binding can use explicit Swagger `@Parameter` or
  `@Schema` text. Request and response descriptions can come from direct
  record components or plain public bean getters with a corresponding request
  setter. The supported response type is a simple class or record `T`, or
  `ResponseEntity<T>`, including a record declared inside the controller.
  A wildcard like `ResponseEntity<? super Profile>` does not identify one
  concrete response type.
- A request `BODY` binding can match a direct property on the unique
  `@RequestBody` type. Accept one clear property identity with explicit text.
  Same-name `@JsonProperty` and non-renaming validation annotations such as
  `@Valid` and `@NotNull` are allowed. Renamed, ignored, hidden, conflicting,
  unknown, or ambiguous serialization metadata suppresses the affected text.
  Interface mappings and parameter metadata repeated or overridden on the
  implementation are skipped. When ToppleCat cannot link explicit constructor
  metadata to a bean property, it omits the bean’s field descriptions. No extra
  compiler flag is required.
  In the generated-source variant, the interface supplies the operation
  summary and `X-Locale` header text. DTOs supply request `name` and response
  `id`, `name`, and `role` descriptions.

`@RequestParam` does not identify whether Spring reads a query parameter or a
form field. ToppleCat uses the operation's declared location and content type
to distinguish a GET query from a form POST. It does not infer that location
from the annotation. `@ApiResponse` descriptions and examples never supply
expected values. Typed Case Rows and Java checks remain the only sources for
expected and observed results.

### GraphQL matches

A workspace query and a creation request both use `POST /graphql`. Only the
second request has `variables.title`. Select one document directly in each
checked public Step so a Reviewer can tell the two requests apart.

- **Existing Spring client.** Keep `GraphQlClient.documentName("Create")`,
  including the inherited method on `HttpSyncGraphQlClient`.
- **Existing HTTP client.** Use `ToppleGraphQl.document("Create")` from
  `io.github.samzhu.topplecat.junit`. It returns the original query text.
  Pass that text to the project's client or request helper. Keep the file
  selection in the Step, even when a helper sends both requests.

```java
@Operation(id = "create", target = "Workspace", method = "POST",
    uri = "/graphql", contentType = "application/json", expected = "create")
void create(@OperationInput(name = "variables.title", in = OperationInput.In.BODY) String title) {
  created = execute(ToppleGraphQl.document("Create"), Map.of("title", title));
}
```

In the [complete test](../examples/api-descriptions/src/test/java/demo/WorkspaceTest.java),
`execute` posts the text as the JSON `query` and the map as `variables` with
`RestTestClient`. The test reads the request body the client wrote. It compares
both query strings, including whitespace, and compares `variables.title` with
the bound input. An assertion about what the server received needs independent
server-side evidence. Keep request bodies, cookies and secrets out of reports.

`GraphQlTester.documentName(...)` belongs to a different Spring API. That call
alone does not identify a test file for ToppleCat. Plain resource reads and
inline query strings also leave the file unconfirmed.

The name can be a string literal, a bounded compile-time string constant from
checked public source, or a `+` combination of those forms, such as
`PREFIX + "ate"`. Calls through helpers, lambdas, inline documents, or custom
`documentSource` are not matched.
For `ToppleGraphQl.document`, use a base name starting with an ASCII letter
or underscore, followed by letters, digits, underscores, dots or hyphens
(up to 247 characters total). Omit the path and extension. Supply exactly one
nonempty UTF-8 file of at most 1 MiB. Use a local test resource, without
symbolic links or an archive. A direct call with a computed name, a missing
test source or competing copies blocks Seal. A file in main resources alone
cannot satisfy the selection.

For SDL descriptions the Step must declare one `POST /graphql` JSON operation for one target. Each
step must resolve to one query name and one operation. The query must be a named
`query` or `mutation` with one root field and direct variable arguments.
Response-field descriptions require a declared operation slot whose path
matches the query root and its immediate selected fields after aliases. For
example, `query Members { members { role } }` can match the `members` root
summary. A declared response pointer `/data/members/0/role` cannot match the
SDL description for `role` because the pointer includes a list index. The
query's response field path has no index. A deeper selection such as
`query Team { team { members { role } } }` can suppress all descriptions for
that operation.

Query documents use the standard
`src/test/resources/graphql-documents/<name>.graphql` or `.gql` paths. A local
schema uses `.graphqls` or `.gqls` files under `src/main/resources/graphql`.
Spring's `GraphQlClient` also defaults to classpath `graphql-documents/`, while
`GraphQlTester` defaults to `graphql-test/`. ToppleCat's query-file check uses
the test resource path above. Finding a query file and adding SDL descriptions
are separate from running the client. Check does not observe the response.
If the presence of `role` in the original JSON matters, verify that key in
JUnit and inspect the recorded result in Verify.
The sample's `identifier: id` query alias selects `Workspace.id`. The schema
provides the field description. It does not perform the alias mapping.
Unsupported syntax, multiple candidate operations, missing schema text, or an
unavailable parser omits GraphQL descriptions. The GraphQL reader runs in an
isolated class loader. Adopting projects add no parser dependency or Gradle
setting.

### Descriptions and evidence stay separate

The report labels sourced text as OpenAPI or GraphQL beside its matched
operation, input, expected field, or recorded observation. A description adds
context. It does not replace authored `@As` text, set expected values, prove a
request was sent, or grant acceptance authority. It never enters the contract,
Mechanical Seal, Current-run Evidence, or a Gate. A declaration such as
`@OperationInput(name = "X-Locale", in = HEADER)` says what the contract names.
The sample client sends that header, but its test does not independently
observe or assert its location or value. The sample's login probe does
independently check the FORM location and the later profile request's Cookie.

For GraphQL, `Current.graphql` selects `name` and `role`. `Create.graphql`
selects `id` with the alias `identifier` and also selects `role`, but does not
select `name`. The
unique-name case expects `MANAGER`; the duplicate-name case expects `null` and
`NAME_TAKEN`. Schema text can explain selected fields, but does not supply the
alias mapping or expected values.

Spec Review can show one optional query-file disclosure for each relevant AC.
It identifies confirmed public query filenames once and keeps their Step
references. If a file cannot be confirmed, the report names the Step. It does
not claim an HTTP request was sent. Verification Report can say those files
match the seal only after the current full-contract integrity comparison
succeeds.
Verify adds GraphQL descriptions only after that same check. If the service
returns `VIEWER` where the case expects `MANAGER`, Verify reports that recorded
difference. Neither disclosure nor interface text proves that a description is
correct or the contract covers every business rule.

The Mechanical Seal covers the complete executable contract and policy, plus
each confirmed public test query file. It does not cover controller
annotations or main GraphQL schema descriptions. Text-only changes need no
reseal. The source query and its processed output and runtime resource must be
unique and byte-identical. A confirmed byte difference fails integrity before
JUnit. If ToppleCat cannot confirm the effective resource, integrity is
incomplete and JUnit does not run. To accept an intentional query change, make
the processed and runtime bytes match the reviewed source, run Check and Review,
then Reseal the complete contract. Even a scoped Verify checks confirmed query
files across the full contract. See the [verification guide](verification-and-evidence.md#reports-and-information-boundary)
and [troubleshooting guide](troubleshooting.md#an-api-description-is-missing-or-a-query-changed)
for report paths and recovery steps.

Sharing a test-side Java constant between a client request and
`@OperationInput` can reduce repeated spelling. Keep expectations and response
checks independent of that constant. A shared name does not prove what the
client sent or what the service received.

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

### Explain an HTTP operation

A browser posts Alice’s name to a login form. It later requests `GET /me`
with a session cookie. The name belongs to the form. Describe each call in
its Step, including relevant omitted headers, query parameters or body.
Keep expected status and body checks with the corresponding operation.
Use a sanitized Markdown example in class or method Javadoc when useful.

```java
/// ```http
/// POST /login HTTP/1.1
/// Content-Type: application/x-www-form-urlencoded
///
/// username=alice
/// ```
```

Separate headers from the body with a blank line. Put a response in its own
`http` fence starting with a status line such as `HTTP/1.1 200 OK`. Review
keeps the original and labels omitted sections as unspecified. These examples
neither send requests nor prove what the client sent. Keep secrets out of
examples. Do not author HTML, CSS or scripts in Specs.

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

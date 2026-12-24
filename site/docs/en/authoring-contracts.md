---
title: Turn rules into checks
description: Write down what a Java delivery must do so the implementation agent and ToppleCat are checked against the same public contract.
page_id: authoring-contracts
language_code: en
language_name: English
language_label: Current language
alternate_url: zh-TW/authoring-contracts/
alternate_language: zh-TW
alternate_label: 繁體中文
alternate_en: authoring-contracts/
alternate_zh_tw: zh-TW/authoring-contracts/
markdown_url: authoring-contracts.md
copy_label: Copy Markdown
copied_label: Copied
---

# Turn business rules into executable checks

ToppleCat 0.6.0 uses JDK 25 for the Gradle daemon and compiles
ToppleCat and acceptance source to Java 25. The source target controls source
language, Java SE API, and bytecode level. The contract compiler uses the
daemon's JDK 25 system compiler.

Before asking an AI to implement a feature, answer one question in observable
terms: what result would convince you that this rule works?

## Start with the rule, not the annotation {#contract-example}

Suppose the rule is: “an accepted order returns a receipt with its final
total.” Write at least one concrete example that a developer, product owner, and
AI agent can all read: this cart goes in; this receipt must come back.

ToppleCat does not decide what an accepted order means. It preserves the rule
and examples you chose, then verifies that exact agreement after implementation.

In ToppleCat, the Java method that tells the story is called an **Acceptance
Method**. The JSON or YAML examples are **Typed Case Rows**. Together they form
the public **Executable Contract**.

## Describe the behaviour in Java {#acceptance-method}

Each selected rule, or Acceptance Condition, has one public
`@ToppleAcceptanceTest("AC-...")` method. Give it a name that explains the
business result:

```java
@ToppleAcceptanceTest("AC-CART-COUPON")
@DisplayName("SAVE100 reduces the order subtotal")
void appliesCoupon(ToppleCase c, ToppleScenario scenario, CouponStage coupon) {
    scenario.given(coupon).a_payable_cart(c.input("cart", Cart.class));
    scenario.when(coupon).checks_out();
    scenario.then(coupon).receipt_shows_discount_and_discounted_subtotal(c);
}
```

Keep this method short enough to read as a story. `ToppleCase` supplies the
current example. `ToppleScenario` records the Given, When, and Then sequence.
The `CouponStage` methods perform the real setup, service calls, and assertions.

Want a complete, runnable version of this pattern? The optional
[JUnit cart-orders learning project](https://github.com/samzhu/topplecat/tree/main/samples/junit-cart-orders)
uses the 0.6.0 coordinates. For a local trial, follow the [sample setup](https://github.com/samzhu/topplecat/blob/main/samples/junit-cart-orders/README.md#requirements). Choose one of five synthetic safeguard
lessons. Each one leaves a local HTML Verification Report for that lesson under
`build/topplecat/demo-reports/`. You do not need to run it before following
this guide.

The exact method contract matters: `ToppleCase` comes first, followed by one
`ToppleScenario` and one or more distinct concrete Stage types. Stages must be
non-final and have an accessible no-argument constructor. Each statement is a
direct `scenario.given|when|then|and(stage).step(...)` call. Put control flow,
helpers, and assertions inside Stage methods.

Use `@DisplayName` and `@As` for wording that a Reviewer understands. ToppleCat
keeps those authored words unchanged in the contract and reports.

## Add examples with inputs and expected results {#typed-case-rows}

Public case rows live under `src/test/resources/topplecat/cases/`:

```yaml
- caseId: order-public-example
  acId: AC-ORDER-CREATE
  inputs:
    request: {items: [{sku: example-sku, quantity: 1}]}
  expected:
    response: {accepted: true}
```

A row has four parts: its own ID, the rule it belongs to, the input, and the
expected result. Public rows teach the implementation agent what the rule looks
like. Reviewer-controlled rows use the same rule and method but exercise
independently chosen boundaries. They do not add secret requirements.

The agent receives the public contract. Formal Verify later runs those same
public bytes; ToppleCat does not swap in a different public specification after
the handoff.

## Prepare Java review context {#java-review-context}

Read each case as a complete BDD story. Bob's whole story comes first, followed
by Alice's whole story.

Read each operation by its API interface first, including the receiver, method,
route or redirect source, named input and location, and required response. Use
`@As` for known omissions only when the Step checks them, and keep unmentioned
headers unknown.

### Case 01: Bob logs in and reads his profile

**Given** Bob has an account and the browser has no session.

**When** the same browser runs these operations in order:

1. GET `/api/v1/me` from the application without a session cookie, username,
   or body. Expect `401`, and check that this request had no session cookie.
2. GET `/oauth2/authorization/entra-id` from the application. Expect `302`
   and take its `Location` as the authorization URL.
3. GET that authorization URL from the identity provider. Expect `200` and a
   form with a `username` field. This page response does not provide the URL
   for the next request.
4. POST to the same authorization URL with form body `username=bob` and content
   type `application/x-www-form-urlencoded`. Expect `302` and take this POST's
   `Location` as the callback URL.
5. GET the callback URL from the application. Expect `302` redirecting to the
   same-origin application home, which the test checks.
6. GET `/api/v1/me` from the application with the session cookie and without
   username or body. Check that the request had a session cookie. Expect status
   `200` and email `bob@example.invalid`.
7. Independently read the account by the known issuer and subject.

**Then** the readback has one row. The profile ID is non-blank, differs from
Bob's submitted username, fully matches the synthetic pattern, and equals the
readback ID. Its email equals the case's `bob@example.invalid` and the
readback email.

### Case 02: Alice logs in and reads her profile

**Given** Alice has an account and the browser has no session.

**When** the same browser runs these operations in order:

1. GET `/api/v1/me` from the application without a session cookie, username,
   or body. Expect `401`, and check that this request had no session cookie.
2. GET `/oauth2/authorization/entra-id` from the application. Expect `302`
   and take its `Location` as the authorization URL.
3. GET that authorization URL from the identity provider. Expect `200` and a
   form with a `username` field.
4. POST to the same authorization URL with form body `username=alice` and
   content type `application/x-www-form-urlencoded`. Expect `302` and take
   this POST's `Location` as the callback URL.
5. GET the callback URL from the application. Expect `302` redirecting to the
   same-origin application home, which the test checks.
6. GET `/api/v1/me` from the application with the session cookie and without
   username or body. Check that the request had a session cookie. Expect status
   `200` and email `alice@example.invalid`.
7. Independently read Alice's account by the known issuer and subject.

**Then** the readback has one row. The profile ID is non-blank, differs from
Alice's submitted username, fully matches the synthetic pattern, and equals
the readback ID. Its email equals the case's `alice@example.invalid` and the
readback email.

### Java excerpts: operations and checks

These excerpts come from the [runnable Java example](https://github.com/samzhu/topplecat/blob/main/docs/examples/operation-checks/src/test/java/example/oidc/IdentityAcceptanceTest.java).
The `form` operation declares who receives the request, where `username` goes,
and which URL it uses.

```java
@Operation(
    id = "form",
    target = "身分提供者",
    method = "POST",
    uriFrom = "authorization",
    contentType = "application/x-www-form-urlencoded",
    expected = "formPostHttp")
@As("以表單送出案例中的 username，取得應用程式回呼網址。")
void submitLoginForm(
    @OperationInput(name = "username", in = OperationInput.In.FORM) String username)
    throws Exception {
  formPost = resources.postForm(authorizationUri, "username", username);
  var location = formPost.headers().firstValue("Location");
  assertTrue(location.isPresent(), "form POST must return a callback Location");
  callbackUri = authorizationUri.resolve(location.get());
}
```

The profile Step records selected response fields. Its Java assertion also
checks that the request carried a session cookie.

```java
@Operation(
    id = "profile",
    target = "應用程式",
    method = "GET",
    uri = "/api/v1/me",
    expected = {"profileHttp", "apiResponse"})
@As("帶著登入後的工作階段 Cookie 再查詢本人資料，不帶 username 查詢參數或請求本文。")
void getCurrentUserWithSession() throws Exception {
  profile = resources.get(resources.application.baseUri().resolve("api/v1/me"));
  actualProfile = readProfile(profile.body());
  step().observe("profile", profileProjection(actualProfile));
  assertTrue(
      resources.application.lastProfileRequestHadSessionCookie(),
      "authenticated profile GET must send a session cookie");
}
```

The readback Step declares format and identity checks. The excerpts show the
format check and the separate comparison to the account lookup.

```java
@OperationCheck(operation = "profile", field = "/userId",
    operator = OperationCheck.Operator.MATCHES, pattern = "acct-[a-z]+")
```

The separate ID comparison names the source operation and field.

```java
@OperationCheck(operation = "profile", field = "/userId",
    operator = OperationCheck.Operator.EQUAL, otherOperation = "accountReadback",
    otherField = "/user_account/user_id")
```

The Then method compares the complete expected `apiResponse` key.

```java
  c.verify("apiResponse", emailProjection(actualProfile));
```

`acct-other` matches the format but differs from readback ID `acct-bob`. The
format check can pass while the identity check fails. That mismatch alone
cannot identify which account the application used. The full example includes
the non-blank, username inequality, email, status, and row-count checks.

`MATCHES` requires the whole value to match. `FIND` searches anywhere in the
value. `LOOKING_AT` requires a match at the start. The `flags` attribute uses
Java `Pattern` flags. With `flags = 0` and no inline modifiers, this sample is
case sensitive. `Pattern.CASE_INSENSITIVE` ignores case. Combine valid flags
with `|`.

The observed value and pattern for a regex check must be present JSON strings.
Each named pattern input must exist in the case row.

Equality checks need both values to be present, but either may be any JSON
value. A present JSON `null` is a value, and two `null` values are equal.
Equality uses JSON equivalence. Different JSON types compare unequal without
making the check invalid.

The processor validates literal Java patterns and flags during compilation.
The input pattern must be a JSON string and is compiled when its Step runs. A
missing operand, non-string regex value or pattern, or malformed input pattern
makes the runtime check invalid. `negated = true` cannot make an invalid check
pass. Checks run after their Step returns normally. Review shows declarations,
source paths, and static values. Verify shows exactly the outcomes recorded for
that run. The browser never evaluates Java regular expressions.

Keep each illustrative HTTP request or response in its own `http` fence. Label
fixed examples as fixed. If a fence appears to combine messages, Review keeps
its original text escaped and shows a hint instead of guessing where a body
ends. Write Specs in Markdown and Java. Do not add HTML or CSS.

From the repository root, run `./gradlew -p docs/examples/operation-checks test`
to build the example against the source checkout.

### Read an API case in BDD order {#api-case-reading}

Review and Verify can reuse OpenAPI annotations on local Spring MVC routes
and local GraphQL schema descriptions without extra setup. An unambiguous
direct controller interface supplies the route mapping, summary, and header
text. DTOs supply direct record properties or plain public bean getter text,
with a setter required for request properties. A controller's own record
can supply field text even inside `ResponseEntity<T>`. Same-name `@JsonProperty`,
`@Valid`, and `@NotNull` are supported. Ambiguous, hidden, ignored, conflicting,
or renamed properties are omitted. In the generated-source variant, the
interface supplies the operation summary and `X-Locale` header text. Its DTOs
describe request `name` and response `id`, `name`, and `role`.

**Before implementing the controller**, compile the Spring MVC interface
and DTOs in the same module with your project's normal build. Run
`./gradlew toppleCatReview`. If the operation matches a single eligible
declaration, look for `WorkspaceApi#add` above the request. Check that it
belongs to the intended service. Review reads compiled classes without
starting Spring or generating code. A matching controller takes precedence.
Keep the original field names and the expected `role = MANAGER` in the case.

In the mixed example, the test declares `username=bob` on the login POST form.
For REST workspace creation it puts `X-Locale=zh-TW` in the header and
`name=專案花園` in the JSON body. Only the form location has a separate
assertion here.

If Spring adds a prefix, declare the path the client uses, such as
`GET /tenant/api/v1/me`. Public Verify can use Spring Test's existing MVC
registry to find the OpenAPI summary on `/api/v1/me`. Leave the login
username on the POST. An external form without a local controller keeps
the test's own description. No extra setup is required.

Editing the service descriptions alone needs no new seal. Changing a protected
query referenced by a test stops Verify before JUnit. Inspect the change before
deciding whether to reseal.

The synthetic [API descriptions example](https://github.com/samzhu/topplecat/tree/main/docs/examples/api-descriptions)
has two original GraphQL examples. Both expect HTTP `200`. `Current.graphql`
selects the existing workspace's `name` and `role`. `Create.graphql` selects
the new workspace's `id` as `identifier` and its `role`, but not `name`. The
unique-name case expects `MANAGER`; the duplicate-name case expects `null` and
`NAME_TAKEN`. Schema text does not supply alias mappings or expected values.
The optional generated-source variant has two ACs and three examples. Its
GraphQL client exposes no HTTP status, so those cases make no transport-status
assertion. The REST case checks the raw JSON `role` key independently of the
generated DTO getter.

Spec Review can identify confirmed query filenames once per relevant AC, with
their Step references. If a file cannot be confirmed, the report names the
Step. Verification Report can say confirmed files match the seal only after
successful current full-contract integrity comparison. Neither says an HTTP
request was sent.

Both Steps in the example use the project's `RestTestClient`. Each selects
a document before handing its text to the same HTTP helper. This snippet
uses a static import for `ToppleGraphQl.document`.

```java
// In the query Step
current = execute(
  document("Current"),
  Map.of());

// In the create Step
created = execute(
  document("Create"),
  Map.of("title", title));
```

Keep these calls directly in their checked public Steps. Use a constant base
name and a single UTF-8 test file. Missing or ambiguous resources block Seal.
The [complete test](https://github.com/samzhu/topplecat/blob/main/docs/examples/api-descriptions/src/test/java/demo/WorkspaceTest.java)
checks the written `query` for each call and `variables.title` for creation.

Projects using `GraphQlClient.documentName(...)` can keep calling it directly,
including the inherited method on `HttpSyncGraphQlClient`. `GraphQlTester.documentName(...)`
belongs to a separate Spring API and is outside this detector. A test can run
with `GraphQlTester` without ToppleCat confirming its query file or adding
GraphQL descriptions for that call. Spring's client default is classpath
`graphql-documents/`. Its tester default is `graphql-test/`.
ToppleCat checks named query files under
`src/test/resources/graphql-documents/<name>.graphql` or `.gql`. Keep the
client your project already uses.

Response-field descriptions require a declared path that matches the query
root and its immediate selected fields after aliases. For example,
`query Members { members { role } }` can match the `members` root summary, but
`/data/members/0/role` cannot match the SDL note for `role` because the path
includes a list index. The deeper selection in `query Team { team { members
{ role } } }` can suppress all descriptions for that operation. Query-file
detection, optional SDL text, and client behavior are separate facts. Check
cannot establish what the original JSON contained. Verify reports observations
recorded by JUnit.

These descriptions help reviewers read declared fields. They do not set
expected values or prove what the client sent. Keep the Java checks and typed
case rows as the executable contract. See the [authoring guide](https://github.com/samzhu/topplecat/blob/main/docs/guide/authoring.md#reuse-api-descriptions-in-bdd-reports)
and the seven-operation [Java example](https://github.com/samzhu/topplecat/tree/main/docs/examples/operation-checks/src/test/java/example/oidc/IdentityAcceptanceTest.java)
with its [case rows](https://github.com/samzhu/topplecat/tree/main/docs/examples/operation-checks/src/test/resources/topplecat/cases/oidc.yml).

The acceptance skill can transfer a supplied Spec draft into Java Acceptance
Methods, Javadoc, and Typed Case Rows. Keep confirmed rules and existing AC
IDs. Confirm ambiguous rules with their owner before authoring.

Use class Javadoc for shared scope and context. Use method Javadoc for
Scenario background and labeled examples. An optional class-level JUnit
`@DisplayName` titles the Review page. Executable checks live in Java and
their expected values live in JSON/YAML. The Reviewer can open one page per
acceptance class or select one exact class.

### Add structured model documentation {#structured-model}

ToppleCat 0.6.0 supports inline `@SpecTable` declarations and shared table
classes referenced with `@SpecTables`. Each table has a name, title, ordered `@SpecColumn`
declarations, and named constraints. A column requires its nullability. Its
optional `generation` records identity separately from the native SQL type.
Capture records `GENERATED ALWAYS AS IDENTITY` or
`GENERATED BY DEFAULT AS IDENTITY` when the source exposes that mode. A
constraint names a primary key, unique key, or foreign key. Foreign keys name
the target table and ordered target columns. These annotations describe the
human-authored or observed model; they do not create SQL, assertions, or
business rules.

Use Markdown Javadoc (`///`) for narrative. Link to a method in the same class
with `{@link #methodName}`. Review links a reference only when the compiler
resolves it to a checked Acceptance Method. Unresolved references stay as
written. The synthetic [offline sign-in example](https://github.com/samzhu/topplecat/blob/main/docs/examples/spec-review-reading/README.md)
shows two tables and runnable case rows.
The [Spring Boot cart-orders sample](https://github.com/samzhu/topplecat/tree/main/samples/spring-boot-cart-orders)
shows the same acceptance contract in a Spring test context.

### Share table definitions and refresh them {#shared-table-catalog}

When sign-in and account settings use the same `user_account` table, define it
once and reference it from both acceptance classes. If a migration grows
`email` from `VARCHAR(120)` to `VARCHAR(254)`, run the refresh and review the
generated Java diff. The refresh applies migrations in its own disposable
PostgreSQL instance, so it does not connect to the development database. The
acceptance methods still need to check the response and read back the stored
email.

For a handwritten definition, put `@SpecTable` on a Java class in
`src/test/java`:

```java
@SpecTable(
    name = "public.user_account",
    title = "User account",
    columns = {
        @SpecColumn(
            name = "email",
            type = "VARCHAR(254)",
            nullable = true,
            description = "Contact email")
    })
final class UserAccountTable {}
```

```java
@SpecTables(UserAccountTable.class)
class SignInAcceptanceTest { /* Acceptance Methods and Steps */ }
```

Keep a table used by one Spec inline. Shared table classes may also be
handwritten. Do not edit generated classes by hand. The annotation model cannot
express every database object, so read the private report for coverage gaps.

Run `./gradlew toppleCatSchema`, or qualify a subproject as
`./gradlew :backend:toppleCatSchema`. The task does not run from Check, test,
Review, or Verify. No schema block is needed. It checks main-resource files and
declared dependencies without resolving them, starting Spring, or running
tests. The default Spring Boot Liquibase root is
`src/main/resources/db/changelog/db.changelog-master.yaml`. One unambiguous
root plus declared evidence of a supported PostgreSQL driver lets the plugin
apply migrations in its own disposable PostgreSQL instance. It does not use a
project `DataSource`, URL, credentials, test runtime, or development database.
Multiple possible Liquibase roots, a missing configured root, a missing
PostgreSQL driver declaration, or unsupported database-driver evidence stops
the task with an error. An incomplete capture also fails and leaves the prior
generated sources in place. Read `report.md` under
`build/topplecat/schema/` for coverage gaps.

An empty `namespaces` list discovers application namespaces after migrations.
The returned inventory excludes internal, extension-owned, and Liquibase
tables. All returned tables are generated unless `shareableTables` limits the
output. With no changelog and no explicit snapshot, the task succeeds as
unmanaged and leaves table sources untouched. For a manual offline source,
configure `snapshotFile`, `namespaces`, and `shareableTables`:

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

Private `inventory.json` and `report.md` remain under
`build/topplecat/schema/`. The task validates before replacing managed Java
files, preserves handwritten and out-of-scope files, and keeps the prior
managed set if capture fails. Inspect the Java diff before committing it. A
structural difference is for human review; it does not change a Gate verdict.

## Make sure expected results are really checked

Reading an expected value is not the same as asserting it. Use
`c.verify("receipt", actual)` to compare the complete observed receipt with the
authored expected receipt. ToppleCat records whether each top-level expected
value was actually asserted, merely read, or never reached.

When one rule should hold across many inputs, you can also write a public
`@ToppleProperty`. For example, reordering line items should not change the
total. Properties use bounded generated inputs and report through their own
independent check; they do not replace concrete examples.

## Decide what to give the AI {#human-completeness}

An AI can write the Java plumbing and case files from rules you have approved.
Give it this page, the selected business rule, and the public examples. Ask it
to keep one Acceptance Method per rule and to verify complete observable
results.

A person still decides whether the rule and examples are complete. ToppleCat
will not infer a refund exception, VIP discount, or legal requirement that is
absent from the contract. It also does not decide whether your organization
should approve the delivery.

Next, read [How ToppleCat verifies a delivery](verification-and-evidence.md#delivery-example) to see how
the same public contract becomes current-run evidence. Exact parameter and
generator rules remain available in the repository's
[authoring guide](https://github.com/samzhu/topplecat/blob/main/docs/guide/authoring.md).

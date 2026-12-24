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

### Discuss and bind one API operation

Before code, carry forward decisions the owner has already confirmed. For
example, the owner may have confirmed `POST /api/v1/workspaces`,
`X-Locale` in the header, `name` in the JSON body, and an expected creator
role of `MANAGER`. Keep the wire key `role` distinct from the meaning of the
creator's role. Ask only about unresolved business decisions. During
discussion, do not create files or run generation.

After the owner authorizes binding, the adopting project may use its existing
tooling to generate code from the one agreed API source before writing tests.
Generation belongs to the adopting project's API workflow. Do not add a
dependency solely to make ToppleCat show API text. The project may add packages
for its own API workflow after separate authorization.

For API-first REST, use the API source as the single source for generated
code. A unique generated Spring MVC interface and matching DTO annotations
can supply operation and field labels. Reuse those labels without copying
them into Javadoc or `@As`. ToppleCat does not ingest raw OpenAPI YAML. Keep
the declared input locations and original wire names in Java. For
schema-first GraphQL, use the SDL and the actual named query, selected fields
and aliases, variables, and expected errors. A generated query object does
not establish which `.graphql` file the test uses or add that file to the
Mechanical Seal. Use [a direct document selection](#select-a-graphql-document)
in the public Step. The filenames in Review identify checked resources.
They do not show that the client sent a request.

Keep typed business inputs and expected outcomes in case rows. Use Java to
declare input locations and cross-operation relationships, record
observations, and assert expected results. Do not copy an entire schema or
all field descriptions into the test. When a response wire key is itself
contractual, assert the raw JSON key independently so a shared generated DTO
cannot hide its rename. The agent authorized to author acceptance writes the
Java class and Steps. Humans review the generated HTML before handoff. In the
offline Spec Review, a reader can check one case in BDD order for its declared
inputs, locations, expected results, and matching API labels without opening
Java or case files. Review does not show runtime observations.

After changing Java or case data, recompile before refreshing Review. If only
an API description changes, refresh generated sources when the project's
workflow requires it, recompile the class whose annotations changed, then
rerun Review and compare the labels. The acceptance Java and case rows need no
edits for a description-only change. If a contractual wire key changes, the
independent raw response assertion must fail. Ask the owner to decide that
contract change and follow the existing full-contract Reseal workflow. Never
reseal automatically.

### Describe each public operation

Identify the actor, permission scope and resource key. Explain which values
the caller supplies, which the service derives and which system owns each
identifier. Follow each `c.input(...)` through the Stage and any helpers to
its use. A case input can prepare a fixture, select an actor or supply a
request value. Keep each request beside its own expected response and checks.
Use the existing protocol and case format. Do not invent a request schema.

For HTTP, show the method and known target. Identify relevant path and query
parameters, headers, cookies, content type and body at that step. Show the
actual form fields, JSON members or GraphQL operation and variables that the
source establishes. Describe expected status, headers and body fields only
to the extent checked. Label any requested illustration as an example and
follow the confirmed schema. Omit secrets and mask sensitive values.

Keep the original field name. Use the direction, location and format to
explain its role. For example, `username=bob` belongs to the login POST.
Bind `username` with `@OperationInput` using `FORM` for a URL-encoded form
or `BODY` for a JSON member. Declare the corresponding `contentType` on
`@Operation`. An external form needs no local Controller. Use `uriFrom`
when a previous response's `Location` supplies its URL. A subsequent GET
using only a session cookie has no `username` binding.

If the test computes `usernameFieldPresent` by inspecting returned HTML,
keep that check with the operation that fetched the page. It is a test
result, distinct from a submitted input or a server field. For a cross-step
comparison, identify both sources and the relationship, such as the profile
response's `userId` equalling the independently read `user_account.user_id`.

Distinguish a value the test sets from one the client manages. A missing
`.header(...)` call leaves the header unspecified. Only claim absence on
the wire from an observation at a boundary that can see the final request.
An `@As` sentence may state only omissions the Step actually checks. Keep an
unmentioned header unknown.
An assertion of absence describes a requirement until it runs. A request
with no configured body differs from JSON `{}`, JSON `null` or a form
containing `username=`. Distinguish omission, explicit null, empty values,
defaults and units. Database constraints alone cannot establish what a
caller may omit.

For a denial, keep all other inputs valid. Use only confirmed branches and
[document the source of external values](#document-external-data-and-flow).

| Example operation | What to show in the Step | What to check |
| --- | --- | --- |
| Anonymous profile lookup | `GET /api/v1/me` with `Accept: application/problem+json`, no query or configured body | Expect 401. If the test checks only the presence of `code`, leave its value unspecified. |
| Read-only user attempts to create a workspace | `POST /graphql` with `Content-Type: application/json`, a masked `X-XSRF-TOKEN` header, the `createWorkspace` mutation and its `variables.name` | Check HTTP 200 and the agreed error at `errors[0].extensions.code` separately. Independently read back the target to verify no workspace was created. |

Use the project's actual GraphQL document and variables. A 200 response
with a permission error must fail a case that expects a successful write.

### Reuse local API descriptions

Use this when the adopting project already has static API descriptions for an
Acceptance Method's declared operation. These descriptions can help a Reviewer
understand a matched operation and field without making a second copy in test
Javadoc or `@As`. If no description matches, keep the existing Step and case
text. Missing descriptions do not block acceptance work.

Use the project's existing generated DTOs or clients when they fit the test.
Follow [the API operation workflow](#discuss-and-bind-one-api-operation) for
project-owned code generation. Do not run a generator only to populate a
ToppleCat report.

Before a controller exists, compile the project's own Spring MVC interface
and DTOs as main classes in the same module. Run the usual `toppleCatReview`.
Look for a source such as `WorkspaceApi#add` on the operation. Verify that
it belongs to the intended service, especially when there is no OpenAPI
title. Keep the original wire keys and expected values in the test and case.
Avoid copying descriptions or writing a placeholder controller for Review.

This fallback needs one unclaimed public top-level interface, a direct
Swagger `@Operation` and an explicit Spring MVC GET or POST with a fixed
path and a matching POST content type. A controller candidate takes
precedence. If the source is ambiguous or mismatched, inspect the local
declaration and compile inputs. Keep the acceptance rules unchanged.

Keep three sources distinct. The operation declaration records what the test
claims to call and where its inputs belong. A local API description names an
operation or field. A recorded observation and its assertion show what the
project test actually checked. A description cannot create an operation,
bind a case value, establish wire behavior, set an expected value, or replace
the client call, observation, or `c.verify(...)` assertion.

For REST, the generated-source example reuses descriptions without editing
generated sources. Its controller interface supplies mapping, summary, and
header text. DTOs supply direct request and response property descriptions.
A concrete `ResponseEntity<T>` can reuse the annotated record declared inside
the controller. Keep the existing return type and check the original JSON keys.
For example, the interface describes the operation and `X-Locale` header. Its
DTOs describe request `name` and response `id`, `name`, and `role`. Keep the
declared input location and original JSON field names. The Java test owns
setup, client behavior, and assertions. Check raw JSON keys independently when
a DTO getter could hide a renamed response key.
Keep the input location from the test declaration. For example, a server's
`@RequestParam` does not tell you whether the client used a query parameter or
a form field. Skip a match if routes conflict, are conditional or hidden, use
a dynamic path, or do not identify one service. A missing description does not
mean the service lacks that field.

If Spring adds `/tenant` to `/api/v1/me`, declare the client path
`GET /tenant/api/v1/me`. Keep the anonymous and authenticated responses on
their own Steps. Spec Review reads compiled annotations. Public Verify can
also match a prefix through the MVC registry already loaded by Spring Test.
Do not add a Spring context, a springdoc endpoint, a custom listener or an
HTTP interceptor just to populate a description. For an external form,
declare the POST's content type and bind `username` with `@OperationInput`
at `FORM`. Leave it off the session GET. A boolean check for a field in
returned HTML belongs to the test's assertion.

### Select a GraphQL document

When two Steps post to `/graphql`, select the document in each checked
public Step. Keep the project's existing client and transport setup.

| Direct call in the Step | Resource | ToppleCat result |
| --- | --- | --- |
| `ToppleGraphQl.document("Create")` with an HTTP client such as `RestTestClient` | One local test file in `graphql-documents/` | Returns the query text. Seal requires a unique, readable public test source and matching runtime bytes. |
| `GraphQlClient.documentName(...)`, including `HttpSyncGraphQlClient` | Classpath `graphql-documents/` | A checked public Step can identify a matching test file at `src/test/resources/graphql-documents/<name>.graphql` or `.gql`. The Mechanical Seal covers the recognized test file, and integrity checks compare its effective public bytes. |
| `GraphQlTester.documentName(...)` | Classpath `graphql-test/` | The test can execute successfully, but ToppleCat does not confirm its query file or add GraphQL descriptions for that call. |

The argument must be a string literal, a bounded compile-time constant from
checked public source, or a `+` combination of those forms. Calls through
helpers, lambdas, inline documents, and custom `documentSource` are outside
this detector.

For a plain HTTP helper, select the file in the Step and pass the text and
variables to the helper. Keep `variables.title` on the create operation only.

```java
// One line in the query Step
current = execute(ToppleGraphQl.document("Current"), Map.of());

// One line in the create Step
created = execute(ToppleGraphQl.document("Create"), Map.of("title", title));
```

Use `io.github.samzhu.topplecat.junit.ToppleGraphQl`. The project's `execute`
helper sends a JSON object with `query` and `variables`. When the Spec requires
it, independently compare the written query and variables with the file text
and bound inputs. For `RestTestClient`, read `getRequestBodyContent()` on the
exchange result. Project only safe fields such as the actual title. No
interceptor, new client or second copy of the query is needed. A matching
file alone cannot establish what the client sent or the service received.

ToppleCat uses SDL under `src/main/resources/graphql/` only for optional field
descriptions. Finding a query file, adding an SDL description, and observing
client behavior are separate facts. Response-field descriptions require a
declared path that matches the query root and its immediate selected fields
after aliases. For example, `query Members { members { role } }` can match the
`members` root summary, while `/data/members/0/role` cannot match the SDL note
for `role` because the path includes a list index. A deeper selection such as
`query Team { team { members { role } } }` can suppress all descriptions for
the operation. Check cannot establish what the original JSON contained. Verify
can report only observations recorded by the JUnit test.

In the example, `Current.graphql` selects `name` and `role`.
`Create.graphql` selects `id` as `identifier` and also selects `role`, not
`name`. Spec Review identifies confirmed public query filenames once per
relevant AC with Step references. When ToppleCat cannot confirm a file, the
disclosure names the Step. Verification Report can say the files match the
seal only after successful current full-contract integrity comparison.
Neither disclosure means an HTTP request was sent.

Reuse only descriptions that match the selected operation, its declared
variables, or fields already present in an expected or observed path. Do not
search unrelated query files or pair multiple possible operations by order.
A variable name in a case row does not prove its GraphQL argument or
transport location.

Treat API descriptions as optional reviewer text. They do not change the
Mechanical Seal, Verify result, or Aggregate Verdict. When a protected query
differs from the effective public resource, contract integrity must stop
execution. When ToppleCat cannot confirm which resource the test uses or what
it contains, integrity evidence is incomplete and execution must stop. Never
use an old report or an automatic reseal to get past either result. After a
human confirms an intentional query change, follow the existing full-contract
Reseal workflow.

Use the matching plugin and library from [consumer setup](setup.md).
For a local source trial, check both resolutions using the
[composite build instructions](setup.md#try-an-unpublished-topplecat-source-checkout).
A composite build only verifies that checkout.

When a client and its declaration repeat a field name, a test-side constant
can keep the spelling in one place. Keep the server's name independent, and
retain an observation that checks the request at a boundary that sees it.
Shared spelling alone cannot detect a client and declaration that changed in
the same wrong way.

#### Official API documentation

- <https://spec.openapis.org/oas/latest.html>
- <https://springdoc.org/>
- <https://openapi-generator.tech/docs/generators/spring/>
- <https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/web/bind/annotation/RequestMapping.html>
- <https://spec.graphql.org/>
- <https://docs.spring.io/spring-boot/reference/web/spring-graphql.html>
- <https://docs.spring.io/spring-graphql/reference/client.html>
- <https://docs.spring.io/spring-graphql/reference/testing.html>
- <https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/test/web/servlet/client/ExchangeResult.html#getRequestBodyContent()>
- <https://netflix.github.io/dgs/generating-code-from-schema/>

## Read one case from request to assertion

Start with the API action before reading its Java binding. Bob's form `POST`
sends `username=bob` as `application/x-www-form-urlencoded` to the authorization
URL from the sign-in entry point's `Location` response header. Expect `302`.
That response's `Location` supplies the callback URL. After the callback, the
application `GET /api/v1/me` carries a session Cookie, has no username query or
request body, and expects `200`. Compare its `userId` and `email` with an
independent account lookup keyed by the test's known issuer and subject. An ID
mismatch records unequal observed values and cannot identify which account the
application used. Here `acct-[a-z]+` means `acct-` followed by one or more
lowercase English letters. This format is only a synthetic example rule.

The two Java fixtures below select the session actor from the form value and
keep the database readback independent. The YAML carries no dynamic ID.

This self-contained synthetic example keeps the BDD order visible. Replace the small fixture methods with the project HTTP and store calls.

```java
import io.github.samzhu.topplecat.junit.*;
import java.util.Map;

class IdentityAcceptanceTest {
  @ToppleAcceptanceTest("AC-OIDC-002")
  void readsOwnProfile(ToppleCase c, ToppleScenario scenario, IdentityStage identity) {
    scenario.given(identity).startsWithoutSession();
    scenario.when(identity).submitsLoginForm(c.input("username", String.class));
    scenario.and(identity).readsProfile();
    scenario.and(identity).readsAccount(c.input("username", String.class));
    scenario.then(identity).verifies(c);
  }

  static class IdentityStage extends ToppleStage {
    private static final Map<String, SessionActor> SESSION_ACTORS = Map.of(
        "bob", new SessionActor("acct-bob", "bob@example.invalid"),
        "alice", new SessionActor("acct-alice", "alice@example.invalid"));
    private static final Map<String, StoredAccount> ACCOUNT_ROWS = Map.of(
        "bob", new StoredAccount("acct-bob", "bob@example.invalid"),
        "alice", new StoredAccount("acct-alice", "alice@example.invalid"));

    private String signedInUsername = "";
    private Profile profile = new Profile(0, "", "");
    private AccountReadback readback = new AccountReadback(0, new StoredAccount("", ""));

    @As("Start without an authenticated session")
    void startsWithoutSession() {
      signedInUsername = "";
    }

    @Operation(id = "form", target = "Identity provider", method = "POST",
        uri = "/login", contentType = "application/x-www-form-urlencoded")
    @As("POST the case username as a form field")
    void submitsLoginForm(
        @OperationInput(name = "username", in = OperationInput.In.FORM, operation = "form")
            String username) {
      if (!SESSION_ACTORS.containsKey(username)) {
        throw new IllegalArgumentException("Unknown synthetic actor.");
      }
      signedInUsername = username;
      step().observe("form", Map.of("status", 302));
    }

    @Operation(id = "profile", target = "Identity API", method = "GET",
        uri = "/api/v1/me", expected = {"profileHttp", "apiResponse"})
    @As("GET my profile without sending a username")
    @OperationCheck(operation = "profile", field = "/userId",
        operator = OperationCheck.Operator.MATCHES, pattern = "acct-[a-z]+")
    void readsProfile() {
      SessionActor actor = SESSION_ACTORS.get(signedInUsername);
      if (actor == null) {
        throw new IllegalStateException("No synthetic session actor.");
      }
      profile = new Profile(200, actor.userId(), actor.email());
      step().observe("profile", Map.of("status", profile.status(),
          "userId", profile.userId(), "email", profile.email()));
    }

    @Operation(id = "account", target = "Account store", method = "SELECT",
        expected = {"accountReadback"})
    @As("Read the account independently by the case username")
    @OperationCheck(operation = "profile", field = "/userId",
        operator = OperationCheck.Operator.EQUAL, otherOperation = "account",
        otherField = "/user_account/user_id")
    @OperationCheck(operation = "profile", field = "/email",
        operator = OperationCheck.Operator.EQUAL, otherOperation = "account",
        otherField = "/user_account/email")
    void readsAccount(
        @OperationInput(name = "username", in = OperationInput.In.ARGUMENT, operation = "account")
            String username) {
      StoredAccount row = ACCOUNT_ROWS.get(username);
      if (row == null) {
        throw new IllegalArgumentException("No synthetic account row.");
      }
      readback = new AccountReadback(1, row);
      step().observe("account", Map.of("rows", readback.rows(), "user_account",
          Map.of("user_id", row.userId(), "email", row.email())));
    }

    @As("Check the complete expected groups")
    void verifies(ToppleCase c) {
      c.verify("profileHttp", Map.of("status", profile.status()));
      c.verify("apiResponse", Map.of("email", profile.email()));
      c.verify("accountReadback", Map.of("rows", readback.rows(),
          "email", readback.account().email()));
    }

    private record SessionActor(String userId, String email) {}
    private record StoredAccount(String userId, String email) {}
    private record Profile(int status, String userId, String email) {}
    private record AccountReadback(int rows, StoredAccount account) {}
  }
}
```

The profile response uses `userId` and `email`. The account projection uses `user_account.user_id` and `user_account.email`. `MATCHES` checks the whole `userId` string with Java `Pattern`. The `EQUAL` checks compare the profile fields with the independent store fields. ToppleCat runs these checks after their owning Steps. In Then, `c.verify(...)` checks each complete expected key once. The profile and account IDs stay out of YAML.

`@OperationInput` belongs on a method parameter. Use `OperationInput.In.FORM` for an encoded form value and `OperationInput.In.BODY` for JSON body data. Use `OperationInput.In.QUERY` or `OperationInput.In.PATH` for GET inputs placed in the URI. Use `OperationInput.In.HEADER` for a header. Bind only locations the project client actually uses. A declaration does not prove wire behavior.

Keep credentials, cookies, tokens, authorization codes, complete HTTP messages, and raw exceptions out of projections and diagnostics. Missing or invalid check operands fail closed, including for negated checks. Leave unknown request locations unknown.

```yaml
- caseId: oidc-browser-login-bob
  acId: AC-OIDC-002
  inputs: {username: bob}
  expected:
    profileHttp: {status: 200}
    apiResponse: {email: bob@example.invalid}
    accountReadback: {rows: 1, email: bob@example.invalid}
- caseId: oidc-browser-login-alice
  acId: AC-OIDC-002
  inputs: {username: alice}
  expected:
    profileHttp: {status: 200}
    apiResponse: {email: alice@example.invalid}
    accountReadback: {rows: 1, email: alice@example.invalid}
```

Keep one illustrative HTTP request or response in each `http` fence. Put the
response in a separate fence from its request. Label fixed messages as
illustrative. Never handwrite HTML or CSS for a report.

Illustrative form request for Bob:

```http
POST /login HTTP/1.1
Content-Type: application/x-www-form-urlencoded

username=bob
```

Illustrative profile request. The `GET` sends no username:

```http
GET /api/v1/me HTTP/1.1
```

Illustrative profile response:

```http
HTTP/1.1 200 OK
Content-Type: application/json

{"userId":"acct-bob","email":"bob@example.invalid"}
```

### Improve an assertion

Read the value passed to `c.verify(...)` back to its source. Name derived
checks after the condition they evaluate. Keep original response field names
for original values. Explain the narrowest claim the check supports.

Try a wrong result that still passes. If the confirmed AC rules it out,
strengthen the check against an independent expectation. Update the Step,
its `@As` sentence and all affected rows together. Run a positive case and
the counterexample. Report which result now fails and why. Preserve coverage
of existing rules. Ask the owner about any new business requirement. Return
changed sealed contracts to the Reviewer for review and resealing.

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

For the 0.6.0 API's annotation signatures, required values,
defaults, legal combinations, and report behavior, see the
[0.6.0 Java API reference](java-api.md).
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
only. Never handwrite HTML, CSS or scripts for a Spec. Use the existing
Markdown and annotation support without adding a second executable DSL.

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

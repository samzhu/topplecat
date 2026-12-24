# Java API reference for 0.6.0

This reference describes the `topplecat-junit:0.6.0` authoring API.
Acceptance source compiles with Java 25. The reference names each value that
the Java compiler, ToppleCat compiler processor, JUnit runtime, or report uses.

## Structured table declarations

Place repeatable `@SpecTable` annotations on an acceptance class. Each table
requires `name`, `title`, and at least one `columns` entry. `constraints` is
optional and defaults to an empty array. These declarations describe the model
in Spec Review. They do not connect to a database or prove that a write obeys
the declaration.

| Annotation | Placement | Required values | Defaults and limits | Report mapping |
| --- | --- | --- | --- | --- |
| `@SpecTable` | Type, repeatable | `name`, `title`, `columns` | `constraints = {}`. Table names must be nonblank and unique within the class. A table must declare at least one column. | Spec Review shows the table title, ordered columns, and ordered named constraints. |
| `@SpecColumn` | Nested in `@SpecTable.columns` | `name`, `type`, `nullable`, `description` | `rule = ""`; `defaultValue = ""`; `generation = ""`. The Java `nullable` value is required. An empty default means unspecified. Use `"NULL"` only for an explicit SQL `DEFAULT NULL`. Identity generation is separate from the native type. | Spec Review shows the declared type, nullability, description, rule, default, and generation mode when supplied. |
| `@SpecConstraint` | Nested in `@SpecTable.constraints` | `name`, `kind`, `columns` | `referencedTable = ""`; `referencedColumns = {}`. The constraint name must be nonblank and unique within its table. `columns` must name one or more distinct columns on that table. | Spec Review shows the constraint on the table where it is declared. |

`SpecConstraint.Kind` has three values: `PRIMARY_KEY`, `UNIQUE`, and
`FOREIGN_KEY`. Only a foreign key may set `referencedTable` or
`referencedColumns`. A foreign key must name a referenced table and must pair
each local column with one referenced column in the same order. If the target
table is also declared on the class, the compiler processor checks that each
referenced column exists. For an external table, it checks only that referenced
names are nonblank. It does not connect to a database or enforce database
behavior.

Declare a key on the table that owns it. For example, the identity table owns
the foreign key to the account table. This valid composite declaration pairs
`tenant_id` with `tenant_id`, then `account_id` with `id`:

```java
@SpecConstraint(name = "fk_identity_account", kind = SpecConstraint.Kind.FOREIGN_KEY,
    columns = {"tenant_id", "account_id"}, referencedTable = "user_account",
    referencedColumns = {"tenant_id", "id"})
```

This declaration is invalid because it names one local column and two
referenced columns:

```java
@SpecConstraint(name = "fk_identity_account", kind = SpecConstraint.Kind.FOREIGN_KEY,
    columns = {"account_id"}, referencedTable = "user_account",
    referencedColumns = {"tenant_id", "id"})
```

The 0.6.0 compiler reports:

```text
ToppleCat @SpecTable: foreign key 'fk_identity_account' must pair each local column with one referenced column
```

Put every local key column on the declaring table. A primary key or unique
constraint cannot name a column from a different table.

### Shared table definitions

Put a shareable table in a Java class under `src/test/java`. Place one
`@SpecTable` on that class. Reference it from each acceptance class with
`@SpecTables`:

```java
@Generated("ToppleCat")
@SpecTable(
    name = "public.user_account",
    title = "user_account",
    columns = {
      @SpecColumn(name = "user_id", type = "VARCHAR(64)", nullable = false, description = "Account ID"),
      @SpecColumn(name = "email", type = "VARCHAR(254)", nullable = true, description = "Contact email"),
      @SpecColumn(name = "sequence_id", type = "BIGINT", nullable = false, description = "Database identity", generation = "GENERATED ALWAYS AS IDENTITY")
    })
public final class UserAccountTable {}
```

```java
@SpecTables(UserAccountTable.class)
class SignInAcceptanceTest {
    // Acceptance Methods
}
```

`@SpecTables` accepts class literals, so the compiler resolves references
without running class initializers. A referenced class must declare exactly one
`@SpecTable`. ToppleCat rejects missing or ambiguous classes and duplicate
table definitions within one Spec. Different Specs may share the same class.
Inline `@SpecTable` declarations remain supported.

The compiler preserves column and named-key order and checks foreign-key
column mappings. Spec Review shows links between a Spec and its referenced
tables. Reverse links include only Specs in the selected bundle. Referenced
Java source participates in the complete Mechanical Seal even when Review
selects one class. A changed sealed source follows the existing review and
reseal policy.

## Acceptance methods and steps

Put `@ToppleAcceptanceTest` on one Acceptance Method. Its required
`value` is a literal, approved AC ID. The annotation binds the method to each
matching Typed Case Row. The method receives `ToppleCase`, one non-generic
`ToppleScenario`, and one or more distinct concrete, non-private, non-final
Stage types that extend `ToppleStage` and have accessible no-argument
constructors. A nested Stage must be static. Each method statement must
directly select one Step through `scenario.given(stage)`, `when(stage)`,
`then(stage)`, or `and(stage)`.

```java
@ToppleAcceptanceTest("AC-IDENTITY-REFUSAL")
@DisplayName("A refused identity write returns its expected response")
public void refusesIdentityWrite(ToppleCase c, ToppleScenario scenario, SignInStage signIn) {
    scenario.given(signIn).loads_profile(c.input("profile", Profile.class));
    scenario.when(signIn).attempts_sign_in();
    scenario.then(signIn).response_matches(c);
}
```

Each selected Step is a method declared directly on its concrete Stage. It must
be non-private, non-static, non-final, and return `void`. Put calls and
assertions inside the Step method. Do not add control flow or helper calls
between Scenario selections.

`ToppleScenario` selects the phase for the next compiled Step and returns the
supplied Stage proxy. A Scenario is one ordered sequence for one acceptance
method and one Typed Case Row. ToppleCat's compiler processor records its Steps
for Review; the JUnit runtime executes those Steps for each matching row.

Place `@As` on each selected Stage method. Its required `value` is the
Reviewer-facing Step sentence. A named placeholder such as `{profile.email}`
may refer to a Step argument or its property. ToppleCat renders the sentence
in Spec Review with values from the active row. Without `@As`, the processor
derives a sentence from the Java method name. `@As` supplies display text; it
does not add a rule or assertion.

`@DisplayName` is a JUnit annotation, not a ToppleCat annotation. Put it on the
acceptance class to title the Spec Review page and on each acceptance method
to title its AC. Without a class display name, Review uses the simple class
name. Without a method display name, ToppleCat derives a title from the method
name. A Property method uses the same method-name fallback if it has no display
name.

## Typed case access

ToppleCase represents one loaded Typed Case Row. Its methods do not create
rows; Java and JSON or YAML remain the authoring inputs.

| Method | Behavior |
| --- | --- |
| `caseId()` | Returns the current row's `caseId`. |
| `acId()` | Returns the current row's `acId`. |
| `input(key, Class<T>)` | Converts the named value in `inputs` to the requested Java class. The key must exist and the value must convert to the requested type. A `TypeReference<T>` overload supports generic types. |
| `expected(key, Class<T>)` | Converts the named value in `expected`. The key must exist and the value must convert to the requested type. Reading it records `READ`, not an assertion. A `TypeReference<T>` overload supports generic types. |
| `verify(key, actual)` | Deeply compares `actual` with `expected.<key>` and records the comparison. A missing key throws `ToppleCatException`; a mismatch throws `AssertionError`. This is the expected-value assertion used by acceptance Steps. |
| `inputs()` and `expected()` | Return copies of the input and expected JSON values. Reading these trees does not assert expected values. |

If an operation maps an expected key, call `verify` in the Step that produces
that operation or in a later Step of the same case. Do not verify the key
before its producing Step starts. A whole-key comparison does not require an
operation observation.

For a [multi-step operation case](authoring.md#read-one-case-from-request-to-assertion),
record each operation projection in its owning Step. Use `@OperationCheck` for
the Java predicate. Verify an independent database read under its own expected
key. Do not duplicate predicates as boolean case-row values. Verify evidence
records whether each declared expected value was asserted. Review shows case
inputs and expected values as prepared contract data. Review does not execute
the method.

The YAML row for the synthetic refusal example declares the agreed outcome:

```yaml
- caseId: identity-write-refused
  acId: AC-IDENTITY-REFUSAL
  inputs:
    profile: {issuer: fictional-id, subject: subject-7, email: provider@example.invalid}
  expected:
    response: {status: 409, code: IDENTITY_WRITE_REFUSED}
```

The status and code are synthetic example values. The project Spec owner must
confirm the rule before using them in an executable contract.

## Operation declarations and checks

Use these optional annotations when a case has distinct requests or results
to track. Keep the project's client. Reusing a local description requires
no additional ToppleCat module or code generator.

`io.github.samzhu.topplecat.junit.ToppleGraphQl.document(String name)`
returns the unchanged UTF-8 query text for the project's own client. Select
one local file under `src/test/resources/graphql-documents/` with extension
`.graphql` or `.gql` (1 byte to 1 MiB). Supply a constant base name directly
in the Step, such as `ToppleGraphQl.document("Create")`. Start with an ASCII
letter or underscore and use only ASCII letters, digits, underscores, dots
and hyphens, up to 247 characters total. Omit the extension. See
[document selection](authoring.md#select-a-graphql-document) for request checks.

| Annotation | Placement | Values | Meaning |
| --- | --- | --- | --- |
| `@Operation` | Stage Step method, repeatable | `id`, `target`, `method`; optional `uri`, `uriFrom`, `contentType`, `expected`, and `onCall` | Declares one operation owned by that Step. Set either a literal `uri` or a prior operation ID in `uriFrom` for HTTP. Leave both empty for a non-HTTP operation. |
| `@OperationInput` | Step parameter, repeatable | `name`, `in`; optional `operation` and `onCall` | Binds a Step argument to `FORM`, `QUERY`, `HEADER`, `BODY`, `PATH`, or `ARGUMENT` for a declared operation. Omit `operation` only when the binding is unambiguous. |
| `@OperationCheck` | Stage Step method, repeatable | `operation`, `operator`; optional field, operand, regex, flags, negation, and `onCall` values | Declares a comparison against an observed operation projection or a bound input. |

`OperationCheck.Operator` has `EQUAL`, `NON_BLANK`, `MATCHES`, `FIND`, and
`LOOKING_AT`. `MATCHES` requires a whole-string match. `FIND` searches for a
match. `LOOKING_AT` checks a prefix. Constant patterns use Java `Pattern`
syntax and compile flags. The runtime runs the declared check after its owning
Step returns normally. The browser displays the result and does not evaluate
the pattern.
An empty `field` selects the whole projection. Otherwise, use a JSON Pointer.
`EQUAL` selects exactly one other operation field or bound input. The default
`onCall = 0` applies to a Step method that appears once. When the same Step
method appears more than once, give each operation and input binding a matching
positive, one-based `onCall` for its Step occurrence. An input binding's
`operation` names an operation declared in that occurrence. A check's `onCall`
selects the occurrence where its declaring Step runs. Its `operation` and
`otherOperation` may refer to observations produced by earlier Steps, as in the
account readback example. The compiler rejects repeated operation or check
declarations without explicit call selection.

For example, this declaration checks the whole observed
`/user_account/user_id` string:

```java
@OperationCheck(operation = "profile", field = "/user_account/user_id",
    operator = OperationCheck.Operator.MATCHES, pattern = "acct-[a-z]+")
```

Call `step().observe(operationId, projection)` inside the Stage Step that owns
the operation. The projection is a JSON-compatible `Map<String, ?>`. The
checked runtime source compiles the operation example in
[the authoring reference](authoring.md#read-one-case-from-request-to-assertion).
An operation declaration does not prove the client used the declared
transport location.

Use `ToppleCase.verify(key, actual)` in Then steps for each complete expected
group. Each call compares the whole group and records its operands. Keep an
independent readback under its own expected key. Never duplicate comparisons
as case-row booleans. Missing observations or operands fail closed, including
for negated checks. Operation results keep operand sources and safe
diagnostics so a Reviewer can see which comparison failed.

Do not put credentials, cookies, tokens, authorization codes, raw HTTP
messages, or exception text in an operation projection. Keep unknown request
locations unknown. An absent header in Java does not prove that the client
sent no header.

## Properties

Put `@ToppleProperty` on a JUnit method that returns `void` and accepts exactly
one `PropertyTrials` parameter. Its required
`value` is a literal AC ID already bound by an acceptance method. The method
must call one `forAll(...).check(...)` chain. `@DisplayName` supplies its
Reviewer-facing title.

| Attribute | Type | Default | Valid range |
| --- | --- | --- | --- |
| `value` | `String` | Required | Literal existing AC ID. |
| `tries` | `int` | `200` | 1 through 100,000. |
| `maxDiscards` | `int` | `1,000` | Zero or greater. |
| `maxShrinks` | `int` | `500` | Zero or greater. |

For example, a title can state that a legal cart never has a negative payable
total. The Java Property method contains the invariant. Review lists the
Property declaration and its title. Review does not run generated trials.
Verify runs the Property and records trial counts, failures, and discarded
generated inputs as Property evidence. Generated trials do not become Typed
Case Rows.

## Output by phase

| Authored item | Spec Review | JUnit runtime | Verify evidence |
| --- | --- | --- | --- |
| `@SpecTable`, `@SpecColumn`, and `@SpecConstraint` | Shows declared model and compiler-validated names and pairings. | No database access or constraint enforcement. | No independent database evidence. |
| `@ToppleAcceptanceTest`, `ToppleScenario`, and `@As` | Shows the AC title, ordered Step sentences, and matching Typed Case Rows. | Executes the selected Java Steps once per matching row. | Records acceptance outcomes and expected-value consumption. |
| `ToppleCase.input` and `ToppleCase.verify` | Shows authored inputs and expectations. | Converts inputs and compares actual values to expected values. | Records whether expected values were asserted and each acceptance result. |
| `@ToppleProperty` | Shows the declared Property and title. | Runs generated trials through the JUnit extension. | Records Property trial outcomes and retained discard evidence. |

Spec Review is a prepared view of the executable contract. Only Verify
produces Current-run Evidence and an Aggregate Verdict.

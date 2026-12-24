# ToppleCat

<p align="center">
  <img src="docs/images/topplecat-readme-hero.png" alt="ToppleCat tipping over an AI agent's fake done claim" width="100%">
</p>

<p align="center"><strong>Make every agent's “done” earn a PASS.</strong></p>

<p align="center"><a href="README.zh-TW.md">繁體中文</a> · <a href="LICENSE">Apache-2.0</a></p>

ToppleCat is an open-source verification tool for Java/JUnit teams that let AI
coding agents implement features but keep acceptance with a person. After the
agent says done, ToppleCat rechecks the human-confirmed business rules from
several independent angles and reports what happened in this run.

ToppleCat calls those runnable rules the Executable Contract. It records a
current-run `PASS` only when every required Gate passes, then gives the person
responsible for acceptance the evidence behind that result.

Ordinary Java acceptance tests and typed JSON or YAML case rows are the source
of truth. Generated JSON and HTML explain what was checked; they never become a
second specification.

## A concrete example

A checkout Spec says that a 1,000-dollar order receives a 100-dollar discount.
The public example checks `1,000 -> 900`, but an implementation could hard-code
`900` and still pass it.

A Reviewer can prepare additional evidence before handing the work to the
agent:

- reviewer-controlled Typed Case Rows (Hidden Tests), such as
  `2,000 -> 1,900` or `999 -> no discount`;
- a Property such as “the payable total is never negative”; and
- managed Mutation Testing that asks whether the public Acceptance Method
  notices a changed boundary or arithmetic operation.

After implementation, ToppleCat runs each enabled safeguard independently and
shows all results together. If a public method covers a change
and the completed matrix lacks a matching detection, that AC fails Mutation
Testing and the run fails. All required Gates must pass for a `PASS` on the
current run. The human reads the evidence and makes the delivery decision.
ToppleCat cannot infer a missing rule, such as a VIP discount that the Spec
never stated.

## How it fits into delivery

```text
human selects the Spec and prepares the executable contract
    -> Spec Review: confirm what will be checked
    -> AI agent implements with ordinary ./gradlew test feedback
    -> toppleCatVerify: produce fresh formal evidence
    -> Verification Report: show the current verdict and AC evidence
    -> human decides what happens to the delivery
```

Both HTML reports are for the human Reviewer. The Implementation Agent receives
the public contract and safe Gate-level feedback, never reviewer-owned cases or
either HTML report.

The public project page is for human visitors, not an Implementation Agent
handoff. Its clearly labelled red-team demonstrations may show fully synthetic
report details to explain a safeguard; they are never evidence, feedback, or an
approval for an actual delivery.

ToppleCat supplies commands, evidence, and reports. The team decides who runs
them and whether they run locally, in CI, or in another workflow.

## What ToppleCat checks

| Safeguard | Question | Gate |
| --- | --- | --- |
| **Hidden Tests** | Do reviewer-controlled Typed Case Rows pass the same public Acceptance Method? | `REVIEWER_JUNIT` |
| **Property-Based Testing** | Does a human-approved invariant survive bounded generated inputs? | `PROPERTY` |
| **Mutation Testing** | Does each exact public Acceptance Method detect the managed-profile mutants it covered? | `MUTATION` |

The safeguards are independent: one never supplies evidence for another, and
their results are not blended into a quality score. Contract Integrity confirms
that the complete contract and verification policy still match the Mechanical
Seal. Expected Consumption separately checks that authored expected values were
actually asserted.

Formal Mutation Testing uses ToppleCat's fixed, versioned PIT profile and
preserves PIT's official outcomes. Project-specific PIT tasks remain separate
and never enter ToppleCat evidence. See the
[verification guide](docs/guide/verification-and-evidence.md#independent-formal-work).

Suppose two checkout rules run the same discount calculation. Only the rule
that checks the exact total notices a missing discount. PIT reports one
`KILLED` change. The other rule still needs attention. The report
shows [how to read these counts](docs/guide/verification-and-evidence.md#reading-mutation-results)
alongside each rule's result. During long runs, Gradle prints how many
results PIT has reported so far. The final verdict comes from Verify.

ToppleCat 0.6.0 requires JDK 25 for the Gradle daemon and Java 25 for
acceptance source. See the [0.6.0 release notes](docs/releases/0.6.0.md).

## Quick start

**Already sealed a contract?** Have the Reviewer restore and back up the
reviewer sources with the installed version before updating. Follow the
[upgrade steps](docs/releases/0.6.0.md#upgrade-a-sealed-contract-safely).

From the root of the project you are testing, review the [skill source](https://github.com/samzhu/topplecat/tree/main/.agents/skills/topplecat-acceptance).
Save any local customizations before installing or updating. For Codex with Node.js and npx, run:

```bash
npx --yes skills@latest add samzhu/topplecat --skill topplecat-acceptance --agent codex -y
```

Review and commit `.agents/skills/topplecat-acceptance/` and `skills-lock.json`
together. Check that the skill targets ToppleCat 0.6.0. If needed, open a new
Codex session in this project. Try this before asking for code:

```text
$topplecat-acceptance
Review the repeat sign-in flow. Can the provider overwrite an email the user edited?
Separate provider guarantees from observed data. List open questions and wait for
my confirmation before writing Java tests or changing the implementation.
```

Run Gradle from the build that owns the acceptance module. Its wrapper may
be in a subdirectory of the Git repository. For a published version, merge
Maven Central into both repository lists below. For a source trial, check
[how Gradle resolves both components](.agents/skills/topplecat-acceptance/references/setup.md#try-an-unpublished-topplecat-source-checkout).
For complete Groovy and Kotlin examples, multi-module upgrades, and separate
contributor instructions, use the [consumer setup reference](.agents/skills/topplecat-acceptance/references/setup.md).

`settings.gradle.kts`:

```kotlin
pluginManagement {
    repositories {
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}
```

`build.gradle.kts`:

```kotlin
plugins {
    java
    id("io.github.samzhu.topplecat") version "0.6.0"
}

dependencies {
    testImplementation("io.github.samzhu.topplecat:topplecat-junit:0.6.0")
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.1")
}

tasks.test { useJUnitPlatform() }
```

Before Check, write a public Java Acceptance Method and a matching JSON or YAML
case row. For a preview in an empty, private module, follow the
[`toppleCatInit` example](docs/guide/getting-started.md#preview-a-first-case).
Skip Init when you already have cases.

Review the real contract before sealing it. After the agent's done claim,
Verify checks the delivery.

```bash
./gradlew toppleCatCheck
./gradlew toppleCatReview
./gradlew toppleCatSeal

./gradlew test
./gradlew toppleCatVerify
```

For a quick reviewer check of the work just delivered, Verify can scope the
formal run with one Java acceptance class or repeated AC IDs. Choose one selector per run.

```bash
./gradlew toppleCatVerify --test-class example.CheckoutAcceptanceTest
./gradlew toppleCatVerify --ac AC-CHECKOUT-THRESHOLD --ac AC-CHECKOUT-VIP
```

The public acceptance step in Verify runs only the selected public methods and
case rows, even when an ordinary test shares their class. Other enabled
safeguards still run for that scope. For example, three workspace cases can
pass while a separate table test fails under `./gradlew test`. Run both tasks
when you need both results. See the
[verification guide](docs/guide/verification-and-evidence.md) for the full
scope and PIT evidence rules.

`toppleCatCheck` validates the whole executable contract. Plain `toppleCatReview`
lists every acceptance class in the index. Add
`--test-class example.CheckoutAcceptanceTest` to review one exact Java class.
Review shows Javadoc, Scenario Steps, case inputs and expected results, and
the Java source of the checks. Use a supplied Markdown draft as authoring
input for the acceptance skill, then maintain the checked material in Java
and JSON/YAML.

Class Javadoc can also hold evidence notes, an authored data model, and an
ordered flow. Review links covered branches only to ACs in the checked
contract; pending branches and illustrative values remain context. See the
[synthetic sign-in example](docs/examples/spec-review-reading/README.md) for
the Java and YAML source and its offline Traditional Chinese page.

When several Specs use the same table, put its `@SpecTable` on one Java class
and reference it with `@SpecTables`. If the module has one Liquibase entry
point and declares the PostgreSQL JDBC driver for its main runtime, run
`./gradlew toppleCatSchema` to refresh shared Java table definitions; no schema
block is needed. ToppleCat applies migrations in a temporary PostgreSQL database
through a Docker-compatible runtime. It loads separate schema-capture
dependencies and does not resolve the project's test dependencies. If the
module has no migrations or snapshot, the task leaves table sources unchanged.
See the
[authoring guide](docs/guide/authoring.md#share-table-definitions-and-refresh-them)
for setup and troubleshooting.

A scoped Verification Report repeats that its `PASS` covers only the listed ACs
and does not mean the complete executable contract passed. CI should use
`toppleCatVerify` without either option.

Reviewer HTML is English by default. To read ToppleCat-owned report prose in
Traditional Chinese, add `--language zh-TW` to `toppleCatReview` or
`toppleCatVerify`. The choice applies
only to that invocation's HTML; authored text and canonical values such as AC
IDs, Gate names, verdicts, and PIT outcomes stay exactly as recorded.

Start with the [official technical documentation](https://topplecat.samzhu.dev/docs/)
or the [getting-started guide](docs/guide/getting-started.md). To see what
each safeguard catches, the optional [JUnit cart-orders learning
project](samples/junit-cart-orders) provides five synthetic routes: Public
Acceptance, Hidden Tests, Property-Based Testing, Mutation Testing, and
Contract Integrity. Each `./demo.sh <lesson>` run keeps its local synthetic
HTML Verification Report at `build/topplecat/demo-reports/<lesson>/index.html`.
The sample README says which Gate to look for and what its expected failure
means.

## A minimal acceptance contract

Each Acceptance Condition has one public Java/JUnit Acceptance Method. The
method describes one ordered Scenario; ordinary Java Stage methods perform the
business calls and assertions.

```java
@ToppleAcceptanceTest("AC-CART-COUPON")
@DisplayName("Apply a coupon to an order")
void appliesCoupon(ToppleCase c, ToppleScenario scenario, CouponStage coupon) {
    scenario.given(coupon).a_cart(c.input("cart", Cart.class));
    scenario.when(coupon).creates_an_order();
    scenario.then(coupon).receipt_matches(c);
}
```

Typed rows provide the inputs and expected results:

```yaml
- caseId: coupon-at-threshold
  acId: AC-CART-COUPON
  inputs:
    cart: {subtotal: 1000}
  expected:
    receipt: {total: 900}
```

Public rows live under `src/test`; reviewer-owned rows use the same schema under
`src/hiddenTest`. See [Authoring contracts](docs/guide/authoring.md) for the
complete Java, Stage, case, expected-value, and Property rules.

### Follow an API case from the request to the check

In the [sign-in example](docs/examples/operation-checks/README.md) the first
`GET /api/v1/me` expects 401. Bob submits `username=bob` in the login form.
A later GET uses the session cookie and expects 200. The final check compares
the response `userId` with `user_account.user_id` read independently.
The username belongs to the POST. Whether the login page contains a username
field is a check on the page it returned.

Describe those steps with `@Operation` and `@OperationInput`. Use `c.verify`
for a complete expected result. For a cross-step comparison, record the
needed fields with `step().observe` and declare `@OperationCheck`. The
[authoring guide](docs/guide/authoring.md#declare-operations-and-checks)
shows when each is needed.

### Reuse the project's API descriptions

In the synthetic `unique-name` case, the test declares `title=專案花園` in the request body at
`variables.title`. Both GraphQL examples expect HTTP 200. `Current.graphql`
selects the existing workspace's `name` and `role`. `Create.graphql` selects
the new workspace's `id` as `identifier` and its `role`, but not its `name`. The
unique-name case expects `data.created.identifier=w-2` and
`data.created.role=MANAGER`. The duplicate-name case expects
`data.created=null` and `errorCodes=[NAME_TAKEN]`. The local schema describes
selected fields but supplies neither expected values nor the alias mapping.

Descriptions help a Reviewer read existing declarations and results. Java
Acceptance Methods and Typed Case Rows still define operations, inputs,
expected values, and checks. A synthetic wrong-role example deliberately
changes the response to `VIEWER`. Verify links the expected `MANAGER` and
observed `VIEWER` to the check and Java source. Descriptions do not prove what
the client sent or affect a Gate. Authors can reuse local API text without
copying it into test prose.

Before a controller exists, Review can already explain `X-Locale` and the
JSON field `name` on a workspace request. Compile the Spring MVC interface
and DTOs with the project's usual build. Review labels a unique OpenAPI
declaration such as `WorkspaceApi#add` and leaves its registration unconfirmed.
It starts no application. The project owns code generation.

Once a matching controller exists, its mapping takes precedence. The same
interface and DTOs can supply descriptions to both Review and Verify.
If Spring Test already has a route such as
`GET /tenant/api/v1/me` registered, Verify can also match it to the controller
at `/api/v1/me` and reuse its summary. Keep the login form input on the POST
and the 401 and 200 expectations on their respective GETs. No HTTP interceptor
or extra setup is needed. See [when route descriptions appear](docs/guide/authoring.md#openapi-and-spring-mvc-matches).

In the [GraphQL example](docs/examples/api-descriptions/src/test/java/demo/WorkspaceTest.java),
both requests use `POST /graphql`. The Steps call `ToppleGraphQl.document("Current")`
and `ToppleGraphQl.document("Create")` and pass the returned text to the same
`RestTestClient`. The test compares each written `query` with its file and the
second request's `variables.title` with the case input. Projects already using
Spring's `GraphQlClient.documentName(...)` can keep that call.

Spec Review may identify confirmed GraphQL query files once per relevant AC.
Verification Report can say those files match the seal only after current
full-contract integrity succeeds. Neither statement proves a request was
sent. The optional generated-source variant has two ACs and three examples.
Its GraphQL client exposes no HTTP status, so those examples make no GraphQL
transport-status assertion. Its generated DTO getter does not replace the
case's raw `role` key check.

Read the [API descriptions example README](docs/examples/api-descriptions/README.md)
for its composite build instructions, and the [operation authoring guide](docs/guide/authoring.md#declare-operations-and-checks).
The existing [seven-operation Java example](docs/examples/operation-checks/src/test/java/example/oidc/IdentityAcceptanceTest.java)
and [case rows](docs/examples/operation-checks/src/test/resources/topplecat/cases/oidc.yml)
remain available. Its [runnable instructions](docs/examples/operation-checks/README.md)
explain the composite build. See [how to read a Verification Report](docs/guide/verification-and-evidence.md#reading-one-ac).

## Read the result

| Artifact | Audience | Purpose |
| --- | --- | --- |
| `build/topplecat/reports/review/index.html` | Reviewer | Spec Review before handoff: one page per acceptance class with Javadoc, case inputs, expected checks and links from Steps to Java source. |
| `build/topplecat/reports/verification/index.html` | Reviewer | Verification Report for the current formal run, with AC-first results and private diagnostics. |
| `build/topplecat/evidence.json` | Reviewer / automation | Machine-readable current-run verdict and Gate digests. |
| `build/topplecat/agent-feedback.json` | Implementation Agent | Safe Gate-level remediation without reviewer answers. |

Both Reviewer HTML reports accept the same invocation-only `--language en` or
`--language zh-TW` presentation choice on their report command. This changes headings, accessibility
text, controls, explanations, and HTML language metadata, but never report
JSON, evidence, safe feedback, the Mechanical Seal, or the contract itself.
Verification Report uses plain reader outcomes before canonical technical
evidence. Every AC keeps its status and five safeguard outcomes visible. An AC
with admitted operation declarations opens all case narratives in authored BDD
order. The Reviewer can read Bob's form username, the expected 401 and 200
responses, and the profile checks, then continue to Alice without opening
another card. An `acct-other` profile can match the sample regex but fail
equality with the independent `acct-bob` readback. Verify links that failure to
its values and Java declaration. ACs without operation declarations start with
the key result only. Their failed cases show input and expected/actual
differences when opened. AC and report-wide controls remain available. A failed
or incomplete safeguard is emphasized with its recorded plain-language reason.
Technical evidence stays independently collapsed, and linked AC or safeguard
targets are revealed before the report moves to them.

The aggregate verdict is:

- `PASS`: every required Gate passed for this run's ACs; a scoped run covers
  only its selected ACs;
- `FAIL`: completed verification found a blocking AC or Gate problem; or
- `INCOMPLETE`: ToppleCat could not obtain enough trustworthy current-run
  evidence.

The human keeps the final decision in every case.

## Product boundaries

ToppleCat starts at the executable acceptance boundary:

- Humans or external workflows select the Spec and remain responsible for
  complete rules and cases.
- Teams own task state, Spec lifecycle, execution placement, PR policy,
  organizational approval, and sign-off.
- Ordinary unit and QA testing, project-specific PIT, performance programs, and
  security programs remain project concerns.
- Reviewer Custody is plaintext mechanical storage, not encryption, a sandbox,
  CI isolation, or operating-system security.

Read the canonical
[product definition](docs/product.md)
before proposing a new ToppleCat responsibility.

## Learn more

- [Official technical documentation](https://topplecat.samzhu.dev/docs/) ·
  [繁體中文](https://topplecat.samzhu.dev/docs/zh-TW/)

- [Getting started](docs/guide/getting-started.md)
- [Authoring contracts](docs/guide/authoring.md)
- [Verification and evidence](docs/guide/verification-and-evidence.md)
- [Product definition](docs/product.md)
- [Architecture](docs/architecture.md)
- [ToppleCat glossary](GLOSSARY.md)
- [Documentation index](docs/README.md)
- [0.6.0 release notes](docs/releases/0.6.0.md)
- [0.5.0 release notes](docs/releases/0.5.0.md)
- [0.4.0 release notes](docs/releases/0.4.0.md)
- [Earlier release notes: 0.3.0](docs/releases/0.3.0.md)
- [0.2.0 release notes](docs/releases/0.2.0.md)
- [JUnit sample](samples/junit-cart-orders)
- [Spring Boot sample](samples/spring-boot-cart-orders)

The repository also provides the
[`topplecat-acceptance`](.agents/skills/topplecat-acceptance/SKILL.md) skill
for turning selected ACs into executable Java acceptance methods, public and
reviewer case rows, and optional Properties. Humans or external workflow
automation remain responsible for running ToppleCat and deciding what to do
with its evidence.

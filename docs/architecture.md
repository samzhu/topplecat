# Architecture

ToppleCat starts at the executable acceptance boundary. Java/JUnit acceptance
methods and typed JSON/YAML case rows are authoritative; generated JSON and
HTML are evidence projections. The [product definition](product.md) owns the
audience, use moments, and responsibility boundary; this document describes how
the implemented modules preserve them.

## Modules

| Module | Responsibility |
| --- | --- |
| `topplecat-core` | Case, operation, executable-check, evidence, custody, approval, Property, and safe-feedback models. |
| `topplecat-junit` | `@ToppleAcceptanceTest`, typed rows, `@Operation`, `@OperationInput`, `@OperationCheck`, compiler-described Scenario/Stage proxies, expected consumption, and PBT engine. |
| `topplecat-report` | Reviewer-only Spec Review and Verification Report projections, including operation attribution and shared-table navigation. |
| `topplecat-gradle-plugin` | Commands, task wiring, schema capture and source publication, scope, custody, policy, integrity, and mutation orchestration. |

## Product boundary carried by the architecture

The Reviewer owns the delivery decision. The Implementation Agent receives the
public contract and safe Gate-level feedback, while both HTML reports and
private diagnostics from an actual delivery remain reviewer-only. The separate
public project page is a human-facing explanation surface and may show clearly
labelled, fully synthetic red-team report details; it is not an agent handoff
or a projection of an actual delivery. External Workflow chooses the Spec and
execution placement. No module owns CI, PR operations, Spec lifecycle, or
organizational approval.

## Public documentation build

The repository also builds a public, current-only explanation site beside the
four Java modules. Human-authored Markdown under `site/docs/en/` and
`site/docs/zh-TW/` is rendered by MkDocs with Material into one GitHub Pages
artifact alongside the Vite project page. The artifact verifier checks the
combined output for page pairing, metadata, links, page-level Markdown,
discovery files, and denied information categories before deployment.
Fenced examples receive ToppleCat-themed Shiki token colors during the build;
the published HTML does not need client-side highlighting to remain readable.

The repository's executable learning projects are separate Maven Central
consumers. Their runners make temporary copies and temporary Reviewer Custody
for synthetic lesson deviations. The JUnit learning project copies each
completed, fully synthetic Verification Report to its ignored local
`build/topplecat/demo-reports/<lesson>/index.html` so a learner can inspect the
result. Generated evidence and reports never become checked-in source or part
of the Pages artifact.

This publication path is not a fifth ToppleCat product module. It does not
publish Javadoc, site search, versioned sites, actual delivery reports, or
reviewer-owned material.

## Execution boundary

### Shared table definitions and schema capture

An acceptance class may declare inline `@SpecTable` values or reference one or
more Java classes with `@SpecTables`. Referenced sources are bound to the full
sealed contract. Review links each Spec to its tables and links back only to
Specs in the selected bundle.

An adopting team invokes `toppleCatSchema` when it wants to refresh generated
shared table classes. The task needs no schema block. It inspects main-resource
files and statically reads declared main-runtime dependencies for PostgreSQL
driver evidence. It does not resolve the project dependency graph, start Spring,
or run project tests. The default Liquibase root is
`src/main/resources/db/changelog/db.changelog-master.yaml`. One unambiguous root
and static evidence of a supported PostgreSQL driver select the plugin-owned
rebuild. Ambiguous or unsupported evidence fails before capture. The plugin
runs the root's migrations in its own disposable PostgreSQL instance. A rebuild
requires a working Docker-compatible runtime. The plugin resolves separate
Testcontainers, PostgreSQL JDBC, and Liquibase dependencies with pinned
defaults through the project's configured repositories, not the project's test
runtime. It then returns filtered tables for application namespaces and
excludes internal, extension-owned, and Liquibase tables. An empty `namespaces` list
means discover those application namespaces; all returned tables are generated
unless `shareableTables` narrows the output.

With no changelog and no explicit snapshot, the task succeeds as unmanaged and
leaves generated and handwritten sources untouched. An explicit Liquibase JSON
snapshot can be imported with `snapshotFile`, `namespaces`, and
`shareableTables`. Neither path uses a project `DataSource`, project URL,
test runtime, or test/dev lifecycle. Check, test, Review, and Verify never
initiate schema capture.

The private inventory and report remain under `build/topplecat/schema/` and
are not contract inputs. `report.md` is written for an unmanaged module, a
completed refresh, or an inventory with coverage gaps. Discovery, dependency
resolution, container startup, snapshot validation, and source generation can
fail before the task writes a report. Before writing Java, the task resolves
the package and validates generated files, ownership, and cleanup. It replaces
the managed set only after capture and validation succeed, preserving
handwritten and out-of-scope files and the prior generation on failure. Schema
differences and coverage gaps are review information; they do not alter a Gate
verdict or prove business behavior.

### Java build and runtime policy

ToppleCat 0.6.0 builds and runs on JDK 25. All four Java modules
compile with `--release 25`, and Gradle publication metadata advertises JVM 25
for API and runtime variants. The `--release` target controls language, Java
SE API, and class-file output.

The custom contract compiler task calls the daemon's system `JavaCompiler` and
requires a full JDK 25. The adopting project compiles acceptance source with
`--release 25`.

```text
ordinary ./gradlew test
    public project tests + public acceptance methods
    no ToppleCat evidence, custody, review, report, or sealing dependency

./gradlew toppleCatVerify [--test-class fully.qualified.ClassName | --ac AC-...]
    selects only the compiler-defined public Acceptance Methods and public rows
    for the Delivery Scope during discovery, before tests run
    + enabled Hidden Tests, PBT, Mutation Testing, expected consumption
    -> current-run evidence and reports
```

One public `@ToppleAcceptanceTest("AC-...")` binds each Acceptance Condition.
Its body is compiler-checked orchestration: it receives one `ToppleScenario`
plus concrete capability Stages and selects each direct Step. Public typed rows run only in
`PUBLIC_ONLY` mode. Hidden typed rows reuse that same method only in
`HIDDEN_ONLY` mode. Ordinary JUnit tests, including hidden helper tests, are
not ToppleCat gate evidence. The ordinary `test` task still runs the project's
ordinary tests and public acceptance methods. Formal Verify uses a task-local
`PostDiscoveryFilter` during discovery, before tests run. A test must have the
acceptance tag and a compiler-derived method identity in the selected public
contract to pass that filter. Ordinary methods in selected acceptance classes
stay out. A team that needs both outcomes runs both tasks. Setup or lifecycle
failures in selected acceptance execution remain formal failures; Verify
preserves a run-level failure without needing a row identity. Missing, skipped,
or unusable required case evidence cannot pass.

An optional `@Operation` declaration assigns an operation ID, receiver,
method, URI or prior operation's `Location`, content type, and whole expected
keys to a Java Step method. `@OperationInput` binds a case input to a named
operation and location. The compiler rejects ambiguous operation and input
references. A repeated Step method needs a matching positive, one-based
`onCall` for each operation, input binding, and check declaration. An input
binding's `onCall` identifies its Step occurrence, and its `operation` names an
operation declared there. A check's `onCall` selects when its declaring Step
runs. Its `operation` and `otherOperation` can reference observations from
earlier Steps. Every Step carries operation and check collections, including
empty collections when it has no declarations. These declarations and the
checks they affect participate in the current contract definition.

`@OperationCheck` compiles a predicate over selected operation observations.
The Stage records only a selected JSON projection with
`step().observe(operationId, selectedJsonProjection)` while the owning Step is
active. ToppleCat evaluates the checks after that Step method returns normally.
It preserves the operands and outcome with the producing operation and source
declaration. It does not infer transport from annotations, rerun patterns in
the browser, or treat a declared check as consumption of a case expected key.
Only a complete `c.verify` consumes that key. It may run in the Step that
produces the expected key or in a later Step of the same case, but not before
the producing Step starts. A whole-key comparison does not require an operation
observation. Missing observations, invalid types, unresolved operands, and
invalid patterns cannot pass through negation.
There is no compatibility reader for old generated JSON or seals.

`@ToppleProperty` is separate from typed acceptance. It receives
`PropertyTrials`, has one literal existing AC, has no expected-value obligation,
and never enters mutation targeting. Properties are public declarations under
`src/test` and run in their own formal task for the selected ACs.

The Verification Report's completed Property count is a projection of the
Property evidence assessment, not a second report-side calculation. It counts
a selected sealed Property only when one matching `STARTED` event precedes one
matching terminal event for the current run, AC ID, complete Java method
identity, and source digest. Counterexample and incomplete terminal outcomes
still count as completed; their `PROPERTY` Gate verdict remains `FAIL` or
`INCOMPLETE`.

## Independent safeguards

| Capability | Authoritative input | Formal task | Gate |
| --- | --- | --- |
| Hidden Tests | Hidden typed rows | `toppleCatHiddenTest` | `REVIEWER_JUNIT` |
| Mutation Testing | Compiler-emitted public acceptance methods and the fixed managed PIT 1.25.5 matrix | `toppleCatManagedPit` + `toppleCatMutationGate` | `MUTATION` |
| Property-Based Testing | `@ToppleProperty` declarations, generators, current events | dedicated Property task | `PROPERTY` |

The three capabilities are Independent Safeguards: they share only scope,
integrity, reports, and the aggregate verdict. Reviewer custody is used only
for Hidden Tests. A Property result cannot supply Hidden Test coverage. A
mutation result cannot supply Property evidence. Once contract integrity
passes, Hidden Tests and Properties produce their own current-run result even
if Public Acceptance fails. Managed Mutation Testing has one additional
prerequisite: Public Acceptance must pass to establish its baseline. When that
baseline fails, `MUTATION` is `INCOMPLETE` rather than a claim about mutation
detection. `REVIEWER_JUNIT` is `PASS` only when every AC in the delivery has a
current-run hidden typed row; a missing row makes that AC's Hidden Tests and
the aggregate Reviewer JUnit result `INCOMPLETE`. An explicit policy decision
is `DISABLED`.

Formal Verify owns its PIT producer: it pins PIT 1.25.5, passes only the fixed
`topplecat-managed-v1` 12-operator profile, targets compiler-emitted public
Acceptance Methods, requests a non-timestamped XML full matrix, and reruns
without task-output or build-cache reuse. A project PIT task or report never
becomes ToppleCat evidence.

If an application and a dependency both contain a `graphql/` directory,
searching the dependency first can hide the application's schema. ToppleCat
writes PIT's additional classpath in Gradle's `test.runtimeClasspath` order
and appends the JUnit selection service directory last. Sorting absolute
paths would let the dependency cache location change resource precedence.

For progress, a [PIT result listener](https://pitest.org/quickstart/advanced/)
runs on the managed tool classpath. It counts the mutation results delivered
in each callback. The console reports elapsed time and counts at bounded
intervals, without names or values. A batch can take time to arrive. PIT
test units are not a count of mutations. The listener supplies no evidence
and cannot grant a Gate result. The adopting project needs no dependency,
listener registration or logging changes.

When public cases pass but PIT records a failure while checking the original
program, ToppleCat keeps the JUnit result at `PASS` and records Mutation Testing
as `INCOMPLETE`. The report may name the original-program coverage stage only
when current producer evidence confirms it. An unknown interruption stays
unknown. If public acceptance also fails, the report retains both observations
and the aggregate verdict remains `FAIL` because a required check failed.
PIT's JUnit 5 producer cannot select an Acceptance Method by its compiler JVM
descriptor. If a selected delivery would target a test class that also contains
an unselected public Acceptance Method, ToppleCat stops before PIT rather than
let that unselected AC execute. Select every Acceptance Method in that class or
place the selected ACs in a dedicated class.
The managed producer is not a consumer `PitestTask`, so project-wide
`tasks.withType(PitestTask)` conventions remain confined to the project's own
PIT workflow.

Mutation attribution uses PIT's complete `coveringTests`, `killingTests`, and
`succeedingTests` selector matrix. A mutant is mapped only when its selector's
class, method, overload, and full parameter types exactly match a compiled
public Acceptance Method. `coveringTests` supplies contract-scoped execution;
`killingTests` supplies that same method's contract-scoped detection; and
`succeedingTests` remains reviewer evidence. PIT `status`, `detected`, raw
mutator identity, and description stay unmodified. The sole reviewer-only
`topplecat.mutation-results.v1` artifact keeps profile metadata, producer,
unattributed, per-mutator and per-AC outcome summaries, and raw relationships.
An AC with zero covered mutants is a nonblocking attribution gap once another
AC has exact attribution; it never receives inferred credit from Hidden Tests,
Properties, helpers, or another acceptance method.

The reviewer-only mutation evidence also retains PIT's source file, production
class, method and descriptor, line number, bytecode block and index when
provided. The Gradle projection resolves an original source line only when the
configured production sources identify one unambiguous file and line; missing
or ambiguous context remains unavailable. Java builds the per-AC list of
undetected mutations from exact covering and killing relationships. The HTML
renders that assessed list and never recomputes attribution or the Gate. A
globally `KILLED` mutation can therefore remain an undetected detail for an AC
whose own method has no matching kill. Another AC can supply that kill.
These reviewer-only coordinates and details do not enter safe feedback.

## Scope and custody

Check validates the complete executable contract. The compiler captures
declared class and method Javadoc and Review source excerpts from the same
source it uses to resolve Acceptance Methods and Steps. Review binds that
material to the checked ACs, renders one page per matching class, and links
those pages from its index in class-name order. It uses the exact binary name
for a supplied `--test-class`. Each invocation publishes a complete bundle for
its selection. If contract checking or class selection fails, the invocation
does not leave an older bundle at the current Review path. Seal and Reseal
custody all reviewer source and cover the complete contract.

Verify runs every AC by default. A scoped run accepts either `--test-class`
for one declaring class or repeated `--ac AC-...` values. The checked ACs
drive public acceptance, hidden rows, Properties, and Mutation Testing.
`--all-hidden-tests` only broadens hidden typed-row work. The Verification
Report identifies the requested selection and resolved ACs. Class selection
changes execution scope. Review and Verify resolve their own class options
against the same compiler bindings. Integrity still compares the complete
contract.

`--language` is a separate invocation-only presentation input for
`toppleCatReview` and `toppleCatVerify`.
It accepts exactly `en` and `zh-TW`, defaults to `en`, and reaches only the
Reviewer HTML-writing tasks. It is not Gradle DSL configuration, a browser or
operating-system locale, a scope input, or an approval input. Invalid values
fail during command configuration, before a formal Verify run starts.

`toppleCatSeal` stores reviewer-only material under
`~/.topplecat/projects/<sha256-project-key>/escrow/`, along with a mechanical
approval. `toppleCatRestore` exposes it only in a reviewer boundary;
`toppleCatReseal` replaces a restored, rechecked suite. Only the current custody format is supported. Custody is plaintext mechanical storage, not encryption
or a sandbox.

Approval seals compiler-derived acceptance source closure (including resolved
Stage owners), public typed rows,
Property declarations, effective policy, compiler definition,
and project Gradle logic. The source closure includes only sources javac
resolves from acceptance methods and Stage owners; unrelated ordinary tests do
not invalidate it.

## Evidence and information boundary

### Credential masking and contract digests

ToppleCat masks fields named for credentials, such as `password`, `cookie`,
`token`, `apiKey`, and `privateKey`. It also recognizes OAuth `code` and
`state` in URI, query, fragment, form, header, OAuth, and callback contexts,
plus credential syntax in URLs, headers, prose, and diagnostics. Arbitrary
secrets in business fields or custom application and test output may remain
visible. Keep real secrets out of case files and Java source.

Check computes the complete and public definition digests from the original
typed values before masking generated definitions, report evidence, and runtime
Step arguments. The seal uses the public digest and public source hashes. Hidden
rows do not enter that seal. Changing a public credential still invalidates an
existing seal even when generated values display `[REDACTED]`. JUnit continues
to run the original typed rows.

Every formal run starts below `build/topplecat/runs/current/`, discards any
unarchived active workspace, gets a new UUID, and is archived after reports are
written. Stable copies are diagnostic only; they cannot supply missing current
evidence. Gates are recorded in this order:

```text
CONTRACT_INTEGRITY
JUNIT
REVIEWER_JUNIT
EXPECTED_CONSUMPTION
PROPERTY
MUTATION
```

`CONTRACT_INTEGRITY` cannot be disabled. It first runs the current Check to
rebuild the compiler definition. A mismatch prevents downstream work and marks
it `FAIL`; absent or incomplete current proof is `INCOMPLETE`.
When it passes, formal Verify runs public acceptance, hidden typed rows,
Properties, and Mutation Testing in that order, then aggregates expected-value
consumption and writes reports before its one aggregate Gradle failure exit.
If Public Acceptance fails, the managed PIT task may still leave producer
diagnostics, but the Mutation Gate is `INCOMPLETE` because no trustworthy
passing baseline exists.
Verify reuses an existing Mechanical Seal through an internal custody check; it
does not run Review, Seal, or update approval. The integrity comparison always
uses the complete contract, even when Verify later runs a selected AC scope.

- Spec Review is reviewer-only and presents the prepared contract one acceptance class per page before handoff.
- Verification Report is reviewer-only and contains results, counterexamples,
  classifications, replay tokens, and private failures when applicable.
- `agent-feedback.json` has gate-level safe reasons only—no hidden values,
  IDs, paths, source names, tokens, attachments, or raw failures.

Spec Review places authored Javadoc alongside the compiler-derived Steps,
Typed Case Rows, Properties, and assertion source. The index and class pages
open offline. The Review renderer preserves supported Javadoc content and
uses safe text for unsupported markup. Both report bundles are self-contained
and load only bundled assets. Review context is reserved for the Reviewer,
and formal execution results belong in the Verification Report.

Review presents each case in authored BDD order as a complete Given, When,
Then, and And narrative. It shows declared operations, case inputs, expected
keys, and check operands with links to their Java declarations. Review shows
what the contract declares before a test runs. Verify records which operation
was observed and whether each Java predicate passed. A method or parameter
declaration cannot prove what the client sent on the wire. See the
[authoring guide](guide/authoring.md#declare-operations-and-checks) for the
Java declarations and runtime boundary.

## Supplemental API descriptions

The Gradle plugin can match a selected operation with local Spring MVC and
OpenAPI annotations in compiled main classes. The concrete controller method
remains the Spring registration identity. A directly implemented local
controller interface can supply operation summary and header text when its
mapping method matches by name and JVM descriptor. A request or response DTO
supplies direct record or plain public bean property text. Bean properties
require a public getter and request properties also require a setter. Same-name
`@JsonProperty`, `@Valid`, and `@NotNull` are supported. Renamed, ignored,
hidden, conflicting, or ambiguous properties are omitted. For GraphQL, it can
match a direct named query reference in a checked
Step with the effective public query resource and a local GraphQL schema. The
report receives only safe text tied to the matched operation, input, expected
field, or recorded observation. It does not receive a copy of the API
documents or a description catalog.

Spec Review considers a standalone interface only when no controller route
matches the method, path and request format. A hidden, conditional or
ambiguous controller match blocks that fallback. The plugin reads class
files from the same module without loading application classes. It excludes
interfaces claimed by implementations or subinterfaces. A unique eligible
declaration contributes the simple interface and method names to its safe
notes. The report shows that source once per operation. These names and
descriptions stay outside the Executable Contract and Gate evidence.
Verify always uses controller matching, even with an empty registry.

When Spring adds a prefix such as `/tenant`, a controller's compiled path
alone may be insufficient. Spec Review stays static. For public verification,
the plugin selects eligible operations from the checked definition. If the
test runtime includes Spring Test and Spring MVC, an isolated listener can
read the existing mapping registry before the acceptance method runs. It
does not create a context, resolve a controller, generate a springdoc document
or inspect HTTP traffic. Spring libraries are compile-only inputs for this
listener. Ordinary tests and reviewer-only execution keep their classpaths.

The lookup plan carries method identities and route declarations without
case values. Each invocation writes a separate record for the current run.
The plugin checks the run ID, public definition digest, selected AC, exact
Acceptance Method and operation positions against the checked definition.
It requires the expected number of public invocations and agreement on the
handler for a given operation. The same compiled-class reader checks that
handler and supplies the text. An ambiguous registration suppresses the
match. An unavailable listener leaves the static reader in place. The
run-local files have no role in a Gate verdict or future Spec Review.

Spec Review presents the description as sourced interface text beside the
authored operation declaration. Review does not run the client or establish
that the declaration was followed. Verification Report adds a description
only after the current full-contract integrity comparison passes and the
current public query source matches the approved bytes. Expected and observed
values still come from the Typed Case Row and the project test's recorded
comparison. Description text never enters the Executable Contract, Mechanical
Seal, Current-run Evidence, Gate results, or safe agent feedback.

For a checked public Step, the plugin resolves Java method symbols and
constant names for `GraphQlClient.documentName` and `ToppleGraphQl.document`.
The latter reads the named test file for any client. The JUnit reader and
Gradle inspection share name, extension, size and UTF-8 rules for this explicit
selection. The plugin requires the public source and compares it with the
processed and runtime resources before sealing. A dynamic explicit selection
cannot be sealed. Ordinary reads, same-named methods on unrelated types and
deferred calls do not identify a document. No HTTP interception is involved.

Spec Review can disclose confirmed public GraphQL query filenames once per
relevant AC, with their Step references. If a file cannot be confirmed, the
disclosure names its Step. It does not claim that a request was sent.
Verification Report identifies those files as matching the seal only after
successful current full-contract integrity comparison. It does not show query
contents or absolute paths.

The Mechanical Seal protects the checked contract, its verification policy,
and confirmed test-side GraphQL query files. Controller annotations and main
GraphQL schema descriptions supply optional context and do not affect the
Mechanical Seal. If a confirmed protected query changes, Verify stops before
JUnit and reports the integrity difference. If the plugin cannot establish
the current query source, it also stops before JUnit because it cannot make a
trusted integrity comparison. An absent reader or unsupported API text only
omits that description. The [authoring guide](guide/authoring.md#reuse-api-descriptions-in-bdd-reports)
lists supported matches, omissions, and the mixed example.

Class Javadoc may describe evidence context, an authored model, and an ordered
business flow. The renderer preserves these structures in source order. Class
navigation uses authored headings and table captions. AC references link only
when the checked compiler projection contains that AC, and the label includes
its authored Scenario title when available. Unmatched references remain
literal. This navigation does not derive coverage or rules from prose.

For valid JSON objects and arrays in Javadoc code blocks, the offline renderer
adds display whitespace and syntax colors while preserving the source token
sequence, including duplicate keys, key order, string escapes, and exact number
spelling. Unrecognized examples stay as text. An explicit Markdown
`http` fence with a recognizable start line and headers has an additional
view of its start line, ordered headers and body. The original stays available.
Review resolves Step source links by compiler identity and displays only
argument pointers present in that row. It never infers transport details
from field names or reads network traffic. Tables and code
preserve authored order and stay horizontally scrollable within their own
blocks on narrow screens. No relationship, key, guarantee, or assertion is
inferred from the rendered context.

Compiler source descriptors keep the raw Javadoc string and append a `ReviewDocument`. It contains same-class link
ranges and ordered table, column, and constraint records. A link records its
UTF-16 `[start, end)` offsets in that raw string, its AC ID, and authored label;
an unresolved reference has an empty AC ID. The renderer uses these checked
records without copying AC definitions or accepting user HTML. This does not
change the executable contract or the source text that participates in the
Mechanical Seal.

The report-writing seam selects one complete English or Traditional Chinese
catalog and writes matching `lang="en"` or `lang="zh-TW"` metadata. Catalog
entries cover ToppleCat-owned headings, controls, accessibility prose,
explanations, empty states, and fallbacks. Compiler-owned Scenario phases have
one-to-one localized labels, while authored `@DisplayName`, `@As`, Property
titles, selected Markdown, case data, raw failures, AC IDs, Gate names,
verdicts, and PIT producer values remain the original bytes. Presentation
metadata and catalogs do not enter report `data.json`, evidence, approvals, or
safe agent feedback.

Verification Report leads with the aggregate conclusion, selected-AC counts,
and Needs Attention list. Its main summary presents Contract Integrity once:
on pass, it says the complete executable contract matches its Mechanical Seal;
on a mismatch or missing integrity proof, it says downstream AC work did not
run. Each AC card keeps that global result out of per-AC failure presentation
and presents Public Acceptance, Hidden Tests, Expected Result Check,
Property-Based Testing, and Mutation Testing in that order.
The Java report projection assigns each safeguard both its canonical Gate
verdict and a stable reader outcome and reason. The offline renderer localizes
those reader fields; it does not derive their meaning from a verdict or parse a
producer reason. In the key-result grid, a failed or incomplete safeguard spans
the visual focus and repeats that reader-safe reason, while the fixed five-item
order and all evidence values remain unchanged. Canonical reasons remain
available in collapsed technical evidence.
The AC workspace uses the available main report column on wider screens while
Spec Review keeps its prose-oriented measure; narrow screens remain one column.
When a `ToppleCase.verify(...)` comparison differs, the active compiler Step
receives reviewer-only structured expected/actual field differences; that data
never enters evidence feedback for the implementation agent.
For an AC without operation declarations, a failed case presents input and
those structured differences before its collapsed complete expected value,
Scenario execution details, Step values, and raw failure. An operation-bearing
AC presents its case narratives in authored BDD order. Each case keeps bound
inputs, expected groups, and checks beside the declared operation that owns
them. Unbound inputs and expectations remain visible as case data and do not
imply transport. A failed check records the producing operation, compared
values, recording Step, and Java declaration. Authored JSON paths and values
remain unchanged. Missing and skipped check records stay distinct and never
count as passes.

The Verification Report renderer keeps disclosure state in memory for the
current page only. Each AC has an always-visible key-result layer and a
controlled reader-detail region. For ACs with admitted operation declarations,
the report opens all case narratives on load in authored order. Other ACs keep
the summary-first entry. The existing AC and report-wide controls can collapse
or reopen those reader regions. Complete expected data, execution details, raw
failures, canonical Gate evidence, producer details, and PIT evidence remain
independent nested disclosures. Report-wide expansion schedules bounded
browser batches, reports completed ACs, and can return the list to key results.
These display states do not change the report model or any evidence artifact.

The report’s reading toolbar and active AC identity row use platform sticky
positioning when available and remain ordinary document-flow controls when it
is not. Local, global, and fragment-driven actions share the same disclosure
state so labels, `aria-expanded`, focus, and target visibility stay aligned.
Ancestor expansion happens before linked navigation, and scroll anchoring
keeps the operated AC in view. These are presentation behaviors only: they do
not alter `data.json`, Current-run Evidence, the Mechanical Seal, Gates,
reviewer custody, or safe Implementation Agent feedback.

For a completed mutation assessment the Java report projection counts a PIT
record once by its ordinal, even if several ACs cover it. Two records at the
same source location remain distinct. The summary separates all producer
entries, entries with an exact public attribution, and distinct entries
missed by at least one method. Each covered AC lacking its own detection
also contributes one AC detail. Thus a single mutation may appear in several
ACs and a `KILLED` mutation can appear under a different AC. Only an exact
matched killing method identifies another AC. A missing kill does not show
that execution finished normally. Raw statuses and `detected` remain intact.

The report displays this assessment only for usable results after a passing
baseline. Disabled or incomplete evidence never looks like zero missed
changes. Raw producer output may still be inspected independently. The
browser localizes the Java projection without reassigning credit. Long
identifiers wrap in expanded technical prose. Wide code and tables retain
local scrolling.

The Verification Report bundle uses one static, reusable information-control
pattern for the initial Mutation Testing explanations. Each native button is
paired with a localized explanatory region through `aria-expanded`,
`aria-controls`, and `aria-describedby`; hover and focus show a transient
explanation, while click or tap pins it until Escape or outside interaction
closes it. Only one popover is open at once, and placement is constrained to
the viewport. This is reviewer-only presentation: it does not eagerly
materialize lazy cases or alter `data.json`, Current-run Evidence, the
Mechanical Seal, Gates, Reviewer Custody, or safe Implementation Agent
feedback.

Direct `toppleCatCheck` logs reviewer-only, non-blocking Contract Quality
Advisories about hidden expected-output shapes and opaque identifier literals,
and Spec Review displays them in its reviewer report. The Check that runs
inside formal `toppleCatVerify` suppresses advisory output. Advisories do not
enter the ContractDefinition, Mechanical Seal, Verify evidence, Verification Report,
`agent-feedback.json`, or any Gate.

The aggregate verdict is `PASS`, `FAIL`, or `INCOMPLETE`. ToppleCat records
`PASS` only when every required Gate passes in the current run. That verdict is
contract evidence, not an acceptance recommendation, proof that the selected
business rules are complete, or organizational approval. Individual gates may
also be `DISABLED` or `NOT_APPLICABLE`; neither is a passing result.

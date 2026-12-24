# Verification and evidence

This guide is also available as the [official English technical documentation](https://topplecat.samzhu.dev/docs/verification-and-evidence/)
and [Traditional Chinese documentation](https://topplecat.samzhu.dev/docs/zh-TW/verification-and-evidence/).

ToppleCat verifies an executable Java/JUnit acceptance contract. It does not
select the current work, manage delivery history, grant organizational approval,
or provide an operating-system security boundary.

## Java compatibility boundary

Run the Gradle daemon on a full JDK 25. ToppleCat uses its system compiler.
Both the framework and the adopting project's acceptance source target
Java 25. The [authoring guide](authoring.md) describes structured Java
documents, typed case rows, and the offline Spec Review projection.

## Reviewer workflow

```bash
./gradlew toppleCatCheck
./gradlew toppleCatReview
./gradlew toppleCatSeal
./gradlew test
./gradlew toppleCatVerify
```

Plain Review writes a reviewer-only index with a page for every Java class
that declares an Acceptance Method. Run
`./gradlew toppleCatReview --test-class example.CheckoutAcceptanceTest`
to produce one class page. The selector is the exact binary class name.
Check validates the complete executable contract. Seal and Reseal always
custody the complete reviewer source and cover the complete contract.

Verify without a selection is the normal full-contract command for CI.
To focus on part of a delivery, use one `--test-class` or repeat `--ac`:

```bash
./gradlew toppleCatVerify --test-class example.CheckoutAcceptanceTest
./gradlew toppleCatVerify --ac AC-CHECKOUT-THRESHOLD --ac AC-CHECKOUT-VIP
```

Both forms limit public acceptance, Hidden Tests, PBT, and Mutation Testing to
the selected ACs. The report names the source of the selection and lists its
AC IDs. Beside a scoped `PASS`, it says that the result covers only those ACs
and does not mean the complete executable contract passed. `--all-hidden-tests`
widens only hidden typed rows.
PIT cannot express a compiler JVM descriptor when selecting JUnit 5 tests. If
one selected AC shares its test class with an unselected public Acceptance
Method, formal Verify stops before PIT rather than run that class ambiguously.
Select every AC in that class or place the selected methods in a dedicated
class.

The public acceptance step in Verify selects the public Acceptance Methods
and Typed Case Rows in that Delivery Scope during discovery, before tests run.
Ordinary tests stay out, even when they share a selected acceptance class. The
project's ordinary `test` task still runs public acceptance and ordinary tests
together.
For example, if all
three workspace cases pass and a separate table test fails, Verify reports the
three selected cases and makes no claim about the table test. Run both tasks
when you need both results. If the adopting project's workflow requires the
full project test suite, keep `./gradlew test` in that workflow. Scoped Verify
does not replace it.

The Reviewer may add `--language zh-TW` to Review or Verify to
render ToppleCat-owned Reviewer HTML in Traditional Chinese; `en` is the
default. The choice is made again for each report invocation and does not enter the Seal or
verification policy. Only `en` and `zh-TW` are valid; a blank or unsupported
explicit value fails before formal verification begins.

`toppleCatRestore` is a reviewer-only recovery and editing command. To revise
custody, use:

```text
toppleCatRestore
    -> edit src/hiddenTest
    -> toppleCatCheck
    -> toppleCatReview
    -> any external organizational review
    -> toppleCatReseal
```

The Mechanical Seal includes the ToppleCat version. Before upgrading, the
Reviewer restores the complete reviewer source with the installed version
in a protected checkout. Keep a private backup. Upgrade the plugin and JUnit
library together, rerun Check and Review, and inspect the entire contract
before an authorized Reseal. Verify never updates the seal. There is no
automatic migration of older custody formats. If the old state cannot be
read, recover the approved source with its original tools before preparing a
new reviewer state.

## Independent formal work

`./gradlew test` is ordinary development feedback. It runs public project tests
and public acceptance methods, but produces no formal ToppleCat evidence.

`toppleCatVerify` creates a fresh formal public acceptance run and evaluates
the enabled safeguards independently:

| Capability | Evidence that can pass its gate | Cannot be supplemented by |
| --- | --- | --- |
| Hidden Tests | Executed hidden typed rows for the selected ACs | Properties or mutation reports |
| Mutation Testing | A passing Public Acceptance baseline and a current usable producer report attributed to public acceptance methods | Hidden rows or Properties |
| Property-Based Testing | Current matching Property events and JUnit XML | Hidden rows or mutation reports |

For example, if a selected delivery has five Properties but one has only a
terminal event or a stale digest, the Verification Report says four Properties
completed and `PROPERTY=INCOMPLETE`. A Property counts once only when its
current sealed AC ID, complete Java method identity, and source digest have one
matching `STARTED` event followed by one matching terminal event. Completion is
separate from outcome: a counterexample and an incomplete terminal outcome both
count as completed while the Gate remains `FAIL` or `INCOMPLETE`.

If Hidden Tests are enabled and a selected AC has no executed hidden row,
`REVIEWER_JUNIT=INCOMPLETE`. A Property may run and pass at the same time, but
it cannot change that result. A team choosing PBT without hidden rows
must explicitly disable `hiddenTests`, reseal the policy, and receives
`REVIEWER_JUNIT=DISABLED` with the actual `PROPERTY` result.

Mutation Testing has a different prerequisite: Public Acceptance must first
pass. If a public example already fails, `MUTATION=INCOMPLETE`; a temporary
PIT run cannot establish whether the unchanged public Acceptance Method would
have caught a separately changed production behavior. Any available PIT output
stays reviewer technical context and does not become a Mutation Gate verdict.

PIT can also fail while checking the original program after Public Acceptance
passes. The report preserves the passing public cases and explains that PIT
could not complete its baseline run. The machine evidence records
`JUNIT=PASS` and `MUTATION=INCOMPLETE`. An AC with no failed check remains
`NOT_REPORTED`; the report explains the missing mutation evidence without
changing its recorded case statuses. If a public case also fails, the report
keeps both observations and the required failure makes the aggregate verdict
`FAIL`.

For the managed PIT profile, a completed matrix with zero mutants leaves
`MUTATION=INCOMPLETE` because no mutation could be assessed. A missing detection on a usable matrix means an exactly
attributed method covered a change without a matching kill. Missing, stale, damaged, interrupted, or otherwise
unusable matrix evidence is also `INCOMPLETE`. PIT's official outcome names
remain unchanged. A nonzero process exit by itself does not identify a failed
case or a PIT stage.

Formal Verify uses only ToppleCat's managed PIT 1.25.5 producer. It targets
compiler-emitted public Acceptance Methods, fixes the
`topplecat-managed-v1` 12-operator profile, and writes a non-timestamped XML
full matrix containing PIT's `coveringTests`, `killingTests`, and
`succeedingTests` groups. A project `pitest` task, custom producer task,
consumer `targetTests`, and consumer report path are not configuration inputs
for ToppleCat evidence. Before every formal run, ToppleCat clears its internal
PIT XML and prior current workspace, then disables task-output and build-cache
reuse for both the producer and Gate. The XML, v1 result, completion marker,
evidence, and report therefore belong to the same run.
Project-wide `tasks.withType(PitestTask)` conventions apply only to the
project's own PIT tasks; they cannot rewrite the formal managed producer.

The fixed profile contains these exact PIT operator IDs:

```text
TRUE_RETURNS
FALSE_RETURNS
PRIMITIVE_RETURNS
EMPTY_RETURNS
NULL_RETURNS
REMOVE_CONDITIONALS_EQUAL_IF
REMOVE_CONDITIONALS_EQUAL_ELSE
REMOVE_CONDITIONALS_ORDER_IF
REMOVE_CONDITIONALS_ORDER_ELSE
CONDITIONALS_BOUNDARY
VOID_METHOD_CALLS
MATH
```

ToppleCat attributes a result only to the exact public Acceptance Method whose
class, method, overload, and parameter types match the PIT selector.
`coveringTests` says the method ran against that mutant; `killingTests` says
that same method detected it. If PIT produced mutants but none can be exactly
attributed to any public Acceptance Method, the Mutation Gate fails
(`MUTATION=FAIL`). Once at least one mutant is exactly attributed, any remaining
unattributed mutants stay in reviewer evidence and do not directly affect the
Gate. Each selected AC with covered mutants must have its own public Acceptance
Method detect every mutation attributed to that method. One AC cannot supply
detection credit to another, and there is no percentage threshold or
project-wide mutation score. An AC with no covered mutant is an attribution
gap: once another AC has exact attribution it is nonblocking and the reviewer
report says `此 AC 沒有取得本次 managed mutation profile 的歸因證據，需要 reviewer 判斷。`
Missing, malformed, interrupted, stale, profile-mismatched, or non-full-matrix
producer evidence makes Mutation Testing incomplete. PIT's own
status, `detected`, raw mutator, and description remain visible without being
turned into a ToppleCat score.

Contract integrity is the only precondition. Verify first runs the current Check
to rebuild the compiler definition it compares with the Mechanical Seal. If it
is `PASS`, Verify runs public acceptance, hidden typed-row retest,
Property-Based Testing, and Mutation
Testing in that fixed order. Hidden Tests and Properties remain independent
when Public Acceptance finds a problem; Mutation Testing instead records its
baseline as unavailable. JUnit-like tasks retain XML and sidecars after
assertion failures. The report waits for all enabled safeguards or their
explicit interruption, aggregates expected consumption, writes evidence,
reports, and safe feedback, re-hides reviewer source, and only then fails
Gradle for an aggregate `FAIL` or `INCOMPLETE`.

An interrupted task is `INCOMPLETE`; a completed task with missing or malformed
current-run evidence (including JUnit runtime sidecars) is also `INCOMPLETE`.
Each run discards an unarchived active workspace before it starts. Stable copies
and archives are never inputs to a later verdict. Property feedback distinguishes a discovered
counterexample from an incomplete task or damaged evidence. Mutation feedback
likewise distinguishes surviving mutants from an incomplete task or missing /
damaged producer evidence.

## Gates and verdicts

Every formal run records this fixed gate order:

```text
CONTRACT_INTEGRITY
JUNIT
REVIEWER_JUNIT
EXPECTED_CONSUMPTION
PROPERTY
MUTATION
```

Each gate is `PASS`, `FAIL`, `INCOMPLETE`, `DISABLED`, or `NOT_APPLICABLE`.
Contract integrity is mandatory and cannot be disabled. `DISABLED` is an
explicit sealed policy decision; `NOT_APPLICABLE` is an enabled safeguard with
no applicable declaration. Neither is presented as a pass.

The aggregate evidence verdict is only `PASS`, `FAIL`, or `INCOMPLETE`. `PASS`
means every required Gate passed under the sealed policy in this run; it does
not mean that the Spec contains every business rule or that the delivery has
organizational approval.
`toppleCatVerify` and `toppleCatReport` finish evidence, reports, safe feedback,
and rehide before failing Gradle for an aggregate `FAIL` or `INCOMPLETE`.

Contract integrity seals the compiler-derived acceptance source closure, public
typed rows, project Gradle logic, semantic definition, and effective verification
policy for the complete contract. It excludes production source and unrelated
ordinary tests. An approval mismatch is `FAIL`; missing current approval is
`INCOMPLETE`. Verify uses only an existing Mechanical Seal and records that its
approval was not updated. If none exists, run `toppleCatSeal` before Verify;
Verify never creates approval. Downstream gates then do not run and are
recorded `INCOMPLETE`; no earlier artifact fills a gap.

## Reports and information boundary

| Artifact | Purpose | Audience |
| --- | --- | --- |
| Spec Review | Class Javadoc and bound executable material before handoff | Reviewer only |
| Verification Report | Current formal-run conclusion, failure-first diagnostics, and private evidence | Reviewer only |

Their stable paths are respectively:

```text
build/topplecat/reports/review/index.html
build/topplecat/reports/verification/index.html
```

Verification Report can show Property classifications, generator choices,
shrunk counterexamples, replay tokens, and the reviewer-only PIT attribution
matrix. It also shows disabled safeguards as `DISABLED`. Spec Review may show
non-blocking expected-output quality advisories. There is no public HTML report
for an actual delivery; the separate project page may instead use clearly
labelled, fully synthetic red-team demonstrations for human product education.
The optional JUnit cart-orders learning project is different: every route uses
only synthetic teaching material and retains its local report under
`build/topplecat/demo-reports/<lesson>/index.html`. It is not published by the
site or a report from an actual delivery.

`agent-feedback.json` never exposes reviewer case IDs, values, source names or
paths, Property trial material, tokens, attachments, raw private failures, or
quality-advisory output.

### Hidden-test failure output

The managed `toppleCatHiddenTest` task suppresses per-test console details at
normal and `--info` log levels.

Private JUnit XML, local Gradle reports, and Reviewer HTML can still contain
reviewer-only IDs, observed values, and raw failures. Keep those outputs in
Reviewer custody. Share only established public material.

The build owner remains responsible for custom output, listeners, logging,
external build scans, and verbose debug output.

### Reading one AC

Each AC first shows a five-part summary: Public Acceptance, Hidden Tests,
Expected Result Check, Property-Based Testing, and Mutation Testing. The
reader-facing labels mean:

- **Passed:** the available result satisfied this safeguard.
- **Problem found:** a completed check found a mismatch or weakness.
- **Comparison completed:** authored expected values were compared with actual
  values. This does not say they matched; Public Acceptance and the difference
  table answer that question.
- **Unable to assess:** trustworthy current-run evidence was not sufficient for
  this safeguard. The explanation states why.
- **Disabled / Not applicable:** sealed policy disabled the safeguard, or no
  declaration/evidence applied to this AC.

For a failed case without operation declarations, read `Input` first and then
`Expected compared with actual`. The table preserves the authored field path
and shows expected and actual side by side. For an operation-bearing AC, read
each case as a complete BDD narrative. Bound inputs, expected groups, and
checks appear with their operation in authored order. Unbound inputs and
expectations remain visible as case data, not implied transport. Complete
expected data, Scenario execution Steps, values passed to Steps, raw failures,
canonical Gate verdicts, and producer details remain available in collapsed
sections.

An operation-check mismatch fails the owning Step as an ordinary JUnit failure.
It contributes to Public Acceptance and the existing `JUNIT` Gate. It does not
add a Gate or a separate case status. Review lists cases in authored BDD order
and shows declared operations and checks without claiming they ran. Verify
keeps the current AC status and all five safeguard outcomes visible. For an AC
with admitted operation declarations, Verify opens every case narrative in
authored BDD order. A failed check shows its recorded operands, producer
operations, recording Step, and Java declaration. A missing or skipped
comparison stays identified as missing or skipped and never appears as a pass.
Verify shows only recorded observations and results. It never runs Java
patterns in the browser. Raw failures, Gate evidence, and producer details stay
collapsed.

When an operation-bearing case's current-run step record is missing, JUnit XML
shows all selected cases passed, and no other safeguard failed, the affected AC
remains `NOT_REPORTED` and the aggregate verdict is `INCOMPLETE`. The report
preserves every XML case status, and each other fully observed AC keeps its own
status.

If the profile's observed `username` differs from the declared login input,
the failure summary identifies the POST's form field and links to that input.
It reports the test's observation separately. A field name alone cannot
establish how the response was encoded.

Reports can add safe descriptions from matching local OpenAPI annotations or a
confirmed GraphQL query and schema. The label names the source. Descriptions
explain interface fields. Typed Case Rows supply expected values, and the
project test supplies observations and comparisons. Review shows declarations
before execution. A source such as `WorkspaceApi#add` with an unconfirmed
registration means Review found an interface declaration. Verify never uses
that fallback, even if the public test has no Spring context. Adding a
controller or editing an API description alone leaves the Seal unchanged.
A profile summary can appear only in Verify if the public
test's existing Spring MVC registry resolves a path prefix. A registration
does not establish which request ran. Read the recorded check for that.
Verify adds descriptions only after full-contract integrity passes, even
for a scoped Verify. The [authoring guide](authoring.md#reuse-api-descriptions-in-bdd-reports)
lists the matching limits and explains which declarations need independent
project-side observations.

Spec Review can show one optional disclosure per relevant AC naming confirmed
public GraphQL query files and their Step references. It lists each filename
once. If a file cannot be confirmed, the report names the Step. This identifies
test resources and does not say an HTTP request was sent. Verification Report
may describe the same files as matching the seal only after the current
full-contract integrity comparison succeeds. It does not expose query contents
or absolute paths.

In the workspace sample, a matching `Create.graphql` file can still accompany
a wrong `variables.title`. The Step reads the request body written by the
client. Its operation check compares that title with the case input. The
separate response comparison can pass even when the request check fails.
See [how to select and check a document](authoring.md#graphql-matches).

For example, `acct-other` can pass the synthetic `acct-[a-z]+` full match and
still fail equality with the independent `acct-bob` account readback. Verify
keeps those as separate results and links the failed comparison to its values
and Java declaration, even when the readback happened in a later Step.

Each `@OperationCheck` runs after its declaring Step body returns normally.
Missing observations or operands, an invalid JSON type, and a bad pattern fail
closed. Negation does not turn any of those conditions into a pass. An
operation declaration cannot prove that a request used the named receiver or
transport. The test owns that observation. Reports use the Step's selected JSON
projection and safe diagnostics. Do not include credentials, cookies, OAuth
codes, state values, or raw exceptions that may contain them. See the
[authoring guide](authoring.md#declare-operations-and-checks) for operation
declarations and predicate semantics. Masking cannot scrub source files,
custom test output, or arbitrary unrecognized values. See [Credential masking
and contract digests](../architecture.md#credential-masking-and-contract-digests).

Every AC keeps its ID, title, status, plain-language result, and all five
safeguard outcomes visible on report load, including `FAIL` and `NOT_REPORTED`.
A safeguard that found a problem or could not be fully assessed states its
recorded reader-safe reason in the key-result layer. For an AC with admitted
operation declarations, all case narratives start open in authored BDD order.
Other ACs start at the key-result layer. **This AC: key result only** closes
just that AC. The AC control can reopen it. Complete expected data, execution
details, raw failures, Gate evidence, and producer details stay independently
collapsed.

The AC list has a sticky reading toolbar. **Expand all ACs** performs the same
reader-level expansion in bounded browser-scheduled batches and announces
completed ACs as `Expanding X of N`. While it runs, **Stop and show key
results** cancels pending work and returns every AC to key-result-only state.
After completion, **All ACs: key results only** collapses the complete list.
Bulk progress counts fully expanded ACs, not scheduled cases; an interrupted
operation never changes verification evidence or claims that all ACs opened.

Needs Attention links, safeguard links, and URL fragments reveal the AC and
any required nested disclosure before positioning the target. A fragment that
targets technical evidence opens only that disclosure path; unrelated
technical evidence remains closed. The global toolbar and active AC identity
row preserve the reading context, and the controls are native keyboard
buttons with localized English and Traditional Chinese labels. Disclosure
state is not persisted across reloads.

### Reading Mutation results

Orders over 100 get a discount of 10. One AC checks that 120 becomes 110.
A second AC checks that an order of 100 has a nonnegative total. Both run
the same calculation. Suppose PIT makes two changes, one at a time.

| Temporary change | PIT outcome | What the Reviewer sees |
| --- | --- | --- |
| Remove the discount | `KILLED` | The exact check detects it. The nonnegative check misses it. |
| Include orders exactly at the threshold | `SURVIVED` | 120 still becomes 110. Both 90 and 100 satisfy the second check. |

The Verification Report shows **two distinct changes** missed by at least one
AC and **three AC entries**. The second change appears under both ACs.
Neither count measures defects in the original program. The second AC
cannot borrow the first AC's detection. Each selected AC with a missing
detection fails the Mutation Gate under the existing policy.

Start at the top of Verification Report. The PIT totals count each reported
mutation once. The attribution counts cover the subset mapped to at least
one exact public Acceptance Method. The distinct missed count includes a
mutation once if any of those methods lacks detection. The AC detail count
includes every such method and mutation pair. Filtering the displayed AC
cards does not change the scope of this run.

Read [PIT's outcomes](https://pitest.org/quickstart/basic_concepts/) alongside
the exact method evidence.

| PIT status | What to check |
| --- | --- |
| `KILLED` | A test detected the change. Check which method did. A different AC gets credit only for its own detection. |
| `SURVIVED` | The covering tests did not detect the change. Compare the selected inputs and assertions with the changed behavior. |
| `TIMED_OUT` | Execution exceeded its time limit. Investigate timing separately. A timeout cannot establish that a method passed or detected the change. |
| `NO_COVERAGE` | No test exercised the affected line. Check whether the behavior belongs to the selected rules. |
| `RUN_ERROR` | PIT encountered an error while testing this change. Inspect this run's technical evidence. The status alone cannot establish what failed or whether any AC detected the change. |

Other PIT results retain their recorded names. The technical disclosure
preserves the raw `detected` flag, original identifiers, descriptions and
selector relationships. A `KILLED` status alone cannot identify another AC.
Each AC lists only its own missing detections. Open a detail to see what
changed and where. An exact replacement requires a supporting description
and an unambiguous source line. Those details stay in the Reviewer report.

A failed public baseline or an incomplete, disabled or unavailable result
does not supply a mutation assessment. Read the stated reason. Any remaining
PIT diagnostics are technical context only. If no AC can be matched to a
nonempty matrix, the Mutation Gate fails for missing attribution.

During a long `toppleCatVerify`, Gradle prints elapsed time
and the number of results received from PIT. Batches can arrive unevenly.
Wait for the current report and `evidence.json` before judging the run.

The report places a compact `ⓘ` button beside Mutation Testing and the initial
card terms **attributed changes**, **undetected mutation**, **original source
line**, and **descriptor**. Hover or keyboard focus shows a short explanation;
click or touch activation pins it, opening another control replaces the prior
one, and Escape or outside interaction closes the pinned explanation. These
controls are localized with the report language, stay within the viewport on a
narrow screen, and supplement rather than replace the visible result. Opening
or closing one does not expand cases, open technical evidence, change fragment
navigation, or change any evidence artifact. If scripting is unavailable, the
existing result and long-form explanation remain readable.

`build/topplecat/evidence.json` is the machine verdict for the current run.
Each run starts in `build/topplecat/runs/current/`, receives a fresh UUID when
archived, and retains only a small recent archive set. Stable copies are for
inspection, never inputs to a later verdict.

Spec Review renders Javadoc and checked executable material one Java
acceptance class per page and labels the contract as prepared for execution. Verification Report starts
with pass, fail, or unavailable evidence, then lists the selected ACs needing
attention before the complete AC list. Each AC keeps the fixed order Contract
rule and result, Public Acceptance, Hidden Tests, Expected Result Check,
Property-Based Testing, and Mutation Testing. A collapsed technical section
preserves the canonical Gate names and evidence. A field-level expected/actual
comparison is the first diagnostic content inside a failed case, before
collapsed execution details. It is reviewer-only context for the failed
compiler Step and does not alter the JUnit assertion or Expected Consumption
result.
On a wide display, the AC list uses the available report workspace so a Reviewer
can compare its five sections without horizontal page overflow; the same view
collapses to one column on narrow screens. Spec Review keeps its separate,
readable prose width.

Follow a case from Examples to its Scenario. Check the argument path and
Java Step source to learn where a value went. A missing header in an HTTP
example only means the author did not show it. In Verify, compare each
recorded difference with the Step that recorded it. A missing field, JSON
`null` and an empty string `""` have different meanings. A successful check
of a computed flag establishes only the predicate implemented in Java.

Contract Integrity is shown once in the main summary, not as a failure of every
AC. When the checked contract matches its Mechanical Seal, the summary says so.
When it does not—or ToppleCat lacks trustworthy current integrity evidence—the
summary says downstream AC work did not run; unexecuted ACs are not presented as
functional failures.

Both HTML bundles are offline and self-contained. Spec Review renders common
Javadoc markup such as headings, paragraphs, lists, tables, code, and safe
links. Unsupported markup has a visible fallback. Reports load bundled assets.

An acceptance class may reference shared Java table definitions with
`@SpecTables`. Each Spec Review page links to the tables it references. A table
links back only to the Specs included in the selected bundle, so selecting one
class does not reveal unrelated acceptance classes. Review reads referenced
Java sources from the working tree, including uncommitted changes. A preview
shows the prepared model and links; it does not approve the model or establish
database behavior. The [authoring guide](authoring.md#share-table-definitions-and-refresh-them)
describes how to generate and inspect those sources.

Class Javadoc can explain an authored data model, evidence sources, and an
ordered flow. The page keeps that explanation beside the compiler-described
Scenario, Typed Case Rows, and assertion source. It does not turn prose into
rules or outcomes. The class navigation uses authored headings and table
captions. AC links come only from ACs in the checked compiler projection and
show the authored Scenario title when available; unknown AC references remain
literal text.

The renderer keeps table captions with their tables, preserves column and row
order, and lets wide tables and code scroll within their own blocks on narrow
screens. Authors state constraints and relationships; the renderer does not
infer them. A JSON object or array in a Javadoc code block receives readable
indentation and token colors without changing its keys, order, string escapes,
or numeric spelling. Invalid JSON and non-JSON examples remain as authored.
Javadoc is escaped as text outside its supported markup, including any literal
Java Unicode escape sequence. The same content remains available offline in
English and Traditional Chinese, in light and dark themes.

The [synthetic sign-in example](../examples/spec-review-reading/README.md)
builds a review page with two six-column dictionaries, source notes, two
covered ACs, one pending branch, and separate response and synthetic-store
checks. Its generated page stays in the example project's ignored `build/`
directory.

Each bundle declares the selected `lang` value and localizes every
ToppleCat-owned heading, control, accessibility label, explanation, empty
state, and fallback. The authored Javadoc, `@DisplayName`, `@As`, Property
title, Typed Case Row values, Gate identifiers and verdicts, PIT status,
mutator, selector, producer description, and raw failure remain verbatim.
The presentation choice is absent from the report JSON, Current-run Evidence,
and `agent-feedback.json`; it cannot change a Gate verdict or seal integrity.

## Custody boundary

Seal stores reviewer-only source below
`~/.topplecat/projects/<sha256-project-key>/escrow/`. This is plaintext
mechanical custody—not encryption, a sandbox, or protection from a process
running as the same OS user. A public handoff must exclude reviewer source,
custody state, build artifacts, and any Git history containing reviewer
material. `./gradlew clean` does not delete reviewer custody.

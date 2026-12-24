# Review and report design

## Project setup

Use the [consumer setup reference](setup.md) for Groovy and Kotlin DSL,
multi-module upgrades, JDK and repository diagnostics, and the contributor-only
Maven Local path. Run the commands there from the consumer project. In a
multi-project build, qualify each task with its module path and read reports
from that module's `build` directory. For a preview in a private, empty
module, follow [the starter instructions](setup.md#preview-a-first-case).

## Prepare commands

The `commands` field lists user-facing Gradle commands. The human or External
Workflow runs them. The skill hands off the Java contract, so leave the draft
path and any authoring logs out of this field.

For an explicitly selected class, carry its exact compiler binary name to
Review and Verify. A nested class uses a dollar sign in its binary name.
Single-quote the name in the shell so the dollar sign stays literal.

```bash
./gradlew toppleCatCheck
./gradlew toppleCatReview --test-class example.CheckoutAcceptanceTest
./gradlew toppleCatSeal
./gradlew toppleCatVerify --test-class example.CheckoutAcceptanceTest
```

For a deliberate whole-contract handoff, use the same commands without class
options. The index at `build/topplecat/reports/review/index.html` lists one page
per ToppleCat acceptance class. Review prepares the page before implementation.
Verify produces the results after implementation.

If the human supplies explicit AC IDs instead, use plain Review and repeat
`--ac` on Verify. Verify accepts either an exact class or explicit AC IDs in
one invocation.

```bash
./gradlew toppleCatVerify --ac AC-CHECKOUT-001 --ac AC-CHECKOUT-002
```

When a supplied draft is unavailable, the rules need confirmation, or an
explicit selection is invalid, stop the handoff. Leave commands, scope,
narratives, and both handoffs empty. Give the responsible human or workflow
owner the smallest repair without exposing private paths. Successful handoffs
leave failure routing empty. A prepared command list reports what to run.

The public acceptance step in Verify selects public Acceptance Methods and
their public Typed Case Rows during discovery, before tests run. A normal
`./gradlew test` still runs ordinary project tests and public acceptance
together. An ordinary test, including one
in a selected acceptance class, is outside the formal public result. Tell the
user to run both tasks when they need both outcomes. Do not attribute an
ordinary test failure to a public case.

## Inspect the offline Spec Review

For a preview, stop after Check and Review. For example, in the framework
checkout this synthetic demo uses an included build without a local install:

```bash
./gradlew -p docs/examples/spec-review-reading toppleCatReview --language zh-TW
```

In an adopting project, use its wrapper and prepare the following for an
explicit whole-contract preview in Traditional Chinese:

```bash
./gradlew toppleCatCheck
./gradlew toppleCatReview --language zh-TW
```

Open `build/topplecat/reports/review/index.html` relative to the selected
project and choose the class. Keep the entire folder together, including
`assets/` and `classes/`. Give the Reviewer the local index path or a ZIP of
the whole folder. A detached index can open blank.

- Compare headings, method links, table order, nullable flags and constraints
  against Java. Follow an Examples row to its Steps and Java assertions.
- For each [API operation](authoring.md#describe-each-public-operation),
  identify which values reach the request, which come from the response
  and which the test computes. Check that a reader can tell which call owns
  each status. Flag gaps in the authored Steps instead of inventing HTTP
  details. Follow the bound argument path to the Java Step. An optional
  Markdown `http` fence shows example headers and body. An omitted value
  says nothing about what the client sent. Review shows the planned contract. A passing comparison alone
  cannot reconstruct a complete HTTP exchange.
- Compare every case ID, visibility, input and expected value against the
  typed rows. Distinguish missing fields, null and empty strings. Check that
  an illustrative amount in Javadoc did not become an executable example.
- At narrow widths, check keyboard access and horizontal scrolling within
  wide tables. Do not treat a rendered page as an executed test.
- If Check or Review failed, report the source diagnostic to the Reviewer.
  Do not hand off an earlier page as a fresh result.

## Read the current verdict

Check and Seal cover the complete contract. Review before the first Seal.
Seal protects the contract and reviewer material. It grants no organizational
approval. For deliberate changes to a sealed contract, the Reviewer uses
`toppleCatRestore`, edits the sources, repeats Check and Review and uses
`toppleCatReseal`. Never reseal just to clear a verification failure.

After implementation, prepare `./gradlew toppleCatVerify` for the whole
contract or the confirmed selector above. Ordinary `test` is development
feedback. Inspect the current invocation's `build/topplecat/evidence.json`
and `build/topplecat/reports/verification/index.html` in the reviewer
workspace. Match the run and selected ACs before quoting a verdict.

If the build shows PIT progress, treat the number as results received so far.
Wait for the current verdict. For the Reviewer, distinguish the PIT total,
the subset attributed to public methods, distinct changes missed by at
least one AC, and the number of AC entries. Check the [status and attribution
rules](safeguards.md#mutation-testing) before describing a timeout, `RUN_ERROR`, or a change that
a different rule caught. In a narrow viewport, expand technical
evidence and the mutation details. Check that long identifiers in prose wrap
and that wide tables or code scroll within their own blocks.

When Review names an interface declaration such as `WorkspaceApi#add`,
record it as the source of field descriptions. Service ownership and route
registration remain unconfirmed. Verify skips standalone declarations,
including when Spring Test is absent. Use the recorded checks to describe
the response. A change to explanatory text alone needs no new Seal.

An OpenAPI summary can first appear in Verify when the public test's existing
Spring MVC registry identifies a prefixed route. Use the [description matching
rules](authoring.md#reuse-local-api-descriptions) to explain that difference.
Check the recorded comparison separately. A registered method alone cannot
establish that a request was sent or handled.

For an AC whose admitted Scenario declares operations, inspect every case
narrative in authored BDD order on the initial Verify page. The AC status and
five safeguard outcomes remain visible. An AC without operation declarations
starts at its key result. For example, `acct-other` can match the sample regex
and fail equality with the independent `acct-bob` readback. Verify must show
the recorded operands, producer operations, recording Step, and Java source.
For a failed comparison against a named input, follow the summary link to
its declared location. Keep a POST form field distinct from a value observed
by a later GET. Do not infer response encoding from the field name.
A missing, invalid, or skipped comparison is not a pass.

State which cases ran, what the producer observed, how ToppleCat attributed
the observation to the selected ACs and which Gate determined the result.
A scoped pass covers only its selection. A disabled safeguard supplies no
evidence. If current evidence is missing or incomplete, identify the missing
check instead of inferring success. For the Implementation Agent, use only
`build/topplecat/agent-feedback.json` for verification feedback. Never paste
raw failures, reviewer paths or private examples into the public handoff.
Use synthetic credentials. ToppleCat masks recognized fields in generated
evidence. Source files, custom logs, and unrecognized values may still expose
secrets.

## Know the audiences

| Artifact | Audience | Content |
| --- | --- | --- |
| Spec Review | Reviewer | Class and method Javadoc, public and reviewer rows, Step sentences, Properties, acceptance source, and quality advisories. |
| Verification Report | Reviewer | Current execution, private failures, Property classifications, counterexamples, and mutation diagnostics. |
| Current-run Evidence | Reviewer / External Workflow | Machine aggregate verdict and independent Gate results. |
| Safe agent feedback | Implementation Agent | Gate-level remediation without private answers. |

Gradle suppresses per-test console details at normal and `--info` levels for
hidden-test failures, but its JUnit XML, local task reports, and Reviewer HTML
can still contain private values. Keep those outputs in Reviewer custody.
Custom output and listeners, external build scans, verbose debug output, and
logging remain the build owner's responsibility.

Export only public Java source, public rows, and public Property declarations
to the Implementation Agent. Keep reviewer source, build output, local custody,
and Git history containing reviewer material inside the reviewer boundary.

Quality advisories are reviewer prompts. Keep their rule codes, affected ACs,
expected paths, and case counts in reviewer Check output and Spec Review.

The Reviewer reads both HTML reports and decides whether to accept delivery.
Report text preserves authored examples, Step sentences, and expected values.
Javadoc provides context. Java and Typed Case Rows provide runnable checks.

Reviewer HTML uses English by default. Review and Verify accept
`--language en` or `--language zh-TW` for ToppleCat-owned presentation. Authored
content, producer outcomes, evidence, and the review audience keep their
established meaning.

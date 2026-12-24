---
title: How ToppleCat verifies a delivery
description: Learn how ToppleCat rechecks AI-delivered software and what PASS, FAIL, or insufficient evidence means.
page_id: verification-and-evidence
language_code: en
language_name: English
language_label: Current language
alternate_url: zh-TW/verification-and-evidence/
alternate_language: zh-TW
alternate_label: 繁體中文
alternate_en: verification-and-evidence/
alternate_zh_tw: zh-TW/verification-and-evidence/
markdown_url: verification-and-evidence.md
copy_label: Copy Markdown
copied_label: Copied
---

# How ToppleCat verifies a delivery

ToppleCat does not collapse acceptance into one vague score. It separates the
questions: Did the public examples pass? Does another legal case fail? Were the
expected results actually compared? Can the original acceptance work notice a
temporary change to the program?

Each question gets its own current result. The delivery earns `PASS` only when
every required check has trustworthy evidence and passes.

## What happens to the checkout delivery {#delivery-example}

The public coupon examples pass, so the agent's implementation looks plausible.
ToppleCat then runs reviewer-chosen examples through the same public Acceptance
Method. It also makes temporary changes to production behaviour and asks
whether that unchanged public method notices.

If the method still passes after the discount boundary is temporarily changed,
ToppleCat has found a weakness in the acceptance work for that rule. It has not
claimed that the original program already contained that temporary change. The
Verification Report states what happened, which rule the observation belongs
to, and why the current run cannot earn `PASS`.

## Questions the report answers

The report keeps the checks separate because they answer different questions:

| Question for this delivery | What a problem means | Gate name |
| --- | --- | --- |
| Is this still the contract the Reviewer sealed? | Public acceptance work or verification policy changed after review | `CONTRACT_INTEGRITY` |
| Did the public examples pass? | The implementation disagreed with an example the agent could see | `JUNIT` |
| Did independently chosen examples pass the same method? | The implementation failed a reviewer-controlled boundary | `REVIEWER_JUNIT` |
| Were the authored expected results actually asserted? | The test read or skipped a result instead of checking it | `EXPECTED_CONSUMPTION` |
| Did approved invariants hold over generated inputs? | A counterexample was found, or trustworthy Property evidence was not completed | `PROPERTY` |
| Did each public method notice temporary production changes attributed to it? | The acceptance work was insensitive to a relevant change, or no trustworthy baseline existed | `MUTATION` |

One result cannot cover for another. Passing reviewer examples do not repair a
Property failure. A Property does not prove that the public method detects a
temporary code change.

## Run the workflow

Before handoff, the Reviewer checks what will be executed and seals the complete
contract:

```bash
./gradlew toppleCatCheck
./gradlew toppleCatReview
./gradlew toppleCatSeal
```

Check validates the complete Java contract. Review writes one page per
acceptance class, linked from `build/topplecat/reports/review/index.html`.
Add `--test-class` with an exact class name to focus Review. A scoped Verify
can use that same option or repeated `--ac` values.

The agent implements with ordinary `./gradlew test` feedback. After its done
claim, run:

```bash
./gradlew test
./gradlew toppleCatVerify
```

The Reviewer reads
`build/topplecat/reports/verification/index.html`. Automation reads
`build/topplecat/evidence.json`. Both describe this run; an earlier report
cannot fill a gap in the current evidence.

The public acceptance step in Verify selects the public Acceptance Methods
and Typed Case Rows in the Delivery Scope during discovery, before tests run.
An ordinary test stays out even when it shares a selected acceptance class.
The ordinary `test` task still
runs ordinary project tests and public acceptance together. Other enabled
safeguards still run for that scope. For example, if
three workspace cases pass while a separate table test fails, Verify reports
the three cases and makes no claim about the table test. Run both tasks when
you need both results. If the adopting project's workflow requires the full
test suite, keep `./gradlew test` in that workflow. Scoped Verify does not
replace it.

## Separate public cases from PIT evidence

If public cases pass but PIT fails while checking the original program, the
report keeps the cases as passed and explains that mutation detection could
not be assessed. Current evidence can show `JUNIT=PASS` and
`MUTATION=INCOMPLETE`. An AC with no failed check remains `NOT_REPORTED`.
If a public case also fails, the report preserves both observations and the
required failure makes the aggregate verdict `FAIL`.

In the managed PIT profile, a completed matrix with no mutations leaves
`MUTATION=INCOMPLETE` because there was nothing to assess. On a usable matrix,
an AC misses a change when its public method covered it without an exact
detection by that method. Missing, stale, damaged,
interrupted, or unusable matrix evidence is incomplete. PIT's official outcome
names remain unchanged. A nonzero exit alone does not identify a failed case
or the PIT stage. The report names an original-program coverage failure only
when current producer evidence confirms that stage.

### Read the counts without double counting {#mutation-counts}

Orders over 100 get a discount of 10. One rule checks that 120 becomes 110.
Another checks that the amount due for an order of 100 is nonnegative.
Suppose PIT makes these two changes, one at a time.

| Change | What the two rules catch | PIT outcome |
| --- | --- | --- |
| Remove the discount | Only the exact amount check fails. | `KILLED` |
| Include orders exactly at the threshold | The first total stays at 110. Both 90 and 100 satisfy the second check. | `SURVIVED` |

The Verification Report shows **two distinct changes** missed by at least one
Acceptance Condition (AC). It lists **three missing detections** across the
ACs. One change appears twice because both rules missed it. Each AC needs
its own detection. Both counts describe the tests and cannot tell you how
many defects exist in the product.

The summary counts each change once and separates results with an exact
method match. Open an AC to see which changes its method missed. A
`KILLED` change can appear there when another method caught it. Check
the attribution before naming that method. `TIMED_OUT` means execution
exceeded its limit. `NO_COVERAGE` means no test ran the affected line.
Keep those results separate from `SURVIVED`.

[PIT](https://pitest.org/quickstart/basic_concepts/) reports `RUN_ERROR`
when it encounters an error while testing a change. Even if PIT records
`detected=true`, that flag alone cannot credit an AC. Inspect the current
method evidence before drawing conclusions about the application or test.

During a long Verify, Gradle shows elapsed time and the number of results
PIT has reported. Counts can pause between batches. Read the final report
and the current `evidence.json` for the verdict.

## From observation to verdict {#three-evidence-layers}

When a result needs technical investigation, read it in three layers:

1. The external tool records what it observed. JUnit, the Property engine, and
   PIT keep their own official outcome names.
2. ToppleCat connects that observation to the exact acceptance method, case,
   Property, or sealed policy responsible for the question.
3. The sealed policy turns that attributed evidence into a Gate result and then
   an aggregate verdict.

This separation stops a producer message from being mistaken for a business
conclusion. Generated JSON and HTML report the checked contract and observed
outcomes; they do not add new rules.

### Diagnose operation failures {#operation-failure-example}

Suppose the profile check records `"BOB"` while the login form declares
`username = "bob"`. The problem summary links the reference value to the
POST's form field. The GET uses the session. It takes no username input.

To see a deliberate status failure, change the expected status from `401` to
`418` in a separate negative-control contract. Create a new Seal for those
changed contract bytes, then run the same application. Its first unauthenticated
`GET /api/v1/me` still returns `401`. In Then, verify that `beforeLoginHttp`
expected `418` and actual `401` belong to operation 1, `beforeLogin`. The
public acceptance fails, so the `JUNIT` Gate and aggregate verdict are `FAIL`.
This control does not change the healthy case, whose expected and actual status
are both `401`.

For the identity control, keep profile status `200` and the expected email, but
return `userId=acct-other`. The independent account readback contains
`user_account.user_id=acct-bob`. The synthetic `acct-[a-z]+` full match passes.
The separate equality check fails. Verify attributes the observed profile
`/userId` and the readback `/user_account/user_id` to that check and its Java
source. The `JUNIT` Gate is `FAIL`. The pattern checks the sample format.
The equality check tests whether the profile ID belongs to the independently
read account. Each declared comparison runs after its Step returns normally. A
mismatch remains an ordinary JUnit failure under `JUNIT`, attributed to the
recording Step, compared operations and fields, and Java declaration. Keep
observations limited to non-secret fields.

See [how to declare operations and checks](authoring-contracts.md#java-review-context)
for the corresponding Java and case example.

If `WorkspaceApi#add` appears only in Review, the description came from
an interface declaration. Service ownership and route registration remain
unconfirmed. Verify skips standalone declarations. Read the recorded
comparison to see whether the creator received `MANAGER`.

If a profile summary appears only in Verify, the public test may have
registered a route prefix that static Review could not resolve. The summary
names the operation. Read the recorded checks to see whether the first GET
returned 401 and the GET with a session returned 200. ToppleCat does not
intercept requests or start Spring for descriptions.

For the synthetic GraphQL `unique-name` case, the example deliberately changes
the response role to `VIEWER`. Verify shows expected `MANAGER` and recorded
`VIEWER`, linked to the `create` operation and the Java check. The local schema
describes `role`. The Java comparison and case expectation determine the
outcome. If a check records no actual result, the description cannot fill that
gap. See the [BDD reading order](authoring-contracts.md#api-case-reading) and
the [runnable API descriptions example](https://github.com/samzhu/topplecat/tree/main/docs/examples/api-descriptions).

Spec Review can identify confirmed public GraphQL query filenames once per
relevant AC and retain their Step references. It lists each file once. With no
confirmed file, the disclosure names the Step. Verification Report can mark
confirmed files as matching the seal only after current full-contract
integrity succeeds.
Neither disclosure says an HTTP request was sent. A client can select the
right `Create.graphql` and still write the wrong `variables.title`. The sample
compares the title in the written request with the case input independently
of the response status, role and error codes.

On Verify, an AC with admitted operation declarations opens every case as a
complete BDD story. Read Bob's form input and checks, then Alice's case in
sequence. An AC without operation declarations keeps its summary-first entry.
The AC status and safeguard outcomes stay visible. A failed comparison links
the recorded values and source, while raw failures and technical evidence stay
collapsed. A missing or skipped comparison is shown as missing or skipped,
never as a pass.

## Gates and verdicts {#gates-and-verdicts}

The overall result is deliberately small:

- `PASS`: every required Gate passed in this run.
- `FAIL`: a completed check found a blocking problem.
- `INCOMPLETE`: ToppleCat could not obtain enough trustworthy current-run
  evidence.

An individual check may also be explicitly disabled or not applicable. Neither
is silently presented as a pass.

The normal CI command verifies the complete contract. A Reviewer can request a
faster report for one Java acceptance class or explicit AC IDs. A scoped
`PASS` says only that the named scope passed; it does not claim that the whole
project passed.

## Reviewer boundary {#reviewer-boundary}

Spec Review and Verification Report are private reading surfaces for the
Reviewer. The implementation agent receives safe Gate-level feedback that says
what kind of work needs attention without exposing reviewer examples, values,
paths, counterexamples, or raw private failures.

Gradle suppresses per-test console details at normal and `--info` levels for
hidden-test failures, but its reports can still contain private values. Keep
those reports in Reviewer custody.

An AI can summarize the public documentation or help fix the public
implementation. The human Reviewer keeps the private report and decides whether
the evidence is enough to accept the delivery.

If a result is unexpected, start with [Troubleshooting](troubleshooting.md#symptom-map).
For the trust and information flow, read [From rules to results](architecture.md#execution-flow).

## Read shared table links {#shared-table-links}

An acceptance class can reference a shared Java table definition with
`@SpecTables`. Spec Review links each page to its referenced tables. A table
links back only to Specs included in the selected Review bundle. Selecting one
class therefore does not reveal unrelated acceptance classes. Review reads
the current Java sources, including uncommitted changes. The links show the
prepared model and its references. They do not approve the model or prove
database behavior. See [how to share table definitions and refresh them](authoring-contracts.md#shared-table-catalog).

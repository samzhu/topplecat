---
title: Troubleshooting
description: Find the ToppleCat message that matches what you see, understand what it means, and take the safest next action.
page_id: troubleshooting
language_code: en
language_name: English
language_label: Current language
alternate_url: zh-TW/troubleshooting/
alternate_language: zh-TW
alternate_label: 繁體中文
alternate_en: troubleshooting/
alternate_zh_tw: zh-TW/troubleshooting/
markdown_url: troubleshooting.md
copy_label: Copy Markdown
copied_label: Copied
---

# Troubleshooting

## Symptom map {#symptom-map}

Start with what you can see. The report or command output should say what ran,
what happened, and why that supports the result. A bare `FAIL` or
`INCOMPLETE` is not enough to diagnose a delivery.

| What you see | Start here |
| --- | --- |
| `toppleCatCheck` rejects the Java method | [The Acceptance Method does not compile](#acceptance-method-does-not-compile) |
| A Spec rule or case row has no matching method | [A rule has no public binding](#missing-public-binding) |
| The public example disagrees with the implementation | [Public Acceptance fails](#public-acceptance) |
| A check says it could not be assessed | [Evidence is incomplete](#incomplete-evidence) |
| Public cases pass, but PIT cannot finish its original-program check | [PIT cannot assess mutation detection](#pit-baseline-incomplete) |
| Reviewer examples or mutation evidence are missing | [An independent check has no evidence](#independent-check-missing) |
| The contract no longer matches its seal | [Contract Integrity fails](#contract-integrity-fails) |

## The Acceptance Method does not compile {#acceptance-method-does-not-compile}

This means ToppleCat cannot turn the selected rule into a trustworthy executable
contract yet. Read the first Check error; it normally identifies the method,
parameter, Stage, or Scenario call that broke the required shape.

Keep `ToppleCase` first, one `ToppleScenario` second, and distinct concrete
Stages after them. Stages must be non-final and have an accessible no-argument
constructor. Put setup, conditionals, service calls, and assertions inside
Stage methods.

Run `./gradlew toppleCatCheck` again. Do not seal or verify until Check can
describe the complete contract.

## An API description is missing or a query changed {#api-descriptions}

Check the [operation and field matching rules](authoring-contracts.md#api-case-reading).
Review uses compiled declarations. A route registered under a dynamic prefix
may only match during Verify. With no unique source, keep the test's own
wording. Check cannot tell whether a live service renamed a response field.
Assert that key in JUnit when it matters.

If a protected GraphQL document differs, stop and compare the selected test
resource with its reviewed source. Recover the intended file or send a
deliberate query change through full review. Never reseal to bypass a mismatch.

## A rule has no public binding {#missing-public-binding}

If Check reports `No public ToppleCat JSON/YAML cases found`, confirm the
module and its `src/test/resources/topplecat/cases/` directory. Add the
public row that matches the Java method. For an empty practice module, see [the starter](getting-started.md#first-preview).

A selected AC or case row names an AC ID that has no compilable public
`@ToppleAcceptanceTest` method. Correct the ID or add the missing method. A
reviewer-controlled case can exercise an existing rule; it cannot create a new
rule that the implementation agent never saw.

## Public Acceptance fails {#public-acceptance}

Open the failed public case in Verification Report. Read the input first, then
the expected and actual values. That tells you which authored example disagreed
with the implementation.

Fix the production code if the implementation is wrong. Change the contract
only if the human-authored rule or expected result was wrong. In either case,
the Reviewer must inspect the intended change with Check and Review before Reseal.

Mutation Testing will be incomplete in this run because it needs a passing
public baseline. Reviewer examples and Properties are independent and may still
have useful current results.

## PIT cannot assess mutation detection {#pit-baseline-incomplete}

If Public Acceptance passed but PIT failed while checking the original
program, the report should keep the public cases as passed and identify the
confirmed PIT stage. `JUNIT=PASS` and `MUTATION=INCOMPLETE` describe
different observations. An AC with no failed check remains `NOT_REPORTED`.
If the PIT stage is unknown, the report must leave it unknown. Do not
infer a failed case or stage from the exit code or an older run.

Read the current-run reason beside Mutation Testing. In the managed PIT
profile, a completed matrix with no mutations leaves `MUTATION=INCOMPLETE`
because there was nothing to assess. That differs from an attributed mutation
that the public acceptance method missed. Missing, stale, damaged, interrupted,
or unusable matrix evidence cannot establish either result. If a public case
also failed, the report must keep both reasons and the required failure makes
the aggregate verdict `FAIL`.

Address a cause only when current evidence establishes it. Otherwise, inspect
the current PIT evidence and run formal Verify again after the cause
is understood. Do not disable a safeguard or reseal the contract to clear this
error.

### A mutation timed out or appears under multiple ACs

An individual timeout can occur after the original program check succeeds.
Check the run summary and open each affected AC. See
[how to count changes](verification-and-evidence.md#mutation-counts)
before adding up the details.

## Evidence is incomplete {#incomplete-evidence}

`INCOMPLETE` means ToppleCat cannot support either pass or fail with trustworthy
evidence from this run. A task may have been interrupted, a current sidecar may
be missing, or Property events may not match the sealed declaration.

Read the reason beside the affected check, repair that cause, and run formal
Verify again. Archived output can help diagnose history, but it cannot supply
missing evidence to a new run.

## An independent check has no evidence {#independent-check-missing}

If reviewer examples are enabled, every selected rule needs an executed
reviewer-controlled case. Add the missing case, review the complete contract,
and reseal it. If the team intentionally does not use that check, change the
policy explicitly and reseal; another check cannot stand in for it.

If Mutation Testing has no usable result, confirm that Public Acceptance passed
first. Then read the managed producer reason. ToppleCat uses its own fixed PIT
profile and current-run report; a project PIT task or old report cannot replace
it.

## Contract Integrity fails {#contract-integrity-fails}

The public acceptance work, Gradle logic, semantic definition, or verification
policy no longer matches the Mechanical Seal. If the change was intended,
restore reviewer custody, run Check and Review, then reseal the complete
contract. If it was not intended, revert the contract change.

Verify never creates a missing seal or silently approves new contract bytes.

## Safe next action {#safe-next-action}

If the message is still unclear, give an AI the public error, this page's
Markdown, and the relevant public code. Ask it to explain what ran and propose a
public fix. Do not give it the private Verification Report or
reviewer-controlled values.

The human Reviewer should read the plain-language reason first and open
technical evidence only when needed. An unexplained status is a reporting
problem; do not guess what `FAIL` or `INCOMPLETE` means.

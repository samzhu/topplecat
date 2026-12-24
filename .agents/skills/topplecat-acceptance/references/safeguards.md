# Acceptance safeguards

Use safeguards independently. A passing result from one never supplies evidence
for another.

## Hidden Tests

Reviewer-owned typed rows run the same public acceptance method with examples
the implementation agent did not receive. Choose unseen boundaries and rule
combinations, such as:

- exactly at and just below a threshold;
- eligible and ineligible products with similar values;
- conflicting discounts or status transitions;
- repeated requests, nested results, and rejection paths; and
- values that distinguish two plausible readings of the same rule.

Hidden Tests help expose visible-answer hard-coding. They cannot guarantee that
every shortcut will be found, and they must not add a private business rule.
When Hidden Tests are enabled, every selected AC needs an executed reviewer
row; a missing row makes `REVIEWER_JUNIT=INCOMPLETE`. Explicitly disabling the
safeguard and resealing its policy records `REVIEWER_JUNIT=DISABLED`.

## Mutation Testing

Mutation Testing deliberately changes production behavior and asks whether the
public acceptance contract notices. Write public cases whose assertions would
fail if an important comparison, return value, condition, or calculation were
changed.

Mutation strength comes from public acceptance methods and public rows. PIT
attribution distinguishes the methods that execute a mutant (`coveringTests`)
from the exact method that detects it (`killingTests`); one AC never receives
detection credit from another. Hidden rows and Properties do not improve this
result. Formal Verify uses ToppleCat's fixed PIT 1.25.5
`topplecat-managed-v1` profile, not a project PIT task. If the producer creates
mutants but none can be exactly attributed to a public Acceptance Method,
`MUTATION=FAIL`. Once at least one mutant has exact attribution, an AC with no
covered mutant is a nonblocking reviewer-visible attribution gap; it never
receives inferred credit from another AC. A selected AC fails this safeguard
when its public Acceptance Method covers a change without detecting it.
There is no percentage threshold or project-wide mutation score.
Project-wide `tasks.withType(PitestTask)` conventions belong only to a separate
project PIT workflow and cannot change formal Verify's managed producer.

Mutation Testing needs a passing Public Acceptance baseline. If the selected
public cases pass but PIT fails while checking the original program,
`JUNIT=PASS` and `MUTATION=INCOMPLETE` can coexist. Keep the producer failure
separate from public case results. Name the original-program stage only when
current producer evidence confirms it. An unknown interruption stays unknown.
A required public failure still makes the aggregate verdict `FAIL` when the
Mutation Gate is incomplete.

Keep these outcomes distinct:

| Evidence | Meaning |
| --- | --- |
| A completed matrix contains zero mutants | `MUTATION=INCOMPLETE` because the public contract had no mutation to assess. This is not an undetected mutation. |
| A method covered a mutation without a matching kill | Record a missing detection for this AC. A missing kill alone does not prove a passing test. |
| `KILLED` appears under an AC with a missing detection | Look for another exactly matched killing AC. The global result alone cannot identify it. |
| `SURVIVED` | The covering tests did not detect this change. Inspect their inputs and assertions. |
| `TIMED_OUT` | Execution exceeded its limit. Check timing separately. Do not describe a passing test or a surviving mutant. |
| `NO_COVERAGE` | No test exercised the affected line. Do not assign it to an AC by guesswork. |
| `RUN_ERROR` | PIT encountered an error while testing this mutation. Keep that status. The producer's `detected` flag cannot by itself establish an AC's detection or assign a root cause. |
| The matrix is missing, stale, damaged, interrupted, or unusable | Mutation evidence is incomplete. Do not infer that a mutant survived or that no mutants existed. |

Count a mutation once in the run total and once per AC that missed it. If
two ACs miss one change, report one distinct change and two AC entries.
Never present either count as a defect count. Keep all other
[PIT outcomes](https://pitest.org/quickstart/basic_concepts/) verbatim.

Use only current-run evidence. Do not guess a failed case or producer stage
from an exit code, generic process output, or a previous run. Keep producer
diagnostics in reviewer material, outside public handoff and
`agent-feedback.json`.

## Property-Based Testing

Use a Property when one approved invariant should survive many bounded inputs:
totals stay non-negative, ordering does not change a result, or applying the
same idempotency key twice has the approved effect.

Properties are public declarations. They do not read reviewer rows, satisfy
Hidden Tests, consume expected case values, or improve Mutation Testing
evidence.

## Contract integrity and expected consumption

Contract integrity lets an external workflow detect changes to the
compiler-derived acceptance source closure, public rows, Properties,
Gradle logic, compiler semantics, or verification policy after sealing.

Expected consumption catches every declared expected value that was not
asserted. Use `ToppleCase.verify(...)` for observable case results.

Humans remain responsible for complete rules. ToppleCat checks that the
human-selected Executable Contract is the contract that runs; it does not infer
omitted requirements.

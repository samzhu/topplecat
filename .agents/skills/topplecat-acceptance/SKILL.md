---
name: topplecat-acceptance
description: Bind human-confirmed Acceptance Conditions to ToppleCat Java/JUnit executable contracts. Use when turning a supplied Spec draft into Java, or authoring Acceptance Methods, public or reviewer-owned Typed Case Rows, and optional Property-Based Testing declarations.
metadata:
  topplecat-version: "0.2.2"
---

# ToppleCat acceptance

Read `GLOSSARY.md` for terminology when the repository provides it. The human
or External Workflow owns the rules, delivery scope, and original Spec.

ToppleCat is a Gradle plugin and JUnit library for executable acceptance tests.
One Acceptance Condition (AC) names one confirmed business rule. One Java
Acceptance Method binds that ID to a Given/When/Then Scenario and runs it for
each matching JSON/YAML Typed Case Row. Review generates HTML before execution.
Verify runs the sealed contract and produces evidence for the Reviewer.

## 1. Ground the selected contract

If the human provides a Spec draft, read the supplied document in full as
authoring input. An ordinary `spec.md` is enough. Preserve approved meaning
and existing AC IDs. Return unclear rules or proposed new AC IDs to their human
owner for confirmation before binding them. Use existing production and test
sources to locate integration points; the human confirms requirements.

For Java-first work, use the confirmed rules and existing executable contract.
For each AC, establish its stable identity, precondition, action, outcome,
public examples, and independent reviewer rows. Preserve authored
Gherkin-style Given/When/Then/And/But narratives, including wording and group
order. Never read or translate .feature files.

## 2. Bind every AC

Read the [complete Java and YAML example](references/authoring.md#complete-checkout-example)
before editing Java or case data. Bind each AC to one public `@ToppleAcceptanceTest` method and
confirmed public rows. Use class Javadoc for feature context and method Javadoc
for Scenario background and labeled reference examples. Use `@DisplayName`
and `@As` Step sentences for readable labels, and `c.verify(...)` for checked
expectations. Add independent reviewer rows. Add `@ToppleProperty` for
recorded invariants. Discarded generator inputs are Current-run Evidence.

After authoring, the Java contract and JSON/YAML rows are what the team
maintains and what ToppleCat checks. The human decides whether to retain the
original draft.

## 3. Design the safeguards

Read the [safeguards reference](references/safeguards.md). For each independent
safeguard, identify its challenge, authored evidence, and unresolved gaps.

## 4. Prepare a reviewable handoff

Read the [reports reference](references/reports.md). For a class selection, use
the exact binary class name explicitly supplied or confirmed by the human.
Verify may instead take explicit Java-declared AC IDs. For whole-contract work,
inventory every bound AC. Never replace an invalid explicit selection with
the whole-contract branch. Return the owner and smallest repair.

Provide commands for the selected scope. Map the ACs to methods, public rows,
reviewer rows, Properties, safeguard choices, and unresolved gaps. Keep the
public handoff and reviewer handoff separate. Where handoff JSON artifacts
already exist, preserve their authored entries verbatim.

Give the Implementation Agent only public material and safe Gate-level
feedback. The Reviewer reads both HTML reports and alone decides whether to
accept the delivery. External Workflow may execute the tasks and consume
Current-run Evidence.

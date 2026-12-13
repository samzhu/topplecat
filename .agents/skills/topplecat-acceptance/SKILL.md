---
name: topplecat-acceptance
description: Bind human-confirmed Acceptance Conditions to ToppleCat Java/JUnit executable contracts. Use when discussing feature flows, reviewing API and data rules, setting up ToppleCat, converting a Spec draft or handwritten HTML to Markdown Javadoc and @SpecTable, writing BDD Scenarios and JSON/YAML Typed Case Rows, preparing HTML Spec Review, or interpreting Verify evidence and Property-Based Testing results.
metadata:
  topplecat-version: "0.4.0"
---

# ToppleCat acceptance

Read `GLOSSARY.md` for terminology when the repository provides it. The human
or External Workflow owns the rules, delivery scope, and original Spec.

ToppleCat is a Gradle plugin and JUnit library for executable acceptance tests.
One Acceptance Condition (AC) names one confirmed business rule. One Java
Acceptance Method binds that ID to a Given/When/Then Scenario and runs it for
each matching JSON/YAML Typed Case Row. Review generates HTML before execution.
Verify runs the sealed contract and produces evidence for the Reviewer.

## Choose the deliverable

For example, if SAVE100 deducts 100, the Reviewer should be able to follow the
rule from a Java method to a cart worth 500, the expected subtotal of 400,
and the assertion that compares the actual receipt.

- **Discussion or draft** — [trace the feature flow](references/authoring.md#trace-the-feature-flow)
  and [organize scenarios](references/authoring.md#scenario-reading-order)
  around the user's questions. Return the requested review or draft. Stop
  before changing the executable contract unless asked to bind confirmed rules.
- **New project** — inspect the Gradle module, wrapper, daemon and existing
  dependencies. Use the [JDK 25 setup](references/reports.md#project-setup).
- **Author or migrate a Spec** — follow sections 1–3. Replace hand-built HTML
  with `///` narrative and structured annotations. Keep executable values in
  the rows. Preserve existing checks, IDs and the language of approved prose.
- **Preview only** — prepare Check and Review for the Reviewer. Inspect the
  [offline bundle](references/reports.md#inspect-the-offline-spec-review)
  if supplied. Stop before Seal. A preview provides no execution verdict.
- **Implementation Agent** — use only the public handoff and safe feedback.
  Do not inspect private reports, edit the acceptance contract or reseal it.
- **Reviewer or External Workflow** — use section 4 and the
  [evidence checklist](references/reports.md#read-the-current-verdict).
  Distinguish prepared commands from observed results.

## 1. Ground the selected contract

If the human provides a Spec draft, read the supplied document in full as
authoring input. An ordinary `spec.md` is enough. Preserve approved meaning
and existing AC IDs. Return unclear rules or proposed new AC IDs to their human
owner for confirmation before binding them. Use existing production and test
sources to locate integration points; the human confirms requirements.

For Java-first work, use the confirmed rules and existing executable contract.
For each AC, establish its stable identity, precondition, action, outcome,
public examples and any independent reviewer rows. For state changes, use
[readback checks](references/authoring.md#data-examples-and-readback-checks).
Preserve authored Gherkin-style Given/When/Then/And/But narratives, including
wording and group order. Never read or translate .feature files.

When the contract depends on external data or a multi-step flow, follow
[the authoring reference](references/authoring.md#document-external-data-and-flow).
Gather source context, label what each source supports, and confirm the flow
with the human before binding affected ACs.

## 2. Bind every AC

Read the [complete Java and YAML example](references/authoring.md#complete-checkout-example)
before editing Java or case data. Bind each AC to one public `@ToppleAcceptanceTest` method and
confirmed public rows. Use JDK 25 Markdown class Javadoc for feature context
and method Javadoc for rationale. Consult the
[table design checklist](references/authoring.md#table-design-checklist)
and [structured model example](references/authoring.md#structured-model-documentation)
for `@SpecTable`, `@SpecColumn` and `@SpecConstraint`. Use `@DisplayName` for
titles, `@As` for Step sentences, and `c.verify(...)` for each expected
result. The report derives Scenario and Examples from Java and case rows.
Never maintain a second Examples table in Javadoc. In the reviewer workspace,
prepare independent reviewer rows when Hidden Tests are enabled.
Add `@ToppleProperty` for recorded invariants. Discarded generator inputs are Current-run Evidence.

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

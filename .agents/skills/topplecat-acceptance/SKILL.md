---
name: topplecat-acceptance
description: Bind human-confirmed Acceptance Conditions to ToppleCat Java/JUnit executable contracts. Use when discussing feature flows, reviewing API and data rules, setting up ToppleCat, converting a Spec draft or handwritten HTML to Markdown Javadoc and @SpecTable, writing BDD Scenarios and JSON/YAML Typed Case Rows, preparing HTML Spec Review, or interpreting Verify evidence and Property-Based Testing results.
metadata:
  topplecat-version: "0.6.0"
---

# ToppleCat acceptance

Read `GLOSSARY.md` for terminology when the repository provides it. The human
or External Workflow owns the rules, delivery scope, and original Spec.

Bind each confirmed Acceptance Condition (AC) to one Java
Given/When/Then Acceptance Method and its matching JSON/YAML Typed Case Rows.
Review prepares HTML. Verify runs the sealed contract and produces evidence.

Generate HTML with Review. Never write or request custom HTML or CSS,
or patch the output.

For APIs, [trace each operation](references/authoring.md#describe-each-public-operation)
from case to client to assertion. Leave unobserved details unknown.
[Reuse local API descriptions](references/authoring.md#reuse-local-api-descriptions)
for unique matches. Before implementation, confirm Review's named interface
belongs to the intended service. Verify may resolve MVC prefixes that
Review cannot. Use the matching plugin and JUnit library. For a source
trial only, use the
[local composite setup](references/setup.md#try-an-unpublished-topplecat-source-checkout)
to check plugin and JUnit resolution.
Keep the existing GraphQL client. See [document selection](references/authoring.md#select-a-graphql-document).
Read the [operation-check example](references/authoring.md#read-one-case-from-request-to-assertion)
before editing an Acceptance Method.

## Choose the deliverable

- **Discussion or draft** — [trace the feature flow](references/authoring.md#trace-the-feature-flow),
  [discuss one API operation](references/authoring.md#discuss-and-bind-one-api-operation),
  and [organize scenarios](references/authoring.md#scenario-reading-order).
  Return the requested review. Bind rules only when asked.
- **Install or upgrade** — inspect the module and wrapper, then follow the
  [consumer setup reference](references/setup.md). Use [the starter](references/setup.md#preview-a-first-case)
  only for requested previews in empty, private modules.
- **Author or migrate a Spec** — follow sections 1–3. Use `///` narrative,
  structured annotations, the [Java API reference](references/java-api.md),
  and the [sign-in example](references/authoring.md#repeat-sign-in-example).
  Follow the [API operation workflow](references/authoring.md#discuss-and-bind-one-api-operation).
  Keep executable values in rows. For operation checks, bind each input to
  its declared location, verify expected groups in Then, and read stored state
  independently. Declare regex intent in `@OperationCheck`. Do not handwrite
  HTML or CSS.
  For tables shared across acceptance classes, read the
  [shared table and schema capture workflow](references/schema-capture.md).
  Preserve AC IDs, confirmed rules and the language of approved prose.
  [Improve weak assertions](references/authoring.md#improve-an-assertion)
  when authorized to edit the contract. Report changes in what can pass.
- **Preview only** — prepare Check and Review for the Reviewer. Inspect the
  [offline bundle](references/reports.md#inspect-the-offline-spec-review)
  if supplied. Stop before Seal. A preview provides no execution verdict.
- **Implementation Agent** — use only the public handoff and safe feedback.
  Do not inspect private reports, edit the acceptance contract or reseal it.
- **Reviewer or External Workflow** — use section 4 and the
  [evidence checklist](references/reports.md#read-the-current-verdict).
  Distinguish prepared commands from observed results.

## 1. Ground the selected contract

A supplied `spec.md` is enough. Preserve confirmed meaning and existing AC IDs.
Return unclear rules to their owner. Use code to locate integration points,
not to infer requirements. Compile acceptance source for Java 25.

For Java-first work, use confirmed rules. Give each AC a stable ID, outcome,
public rows, and any independent reviewer rows. Use
[readback checks](references/authoring.md#data-examples-and-readback-checks)
for state changes. Preserve BDD order. Never read or translate .feature files.

For external data or a multi-step flow, follow the
[authoring reference](references/authoring.md#document-external-data-and-flow).
Label what each source supports and confirm the flow with the human before
binding ACs.

## 2. Bind every AC

Read the [checkout example](references/authoring.md#complete-checkout-example).
Bind each AC to one public `@ToppleAcceptanceTest` and confirmed rows. Use
class Javadoc for context, method Javadoc for rationale, `@DisplayName` for
titles, `@As` for Step sentences, and `c.verify(...)` for expected results.
Keep Examples in the rows. Add reviewer
rows when Hidden Tests are enabled and `@ToppleProperty` for invariants.

Keep the project's clients, authentication, data access and logging. Preserve
field names. Group requests, inputs, response projections and checks in BDD
order so a Reviewer can follow each case in HTML alone. Read
[the complete operation example](references/authoring.md#read-one-case-from-request-to-assertion)
first.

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

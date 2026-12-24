---
name: topplecat-product-design
description: Frame ToppleCat product behavior. Use when reviewing a change proposal, designing a feature or optimization, preparing an implementation handoff, or supplying a Product Frame to another skill.
---

# ToppleCat product design

Build a **Product Frame** before discussing solutions. Ground product facts
in the current documents, code and tests.

## 1. Reconstruct the current product

Read `DEVELOPMENT.md`, `GLOSSARY.md` and `docs/product.md` completely. Follow
the task map. The Product definition governs fit, audience and ownership.

For a supported-behavior change, also read `README.md`, `docs/architecture.md`,
`docs/guide/authoring.md`, and `docs/guide/verification-and-evidence.md`
completely.

Read `docs/design/README.md`, relevant records, implementation and tests.
Architecture and guides describe implemented behavior. `Accepted` records
describe planned work. Stop and identify conflicts before proceeding.

## 2. Present the Product Frame

Present the frame before solutions. Use one or two sentences per field.
Reuse decisions the human has already made.

- **Human problem and visible outcome**
- **Primary user and use moment**
- **Current implemented behavior**
- **Authoritative inputs and their human or external owner**
- **What ToppleCat owns**
- **What remains outside ToppleCat**
- **Project and infrastructure boundary** — Apply the
  [responsibility boundary](../../../docs/product.md#responsibility-boundary).
  Identify who owns setup, observations, assertions and workflow. Which claims
  still hold if the project replaces a database query with a readback API?
  Do not prescribe a technology or add a compatibility claim.
- **Adoption cost and readability** — What must the author maintain twice?
  What can the Reviewer understand from one case without opening source?
- **Affected safeguard, Gate, evidence, report, and audience**
- **Existing implementation seam**
- **Sources read**
- **Non-goals**
- **Product-fit verdict**
- **Open decisions that genuinely need the human**

Explain one concrete delivery example in plain language before technical
terms. Separate what an external tool observes, how ToppleCat attributes that
observation, and the resulting Gate verdict.

When discussing schema capture, distinguish observed structure, Reviewed Table
Catalog, and Executable Contract. Structural comparisons cannot establish
behavior or change a Gate. The default refresh needs one main-resource
Liquibase root and declared supported PostgreSQL driver evidence. The plugin
owns an isolated rebuild and never uses project databases or tests. Explicit
snapshots are manual inputs. The Adopting Project chooses definitions to commit.

Support each field with evidence or mark it inapplicable.

### Check the author's work and the reader's experience

For authoring or report changes, read one HTML case in authored BDD order
(Given/When/Then/And). Can a reader locate each input, its value, the expected
response and the comparison? In Verify, show where observed results differ.
Keep Java and technical evidence available for inspection.

Keep original field names. Show direction, location and format so readers
can tell a login POST's `username` form field from a JSON member. A session GET
does not inherit the input. Separate checks computed from returned HTML
from API fields. Show both sources and the relationship for cross-step
checks. Respect redaction and leave unobserved details unknown.

The Adopting Project owns API generation, tests, clients, authentication,
data access and logging. Reuse unambiguous OpenAPI and GraphQL descriptions.
Distinguish interface declarations in Review from registered routes.
Avoid application startup, live documentation generation and HTTP interception.
Only project checks establish behavior. Justify extra annotations, dependencies
and settings. Compare edit counts for one API change with identical assertions.
ToppleCat renders reports. Never require handwritten HTML or CSS.

## 3. Resolve the design branch

For an explanation or review, answer from the Product Frame without changing
the repository.

Apply the Product-fit gate first. Identify the use moment, why verification
requires ToppleCat ownership and which authority or information boundaries
change. If another party owns the work, name it and close this branch.

Compare minimal designs using one example. Preserve independent safeguards
and audiences. For external semantics and current facts, consult
official primary sources and retain their terms.

Ask one to three concrete questions at a time only when the answer changes a
valid design. Continue until no unresolved choice would change visible
behavior, evidence meaning, policy ownership, or information exposure.

State the verdict and each option's effect on ownership and evidence.

## 4. Record and hand off the decision

When the human accepts a cross-cutting decision or requests implementation
delegation, use `docs/design/README.md` to find the owning topic record before
creating a file. Merge a narrow follow-up into that record; do not retain a
completed task plan, duplicate current guide, or searchable archive copy. Mark
the decision `Accepted`. After implementation, merge its lasting content into
Product, Architecture, guides, glossary, skills, and user-facing documentation,
then delete the record.

Give the implementation agent the purpose, visible behavior, existing seams,
failure and integrity rules, audience boundaries, acceptance evidence,
validation commands, and explicit non-goals.
Keep explanation-only and review-only requests read-only.

Complete this step only when an active design is decision-complete, the handoff
traces every requirement to an acceptance check, and no proposed behavior is
presented as already implemented.

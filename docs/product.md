# Product definition

ToppleCat is a delegation verification gate for Java/JUnit projects.

**AI accelerates implementation; humans strengthen verification. The delivery
behind an AI agent's done claim earns a current-run `PASS` only when every
required Gate passes.**

ToppleCat verifies the human-selected Executable Contract under the sealed
policy. It does not decide whether the upstream Spec is complete or grant
organizational approval.

## One delivery example

A Java developer asks an AI coding agent to implement a checkout discount. The
human selects the Spec, authors the public Acceptance Method and Typed Case
Rows, prepares reviewer-owned examples and optional Properties, and reads Spec
Review to confirm what will be checked. The agent implements against only the
public handoff and uses ordinary `./gradlew test` feedback.

After the agent claims completion, the same developer may act as the Reviewer.
Formal Verify normally runs the complete sealed public acceptance contract and
every enabled Independent Safeguard. ToppleCat records `PASS` only when every
required Gate passes in the current run; the Reviewer reads Verification Report
and decides whether that evidence is sufficient for the next delivery decision. Neither `PASS` nor
`FAIL` proves that no business rule was omitted.

The team may run ToppleCat locally, in CI, or through another workflow. That
placement does not change the product boundary.

Ordinary `./gradlew test` still runs the project's ordinary tests and public
acceptance methods together. Formal Verify selects only the public Acceptance
Methods and public Typed Case Rows in its compiler-defined Delivery Scope
during discovery, before tests run. An ordinary test, including one in a
selected acceptance class, does not enter formal Public Acceptance. Teams that
need both results run both tasks.

## Audience and roles

ToppleCat serves Java/JUnit product teams that delegate implementation to AI
coding agents while a human remains accountable for acceptance.

- The **Reviewer** reads the prepared contract and current Verification Report,
  then makes the delivery decision. The Reviewer may be a developer, Spec
  owner, tester, or another accountable team member; ToppleCat does not require
  a separate QA role or prior knowledge of a producer's technical vocabulary.
- The **Implementation Agent** receives the public contract and safe Gate-level
  feedback. It never receives reviewer-owned source, values, HTML reports,
  paths, counterexamples, replay material, raw failures, or PIT details.
- The **External Workflow** selects the current Spec, decides when and where
  ToppleCat runs, manages delivery history, and applies organizational policy.

## Two core use moments

1. **Before implementation handoff:** Spec Review shows one page per Java
   acceptance class. The Reviewer sees Javadoc beside the Scenario, expected
   results, and source of the checks before the agent starts work. Class
   Javadoc can explain source context, an authored data model, and how covered
   and pending flow branches relate to ACs. The page links only ACs in the
   checked contract and preserves explanatory examples as context. Multiple
   classes may reference the same versioned Java table definition, with
   offline links between the table and the Specs in the selected Review bundle.
   A Reviewer can follow a login name to the form Step and separately inspect
   the expected profile. An HTTP example documents what the author described.
   Only the test can establish what it sent and checked. Review presents each
   case as a complete BDD narrative in authored order, with declared operation
   inputs and executable comparisons beside the Step that owns them. When a
   checked operation has a clear match in local OpenAPI annotations or a
   GraphQL query and schema, Review can add sourced interface text beside the
   declaration. The adopting project owns those descriptions. They add no
   rule and do not prove what a client sent. The
   [authoring guide](guide/authoring.md#reuse-api-descriptions-in-bdd-reports)
   explains the sources and their limits.
2. **After the agent's done claim:** formal Verify produces Current-run Evidence
   and Verification Report so the human can judge the delivery before accepting
   it or submitting a PR. For a login case, the Reviewer can read Bob's form
   username, the expected 401 and 200 responses, and the profile checks in order,
   then continue to Alice without opening another card. If the profile returns
   `acct-other` while the independent account readback is `acct-bob`, the sample
   regex can pass while the ID equality check fails. Verify links that failure to
   its recorded values and Java declaration. If the public test already has
   a Spring MVC route with a prefix, Verify can reuse the matching controller's
   OpenAPI summary on both profile reads. Each read keeps its own expectations.
   The registration tells the Reviewer which description fits the route.
   Only the project test can establish what it sent and received.

The normal Verify command is the full-project command used in CI. A Reviewer
may instead request a fast report for a just-finished feature by selecting its
ACs through one Java acceptance class or explicit AC IDs. That report says exactly
which ACs ran and, beside a scoped `PASS`, says it does not mean the complete
executable contract passed. Sealing is never scoped: it always protects the
complete executable contract and policy.

Both HTML reports are human, reviewer-only reading surfaces. Java/JUnit
Acceptance Methods and Typed Case Rows remain the Executable Contract;
generated JSON and HTML are projections. The acceptance skill can transfer a
human-supplied Spec draft into Java, Javadoc, and Typed Case Rows. The human
or upstream workflow decides which work to pursue and whether to keep the draft.

## Java adoption boundary

ToppleCat 0.6.0 requires JDK 25 to build and run ToppleCat.
Its Java modules and the adopting project's acceptance source target Java 25.
The Gradle daemon and contract compiler run on JDK 25.

Verification Report serves Reviewers with different technical backgrounds. Its
first layer uses reader outcomes such as `Passed`, `Problem found`, `Comparison
completed`, and `Unable to assess`; canonical Gate verdicts and raw
producer evidence remain available in collapsed technical details. The run
summary also pairs PIT outcome names with short explanations. A completed expected-result
comparison means that the comparison ran, not that expected and actual values
matched. A failed case without operation declarations leads with its authored
input and structured expected/actual differences before Scenario Steps and raw
failures. An operation-bearing AC presents its cases as complete BDD narratives
in authored order, with declared inputs, expected groups, and comparison results
beside their operations.

Each Verification Report keeps every Acceptance Condition's ID, title, status,
plain-language result, and five safeguard outcomes visible. A safeguard that
found a problem or could not be assessed is visually emphasized with its
recorded reader-safe reason. For an AC whose admitted Scenario declares
operations, the report opens every case narrative in authored BDD order. An AC
without operation declarations starts with its key result only. The Reviewer
can collapse or reopen an AC, or use the report-wide control to change all ACs
to the key-result view. Technical evidence remains a separate deliberate
disclosure. Links to an AC or safeguard reveal the required reader content
before positioning the page, while the controls preserve the Reviewer's place.

For either reading moment, the Reviewer may select `--language en` or
`--language zh-TW` on that command. English is the default. This changes only
ToppleCat-owned HTML presentation; it does not translate authored or
producer-owned text, select a different Delivery Scope, alter the Executable
Contract, or influence the Mechanical Seal, Current-run Evidence, Gates, or
safe Implementation Agent feedback.

## Public project page

The public project page gives Java developers an adoption-oriented view of the
same product boundary: an agent's done claim earns `PASS` only when every
required Gate passes in a current run. It explains the independent checks and
the Reviewer’s final responsibility in English and Traditional Chinese, then
points developers to the Java/JUnit installation path and source repository.
It now shows five image-backed, clearly labelled synthetic checkout
demonstrations: Public Acceptance, Hidden Tests, Property-Based Testing,
Mutation Testing, and Contract Integrity. Expected Consumption remains a
required expected-output assertion check within Public Acceptance rather than a
separate public demonstration. Each card is labelled as a
reproducible demonstration and opens an excerpt from its matching synthetic
Verification Report alongside bounded explanations of what changed, what was
observed, what the Gate verdict supports, and what it cannot prove. A fully
synthetic demonstration may show the report details needed for a human visitor
to understand how ToppleCat caught the synthetic delivery. It is not an
Implementation Agent handoff, another report for an actual delivery, contract
input, Verification Report, Current-run Evidence, safe Implementation Agent
feedback, or source of organizational approval.

The page's Get started section also explains adoption in an existing agent
workflow. A Spec-driven tool or project-local skills choose and shape the work;
the repository-local `topplecat-acceptance` skill binds its selected ACs to the
public Java/JUnit contract; then the Reviewer uses ToppleCat's formal sequence.
It links to Spec Kit, Superpowers, and Matt Pocock's skills as optional external
references without treating any of them as a ToppleCat integration or changing
their ownership of the Spec, plan, or task state.

## Public technical documentation

The current explanation is published in English and Traditional Chinese at the
[official documentation site](https://topplecat.samzhu.dev/docs/). It serves
first-time visitors, Reviewers, and adopters with different technical
backgrounds. Before an installation command, Documentation Home must let a
reader answer what ToppleCat is, which AI-delivery problem it addresses, what
it checks, how one delivery flows, which private reports a human reads, and
which decisions stay with people. Formal terms follow a concrete checkout
example and plain questions instead of carrying the introduction themselves.

Readers can first learn the Java/JUnit SDK directly in the Authoring guide,
then optionally run the synthetic five-safeguard cart-orders learning project,
open the local HTML Verification Report retained for each route, continue into
project adoption, ask an AI to help with public setup, or use the verification,
troubleshooting, and exact reference pages. The learning project is
evidence-oriented teaching material, not a required installation step or a
delivery decision surface.

Each page is a static projection of the current Product, Architecture, guides,
glossary, and release notes, with an exact page-level Markdown sibling that a
human may give to an AI for explanation or public implementation help. That
convenience does not transfer responsibility for business-rule completeness or
the delivery decision to the AI. The site adds no authority over the Executable
Contract, no runtime translation, and no delivery evidence surface.

## Responsibility boundary

| ToppleCat owns | The human, team, project, or external workflow owns |
| --- | --- |
| Binding externally selected ACs to ordinary Java/JUnit acceptance work | Selecting the current Spec and making its rules and examples complete |
| Checking and mechanically sealing contract bytes and verification policy | Organizational review, approval, delivery history, and sign-off |
| Fresh formal verification, independent Gate results, and current-run evidence | Deciding who runs ToppleCat and whether it runs locally, in CI, or elsewhere |
| Reviewer-only reports and safe implementation-agent feedback | PR creation, merge enforcement, task management, and Spec lifecycle |
| Showing clear local API descriptions beside selected operation declarations | Maintaining API descriptions and client behavior, and deciding whether tests fully describe a delivery |
| The fixed managed PIT profile, exact Acceptance Method attribution, and Mutation Gate policy | Ordinary unit/QA tests, custom PIT, performance, and security programs |
| Resolving shared table references and projecting them in offline Spec Review | Authorizing schema sources and deciding which generated table definitions to commit |
| Plaintext Reviewer Custody as a mechanical handoff safeguard | Encryption, hostile-process isolation, CI isolation, and operating-system security |

ToppleCat starts at the executable acceptance boundary. It is not an AI
development platform, task or Spec manager, CI product, general test framework,
approval system, or security boundary.

For example, a workspace test can use a request DTO generated from OpenAPI.
Before a controller exists, Spec Review can already explain the request's
`name` field and show which interface declared the operation. The Reviewer
can compare that declaration with the intended service. Only the test run
can supply an actual response.
The Adopting Project decides whether and how to generate API interfaces, DTOs
and clients. ToppleCat does not install, configure or invoke API generators.
It can [reuse matching local API descriptions](guide/authoring.md#reuse-api-descriptions-in-bdd-reports).
The case still specifies that the creator receives the `MANAGER` role, and the
test checks the response's raw `role` key independently of a generated DTO
getter. In the GraphQL example, the public test uses `Current.graphql` and
`Create.graphql`. `Current` selects the existing workspace's `name` and `role`.
`Create` selects the new workspace's `id` as `identifier` and its `role`, but
not its `name`. A test can pass the selected document text to its existing
HTTP client and independently check the query and variables the client wrote.
Spec Review can identify those confirmed files once for the AC. Verification Report can
say they match the seal only after current full-contract integrity succeeds.
Neither disclosure proves an HTTP request was sent. The adopting project owns
code generation, client setup, request behavior, and assertions.

The team decides which claims need proof and what evidence supports them. A
project test owns its observation interface and assertions. For example, a
sign-in test can check the HTTP response and read account and identity state
through SQL or a readback API. The project or CI provides the service
lifecycle, credentials, isolation, and cleanup. No database is required.
ToppleCat runs the checked contract and evaluates its existing Gates and
evidence. An HTTP response, mock, or schema annotation alone does not establish
stored state. Missing readback does not create a new ToppleCat status.

An Adopting Team may run `toppleCatSchema` to refresh shared table classes. With
no schema configuration, the plugin looks for one Liquibase main-resource root
and static evidence of a supported PostgreSQL driver. The usual Spring Boot
root is `src/main/resources/db/changelog/db.changelog-master.yaml`. The plugin
does not resolve project dependencies during discovery, start Spring, run
tests, or use a project database. A rebuild requires a working
Docker-compatible runtime and resolves separate capture dependencies with
pinned defaults through the project's configured repositories, without
resolving its test runtime. It applies the migrations to its own disposable PostgreSQL instance
and inventories application tables after migrations. With no migrations and no
explicit snapshot, the task succeeds as unmanaged and leaves table sources
alone. Ambiguous or unsupported project evidence fails clearly.
An explicit Liquibase JSON snapshot remains available through
`snapshotFile`, `namespaces`, and `shareableTables`. The task compares observed
structure with generated Java and reports coverage gaps. A schema difference
does not change a Gate verdict or prove acceptance tests exercise the affected
behavior.

## Independent evidence

Hidden Tests, Property-Based Testing, and Mutation Testing answer different
questions. They may appear together in Verification Report, but one result
never supplies evidence for another and Mutation Testing is never blended into
a project-wide score.

An absent result keeps its reason:

- `DISABLED`: the sealed human policy turned the safeguard off;
- `NOT_APPLICABLE`: it was enabled but no declaration applied to the scope; or
- `INCOMPLETE`: trustworthy current-run evidence was required but not produced.

PIT owns its operator and outcome meanings. ToppleCat preserves PIT's raw terms,
attributes observations to exact public Acceptance Methods, and applies a
sealed ToppleCat Gate policy. A project's other PIT workflows remain outside
ToppleCat evidence.

Managed Mutation Testing also requires a passing Public Acceptance baseline.
When a public example already finds a problem, ToppleCat records Mutation
Testing as `INCOMPLETE`: it cannot truthfully say how the unchanged Acceptance
Method reacted to a temporary production change. Any producer output remains
reviewer technical context, not a Mutation verdict for that AC.

PIT can also fail while checking the original program after Public Acceptance
passes. In that case the report keeps the passing public cases visible and
explains that PIT could not finish its baseline run. `JUNIT` remains `PASS`,
`MUTATION` is `INCOMPLETE`, and an AC with no failed check is `NOT_REPORTED`.
If a public case fails in the same run, the report keeps both observations and
the required failure determines the aggregate `FAIL`. ToppleCat names a case
only when current-run evidence identifies it. A missing, skipped, or unusable
required result cannot pass, and a failure without a row remains a run-level
failure.
Verification Report presents that state as `Unable to assess` and explains that
the original Public Acceptance did not supply a passing baseline; it does not
present the state as a test-strength finding.

In Verification Report, Mutation Testing starts with the Reviewer question for
each selected AC: did its unchanged public Acceptance Method detect every
temporary production-behavior change attributed to it? When a completed
matrix lacks that method's detection of an attributed change, the AC fails
Mutation Testing and the aggregate Gate fails. Public
Acceptance, Hidden Tests, Expected Result Check, Property-Based Testing, and
Mutation Testing stay visibly separate in the same AC card. Raw PIT outcomes
and attribution remain available as reviewer technical evidence; they do not
become a claim that the unmodified program is correct in every case.

For example, checking the exact total can catch a missing discount even
when a second rule only checks that the total is nonnegative. The Reviewer
sees one change in the PIT total and a missing detection under the second
rule. Multiple ACs can miss the same change. The report distinguishes unique
changes from the number of AC entries and preserves PIT's outcome for each.
A timeout says that execution exceeded its limit. It cannot establish that
the test passed.

Each affected AC shows counts and details for the changes its own method
missed. Its cards describe the change and show a source line when unambiguous.
Exact replacement text requires both the PIT description and source context.
Short explanations remain available beside unfamiliar terms. These details
stay in reviewer material. During a long run the developer can follow the
number of results received without exposing test data. Progress has no role
in a Gate or delivery decision.

## Product-fit test

A proposed capability belongs in ToppleCat only when all four answers are yes:

1. Does it improve the human's pre-handoff contract review or post-done
   verification of an AI delivery?
2. Does mechanical verification require ToppleCat to own it, rather than a
   human decision, project test, or external workflow?
3. Does it preserve human authority, authoritative inputs, Evidence Fidelity,
   Independent Safeguards, and reviewer/agent information boundaries?
4. Does it fit the four-module Java/JUnit product without another authoring
   language, CLI, compatibility surface, workflow manager, or development
   platform?

When a proposal fails this test, record the correct owner instead of expanding
ToppleCat around it.

## Documentation ownership

| Document | Responsibility |
| --- | --- |
| Root README | First-time understanding, shortest useful example, and adoption-critical boundaries |
| Product definition | Audience, product promise, use moments, ownership boundary, and product-fit test |
| Architecture and guides | Current supported behavior, data flow, commands, diagnostics, and safety rules |
| Design workspace | Accepted but not-yet-implemented decisions only |
| ToppleCat glossary | One precise meaning for each ToppleCat domain term |
| Repository skills | Repeatable agent process and pointers to authoritative facts |

The README remains an entrance rather than a reference manual. Exact operators,
attribution formulas, event lifecycles, custody paths, schemas, proxy
constraints, and configuration details belong in Architecture or the relevant
guide.

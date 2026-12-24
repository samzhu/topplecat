# ToppleCat glossary

ToppleCat's shared language for its executable acceptance boundary. This is a
glossary of product concepts, not an implementation guide or delivery plan.

## Executable contract

**Executable Contract／可執行契約**:
The human-authored Acceptance Methods and Typed Case Rows that define what
ToppleCat mechanically verifies. Humans remain responsible for whether its
business rules and examples are correct and complete.
_Avoid_: BDD executable file, generated report, inferred requirement

**Acceptance Condition (AC)／驗收條件**:
A stable, externally chosen `AC-...` rule that ToppleCat binds to executable
acceptance work. ToppleCat does not invent an omitted rule.
_Avoid_: requirement guessed from tests, canonical test

**Acceptance Method／驗收方法**:
The one public Java/JUnit method that binds an Acceptance Condition to its
executable examples. It describes the Scenario for that condition.
_Avoid_: `ToppleTest`, canonical test

**Scenario／情境**:
One ordered Given, When, Then, and And execution of an Acceptance Method for
one Typed Case Row. It is the whole narrative, not a name for a capability.

**Stage／階段能力**:
A reusable business-capability object that supplies related Steps and holds
ordinary state for one Scenario execution. A Stage is neither a narrative phase
nor a separate Scenario.
_Avoid_: phase field, Scenario parameter

**Step／步驟**:
One business action or observation selected within a Scenario. A Step belongs
to the executable contract even though its implementation is ordinary Java.

**Operation Declaration／操作宣告**:
A Java declaration that assigns an operation ID, receiver, method, URI source,
content type, and expected keys to a Step method. It describes the contract.
It does not prove the client's transport behavior.

**Operation Input Binding／操作輸入綁定**:
An explicit binding from a Typed Case Row input to a named operation and
location, such as the `username` form field on a login POST. A case key's name
alone does not establish its transport location.

**Supplemental API Description／API 說明補充文字**:
Safe text matched from local OpenAPI annotations or from a confirmed GraphQL
query and schema, shown beside a selected operation in reviewer reports.
Spec Review can label the source of a description as an interface declaration
when a matching controller is absent. This identifies the declaring method
only. It establishes neither service ownership nor route registration.
The test can select a query file directly in a checked Step and pass its text
to its own client. The selected public file belongs to the Executable Contract.
The schema's descriptive text stays outside the Mechanical Seal.
Spec Review may also identify confirmed public query filenames once per
relevant AC with Step references. If a file cannot be confirmed, it names the
Step. Verification Report may say confirmed files match the seal only after
successful current full-contract integrity comparison. In
Verify, a route registered in the public test's existing Spring MVC context
can identify the controller that supplies this text. Neither disclosure nor
description proves a request was sent, adds contract rules, establishes
observed results, or affects a Gate.
_Avoid_: inferred requirement, verified request

**Operation Check／操作檢查**:
A Java-declared predicate over selected JSON values observed by an operation.
ToppleCat runs it after the owning Step method returns normally and records its
operands and outcome. It does not consume an expected key. Only `c.verify` of
the complete expected value does that.

**Typed Case Row／型別案例資料列**:
An authored JSON or YAML example containing an AC ID, inputs, and expected
results. It is contract input; a generated trial is not a Typed Case Row.

**Structured Java Documentation／結構化 Java 文件**:
Markdown Javadoc for narrative and Java references, paired with typed Java
table, column, and constraint declarations. It describes the authored model;
it does not establish a business rule or database behavior.
_Avoid_: generated schema, inferred requirement

**Reviewed Table Catalog／審閱資料表目錄**:
The explicitly shared Java table definitions referenced by one or more
acceptance classes. Spec Review resolves and displays those definitions from
the checked compiler projection. A catalog describes structure; it does not
prove that an Acceptance Method writes or reads the described data.
_Avoid_: inferred schema, database truth

**Observed Schema／觀測到的資料庫結構**:
The structural inventory captured by the plugin-owned disposable rebuild from
project migrations, or imported from an explicit snapshot. Its coverage
describes which application objects the source made available; it is not the
Reviewed Table Catalog or an Executable Contract.
_Avoid_: database state, restored database

## Verification safeguards

**Hidden Tests／隱藏測試**:
Reviewer-controlled Typed Case Rows that run an existing public Acceptance
Method with independently chosen examples. They do not create private rules.
_Avoid_: a Property presented as hidden coverage

**Mutation Testing／突變測試**:
The safeguard that changes production behavior and measures whether public
acceptance work detects the change. For a selected AC, its unchanged public
Acceptance Method must detect every mutation exactly attributed to that AC;
its evidence is independent of other safeguards.

**Mutation Attribution／突變歸因**:
ToppleCat's mapping of a Mutation Testing result to the exact public Acceptance
Method and Acceptance Condition whose execution covered it. Attribution
preserves the producer's mutation outcome and does not infer business meaning
from missing coverage.

A mutation appears once in the run total and once under each AC whose
public method covered it without a matching detection. A different AC may
have detected the very same mutation. An absent detection alone says
nothing about whether the method completed normally. Source coordinates and original source
lines are reviewer-only diagnostics; an exact replacement is shown only when
the producer description and unique source context establish it.

**ToppleCat Managed Mutation Profile／ToppleCat 託管突變設定**:
The versioned, product-owned PIT version and exact operator set used by formal
Verify's Mutation Testing producer. Other PIT workflows remain outside
ToppleCat evidence and Gates.
_Avoid_: user-configured formal producer, universal AI mutator standard

**Contract Quality Advisory／契約品質提醒**:
A reviewer-only, non-blocking reminder of a possible expected-projection
quality risk. It does not infer business rules, affect the Seal, Verify evidence,
or any Gate, and never appears in public handoff material or
`agent-feedback.json`.

**Property-Based Testing／性質導向測試**:
The safeguard that exercises a human-approved invariant with bounded generated
inputs. It is testing evidence, not proof and not a hidden variant.
_Avoid_: a reviewer-specific generated invariant

**Property Discard Evidence／Property 捨棄證據**:
The canonical JSON choices for every generated input rejected before it became
a completed Property trial. ToppleCat retains it as current-run evidence with
a neutral explanation; it is not a new business rule or a Typed Case Row.

**Independent Safeguard／獨立防線**:
A safeguard whose current-run evidence answers only its own question and cannot
be replaced by another safeguard's evidence. After contract integrity passes,
Hidden Tests and Property-Based Testing produce their own result even when
Public Acceptance fails. Mutation Testing additionally needs a passing Public
Acceptance baseline; otherwise its result is `INCOMPLETE`. If Public Acceptance
passes but PIT cannot complete its original-program check, `JUNIT` remains
`PASS` and `MUTATION` is `INCOMPLETE`. A required failure still determines the
aggregate `FAIL` when another safeguard is incomplete.
_Avoid_: a passing gate used as coverage for a different gate

## Delivery and evidence

**Spec Review／規格審閱**:
A reviewer-only, human-readable projection of the prepared contract. It has
one page per acceptance class. The page shows class and method Javadoc, the
compiler-described Scenario, checked public and reviewer rows, Properties,
and Java source. Review shows the contract before execution results exist.
Explicit operation declarations link case inputs to a Step and transport
location. A case input's name alone does not establish an HTTP parameter.
Authored HTTP examples are explanatory.
_Avoid_: Contract Review, Public Spec, Living Documentation

**Verification Report／驗證報告**:
The reviewer-only, human-readable projection of one formal Verify run and its
diagnostics, including recorded operation-check outcomes when present. It
keeps case results, safeguard observations, and the aggregate Gate verdict
distinct. It is distinct from machine-readable Current-run Evidence and safe
agent feedback.
_Avoid_: Verification Evidence, blended quality report

**Evidence Fidelity／證據忠實性**:
The requirement that ToppleCat projections preserve observed contract and
producer outcomes without adding, omitting, renaming, or reinterpreting them.
A failing or incomplete result remains valid evidence when it truthfully
records what happened.

**Delivery Scope／交付範圍**:
The Acceptance Conditions covered by one verification run. A normal Verify
covers the complete contract. A scoped Verify gets its ACs from one Java
acceptance class or explicit AC IDs. It names what is being verified,
not a task lifecycle.

**Mechanical Seal／機械封印**:
The content-based integrity record over the complete executable contract and
verification policy. It confirms consistency, not human or organizational
approval.
_Avoid_: sign-off, approval decision

**Reviewer Custody／審閱者保管**:
The reviewer-controlled local holding area for Hidden Tests and their
Mechanical Seal. It is custody, not encryption or a security boundary.

**Current-run Evidence／本次執行證據**:
The evidence produced by the active formal verification run. Archived output
is diagnostic material and cannot replace it.

**Aggregate Verdict／彙總判定**:
The current formal run's `PASS`, `FAIL`, or `INCOMPLETE` conclusion for the
selected Delivery Scope. `PASS` means every required Gate passed under the
sealed policy in this run; it is evidence, not proof that the business rules
are complete, an acceptance recommendation, or organizational approval.
For a non-empty Delivery Scope, Verification Report states this restriction
beside its `PASS` conclusion.
_Avoid_: delivery recommendation, sign-off, proof of correctness

## People and orchestration

**Adopting Team／採用團隊**:
The people who use an Adopting Project's SDD workflow and ToppleCat for a
delivery. It is a team-level term, not a name for one human or AI agent.
_Avoid_: SDD user, ToppleCat user, consumer

**Adopting Project／採用專案**:
A Gradle-based Java project in which an Adopting Team uses both its SDD
workflow and ToppleCat. It contains that delivery's source, Spec, and contract
material; it is not the ToppleCat framework repository.
_Avoid_: SDD project, consumer repository, ToppleCat project

**ToppleCat Maintainer／ToppleCat 維護者**:
A person who develops, validates, or releases the ToppleCat framework. A
ToppleCat Maintainer is distinct from an Adopting Team even when one person has
both responsibilities.
_Avoid_: consumer developer, adopting developer

**Reviewer／審閱者**:
The human accountable for reading the prepared Executable Contract and the
current Verification Report, then deciding whether to accept the delivery. The
Reviewer may be the developer, Spec owner, or another team member; ToppleCat
does not define a separate organizational role or grant approval.
_Avoid_: mandatory QA department, automated approver

**Implementation Agent／實作代理**:
The AI coding agent that implements against the public handoff and may receive
safe Gate-level feedback. It does not receive reviewer-owned contract material
or either reviewer-only HTML report.
_Avoid_: Reviewer, approval authority

**Public Product Demonstration／公開產品示範**:
A clearly labelled, fully synthetic red-team example for human visitors to the
project page. It explains what ToppleCat can observe and which Gate rejects the
synthetic delivery; it is neither an Implementation Agent handoff nor a
Verification Report, Current-run Evidence, or approval for an actual delivery.
Synthetic report details may be shown only for that explanatory purpose.
_Avoid_: public export of a real delivery, safe agent feedback

**External Workflow／外部工作流程**:
The human or automation that chooses the current Spec, decides when and where
ToppleCat runs, manages delivery history, and applies organizational policy.
ToppleCat supplies verification mechanisms and evidence, not workflow
orchestration.
_Avoid_: ToppleCat-managed task or Spec lifecycle

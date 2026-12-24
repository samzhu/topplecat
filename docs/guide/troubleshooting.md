# Troubleshooting

This guide is also available as the [official English technical documentation](https://topplecat.samzhu.dev/docs/troubleshooting/)
and [Traditional Chinese documentation](https://topplecat.samzhu.dev/docs/zh-TW/troubleshooting/).

## Use a JDK 25 runtime and Java 25 source

ToppleCat 0.6.0 uses JDK 25 for the Gradle daemon and contract
compiler. Configure the adopting project to compile acceptance source with
`--release 25` as well.

Before using the current build in an existing project, manually remove stale
generated Spec Review HTML and `evidence.json` under `build/topplecat/`. Keep
reviewer custody in `.topplecat/` and authored Java sources and case data in
`src/test/` and `src/hiddenTest/`.

## Schema refresh cannot start PostgreSQL

`toppleCatSchema` needs a working Docker-compatible runtime when it rebuilds a
database from Liquibase migrations. Start Docker Desktop or the compatible
daemon. If the task cannot start PostgreSQL, run `docker info` to check CLI
connectivity. Fix connection or permission errors before retrying. The runtime
must be able to access the pinned PostgreSQL image.

The plugin resolves its separate, pinned Testcontainers, PostgreSQL JDBC, and
Liquibase dependencies through the project's configured repositories. It does
not resolve the project's test runtime. If Gradle cannot resolve those plugin
dependencies, check the repositories and network access used by this build.

If the task reports multiple Liquibase entry points, set
`toppleCat.schema.rebuildSettings["changelog"]` to the intended module-relative
file. The file must exist, and the path cannot contain unresolved placeholders.
The project must declare a PostgreSQL JDBC driver outside its test-only
dependencies. For a container startup error, check Docker availability,
permissions, and access to the pinned image. For a Liquibase worker error, check
the changelog path, syntax, and migration prerequisites. These early failures
appear in Gradle output and do not guarantee a `report.md`; the task writes that
report after unmanaged discovery, an inventory with reported gaps, or a
completed refresh.

## The acceptance method breaks Scenario authoring

`toppleCatCheck` requires a public `@ToppleAcceptanceTest("AC-...")` method
that uses direct `scenario.given|when|then|and(stage).step(...)` calls. Declare `ToppleCase` first, one non-generic
`ToppleScenario` second, then distinct non-final concrete `ToppleStage`
parameters with accessible no-argument constructors. Move setup, service calls,
assertions, local variables, helper calls, and control flow into Stage methods.

## Spec Review refuses the selection

Run plain `toppleCatReview` for every class with a ToppleCat Acceptance
Method. To review one class, give the exact binary name:

```bash
./gradlew toppleCatReview --test-class example.CheckoutAcceptanceTest
```

Quote a nested binary name such as `'example.CheckoutTest$Coupon'`. Verify
accepts either one `--test-class` or repeated `--ac` selectors. With an old
`--spec` command, remove the option for Check. For Review or Verify, use a
Java scope or run the task without a selector.

## An API description is missing or a query changed

API descriptions appear only when ToppleCat can match a selected operation to
one supported local source. Use the matching rules in the [authoring guide](authoring.md#reuse-api-descriptions-in-bdd-reports).
An omitted description means ToppleCat could not confirm a unique supported
match, or could not read the local schema or parser. It does not change the
contract or its verdict.

If `WorkspaceApi#add` appears only in Review, check whether a controller
implements that operation. Review can use a compiled declaration before
implementation. Verify skips that source. If neither report shows the text,
check the module's main class output, HTTP method, full path, request format
and service title. When `role` becomes `accessLevel`, the old `role` check
remains in the case and loses its matching description. Run the test to
check the actual response.

Keep declarations and observations separate while diagnosing a missing field.
In the synthetic example, the FORM binding names `username`, while the probe
checks that the login used a form field and that the later profile request had
a session Cookie. The client sends `X-Locale`, but its test does not
independently check that header's location or value.

If Spec Review cannot identify the document behind an HTTP Step, put
`ToppleGraphQl.document("Create")` directly in that Step. Pass the returned
text to the request helper. Check for a single `Create.graphql` or `Create.gql`
under `src/test/resources/graphql-documents/`. A main resource, an archive,
a dynamically computed name, or both extensions cannot satisfy this explicit
selection at Seal. If a file is listed but descriptions are absent, check the
[selection and SDL limits](authoring.md#graphql-matches).

Query integrity is separate from optional description parsing. A confirmed
query or effective-resource byte change fails integrity before JUnit. If the
effective query resource is uncertain, integrity is incomplete and JUnit does
not run. Remove resource rewriting and make the processed and runtime bytes
match the checked source before retrying. For an intentional query change, run
Check and Review, inspect the complete contract, then Reseal. Any Verify
selection still checks confirmed query files across the full contract. Use the
[API example's isolated wrong-role procedure](../examples/api-descriptions/README.md#inspect-a-wrong-role)
to compare expected and observed values with the same Reviewer state and Seal.

## A `.feature` file is ignored

Write the contract as Java/JUnit Acceptance Methods and Typed Case Rows.
Use the acceptance skill if the starting point is a human-authored Spec draft.
See the [authoring guide](authoring.md#prepare-java-review-context).

## A row or selected AC has no acceptance binding

If Check reports `No public ToppleCat JSON/YAML cases found`, confirm the
module and its `src/test/resources/topplecat/cases/` directory. Add the
public row that matches the Java method. For an empty practice module, see [the starter](getting-started.md#preview-a-first-case).

Add one compilable public `@ToppleAcceptanceTest` with the same literal AC ID,
or correct the `acId` or `--ac` selection. A hidden row cannot create an AC.

## Reviewer coverage is incomplete while a Property passed

This is intentional. `REVIEWER_JUNIT` requires executed hidden typed rows;
Property-Based Testing has independent input and evidence. Add a hidden row for
each selected AC, or explicitly disable `hiddenTests` and reseal the policy if
the team intentionally uses PBT without Hidden Tests.

## Property evidence is incomplete

Check that a Property has a literal existing AC, exactly one `PropertyTrials`
parameter, one `forAll(...).check(...)`, bounded generators, and valid trial,
discard, shrink, and coverage limits. A filter that exhausts its discard budget
or a failed coverage requirement is `INCOMPLETE`, not a passing assertion.

An actual counterexample is different: it is `PROPERTY=FAIL` and Verify still
runs the later Mutation safeguard. `PROPERTY=INCOMPLETE` instead means the
Property task did not complete, or its current events/JUnit evidence was
missing or damaged. Do not inspect an earlier run as a replacement.

## PIT cannot assess mutation detection

If Public Acceptance passed but PIT failed while checking the original
program, the report keeps the public cases as passed and explains that
Mutation Testing could not be assessed. The machine evidence can show
`JUNIT=PASS` and `MUTATION=INCOMPLETE`. An AC with no failed check remains
`NOT_REPORTED`. A completed managed PIT matrix with no mutants also leaves
`MUTATION=INCOMPLETE` because no mutation could be assessed. The report names
the original-program stage only when current PIT evidence confirms it.
Otherwise, the cause stays unknown.

A mutation that an exactly attributed public method missed is a different
result. Missing, stale, damaged, interrupted, or unusable matrix evidence
cannot establish either outcome. PIT's official outcome names remain
unchanged. An exit code or previous run cannot identify a failed case or PIT
stage. If Public Acceptance also fails, the report keeps both observations and
the required failure makes the aggregate verdict `FAIL`.

Address a cause only when current evidence establishes it. If the cause is
unknown, inspect the current PIT evidence before running Verify again. Do not
disable a safeguard or reseal the contract to clear this error.

## PIT says KILLED but an AC still needs attention

Open that AC's mutation detail and compare it with the current technical
evidence. A different method may have detected the change. An individual
`TIMED_OUT` result needs a timing investigation. It does not establish
that the original program failed. If the counter pauses, a batch may still
be running. See [Reading Mutation results](verification-and-evidence.md#reading-mutation-results)
before changing any assertion.

## PIT reports RUN_ERROR for one change

[PIT](https://pitest.org/quickstart/basic_concepts/) encountered a problem
while testing that mutation. Preserve the status separately from `SURVIVED`.
PIT 1.25.5 [sets its detection flag](https://github.com/hcoles/pitest/blob/1.25.5/pitest/src/main/java/org/pitest/mutationtest/DetectionStatus.java)
for this outcome. Only matching method evidence can establish AC detection.
Inspect the mutation, current technical evidence and local runner diagnostics
privately. A count of zero reported tests alone cannot identify where the
process stopped. If the cause is unknown, say so. Read the Mutation Gate and
aggregate verdict separately.

## Mutation evidence is missing or fails

Formal Verify owns the PIT producer. It pins PIT 1.25.5 and the fixed
`topplecat-managed-v1` profile, targets only compiler-emitted public Acceptance
Methods, and writes its internal current-run XML. Do not configure a custom
producer, custom report path, or project `pitest` task for ToppleCat; those are
not supported formal-evidence inputs. A missing, damaged, interrupted, stale,
profile-mismatched or non-full-matrix managed result leaves the
Mutation Gate incomplete.

Project-wide `tasks.withType(PitestTask)` configuration remains available for a
separate project PIT workflow. It cannot alter formal Verify's managed producer
or its evidence.

When PIT produced mutants but none map exactly to a public Acceptance Method,
the Mutation Gate fails because ToppleCat cannot claim public-contract
attribution. When an AC did cover mutants but its own method did not detect
every attributed mutant, that AC and the aggregate Gate fail; there is no
percentage threshold or project-wide mutation score. An AC with no covered
managed-profile mutant is instead an attribution gap for reviewer judgment once
another AC has exact attribution. Inspect the reviewer-only
`mutation-results.json` and Verification Report to see the unmodified PIT
outcomes, mutators, descriptions, and selector relationships. Verify writes
reports, safe feedback, and re-hides reviewer source before returning the
aggregate failure; stale producer reports cannot be reused.

## Contract integrity failed

The sealed acceptance source closure, public rows, Gradle logic, semantic definition,
or policy changed. Restore reviewer custody, make the
intended change, then Check, Review, and Reseal. Do not edit sealed public
contract inputs in the implementation handoff. If Verify says an existing
Mechanical Seal is missing, run `toppleCatSeal`; Verify never replaces approval
on its own.

## Custody cannot be restored

Custody state is reviewer-local under
`~/.topplecat/projects/<sha256-project-key>/escrow/`. The project must be opened
at the same resolved path and with the reviewer state available. Prior-format
custody is not migrated; create a new sealed reviewer state.

# Troubleshooting

This guide is also available as the [official English technical documentation](https://topplecat.samzhu.dev/docs/troubleshooting/)
and [Traditional Chinese documentation](https://topplecat.samzhu.dev/docs/zh-TW/troubleshooting/).

## Use a JDK 25 runtime and Java 25 source

ToppleCat 0.5.0 uses JDK 25 for the Gradle daemon and contract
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

## A `.feature` file is ignored

Write the contract as Java/JUnit Acceptance Methods and Typed Case Rows.
Use the acceptance skill if the starting point is a human-authored Spec draft.
See the [authoring guide](authoring.md#prepare-java-review-context).

## A row or selected AC has no acceptance binding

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

## Mutation evidence is missing or fails

Formal Verify owns the PIT producer. It pins PIT 1.25.5 and the fixed
`topplecat-managed-v1` profile, targets only compiler-emitted public Acceptance
Methods, and writes its internal current-run XML. Do not configure a custom
producer, custom report path, or project `pitest` task for ToppleCat; those are
not supported formal-evidence inputs. A missing, damaged, interrupted, stale,
profile-mismatched, non-full-matrix, or zero-mutant managed result leaves the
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

The 0.2.0 custody state is reviewer-local under
`~/.topplecat/projects/<sha256-project-key>/escrow/`. The project must be opened
at the same resolved path and with the reviewer state available. Prior-format
custody is not migrated; create a new sealed reviewer state.

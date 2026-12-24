# Read API operations in acceptance reports

This synthetic Spring application sends real loopback HTTP requests. Its three
Acceptance Conditions cover five Typed Case Rows. The rows exercise login
before and after session creation, REST workspace creation, GraphQL workspace
creation, and a duplicate GraphQL name.

Read the [REST Acceptance Methods](src/test/java/demo/ApiAcceptanceTest.java)
and the [GraphQL Acceptance Method](src/test/java/demo/WorkspaceTest.java) beside
their case rows. The BDD reports add matching text from the local OpenAPI
annotations and GraphQL schema. They keep each operation, input location,
case value, expected result, and recorded comparison together.

The login FORM binding names `username`, but the controller's
`@RequestParam("username")` has no explanatory text. The report does not
attribute a username description to OpenAPI. The test probe independently
checks that the login used a form field and whether the later profile request
carried a session Cookie. The REST workspace operation declares `X-Locale` as
a HEADER input, but this sample does not independently verify that location.
The declaration remains distinct from an observed result.

The two GraphQL cases both expect HTTP 200. `unique-name` expects the new
identifier and `MANAGER`. `duplicate-name` expects `null` and `NAME_TAKEN`.
Both Steps post to `/graphql` through the same `RestTestClient`. They call
`ToppleGraphQl.document("Current")` and `ToppleGraphQl.document("Create")`
directly. The helper sends those strings and reads the body the client wrote
with `getRequestBodyContent()`. The test separately checks both query strings
and compares the second request's `variables.title` with the case input.
Only the title is projected for the operation check. No request interceptor
is needed. The [generated-source variant](generated-types/) keeps Spring's
`GraphQlClient.documentName(...)` path.

The GraphQL descriptions explain `variables.title` and the response alias
`data.created.identifier`. They do not supply those expected values. The
[authoring guide](../../guide/authoring.md#reuse-api-descriptions-in-bdd-reports)
is the canonical explanation of the sources, match limits, and evidence
boundary.

The sample has only synthetic public cases and no reviewer-only source. Its
local policy disables Hidden Tests and Mutation Testing so the demonstration
can produce a Verify report from the public sample alone. The report records
those safeguards as disabled. This sample policy does not change ToppleCat's
verification defaults or adoption guidance. No extra API reader dependency or
project setting is required.

## Run the example

Use JDK 25 from the repository root. The sample includes the ToppleCat
checkout as a Gradle composite build. Run Test, Review, Check, Seal, and Verify
in this order. Review, Check, Seal, and Verify use the same reviewer state
directory.

```bash
(
  set -eu
  reviewer_state="$(mktemp -d "${TMPDIR:-/tmp}/topplecat-api-descriptions.XXXXXX")"
  trap 'rm -rf "$reviewer_state"' EXIT
  ./gradlew -p docs/examples/api-descriptions test
  ./gradlew -p docs/examples/api-descriptions -Dtopplecat.stateRoot="$reviewer_state" toppleCatReview --language zh-TW
  ./gradlew -p docs/examples/api-descriptions -Dtopplecat.stateRoot="$reviewer_state" toppleCatCheck
  ./gradlew -p docs/examples/api-descriptions -Dtopplecat.stateRoot="$reviewer_state" toppleCatSeal
  ./gradlew -p docs/examples/api-descriptions -Dtopplecat.stateRoot="$reviewer_state" toppleCatVerify --language zh-TW
)
```

Review writes `build/topplecat/reports/review/index.html`. Verify writes
`build/topplecat/reports/verification/index.html` and current evidence to
`build/topplecat/evidence.json`, relative to the sample project. Review shows
declarations and expected values before execution. Verify adds GraphQL
descriptions only when the current full-contract integrity check passes, then
reports the project's recorded outcomes.

## Inspect a wrong role

This optional example changes only a disposable copy. Run it from the repository
root. The saved wrong-role report and evidence remain under
`build/topplecat/`; the trap removes only the copy and reviewer state.

```bash
(
  set -eu
  sample_copy=
  reviewer_state=
  trap 'if [ -n "$sample_copy" ]; then rm -rf "$sample_copy"; fi; if [ -n "$reviewer_state" ]; then rm -rf "$reviewer_state"; fi' EXIT
  reviewer_state="$(mktemp -d "${TMPDIR:-/tmp}/topplecat-api-descriptions-state.XXXXXX")"
  reviewer_state="$(cd "$reviewer_state" && pwd -P)"
  sample_copy="$(mktemp -d docs/examples/api-descriptions-copy.XXXXXX)"
  mkdir -p build/topplecat
  inspection_dir="$(mktemp -d build/topplecat/api-descriptions-wrong-role.XXXXXX)"
  cp -R docs/examples/api-descriptions/src "$sample_copy"/
  cp docs/examples/api-descriptions/build.gradle.kts docs/examples/api-descriptions/settings.gradle.kts "$sample_copy"/
  ./gradlew -p "$sample_copy" test
  ./gradlew -p "$sample_copy" -Dtopplecat.stateRoot="$reviewer_state" toppleCatReview --language zh-TW
  ./gradlew -p "$sample_copy" -Dtopplecat.stateRoot="$reviewer_state" toppleCatCheck
  ./gradlew -p "$sample_copy" -Dtopplecat.stateRoot="$reviewer_state" toppleCatSeal
  ./gradlew -p "$sample_copy" -Dtopplecat.stateRoot="$reviewer_state" toppleCatVerify --language zh-TW
  sed 's/new Workspace("w-2", name, "MANAGER")/new Workspace("w-2", name, "VIEWER")/' \
    docs/examples/api-descriptions/src/main/java/demo/WorkspaceController.java \
    > "$sample_copy/src/main/java/demo/WorkspaceController.java"
  if ./gradlew -p "$sample_copy" -Dtopplecat.stateRoot="$reviewer_state" toppleCatVerify --language zh-TW; then
    echo 'Expected the unique-name case to fail.' >&2
    exit 1
  fi
  cp -R "$sample_copy/build/topplecat/reports/verification" "$inspection_dir/verification"
  cp "$sample_copy/build/topplecat/evidence.json" "$inspection_dir/evidence.json"
  test -f "$inspection_dir/verification/assets/report.css"
  test -f "$inspection_dir/verification/assets/report.js"
  grep -q '"expected" : "MANAGER"' "$inspection_dir/verification/index.html"
  grep -q '"actual" : "VIEWER"' "$inspection_dir/verification/index.html"
  echo "Wrong-role report: $inspection_dir/verification/index.html"
  echo "Current-run evidence: $inspection_dir/evidence.json"
  cp docs/examples/api-descriptions/src/main/java/demo/WorkspaceController.java \
    "$sample_copy/src/main/java/demo/WorkspaceController.java"
  ./gradlew -p "$sample_copy" -Dtopplecat.stateRoot="$reviewer_state" toppleCatVerify --language zh-TW
)
```

The first Verify passes before you change the copied controller. The later
Verify fails after the copied response changes to `VIEWER`; the saved report
shows expected `MANAGER` and observed `VIEWER` for `unique-name`. The
`duplicate-name` case still expects `null` and `NAME_TAKEN`. The final Verify
passes after you restore the copied controller. None of these Verify runs
reseals. The `verification/index.html` page keeps its `assets/report.css` and
`assets/report.js` beside it, so you can open the exact path printed by the
recipe after the temporary copy and reviewer state have been removed.

## Optional generated-source variant

The original example has three ACs and five examples. The separate
`generated-types` project has two ACs and three examples. It reuses the same
Spring MVC and Spring GraphQL dependencies, the existing ToppleCat composite
build, and the public query documents. It adds no GraphQL client
dependency. Its frozen REST sources are the selected `WorkspaceApi`,
`NewWorkspace`, and `Workspace` outputs from OpenAPI Generator 7.28.0's Spring
generator validation output. The frozen DGS `Workspace` and its `Generated`
annotation are selected from DGS Codegen 8.9.0 output. The source excerpts
retain their generated package names and generator headers where present. The
handwritten controller implements the generated Spring interface. The adopting
team owns generator configuration and execution. ToppleCat does not run a
generator or add a code-generation plugin to the project.

To review the REST case before implementation, use a disposable copy of the
example. Set aside [GeneratedWorkspaceController.java](generated-types/src/main/java/demo/generated/GeneratedWorkspaceController.java)
outside `src` and run only `toppleCatReview`. Look for `WorkspaceApi#add` and
six descriptions covering the operation, `X-Locale`, request `name` and
response `role`, `id` and `name`. Restore the controller before running the
tests. The declaration notice disappears on the next Review. The case still
expects `MANAGER` and keeps the same comparisons.

The REST step sends `NewWorkspace`, deserializes the response into the
generated `Workspace`, and also reads `role` from the response JSON itself.
The GraphQL steps use `Current.graphql` and `Create.graphql`. `Current`
selects `name` and `role`. The `Create` selection aliases `id` to
`identifier` and requests `role`, not `name`. The cases check
`created.identifier`, the response's raw `role` key,
and the duplicate `NAME_TAKEN` result. This client exposes GraphQL data and
error codes but not HTTP status, so this variant makes no GraphQL HTTP status
assertion.

Run the variant from the repository root with JDK 25. Review, Seal, and Verify
share one state directory:

```bash
(
  set -eu
  reviewer_state="$(mktemp -d "${TMPDIR:-/tmp}/topplecat-api-generated.XXXXXX")"
  trap 'rm -rf "$reviewer_state"' EXIT
  ./gradlew -p docs/examples/api-descriptions/generated-types test
  ./gradlew -p docs/examples/api-descriptions/generated-types -Dtopplecat.stateRoot="$reviewer_state" toppleCatReview
  ./gradlew -p docs/examples/api-descriptions/generated-types -Dtopplecat.stateRoot="$reviewer_state" toppleCatSeal
  ./gradlew -p docs/examples/api-descriptions/generated-types -Dtopplecat.stateRoot="$reviewer_state" toppleCatVerify
)
```

The composite build uses this checkout's plugin and JUnit library. The response assertion reads the JSON key `role`
independently of the generated DTO getter. If the service renames that key,
the case fails even when the shared DTO still exposes `getRole()`.

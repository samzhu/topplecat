# Run the operation-check example

This synthetic sign-in example runs Bob and then Alice through the same complete
Given, When, Then sequence. The [Acceptance Method](src/test/java/example/oidc/IdentityAcceptanceTest.java)
declares six loopback HTTP requests and one independent account readback. It
observes selected response fields and compares the profile with the account
found by the case's known issuer and subject. The two typed rows are in
[`oidc.yml`](src/test/resources/topplecat/cases/oidc.yml).

The example uses the repository as a Gradle composite build. It exercises the
source checkout, not a published artifact. Its HTTP server and SQLite database
are synthetic and run locally. The sample has only synthetic public cases, so
it disables hidden retests and mutation testing.

From the repository root, create a fresh reviewer state directory outside the
project. Use it for Check, Review, Seal, and Verify:

```bash
(
  state="$(mktemp -d "${TMPDIR:-/tmp}/topplecat-state.XXXXXX")" &&
  trap 'rm -rf "$state"' EXIT &&
  ./gradlew -p docs/examples/operation-checks -Dtopplecat.stateRoot="${state:?}" toppleCatCheck &&
  ./gradlew -p docs/examples/operation-checks -Dtopplecat.stateRoot="${state:?}" toppleCatReview --language zh-TW &&
  ./gradlew -p docs/examples/operation-checks -Dtopplecat.stateRoot="${state:?}" toppleCatSeal &&
  ./gradlew -p docs/examples/operation-checks -Dtopplecat.stateRoot="${state:?}" toppleCatVerify
)
```

Open `docs/examples/operation-checks/build/topplecat/reports/review/index.html`
to read the Traditional Chinese Review. Verify writes its report to
`docs/examples/operation-checks/build/topplecat/reports/verification/index.html`
and evidence to `docs/examples/operation-checks/build/topplecat/evidence.json`.

To read the Review in English, rerun Review with `--language en`:

```bash
(
  state="$(mktemp -d "${TMPDIR:-/tmp}/topplecat-state.XXXXXX")" &&
  trap 'rm -rf "$state"' EXIT &&
  ./gradlew -p docs/examples/operation-checks -Dtopplecat.stateRoot="${state:?}" toppleCatReview --language en
)
```

This replaces the current Review page. Rerun Review with `--language zh-TW` to
restore the Traditional Chinese page.

To check a wrong account ID without changing this sample, copy only its two
Gradle files and source tree. Run these commands from the repository root:

```bash
(
  repo_root="$(pwd -P)" &&
  copy_root="$(mktemp -d "${TMPDIR:-/tmp}/topplecat-copy.XXXXXX")" &&
  copy="${copy_root:?}/operation-checks" &&
  mkdir -p "$copy" &&
  cp docs/examples/operation-checks/settings.gradle.kts "$copy/" &&
  cp docs/examples/operation-checks/build.gradle.kts "$copy/" &&
  cp -R docs/examples/operation-checks/src "$copy/src" &&
  sed "s|includeBuild(\"../../..\")|includeBuild(\"${repo_root:?}\")|g" \
    "$copy/settings.gradle.kts" > "$copy/settings.gradle.kts.new" &&
  mv "$copy/settings.gradle.kts.new" "$copy/settings.gradle.kts" &&
  printf 'Copied sample to %s\n' "$copy"
)
```

In the copied `src/main/java/example/oidc/SyntheticIdentityApplication.java`,
change this line:

```java
var userId = rows.getString("user_id");
```

to this line:

```java
var userId = "bob".equals(sessionSubject) ? "acct-other" : rows.getString("user_id");
```

The copy has no generated `build/` or `.gradle/` output. Both composite-build
entries point to the original repository. Only the copied response code changes.

In a new terminal block, replace the example path with the copy path printed
above. Check and Seal must pass before Verify runs:

```bash
(
  copy="/absolute/path/printed/above" &&
  state="$(mktemp -d "${TMPDIR:-/tmp}/topplecat-state.XXXXXX")" &&
  trap 'rm -rf "$state"' EXIT &&
  ./gradlew -p "${copy:?}" -Dtopplecat.stateRoot="${state:?}" toppleCatCheck &&
  ./gradlew -p "${copy:?}" -Dtopplecat.stateRoot="${state:?}" toppleCatSeal &&
  if ./gradlew -p "${copy:?}" -Dtopplecat.stateRoot="${state:?}" toppleCatVerify; then
    printf 'Verify passed unexpectedly.\n' >&2
    exit 1
  else
    verify_status=$?
    if [ "$verify_status" -ne 1 ]; then
      printf 'Verify exited with unexpected code %s.\n' "$verify_status" >&2
      exit "$verify_status"
    fi
    printf 'Verify exited with the expected code 1. Read its report to confirm the mismatch.\n'
  fi
)
```

Check and Seal pass. Verify exits with code 1 because Bob's final account ID
comparison fails. Alice still passes all five checks. The example's `build/`
directory contains generated reports, evidence, and temporary SQLite files.

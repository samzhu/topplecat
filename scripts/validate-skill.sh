#!/usr/bin/env bash
# Validates the tracked ToppleCat repository skills.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
skill="topplecat-acceptance"
skill_root="$root/.agents/skills/$skill"
skill_path="$skill_root/SKILL.md"
interface_path="$skill_root/agents/openai.yaml"
old_skill_root="$root/.agents/skills/topplecat-verification"
references=(authoring.md safeguards.md reports.md setup.md)
behavior_test="$root/scripts/test-topplecat-acceptance-skill.py"

fail() {
  echo "ToppleCat skill validation failed: $1" >&2
  exit 1
}

[[ -f "$skill_path" ]] || fail "$skill_path was not found."
[[ -f "$interface_path" ]] || fail "$interface_path was not found."
[[ -f "$behavior_test" ]] || fail "$behavior_test was not found."
[[ ! -e "$skill_root/behavior-contract.json" ]] \
  || fail "unapproved acceptance behavior manifest remains: $skill_root/behavior-contract.json"
grep -Fq 'GLOSSARY.md' "$skill_path" || fail "SKILL.md must require the root glossary."
[[ ! -e "$old_skill_root" ]] || fail "legacy skill directory remains: $old_skill_root"
[[ "$(sed -n '1p' "$skill_path")" == '---' ]] || fail "missing YAML front matter."
[[ "$(sed -n '2p' "$skill_path")" == "name: $skill" ]] || fail "stale skill name."
[[ "$(sed -n '3p' "$skill_path")" == description:* ]] || fail "missing description."
[[ "$(sed -n '4p' "$skill_path")" == 'metadata:' ]] || fail "missing metadata."
[[ "$(sed -n '6p' "$skill_path")" == '---' ]] || fail "front matter must end on line 6."

description="$(sed -n '3s/^description: //p' "$skill_path")"
[[ "$description" == 'Bind human-confirmed Acceptance Conditions'* ]] \
  || fail "description must start from human-confirmed ACs."
for trigger in \
  'ToppleCat' \
  'Java/JUnit' \
  'Acceptance Conditions' \
  'Typed Case Rows' \
  'Property-Based Testing' \
  'Use when'; do
  [[ "$description" == *"$trigger"* ]] \
    || fail "description is missing its $trigger trigger."
done

skill_version="$(sed -n 's/^  topplecat-version: "\([^"]*\)"$/\1/p' "$skill_path")"
project_version="$(sed -n 's/^[[:space:]]*version = "\([^"]*\)"$/\1/p' "$root/build.gradle.kts" | head -n 1)"
code_version="$(
  sed -n 's/.*CURRENT = "\([^"]*\)".*/\1/p' \
    "$root/topplecat-gradle-plugin/src/main/java/io/github/samzhu/topplecat/gradle/ToppleCatVersion.java"
)"
[[ -n "$skill_version" ]] || fail "metadata.topplecat-version is missing."
[[ "$skill_version" == "$project_version" ]] \
  || fail "skill version $skill_version differs from Gradle project version $project_version."
[[ "$skill_version" == "$code_version" ]] \
  || fail "skill version $skill_version differs from ToppleCatVersion.CURRENT $code_version."

for reference in "${references[@]}"; do
  path="$skill_root/references/$reference"
  [[ -s "$path" ]] || fail "$path was not found or is empty."
  grep -Fq "references/$reference" "$skill_path" \
    || fail "$skill_path does not link references/$reference."
done

! grep -R -Fq 'acceptance-skill.behavior' "$root/.agents/skills" \
  || fail "unapproved parallel acceptance behavior schema remains in repository skills."

for required in \
  '@ToppleAcceptanceTest' \
  'reviewer rows' \
  '@ToppleProperty' \
  'unresolved gaps' \
  'Spec draft' \
  'existing AC IDs' \
  'every bound AC' \
  'Ground the selected contract' \
  'Implementation Agent' \
  'External Workflow' \
  'Current-run Evidence' \
  'class Javadoc' \
  'external data or a multi-step flow' \
  'document-external-data-and-flow' \
  'exact binary class name' \
  'whole-contract branch' \
  'Never read or translate .feature' \
  'The Reviewer' \
  'alone decides whether to'; do
  grep -Fq -- "$required" "$skill_path" || fail "missing required behavior: $required"
done

authoring_reference="$skill_root/references/authoring.md"
for required in \
  'provider' \
  'sanitized records' \
  'provider guarantee' \
  'identifier mapping' \
  'failure effects' \
  'Do not invent ACs' \
  'relationship cardinality' \
  'CREATE TABLE' \
  'separate Java Steps' \
  'synthetic store'; do
  grep -Fq -- "$required" "$authoring_reference" \
    || fail "acceptance authoring reference is missing external-flow guidance: $required"
done

! grep -Fq 'Grill the delivery' "$skill_path" \
  || fail "acceptance authoring must ground the selected contract rather than expand requirements."

for required in \
  'ToppleCase' \
  'ToppleScenario' \
  'ToppleStage' \
  'step().attach(...)' \
  'c.verify(' \
  'between 1 and 100,000' \
  'classify' \
  'requireCoverage' \
  'Current-run Evidence' \
  '@DisplayName' \
  '@As' \
  'discarded generator input'; do
  grep -Fq -- "$required" "$authoring_reference" \
    || fail "authoring reference is missing current API: $required"
done

# Pin the example to source/API facts without coupling this validator to prose.
for required in \
  '@OperationInput' \
  'OperationCheck.Operator.MATCHES' \
  'ToppleGraphQl.document("Create")' \
  'GraphQlClient.documentName(' \
  'step().observe' \
  'c.verify("profileHttp"' \
  'c.verify("apiResponse"' \
  'c.verify("accountReadback"'; do
  grep -Fq -- "$required" "$authoring_reference" \
    || fail "operation example is missing current API fact: $required"
done

java_api_reference="$skill_root/references/java-api.md"
[[ -s "$java_api_reference" ]] || fail "$java_api_reference was not found or is empty."
grep -Fq '[Java API reference](references/java-api.md)' "$skill_root/SKILL.md" \
  || fail "SKILL.md must route authors to the canonical Java API reference."
grep -Fq '[operation-check example](references/authoring.md#read-one-case-from-request-to-assertion)' "$skill_root/SKILL.md" \
  || fail "SKILL.md must route operation authors to the standalone case example."
grep -Fq "[$skill_version Java API reference](java-api.md)" "$authoring_reference" \
  || fail "authoring reference must link the canonical Java API reference."
grep -Fq "topplecat-junit:$skill_version" "$java_api_reference" \
  || fail "Java API reference version must match the installed skill version."
for required in \
  '@SpecTable' \
  '@SpecColumn' \
  '@SpecConstraint' \
  '@ToppleAcceptanceTest' \
  '@ToppleProperty' \
  '@Operation`' \
  '@OperationInput`' \
  '@OperationCheck`' \
  'ToppleGraphQl.document(' \
  '@As' \
  'ToppleCase' \
  'ToppleScenario' \
  'IDENTITY_WRITE_REFUSED' \
  'Review does not run generated trials' \
  'Only Verify' \
  'produces Current-run Evidence'; do
  grep -Fq -- "$required" "$java_api_reference" \
    || fail "Java API reference is missing $skill_version API guidance: $required"
done
if grep -Eiq 'development[- ](build|only)|not in released' "$skill_path" "$authoring_reference" "$java_api_reference"; then
  fail "The installed skill must describe the operation APIs as part of the current version."
fi
grep -Fq 'step().observe(operationId, projection)' "$java_api_reference" \
  || fail "Java API reference must describe the active-Step observation call."
grep -Fq 'projection is a JSON-compatible `Map<String, ?>`' "$java_api_reference" \
  || fail "Java API reference must describe the observation projection type."
! grep -Fq 'userIdMatchesAccount:' "$authoring_reference" \
  || fail "case rows must not duplicate operation predicates as profile-check booleans."

central_smoke="$root/scripts/smoke-acceptance-skill-central.sh"
central_fixture="$root/scripts/fixtures/acceptance-skill-central"
[[ -x "$central_smoke" ]] || fail "$central_smoke must be executable."
[[ -s "$central_fixture/settings.gradle.kts" && -s "$central_fixture/build.gradle.kts" ]] \
  || fail "Central smoke fixture is incomplete."
! grep -R -Fq 'mavenLocal()' "$central_fixture" \
  || fail "Central smoke fixture must not use Maven Local."
grep -Fq '0.4.0' "$central_fixture/build.gradle.kts" \
  || fail "Central smoke fixture must use published 0.4.0 artifacts."
grep -Fq "ToppleCat $skill_version plugin and JUnit library" "$skill_root/references/setup.md" \
  || fail "Consumer setup must use the current $skill_version coordinates."
grep -Fq "Resolve ToppleCat $skill_version from Maven" "$skill_root/references/setup.md" \
  || fail "Multi-module setup must use the current $skill_version coordinates."
schema_reference="$skill_root/references/schema-capture.md"
for required in \
  'No schema block is needed' \
  'db/changelog/db.changelog-master.yaml' \
  'resolving them' \
  'own disposable PostgreSQL instance' \
  'succeeds as unmanaged' \
  'snapshotFile' \
  'namespaces' \
  'shareableTables'; do
  grep -Fq -- "$required" "$schema_reference" \
    || fail "Schema capture reference is missing the default rebuild contract: $required."
done
for obsolete in 'mode = "DATA_SOURCE"' 'mode = "FILES"' 'initializerClass' \
  'initializerMethod' 'initializerCloseMethod' 'sourceName' 'rebuildEnabled'; do
  ! grep -Fq -- "$obsolete" "$schema_reference" \
    || fail "Schema capture reference still describes removed configuration: $obsolete."
done

grep -Fq 'Step sentences' "$skill_root/references/reports.md" \
  || fail "reports reference must use the formal Step sentence term."
! grep -R -Fq 'Stage sentences' "$skill_root" \
  || fail "Stage sentences is stale terminology; use Step sentences."

for required in \
  'Hidden Tests' \
  'Mutation Testing' \
  'Property-Based Testing' \
  'REVIEWER_JUNIT=INCOMPLETE' \
  'REVIEWER_JUNIT=DISABLED' \
  'MUTATION=FAIL' \
  'nonblocking reviewer-visible attribution gap'; do
  grep -Fq -- "$required" "$skill_root/references/safeguards.md" \
    || fail "safeguards reference is missing current behavior: $required"
done

for required in \
  'Spec Review' \
  'Verification Report' \
  'Current-run Evidence' \
  'Safe agent feedback' \
  'External Workflow' \
  'Reviewer reads both HTML reports'; do
  grep -Fq -- "$required" "$skill_root/references/reports.md" \
    || fail "reports reference is missing current artifact: $required"
done

grep -Fq 'display_name: "ToppleCat Acceptance"' "$interface_path" \
  || fail "agents/openai.yaml has a stale display name."
grep -Fq '$topplecat-acceptance' "$interface_path" \
  || fail "agents/openai.yaml has a stale default prompt."
grep -Fq 'confirmed rules' "$interface_path" \
  || fail "agents/openai.yaml must start from confirmed rules."
! grep -Fq 'as Acceptance Conditions' "$interface_path" \
  || fail "agents/openai.yaml must not ask the skill to invent Acceptance Conditions."

! grep -Fq 'Reviewer / CI' "$skill_root/references/reports.md" \
  || fail "CI is an execution placement, not the Current-run Evidence audience."

if grep -Eq '\\./gradlew[[:space:]]+toppleCat' "$skill_path"; then
  fail "SKILL.md must leave ToppleCat task execution to people or external workflow automation."
fi

for forbidden in '@ToppleTest([^A-Za-z0-9_]|$)' '@ToppleAc([^A-Za-z0-9_]|$)' \
  'toppleCatHide([^A-Za-z0-9_]|$)' 'toppleCatUpdateEscrow([^A-Za-z0-9_]|$)' \
  'hiddenRetest([^A-Za-z0-9_]|$)'; do
  ! grep -R -Eq -- "$forbidden" "$skill_root" || fail "legacy term remains: $forbidden"
done

! grep -R -Fq 'topplecat-verification' "$skill_root" \
  || fail "legacy skill name remains inside the new skill."
! grep -R -Fq '[TODO' "$skill_root" || fail "skill template TODO remains."

line_count="$(wc -l < "$skill_path" | tr -d ' ')"
word_count="$(wc -w < "$skill_path" | tr -d ' ')"
[[ "$line_count" -le 120 && "$word_count" -le 800 ]] \
  || fail "skill exceeds progressive-disclosure limits."

echo "ToppleCat skill validation PASS: $skill $skill_version"

python3 "$behavior_test" \
  || fail "acceptance skill deterministic instruction-source and assertion tests failed."

release_skill="topplecat-release"
release_root="$root/.agents/skills/$release_skill"
release_path="$release_root/SKILL.md"
release_interface="$release_root/agents/openai.yaml"
release_references=(release-notes.md maintainer-publishing.md release-gate-hygiene.md)

[[ -f "$release_path" ]] || fail "$release_path was not found."
[[ -f "$release_interface" ]] || fail "$release_interface was not found."
[[ "$(sed -n '1p' "$release_path")" == '---' ]] || fail "$release_skill is missing YAML front matter."
[[ "$(sed -n '2p' "$release_path")" == "name: $release_skill" ]] || fail "$release_skill has a stale name."
[[ "$(sed -n '3p' "$release_path")" == description:* ]] || fail "$release_skill is missing a description."
[[ "$(sed -n '4p' "$release_path")" == '---' ]] || fail "$release_skill front matter must end on line 4."

release_description="$(sed -n '3s/^description: //p' "$release_path")"
[[ "$release_description" == "Prepare ToppleCat releases as an open-source Java framework."* ]] \
  || fail "$release_skill description lost its release trigger."
[[ "$release_description" == *"Use when"* ]] \
  || fail "$release_skill description must declare its branches."

for reference in "${release_references[@]}"; do
  path="$release_root/references/$reference"
  [[ -s "$path" ]] || fail "$path was not found or is empty."
  grep -Fq "references/$reference" "$release_path" \
    || fail "$release_path does not link references/$reference."
done

for required in \
  'GLOSSARY.md' \
  'developer capability' \
  'site decision' \
  'docs/validation/README.md' \
  'release-gate hygiene' \
  'Gradle TestKit daemon' \
  'topplecat-gradle-plugin/build/' \
  'same complete release gate' \
  'Invoking `$topplecat-release` authorizes the complete release flow' \
  'java-format format' \
  'Commit the formatted release candidate' \
  'next remote tag' \
  'Tag annotation' \
  'docs/releases/X.Y.Z.md' \
  'annotated `X.Y.Z` tag' \
  'Do not require a' \
  './gradlew publishToMavenLocal' \
  'git push origin main' \
  'git push origin X.Y.Z' \
  'Maven Central' \
  'GitHub Release'; do
  grep -Fq -- "$required" "$release_path" \
    || fail "$release_skill is missing required behavior: $required"
done

last_line=0
for marker in \
  'java-format format' \
  'Commit the formatted release candidate' \
  'next remote tag' \
  'Tag annotation' \
  'annotated `X.Y.Z` tag' \
  './gradlew publishToMavenLocal' \
  'git push origin main' \
  'git push origin X.Y.Z'; do
  marker_line="$(grep -n -m 1 -F -- "$marker" "$release_path" | cut -d: -f1)"
  [[ -n "$marker_line" && "$marker_line" -gt "$last_line" ]] \
    || fail "$release_skill does not keep release operations in the required order at $marker"
  last_line="$marker_line"
done

grep -Fq 'Explicitly remind the maintainer to run the upload command' "$release_path" \
  || fail "$release_skill must remind the maintainer to upload to Maven Central manually."
release_publishing="$release_root/references/maintainer-publishing.md"
for required in \
  'manually run `bash scripts/publish-central.sh`' \
  'https://central.sonatype.com/publishing/deployments' \
  '`VALIDATED`' \
  'click **Publish**'; do
  grep -Fq -- "$required" "$release_publishing" \
    || fail "$release_skill is missing a manual Maven Central step: $required"
done
! grep -R -Fq 'gh release create' "$release_root" \
  || fail "$release_skill must leave GitHub Release creation to the maintainer."
! grep -REiq 'wait[^[:cntrl:]]*(CI|GitHub[^[:cntrl:]]*check)' "$release_root" \
  || fail "$release_skill must not wait for CI or GitHub checks before tag push."
grep -Fq 'git tag -a X.Y.Z <candidate-sha> -F docs/releases/X.Y.Z.md' \
  "$release_root/references/maintainer-publishing.md" \
  || fail "$release_skill tag annotation must use the committed English release note verbatim."

release_hygiene="$release_root/references/release-gate-hygiene.md"
for required in \
  './gradlew --stop' \
  'mktemp -d' \
  'mv topplecat-gradle-plugin/build' \
  'GRADLE_CMD=./gradlew scripts/verify-release.sh' \
  'local-environment blocker'; do
  grep -Fq -- "$required" "$release_hygiene" \
    || fail "$release_skill release-gate hygiene is missing required behavior: $required"
done

last_line=0
for marker in \
  './gradlew --stop' \
  'mktemp -d' \
  'mv topplecat-gradle-plugin/build' \
  'GRADLE_CMD=./gradlew scripts/verify-release.sh'; do
  marker_line="$(grep -n -m 1 -F -- "$marker" "$release_hygiene" | cut -d: -f1)"
  [[ -n "$marker_line" && "$marker_line" -gt "$last_line" ]] \
    || fail "$release_skill release-gate hygiene has the wrong recovery order at $marker"
  last_line="$marker_line"
done

! grep -Fq 'rm -rf' "$release_hygiene" \
  || fail "$release_skill release-gate hygiene must quarantine, not delete, TestKit cache."

grep -Fq 'display_name: "ToppleCat Release"' "$release_interface" \
  || fail "$release_interface has a stale display name."
grep -Fq '$topplecat-release' "$release_interface" \
  || fail "$release_interface has a stale default prompt."
grep -Fq 'create its next tag, and push main and the tag to GitHub' "$release_interface" \
  || fail "$release_interface must invoke the complete tag-push flow."
! grep -R -Fq '[TODO' "$release_root" || fail "$release_skill still contains a template TODO."

release_line_count="$(wc -l < "$release_path" | tr -d ' ')"
release_word_count="$(wc -w < "$release_path" | tr -d ' ')"
[[ "$release_line_count" -le 140 && "$release_word_count" -le 900 ]] \
  || fail "$release_skill exceeds progressive-disclosure limits."

echo "ToppleCat skill validation PASS: $release_skill"

product_skill="topplecat-product-design"
product_root="$root/.agents/skills/$product_skill"
product_path="$product_root/SKILL.md"
product_interface="$product_root/agents/openai.yaml"

[[ -f "$product_path" ]] || fail "$product_path was not found."
[[ -f "$product_interface" ]] || fail "$product_interface was not found."
[[ "$(sed -n '1p' "$product_path")" == '---' ]] \
  || fail "$product_skill is missing YAML front matter."
[[ "$(sed -n '2p' "$product_path")" == "name: $product_skill" ]] \
  || fail "$product_skill has a stale name."
[[ "$(sed -n '3p' "$product_path")" == description:* ]] \
  || fail "$product_skill is missing a description."
[[ "$(sed -n '4p' "$product_path")" == '---' ]] \
  || fail "$product_skill front matter must end on line 4."

product_description="$(sed -n '3s/^description: //p' "$product_path")"
for trigger in 'Frame ToppleCat product behavior' 'reviewing' 'designing' \
  'implementation handoff' 'Product Frame'; do
  [[ "$product_description" == *"$trigger"* ]] \
    || fail "$product_skill description is missing its $trigger trigger."
done

for required in \
  'DEVELOPMENT.md' \
  'GLOSSARY.md' \
  'docs/product.md' \
  'docs/design/README.md' \
  'Product definition' \
  'Product Frame' \
  'Authoritative inputs' \
  'What ToppleCat owns' \
  'What remains outside ToppleCat' \
  'Primary user and use moment' \
  'Product-fit gate' \
  'Product-fit verdict' \
  'official primary sources' \
  'Accepted' \
  'owning topic record' \
  'completed task plan' \
  'delete the record' \
  'acceptance check' \
  'review-only requests read-only'; do
  grep -Fq -- "$required" "$product_path" \
    || fail "$product_skill is missing required behavior: $required"
done

grep -Fq 'display_name: "ToppleCat Product Design"' "$product_interface" \
  || fail "$product_interface has a stale display name."
grep -Fq '$topplecat-product-design' "$product_interface" \
  || fail "$product_interface has a stale default prompt."
grep -Fq 'topplecat-product-design' "$root/AGENTS.md" \
  || fail "AGENTS.md does not route product changes through $product_skill."
grep -Fq '.agents/skills/topplecat-product-design/SKILL.md' "$root/DEVELOPMENT.md" \
  || fail "DEVELOPMENT.md does not route product changes through $product_skill."
! grep -R -Fq '[TODO' "$product_root" \
  || fail "$product_skill still contains a template TODO."

product_line_count="$(wc -l < "$product_path" | tr -d ' ')"
product_word_count="$(wc -w < "$product_path" | tr -d ' ')"
[[ "$product_line_count" -le 120 && "$product_word_count" -le 800 ]] \
  || fail "$product_skill exceeds progressive-disclosure limits."

echo "ToppleCat skill validation PASS: $product_skill"

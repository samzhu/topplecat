#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
fixtures="$root/scripts/fixtures/acceptance-skill-central"
evidence="${1:-}"
if [[ -z "$evidence" ]]; then
	evidence="$(mktemp -d "${TMPDIR:-/tmp}/topplecat-skill-central.XXXXXX")"
else
	mkdir -p "$evidence"
fi
evidence="$(cd "$evidence" && pwd)"
work="$(mktemp -d "${TMPDIR:-/tmp}/topplecat-skill-smoke.XXXXXX")"
trap 'rm -rf "$work"' EXIT

consumer="$work/consumer"
installed_skill="$work/installed/.agents/skills/topplecat-acceptance"
mkdir -p "$consumer" "$(dirname "$installed_skill")"
cp -R "$fixtures/." "$consumer/"
cp -R "$root/.agents/skills/topplecat-acceptance/." "$installed_skill/"
cp "$root/gradlew" "$consumer/gradlew"
cp -R "$root/gradle" "$consumer/gradle"
chmod +x "$consumer/gradlew"

[[ -s "$installed_skill/SKILL.md" && -s "$installed_skill/references/java-api.md" ]] \
	|| { echo "Installed skill package is missing its Java API reference." >&2; exit 1; }
grep -Fq 'java-api.md' "$installed_skill/references/authoring.md" \
	|| { echo "Installed authoring reference does not link the Java API reference." >&2; exit 1; }

export GRADLE_USER_HOME="$work/gradle-home"
printf 'JDK: ' > "$evidence/environment.txt"
java -version 2>> "$evidence/environment.txt"
printf '\nGradle: ' >> "$evidence/environment.txt"
"$consumer/gradlew" --version >> "$evidence/environment.txt"

bad_java="$consumer/src/test/java/example/IdentityAcceptanceTest.java"
# Change only the local key. Formatting may wrap the remaining attributes.
python3 - "$bad_java" <<'PY'
from pathlib import Path
import sys

source = Path(sys.argv[1])
original = source.read_text()
local_key = 'columns = {"tenant_id", "account_id"}'
if original.count(local_key) != 1:
    raise SystemExit("Expected exactly one composite identity foreign key")
source.write_text(original.replace(local_key, 'columns = {"account_id"}'))
PY
set +e
	"$consumer/gradlew" -p "$consumer" toppleCatCheck --no-daemon --console=plain \
	> "$evidence/invalid-compile.log" 2>&1
invalid_status=$?
set -e
if [[ "$invalid_status" -eq 0 ]]; then
	echo "Invalid foreign-key declaration unexpectedly compiled." >&2
	exit 1
fi
diagnostic="ToppleCat @SpecTable: foreign key 'fk_identity_account' must pair each local column with one referenced column"
grep -Fq "$diagnostic" "$evidence/invalid-compile.log" \
	|| { echo "Released compiler diagnostic was not found in invalid-compile.log." >&2; exit 1; }
cp "$fixtures/src/test/java/example/IdentityAcceptanceTest.java" "$bad_java"

"$consumer/gradlew" -p "$consumer" dependencies --configuration testRuntimeClasspath \
	--no-daemon --console=plain > "$evidence/dependencies.log" 2>&1
"$consumer/gradlew" -p "$consumer" compileTestJava --no-daemon --console=plain \
	> "$evidence/compile.log" 2>&1
"$consumer/gradlew" -p "$consumer" toppleCatCheck --no-daemon --console=plain \
	> "$evidence/check.log" 2>&1
"$consumer/gradlew" -p "$consumer" toppleCatReview --no-daemon --console=plain \
	> "$evidence/review.log" 2>&1

review="$consumer/build/topplecat/reports/review/index.html"
[[ -s "$review" ]] || { echo "Spec Review HTML was not generated." >&2; exit 1; }
review_bundle="$evidence/review-bundle"
mkdir -p "$review_bundle" "$evidence/source" "$evidence/installed-skill"
cp -R "$(dirname "$review")/." "$review_bundle/"
cp -R "$fixtures/src/." "$evidence/source/"
cp -R "$installed_skill/." "$evidence/installed-skill/"
python3 - "$review_bundle" <<'PY'
import json
from pathlib import Path
import sys

bundle = Path(sys.argv[1])
models = sorted(bundle.glob("classes/*/data.json"))
if len(models) != 1:
    raise SystemExit(f"Expected one class model, found {len(models)}")
model = json.loads(models[0].read_text())
tables = model["document"]["tables"]
constraints = {constraint["name"] for table in tables for constraint in table["constraints"]}
ac = model["view"]["acceptanceConditions"][0]
case = ac["cases"][0]
sentences = [step["sentence"] for step in case["scenario"]]
required_constraints = {"fk_identity_account", "uk_identity_subject"}
if not required_constraints.issubset(constraints):
    raise SystemExit("Spec Review model is missing named constraints")
if sentences != [
    "Receive the provider profile for provider@example.invalid",
    "Refuse the synthetic identity write",
    "Compare the response with the expected refusal",
]:
    raise SystemExit("Spec Review model does not preserve the Step labels")
if case["caseId"] != "identity-write-refused":
    raise SystemExit("Spec Review model is missing the YAML case ID")
if case["inputs"]["profile"]["email"] != "provider@example.invalid":
    raise SystemExit("Spec Review model is missing the YAML input")
if case["expected"]["response"] != {"status": 409, "code": "IDENTITY_WRITE_REFUSED"}:
    raise SystemExit("Spec Review model is missing the YAML expected response")
for asset in ("assets/report.css", "assets/report.js"):
    if not (bundle / asset).is_file():
        raise SystemExit(f"Spec Review bundle is missing {asset}")
PY

echo "Central consumer smoke PASS. Evidence: $evidence"

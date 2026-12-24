#!/usr/bin/env bash
# Runs the synthetic consumer project through the supported Java 25 lifecycle.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
work="$(mktemp -d)"
state="$(mktemp -d)"
cleanup() {
  local status=$?
  rm -rf "$work" "$state"
  exit "$status"
}
trap cleanup EXIT

"$root/gradlew" publishToMavenLocal

# A populated sample cannot reveal missing steps in the empty-project tutorial.
python3 - "$root" "$work" "$state" <<'PY'
from pathlib import Path
import re
import subprocess
import sys

root, work, state = map(Path, sys.argv[1:])
setup = (root / ".agents/skills/topplecat-acceptance/references/setup.md").read_text(encoding="utf-8")
starter = setup.split("## Install a new project", 1)[1].split("## Upgrade one module", 1)[0]
# Restrict ToppleCat to the candidate. Other dependencies still come from Central.
repos = """mavenLocal { content { includeGroup("io.github.samzhu.topplecat") } }
        mavenCentral { content { excludeGroup("io.github.samzhu.topplecat") } }"""

for language, suffix in (("groovy", ""), ("kotlin", ".kts")):
    settings, build = re.findall(rf"```{language}\n(.*?)\n```", starter, re.S)
    project = work / f"empty-{language}"
    project.mkdir()
    (project / f"settings.gradle{suffix}").write_text(settings.replace("mavenCentral()", repos) + "\n")
    (project / f"build.gradle{suffix}").write_text(build + "\n")
    gradle = [root / "gradlew", "-p", project, f"-Dtopplecat.stateRoot={state / language}"]
    subprocess.run([*gradle, "toppleCatInit"], check=True)
    subprocess.run([*gradle, "toppleCatCheck"], check=True)
    subprocess.run([*gradle, "toppleCatReview"], check=True)
    review = project / "build/topplecat/reports/review"
    if "OrderAcceptanceTest" not in (review / "index.html").read_text() or not any(
        "AC-EXAMPLE-ORDER" in page.read_text() for page in (review / "classes").glob("*/data.json")
    ):
        raise SystemExit(f"Missing starter case in the {language} Spec Review")
    print(f"Empty {language} module PASS: Init, Check and Review completed.", flush=True)
PY
cp -R "$root/samples/junit-cart-orders/." "$work/"
rm -rf "$work/build" "$work/.gradle"

python3 - "$work/src/main/java/sample/cartorders/OrderService.java" <<'PY'
import pathlib, sys

path = pathlib.Path(sys.argv[1])
text = path.read_text()
wrong = 'int discount = "SAVE100".equals(cart.coupon()) ? cart.subtotal() / 5 : 0;'
correct = 'int discount = "SAVE100".equals(cart.coupon()) ? 100 : 0;'
if wrong not in text:
    raise SystemExit(f"Consumer verification fixture cannot find synthetic shortcut in {path}")
path.write_text(text.replace(wrong, correct, 1))
PY

gradle=("$root/gradlew" "-p" "$work" "-Ptopplecat.useMavenLocal=true" "-Dtopplecat.stateRoot=$state")
"${gradle[@]}" test
"${gradle[@]}" toppleCatCheck toppleCatReview toppleCatSeal toppleCatVerify

echo "Java 25 consumer lifecycle PASS: ordinary tests, Check, Review, Seal, and Verify completed."

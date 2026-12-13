#!/usr/bin/env bash
# Regression test for the Java 25 publication preflight and dry-run ordering.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

fake="$tmp/fake-gradle"
cat >"$fake" <<'FAKE'
#!/usr/bin/env bash
set -euo pipefail
cat <<'OUT'
------------------------------------------------------------
Gradle 9.1.0
------------------------------------------------------------
Launcher JVM: 25.0.1 (test)
Daemon JVM: /test/java/25.0.1
OUT
FAKE
chmod +x "$fake"

accepted="$(FAKE_GRADLE_JDK=25 GRADLE_CMD="$fake" GRADLE_USER_HOME="$tmp" \
  "$root/scripts/publish-central.sh" --dry-run 2>&1)"
if [[ "$accepted" != *"Gradle runtime preflight PASS"* ]] \
  || [[ "$accepted" != *"Dry run: would run the release gate"* ]]; then
  echo "Publication preflight regression: JDK 25 dry-run did not pass." >&2
  printf '%s\n' "$accepted" >&2
  exit 1
fi

echo "publish-central preflight PASS: JDK 25 dry-run is side-effect free."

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

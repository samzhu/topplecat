# Release validation

This maintainer document lists the current public release checks. It does not
store generated validation output or historical run logs. Run these commands
from a clean checkout with JDK 25 selected for Gradle:

```bash
./gradlew check
GRADLE_CMD=./gradlew scripts/verify-release.sh
scripts/verify-consumer-compatibility.sh
bash scripts/verify-release-cleanup-test.sh
bash scripts/validate-skill.sh
python3 scripts/verify-docs.py
git diff --check
```

`bash scripts/validate-skill.sh` is the deterministic release gate for the
repository-owned skill. It reads the `SKILL.md`, interface, reference
files, and synthetic Spec draft and Java fixtures. The assertions check
class-scoped and whole-contract commands, direct AC selection, and separate
public and reviewer handoffs. This script validates the authored fixtures.
It does not access Maven repositories. See the Gradle TestKit suite for
execution behavior.

To check the acceptance skill against a published artifact, run
`scripts/smoke-acceptance-skill-central.sh /path/to/evidence`. This separate,
network-dependent historical smoke creates a temporary consumer with an
isolated Gradle cache, resolves the previously published `0.4.0` without
`mavenLocal()`, captures the foreign key diagnostic, compiles the corrected
Java and YAML example, and generates Spec Review. It does not run as part of
`validate-skill.sh`; current `0.5.0` coordinates are checked without requiring
that version to exist on Maven Central.

The consumer compatibility script runs the supported Java 25 source target
on JDK 25 and completes ordinary acceptance and formal verification.

Keep these records limited to public commands, aggregate gate outcomes, and
safe diagnostics. Do not include reviewer source, custody paths, hidden values,
or raw failures.

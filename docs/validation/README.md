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

`python3 scripts/verify-docs.py` compares the English and Traditional Chinese
release notes with their site copies, checks the four example builds against
the release version and checks the linked operation snippets against Java.

To check the acceptance skill against a published artifact, run
`scripts/smoke-acceptance-skill-central.sh /path/to/evidence`. This separate,
network-dependent historical smoke creates a temporary consumer with an
isolated Gradle cache, resolves the previously published `0.4.0` without
`mavenLocal()`, captures the foreign key diagnostic, compiles the corrected
Java and YAML example, and generates Spec Review. It does not run as part of
`validate-skill.sh`; current `0.6.0` coordinates are checked without requiring
that version to exist on Maven Central.

After the current version reaches Maven Central, `scripts/verify-central-consumer.sh`
can verify the project skill's Groovy and Kotlin instructions against the
published coordinates. It covers a new build and an existing module for each
DSL. It expects the exact skill version, uses fresh Gradle caches and rejects
Maven Local and composite builds. A local candidate cannot prove publication.

The consumer compatibility script uses the skill's Groovy and Kotlin setup
in two empty modules. It resolves ToppleCat only from the local candidate,
runs Init, Check and Review, and checks for the starter case in the report.
It separately exercises ordinary tests and formal verification on JDK 25
with the populated cart sample.

Keep these records limited to public commands, aggregate gate outcomes, and
safe diagnostics. Do not include reviewer source, custody paths, hidden values,
or raw failures.

# Review and report design

## Project setup

Check `./gradlew --version` and inspect the consuming module before suggesting
edits. Use JDK 25 for the Gradle daemon and Java 25 for compilation. The
contract compiler uses the daemon's system compiler. Keep plugin and library
versions aligned. This skill targets the 0.4.0 checkout.

For that checkout, prepare `./gradlew publishToMavenLocal` in the framework
root. In the consumer's `settings.gradle.kts`, add `mavenLocal()` to both
`pluginManagement.repositories` and `dependencyResolutionManagement.repositories`.
Keep the existing plugin portal and Maven Central repositories. Merge these
settings into the consuming module's `build.gradle.kts` as needed. Preserve
its existing tests, source sets and project-specific dependency management.

```kotlin
plugins {
    java
    id("io.github.samzhu.topplecat") version "0.4.0"
}

java { toolchain { languageVersion.set(JavaLanguageVersion.of(25)) } }
tasks.withType<JavaCompile>().configureEach { options.release.set(25) }

dependencies {
    testImplementation("io.github.samzhu.topplecat:topplecat-junit:0.4.0")
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.1")
}

tasks.test { useJUnitPlatform() }
```

In a configured project, reuse its setup. In a multi-project build, qualify
tasks with the module path and look for reports under that module's build
directory. For a fresh module, `toppleCatInit` can supply a starter.

## Prepare commands

The `commands` field lists user-facing Gradle commands. The human or External
Workflow runs them. The skill hands off the Java contract, so leave the draft
path and any authoring logs out of this field.

For an explicitly selected class, carry its exact compiler binary name to
Review and Verify. A nested class uses a dollar sign in its binary name.
Single-quote the name in the shell so the dollar sign stays literal.

```bash
./gradlew toppleCatCheck
./gradlew toppleCatReview --test-class example.CheckoutAcceptanceTest
./gradlew toppleCatSeal
./gradlew toppleCatVerify --test-class example.CheckoutAcceptanceTest
```

For a deliberate whole-contract handoff, use the same commands without class
options. The index at `build/topplecat/reports/review/index.html` lists one page
per ToppleCat acceptance class. Review prepares the page before implementation.
Verify produces the results after implementation.

If the human supplies explicit AC IDs instead, use plain Review and repeat
`--ac` on Verify. Verify accepts either an exact class or explicit AC IDs in
one invocation.

```bash
./gradlew toppleCatVerify --ac AC-CHECKOUT-001 --ac AC-CHECKOUT-002
```

When a supplied draft is unavailable, the rules need confirmation, or an
explicit selection is invalid, stop the handoff. Leave commands, scope,
narratives, and both handoffs empty. Give the responsible human or workflow
owner the smallest repair without exposing private paths. Successful handoffs
leave failure routing empty. A prepared command list reports what to run.

## Inspect the offline Spec Review

For a preview, stop after Check and Review. For example, in the framework
checkout this synthetic demo uses an included build without a local install:

```bash
./gradlew -p docs/examples/spec-review-reading toppleCatReview --language zh-TW
```

In an adopting project, use its wrapper and prepare the following for an
explicit whole-contract preview in Traditional Chinese:

```bash
./gradlew toppleCatCheck
./gradlew toppleCatReview --language zh-TW
```

Open `build/topplecat/reports/review/index.html` relative to the selected
project and choose the class. Keep the entire folder together, including
`assets/` and `classes/`. Give the Reviewer the local index path or a ZIP of
the whole folder. A detached index can open blank.

- Compare headings, method links, table order, nullable flags and constraints
  against Java. Follow an Examples row to its Steps and Java assertions.
- Compare every case ID, visibility, input and expected value against the
  typed rows. Distinguish missing fields, null and empty strings. Check that
  an illustrative amount in Javadoc did not become an executable example.
- At narrow widths, check keyboard access and horizontal scrolling within
  wide tables. Do not treat a rendered page as an executed test.
- If Check or Review failed, report the source diagnostic to the Reviewer.
  Do not hand off an earlier page as a fresh result.

## Read the current verdict

Check and Seal cover the complete contract. Review before the first Seal.
Seal protects the contract and reviewer material. It grants no organizational
approval. For deliberate changes to a sealed contract, the Reviewer uses
`toppleCatRestore`, edits the sources, repeats Check and Review and uses
`toppleCatReseal`. Never reseal just to clear a verification failure.

After implementation, prepare `./gradlew toppleCatVerify` for the whole
contract or the confirmed selector above. Ordinary `test` is development
feedback. Inspect the current invocation's `build/topplecat/evidence.json`
and `build/topplecat/reports/verification/index.html` in the reviewer
workspace. Match the run and selected ACs before quoting a verdict.

State which cases ran, what the producer observed, how ToppleCat attributed
the observation to the selected ACs and which Gate determined the result.
A scoped pass covers only its selection. A disabled safeguard supplies no
evidence. If current evidence is missing or incomplete, identify the missing
check instead of inferring success. For the Implementation Agent, use only
`build/topplecat/agent-feedback.json` for verification feedback. Never paste
raw failures, reviewer paths or private examples into the public handoff.

## Know the audiences

| Artifact | Audience | Content |
| --- | --- | --- |
| Spec Review | Reviewer | Class and method Javadoc, public and reviewer rows, Step sentences, Properties, acceptance source, and quality advisories. |
| Verification Report | Reviewer | Current execution, private failures, Property classifications, counterexamples, and mutation diagnostics. |
| Current-run Evidence | Reviewer / External Workflow | Machine aggregate verdict and independent Gate results. |
| Safe agent feedback | Implementation Agent | Gate-level remediation without private answers. |

Export only public Java source, public rows, and public Property declarations
to the Implementation Agent. Keep reviewer source, build output, local custody,
and Git history containing reviewer material inside the reviewer boundary.

Quality advisories are reviewer prompts. Keep their rule codes, affected ACs,
expected paths, and case counts in reviewer Check output and Spec Review.

The Reviewer reads both HTML reports and decides whether to accept delivery.
Report text preserves authored examples, Step sentences, and expected values.
Javadoc provides context. Java and Typed Case Rows provide runnable checks.

Reviewer HTML uses English by default. Review and Verify accept
`--language en` or `--language zh-TW` for ToppleCat-owned presentation. Authored
content, producer outcomes, evidence, and the review audience keep their
established meaning.

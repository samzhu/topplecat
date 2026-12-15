# Getting started

ToppleCat helps a team prepare Java/JUnit acceptance checks before an
implementation handoff, then verifies a delivery after the implementation agent
says it is done. During development, continue to use ordinary `./gradlew test`.

This guide is also available as the [official English technical documentation](https://topplecat.samzhu.dev/docs/getting-started/)
and [Traditional Chinese documentation](https://topplecat.samzhu.dev/docs/zh-TW/getting-started/).

## Install ToppleCat

Run the Gradle daemon on JDK 25 and target Java 25 in the adopting project.
ToppleCat 0.5.0 uses JDK 25 for Gradle and Java 25 for consumer acceptance
source. Add Maven Central to both repositories in `settings.gradle.kts`. See
the [0.5.0 release notes](../releases/0.5.0.md).
For runnable Groovy and Kotlin setup files, multi-module Spring Boot upgrades,
and separate contributor instructions, use the [consumer setup reference](../../.agents/skills/topplecat-acceptance/references/setup.md).

```kotlin
pluginManagement {
    repositories {
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}
```

For a pre-publication preview before `0.5.0` is available from Maven Central,
run `./gradlew publishToMavenLocal` in the ToppleCat checkout and put
`mavenLocal()` before `mavenCentral()` in both repository lists. Remove the
local repository entry when you use the published artifact.

Then configure `build.gradle.kts`:

```kotlin
plugins {
    java
    id("io.github.samzhu.topplecat") version "0.5.0"
}

dependencies {
    testImplementation("io.github.samzhu.topplecat:topplecat-junit:0.5.0")
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.1")
}

tasks.test { useJUnitPlatform() }
```

ToppleCat 0.5.0 runs on JDK 25 and uses Java 25 bytecode.
Consumer acceptance source also targets Java 25. `toppleCatInit` can add a
non-destructive starter to an empty consumer project.

| Concern | Supported policy |
| --- | --- |
| ToppleCat runtime and build | JDK 25; Java 25 bytecode |
| Consumer project source target | Java 25 under JDK 25 |

The custom contract compiler uses the Gradle daemon's system compiler. Run
that daemon on JDK 25.

## Prepare acceptance work with an AI

ToppleCat works with any SDD workflow. That workflow continues to own the Spec,
work planning, and delivery decision. ToppleCat turns the human-selected
Acceptance Conditions into Java/JUnit checks, then independently verifies the
implementation agent's done claim.

From the root of the project you are testing, review the [skill source](https://github.com/samzhu/topplecat/tree/main/.agents/skills/topplecat-acceptance).
Save any local customizations before installing or updating. For Codex with Node.js and npx, run:

```bash
npx --yes skills@latest add samzhu/topplecat --skill topplecat-acceptance --agent codex -y
```

Review and commit `.agents/skills/topplecat-acceptance/` and `skills-lock.json`
together. Check that the skill targets ToppleCat 0.5.0. If needed, open a new
Codex session in this project. Try this before asking for code:

```text
$topplecat-acceptance
Review the repeat sign-in flow. Can the provider overwrite an email the user edited?
Separate provider guarantees from observed data. List open questions and wait for
my confirmation before writing Java tests or changing the implementation.
```

### Optional external workflow

If you also use [Matt Pocock’s skills](https://github.com/mattpocock/skills/tree/main/skills),
install them separately. ToppleCat does not require them.

In one Codex conversation, use `$to-spec + $topplecat-acceptance` after the
rules have been discussed. `$to-spec` records the agreed rules in a Spec;
`$topplecat-acceptance` binds each selected AC to Java/JUnit acceptance work.
If a rule is ambiguous, return it to the human or the Spec owner before
creating the acceptance binding.

## Create the public acceptance contract

Put public Java acceptance methods under `src/test/java` and typed JSON/YAML
rows under `src/test/resources/topplecat/cases/`.

```java
@ToppleAcceptanceTest("AC-ORDER-CREATE")
@DisplayName("Create an accepted order")
void createsOrder(ToppleCase c, ToppleScenario scenario, OrderStage order) {
    scenario.given(order).an_order(c.input("order", Order.class));
    scenario.when(order).submits_it();
    scenario.then(order).response_matches(c);
}
```

The method orchestrates one compiler-described Scenario. Give each public Step
method a business-readable `@As` sentence. `OrderStage` is a
non-final concrete `ToppleStage` with an accessible no-argument constructor;
ToppleCat provides one fresh proxy for each row. Add Properties under `src/test`
when an invariant deserves generated coverage; they use `@ToppleProperty`, a
JUnit `@DisplayName` naming the generated situation and invariant, and
`PropertyTrials`.

## Add reviewer-owned material

Put hidden typed rows beneath `src/hiddenTest`. A hidden row reuses the existing
public acceptance method in `HIDDEN_ONLY` mode. Property declarations stay
public under `src/test`; ToppleCat does not discover or execute Properties from
reviewer custody. Ordinary reviewer Java tests and helper source are outside
ToppleCat evidence.

## Read, plan, and seal before implementation

Use `$to-tickets` only when a prepared Spec needs several independent work
items; small work can proceed directly from the Spec.

After the Java Acceptance Methods and Typed Case Rows are ready, create the
private Spec Review:

```bash
./gradlew toppleCatReview
```

Open `build/topplecat/reports/review/index.html` to browse one page per
acceptance class. Each page shows Javadoc, the Scenario, case data, and
source of the checks before execution. To review one class, add
`--test-class example.CheckoutAcceptanceTest`. Run `toppleCatCheck` directly
when you only need feedback on bindings or case data.

After that reading, seal the complete contract before handing work to the
implementation agent:

```bash
./gradlew toppleCatSeal
```

Seal moves reviewer source to local custody and records the complete acceptance
content and verification policy. Later Verify detects an unintended contract or
policy change. Seal is not encryption, process isolation, human approval, or a
delivery verdict.

The implementation agent receives only public material. Use `$implement` with
the Spec or its tickets; it uses ordinary `./gradlew test` during development
and closes with `code-review`. Do not give it the private Spec Review or
reviewer-owned source.

Reviewer HTML defaults to English. Add `--language zh-TW` to Review or Verify
when the Reviewer wants Traditional Chinese ToppleCat-owned presentation. This
invocation-only choice preserves authored display prose and machine values
exactly as recorded.

## Make the delivery earn a PASS

```bash
./gradlew toppleCatVerify
```

Run this after the implementation agent's done claim. It is the normal
full-contract verification command for CI. When a Reviewer
wants fast evidence for just-finished work, Verify can instead take either
one exact Java acceptance class or repeated AC IDs:

```bash
./gradlew toppleCatVerify --test-class example.CheckoutAcceptanceTest
./gradlew toppleCatVerify --ac AC-CHECKOUT-THRESHOLD --ac AC-CHECKOUT-VIP
```

The scoped report identifies its selected ACs and how they were selected. Its
`PASS` does not make a claim about ACs outside that scope.

The formal run creates fresh public acceptance evidence and separately records
Hidden Tests, Mutation Testing, Property-Based Testing, and expected-value
consumption. Hidden Tests and Properties remain independent when Public
Acceptance fails. Mutation Testing needs a passing Public Acceptance baseline;
otherwise its result is `INCOMPLETE`, not a conclusion about changed production
behavior. Reports and safe feedback appear before the one aggregate Gradle
failure. Public Acceptance, Properties, and Mutation Testing follow the
selected ACs; an attributed mutation that its owning public Acceptance Method
fails to detect fails that AC. Use `--all-hidden-tests` only when a reviewer
deliberately expands hidden rows beyond the selected ACs.

ToppleCat records `PASS` only when every required Gate passes in this run. The
Reviewer reads the evidence behind that verdict and still decides whether to
accept the delivery.

Read `build/topplecat/evidence.json` for the machine verdict. Spec Review at
`build/topplecat/reports/review/index.html` and Verification Report at
`build/topplecat/reports/verification/index.html` are both reviewer-only.
There is no public HTML report; `agent-feedback.json` is the safe generated
result for the implementation agent.

---
title: Getting started
description: Add ToppleCat to a Java/JUnit project, then prepare acceptance work for AI implementation and verification.
page_id: getting-started
language_code: en
language_name: English
language_label: Current language
alternate_url: zh-TW/getting-started/
alternate_language: zh-TW
alternate_label: 繁體中文
alternate_en: getting-started/
alternate_zh_tw: zh-TW/getting-started/
markdown_url: getting-started.md
copy_label: Copy Markdown
copied_label: Copied
---

# Add ToppleCat to a Java project

Run Gradle with JDK 25 and target Java 25 for the adopting project. The
contract compiler uses the Gradle daemon's JDK 25 system compiler.
Use the [consumer setup reference](https://github.com/samzhu/topplecat/blob/main/.agents/skills/topplecat-acceptance/references/setup.md)
for runnable Groovy and Kotlin files, targeted multi-module upgrades, and
separate contributor instructions.

**Upgrading a sealed project?** Before changing versions, have the Reviewer
restore and back up the reviewer sources privately with the installed version.
Follow the [upgrade steps](release-notes.md#upgrade-a-sealed-contract-safely).

By the end of this page, you will have installed ToppleCat, given your AI a
clear way to turn approved rules into runnable checks, and know which command
verifies a finished delivery.

## What is being checked {#contract-example}

A checkout rule says that applying `SAVE100` subtracts 100 from the order
subtotal. A developer expresses the rule once as ordinary Java/JUnit work:

```java
@ToppleAcceptanceTest("AC-CART-COUPON")
@DisplayName("Apply SAVE100 to an order")
void appliesCoupon(ToppleCase c, ToppleScenario scenario, CouponStage coupon) {
    scenario.given(coupon).a_payable_cart(c.input("cart", Cart.class));
    scenario.when(coupon).checks_out();
    scenario.then(coupon).receipt_shows_discount_and_discounted_subtotal(c);
}
```

A JSON or YAML row supplies a concrete cart and the receipt that should come
back. Together, the method and row are the public executable contract. The
implementation agent can read them and run `./gradlew test` while it works.

ToppleCat later runs that same public method with independently chosen reviewer
examples. The agent never needs those examples to implement the rule.

## Add ToppleCat and its authoring skill {#ai-assisted-authoring}

To use ToppleCat with an implementation agent, install two things:

- The Gradle plugin runs ToppleCat inside your Java/JUnit project.
- The `topplecat-acceptance` skill teaches an AI how to turn rules you have
  chosen into Java/JUnit acceptance code and case data.

Install the skill at the Git root. Run Gradle from the directory containing
the wrapper for your module. If `backend/gradlew` owns a standalone build,
first run `cd backend`. In a multi-project build, use the root wrapper and
the appropriate task path, such as `:backend:toppleCatReview`.

Add Maven Central to both repository lists in `settings.gradle.kts`:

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

For a pre-publication preview before `0.6.0` is available from Maven Central,
run `./gradlew publishToMavenLocal` in the ToppleCat checkout and put
`mavenLocal()` before `mavenCentral()` in both repository lists. Remove the
local repository entry when you use the published artifact.

Then add the plugin and JUnit dependencies in `build.gradle.kts`:

```kotlin
plugins {
    java
    id("io.github.samzhu.topplecat") version "0.6.0"
}

dependencies {
    testImplementation("io.github.samzhu.topplecat:topplecat-junit:0.6.0")
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.1")
}

tasks.test { useJUnitPlatform() }
```

From the root of the project you are testing, review the [skill source](https://github.com/samzhu/topplecat/tree/main/.agents/skills/topplecat-acceptance).
Save any local customizations before installing or updating. For Codex with Node.js and npx, run:

```bash
npx --yes skills@latest add samzhu/topplecat --skill topplecat-acceptance --agent codex -y
```

Review and commit `.agents/skills/topplecat-acceptance/` and `skills-lock.json`
together. Check that the skill targets ToppleCat 0.6.0. If needed, open a new
Codex session in this project. Try this before asking for code:

```text
$topplecat-acceptance
Review the repeat sign-in flow. Can the provider overwrite an email the user edited?
Separate provider guarantees from observed data. List open questions and wait for
my confirmation before writing Java tests or changing the implementation.
```

## Preview a first case {#first-preview}

Check and Review need a public Java Acceptance Method and at least one
matching JSON or YAML row under `src/test/resources/topplecat/cases/`.
If you have already written them, skip Init and run Check and Review directly.

To preview a sample in an **empty, private module**, run these commands from
the Gradle build root.

```bash
./gradlew toppleCatInit
./gradlew toppleCatCheck
./gradlew toppleCatReview
```

Open `build/topplecat/reports/review/index.html`. Select `OrderAcceptanceTest`
to read `AC-EXAMPLE-ORDER`. The sample compares an input with a fixed expected
value. Replace it with a test of real behavior before sealing a delivery.

Init adds missing example files, including a reviewer-only case. It leaves
existing files and `.gitignore` unchanged. Keep reviewer material out of the
public handoff and its Git history.

## Prepare one delivery with an AI {#prepare-with-an-ai}

ToppleCat works alongside any SDD workflow. Keep using the way your team already
discusses a change, records its Spec, plans work, and asks AI to implement it.
That workflow owns the product decision and delivery history. ToppleCat starts
after you have chosen the Acceptance Conditions: it turns them into Java/JUnit
checks, then independently verifies the AI's finished-work claim.

If you already use a workflow such as [Matt Pocock's skills](https://github.com/mattpocock/skills),
keep using it. The following example needs only the project skill above.

### Turn an agreed rule into a test

```text
$topplecat-acceptance
The approved rule for AC-CART-COUPON is a fixed discount of 100 on an
eligible cart using SAVE100. Write the public Java/JUnit test and a typed
case for a subtotal of 500, a discount of 100 and a payable total of 400.
Use the existing client. Leave the implementation unchanged.
Run Check and Review. Give me the HTML path and any unanswered questions.
Stop before sealing.
```

The test and case row should agree on what the customer pays. Ask the
Reviewer to prepare independent examples in a protected workspace.

If the rule could mean two different things, stop there and answer the
question. For example, say whether a coupon applies to a cart containing an
excluded item. The skill must not choose that behaviour for you.

You now have a written rule, public Java acceptance code, and public case data.
The next step is to read what the Java code will actually check.

### In the terminal: review the prepared checks

Run this after preparing the Java Acceptance Methods and Typed Case Rows:

```bash
./gradlew toppleCatReview
```

Open the private index at `build/topplecat/reports/review/index.html`.
Each class page shows Javadoc, Scenario Steps, checked case values, and the
source of the checks before execution. Use `--test-class` with a complete
Java class name to review one class. If you only want feedback on bindings
and case data, run `./gradlew toppleCatCheck`.

For a service, [check one API case](authoring-contracts.md#api-case-reading).
Does `username` appear only on the form POST? Does the profile GET show
the right expected status? Review can reuse OpenAPI and GraphQL text from
local project files without starting the service. Verify later checks the
recorded response. Keep your existing client and logging configuration.

For the checkout sample, review just its coupon acceptance class:

```bash
./gradlew toppleCatReview --test-class sample.cartorders.CouponAcceptanceTest
```

### In the agent conversation: split work only when needed

If the Spec requires several independent changes, record each in the team's
tracker and note which must happen first. A small change can proceed directly
from the Spec.

### In the terminal: protect the checks before implementation

After reading the Spec Review, run:

```bash
./gradlew toppleCatSeal
```

Seal moves Reviewer-only source into local custody and records the complete
acceptance content and verification settings. The implementation agent now gets
the public project only. When formal verification runs later, ToppleCat can tell
whether those prepared checks or their policy changed after Seal.

Seal is an integrity record. It is not encryption, process isolation, or a
human decision to accept the finished delivery.

### In the agent conversation: implement the approved work

Give the agent the public Spec, public acceptance code and public case rows.
Use the project's ordinary tests during development. Keep the private Spec
Review, reviewer examples and reviewer-owned source with the Reviewer.

When the agent says the work is done, move back to the terminal for formal
verification.

## Verify the delivered work {#formal-verify}

After the implementation agent says the work is done, run:

```bash
./gradlew toppleCatVerify
```

`toppleCatVerify` reruns the public contract, performs every enabled independent
check, and writes a private Verification Report for the Reviewer. The
machine-readable conclusion is `build/topplecat/evidence.json`. This is a
Gradle command, not an agent skill.

For a quick report on one delivery, use `--test-class` with an exact
class name or repeat `--ac` with the desired AC IDs. For the checkout sample,
verify the same class you reviewed before handoff:

```bash
./gradlew toppleCatVerify --test-class sample.cartorders.CouponAcceptanceTest
```

The report labels that limited scope. CI should run `toppleCatVerify` without
either selection so the complete contract is checked.

## Decide with the evidence {#human-decision}

`PASS` means every check required by the sealed policy passed in this run.
`FAIL` means a completed check found a blocking problem. `INCOMPLETE` means
ToppleCat could not obtain enough trustworthy evidence. A scoped `PASS` covers
only the ACs selected for that run.

None of those results decides whether the original business rules were
complete. A human reads what ran and what happened, then decides whether to
accept the delivery.

Next, read [Turn rules into checks](authoring-contracts.md#contract-example) if
you are preparing a project, or [How ToppleCat verifies a delivery](verification-and-evidence.md#delivery-example)
if you need to interpret the report.

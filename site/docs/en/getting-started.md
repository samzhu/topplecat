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

For a pre-publication preview before `0.5.0` is available from Maven Central,
run `./gradlew publishToMavenLocal` in the ToppleCat checkout and put
`mavenLocal()` before `mavenCentral()` in both repository lists. Remove the
local repository entry when you use the published artifact.

Then add the plugin and JUnit dependencies in `build.gradle.kts`:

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

## Prepare one delivery with an AI {#prepare-with-an-ai}

ToppleCat works alongside any SDD workflow. Keep using the way your team already
discusses a change, records its Spec, plans work, and asks AI to implement it.
That workflow owns the product decision and delivery history. ToppleCat starts
after you have chosen the Acceptance Conditions: it turns them into Java/JUnit
checks, then independently verifies the AI's finished-work claim.

This page uses [Matt Pocock's skills](https://github.com/mattpocock/skills/tree/main/skills)
as one concrete workflow. You can use another SDD workflow and follow the same
ToppleCat steps.

### First, install the skills

For Codex or another coding agent, install Matt Pocock's skills in the project:

```text
npx skills@latest add mattpocock/skills
```

Choose `setup-matt-pocock-skills`, `to-spec`, `to-tickets`, and `implement` in
the installer. `implement` finishes its work with `code-review`, so you do not
need to make code review a separate ToppleCat step.

Then run this once in each repository:

```text
$setup-matt-pocock-skills
```

It asks where the project tracks work and keeps its domain notes. Install the
ToppleCat authoring skill from the preceding section as well. With both sets of
skills installed, you are ready to prepare a delivery.

### Write the rule and executable check in one conversation

For example, say a payable cart using `SAVE100` gets 100 off. Use these two
skills in the same conversation:

```text
$to-spec + $topplecat-acceptance
```

`$to-spec` writes the rules already agreed in the conversation into a Spec.
`$topplecat-acceptance` turns each selected Acceptance Condition (AC) into a
Java/JUnit acceptance method and examples that ToppleCat can run. It prepares
public material for the implementation agent and separate material for the
Reviewer.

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

For the checkout sample, review just its coupon acceptance class:

```bash
./gradlew toppleCatReview --test-class sample.cartorders.CouponAcceptanceTest
```

### In the agent conversation: split work only when needed

Use `$to-tickets` when the approved Spec is large enough to need several
independent pieces of work. It creates small, end-to-end tickets and records
which ones must finish first. For a small change, skip this step and work from
the Spec directly.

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

Use `$implement` with the Spec or its tickets. It uses the project's ordinary
tests during development and ends with `code-review`. The implementation agent
works only against public acceptance code; do not give it the private Spec
Review, reviewer examples, or reviewer-owned source.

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

---
title: ToppleCat 0.4.0 release notes
description: Upgrade to JDK 25 and write structured Java Spec Reviews.
page_id: release-notes
language_code: en
language_name: English
language_label: Current language
alternate_url: zh-TW/release-notes/
alternate_language: zh-TW
alternate_label: 繁體中文
alternate_en: release-notes/
alternate_zh_tw: zh-TW/release-notes/
markdown_url: release-notes.md
copy_label: Copy Markdown
copied_label: Copied
---

# ToppleCat 0.4.0 release notes {#current-release}

Write a readable Spec Review in Java without hand-coding HTML or maintaining a second copy of the test cases.

## Upgrade to JDK 25 {#jdk-25}

**Breaking change.** Run Gradle and the contract compiler on a full JDK 25.
Set the consuming project's Java toolchain and compilation target to 25.
The four modules ship Java 25 bytecode. Changing only the test toolchain
leaves the Gradle daemon on its previous JVM.

Install the Gradle plugin and `topplecat-junit` from Maven Central. Both use
version `0.4.0`. Add Maven Central to `pluginManagement.repositories` and
`dependencyResolutionManagement.repositories` in the consumer's settings.
See the [consumer setup reference](https://github.com/samzhu/topplecat/blob/main/.agents/skills/topplecat-acceptance/references/setup.md)
for Groovy, Kotlin, and multi-module examples.

## Write the explanation once

Describe the flow in `///` Markdown Javadoc. Link a branch to its Acceptance
Method with `{@link #methodName}`. Declare each table with `@SpecTable`,
its fields with `@SpecColumn`, and its named keys with `@SpecConstraint`.
Check reports invalid declarations at their Java source. Existing traditional
Javadoc remains readable.

In the [sign-in example](https://github.com/samzhu/topplecat/tree/main/docs/examples/spec-review-reading), a reviewer
can follow repeat sign-in to the rule that preserves an edited email, then
compare the response with the stored account. The updated `topplecat-acceptance`
skill guides agents through that distinction. Java Steps and typed JSON or
YAML rows remain the executable contract.

## Read the offline report

The navigation pairs AC IDs with scenario titles. Examples show the inputs
and expected values of each row alongside the compiled Scenario. Tables
scroll within their sections on narrow screens. Valid JSON objects and arrays
get indentation and syntax highlighting without changing number precision or
key order. Other snippets retain their text. Keep the complete report folder
together when opening `build/topplecat/reports/review/index.html`.

## Select the right scope

The retired `--spec` selector is unnecessary. Check and `toppleCatSeal` cover
the complete contract. Review and Verify both accept `--test-class`. Only
Verify accepts repeated `--ac` selections. Choose one selection mode per run.
A Spec Review shows what will be checked. Use current Verify evidence for results.

## Clean up previous output manually {#manual-output-cleanup}

Before upgrading, remove stale Spec Review HTML and `evidence.json` under
`build/topplecat/`. Keep the reviewer’s custody state, Java sources and case data intact.
Regenerate the review and verification evidence for the new run.

[Authoring guide](authoring-contracts.md) · [Verification guide](verification-and-evidence.md)

---
title: ToppleCat 0.5.0 development notes
description: Share reviewed Java table definitions and refresh them with an explicit schema task.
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

# ToppleCat 0.5.0 development notes {#current-release}

ToppleCat 0.5.0 is in development and has not been published. Maven Central's
latest release remains 0.4.0. Build the candidate locally with
`./gradlew publishToMavenLocal` before using these examples.

Share one Java table definition across acceptance classes. Refresh generated
table classes with an explicit Gradle task, then review the source changes
before you commit them.

## Java compatibility and installation {#jdk-25}

Run Gradle and the contract compiler on a full JDK 25. Compile the adopting
project's acceptance source for Java 25. After release, install `0.5.0` from
Maven Central. Before release, use the repository's
`publishToMavenLocal` workflow and `mavenLocal()` as described in the
[consumer setup reference](https://github.com/samzhu/topplecat/blob/main/.agents/skills/topplecat-acceptance/references/setup.md).

## Share table definitions

Put a `@SpecTable` on a class under `src/test/java`. Reference it from each
acceptance class with `@SpecTables`. Spec Review links each Spec to its tables
and each table back only to Specs in the selected bundle. Inline
`@SpecTable` declarations remain supported.

Referenced Java sources enter the complete Mechanical Seal, even when Review
selects one acceptance class. A changed sealed input requires the existing
Review and Reseal process. A table definition describes structure. It does not
create an assertion or prove application behavior.

## Refresh a schema

Run `./gradlew toppleCatSchema`, qualifying the task for a subproject. No
schema block is needed. The task checks main-resource files and declared
dependencies without resolving them, starting Spring, or running project tests.
The default Spring Boot Liquibase root is
`src/main/resources/db/changelog/db.changelog-master.yaml`. With one unambiguous
root and declared evidence of a supported PostgreSQL driver, the plugin applies
migrations in its own disposable PostgreSQL instance. It never uses the project
`DataSource`, URL, credentials, test runtime, or development database.

An empty `namespaces` list discovers application namespaces after migrations.
The task excludes internal, extension-owned, and Liquibase tables. It generates
all returned tables unless `shareableTables` narrows the output. With no
changelog and no explicit snapshot, it succeeds as unmanaged. Manual Liquibase
JSON import uses `snapshotFile`, `namespaces`, and `shareableTables`. Check,
test, Review, and Verify do not initiate capture. The private inventory and
report stay under `build/topplecat/schema/`. The task preserves handwritten and
out-of-scope files and keeps its previous managed set on failure.

A schema difference is a review item. It does not change a Gate verdict.
Keep business rules in the Acceptance Methods and prove them with assertions
and readback checks.

## Remove previous reports manually {#manual-output-cleanup}

Before upgrading, remove stale Spec Review HTML and `evidence.json` under
`build/topplecat/`. Keep Reviewer Custody and project source files intact.
Run Check and Review after upgrading. Run Verify for new current-run evidence.

Read [how to share table definitions and refresh them](authoring-contracts.md#shared-table-catalog)
and [how offline links work](verification-and-evidence.md#shared-table-links).

## 0.4.0 release history {#release-040}

ToppleCat 0.4.0 is the latest version published to Maven Central. Its release
introduced Java-authored Spec Reviews and requires JDK 25 for Gradle and the
contract compiler. The four modules ship Java 25 bytecode.

Version 0.4.0 added Markdown Javadoc with `///`, `{@link #methodName}` links,
and structured `@SpecTable`, `@SpecColumn`, and `@SpecConstraint` declarations.
The sign-in example followed a repeat login through the rule that preserves an
edited email, then compared the response with the stored account. Java Steps
and typed JSON or YAML rows remained the executable contract.

The release also documented offline Spec Review navigation, narrow-screen
table scrolling, JSON formatting, and scope selection. Check and
`toppleCatSeal` covered the complete contract. Review and Verify accepted
`--test-class`; Verify also accepted repeated `--ac` selections, one selection
mode per run.

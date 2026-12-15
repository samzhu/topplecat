---
title: ToppleCat 0.5.0 release notes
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

# ToppleCat 0.5.0 {#current-release}

After a Liquibase migration grows `email` from `VARCHAR(120)` to `VARCHAR(254)`, run `./gradlew toppleCatSchema` once.

Before committing, review the generated diff and related Specs. For example, check sign-in and account settings when they share the account table. The acceptance checks still compare the response and independently read back the stored email.

## Share table definitions

Put `@SpecTable` on a Java class under `src/test/java`, then reference it from acceptance classes with `@SpecTables`. Spec Review links each Spec to its tables and links each table back only to Specs in the selected Review bundle. Inline `@SpecTable` remains supported.

Referenced Java sources enter the complete Mechanical Seal, even when Review selects one class. Changing sealed table content requires Review and Reseal. A table describes structure; it does not add assertions or prove database behavior.

## Refresh the table catalog

Run `./gradlew toppleCatSchema`, or qualify the task path for a subproject. No schema block is needed. The task checks main resources and declared PostgreSQL driver evidence without resolving project dependencies, starting Spring, or running tests.

Migration-based capture needs one unambiguous Liquibase entry under main resources and PostgreSQL JDBC declared on the main runtime. When those are present, a Docker-compatible runtime is required.

ToppleCat applies migrations in its own disposable PostgreSQL instance with separate pinned capture dependencies. It does not use the project's `DataSource`, credentials, or test runtime. Liquibase-owned tables are excluded from the generated catalog. See the [authoring guide](https://github.com/samzhu/topplecat/blob/0.5.0/docs/guide/authoring.md#share-table-definitions-and-refresh-them) for setup and troubleshooting.

An empty `namespaces` setting discovers application namespaces and excludes internal, extension-owned, and Liquibase tables. The task generates all returned tables unless `shareableTables` narrows the output. Without migrations or a snapshot it succeeds as unmanaged.

For offline JSON snapshot import, set `snapshotFile`, `namespaces`, and `shareableTables`. Check, test, Review, and Verify do not start capture. Private inventory and reports stay under `build/topplecat/schema/`. Failed capture preserves handwritten files and the previous generated set. Review generated Java changes before committing; do not edit generated files by hand. Schema differences do not change a Gate verdict.

## Keep the full contract sealed

The retired Markdown `--spec` option remains unsupported. Review and Verify can select a Java test class with `--test-class`; Verify can select ACs with `--ac`. `toppleCatSeal` always seals the complete contract.

## Upgrade

Use `0.5.0` for both the Gradle plugin and JUnit library coordinates. Existing inline `@SpecTable` declarations remain supported. Migrate retired `--spec` selections to `--test-class` or, for Verify, `--ac`.

## Requirements {#jdk-25}

Run Gradle with JDK 25. Consumer acceptance source must target Java 25. A schema rebuild requires a Docker-compatible runtime when migrations need to be applied.

## Remove previous reports manually {#manual-output-cleanup}

Before upgrading, remove stale Spec Review HTML and `evidence.json` under `build/topplecat/`. Keep Reviewer Custody and project source files. Run Check and Review after upgrading, then Verify to create current-run evidence.

## Full changelog

[Compare 0.4.0 and 0.5.0](https://github.com/samzhu/topplecat/compare/0.4.0...0.5.0)

## 0.4.0 release history {#release-040}

ToppleCat 0.4.0 introduced Java-authored Spec Reviews and required JDK 25 for Gradle and the contract compiler. The four modules ship Java 25 bytecode. It added Markdown Javadoc, structured Java table declarations, offline Review navigation, scope selection, and clearer JSON and report reading. See the [0.4.0 release notes](https://github.com/samzhu/topplecat/blob/0.5.0/docs/releases/0.4.0.md).

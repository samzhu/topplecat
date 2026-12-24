---
title: ToppleCat 0.6.0 release notes
description: Follow API operations and checks in BDD order, reuse existing descriptions and protect reviewed GraphQL queries.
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

# ToppleCat 0.6.0 {#current-release}

Follow a sign-in from the first 401 to the account readback in one offline report, and reuse the project's API descriptions without copying them into each test.

## Upgrade a sealed contract safely {#upgrade-a-sealed-contract-safely}

The seal includes the ToppleCat version. Older seals and generated report data cannot be reused as evidence for this version.

1. Before upgrading, the Reviewer runs `./gradlew toppleCatRestore` with the **installed version** in a protected checkout. Back up reviewer sources privately. If the old state is unreadable, recover the approved source with its original tools first.
2. Update the Gradle plugin and `topplecat-junit` together to `0.6.0`. Update the project copy of `topplecat-acceptance` and review local changes.
3. Run `./gradlew toppleCatCheck` and `./gradlew toppleCatReview`. Inspect the full contract, its policy and referenced query files. Only after an authorized review, run `./gradlew toppleCatReseal`. For a first seal, use `./gradlew toppleCatSeal`.
4. Run `./gradlew toppleCatVerify`. Read the new Verification Report and `build/topplecat/evidence.json`. Verify never updates the seal.

The retired Markdown `--spec` option remains unsupported. Use `--test-class` for a class in Review or Verify. Only Verify accepts `--ac` for a single acceptance condition.

## See which request supplied each value

In the [sign-in example](https://github.com/samzhu/topplecat/tree/0.6.0/docs/examples/operation-checks), `username=bob` belongs to the form POST. A later `GET /api/v1/me` uses the session cookie. The 401, redirects and 200 appear beside the operations that produce them. A check for a field in the returned form belongs to the response.

Use `@Operation` and `@OperationInput` to group a case in BDD order. Keep literal expectations in the case row and verify each complete expected key with `c.verify(...)`. For a comparison, record just the relevant fields with `step().observe(...)`. A failing `@OperationCheck` identifies both sides of a comparison such as response `userId` versus `user_account.user_id`. Checks also distinguish nonblank text, whole-string regex matches, searches and prefix matches. Missing operands cannot pass by negation.

Review shows declarations. Verify adds recorded results and differences for that run. The test still has to observe the actual request. Use synthetic examples and keep reports private. Masking covers recognized credentials only.

## Reuse local API descriptions

The [REST and GraphQL examples](https://github.com/samzhu/topplecat/tree/0.6.0/docs/examples/api-descriptions) reuse OpenAPI annotations on supported Spring MVC routes and DTOs, including a record inside `ResponseEntity<T>`. Before a controller exists, Review can name a unique matching compiled interface in the same module. Confirm that it belongs to the intended service. A matching controller takes precedence.

For GraphQL, the local schema can explain selected fields. The case still decides that `role` must equal `MANAGER`. If the response says `VIEWER`, Verify shows that difference. Ambiguous descriptions are omitted. Keep the project's code generator, HTTP client and logging configuration. Review reads compiled output without starting Spring or sending a request.

## Protect the query that was reviewed

In a public Step, select a test document directly with `ToppleGraphQl.document("Create")` or the supported Spring `GraphQlClient.documentName(...)` call. Keep one matching `.graphql` or `.gql` file under `src/test/resources/graphql-documents/`.

The seal covers confirmed query bytes across the full contract, even for a scoped Verify. A byte mismatch fails integrity before JUnit. If the effective resource cannot be confirmed, integrity is incomplete and execution stops. Inspect the source, processed copy and runtime resource. Changing only API description text in the service does not require a new seal.

## Understand which mutation checks completed

When public cases pass but PIT cannot finish checking the original program, the cases retain their results and the Mutation Gate is incomplete. Managed PIT preserves Gradle's test classpath order so a dependency's `graphql/` directory cannot jump ahead of the application's schema through path sorting.

Progress shows elapsed time and results received. The report counts distinct changes separately from the acceptance conditions that missed them. PIT's `RUN_ERROR` records an execution error for a change. Inspect the current technical evidence before attributing a cause or crediting a test.

## Share table definitions across Specs

Upgrading from 0.4.0 also brings `@SpecTables`. When `email` grows from `VARCHAR(120)` to `VARCHAR(254)`, review a shared definition once. Inline `@SpecTable` remains supported.

Run `./gradlew toppleCatSchema` explicitly to refresh generated definitions. Automatic rebuild needs an unambiguous Liquibase root, a PostgreSQL driver declared for the main runtime and a Docker-compatible runtime. It uses a disposable database. For an offline JSON snapshot, set `snapshotFile`, `namespaces` and `shareableTables`. Review the generated diff. Tests still need to check stored values independently.

## Requirements {#jdk-25}

Run Gradle on JDK 25 and target Java 25 for acceptance source. The project retains its four-module layout. No extra task or dependency is required to reuse API descriptions.

Tools reading generated JSON should check the schema identifiers `topplecat.compiler-scenario.v3`, `topplecat.contract-definition.v4`, `topplecat.verification-run.v2`, `topplecat.review-view.v10` and `topplecat.verification-view.v13`. Formal evidence retains `topplecat.evidence.v2`.

## Remove previous reports manually {#manual-output-cleanup}

Remove stale report output and `evidence.json` under `build/topplecat/` by hand. Preserve Reviewer Custody and project sources. Regenerate Review and Verify for the current contract.

## Full changelog

[Compare 0.4.0 and 0.6.0](https://github.com/samzhu/topplecat/compare/0.4.0...0.6.0) · [Changes since the 0.5.0 tag](https://github.com/samzhu/topplecat/compare/0.5.0...0.6.0)

## 0.5.0 release notes {#release-050}

[0.5.0 release notes](https://github.com/samzhu/topplecat/blob/0.5.0/docs/releases/0.5.0.md)

## 0.4.0 release history {#release-040}

ToppleCat 0.4.0 introduced Java-authored Spec Reviews and required JDK 25 for Gradle and the contract compiler. The four modules ship Java 25 bytecode. It added Markdown Javadoc, structured Java table declarations, offline Review navigation, scope selection, and clearer JSON and report reading. See the [0.4.0 release notes](https://github.com/samzhu/topplecat/blob/0.5.0/docs/releases/0.4.0.md).

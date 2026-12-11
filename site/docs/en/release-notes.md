---
title: What's in ToppleCat 0.3.0
description: Check the Java requirements, supported verification workflow, reports, and limits in the current ToppleCat release.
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

# What's in ToppleCat 0.3.0

Use the same Java acceptance tests to review the checkout rules and verify
the cases they cover. For an introduction, see [What is ToppleCat?](index.md#documentation-home).

## Review and verify a checkout class {#current-release}

For example, review the coupon acceptance class to inspect its scenarios,
typed inputs, and expected values. Verify can then run the acceptance
conditions bound to that class.

```bash
./gradlew toppleCatReview --test-class sample.cartorders.CouponAcceptanceTest
./gradlew toppleCatVerify --test-class sample.cartorders.CouponAcceptanceTest
```

Without a selector, Review generates an offline index and one HTML page per
acceptance class. Without a selector, Verify checks the complete executable
contract. To verify individual acceptance conditions, pass `--ac` once per ID.
Each Verify invocation accepts one selector type.

## Upgrade {#upgrade-notes}

Remove `--spec` from Check, Review, and Verify. Use the acceptance skill to
turn a human-written draft into Java/JUnit tests, Javadoc, and typed JSON or
YAML case rows. Check and Seal use the complete contract. The
[adoption guide](getting-started.md#ai-assisted-authoring) shows how to set up
the local artifact and run the whole-contract workflow.

## Requirements and limits

Run Gradle with JDK 21 or 25. Consumer code can target Java 17, 21, or 25.
Build 0.3.0 locally with `./gradlew publishToMavenLocal` and configure
`mavenLocal()` while Maven Central publication is pending.

Keep Spec Review and the Verification Report with reviewers. A scoped pass
covers the selected acceptance conditions. The team decides whether the
business rules are complete and ready for sign-off.

## Documentation and release history {#documentation-surface}

See the [full 0.3.0 release notes](https://github.com/samzhu/topplecat/blob/main/docs/releases/0.3.0.md)
and the [0.2.2 release notes](https://github.com/samzhu/topplecat/releases/tag/0.2.2)
for the previous Markdown workflow.

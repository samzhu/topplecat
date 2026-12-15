# Review synthetic sign-in scenarios

This standalone Java 25 project builds an offline Spec Review page for a
fictional sign-in integration. Provider records, identities, accounts, email
addresses, and expected values are synthetic. Nothing describes a real
provider or delivery.

Read the [sign-in Acceptance Methods](src/test/java/example/signin/SignInAcceptanceTest.java),
the [account settings Acceptance Method](src/test/java/example/signin/AccountSettingsAcceptanceTest.java),
the [shared account table](src/test/java/example/schema/UserAccountTable.java),
the [shared identity table](src/test/java/example/schema/UserOauthIdentityTable.java),
and the [YAML Typed Case Rows](src/test/resources/topplecat/cases/sign-in.yml)
beside the generated page. Both acceptance classes reference the same account
table. The sign-in class also references the identity table, which names a
foreign key and a composite unique constraint. The Java table classes are
handwritten for this database-free example; ToppleCat-generated classes carry
`@Generated("ToppleCat")` and must not be edited by hand.

The Javadoc contains illustrative SQL and JSON. Those snippets explain the
example. They do not create checks or table definitions.

The Java Steps verify the response and independently read back the synthetic
store. The YAML file contains multiple runnable rows. The three named ACs cover
first sign-in, repeat sign-in, and the account settings view. The write-failure
branch remains pending and has no AC.

To review repeat sign-in, follow the link from the business rule to its
Scenario. Read the Steps once, then compare the Examples rows to see which
email the account should retain. This follows the reading order of
[Gherkin Scenario Outline and Examples](https://cucumber.io/docs/gherkin/reference/#scenario-outline).
Edit the Java method and YAML rows to change the contract. The Markdown
description links to the method and needs no separate AC marker.

## Generate the offline page

From the repository root, run:

```bash
./gradlew -p docs/examples/spec-review-reading toppleCatReview --language zh-TW
```

Open `docs/examples/spec-review-reading/build/topplecat/reports/review/index.html`
and select `example.signin.SignInAcceptanceTest` or
`example.signin.AccountSettingsAcceptanceTest`. The example uses the repository
as a composite build, so it needs no published ToppleCat artifact. The Review
bundle is self-contained and works offline. Remove the example's `build/`
directory to remove generated output.

The sign-in page shows Traditional Chinese Markdown Javadoc, an evidence table
that separates provider observations from application rules, links to its
shared tables, illustrative code blocks, typed rows, Scenario Steps, and Java
source. The account settings page links to the same account table. When both
classes appear in one bundle, the table links back to both; when you select
one class, the reverse link shows only that Spec. The
[authoring guide](../../guide/authoring.md) describes source capture, generated
classes, and Git review. The [verification guide](../../guide/verification-and-evidence.md)
describes how offline Review links behave.

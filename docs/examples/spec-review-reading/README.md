# Review synthetic sign-in scenarios

This standalone Java 25 project builds an offline Spec Review page for a
fictional sign-in integration. Provider records, identities, accounts, email
addresses, and expected values are synthetic. Nothing describes a real
provider or delivery.

Read the [Java Acceptance Methods and Markdown Javadoc](src/test/java/example/signin/SignInAcceptanceTest.java)
and [YAML Typed Case Rows](src/test/resources/topplecat/cases/sign-in.yml) beside
the generated page. The class declares two structured model tables. The second
table names a foreign key and a composite unique constraint. The Javadoc also
contains illustrative SQL and JSON. Those snippets explain the example. They
do not create checks.

The Java Steps verify the response and independently read back the synthetic
store. The YAML file contains multiple runnable rows. The two named ACs cover
first sign-in and repeat sign-in. The write-failure branch remains pending and
has no AC.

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
and select `example.signin.SignInAcceptanceTest`. The example uses the repository
as a composite build, so it needs no published ToppleCat artifact. The Review
bundle is self-contained and works offline. Remove the example's `build/`
directory to remove generated output.

The class page shows Traditional Chinese Markdown Javadoc, an evidence table that separates
provider observations from application rules, two structured
tables, inline links to both Acceptance Methods, illustrative code blocks,
typed rows, Scenario Steps, and Java source. The [authoring guide](../../guide/authoring.md)
describes the interface. The [verification guide](../../guide/verification-and-evidence.md)
describes how Review presents it.

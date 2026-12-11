# Review and report design

## Prepare commands

The `commands` field lists user-facing Gradle commands. The human or External
Workflow runs them. The skill hands off the Java contract, so leave the draft
path and any authoring logs out of this field.

For an explicitly selected class, carry its exact compiler binary name to
Review and Verify. A nested class uses a dollar sign in its binary name.
Single-quote the name in the shell so the dollar sign stays literal.

```bash
./gradlew toppleCatCheck
./gradlew toppleCatReview --test-class example.CheckoutAcceptanceTest
./gradlew toppleCatSeal
./gradlew toppleCatVerify --test-class example.CheckoutAcceptanceTest
```

For a deliberate whole-contract handoff, use the same commands without class
options. The index at `build/topplecat/reports/review/index.html` lists one page
per ToppleCat acceptance class. Review prepares the page before implementation.
Verify produces the results after implementation.

If the human supplies explicit AC IDs instead, use plain Review and repeat
`--ac` on Verify. Verify accepts either an exact class or explicit AC IDs in
one invocation.

```bash
./gradlew toppleCatVerify --ac AC-CHECKOUT-001 --ac AC-CHECKOUT-002
```

When a supplied draft is unavailable, the rules need confirmation, or an
explicit selection is invalid, stop the handoff. Leave commands, scope,
narratives, and both handoffs empty. Give the responsible human or workflow
owner the smallest repair without exposing private paths. Successful handoffs
leave failure routing empty. A prepared command list reports what to run.

## Know the audiences

| Artifact | Audience | Content |
| --- | --- | --- |
| Spec Review | Reviewer | Class and method Javadoc, public and reviewer rows, Step sentences, Properties, acceptance source, and quality advisories. |
| Verification Report | Reviewer | Current execution, private failures, Property classifications, counterexamples, and mutation diagnostics. |
| Current-run Evidence | Reviewer / External Workflow | Machine aggregate verdict and independent Gate results. |
| Safe agent feedback | Implementation Agent | Gate-level remediation without private answers. |

Export only public Java source, public rows, and public Property declarations
to the Implementation Agent. Keep reviewer source, build output, local custody,
and Git history containing reviewer material inside the reviewer boundary.

Quality advisories are reviewer prompts. Keep their rule codes, affected ACs,
expected paths, and case counts in reviewer Check output and Spec Review.

The Reviewer reads both HTML reports and decides whether to accept delivery.
Report text preserves authored examples, Step sentences, and expected values.
Javadoc provides context. Java and Typed Case Rows provide runnable checks.

Reviewer HTML uses English by default. Review and Verify accept
`--language en` or `--language zh-TW` for ToppleCat-owned presentation. Authored
content, producer outcomes, evidence, and the review audience keep their
established meaning.

# Spring Boot sample walkthrough

This demo follows the JUnit cart-orders flow with a Spring Boot test context.
The public acceptance class is bootstrapped by `@SpringBootTest`, while typed
rows, hidden rows, and Properties keep the same ToppleCat boundaries.

## Run it

```bash
bash samples/spring-boot-cart-orders/demo.sh
```

The script uses an isolated reviewer state, seals reviewer material, expects
the deliberately broken service to fail Verify through hidden typed rows, then
applies the fixed service and verifies again.

## Review the Java contract

The demo builds the plugin and JUnit library in Maven Local. To review the
same candidate after the demo, run this in `samples/spring-boot-cart-orders`.

```bash
./gradlew -Ptopplecat.useMavenLocal=true toppleCatReview --test-class sample.cartorders.SpringCouponAcceptanceTest
```

Open `build/topplecat/reports/review/index.html` to read the prepared contract
for that class. The verification report is produced separately after Verify.

## What to inspect

Public acceptance and PBT run separately from reviewer-owned hidden rows.
The receipt is projected and verified once with `c.verify("receipt", receipt)`
so one complete receipt is one Expected Consumption obligation. When a contract
must verify independent top-level values, use JUnit `assertAll` so each
`verify` gets an attempt.
After Verify, inspect `evidence.json`, safe feedback, and the reviewer-only
Verification Report at `build/topplecat/reports/verification/index.html`.

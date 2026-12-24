# Samples

Both samples show ToppleCat 0.6.0: public acceptance methods, public rows,
and Properties stay under `src/test`; reviewer-owned hidden rows stay under
`src/hiddenTest` until Seal.

| Sample | Use it when | Focus |
| --- | --- | --- |
| [junit-cart-orders](junit-cart-orders) | You use plain JUnit and want to learn ToppleCat. | A standalone, bilingual five-safeguard learning project. |
| [spring-boot-cart-orders](spring-boot-cart-orders) | You use Spring Boot tests. | The same acceptance contract with a Spring test context. |

For a database-independent Java and YAML walkthrough, see the
[synthetic sign-in example](../docs/examples/spec-review-reading/README.md).

To follow a form POST through redirects and a database readback, run the
[operation checks example](../docs/examples/operation-checks/README.md).
For Spring MVC, OpenAPI and GraphQL, try the [API descriptions example](../docs/examples/api-descriptions/README.md)
and its generated-type variant. These examples build against the source checkout.

For a source checkout, run the demos from the repository root:

```bash
./gradlew publishToMavenLocal
TOPPLECAT_USE_MAVEN_LOCAL=true bash samples/junit-cart-orders/demo.sh all
bash samples/spring-boot-cart-orders/demo.sh
```

The JUnit project uses its own Gradle Wrapper. The commands above select the
local 0.6.0 build. Once the version is available in your repository, omit
the local publish step and the environment variable for the JUnit sample.
Its `demo.sh --help` lists five synthetic lessons. Each route runs
the appropriate formal verification, then keeps that route's synthetic local
Verification Report at `build/topplecat/demo-reports/<lesson>/index.html` for
the learner to inspect. The Spring Boot script remains a contributor-oriented
demo.

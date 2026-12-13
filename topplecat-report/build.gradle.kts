plugins {
    alias(libs.plugins.java.library)
}

dependencies {
    // Reviewer report projections accept ToppleCaseData values.
    api(project(":topplecat-core"))
    implementation("org.commonmark:commonmark:0.28.0")
    implementation("org.commonmark:commonmark-ext-gfm-tables:0.28.0")
    // Reviewer report case records expose JsonNode values.
    api(libs.jackson.databind)
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.htmlunit)
    testRuntimeOnly(libs.junit.platform.launcher)
}

plugins {
    alias(libs.plugins.java.gradle.plugin)
    `maven-publish`
}

dependencies {
    // Plugin implementation uses these modules internally; its Gradle DSL exposes no module types.
    implementation(project(":topplecat-core"))
    implementation(project(":topplecat-junit"))
    implementation(project(":topplecat-report"))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.htmlunit)
    testImplementation(libs.byte.buddy)
    testImplementation(gradleTestKit())
    testRuntimeOnly(libs.junit.platform.launcher)
}

val schemaRebuildTestRuntime by configurations.creating {
    isCanBeResolved = true
    isCanBeConsumed = false
}

dependencies {
    schemaRebuildTestRuntime("org.testcontainers:testcontainers-postgresql:2.0.5")
    schemaRebuildTestRuntime("org.postgresql:postgresql:42.7.14")
    schemaRebuildTestRuntime("org.liquibase:liquibase-core:5.0.4")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform {
        excludeTags("schema-rebuild")
    }
}

tasks.register<Test>("schemaRebuildTest") {
    group = "verification"
    description = "Runs opt-in PostgreSQL schema rebuild integration tests."
    val testSourceSet = sourceSets.getByName("test")
    testClassesDirs = testSourceSet.output.classesDirs
    classpath = testSourceSet.runtimeClasspath + schemaRebuildTestRuntime
    useJUnitPlatform {
        excludeTags.clear()
        includeTags("schema-rebuild")
    }
}

gradlePlugin {
    plugins {
        create("topplecat") {
            id = "io.github.samzhu.topplecat"
            implementationClass = "io.github.samzhu.topplecat.gradle.ToppleCatPlugin"
            displayName = "ToppleCat"
            description = "Delegation verification gate for Java/JUnit work."
            tags = listOf("verification", "junit", "testing", "ai", "java")
        }
    }
}

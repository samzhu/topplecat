plugins {
    alias(libs.plugins.java.gradle.plugin)
    `maven-publish`
}

val graphqlReaderSourceSet = sourceSets.create("graphqlReader") {
    java.srcDir("src/graphqlReader/java")
    compileClasspath += sourceSets.main.get().output
}

val springMvc = sourceSets.create("springMvc") {
    compileClasspath += files(tasks.compileJava.flatMap { it.destinationDirectory })
}

dependencies {
    compileOnly("org.pitest:pitest-entry:1.25.5")
    // Plugin implementation uses these modules internally; its Gradle DSL exposes no module types.
    implementation(project(":topplecat-core"))
    implementation(project(":topplecat-junit"))
    implementation(project(":topplecat-report"))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.htmlunit)
    testImplementation(libs.byte.buddy)
    testImplementation(gradleTestKit())
    testRuntimeOnly(libs.junit.platform.launcher)
    add(graphqlReaderSourceSet.compileOnlyConfigurationName, "com.graphql-java:graphql-java:26.1")
    add(springMvc.compileOnlyConfigurationName, project(":topplecat-junit"))
    add(springMvc.compileOnlyConfigurationName, "org.springframework:spring-test:7.1.0")
    add(springMvc.compileOnlyConfigurationName, "org.springframework:spring-webmvc:7.1.0")
}

val springMvcJar by tasks.registering(Jar::class) {
    archiveFileName.set("topplecat-spring-mvc.jar")
    destinationDirectory.set(layout.buildDirectory.dir("springMvc"))
    from(springMvc.output)
    from(tasks.compileJava.flatMap { it.destinationDirectory }) {
        include("io/github/samzhu/topplecat/gradle/MvcObservation*.class")
    }
}

tasks.processResources {
    from(springMvcJar) { into("io/github/samzhu/topplecat/gradle") }
}

tasks.named<Jar>("sourcesJar") {
    from(springMvc.allJava)
}

sourceSets.named("test") {
    runtimeClasspath += graphqlReaderSourceSet.output
}

val schemaRebuildTestRuntime by configurations.creating {
    isCanBeResolved = true
    isCanBeConsumed = false
}

val graphqlReader261TestRuntime by configurations.creating {
    isCanBeResolved = true
    isCanBeConsumed = false
}

val graphqlReaderAlternateTestRuntime by configurations.creating {
    isCanBeResolved = true
    isCanBeConsumed = false
}

dependencies {
    schemaRebuildTestRuntime("org.testcontainers:testcontainers-postgresql:2.0.5")
    schemaRebuildTestRuntime("org.postgresql:postgresql:42.7.14")
    schemaRebuildTestRuntime("org.liquibase:liquibase-core:5.0.4")
    graphqlReader261TestRuntime("com.graphql-java:graphql-java:26.1")
    graphqlReaderAlternateTestRuntime("com.graphql-java:graphql-java:22.3")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform {
        excludeTags("schema-rebuild")
    }
}

tasks.named<Test>("test") {
    inputs.files(graphqlReader261TestRuntime, graphqlReaderAlternateTestRuntime)
        .withPropertyName("isolatedGraphQlParserClasspath")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    doFirst {
        systemProperty("topplecat.graphqlReader261Classpath", graphqlReader261TestRuntime.asPath)
        systemProperty("topplecat.graphqlReaderAlternateClasspath", graphqlReaderAlternateTestRuntime.asPath)
    }
}

tasks.named("check") {
    dependsOn(graphqlReaderSourceSet.classesTaskName)
}

tasks.named<Jar>("jar") {
    from(graphqlReaderSourceSet.output)
}

tasks.named<org.gradle.plugin.devel.tasks.PluginUnderTestMetadata>("pluginUnderTestMetadata") {
    pluginClasspath.from(graphqlReaderSourceSet.output)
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

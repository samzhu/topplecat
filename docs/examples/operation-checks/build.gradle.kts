plugins {
    java
    id("io.github.samzhu.topplecat")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(25)
}

dependencies {
    testImplementation("io.github.samzhu.topplecat:topplecat-junit:0.6.0")
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.1")
    testImplementation("org.xerial:sqlite-jdbc:3.50.3.0")
    testImplementation("tools.jackson.core:jackson-databind:3.2.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.1")
}

tasks.test {
    useJUnitPlatform()
}

toppleCat {
    hiddenTests {
        enabled.set(false)
    }
    mutationTesting {
        enabled.set(false)
    }
}

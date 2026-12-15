# Install or upgrade a consumer

Use this reference to add the ToppleCat 0.5.0 development candidate plugin and
JUnit library to a Gradle project. Maven Central currently provides 0.4.0.
Build 0.5.0 locally with `./gradlew publishToMavenLocal` and add `mavenLocal()`
to both repository lists below. Run Gradle with JDK 25, use a Java 25
toolchain, and compile acceptance tests for Java 25.

## Install a new project

Create `settings.gradle` and `build.gradle` for Groovy DSL. Put Maven Local
before Maven Central in both repository lists so Gradle resolves the 0.5.0
development candidate built from this checkout.

**`settings.gradle`**

```groovy
pluginManagement {
    repositories {
        mavenLocal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenLocal()
        mavenCentral()
    }
}

rootProject.name = 'acceptance-consumer'
```

**`build.gradle`**

```groovy
plugins {
    id 'java'
    id 'io.github.samzhu.topplecat' version '0.5.0'
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

tasks.withType(JavaCompile).configureEach {
    options.release = 25
}

dependencies {
    testImplementation 'io.github.samzhu.topplecat:topplecat-junit:0.5.0'
    testImplementation 'org.junit.jupiter:junit-jupiter:6.1.1'
    testRuntimeOnly 'org.junit.platform:junit-platform-launcher:6.1.1'
}

tasks.named('test') {
    useJUnitPlatform()
}
```

Create `settings.gradle.kts` and `build.gradle.kts` for Kotlin DSL.

**`settings.gradle.kts`**

```kotlin
pluginManagement {
    repositories {
        mavenLocal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenLocal()
        mavenCentral()
    }
}

rootProject.name = "acceptance-consumer"
```

**`build.gradle.kts`**

```kotlin
plugins {
    java
    id("io.github.samzhu.topplecat") version "0.5.0"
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
    testImplementation("io.github.samzhu.topplecat:topplecat-junit:0.5.0")
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.1")
}

tasks.test {
    useJUnitPlatform()
}
```

For a new project, run Check and prepare the Spec Review:

```bash
./gradlew toppleCatCheck
./gradlew toppleCatReview
```

The Review index is `build/topplecat/reports/review/index.html`.

## Upgrade one module in a multi-module project

For example, add ToppleCat to `:identity-service` in a Spring Boot build. Keep
the existing repository mirrors, Spring Boot plugin versions, dependency
management, source sets, and test tasks. Resolve the locally built 0.5.0
candidate from Maven Local before Maven Central.

In the root `settings.gradle` or `settings.gradle.kts`, add Maven Local before
Maven Central in `pluginManagement.repositories` and
`dependencyResolutionManagement.repositories`. Keep the existing repository
entries and repository mode. Keep the root project name and module includes.

In the root build file, declare the ToppleCat plugin version with `apply false`
if the subproject convention does not already manage plugin versions.

**Groovy `build.gradle` addition at the root**

```groovy
plugins {
    id 'io.github.samzhu.topplecat' version '0.5.0' apply false
}
```

**Kotlin `build.gradle.kts` addition at the root**

```kotlin
plugins {
    id("io.github.samzhu.topplecat") version "0.5.0" apply false
}
```

Apply the plugin and add its dependencies only in `identity-service`. Keep the
module's existing Spring Boot, Java, dependency-management, and test
configuration. Keep its source sets and existing test dependencies.

**Groovy `identity-service/build.gradle` additions**

```groovy
plugins {
    id 'io.github.samzhu.topplecat'
}

dependencies {
    testImplementation 'io.github.samzhu.topplecat:topplecat-junit:0.5.0'
    testImplementation 'org.junit.jupiter:junit-jupiter:6.1.1'
    testRuntimeOnly 'org.junit.platform:junit-platform-launcher:6.1.1'
}
```

**Kotlin `identity-service/build.gradle.kts` additions**

```kotlin
plugins {
    id("io.github.samzhu.topplecat")
}

dependencies {
    testImplementation("io.github.samzhu.topplecat:topplecat-junit:0.5.0")
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.1")
}
```

If the service module does not already target Java 25, set its Java toolchain
to 25 and set `options.release` to 25. Keep any existing `tasks.test` block and
add `useJUnitPlatform()` to it if needed.

Run only the selected module's tasks. The reports live under that module's
`build` directory.

```bash
./gradlew :identity-service:test
./gradlew :identity-service:toppleCatCheck
./gradlew :identity-service:toppleCatReview --test-class example.IdentityAcceptanceTest
```

Open `identity-service/build/topplecat/reports/review/index.html`.

## Check the Gradle JVM and dependency resolution

Run these checks from the project root before debugging ToppleCat tasks.

```bash
./gradlew --version
./gradlew -q javaToolchains
./gradlew :identity-service:dependencies --configuration testRuntimeClasspath
```

The Gradle version output reports the daemon JVM. It must be JDK 25. The Java
toolchain report must show a Java 25 compiler. The compile task must use
`--release 25`.

Use the diagnostic that matches the failure:

| Symptom | Check |
| --- | --- |
| Gradle cannot find `io.github.samzhu.topplecat` as a plugin | Check `pluginManagement.repositories` in settings and confirm Maven Central or an approved mirror can reach the plugin marker. |
| Gradle finds the plugin but cannot resolve `topplecat-junit:0.5.0` | Check `dependencyResolutionManagement.repositories` and inspect the module's `testRuntimeClasspath`. |
| Contract compilation reports a missing compiler, wrong release, or unsupported class version | Check `./gradlew --version`, `javaToolchains`, the JDK 25 daemon, and the Java 25 toolchain and release target. |

## Install or update the project skill safely

Install the skill from the root of the Adopting Project. This command targets
Codex and writes a project-local copy.

```bash
npx --yes skills@latest add samzhu/topplecat --skill topplecat-acceptance --agent codex -y
```

Before an update, inspect local changes and make a copy of the installed skill
if it exists. Do not let an installer overwrite edits you have not saved.

```bash
git status --short -- .agents/skills/topplecat-acceptance skills-lock.json
skill_backup="$(mktemp -d "${TMPDIR:-/tmp}/topplecat-acceptance.XXXXXX")"
if test -d .agents/skills/topplecat-acceptance; then
    cp -R .agents/skills/topplecat-acceptance "$skill_backup/topplecat-acceptance"
fi
printf 'Saved skill copy: %s\n' "$skill_backup"
npx --yes skills@latest add samzhu/topplecat --skill topplecat-acceptance --agent codex -y
```

Review the installer output and the project diff. Compare the new skill with
the saved copy before merging local instructions. Check that `SKILL.md`
declares ToppleCat 0.5.0, then commit the skill and `skills-lock.json`
together. Start a new Codex session if the skill list does not refresh.

## Set up a framework contributor checkout

Framework contributors can publish local artifacts from the ToppleCat
contributor checkout. Run this command in that checkout, not in the Adopting
Project. Adopting Projects do not need this step.

```bash
./gradlew publishToMavenLocal
```

In a contributor-only consumer, add `mavenLocal()` to both plugin and
dependency repositories before Maven Central. Do not put `mavenLocal()` in a
published-consumer build or use it to prove Central resolution.

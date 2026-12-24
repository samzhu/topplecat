# Install or upgrade a consumer

Use this reference to add the ToppleCat 0.6.0 plugin and JUnit library to a
Gradle project. Add Maven Central to both repository lists below. Run Gradle
with JDK 25, use a Java 25 toolchain, and compile acceptance tests for Java 25.

Install the skill at the Git root. Locate the Gradle Wrapper and the settings
file that includes the acceptance module. Run Gradle there, using a module
prefix such as `:backend:toppleCatReview` only if that module is part of the
build. Some repositories put a separate build and wrapper inside `backend/`.

Keep the plugin, `topplecat-junit` and the project's skill at the same version.
The normal setup uses Maven Central or the team's mirror after publication.
For a pre-publication trial, follow the [source checkout instructions](#try-an-unpublished-topplecat-source-checkout)
and verify **both** resolved components. A successful trial does not prove
that Central has the artifacts.

## Install a new project

Create `settings.gradle` and `build.gradle` for Groovy DSL. Use Maven Central
for plugin and dependency resolution.

**`settings.gradle`**

```groovy
pluginManagement {
    repositories {
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = 'acceptance-consumer'
```

**`build.gradle`**

```groovy
plugins {
    id 'java'
    id 'io.github.samzhu.topplecat' version '0.6.0'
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
    testImplementation 'io.github.samzhu.topplecat:topplecat-junit:0.6.0'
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
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "acceptance-consumer"
```

**`build.gradle.kts`**

```kotlin
plugins {
    java
    id("io.github.samzhu.topplecat") version "0.6.0"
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
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.1")
}

tasks.test {
    useJUnitPlatform()
}
```

### Preview a first case

Check and Review need a public Java Acceptance Method and at least one
matching JSON or YAML row under `src/test/resources/topplecat/cases/`.
If you have already written them, skip Init and run Check and Review directly.

To preview a sample in an **empty, private module**, run these commands from
the Gradle build root.

```bash
./gradlew toppleCatInit
./gradlew toppleCatCheck
./gradlew toppleCatReview
```

Open `build/topplecat/reports/review/index.html`. Select `OrderAcceptanceTest`
to read `AC-EXAMPLE-ORDER`. The sample compares an input with a fixed expected
value. Replace it with a test of real behavior before sealing a delivery.

Init adds missing example files, including a reviewer-only case. It leaves
existing files and `.gitignore` unchanged. Keep reviewer material out of the
public handoff and its Git history.

## Upgrade one module in a multi-module project

For a sealed project the Reviewer runs `./gradlew toppleCatRestore` with
the installed version in the same protected checkout and backs up reviewer
sources privately. Update the plugin, JUnit library and project skill together.
Run `./gradlew toppleCatCheck` and `./gradlew toppleCatReview` again. Inspect
the complete contract, policy and referenced query files before an authorized
`./gradlew toppleCatReseal`. Use `./gradlew toppleCatSeal` for the first seal.
Never replace a seal to dismiss a failed verification.

For example, add ToppleCat to `:identity-service` in a Spring Boot build. Keep
the existing repository mirrors, Spring Boot plugin versions, dependency
management, source sets, and test tasks. Resolve ToppleCat 0.6.0 from Maven
Central.

In the root `settings.gradle` or `settings.gradle.kts`, add Maven Central to
`pluginManagement.repositories` and
`dependencyResolutionManagement.repositories`. Keep the existing repository
entries and repository mode. Keep the root project name and module includes.

In the root build file, declare the ToppleCat plugin version with `apply false`
if the subproject convention does not already manage plugin versions.

**Groovy `build.gradle` addition at the root**

```groovy
plugins {
    id 'io.github.samzhu.topplecat' version '0.6.0' apply false
}
```

**Kotlin `build.gradle.kts` addition at the root**

```kotlin
plugins {
    id("io.github.samzhu.topplecat") version "0.6.0" apply false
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
    testImplementation 'io.github.samzhu.topplecat:topplecat-junit:0.6.0'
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
    testImplementation("io.github.samzhu.topplecat:topplecat-junit:0.6.0")
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.1")
}
```

If the service module does not already target Java 25, set its Java toolchain
to 25 and set `options.release` to 25. Keep any existing `tasks.test` block and
add `useJUnitPlatform()` to it if needed.

Run only the selected module's tasks once it has public tests and case rows.
The reports live under that module's `build` directory.

```bash
./gradlew :identity-service:test
./gradlew :identity-service:toppleCatCheck
./gradlew :identity-service:toppleCatReview
```

Open `identity-service/build/topplecat/reports/review/index.html`.
To narrow Review, append `--test-class` and the fully qualified name of a
class that declares an Acceptance Method in the selected module.

## Check the Gradle JVM and dependency resolution

Run these checks from the Gradle build root. Omit `:identity-service:` for a
single-module build.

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
| Gradle finds the plugin but cannot resolve `topplecat-junit:0.6.0` | Check `dependencyResolutionManagement.repositories` and inspect the module's `testRuntimeClasspath`. |
| Contract compilation reports a missing compiler, wrong release, or unsupported class version | Check `./gradlew --version`, `javaToolchains`, the JDK 25 daemon, and the Java 25 toolchain and release target. |

## Try an unpublished ToppleCat source checkout

Use a local composite build only when you need to try a ToppleCat source
checkout. Put the adopting project beside the checkout:

```text
workspace/
  topplecat/
  acceptance-consumer/
```

In `acceptance-consumer/settings.gradle.kts`, keep the existing repositories,
repository mode, project name, and module includes. Add the included build to
`pluginManagement` before its repositories, then add the JUnit substitution:

```kotlin
pluginManagement {
    includeBuild("../topplecat")
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

includeBuild("../topplecat") {
    dependencySubstitution {
        substitute(module("io.github.samzhu.topplecat:topplecat-junit"))
            .using(project(":topplecat-junit"))
    }
}

rootProject.name = "acceptance-consumer"
```

Keep the existing plugin declaration and `testImplementation` coordinate for
`topplecat-junit:0.6.0`. The composite substitutes both with the included
source projects. Do not add API-description settings or dependencies. The
same settings pattern appears in the repository's API description example.

Run `help` from the adopting project root with its wrapper and `--info`:

```bash
./gradlew help --info
```

Successful plugin resolution includes lines like these:

```text
> Configure project :topplecat:topplecat-gradle-plugin
Registering project ':topplecat:topplecat-gradle-plugin' in composite build. Will substitute for module 'io.github.samzhu.topplecat:topplecat-gradle-plugin'.
Resolved plugin [id: 'io.github.samzhu.topplecat', version: '0.6.0']
```

Check JUnit separately with `dependencyInsight`:

```bash
./gradlew dependencyInsight \
    --configuration testRuntimeClasspath \
    --dependency io.github.samzhu.topplecat:topplecat-junit
```

The selected component must be `project :topplecat:topplecat-junit (by composite build)`.
With Maven resolution, the report instead selects the published module
coordinate. A version string alone does not identify the source. This local
trial does not establish what Maven Central or another repository publishes.
Ordinary adopters should use the Maven Central setup above and do not need a
composite build.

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
declares ToppleCat 0.6.0, then commit the skill and `skills-lock.json`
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

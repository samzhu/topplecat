#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
work="${CENTRAL_CONSUMER_WORKDIR:-$(mktemp -d "${TMPDIR:-/tmp}/topplecat-central-consumer.XXXXXX")}"
mkdir -p "$work"
keep="${KEEP_CENTRAL_CONSUMER_WORK:-false}"
cleanup() {
  local status=$?
  if [[ "$keep" == true ]]; then
    printf 'Consumer proof files retained at %s\n' "$work"
  else
    rm -rf "$work"
  fi
  exit "$status"
}
trap cleanup EXIT

python3 - "$root" "$work" <<'PY'
from pathlib import Path
import os
import re
import shutil
import subprocess
import sys

root = Path(sys.argv[1])
work = Path(sys.argv[2])
doc = (root / ".agents/skills/topplecat-acceptance/references/setup.md").read_text()
skill = (root / ".agents/skills/topplecat-acceptance/SKILL.md").read_text()
version = re.search(r'^  topplecat-version: "(\d+\.\d+\.\d+)"$', skill, re.M)
if not version:
    raise SystemExit("Missing ToppleCat version in the project skill")
release = version[1]
fixture = root / "scripts/fixtures/central-consumer"
wrapper = root / "samples/junit-cart-orders"


def snippet(label, language):
    marker = f"**{label}**"
    start = doc.find(marker)
    if start < 0:
        raise SystemExit(f"Missing documented snippet label: {label}")
    match = re.search(r"```([^\n]*)\n(.*?)\n```", doc[start + len(marker):], re.S)
    if not match or match.group(1).strip() != language:
        raise SystemExit(f"Missing {language} code block after {label}")
    return match.group(2) + "\n"


groovy_settings = snippet("`settings.gradle`", "groovy")
kotlin_settings = snippet("`settings.gradle.kts`", "kotlin")
groovy_build = snippet("`build.gradle`", "groovy")
kotlin_build = snippet("`build.gradle.kts`", "kotlin")
groovy_root = snippet("Groovy `build.gradle` addition at the root", "groovy")
kotlin_root = snippet("Kotlin `build.gradle.kts` addition at the root", "kotlin")
groovy_module = snippet("Groovy `identity-service/build.gradle` additions", "groovy")
kotlin_module = snippet("Kotlin `identity-service/build.gradle.kts` additions", "kotlin")


def assert_central_only(project):
    configs = [p for p in project.rglob("*.gradle*") if p.is_file()]
    text = "\n".join(p.read_text() for p in configs)
    for forbidden in ("mavenLocal()", "includeBuild(", "includeBuild '", "files("):
        if forbidden in text:
            raise SystemExit(f"Consumer proof config contains forbidden source {forbidden!r}")


def seed(project, existing_test=False):
    shutil.copy2(wrapper / "gradlew", project / "gradlew")
    shutil.copytree(wrapper / "gradle/wrapper", project / "gradle/wrapper")
    os.chmod(project / "gradlew", 0o755)
    (project / "src/main/java/example").mkdir(parents=True)
    (project / "src/test/java/example").mkdir(parents=True)
    (project / "src/test/resources/topplecat/cases").mkdir(parents=True)
    shutil.copy2(fixture / "src/main/java/example/ExistingService.java", project / "src/main/java/example/ExistingService.java")
    shutil.copy2(fixture / "src/test/java/example/SmokeAcceptanceTest.java", project / "src/test/java/example/SmokeAcceptanceTest.java")
    shutil.copy2(fixture / "src/test/resources/topplecat/cases/smoke.json", project / "src/test/resources/topplecat/cases/smoke.json")
    existing_path = fixture / "src/test/java/example/ExistingTest.java"
    if existing_test:
        target = project / "src/legacyTest/java/example/ExistingTest.java"
        target.parent.mkdir(parents=True)
    else:
        target = project / "src/test/java/example/ExistingTest.java"
    shutil.copy2(existing_path, target)


def run(project, user_home, args, java_home=None, expected=None):
    env = os.environ.copy()
    env["GRADLE_USER_HOME"] = str(user_home)
    if java_home:
        env["JAVA_HOME"] = str(java_home)
        env["PATH"] = f"{java_home / 'bin'}:{env.get('PATH', '')}"
    cmd = ["./gradlew", "--no-daemon", "--console=plain", *args]
    print(f"\n$ (cd {project} && GRADLE_USER_HOME={user_home} {' '.join(args)})", flush=True)
    result = subprocess.run(cmd, cwd=project, env=env, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    print(result.stdout, end="" if result.stdout.endswith("\n") else "\n", flush=True)
    if expected is None and result.returncode:
        raise SystemExit(f"Command failed ({result.returncode}): {' '.join(args)}")
    if expected is not None:
        if result.returncode == 0 or expected not in result.stdout:
            raise SystemExit(f"Expected failure marker {expected!r}; exit={result.returncode}")
        print(f"Observed expected diagnostic: {expected}", flush=True)
    return result.stdout


def show_upgrade_diff(before, after, label):
    print(f"\n== {label} upgrade diff ==", flush=True)
    result = subprocess.run(["diff", "-u", str(before), str(after)], text=True, stdout=subprocess.PIPE)
    print(result.stdout, end="", flush=True)


def gradle_java_home_candidates():
    candidates = []
    for parent in (Path.home() / ".sdkman/candidates/java", Path("/usr/lib/jvm")):
        if parent.is_dir():
            candidates.extend(p for p in parent.iterdir() if p.is_dir())
    current = Path(os.environ.get("JAVA_HOME", shutil.which("java") or "")).resolve()
    candidates = [p for p in candidates if p != current and (p / "bin/java").exists()]
    for path in candidates:
        version = subprocess.run([str(path / "bin/java"), "-version"], text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT).stdout
        if re.search(r'version "(?:1\.)?(?:17|21|24)(?:[.+-]|\")', version):
            return path
    return None


def prepare_fresh(language, settings, build):
    project = work / f"{language}-fresh"
    shutil.rmtree(project, ignore_errors=True)
    project.mkdir()
    seed(project)
    (project / ("settings.gradle" if language == "groovy" else "settings.gradle.kts")).write_text(settings)
    (project / ("build.gradle" if language == "groovy" else "build.gradle.kts")).write_text(build)
    assert_central_only(project)
    config_files = [
        project / ("settings.gradle" if language == "groovy" else "settings.gradle.kts"),
        project / ("build.gradle" if language == "groovy" else "build.gradle.kts"),
    ]
    before_repeat = [path.read_bytes() for path in config_files]
    config_files[0].write_text(settings)
    config_files[1].write_text(build)
    if before_repeat != [path.read_bytes() for path in config_files]:
        raise SystemExit(f"Repeating the {language} setup changed consumer configuration")
    print(f"Repeated {language} setup left consumer configuration unchanged.", flush=True)
    return project


def merge_plugin_line(existing, addition, language):
    pattern = r"plugins\s*\{(.*?)\n\}"
    match = re.search(pattern, existing, re.S)
    add = re.search(pattern, addition, re.S)
    if not match or not add:
        raise SystemExit("Could not merge the documented plugin addition into the existing module")
    indent = re.search(r"\n([ \t]*)\S", match.group(1)).group(1)
    plugin_lines = [line.strip() for line in add.group(1).splitlines() if line.strip()]
    return existing[:match.end(1)] + "\n" + "\n".join(indent + line for line in plugin_lines) + existing[match.end(1):]


def prepare_upgrade(language, settings, root_addition, module_addition):
    project = work / f"{language}-upgrade"
    shutil.rmtree(project, ignore_errors=True)
    service = project / "identity-service"
    service.mkdir(parents=True)
    seed(service, existing_test=True)
    (service / "gradlew").unlink()
    shutil.rmtree(service / "gradle")
    shutil.copy2(wrapper / "gradlew", project / "gradlew")
    shutil.copytree(wrapper / "gradle/wrapper", project / "gradle/wrapper")
    os.chmod(project / "gradlew", 0o755)
    settings_name = "settings.gradle" if language == "groovy" else "settings.gradle.kts"
    build_name = "build.gradle" if language == "groovy" else "build.gradle.kts"
    settings_text = settings.replace("rootProject.name = 'acceptance-consumer'", "rootProject.name = 'identity-suite'\ninclude 'identity-service'")
    settings_text = settings_text.replace('rootProject.name = "acceptance-consumer"', 'rootProject.name = "identity-suite"\ninclude("identity-service")')
    (project / settings_name).write_text(settings_text)
    root_after = project / build_name
    root_before = work / f"{language}-upgrade-root-before{'.gradle.kts' if language == 'kotlin' else '.gradle'}"
    root_before.write_text("")
    root_after.write_text(root_addition)
    module_before = work / f"{language}-upgrade-module-before{'.gradle.kts' if language == 'kotlin' else '.gradle'}"
    if language == "groovy":
        base = """plugins {
    id 'java'
}

java {
    toolchain { languageVersion = JavaLanguageVersion.of(25) }
}

tasks.withType(JavaCompile).configureEach { options.release = 25 }

sourceSets { test { java.srcDir 'src/legacyTest/java' } }

dependencies {
    testImplementation 'org.junit.jupiter:junit-jupiter:6.1.1'
    testRuntimeOnly 'org.junit.platform:junit-platform-launcher:6.1.1'
}

tasks.test { useJUnitPlatform() }
"""
    else:
        base = """plugins {
    java
}

java {
    toolchain { languageVersion.set(JavaLanguageVersion.of(25)) }
}

tasks.withType<JavaCompile>().configureEach { options.release.set(25) }

sourceSets { test { java.srcDir("src/legacyTest/java") } }

dependencies {
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.1")
}

tasks.test { useJUnitPlatform() }
"""
    module_before.write_text(base)
    final = merge_plugin_line(base, module_addition, language)
    dep_match = re.search(r"dependencies\s*\{.*?\n\}", module_addition, re.S)
    if not dep_match:
        raise SystemExit("Could not find the documented dependency addition")
    module_after = service / build_name
    module_after.write_text(final + "\n" + dep_match.group(0) + "\n")
    assert_central_only(project)
    config_files = [project / settings_name, root_after, module_after]
    before_repeat = [path.read_bytes() for path in config_files]
    (project / settings_name).write_text(settings_text)
    root_after.write_text(root_addition)
    module_after.write_text(final + "\n" + dep_match.group(0) + "\n")
    if before_repeat != [path.read_bytes() for path in config_files]:
        raise SystemExit(f"Repeating the {language} setup changed consumer configuration")
    print(f"Repeated {language} setup left consumer configuration unchanged.", flush=True)
    show_upgrade_diff(root_before, root_after, f"{language} root")
    show_upgrade_diff(module_before, module_after, f"{language} :identity-service")
    return project, service


print(f"Central-only consumer proof for ToppleCat {release}", flush=True)
print("No mavenLocal(), dependency substitution, or framework build is used.", flush=True)
print(f"Temporary workspace: {work}", flush=True)
java_executable = Path(shutil.which("java") or "").resolve()
java_home = Path(os.environ["JAVA_HOME"]).resolve() if os.environ.get("JAVA_HOME") else java_executable.parent.parent
if not (java_home / "bin/java").exists():
    raise SystemExit("Set JAVA_HOME to a full JDK 25 before running this proof")
java_version = subprocess.run([str(java_home / "bin/java"), "-version"], text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT).stdout
if not re.search(r'version "25(?:[.+-]|\")', java_version):
    raise SystemExit(f"This proof requires JDK 25; JAVA_HOME is {java_home}:\n{java_version}")
print(f"JAVA_HOME: {java_home}", flush=True)

for language, settings, build in (("groovy", groovy_settings, groovy_build), ("kotlin", kotlin_settings, kotlin_build)):
    project = prepare_fresh(language, settings, build)
    user_home = work / f"gradle-home-{language}"
    version_output = run(project, user_home, ["--version"], java_home)
    if "Gradle 9.1.0" not in version_output or "25." not in version_output:
        raise SystemExit("Consumer wrapper or Gradle JVM did not match the documented versions")
    run(project, user_home, ["javaToolchains"], java_home)
    run(project, user_home, ["test"], java_home)
    existing_test = project / "build/test-results/test/TEST-example.ExistingTest.xml"
    if not existing_test.is_file():
        raise SystemExit(f"Fresh {language} project did not run its ordinary JUnit test")
    run(project, user_home, ["toppleCatCheck"], java_home)
    run(project, user_home, ["toppleCatReview"], java_home)
    deps = run(project, user_home, ["dependencies", "--configuration", "testRuntimeClasspath"], java_home)
    for artifact in (f"topplecat-junit:{release}", "junit-jupiter:6.1.1", "junit-platform-launcher:6.1.1"):
        if artifact not in deps:
            raise SystemExit(f"Published consumer did not resolve {artifact}")
    print(f"Review index: {project}/build/topplecat/reports/review/index.html", flush=True)

for language, settings, root_addition, module_addition in (("groovy", groovy_settings, groovy_root, groovy_module), ("kotlin", kotlin_settings, kotlin_root, kotlin_module)):
    project, service = prepare_upgrade(language, settings, root_addition, module_addition)
    user_home = work / f"gradle-home-{language}"
    run(project, user_home, ["--version"], java_home)
    run(project, user_home, [":identity-service:test"], java_home)
    existing_test = service / "build/test-results/test/TEST-example.ExistingTest.xml"
    if not existing_test.is_file():
        raise SystemExit(f"{language} upgrade dropped the existing module test")
    run(project, user_home, [":identity-service:toppleCatCheck"], java_home)
    run(project, user_home, [":identity-service:toppleCatReview"], java_home)
    deps = run(project, user_home, [":identity-service:dependencies", "--configuration", "testRuntimeClasspath"], java_home)
    if f"topplecat-junit:{release}" not in deps:
        raise SystemExit(f"{language} upgrade did not resolve published topplecat-junit {release}")
    print(f"Existing-test source: {service}/src/legacyTest/java/example/ExistingTest.java", flush=True)
    print(f"Review index: {service}/build/topplecat/reports/review/index.html", flush=True)

groovy_project = work / "groovy-fresh"
groovy_settings_file = groovy_project / "settings.gradle"
good_settings = groovy_settings_file.read_text()
unavailable_repo = work / "no-plugin-repository"
unavailable_repo.mkdir(exist_ok=True)
missing_plugin = good_settings.replace("mavenCentral()", f"maven {{ url = uri('{unavailable_repo}') }}", 1)
groovy_settings_file.write_text(missing_plugin)
negative_plugin_home = work / "gradle-home-plugin-negative"
distribution_cache = work / "gradle-home-groovy/wrapper/dists"
if distribution_cache.is_dir():
    shutil.copytree(distribution_cache, negative_plugin_home / "wrapper/dists", dirs_exist_ok=True)
run(groovy_project, negative_plugin_home, ["help"], java_home, f"Plugin [id: 'io.github.samzhu.topplecat', version: '{release}'] was not found")
groovy_settings_file.write_text(good_settings)

dep_settings_file = groovy_project / "settings.gradle"
dep_settings_file.write_text(re.sub(r"dependencyResolutionManagement\s*\{.*?\n\}", "dependencyResolutionManagement { repositories { } }", good_settings, flags=re.S))
run(groovy_project, work / "gradle-home-groovy", ["compileTestJava"], java_home, "no repositories are defined.")
dep_settings_file.write_text(good_settings)

wrong_java = gradle_java_home_candidates()
if wrong_java:
    wrong_version = run(groovy_project, work / "gradle-home-groovy", ["--version"], wrong_java)
    if "21." not in wrong_version and "24." not in wrong_version and "17." not in wrong_version:
        raise SystemExit(f"Wrong-JVM diagnostic fixture is not using an older JDK: {wrong_java}")
    run(groovy_project, work / "gradle-home-groovy", ["toppleCatCheck"], wrong_java, "Dependency requires at least JVM runtime version 25")
else:
    print("SKIP wrong-daemon-JVM negative run: no JDK 17, 21, or 24 is installed.", flush=True)

print("\nCentral-only consumer proof PASS: both DSLs installed from Maven Central, existing tests passed after module upgrades, and Check and Review completed.", flush=True)
PY

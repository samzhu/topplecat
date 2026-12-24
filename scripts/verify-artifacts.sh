#!/usr/bin/env bash
# Verifies the bytecode and Gradle metadata of every published ToppleCat module.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

TOPPLECAT_RELEASE_ROOT="$root" python3 - <<'PY'
import io
import json
import os
import pathlib
import struct
import zipfile

root = pathlib.Path(os.environ["TOPPLECAT_RELEASE_ROOT"])
modules = ("topplecat-core", "topplecat-junit", "topplecat-report", "topplecat-gradle-plugin")
expected_major = 69
class_count = 0

bridge_path = "io/github/samzhu/topplecat/gradle/topplecat-spring-mvc.jar"
listener_name = "io.github.samzhu.topplecat.gradle.SpringMvcListener"
factories = "META-INF/spring.factories"
bridge_found = False
reader_classes = {
    "io/github/samzhu/topplecat/junit/ToppleGraphQl.class",
    "io/github/samzhu/topplecat/junit/internal/GraphQlTestResources.class",
}


def scan_classes(archive, jar):
    global class_count
    for entry in archive.infolist():
        if not entry.filename.endswith(".class"):
            continue
        class_count += 1
        data = archive.read(entry)
        if len(data) < 8 or data[:4] != b"\xca\xfe\xba\xbe":
            raise SystemExit(
                f"Release gate failed: malformed class file {entry.filename} in {jar}"
            )
        minor, major = struct.unpack(">HH", data[4:8])
        if major != expected_major:
            raise SystemExit(
                f"Release gate failed: {jar}!{entry.filename} uses class-file "
                f"major {major}, expected {expected_major} (minor {minor})"
            )
        if minor == 0xFFFF:
            raise SystemExit(
                f"Release gate failed: preview class file {entry.filename} in {jar}"
            )

for module in modules:
    jars = sorted((root / module / "build" / "libs").glob("*.jar"))
    if not jars:
        raise SystemExit(f"Release gate failed: no published JARs found for {module}")
    for jar in jars:
        with zipfile.ZipFile(jar) as archive:
            scan_classes(archive, jar)
            if module == "topplecat-junit":
                reader_classes.difference_update(archive.namelist())
            if factories in archive.namelist():
                raise SystemExit(f"Release gate failed: {jar} would register a global Spring listener")
            if bridge_path in archive.namelist():
                if module != "topplecat-gradle-plugin" or bridge_found:
                    raise SystemExit(f"Release gate failed: misplaced Spring MVC listener in {jar}")
                with zipfile.ZipFile(io.BytesIO(archive.read(bridge_path))) as bridge:
                    scan_classes(bridge, f"{jar}!{bridge_path}")
                    provider = f"org.springframework.test.context.TestExecutionListener={listener_name}"
                    if (listener_name.replace(".", "/") + ".class" not in bridge.namelist()
                            or bridge.read(factories).decode().strip() != provider):
                        raise SystemExit(f"Release gate failed: missing Spring MVC listener in {jar}")
                bridge_found = True

if reader_classes:
    raise SystemExit(f"Release gate failed: JUnit artifact lacks {sorted(reader_classes)}")

if not bridge_found:
    raise SystemExit("Release gate failed: the plugin is missing its isolated Spring MVC listener")

metadata = sorted(root.glob("topplecat-*/build/publications/*/module.json"))
if len(metadata) != len(modules):
    raise SystemExit(
        f"Release gate failed: expected {len(modules)} Gradle module metadata files, "
        f"found {len(metadata)}"
    )
for path in metadata:
    document = json.loads(path.read_text())
    for variant in document.get("variants", []):
        attributes = variant.get("attributes", {})
        if attributes.get("org.gradle.libraryelements") == "jar" and attributes.get(
            "org.gradle.usage"
        ) in {"java-api", "java-runtime"}:
            for dependency in variant.get("dependencies", []):
                group = dependency.get("group", "")
                if group.startswith(("org.springframework", "org.springdoc", "io.swagger", "ch.qos.logback")):
                    raise SystemExit(f"Release gate failed: {path} exports {group} to consumers")
            actual = attributes.get("org.gradle.jvm.version")
            if actual != 25:
                raise SystemExit(
                    f"Release gate failed: {path} variant {variant.get('name')} advertises "
                    f"JVM {actual}, expected 25"
                )

if class_count == 0:
    raise SystemExit("Release gate failed: no ToppleCat class files were scanned")
print(
    f"Release verification: scanned {class_count} ToppleCat class files; "
    "all use Java 25 major version 69 with no preview flag and publication metadata agrees."
)
PY

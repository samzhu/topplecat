#!/usr/bin/env python3
"""Check the acceptance skill and its authored synthetic handoffs.

The fixture represents a human-provided draft and its prepared Java contract.
This source-level check neither runs the agent nor predicts runtime results.
"""

from __future__ import annotations

import json
import re
from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
PACKAGE = ROOT / ".agents/skills/topplecat-acceptance"
FIXTURE = ROOT / "scripts/fixtures/topplecat-acceptance-skill/project"
BINDING = re.compile(r'@ToppleAcceptanceTest\("(AC-[A-Z0-9-]+)"\).*?void\s+(\w+)\s*\(', re.S)
CLASS_NAME = re.compile(r"\bclass\s+(\w+)")


def read(path):
    return path.read_text(encoding="utf-8")


def data(path):
    return json.loads(read(FIXTURE / path))


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def inspect_skill_links():
    # Installed skills must work without a checkout of the framework.
    for source in PACKAGE.rglob("*.md"):
        for link in re.findall(r"\[[^\]]+\]\(([^)]+)\)", read(source)):
            if link.startswith(("https://", "http://")):
                continue
            path, _, anchor = link.partition("#")
            target = (source.parent / path).resolve() if path else source
            require(target.is_relative_to(PACKAGE) and target.is_file(),
                    f"{source.name}: missing standalone reference {link}")
            if anchor:
                headings = re.findall(r"^#+ (.+)$", read(target), re.M)
                anchors = {re.sub(r"[^\w -]", "", h.lower()).replace(" ", "-") for h in headings}
                require(anchor in anchors, f"{source.name}: missing heading {link}")


def inspect_authoring_example():
    guide = read(PACKAGE / "references/authoring.md")
    example = guide.partition("## Complete checkout example")[2].partition("## Typed case rows")[0]
    java = example.partition("```java\n")[2].partition("\n```")[0]
    rows = example.partition("```yaml\n")[2].partition("\n```")[0]
    bindings = BINDING.findall(java)
    require(bindings and [ac for ac, _ in bindings] == re.findall(r"^  acId: (\S+)", rows, re.M),
            "checkout example must bind the Java AC to its YAML row")
    for _, method in bindings:
        require("{@link #" + method + "}" in java, "checkout method link is missing or stale")
    require("///" in java and "<pre>" not in java and "<table" not in java,
            "show Markdown Javadoc in the checkout example")
    for key in re.findall(r'c\.(?:input|verify)\("([^"]+)"', java):
        require(f"    {key}:" in rows, f"checkout case has no {key} field")
    for annotation in ("@SpecTable(", "@SpecColumn(", "@SpecConstraint("):
        require(annotation in guide, f"missing structured example for {annotation}")


def inspect_package():
    expected = {
        "SKILL.md",
        "agents/openai.yaml",
        "references/authoring.md",
        "references/java-api.md",
        "references/reports.md",
        "references/schema-capture.md",
        "references/safeguards.md",
        "references/setup.md",
    }
    actual = {path.relative_to(PACKAGE).as_posix() for path in PACKAGE.rglob("*") if path.is_file()}
    require(actual == expected, "unexpected acceptance skill package contents")

    package_text = "\n".join(read(PACKAGE / path) for path in expected)
    require("--spec" not in package_text, "a Gradle command still selects Markdown")
    require("topplecat:acceptance:" not in package_text, "the skill still describes Markdown markers")
    require("Stage sentences" not in package_text, "use the formal Step sentences term")

    skill = read(PACKAGE / "SKILL.md")
    require("./gradlew toppleCat" not in skill, "the core skill must leave task execution to the workflow")
    require(len(skill.splitlines()) <= 120 and len(skill.split()) <= 800, "skill exceeds disclosure limits")
    for phrase in ("spec.md", "existing AC IDs", "whole-contract branch", "Never read or translate .feature files"):
        require(phrase in skill, f"the instruction source is missing {phrase}")

    report = read(PACKAGE / "references/reports.md")
    commands = {line.strip() for line in report.splitlines() if line.startswith("./gradlew")}
    expected_commands = {
        "./gradlew toppleCatCheck",
        "./gradlew toppleCatSeal",
        "./gradlew toppleCatReview --test-class example.CheckoutAcceptanceTest",
        "./gradlew toppleCatVerify --test-class example.CheckoutAcceptanceTest",
        "./gradlew toppleCatVerify --ac AC-CHECKOUT-001 --ac AC-CHECKOUT-002",
    }
    require(expected_commands <= commands, "class or direct-AC command is missing")
    require("whole-contract handoff, use the same commands without class" in report,
            "whole-contract handoff is missing")
    failure = " ".join(report.split())
    require("Leave commands, scope, narratives, and both handoffs empty." in failure,
            "invalid selections must not emit handoff material")

    version = re.search(r'^  topplecat-version: "([0-9]+\.[0-9]+\.[0-9]+)"$', read(PACKAGE / "SKILL.md"), re.M)
    require(version, "missing skill release version")
    setup = read(PACKAGE / "references/setup.md")
    consumer_setup = setup.split("## Try an unpublished ToppleCat source checkout", 1)[0]
    starter = consumer_setup.split("## Upgrade one module", 1)[0]
    commands = re.findall(r"^\./gradlew (\w+)$", starter, re.M)
    require(commands == ["toppleCatInit", "toppleCatCheck", "toppleCatReview"],
            "the empty-module preview must initialize a sample before Check and Review")
    require("mavenLocal()" not in consumer_setup,
            "normal consumer setup must not resolve artifacts from Maven Local")
    for language in ("groovy", "kotlin"):
        settings = re.search(rf"```{language}\n(pluginManagement .*?)\n```", consumer_setup, re.S)
        require(settings and settings[1].count("mavenCentral()") == 2,
                f"{language} settings must use Maven Central for the plugin and JUnit")
    for required in (
        "## Install a new project",
        "## Upgrade one module in a multi-module project",
        "## Check the Gradle JVM and dependency resolution",
        "## Install or update the project skill safely",
        "## Set up a framework contributor checkout",
        f"id 'io.github.samzhu.topplecat' version '{version[1]}'",
        f'id("io.github.samzhu.topplecat") version "{version[1]}"',
        f"topplecat-junit:{version[1]}",
        "mavenLocal()",
        "skills-lock.json",
    ):
        require(required in setup, f"consumer setup reference is missing {required}")


def inspect_public(handoff, bindings, public_rows, yaml):
    require(list(bindings) == handoff["acceptanceConditionIds"], "Java AC bindings differ from handoff")
    require(list(bindings.values()) == handoff["acceptanceMethods"], "Java method names differ from handoff")
    require([row["caseId"] for row in public_rows] == handoff["publicRows"],
            "public rows differ from handoff")
    for row in public_rows:
        pattern = rf'caseId:\s*{re.escape(row["caseId"])}\s+acId:\s*{re.escape(row["acId"])}'
        require(re.search(pattern, yaml), f'YAML is missing {row["caseId"]}')


def inspect_handoffs():
    main_source = read(FIXTURE / "src/test/java/example/CheckoutAcceptanceTest.java")
    other_source = read(FIXTURE / "src/test/java/example/LegacyAcceptance.java")
    require(CLASS_NAME.search(main_source).group(1) == "CheckoutAcceptanceTest", "missing Java selector")
    class_bindings = dict(BINDING.findall(main_source))
    other_bindings = dict(BINDING.findall(other_source))
    require(class_bindings and other_bindings and not class_bindings.keys() & other_bindings.keys(),
            "the selected and neighboring class need independent ACs")

    drafts = "\n".join(read(FIXTURE / "specs" / name) for name in ("checkout.md", "payment.md"))
    draft_ids = re.findall(r"Approved ID: `(AC-[A-Z0-9-]+)`", drafts)
    require(draft_ids == list(class_bindings), "authoring did not retain the approved draft IDs")
    require("<!-- topplecat:acceptance" not in drafts, "the supplied draft should not require markers")
    require("Rules for checkout discounts, receipts, and payment confirmation." in main_source,
            "missing feature Javadoc in the authored class")

    public_rows = data("src/test/resources/topplecat/cases/checkout-public.json")
    reviewer_rows = data("src/hiddenTest/resources/topplecat/cases/checkout-reviewer.json")
    yaml = read(FIXTURE / "src/test/resources/topplecat/cases/checkout.yml")
    for prefix, bindings in (("", class_bindings), ("whole-", class_bindings | other_bindings)):
        public = data(f"contract/{prefix}public-handoff.json")
        reviewer = data(f"contract/{prefix}reviewer-handoff.json")
        inspect_public(public, bindings, [row for row in public_rows if row["acId"] in bindings], yaml)
        expected_reviewer_ids = [row["caseId"] for row in reviewer_rows if row["acId"] in bindings]
        require(reviewer["reviewerRows"] == expected_reviewer_ids, "reviewer row selection differs")
        serialized_public = json.dumps(public)
        for private in (*expected_reviewer_ids, reviewer["source"], reviewer["reviewerOnlyValue"]):
            require(private not in serialized_public, "reviewer material leaked into the public handoff")

    whole_ids = data("contract/whole-contract.json")["boundAcceptanceConditionIds"]
    require(whole_ids == list(class_bindings | other_bindings), "whole scope dropped a class")


def main():
    try:
        inspect_package()
        inspect_skill_links()
        inspect_authoring_example()
        inspect_handoffs()
    except (OSError, KeyError, ValueError) as error:
        print(f"acceptance skill deterministic validation failed: {error}")
        return 1
    print("acceptance skill deterministic package and Java handoff checks: PASS")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

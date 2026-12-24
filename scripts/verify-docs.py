#!/usr/bin/env python3
"""Checks tracked public Markdown links and release-facing documentation boundaries."""

from __future__ import annotations

import re
import subprocess
import sys
from pathlib import Path
from urllib.parse import unquote


ROOT = Path(__file__).resolve().parent.parent
CURRENT_RELEASE_VERSION = "0.6.0"
PRIVATE_SECTIONS = {"grimo", "history", "decisions", "deepwiki", "maintainers"}
SECRET_TOKENS = ("coupon-hidden-800", "customer-2", "ReviewerBoundary")
LEGACY_REPORT_NAMES = ("spec.html", "review.html")
ACTIVE_TERMINOLOGY_PATHS = (
    "README.md",
    "README.zh-TW.md",
    "docs/README.md",
    "docs/product.md",
    "docs/architecture.md",
    "docs/guide",
    "GLOSSARY.md",
    "docs/design",
    "docs/releases/0.2.0.md",
    "docs/releases/0.2.0.zh-TW.md",
    "samples",
    ".agents/skills",
    "site/src",
    "topplecat-report/src/main/resources",
)
LEGACY_TERMS = {
    r"@ToppleTest\b": "use @ToppleAcceptanceTest",
    r"@ToppleAc\b": "reviewer Java tests are not ToppleCat evidence",
    r"\bPropertyTrial\b": "use PropertyTrials",
    r"\btoppleCatHide\b": "use toppleCatSeal",
    r"\btoppleCatUpdateEscrow\b": "use toppleCatReseal",
    r"\bhiddenRetest\b": "use hiddenTests",
    r"toppleCat\.adversarial": "use individual safeguard DSL blocks",
    r"--all-hidden(?!-tests)\b": "use --all-hidden-tests",
    r"reports/spec": "use reports/review",
    r"\btoppleCatMigrateEscrow\b": "the current release does not migrate custody",
    r"@ToppleStageField\b": "use the single ToppleScenario API",
    r"@ProvidedState\b|@ExpectedState\b": "keep cross-Step state in a capability Stage",
    r"\brecorded\s*\(": "compiler-described Steps do not use runtime recording",
    r"\bself\s*\(": "Stage Steps are ordinary void methods",
    r"\bToppleStageSentence\b": "compiler descriptors render Step sentences",
    r"\bToppleStage\s*<": "ToppleStage is non-generic in the current release",
    r"\b[Hh]idden[ -][Pp]ropert(?:y|ies)\b": "Property-Based Testing has no hidden variant",
    r"\breviewer[- ]only propert(?:y|ies)\b": "Property-Based Testing has no reviewer-only variant",
    r"\bhiddenProperty(?:Test|Mode|ies)?\b": "Property-Based Testing has one independent execution path",
    r"隱藏性質|審閱者(?:專用|專屬)性質": "性質導向測試沒有隱藏或審閱者專用版本",
}
REQUIRED_GUIDES = (
    "docs/product.md",
    "docs/architecture.md",
    "docs/guide/getting-started.md",
    "docs/guide/authoring.md",
    "docs/guide/verification-and-evidence.md",
    "docs/guide/troubleshooting.md",
)
EXPECTED_ROOT_MARKDOWN_FILES = {
    "AGENTS.md",
    "GLOSSARY.md",
    "CONTRIBUTING.md",
    "DEVELOPMENT.md",
    "README.md",
    "README.zh-TW.md",
    "SECURITY.md",
}
EXPECTED_DOC_ROOT_MARKDOWN_FILES = {"README.md", "product.md", "architecture.md"}
REQUIRED_DOC_INDEX_LINKS = (
    "../README.md",
    "product.md",
    "guide/getting-started.md",
    "guide/authoring.md",
    "guide/verification-and-evidence.md",
    "guide/troubleshooting.md",
    "architecture.md",
    "design/README.md",
    "../GLOSSARY.md",
    "releases/0.2.0.md",
    "releases/0.2.0.zh-TW.md",
    f"releases/{CURRENT_RELEASE_VERSION}.md",
    f"releases/{CURRENT_RELEASE_VERSION}.zh-TW.md",
    "validation/README.md",
)
REQUIRED_DESIGN_SECTIONS = (
    "## User example",
    "## Problem",
    "## Decision and product boundaries",
    "## Visible interface and behavior",
    "## Failure and integrity rules",
    "## Acceptance evidence",
    "## Consequences and alternatives",
)
CURRENT_RELEASE_FILES = {f"{CURRENT_RELEASE_VERSION}.md", f"{CURRENT_RELEASE_VERSION}.zh-TW.md"}
EXPECTED_RELEASE_FILES = {
    "0.2.0.md",
    "0.2.0.zh-TW.md",
    "0.2.1.md",
    "0.2.1.zh-TW.md",
    "0.2.2.md",
    "0.2.2.zh-TW.md",
    "0.3.0.md",
    "0.3.0.zh-TW.md",
    "0.4.0.md",
    "0.4.0.zh-TW.md",
    "0.5.0.md",
    "0.5.0.zh-TW.md",
    *CURRENT_RELEASE_FILES,
}
RELEASE_NOTE = re.compile(r"^(\d+\.\d+\.\d+)(\.zh-TW)?\.md$")
SEMVER_TAG = re.compile(r"^v?(\d+)\.(\d+)\.(\d+)$")
GLOSSARY_TERMS = (
    "Executable Contract",
    "Acceptance Condition",
    "Acceptance Method",
    "Scenario",
    "Stage",
    "Step",
    "Typed Case Row",
    "Hidden Tests",
    "Mutation Testing",
    "Mutation Attribution",
    "ToppleCat Managed Mutation Profile",
    "Contract Quality Advisory",
    "Property-Based Testing",
    "Independent Safeguard",
    "Spec Review",
    "Verification Report",
    "Evidence Fidelity",
    "Delivery Scope",
    "Mechanical Seal",
    "Reviewer Custody",
    "Current-run Evidence",
    "Reviewer",
    "Implementation Agent",
    "External Workflow",
)
SAMPLE_ACCEPTANCE_METHOD = '''@ToppleAcceptanceTest("AC-CART-COUPON")
@DisplayName("SAVE100 reduces the order subtotal")
void appliesCoupon(ToppleCase c, ToppleScenario scenario, CouponStage coupon) {
    scenario.given(coupon).a_payable_cart(c.input("cart", Cart.class));
    scenario.when(coupon).checks_out();
    scenario.then(coupon).receipt_shows_discount_and_discounted_subtotal(c);
}'''
SDK_REFERENCE_DOCUMENTS = (
    "docs/guide/authoring.md",
    "site/docs/en/authoring-contracts.md",
    "site/docs/zh-TW/authoring-contracts.md",
)
OPERATION_EXAMPLE = "docs/examples/operation-checks/src/test/java/example/oidc/IdentityAcceptanceTest.java"
OPERATION_EXCERPT_DOCUMENTS = (
    "site/docs/en/authoring-contracts.md",
    "site/docs/zh-TW/authoring-contracts.md",
)
JAVA_WORKFLOW_DOCUMENTS = (
    "README.md",
    "README.zh-TW.md",
    "docs/guide/authoring.md",
    "docs/guide/getting-started.md",
    "docs/guide/troubleshooting.md",
    "docs/guide/verification-and-evidence.md",
    "site/docs/en/authoring-contracts.md",
    "site/docs/en/getting-started.md",
    "site/docs/en/verification-and-evidence.md",
    "site/docs/zh-TW/authoring-contracts.md",
    "site/docs/zh-TW/getting-started.md",
    "site/docs/zh-TW/verification-and-evidence.md",
)
MARKDOWN_LINK = re.compile(r"!?\[[^\]]*\]\(([^)\s]+)(?:\s+[^)]*)?\)")
HTML_LINK = re.compile(r"(?:href|src)=[\"']([^\"']+)[\"']", re.IGNORECASE)


def source_markdown() -> list[Path]:
    try:
        tracked = subprocess.check_output(
            ["git", "ls-files", "--", "*.md"], cwd=ROOT, text=True, stderr=subprocess.DEVNULL
        )
        untracked = subprocess.check_output(
            ["git", "ls-files", "--others", "--exclude-standard", "--", "*.md"],
            cwd=ROOT,
            text=True,
            stderr=subprocess.DEVNULL,
        )
        paths = {ROOT / line for line in (tracked + untracked).splitlines() if line}
    except (subprocess.CalledProcessError, FileNotFoundError):
        ignored = {".git", ".gradle", ".topplecat", "build"}
        paths = {
            path
            for path in ROOT.rglob("*.md")
            if not any(part in ignored for part in path.relative_to(ROOT).parts)
        }
    return sorted(path for path in paths if path.is_file())


def is_public_document(path: Path) -> bool:
    relative = path.relative_to(ROOT)
    # Vendored guides contain example URLs and preserve upstream Markdown formatting.
    if relative.is_relative_to(".agents/skills/modern-web-guidance/guides"):
        return False
    return not (len(relative.parts) > 1 and relative.parts[0] == "docs" and relative.parts[1] in PRIVATE_SECTIONS)


def active_terminology_files() -> list[Path]:
    text_suffixes = {".md", ".java", ".kts", ".sh", ".py", ".js", ".jsx", ".ts", ".tsx"}
    paths: list[Path] = []
    for relative in ACTIVE_TERMINOLOGY_PATHS:
        candidate = ROOT / relative
        if candidate.is_file():
            paths.append(candidate)
        elif candidate.is_dir():
            paths.extend(
                path
                for path in candidate.rglob("*")
                if path.is_file()
                and path.suffix in text_suffixes
                and not any(part in {"build", ".gradle", ".git", ".topplecat"} for part in path.relative_to(ROOT).parts)
            )
    return sorted(paths)


def local_link_target(source: Path, destination: str) -> tuple[Path, str | None] | None:
    target = destination.strip("<>")
    if not target or target.startswith(("http://", "https://", "mailto:")):
        return None
    path_part, separator, anchor = target.partition("#")
    path_part = unquote(path_part.split("?", 1)[0])
    if not path_part:
        return source, unquote(anchor) if separator else None
    path = (ROOT / path_part.lstrip("/")) if path_part.startswith("/") else (source.parent / path_part)
    return path, unquote(anchor) if separator else None


def markdown_anchors(path: Path) -> set[str]:
    anchors: set[str] = set()
    occurrences: dict[str, int] = {}
    fence: str | None = None
    for line in path.read_text(encoding="utf-8").splitlines():
        fence_match = re.match(r"^\s*(`{3,}|~{3,})", line)
        if fence_match:
            marker = fence_match.group(1)[0]
            fence = None if fence == marker else marker
            continue
        if fence is not None:
            continue
        match = re.match(r"^#{1,6}\s+(.+?)\s*#*\s*$", line)
        if not match:
            continue
        heading = re.sub(r"<[^>]+>", "", match.group(1))
        explicit = re.search(r"\s*\{#([A-Za-z][A-Za-z0-9_\-:.]*)\}\s*$", heading)
        if explicit:
            anchors.add(explicit.group(1))
            heading = heading[: explicit.start()].rstrip()
        heading = re.sub(r"[^\w\- ]", "", heading.lower())
        base = re.sub(r"\s+", "-", heading.strip())
        count = occurrences.get(base, 0)
        occurrences[base] = count + 1
        anchors.add(base if count == 0 else f"{base}-{count}")
    return anchors


def has_balanced_fences(text: str) -> bool:
    fence: str | None = None
    for line in text.splitlines():
        match = re.match(r"^\s*(`{3,}|~{3,})", line)
        if not match:
            continue
        marker = match.group(1)[0]
        fence = None if fence == marker else marker
    return fence is None


def operation_excerpt_failures(relative: str, text: str, source_text: str) -> list[str]:
    """Check linked @Operation method excerpts against their Java source."""
    failures: list[str] = []
    references = [
        match.end()
        for match in MARKDOWN_LINK.finditer(text)
        if match.group(1).split("#", 1)[0].split("?", 1)[0].endswith(OPERATION_EXAMPLE)
    ]
    if not references:
        return [f"{relative}: missing link to {OPERATION_EXAMPLE}"]
    first_reference = min(references)
    source_lines = [line.strip() for line in source_text.splitlines()]
    found_excerpt = False
    for block in re.finditer(r"(?ms)^```java\s*\n(.*?)^```[ \t]*$", text):
        if block.start() < first_reference:
            continue
        excerpt_lines = [line.strip() for line in block.group(1).splitlines()]
        if not excerpt_lines or not excerpt_lines[0].startswith("@Operation("):
            continue
        found_excerpt = True
        line_number = text.count("\n", 0, block.start(1)) + 1
        excerpt_size = len(excerpt_lines)
        if not any(
            source_lines[index : index + excerpt_size] == excerpt_lines
            for index in range(len(source_lines) - excerpt_size + 1)
        ):
            failures.append(
                f"{relative}:{line_number}: Java operation excerpt differs from {OPERATION_EXAMPLE}"
            )
    if not found_excerpt:
        failures.append(f"{relative}: missing Java @Operation excerpt")
    return failures


def operation_excerpt_failures_in_guides() -> list[str]:
    source_path = ROOT / OPERATION_EXAMPLE
    if not source_path.is_file():
        return [f"{OPERATION_EXAMPLE}: synthetic operation example is missing"]
    source_text = source_path.read_text(encoding="utf-8")
    failures: list[str] = []
    for relative in OPERATION_EXCERPT_DOCUMENTS:
        document = ROOT / relative
        if not document.is_file():
            failures.append(f"{relative}: operation authoring page is missing")
            continue
        failures.extend(
            operation_excerpt_failures(
                relative, document.read_text(encoding="utf-8"), source_text
            )
        )
    return failures


def unpublished_claim_is_safe(text: str) -> bool:
    """Reject a sentence that presents the current release as a Maven Central artifact."""
    sentences = re.split(r"(?<=[.!?。！？])\s+", text)
    positive = re.compile(
        r"(?:available|published|released)\s+(?:from|on|to)\s+Maven\s+Central"
        r"|可從\s*Maven\s+Central\s*(?:取得|下載)"
        r"|(?:已發布|正式套件).*?Maven\s+Central",
        flags=re.IGNORECASE,
    )
    explicit_unpublished = re.compile(
        r"\b(?:not|has\s+not|is\s+not)\s+(?:currently\s+)?(?:been\s+)?(?:available|published|released)\b"
        r"|尚未\s*(?:提供|發布)|未\s*(?:發布|提供)",
        flags=re.IGNORECASE,
    )
    for sentence in sentences:
        if CURRENT_RELEASE_VERSION in sentence and positive.search(sentence) and not explicit_unpublished.search(sentence):
            return False
    return True


def main() -> int:
    failures: list[str] = []
    failures.extend(operation_excerpt_failures_in_guides())
    build_text = (ROOT / "build.gradle.kts").read_text(encoding="utf-8")
    version_text = (ROOT / "topplecat-gradle-plugin/src/main/java/io/github/samzhu/topplecat/gradle/ToppleCatVersion.java").read_text(encoding="utf-8")
    skill_text = (ROOT / ".agents/skills/topplecat-acceptance/SKILL.md").read_text(encoding="utf-8")
    if f'version = "{CURRENT_RELEASE_VERSION}"' not in build_text:
        failures.append(f"build.gradle.kts: current release must be {CURRENT_RELEASE_VERSION}")
    if f'CURRENT = "{CURRENT_RELEASE_VERSION}"' not in version_text:
        failures.append(f"ToppleCatVersion: current release must be {CURRENT_RELEASE_VERSION}")
    if f'topplecat-version: "{CURRENT_RELEASE_VERSION}"' not in skill_text:
        failures.append(f"acceptance skill: metadata must identify {CURRENT_RELEASE_VERSION}")
    tag_result = subprocess.run(
        ["git", "tag", "--list"], cwd=ROOT, text=True, capture_output=True, check=False
    )
    if tag_result.returncode == 0:
        versions = [
            tuple(int(part) for part in match.groups())
            for tag in tag_result.stdout.splitlines()
            if (match := SEMVER_TAG.fullmatch(tag.strip()))
        ]
        if versions:
            highest = max(versions)
            major, minor, patch = highest
            next_versions = {
                (major, minor, patch + 1),
                (major, minor + 1, 0),
                (major + 1, 0, 0),
            }
            actual_release = tuple(int(part) for part in CURRENT_RELEASE_VERSION.split("."))
            if actual_release != highest and actual_release not in next_versions:
                failures.append(
                    "current release must be the highest local tag or the next semantic release after "
                    f"the highest available release tag {highest[0]}.{highest[1]}.{highest[2]}, "
                    f"not {CURRENT_RELEASE_VERSION}"
                )
    site_release = (ROOT / "site/docs/en/release-notes.md").read_text(encoding="utf-8")
    site_release_zh = (ROOT / "site/docs/zh-TW/release-notes.md").read_text(encoding="utf-8")
    for relative, text in (("site/docs/en/release-notes.md", site_release),
                           ("site/docs/zh-TW/release-notes.md", site_release_zh)):
        if CURRENT_RELEASE_VERSION not in text or not unpublished_claim_is_safe(text):
            failures.append(f"{relative}: current notes must use {CURRENT_RELEASE_VERSION} without claiming Central availability")
        if relative.endswith("/en/release-notes.md"):
            if "retired Markdown `--spec` option remains unsupported" not in text:
                failures.append(f"{relative}: must identify retired Markdown --spec as unsupported")
        elif "已停用的 Markdown `--spec` 選項仍不受支援" not in text:
            failures.append(f"{relative}: must identify retired Markdown --spec as unsupported")
    for suffix, site_text in (("", site_release), (".zh-TW", site_release_zh)):
        relative = f"docs/releases/{CURRENT_RELEASE_VERSION}{suffix}.md"
        note = ROOT / relative
        if not note.is_file():
            failures.append(f"{relative}: missing release notes")
            continue
        text = note.read_text(encoding="utf-8")
        if "{#" in text:
            failures.append(f"{relative}: GitHub release notes must not contain MkDocs anchor attributes")
        # The website adds front matter, heading links and earlier releases.
        public_body = re.sub(r" \{#[\w-]+\}$", "", site_text, flags=re.MULTILINE)
        if not text.strip() or text.strip() not in public_body:
            failures.append(f"{relative}: release notes differ from the corresponding website text")
    coordinate_surfaces = (
        "README.md",
        "README.zh-TW.md",
        ".agents/skills/topplecat-acceptance/references/setup.md",
        "site/docs/en/getting-started.md",
        "site/docs/zh-TW/getting-started.md",
        "site/src/App.jsx",
        "docs/guide/getting-started.md",
        "samples/junit-cart-orders/build.gradle.kts",
        "samples/spring-boot-cart-orders/build.gradle.kts",
        "integration-tests/mutation-gate/build.gradle.kts",
    )
    for relative in coordinate_surfaces:
        text = (ROOT / relative).read_text(encoding="utf-8")
        if f'version "{CURRENT_RELEASE_VERSION}"' not in text:
            failures.append(f"{relative}: missing Gradle plugin coordinate {CURRENT_RELEASE_VERSION}")
        if f"topplecat-junit:{CURRENT_RELEASE_VERSION}" not in text:
            failures.append(f"{relative}: missing JUnit coordinate {CURRENT_RELEASE_VERSION}")
        for version in re.findall(
            r"""(?:io\.github\.samzhu\.topplecat['"]\)?\s+version\s+['"]|topplecat-junit:)([\w.+-]+)""", text
        ):
            if version != CURRENT_RELEASE_VERSION:
                failures.append(f"{relative}: unexpected ToppleCat coordinate {version}")
    examples = (
        "spec-review-reading",
        "operation-checks",
        "api-descriptions",
        "api-descriptions/generated-types",
    )
    for example in examples:
        build = ROOT / "docs/examples" / example / "build.gradle.kts"
        versions = re.findall(r"topplecat-junit:([\w.+-]+)", build.read_text(encoding="utf-8"))
        if versions != [CURRENT_RELEASE_VERSION]:
            failures.append(f"{build.relative_to(ROOT)}: JUnit coordinate must match the current release")
    current_policy_documents = (
        "README.md",
        "README.zh-TW.md",
        "DEVELOPMENT.md",
        "CONTRIBUTING.md",
        ".agents/skills/topplecat-acceptance/SKILL.md",
        "docs/product.md",
        "docs/architecture.md",
        "docs/guide/getting-started.md",
        "docs/guide/authoring.md",
        "docs/guide/verification-and-evidence.md",
        "docs/guide/troubleshooting.md",
        "docs/validation/README.md",
        f"docs/releases/{CURRENT_RELEASE_VERSION}.md",
        f"docs/releases/{CURRENT_RELEASE_VERSION}.zh-TW.md",
        "site/docs/en/getting-started.md",
        "site/docs/zh-TW/getting-started.md",
        "site/docs/en/authoring-contracts.md",
        "site/docs/zh-TW/authoring-contracts.md",
        "site/docs/en/release-notes.md",
        "site/docs/zh-TW/release-notes.md",
        ".agents/skills/topplecat-acceptance/references/setup.md",
    )
    for relative in current_policy_documents:
        text = (ROOT / relative).read_text(encoding="utf-8")
        if not re.search(r"\b(?:JDK|Java)\s*25\b", text, flags=re.IGNORECASE):
            failures.append(f"{relative}: missing current Java 25 policy")

    for relative in JAVA_WORKFLOW_DOCUMENTS:
        workflow_text = (ROOT / relative).read_text(encoding="utf-8")
        if "<!-- topplecat:acceptance" in workflow_text:
            failures.append(f"{relative}: current guidance must not teach Markdown acceptance markers")
        if re.search(r"toppleCatReview\s+--ac\b", workflow_text):
            failures.append(f"{relative}: only Verify supports --ac, use --test-class with Review")
        if re.search(r"toppleCat(?:Check|Review|Verify) +--spec\b", workflow_text):
            failures.append(f"{relative}: current workflow selects Java classes or ACs")
    for readme in (ROOT / "README.md", ROOT / "README.zh-TW.md"):
        readme_text = readme.read_text(encoding="utf-8")
        if CURRENT_RELEASE_VERSION not in readme_text:
            failures.append(f"{readme.name}: missing current release {CURRENT_RELEASE_VERSION}")
        if not unpublished_claim_is_safe(readme_text):
            failures.append(f"{readme.name}: do not claim {CURRENT_RELEASE_VERSION} is available from Maven Central")
        if "publishToMavenLocal" in readme_text or "mavenLocal()" in readme_text:
            failures.append(f"{readme.name}: consumer setup must use Maven Central coordinates")
        for block in ("pluginManagement", "dependencyResolutionManagement"):
            if not re.search(rf"{block}\s*{{\s*repositories\s*{{[^}}]*mavenCentral\(\)", readme_text):
                failures.append(f"{readme.name}: {block} must include Maven Central")
        if f'io.github.samzhu.topplecat") version "{CURRENT_RELEASE_VERSION}"' not in readme_text:
            failures.append(f"{readme.name}: Gradle plugin coordinate must use {CURRENT_RELEASE_VERSION}")
        if f"topplecat-junit:{CURRENT_RELEASE_VERSION}" not in readme_text:
            failures.append(f"{readme.name}: JUnit coordinate must use {CURRENT_RELEASE_VERSION}")
    false_claim = f"ToppleCat {CURRENT_RELEASE_VERSION} has been published to Maven Central."
    if unpublished_claim_is_safe(false_claim):
        failures.append(f"README guard self-test did not reject a {CURRENT_RELEASE_VERSION} Maven Central claim")
    for relative in ("README.md", "README.zh-TW.md", "docs/guide/getting-started.md",
                     "docs/guide/agent-prompts.zh-TW.md", "site/docs/en/getting-started.md",
                     "site/docs/zh-TW/getting-started.md"):
        guide = (ROOT / relative).read_text(encoding="utf-8")
        if not re.search(r"^npx .* add samzhu/topplecat --skill topplecat-acceptance --agent codex -y$", guide, re.M):
            failures.append(f"{relative}: expected a project-local Codex install command")
        for marker in (".agents/skills/topplecat-acceptance/", "skills-lock.json", "$topplecat-acceptance"):
            if marker not in guide:
                failures.append(f"{relative}: missing {marker}")
    public_documents = [path for path in source_markdown() if is_public_document(path)]
    root_markdown_files = {path.name for path in ROOT.glob("*.md")}
    if root_markdown_files != EXPECTED_ROOT_MARKDOWN_FILES:
        failures.append(
            "repository root: expected only indexed root Markdown files "
            + ", ".join(sorted(EXPECTED_ROOT_MARKDOWN_FILES))
        )
    docs_root = ROOT / "docs"
    docs_root_markdown_files = {path.name for path in docs_root.glob("*.md")}
    if docs_root_markdown_files != EXPECTED_DOC_ROOT_MARKDOWN_FILES:
        failures.append(
            "docs: expected only the index, Product definition, and Architecture at its root"
        )
    guide_dir = docs_root / "guide"
    for required in REQUIRED_GUIDES:
        if not (ROOT / required).is_file():
            failures.append(f"required public guide is missing: {required}")
    glossary = ROOT / "GLOSSARY.md"
    if not glossary.is_file():
        failures.append("required root glossary is missing: GLOSSARY.md")
    else:
        glossary_text = glossary.read_text(encoding="utf-8")
        for term in GLOSSARY_TERMS:
            if term not in glossary_text:
                failures.append(f"GLOSSARY.md: missing canonical term {term}")
        if "```" in glossary_text or "implementation plan" in glossary_text.lower():
            failures.append("GLOSSARY.md: must remain a glossary without code or implementation plans")
    docs_index = ROOT / "docs/README.md"
    if not docs_index.is_file():
        failures.append("required documentation index is missing: docs/README.md")
    else:
        docs_index_text = docs_index.read_text(encoding="utf-8")
        for destination in REQUIRED_DOC_INDEX_LINKS:
            if f"]({destination})" not in docs_index_text:
                failures.append(f"docs/README.md: missing indexed document {destination}")
        for guide in sorted(guide_dir.glob("*.md")):
            destination = f"guide/{guide.name}"
            if f"]({destination})" not in docs_index_text:
                failures.append(f"docs/README.md: unindexed guide {destination}")

    design_dir = ROOT / "docs/design"
    if design_dir.is_dir():
        nested_design_dirs = [path.name for path in design_dir.iterdir() if path.is_dir()]
        if nested_design_dirs:
            failures.append(
                "docs/design: archive or nested directories are not allowed: "
                + ", ".join(sorted(nested_design_dirs))
            )
        design_files = {path.name for path in design_dir.glob("*.md")}
        design_index = design_dir / "README.md"
        design_index_text = (
            design_index.read_text(encoding="utf-8") if design_index.is_file() else ""
        )
        for name in sorted(design_files - {"README.md"}):
            if f"]({name})" not in design_index_text:
                failures.append(f"docs/design/README.md: missing indexed design record {name}")
            record = design_dir / name
            record_text = record.read_text(encoding="utf-8")
            status_match = re.search(r"^\*\*Status:\*\* ([A-Za-z]+)$", record_text, re.MULTILINE)
            if status_match is None or status_match.group(1) != "Accepted":
                failures.append(f"docs/design/{name}: retained design status must be Accepted")
            if not re.search(r"^\*\*Accepted date:\*\* \d{4}-\d{2}-\d{2}$", record_text, re.MULTILINE):
                failures.append(f"docs/design/{name}: missing Accepted date metadata")
            if "**Affected current documentation:**" not in record_text:
                failures.append(f"docs/design/{name}: missing affected current-document metadata")
            for heading in REQUIRED_DESIGN_SECTIONS:
                if heading not in record_text:
                    failures.append(f"docs/design/{name}: missing required section {heading}")
            if "## Implementation task plan" in record_text:
                failures.append(f"docs/design/{name}: retains a completed implementation task plan")
    release_dir = ROOT / "docs/releases"
    if release_dir.is_dir():
        release_files = {path.name for path in release_dir.iterdir() if path.is_file()}
        release_versions: dict[str, set[str]] = {}
        for name in release_files:
            match = RELEASE_NOTE.fullmatch(name)
            if match is None:
                failures.append(f"docs/releases: release note has an unsupported name: {name}")
                continue
            language = "zh-TW" if match.group(2) else "en"
            release_versions.setdefault(match.group(1), set()).add(language)
        if release_files != EXPECTED_RELEASE_FILES:
            failures.append(
                f"docs/releases: expected historical notes and current {CURRENT_RELEASE_VERSION} English/Traditional-Chinese notes"
            )
        for version, languages in sorted(release_versions.items()):
            if languages != {"en", "zh-TW"}:
                failures.append(
                    f"docs/releases: {version} must have both English and Traditional-Chinese notes"
                )

    for document in public_documents:
        text = document.read_text(encoding="utf-8")
        relative = document.relative_to(ROOT)
        if not text.endswith("\n"):
            failures.append(f"{relative}: missing final newline")
        if re.search(r"[ \t]+$", text, re.MULTILINE):
            failures.append(f"{relative}: contains trailing whitespace")
        if not has_balanced_fences(text):
            failures.append(f"{relative}: contains an unclosed Markdown code fence")
        for section in PRIVATE_SECTIONS:
            forbidden = f"docs/{section}"
            if forbidden in text:
                failures.append(f"{relative}: references private documentation path {forbidden}")
        for token in SECRET_TOKENS:
            if token in text:
                failures.append(f"{relative}: exposes reviewer-only token {token}")
        if relative != Path("CONTRIBUTING.md") and "integration-tests/" in text:
            failures.append(f"{relative}: exposes maintainer-only integration test infrastructure")
        if re.search(r"\bToppleCat\b[^\n]{0,80}\bBDD (?:tool|framework)\b", text, re.IGNORECASE):
            failures.append(f"{relative}: describes ToppleCat as a BDD tool or framework")
        destinations = [match.group(1) for match in MARKDOWN_LINK.finditer(text)]
        destinations.extend(match.group(1) for match in HTML_LINK.finditer(text))
        for destination in destinations:
            resolved = local_link_target(document, destination)
            if resolved is None:
                continue
            target, anchor = resolved
            try:
                target.resolve().relative_to(ROOT.resolve())
            except ValueError:
                failures.append(f"{relative}: local link escapes the repository: {destination}")
                continue
            if not target.exists():
                failures.append(f"{relative}: dead relative link {destination}")
            elif (
                anchor
                and target.is_file()
                and target.suffix.lower() == ".md"
                and not (relative.parts[:2] == ("docs", "releases") and relative.name not in CURRENT_RELEASE_FILES)
            ):
                if anchor not in markdown_anchors(target):
                    failures.append(f"{relative}: dead Markdown anchor {destination}")

    for document in public_documents:
        text = document.read_text(encoding="utf-8")
        relative = document.relative_to(ROOT)
        for legacy_name in LEGACY_REPORT_NAMES:
            if legacy_name in text:
                failures.append(f"{relative}: uses legacy report name {legacy_name}; use reports/.../index.html")

    for document in active_terminology_files():
        text = document.read_text(encoding="utf-8")
        relative = document.relative_to(ROOT)
        for pattern, replacement in LEGACY_TERMS.items():
            if re.search(pattern, text):
                failures.append(f"{relative}: uses replaced terminology matching {pattern}; {replacement}")

    english_release = ROOT / f"docs/releases/{CURRENT_RELEASE_VERSION}.md"
    chinese_release = ROOT / f"docs/releases/{CURRENT_RELEASE_VERSION}.zh-TW.md"
    if english_release.is_file() and chinese_release.is_file():
        release_markers = (
            "--spec",
            "--test-class",
            "--ac",
            "toppleCatSeal",
            "toppleCatReseal",
            "@Operation",
            "@OperationInput",
            "@OperationCheck",
            "OpenAPI",
            "GraphQL",
            "ToppleGraphQl.document",
            "RUN_ERROR",
            "snapshotFile",
            "namespaces",
            "shareableTables",
            "VARCHAR(120)",
            "VARCHAR(254)",
            CURRENT_RELEASE_VERSION,
        )
        for release in (english_release, chinese_release):
            text = release.read_text(encoding="utf-8")
            for marker in release_markers:
                if marker not in text:
                    failures.append(
                        f"{release.relative_to(ROOT)}: missing synchronized {CURRENT_RELEASE_VERSION} change {marker}"
                    )
            if release == english_release:
                if "retired Markdown `--spec` option remains unsupported" not in text:
                    failures.append(f"{release.relative_to(ROOT)}: must identify retired Markdown --spec as unsupported")
                if re.search(r"(?:--spec).{0,80}(?:remain|remains|still) supported", text, re.IGNORECASE):
                    failures.append(f"{release.relative_to(ROOT)}: must not claim --spec is supported")
            else:
                if "已停用的 Markdown `--spec` 選項仍不受支援" not in text:
                    failures.append(f"{release.relative_to(ROOT)}: must identify retired Markdown --spec as unsupported")
                if re.search(r"`--spec`.{0,40}(?:仍受支援|仍可使用|可直接使用)", text):
                    failures.append(f"{release.relative_to(ROOT)}: must not claim --spec is supported")

    for relative in SDK_REFERENCE_DOCUMENTS:
        document = ROOT / relative
        if not document.is_file() or SAMPLE_ACCEPTANCE_METHOD not in document.read_text(encoding="utf-8"):
            failures.append(
                f"{relative}: SDK Acceptance Method must match the cart-orders learning project"
            )

    if failures:
        print("Documentation validation failed:", file=sys.stderr)
        for failure in failures:
            print(f"- {failure}", file=sys.stderr)
        print("Fix the public documentation or its relative links, then rerun scripts/verify-docs.py.", file=sys.stderr)
        return 1

    print(f"Documentation validation PASS: {len(public_documents)} public Markdown files")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

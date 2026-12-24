package io.github.samzhu.topplecat.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.AcceptanceContract;
import io.github.samzhu.topplecat.core.CaseDefinition;
import io.github.samzhu.topplecat.core.CaseVisibility;
import io.github.samzhu.topplecat.core.ContractDefinition;
import io.github.samzhu.topplecat.core.ContractDefinitionJson;
import io.github.samzhu.topplecat.core.EvidenceVerdict;
import io.github.samzhu.topplecat.core.ReviewerContractApproval;
import io.github.samzhu.topplecat.core.ScenarioStage;
import io.github.samzhu.topplecat.core.ScenarioTemplate;
import io.github.samzhu.topplecat.core.SelectedSpecScope;
import io.github.samzhu.topplecat.core.SourceRef;
import io.github.samzhu.topplecat.core.StepPhase;
import io.github.samzhu.topplecat.core.StepTemplate;
import io.github.samzhu.topplecat.core.StepToken;
import io.github.samzhu.topplecat.core.StepTokenKind;
import io.github.samzhu.topplecat.core.ToppleCatException;
import io.github.samzhu.topplecat.core.VerificationPolicy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class ContractApprovalFactoryTest {
  @TempDir Path project;

  @Test
  void sealsPublicSourcesCasesAndLocalBuildLogicButNotProductionOrBuildOutput() throws Exception {
    Path publicSources = project.resolve("src/test/java/example");
    Path cases = project.resolve("src/test/resources/topplecat/cases");
    Files.createDirectories(publicSources);
    Files.createDirectories(cases);
    Files.writeString(project.resolve("build.gradle"), "plugins { id 'java' }\n");
    Files.writeString(publicSources.resolve("ContractTest.java"), "class ContractTest {}\n");
    Files.writeString(cases.resolve("cases.json"), "[]\n");
    Files.createDirectories(project.resolve("src/main/java/example"));
    Files.writeString(
        project.resolve("src/main/java/example/Production.java"), "class Production {}\n");
    Files.createDirectories(project.resolve("build/generated"));
    Files.writeString(project.resolve("build/generated/ignored.txt"), "ignored\n");

    ContractDefinition definition = ContractDefinition.withComputedDigest(List.of());
    VerificationPolicy policy = new VerificationPolicy("0.0.4", true, true, true, true, 100);
    var approved = approveWithoutQueryResources(publicSources, cases, definition, policy);

    assertEquals(
        List.of("build.gradle", "src/test/resources/topplecat/cases/cases.json"),
        approved.publicFiles().stream().map(entry -> entry.path()).toList());

    Files.writeString(
        project.resolve("src/main/java/example/Production.java"),
        "class Production { int value; }\n");
    var productionOnly = approveWithoutQueryResources(publicSources, cases, definition, policy);
    assertEquals(
        EvidenceVerdict.PASS, ContractApprovalFactory.compare(approved, productionOnly).verdict());

    Files.writeString(cases.resolve("cases.json"), "[ { } ]\n");
    var changed = approveWithoutQueryResources(publicSources, cases, definition, policy);
    var result = ContractApprovalFactory.compare(approved, changed);
    assertEquals(EvidenceVerdict.FAIL, result.verdict());
    assertTrue(result.changedPaths().contains("src/test/resources/topplecat/cases/cases.json"));
    assertTrue(result.publicDefinitionMatches());
  }

  @Test
  void staleSealRejectsChangedPublicCredentialEvenWhenSourceHashesAreUnchanged() throws Exception {
    Path publicSources = project.resolve("src/test/java/example");
    Path cases = project.resolve("src/test/resources/topplecat/cases");
    Files.createDirectories(publicSources);
    Files.createDirectories(publicSources.resolve("fixture"));
    Files.createDirectories(cases);
    Files.writeString(project.resolve("build.gradle"), "plugins { id 'java' }\n");
    Files.writeString(
        publicSources.resolve("fixture/Test.java"),
        "package fixture; public class Test { public void accepts() {} }\n");
    Files.writeString(
        publicSources.resolve("fixture/Stage.java"),
        "package fixture; public class Stage { public void step() {} }\n");
    Files.writeString(cases.resolve("cases.json"), "same source bytes\n");
    Path compilerOutput =
        project.resolve("build/topplecat/compiler/META-INF/topplecat/contracts/shared-tables.json");
    Files.createDirectories(compilerOutput.getParent());
    Files.writeString(compilerOutput, "{\"references\":{}}\n");
    VerificationPolicy policy = new VerificationPolicy("0.0.4", true, true, true, true, 100);
    ContractDefinition approvedDefinition =
        ContractDefinitionJson.read(
            ContractDefinitionJson.write(credentialDefinition("first-password")));
    ContractDefinition currentDefinition =
        ContractDefinitionJson.read(
            ContractDefinitionJson.write(credentialDefinition("changed-password")));
    assertEquals(
        approvedDefinition.acceptanceConditions().getFirst().cases(),
        currentDefinition.acceptanceConditions().getFirst().cases());

    var approved = approveWithoutQueryResources(publicSources, cases, approvedDefinition, policy);
    var current = approveWithoutQueryResources(publicSources, cases, currentDefinition, policy);
    var result = ContractApprovalFactory.compare(approved, current);

    assertEquals(EvidenceVerdict.FAIL, result.verdict());
    assertFalse(result.publicDefinitionMatches());
    assertEquals(approved.publicFiles(), current.publicFiles());
  }

  @Test
  void querySealUsesResolvedDirectStepReferencesAndCheckedResources() throws Exception {
    Path sourceRoot = writeGraphQlFixture(false);
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    writeQuery(resources, output, "Create", "query Create { create }");
    writeQuery(resources, output, "Literal", "query Literal { literal }");

    var candidate = inspectGraphQl(sourceRoot, resources, output, List.of(output, output));

    var ready =
        assertInstanceOf(ContractApprovalFactory.Ready.class, candidate, candidate.toString());
    assertEquals(
        List.of(
            "src/test/resources/graphql-documents/Create.graphql",
            "src/test/resources/graphql-documents/Literal.graphql"),
        ready.approval().publicFiles().stream()
            .map(entry -> entry.path())
            .filter(path -> path.startsWith("src/test/resources/graphql-documents/"))
            .toList());
    assertEquals(
        2,
        ready.queries().byName().values().stream()
            .filter(QueryFiles.Proven.class::isInstance)
            .count());
    assertEquals(2, ready.queries().byName().size());
    assertEquals(
        3, ready.checkedSources().stepUses().get("fixture.Stage#invoke()V").directNames().size());
  }

  @Test
  void processedQueryMismatchFailsIntegrityWithoutInventingApprovalDigest() throws Exception {
    Path sourceRoot = writeGraphQlFixture(false);
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    writeQuery(resources, output, "Create", "query Create { create }");
    writeQuery(resources, output, "Literal", "query Literal { literal }");
    var approved =
        assertInstanceOf(
            ContractApprovalFactory.Ready.class,
            inspectGraphQl(sourceRoot, resources, output, List.of(output)),
            "initial query seal is uncertain");
    Files.writeString(
        output.resolve("graphql-documents/Create.graphql"), "query Create { changed }\n");

    var candidate = inspectGraphQl(sourceRoot, resources, output, List.of(output));
    var mismatch = assertInstanceOf(ContractApprovalFactory.Mismatch.class, candidate);
    var checkedSources =
        ContractSourceClosure.resolve(
            project, List.of(sourceRoot), List.of(), graphQlDefinition(), Set.of());
    var queryMismatch =
        assertInstanceOf(
            QueryFiles.Mismatch.class,
            QueryFiles.inspect(
                    project,
                    new QueryFiles.ResourceInputs(
                        project, List.of(resources), output, () -> List.of(output)),
                    checkedSources)
                .byName()
                .get("Create"));
    assertEquals(
        "query Create { create }",
        new String(queryMismatch.file().bytes(), java.nio.charset.StandardCharsets.UTF_8));
    assertEquals(
        queryMismatch.file().entry().sha256(),
        mismatch.observed().publicFiles().stream()
            .filter(entry -> entry.path().endsWith("/Create.graphql"))
            .findFirst()
            .orElseThrow()
            .sha256());
    var result = ContractApprovalFactory.compare(approved.approval(), mismatch);

    assertEquals(EvidenceVerdict.FAIL, result.verdict());
    assertEquals(
        List.of("src/test/resources/graphql-documents/Create.graphql"), result.changedPaths());
    assertEquals(approved.approval().approvalDigest(), result.approvedApprovalDigest());
    assertNull(result.currentApprovalDigest());
  }

  @Test
  void duplicateSourcesAndRuntimeShadowsAreUncertain() throws Exception {
    Path sourceRoot = writeGraphQlFixture(false);
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    writeQuery(resources, output, "Create", "query Create { create }");
    writeQuery(resources, output, "Literal", "query Literal { literal }");
    var approved =
        assertInstanceOf(
            ContractApprovalFactory.Ready.class,
            inspectGraphQl(sourceRoot, resources, output, List.of(output)));

    Path alternateExtension = resources.resolve("graphql-documents/Create.gql");
    Files.writeString(alternateExtension, "query Create { create }\n");
    var duplicateSource =
        assertInstanceOf(
            ContractApprovalFactory.Uncertain.class,
            inspectGraphQl(sourceRoot, resources, output, List.of(output)));
    var uncertainIntegrity = ContractApprovalFactory.compare(approved.approval(), duplicateSource);
    assertEquals(EvidenceVerdict.INCOMPLETE, uncertainIntegrity.verdict());
    assertNull(uncertainIntegrity.currentApprovalDigest());
    Files.delete(alternateExtension);

    Path shadow = project.resolve("build/shadow-test-resources");
    writeQuery(shadow, shadow, "Create", "query Create { create }");
    var duplicateRuntime = inspectGraphQl(sourceRoot, resources, output, List.of(output, shadow));
    assertInstanceOf(ContractApprovalFactory.Uncertain.class, duplicateRuntime);

    writeQuery(shadow, shadow, "Create", "query Create { shadow }");
    var shadowed = inspectGraphQl(sourceRoot, resources, output, List.of(shadow));
    assertInstanceOf(ContractApprovalFactory.Uncertain.class, shadowed);
  }

  @Test
  void jarResourcesParticipateInShadowChecksAndSymlinkSourcesAreUncertain() throws Exception {
    Path sourceRoot = writeGraphQlFixture(false);
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    writeQuery(resources, output, "Create", "query Create { create }");
    writeQuery(resources, output, "Literal", "query Literal { literal }");
    Path archive = project.resolve("build/test-dependency.jar");
    Files.createDirectories(archive.getParent());
    try (var jar = new JarOutputStream(Files.newOutputStream(archive))) {
      jar.putNextEntry(new JarEntry("graphql-documents/Create.graphql"));
      jar.write("query Create { shadow }".getBytes(java.nio.charset.StandardCharsets.UTF_8));
      jar.closeEntry();
    }

    var jarMismatch = inspectGraphQl(sourceRoot, resources, output, List.of(archive));
    assertInstanceOf(ContractApprovalFactory.Uncertain.class, jarMismatch);
    var jarShadow = inspectGraphQl(sourceRoot, resources, output, List.of(output, archive));
    assertInstanceOf(ContractApprovalFactory.Uncertain.class, jarShadow);

    writeQuery(output, output, "Create", "query Create { transformed }");
    var transformedAndShadowed =
        inspectGraphQl(sourceRoot, resources, output, List.of(output, archive));
    assertInstanceOf(ContractApprovalFactory.Uncertain.class, transformedAndShadowed);

    Path original = resources.resolve("graphql-documents/Create.graphql");
    Path target = resources.resolve("graphql-documents/Actual.graphql");
    Files.move(original, target);
    Files.createSymbolicLink(original, target.getFileName());
    var symlink = inspectGraphQl(sourceRoot, resources, output, List.of(output));
    assertInstanceOf(ContractApprovalFactory.Uncertain.class, symlink);
  }

  @Test
  void independentKnownMismatchOutranksAnotherNamesShadowAndTransformation() throws Exception {
    Path sourceRoot = writeGraphQlFixture(false);
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    writeQuery(resources, output, "Create", "query Create { create }");
    writeQuery(resources, output, "Literal", "query Literal { literal }");
    Path shadow = project.resolve("build/shadow-test-resources");
    writeQuery(shadow, shadow, "Literal", "query Literal { shadow }");
    Files.writeString(
        output.resolve("graphql-documents/Create.graphql"), "query Create { changed }\n");
    Files.writeString(
        output.resolve("graphql-documents/Literal.graphql"), "query Literal { changed }\n");

    var checked =
        ContractSourceClosure.resolve(
            project, List.of(sourceRoot), List.of(), graphQlDefinition(), Set.of());
    var inspected =
        QueryFiles.inspect(
            project,
            new QueryFiles.ResourceInputs(
                project, List.of(resources), output, () -> List.of(output, shadow)),
            checked);
    var candidate = inspectGraphQl(sourceRoot, resources, output, List.of(output, shadow));

    assertInstanceOf(QueryFiles.Mismatch.class, inspected.byName().get("Create"));
    assertInstanceOf(QueryFiles.Uncertain.class, inspected.byName().get("Literal"));
    var mismatch = assertInstanceOf(ContractApprovalFactory.Mismatch.class, candidate);
    assertEquals(List.of("src/test/resources/graphql-documents/Create.graphql"), mismatch.paths());
  }

  @Test
  void provenSourceChangeRemainsFailingBesideAnUncertainShadow() throws Exception {
    Path sourceRoot = writeGraphQlFixture(false);
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    writeQuery(resources, output, "Create", "query Create { create }");
    writeQuery(resources, output, "Literal", "query Literal { literal }");
    var approved =
        assertInstanceOf(
            ContractApprovalFactory.Ready.class,
            inspectGraphQl(sourceRoot, resources, output, List.of(output)));
    writeQuery(resources, output, "Create", "query Create { changed }");
    Path shadow = project.resolve("build/shadow-test-resources");
    writeQuery(shadow, shadow, "Literal", "query Literal { literal }");

    var candidate =
        inspectGraphQl(
            sourceRoot,
            resources,
            output,
            List.of(output, shadow),
            new ContractDefinition(
                graphQlDefinition().schemaVersion(),
                graphQlDefinition().digest(),
                "changed-public-definition",
                graphQlDefinition().acceptanceConditions()),
            new VerificationPolicy("0.0.4", true, true, true, false));
    var result = ContractApprovalFactory.compare(approved.approval(), candidate);

    assertEquals(EvidenceVerdict.FAIL, result.verdict());
    assertEquals(
        List.of("src/test/resources/graphql-documents/Create.graphql"), result.changedPaths());
    assertFalse(result.publicDefinitionMatches());
    assertEquals(List.of("mutationEnabled"), result.changedPolicyFields());
    assertNull(result.currentApprovalDigest());
  }

  @Test
  void removedApprovedQueryRemainsFailingBesideAnotherNamesShadow() throws Exception {
    Path sourceRoot = writeGraphQlFixture(false);
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    writeQuery(resources, output, "Create", "query Create { create }");
    writeQuery(resources, output, "Literal", "query Literal { literal }");
    var approved =
        assertInstanceOf(
            ContractApprovalFactory.Ready.class,
            inspectGraphQl(sourceRoot, resources, output, List.of(output)));
    Files.delete(resources.resolve("graphql-documents/Create.graphql"));
    Files.delete(output.resolve("graphql-documents/Create.graphql"));
    Path shadow = project.resolve("build/shadow-test-resources");
    writeQuery(shadow, shadow, "Literal", "query Literal { shadow }");

    var candidate = inspectGraphQl(sourceRoot, resources, output, List.of(output, shadow));
    var result = ContractApprovalFactory.compare(approved.approval(), candidate);

    assertEquals(EvidenceVerdict.FAIL, result.verdict());
    assertEquals(
        List.of("src/test/resources/graphql-documents/Create.graphql"), result.removedPaths());
    assertNull(result.currentApprovalDigest());
  }

  @Test
  void confirmedRemovalSurvivesAnotherNamesRuntimeUncertainty() throws Exception {
    Path sourceRoot = writeGraphQlFixture(false);
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    writeQuery(resources, output, "Create", "query Create { create }");
    writeQuery(resources, output, "Literal", "query Literal { literal }");
    var approved =
        assertInstanceOf(
            ContractApprovalFactory.Ready.class,
            inspectGraphQl(sourceRoot, resources, output, List.of(output)));

    Files.delete(resources.resolve("graphql-documents/Literal.graphql"));
    Files.delete(output.resolve("graphql-documents/Literal.graphql"));
    Files.createSymbolicLink(
        output.resolve("graphql-documents/Literal.graphql"), Path.of("missing.graphql"));
    Path before = project.resolve("build/before-output.jar");
    Path after = project.resolve("build/after-output.jar");
    Files.writeString(before, "not a jar");
    Files.writeString(after, "not a jar");

    var checkedSources =
        ContractSourceClosure.resolve(
            project, List.of(sourceRoot), List.of(), graphQlDefinition(), Set.of());
    var queryInspection =
        QueryFiles.inspect(
            project,
            new QueryFiles.ResourceInputs(
                project, List.of(resources), output, () -> List.of(before, output, after)),
            checkedSources);
    var candidate = inspectGraphQl(sourceRoot, resources, output, List.of(before, output, after));
    var inspected = assertInstanceOf(ContractApprovalFactory.Uncertain.class, candidate);
    var result = ContractApprovalFactory.compare(approved.approval(), inspected);

    assertInstanceOf(QueryFiles.OutsideScope.class, queryInspection.byName().get("Literal"));
    assertInstanceOf(QueryFiles.Uncertain.class, queryInspection.byName().get("Create"));
    assertEquals(EvidenceVerdict.FAIL, result.verdict());
    assertEquals(
        List.of("src/test/resources/graphql-documents/Literal.graphql"), result.removedPaths());
    assertNull(result.currentApprovalDigest());
  }

  @Test
  void anUnrelatedProjectSymlinkStillBlocksApproval() throws Exception {
    Path sourceRoot = writeGraphQlFixture(false);
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    writeQuery(resources, output, "Create", "query Create { create }");
    writeQuery(resources, output, "Literal", "query Literal { literal }");
    Files.createSymbolicLink(project.resolve("unrelated-link"), Path.of("missing.file"));

    assertThrows(
        ToppleCatException.class,
        () -> inspectGraphQl(sourceRoot, resources, output, List.of(output)));
  }

  @Test
  void processedMismatchForTheShadowedNameRemainsUncertain() throws Exception {
    Path sourceRoot = writeGraphQlFixture(false);
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    writeQuery(resources, output, "Create", "query Create { create }");
    writeQuery(resources, output, "Literal", "query Literal { literal }");
    var approved =
        assertInstanceOf(
            ContractApprovalFactory.Ready.class,
            inspectGraphQl(sourceRoot, resources, output, List.of(output)));
    writeQuery(output, output, "Create", "query Create { changed }");
    Path shadow = project.resolve("build/shadow-test-resources");
    writeQuery(shadow, shadow, "Create", "query Create { shadow }");

    var candidate = inspectGraphQl(sourceRoot, resources, output, List.of(output, shadow));
    var result = ContractApprovalFactory.compare(approved.approval(), candidate);

    assertInstanceOf(ContractApprovalFactory.Uncertain.class, candidate);
    assertEquals(EvidenceVerdict.INCOMPLETE, result.verdict());
    assertTrue(result.changedPaths().isEmpty());
    assertTrue(result.removedPaths().isEmpty());
    assertNull(result.currentApprovalDigest());
  }

  @Test
  void runtimeMultiReleaseJarResourcesUseTheRunningJdkView() throws Exception {
    Path sourceRoot = writeGraphQlFixture(false);
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    writeQuery(resources, output, "Create", "query Create { create }");
    Path archive = project.resolve("build/graphql-documents.bundle");
    Files.createDirectories(archive.getParent());
    var manifest = new java.util.jar.Manifest();
    manifest.getMainAttributes().putValue("Manifest-Version", "1.0");
    manifest.getMainAttributes().putValue("Multi-Release", "true");
    try (var jar = new JarOutputStream(Files.newOutputStream(archive), manifest)) {
      jar.putNextEntry(new JarEntry("graphql-documents/Create.graphql"));
      jar.write("query Create { create }\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
      jar.closeEntry();
      jar.putNextEntry(new JarEntry("META-INF/versions/25/graphql-documents/Create.graphql"));
      jar.write("query Create { runtime }\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
      jar.closeEntry();
    }

    var candidate = inspectGraphQl(sourceRoot, resources, output, List.of(archive));

    assertInstanceOf(ContractApprovalFactory.Uncertain.class, candidate);
  }

  @Test
  void aResourceThatCannotBeReadIsUncertainInsteadOfMissing() throws Exception {
    Path sourceRoot = writeGraphQlFixture(false);
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    Path unreadable = resources.resolve("graphql-documents/Create.graphql");
    Files.createDirectories(unreadable);
    writeQuery(output, output, "Create", "query Create { create }");

    var candidate = inspectGraphQl(sourceRoot, resources, output, List.of(output));

    assertInstanceOf(ContractApprovalFactory.Uncertain.class, candidate);
  }

  @Test
  void deletedDocumentIsAConfirmedRemovedContractEntry() throws Exception {
    Path sourceRoot = writeGraphQlFixture(false);
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    writeQuery(resources, output, "Create", "query Create { create }");
    writeQuery(resources, output, "Literal", "query Literal { literal }");
    var approved =
        assertInstanceOf(
            ContractApprovalFactory.Ready.class,
            inspectGraphQl(sourceRoot, resources, output, List.of(output)));
    Files.delete(resources.resolve("graphql-documents/Create.graphql"));
    Files.delete(output.resolve("graphql-documents/Create.graphql"));

    var current =
        assertInstanceOf(
            ContractApprovalFactory.Ready.class,
            inspectGraphQl(sourceRoot, resources, output, List.of(output)));
    var result = ContractApprovalFactory.compare(approved.approval(), current.approval());

    assertEquals(EvidenceVerdict.FAIL, result.verdict());
    assertEquals(
        List.of("src/test/resources/graphql-documents/Create.graphql"), result.removedPaths());
  }

  @Test
  void deletedSourceWithStaleProcessedCopyIsStillAConfirmedRemoval() throws Exception {
    Path sourceRoot = writeGraphQlFixture(false);
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    writeQuery(resources, output, "Create", "query Create { create }");
    writeQuery(resources, output, "Literal", "query Literal { literal }");
    var approved =
        assertInstanceOf(
            ContractApprovalFactory.Ready.class,
            inspectGraphQl(sourceRoot, resources, output, List.of(output)));

    Files.delete(resources.resolve("graphql-documents/Create.graphql"));

    var current =
        assertInstanceOf(
            ContractApprovalFactory.Ready.class,
            inspectGraphQl(sourceRoot, resources, output, List.of(output)));
    var result = ContractApprovalFactory.compare(approved.approval(), current.approval());

    assertEquals(EvidenceVerdict.FAIL, result.verdict());
    assertEquals(
        List.of("src/test/resources/graphql-documents/Create.graphql"), result.removedPaths());
  }

  @Test
  void noQueryReferencesDoNotResolveTheTestRuntimeClasspath() throws Exception {
    Path sourceRoot = project.resolve("src/test/java");
    Files.createDirectories(sourceRoot.resolve("fixture"));
    Files.writeString(
        sourceRoot.resolve("fixture/Test.java"),
        "package fixture; class Test { void accepts() {} }\n");
    Files.writeString(project.resolve("build.gradle"), "plugins { id 'java' }\n");
    Path cases = project.resolve("src/test/resources/topplecat/cases");
    Files.createDirectories(cases);
    Path compiler = writeSharedTableReferences();
    var candidate =
        ContractApprovalFactory.inspect(
            inspectionInputs(
                sourceRoot,
                List.of(),
                List.of(project.resolve("src/test/resources")),
                project.resolve("build/custom-test-resources"),
                () -> {
                  throw new AssertionError("runtime classpath should remain unresolved");
                },
                cases,
                ContractDefinition.withComputedDigest(List.of()),
                compiler,
                new VerificationPolicy("0.0.4", true, true, true, true, 100)));

    assertInstanceOf(ContractApprovalFactory.Ready.class, candidate);
  }

  @Test
  void nullRuntimeClasspathIsReportedAsUncertain() throws Exception {
    Path sourceRoot = writeGraphQlFixture(false);
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    writeQuery(resources, output, "Create", "query Create { create }");

    var candidate =
        ContractApprovalFactory.inspect(
            inspectionInputs(
                sourceRoot,
                List.of(),
                List.of(resources),
                output,
                () -> null,
                project.resolve("src/test/resources/topplecat/cases"),
                graphQlDefinition(),
                writeSharedTableReferences(),
                new VerificationPolicy("0.0.4", true, true, true, true, 100)));

    assertInstanceOf(ContractApprovalFactory.Uncertain.class, candidate);
  }

  @Test
  void onlyTheStandardPublicTestResourceRootCanAddQueryEntries() throws Exception {
    Path sourceRoot = writeGraphQlFixture(false);
    Path customResources = project.resolve("custom-test-resources");
    Path output = project.resolve("build/custom-test-resources");
    writeQuery(customResources, output, "Create", "query Create { create }");
    var checked =
        ContractSourceClosure.resolve(
            project, List.of(sourceRoot), List.of(), graphQlDefinition(), Set.of());

    var inspected =
        QueryFiles.inspect(
            project,
            new QueryFiles.ResourceInputs(
                project, List.of(customResources), output, () -> List.of(output)),
            checked);

    assertInstanceOf(QueryFiles.OutsideScope.class, inspected.byName().get("Create"));
  }

  @Test
  void unresolvedReferencesDoNotBlockProtectionOfKnownQueryNames() throws Exception {
    Path sourceRoot = writeGraphQlFixture(true);
    Path resources = project.resolve("src/test/resources");
    Path output = project.resolve("build/custom-test-resources");
    writeQuery(resources, output, "Create", "query Create { create }");
    writeQuery(resources, output, "Literal", "query Literal { literal }");
    Path mainClasses = compileMainConstant();
    Path compilerOutput = writeSharedTableReferences();

    var checked =
        ContractSourceClosure.resolve(
            project, List.of(sourceRoot), List.of(mainClasses), graphQlDefinition(), Set.of());
    var uses = checked.stepUses().get("fixture.Stage#invoke()V");
    assertEquals(
        List.of("Create", "Inherited", "Literal", "Literal"),
        uses.directNames().stream().map(name -> name.value()).sorted().toList());
    assertEquals(5, uses.unresolvedCalls());

    var candidate =
        ContractApprovalFactory.inspect(
            inspectionInputs(
                sourceRoot,
                List.of(mainClasses),
                List.of(resources),
                output,
                () -> List.of(output),
                project.resolve("src/test/resources/topplecat/cases"),
                graphQlDefinition(),
                compilerOutput,
                new VerificationPolicy("0.0.4", true, true, true, true, 100)));

    var ready = assertInstanceOf(ContractApprovalFactory.Ready.class, candidate);
    assertEquals(
        2,
        ready.queries().byName().values().stream()
            .filter(QueryFiles.Proven.class::isInstance)
            .count());
    assertTrue(
        ready.approval().publicFiles().stream()
            .map(entry -> entry.path())
            .anyMatch(path -> path.endsWith("/Create.graphql")));
    assertTrue(
        ready.approval().publicFiles().stream()
            .map(entry -> entry.path())
            .anyMatch(path -> path.endsWith("/Literal.graphql")));
  }

  private Path writeGraphQlFixture(boolean includeUnsupportedReferences) throws Exception {
    Path sourceRoot = project.resolve("src/test/java");
    Path stage = sourceRoot.resolve("fixture/Stage.java");
    Files.createDirectories(stage.getParent());
    Path graphQlClient =
        sourceRoot.resolve("org/springframework/graphql/client/GraphQlClient.java");
    Files.createDirectories(graphQlClient.getParent());
    Files.writeString(
        graphQlClient,
        "package org.springframework.graphql.client; public interface GraphQlClient { "
            + "RequestSpec document(String document); RequestSpec documentName(String name); "
            + "interface RequestSpec {} interface BaseBuilder { BaseBuilder documentSource("
            + "org.springframework.graphql.support.DocumentSource source); } "
            + "interface Builder extends BaseBuilder {} }\n");
    Path support = sourceRoot.resolve("org/springframework/graphql/support");
    Files.createDirectories(support);
    Files.writeString(
        support.resolve("DocumentSource.java"),
        "package org.springframework.graphql.support; public interface DocumentSource {}\n");
    Files.createDirectories(stage.getParent());
    String extra =
        includeUnsupportedReferences
            ? "client.documentName(external.MainDocuments.NAME); "
                + "client.documentName(String.valueOf(\"Folded\")); "
                + "client.documentName(\"../Escape\"); "
                + "client.document(\"query Inline { inline }\"); "
                + "builder.documentSource(null); inheritedClient.documentName(\"Inherited\"); "
                + "Runnable deferred = () -> client.documentName(\"Lambda\"); "
                + "new Nested().call(); new Unrelated().documentName(\"Unrelated\");"
            : "";
    Files.writeString(
        stage,
        "package fixture; import org.springframework.graphql.client.GraphQlClient; "
            + "class Stage { private static final GraphQlClient client = null; "
            + "private static final GraphQlClient.Builder builder = null; "
            + "private static final CustomClient inheritedClient = null; "
            + "private static final String PREFIX = \"Cre\"; "
            + "void invoke() { client.documentName(\"Literal\"); "
            + "client.documentName(\"Literal\"); "
            + "client.documentName(PREFIX + \"ate\"); "
            + extra
            + " } void neverUsed() { client.documentName(\"Unused\"); } "
            + "class Nested { void call() { client.documentName(\"Nested\"); } } "
            + "static class Unrelated { String documentName(String name) { return name; } } }\n");
    Files.writeString(
        sourceRoot.resolve("fixture/Test.java"),
        "package fixture; interface CustomClient extends"
            + " org.springframework.graphql.client.GraphQlClient {} class Test { void accepts() {}"
            + " }\n");
    return sourceRoot;
  }

  private Path compileMainConstant() throws Exception {
    Path source = project.resolve("src/main/java/external/MainDocuments.java");
    Files.createDirectories(source.getParent());
    Files.writeString(
        source,
        "package external; public final class MainDocuments { "
            + "public static final String NAME = \"MainOnly\"; }\n");
    Path classes = project.resolve("build/classes/java/main");
    Files.createDirectories(classes);
    int result =
        ToolProvider.getSystemJavaCompiler()
            .run(null, null, null, "-d", classes.toString(), source.toString());
    assertEquals(0, result);
    return classes;
  }

  private ContractApprovalFactory.Candidate inspectGraphQl(
      Path sourceRoot, Path resources, Path output, List<Path> runtimeClasspath) throws Exception {
    return inspectGraphQl(
        sourceRoot,
        resources,
        output,
        runtimeClasspath,
        graphQlDefinition(),
        new VerificationPolicy("0.0.4", true, true, true, true, 100));
  }

  private ReviewerContractApproval approveWithoutQueryResources(
      Path publicSources, Path cases, ContractDefinition definition, VerificationPolicy policy) {
    var candidate =
        ContractApprovalFactory.inspect(
            new ContractApprovalFactory.InspectionInputs(
                project,
                List.of(publicSources),
                List.of(),
                new QueryFiles.ResourceInputs(project, List.of(), project, List::of),
                cases,
                definition,
                policy,
                SelectedSpecScope.empty(),
                project.resolve("build/topplecat/compiler")));
    return assertInstanceOf(ContractApprovalFactory.Ready.class, candidate).approval();
  }

  private ContractApprovalFactory.Candidate inspectGraphQl(
      Path sourceRoot,
      Path resources,
      Path output,
      List<Path> runtimeClasspath,
      ContractDefinition definition,
      VerificationPolicy policy)
      throws Exception {
    return ContractApprovalFactory.inspect(
        inspectionInputs(
            sourceRoot,
            List.of(),
            List.of(resources),
            output,
            () -> runtimeClasspath,
            project.resolve("src/test/resources/topplecat/cases"),
            definition,
            writeSharedTableReferences(),
            policy));
  }

  private ContractApprovalFactory.InspectionInputs inspectionInputs(
      Path sourceRoot,
      List<Path> compileClasspath,
      List<Path> resourceRoots,
      Path output,
      java.util.function.Supplier<? extends java.util.Collection<Path>> runtimeClasspath,
      Path cases,
      ContractDefinition definition,
      Path compilerOutput,
      VerificationPolicy policy) {
    return new ContractApprovalFactory.InspectionInputs(
        project,
        List.of(sourceRoot),
        compileClasspath,
        new QueryFiles.ResourceInputs(project, resourceRoots, output, runtimeClasspath),
        cases,
        definition,
        policy,
        io.github.samzhu.topplecat.core.SelectedSpecScope.empty(),
        compilerOutput);
  }

  private ContractDefinition graphQlDefinition() {
    return ContractDefinition.withComputedDigest(
        List.of(
            new AcceptanceContract(
                "AC-GRAPHQL",
                "GraphQL",
                new ScenarioTemplate(
                    "create",
                    "fixture.Test#accepts()V",
                    new SourceRef("Test.java", 1, 1),
                    List.of(
                        new StepTemplate(
                            "fixture.Stage#invoke()V",
                            StepPhase.WHEN,
                            List.of(new StepToken(StepTokenKind.PHASE, "WHEN")),
                            List.of(),
                            new SourceRef("Stage.java", 1, 1),
                            "fixture.Stage",
                            List.of(),
                            List.of())),
                    1,
                    List.of(new ScenarioStage(2, "fixture.Stage"))),
                List.of())));
  }

  private Path writeSharedTableReferences() throws Exception {
    Path compilerOutput = project.resolve("build/topplecat/compiler");
    Path references = compilerOutput.resolve("META-INF/topplecat/contracts/shared-tables.json");
    Files.createDirectories(references.getParent());
    Files.writeString(references, "{\"references\":{}}\n");
    return compilerOutput;
  }

  private static void writeQuery(Path resources, Path output, String name, String content)
      throws Exception {
    for (Path root : List.of(resources, output)) {
      Path file = root.resolve("graphql-documents/" + name + ".graphql");
      Files.createDirectories(file.getParent());
      Files.writeString(file, content);
    }
  }

  private static ContractDefinition credentialDefinition(String password) throws Exception {
    var json = JsonMapper.builder().build();
    CaseDefinition testCase =
        new CaseDefinition(
            "public",
            "AC-CREDENTIALS",
            CaseVisibility.PUBLIC,
            json.readTree("{\"password\":\"" + password + "\"}"),
            json.readTree("{\"status\":200}"));
    return ContractDefinition.withComputedDigest(
        List.of(
            new AcceptanceContract(
                "AC-CREDENTIALS",
                "Credentials",
                new ScenarioTemplate(
                    "scenario",
                    "fixture.Test#accepts()V",
                    new SourceRef("Fixture.java", 1, 1),
                    List.of(
                        new StepTemplate(
                            "fixture.Stage#step()V",
                            StepPhase.GIVEN,
                            List.of(new StepToken(StepTokenKind.PHASE, "GIVEN")),
                            List.of(),
                            new SourceRef("Fixture.java", 1, 1),
                            "fixture.Stage",
                            List.of(),
                            List.of())),
                    1,
                    List.of(new ScenarioStage(2, "fixture.Stage"))),
                List.of(testCase))));
  }
}

package io.github.samzhu.topplecat.gradle;

import io.github.samzhu.topplecat.core.ContractDefinition;
import io.github.samzhu.topplecat.core.ContractDefinitionJson;
import io.github.samzhu.topplecat.core.ReviewerContractApproval;
import io.github.samzhu.topplecat.core.VerificationPolicy;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Internal;

/** Shared managed-property contract for tasks that seal or compare a reviewer approval. */
interface ToppleCatApprovalInputs {
  @Internal
  DirectoryProperty getApprovalBuildRoot();

  @Internal
  ConfigurableFileCollection getApprovalPublicSourceRoots();

  @Internal
  ConfigurableFileCollection getApprovalCompileClasspath();

  @Internal
  DirectoryProperty getApprovalModuleDirectory();

  @Internal
  ConfigurableFileCollection getApprovalTestResourceRoots();

  @Internal
  DirectoryProperty getApprovalTestResourceOutputDirectory();

  @Internal
  ConfigurableFileCollection getApprovalTestRuntimeClasspath();

  @Internal
  ConfigurableFileCollection getApprovalMainClassDirectories();

  @Internal
  ConfigurableFileCollection getApprovalSchemaFiles();

  @Internal
  DirectoryProperty getApprovalSchemaRoot();

  @Internal
  ConfigurableFileCollection getApprovalGraphQlParserClasspath();

  @Internal
  DirectoryProperty getApprovalPublicCaseRoot();

  @Internal
  RegularFileProperty getApprovalDefinitionFile();

  @Internal
  Property<Boolean> getApprovalHiddenTestsEnabled();

  @Internal
  Property<Boolean> getApprovalExpectedConsumptionEnabled();

  @Internal
  Property<Boolean> getApprovalPropertyEnabled();

  @Internal
  Property<Boolean> getApprovalMutationEnabled();

  @Internal
  default ContractApprovalFactory.Candidate approvalCandidate() {
    ContractDefinition definition;
    try {
      definition =
          ContractDefinitionJson.read(
              Files.readString(getApprovalDefinitionFile().get().getAsFile().toPath()));
    } catch (IOException exception) {
      throw new IllegalStateException(
          "Cannot read checked ToppleCat contract definition: " + exception.getMessage(),
          exception);
    }
    VerificationPolicy policy =
        new VerificationPolicy(
            ToppleCatVersion.CURRENT,
            getApprovalHiddenTestsEnabled().get(),
            getApprovalExpectedConsumptionEnabled().get(),
            getApprovalPropertyEnabled().get(),
            getApprovalMutationEnabled().get());
    return ContractApprovalFactory.inspect(
        new ContractApprovalFactory.InspectionInputs(
            getApprovalBuildRoot().get().getAsFile().toPath(),
            getApprovalPublicSourceRoots().getFiles().stream().map(file -> file.toPath()).toList(),
            getApprovalCompileClasspath().getFiles().stream().map(file -> file.toPath()).toList(),
            new QueryFiles.ResourceInputs(
                getApprovalModuleDirectory().get().getAsFile().toPath(),
                getApprovalTestResourceRoots().getFiles().stream()
                    .map(file -> file.toPath())
                    .toList(),
                getApprovalTestResourceOutputDirectory().get().getAsFile().toPath(),
                () ->
                    getApprovalTestRuntimeClasspath().getFiles().stream()
                        .map(file -> file.toPath())
                        .toList()),
            getApprovalPublicCaseRoot().get().getAsFile().toPath(),
            definition,
            policy,
            io.github.samzhu.topplecat.core.SelectedSpecScope.empty(),
            getApprovalDefinitionFile()
                .get()
                .getAsFile()
                .toPath()
                .getParent()
                .resolve("compiler")));
  }

  @Internal
  default ReviewerContractApproval currentApproval() {
    ContractApprovalFactory.Candidate candidate = approvalCandidate();
    if (candidate instanceof ContractApprovalFactory.Ready ready) return ready.approval();
    throw ContractApprovalFactory.candidateException(candidate);
  }

  @Internal
  default ApiDescriptions.Inputs apiDescriptionInputs(boolean includeGraphQl) {
    return new ApiDescriptions.Inputs(
        getApprovalBuildRoot().get().getAsFile().toPath(),
        getApprovalModuleDirectory().get().getAsFile().toPath(),
        getApprovalPublicSourceRoots().getFiles().stream().map(File::toPath).toList(),
        getApprovalCompileClasspath().getFiles().stream().map(File::toPath).toList(),
        new QueryFiles.ResourceInputs(
            getApprovalModuleDirectory().get().getAsFile().toPath(),
            getApprovalTestResourceRoots().getFiles().stream().map(File::toPath).toList(),
            getApprovalTestResourceOutputDirectory().get().getAsFile().toPath(),
            () -> getApprovalTestRuntimeClasspath().getFiles().stream().map(File::toPath).toList()),
        getApprovalMainClassDirectories().getFiles().stream().map(File::toPath).toList(),
        getApprovalSchemaFiles().getFiles().stream().map(File::toPath).toList(),
        getApprovalSchemaRoot().get().getAsFile().toPath(),
        includeGraphQl
            ? getApprovalGraphQlParserClasspath().getFiles().stream().map(File::toPath).toList()
            : List.of());
  }
}

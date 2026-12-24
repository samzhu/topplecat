package io.github.samzhu.topplecat.gradle;

import io.github.samzhu.topplecat.core.ContractIntegrityResult;
import io.github.samzhu.topplecat.core.ContractIntegrityResultJson;
import io.github.samzhu.topplecat.core.EscrowManifest;
import io.github.samzhu.topplecat.core.EscrowService;
import io.github.samzhu.topplecat.core.EscrowState;
import io.github.samzhu.topplecat.core.EvidenceVerdict;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.TaskAction;

/** Fresh, run-scoped proof that the public contract still matches the reviewer-approved epoch. */
public abstract class ToppleCatContractIntegrityTask extends DefaultTask
    implements ToppleCatApprovalInputs {
  @Internal
  public abstract DirectoryProperty getProjectRoot();

  @OutputFile
  public abstract RegularFileProperty getResultFile();

  @TaskAction
  public void verifyIntegrity() {
    ContractIntegrityResult result;
    try {
      EscrowManifest manifest =
          new EscrowService().manifest(getProjectRoot().get().getAsFile().toPath());
      if (manifest.state() != EscrowState.HIDDEN) {
        throw new IllegalStateException(
            "Reviewer source is not hidden in its existing Mechanical Seal custody state.");
      }
      ContractApprovalFactory.Candidate candidate = approvalCandidate();
      result = ContractApprovalFactory.compare(manifest.approval(), candidate);
      if (candidate instanceof ContractApprovalFactory.Mismatch) {
        getLogger()
            .warn(
                "ToppleCat contract integrity found a changed GraphQL test resource. "
                    + "JUnit did not run and the existing Mechanical Seal was not updated.");
      } else if (candidate instanceof ContractApprovalFactory.Uncertain uncertain) {
        getLogger()
            .warn(
                "ToppleCat contract integrity could not verify GraphQL test resources. "
                    + uncertain.safeReason()
                    + " JUnit did not run and the existing Mechanical Seal was not updated.");
      } else {
        getLogger()
            .lifecycle(
                "ToppleCat Verify custody check reused the existing Mechanical Seal; reviewer "
                    + "source is hidden and approval was not updated.");
      }
    } catch (RuntimeException exception) {
      getLogger()
          .warn(
              "ToppleCat Verify could not use an existing Mechanical Seal. Run toppleCatSeal "
                  + "before Verify; Verify did not create or update reviewer approval.");
      result =
          new ContractIntegrityResult(
              ContractIntegrityResult.SCHEMA_VERSION,
              EvidenceVerdict.INCOMPLETE,
              null,
              null,
              List.of(),
              List.of(),
              List.of(),
              false,
              List.of());
    }
    write(result);
    getLogger().lifecycle("ToppleCat contract integrity: {}", result.verdict());
  }

  private void write(ContractIntegrityResult result) {
    Path output = getResultFile().get().getAsFile().toPath();
    try {
      Files.createDirectories(output.getParent());
      Files.writeString(
          output,
          ContractIntegrityResultJson.write(result),
          StandardOpenOption.CREATE,
          StandardOpenOption.TRUNCATE_EXISTING);
    } catch (IOException exception) {
      throw new GradleException(
          "Cannot write ToppleCat contract-integrity result "
              + output
              + ": "
              + exception.getMessage(),
          exception);
    }
  }

  static boolean passed(Path resultFile) {
    if (!Files.isRegularFile(resultFile)) {
      return false;
    }
    try {
      return ContractIntegrityResultJson.read(Files.readString(resultFile)).verdict()
          == EvidenceVerdict.PASS;
    } catch (IOException | RuntimeException ignored) {
      return false;
    }
  }
}

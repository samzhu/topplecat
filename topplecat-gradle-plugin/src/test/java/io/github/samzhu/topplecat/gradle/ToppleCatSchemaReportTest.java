package io.github.samzhu.topplecat.gradle;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.gradle.schema.SchemaInventory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ToppleCatSchemaReportTest {
  @TempDir Path temp;

  @Test
  void normalizedDefaultWarningsNameTheColumnWithoutClaimingOrPrintingInput() throws Exception {
    String warning =
        "public.user_account.created_at: observed default expression is normalized; compare with"
            + " migration intent (input omitted)";
    SchemaInventory inventory =
        new SchemaInventory(
            "test snapshot",
            List.of("public"),
            List.of(),
            Map.of("defaultWarnings", List.of(warning)),
            List.of());
    Path reportPath = temp.resolve("report.md");

    ToppleCatSchemaTask.writeReport(
        reportPath, inventory, List.of(), "complete; inspect generated Java");

    String report = Files.readString(reportPath);
    assertTrue(report.contains("## Normalized default expression warnings"), report);
    assertTrue(report.contains(warning), report);
    assertTrue(report.contains("does not preserve or claim the original SQL"), report);
    assertFalse(report.contains("CREATE DEFAULT"), report);
    assertFalse(report.contains("secret-default-value"), report);
  }
}

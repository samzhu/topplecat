package example;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.junit.As;
import io.github.samzhu.topplecat.junit.SpecColumn;
import io.github.samzhu.topplecat.junit.SpecConstraint;
import io.github.samzhu.topplecat.junit.SpecTable;
import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
import io.github.samzhu.topplecat.junit.ToppleCase;
import io.github.samzhu.topplecat.junit.ToppleScenario;
import io.github.samzhu.topplecat.junit.ToppleStage;
import io.github.samzhu.topplecat.junit.property.Generators;
import io.github.samzhu.topplecat.junit.property.PropertyTrials;
import io.github.samzhu.topplecat.junit.property.ToppleProperty;
import org.junit.jupiter.api.DisplayName;

/// ## Synthetic identity write refusal
///
/// This fixture documents the selected 0.4.0 API. It does not call an HTTP server or database.
@SpecTable(
    name = "user_account",
    title = "User account",
    columns = {
      @SpecColumn(
          name = "tenant_id",
          type = "VARCHAR(64)",
          nullable = false,
          description = "Tenant key"),
      @SpecColumn(name = "id", type = "VARCHAR(64)", nullable = false, description = "Account key"),
      @SpecColumn(
          name = "contact_email",
          type = "VARCHAR(254)",
          nullable = false,
          description = "Edited contact email")
    },
    constraints = {
      @SpecConstraint(
          name = "pk_user_account",
          kind = SpecConstraint.Kind.PRIMARY_KEY,
          columns = {"tenant_id", "id"})
    })
@SpecTable(
    name = "user_identity",
    title = "External identity",
    columns = {
      @SpecColumn(
          name = "tenant_id",
          type = "VARCHAR(64)",
          nullable = false,
          description = "Tenant key"),
      @SpecColumn(
          name = "account_id",
          type = "VARCHAR(64)",
          nullable = false,
          description = "Linked account key"),
      @SpecColumn(
          name = "issuer",
          type = "VARCHAR(255)",
          nullable = false,
          description = "Fictional provider"),
      @SpecColumn(
          name = "subject",
          type = "VARCHAR(255)",
          nullable = false,
          description = "Provider subject")
    },
    constraints = {
      @SpecConstraint(
          name = "fk_identity_account",
          kind = SpecConstraint.Kind.FOREIGN_KEY,
          columns = {"tenant_id", "account_id"},
          referencedTable = "user_account",
          referencedColumns = {"tenant_id", "id"}),
      @SpecConstraint(
          name = "uk_identity_subject",
          kind = SpecConstraint.Kind.UNIQUE,
          columns = {"issuer", "subject"})
    })
@DisplayName("Synthetic sign-in write refusal")
class IdentityAcceptanceTest {
  @ToppleAcceptanceTest("AC-IDENTITY-REFUSAL")
  @DisplayName("A refused identity write returns its expected response")
  public void refusesIdentityWrite(ToppleCase c, ToppleScenario scenario, IdentityStage identity) {
    scenario.given(identity).loads_profile(c.input("profile", Profile.class));
    scenario.when(identity).attempts_the_write();
    scenario.then(identity).response_matches(c);
  }

  @ToppleProperty("AC-IDENTITY-REFUSAL")
  @DisplayName("Refusal status codes are HTTP client or server errors")
  void refusalStatusIsAnError(PropertyTrials trials) {
    trials.forAll(Generators.integers(400, 599)).check(status -> assertTrue(status >= 400));
  }

  record Profile(String issuer, String subject, String email) {}

  record Response(int status, String code) {}

  static class IdentityStage extends ToppleStage {
    private Profile profile;
    private Response response;

    @As("Receive the provider profile for {profile.email}")
    void loads_profile(Profile profile) {
      this.profile = profile;
    }

    @As("Refuse the synthetic identity write")
    void attempts_the_write() {
      response = new Response(409, "IDENTITY_WRITE_REFUSED");
    }

    @As("Compare the response with the expected refusal")
    void response_matches(ToppleCase c) {
      c.verify("response", response);
    }
  }
}

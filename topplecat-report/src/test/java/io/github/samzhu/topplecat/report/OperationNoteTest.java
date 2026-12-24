package io.github.samzhu.topplecat.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.OperationInputBinding;
import io.github.samzhu.topplecat.core.OperationInputLocation;
import io.github.samzhu.topplecat.core.ToppleCatException;
import java.util.List;
import org.junit.jupiter.api.Test;

class OperationNoteTest {
  private static final OperationNote.Site SITE =
      new OperationNote.Site("AC-ONE", 0, "example.Stage#request()V", "create");

  @Test
  void limitsInterfaceProvenanceToOneSafePublicTypeAndMethod() {
    var slot = new OperationNote.Summary();
    var note =
        OperationNote.fromOpenApiInterface(SITE, slot, "Workspace", "WorkspaceApi", "add")
            .orElseThrow();
    assertEquals("WorkspaceApi#add", note.interfaceMethod());
    assertEquals(OperationNote.Origin.OPENAPI, note.origin());
    for (String name :
        List.of(
            "",
            "demo.Api",
            "Api$Nested",
            "a/b",
            "a#b",
            "token",
            "a()V",
            "a\u202eb",
            "<img>",
            "a".repeat(129))) {
      assertTrue(
          OperationNote.fromOpenApiInterface(SITE, slot, "Workspace", name, "add").isEmpty(), name);
      assertTrue(
          OperationNote.fromOpenApiInterface(SITE, slot, "Workspace", "Api", name).isEmpty(), name);
    }
    assertTrue(OperationNote.fromOpenApiInterface(SITE, slot, "<a>", "Api", "add").isEmpty());
    assertThrows(
        ToppleCatException.class,
        () -> OperationNote.requireInterfaceMethod(OperationNote.Origin.GRAPHQL, "Api#add"));
    assertThrows(
        ToppleCatException.class,
        () -> OperationNote.requireInterfaceMethod(OperationNote.Origin.OPENAPI, "demo.Api#add"));
  }

  @Test
  void createsOnlyPlainSafeNotesForValidAddressableSlots() {
    var summary =
        OperationNote.create(
                SITE,
                new OperationNote.Summary(),
                OperationNote.Origin.OPENAPI,
                "Create a workspace")
            .orElseThrow();
    var input =
        OperationNote.create(
                SITE,
                new OperationNote.Input(
                    new OperationInputBinding(
                        "title", OperationInputLocation.ARGUMENT, 0, "/inputs/title")),
                OperationNote.Origin.GRAPHQL,
                "Workspace name")
            .orElseThrow();

    assertEquals(SITE, summary.site());
    assertEquals("Create a workspace", summary.text());
    assertEquals(OperationNote.Origin.GRAPHQL, input.origin());
    assertEquals("title", ((OperationNote.Input) input.slot()).binding().name());
    assertTrue(
        OperationNote.create(
                SITE,
                new OperationNote.Expected("result", "/a.b/~0key~1x"),
                OperationNote.Origin.GRAPHQL,
                "Workspace identifier")
            .isPresent());
    assertTrue(
        OperationNote.create(
                SITE,
                new OperationNote.Observed("/result/role"),
                OperationNote.Origin.GRAPHQL,
                "Current role")
            .isPresent());
  }

  @Test
  void dropsUnsafeOrCredentialBearingTextAndSensitiveSlots() {
    var ordinary = new OperationNote.Summary();
    for (String unsafe :
        List.of(
            " ",
            "<b>Workspace</b>",
            "See https://docs.example/api",
            "See //docs.example/api",
            "See ftp://docs.example/api",
            "See mailto:docs@example.invalid",
            "See javascript:alert(1)",
            "See http:/docs.example/api",
            "See [API](https://docs.example/api",
            "See [API](unterminated",
            "Line\nbreak",
            "Hidden\u202eDirection",
            "Hidden\u200bFormat",
            "Authorization: Bearer synthetic-token",
            "password=synthetic-secret")) {
      assertTrue(
          OperationNote.create(SITE, ordinary, OperationNote.Origin.OPENAPI, unsafe).isEmpty(),
          unsafe);
    }
    assertTrue(OperationNote.create(SITE, ordinary, OperationNote.Origin.OPENAPI, null).isEmpty());
    assertTrue(
        OperationNote.create(null, ordinary, OperationNote.Origin.OPENAPI, "Workspace").isEmpty());
    assertTrue(
        OperationNote.create(
                SITE,
                new OperationNote.Input(
                    new OperationInputBinding(
                        "password", OperationInputLocation.BODY, 0, "/inputs/password")),
                OperationNote.Origin.OPENAPI,
                "Password")
            .isEmpty());
    assertTrue(
        OperationNote.create(
                SITE,
                new OperationNote.Input(
                    new OperationInputBinding(
                        "locale", OperationInputLocation.HEADER, 0, "/inputs/password/label")),
                OperationNote.Origin.OPENAPI,
                "Locale")
            .isEmpty());
    assertTrue(
        OperationNote.create(
                SITE,
                new OperationNote.Expected("oauth", "/code"),
                OperationNote.Origin.OPENAPI,
                "Callback code")
            .isEmpty());
    assertTrue(
        OperationNote.create(
                SITE,
                new OperationNote.Observed("/account/accessToken"),
                OperationNote.Origin.OPENAPI,
                "Access token")
            .isEmpty());
    assertTrue(
        OperationNote.create(
                SITE,
                new OperationNote.Expected("ordinary", "/accessToken"),
                OperationNote.Origin.OPENAPI,
                "Access token")
            .isEmpty());
    assertTrue(
        OperationNote.create(
                SITE,
                new OperationNote.Observed("/session/token/label"),
                OperationNote.Origin.OPENAPI,
                "Session label")
            .isEmpty());
    assertTrue(
        OperationNote.create(
                SITE,
                new OperationNote.Input(
                    new OperationInputBinding(
                        "locale\u202e", OperationInputLocation.HEADER, 0, "/inputs/locale")),
                OperationNote.Origin.OPENAPI,
                "Locale")
            .isEmpty());
    assertTrue(
        OperationNote.create(
                SITE,
                new OperationNote.Expected("result", "/a.b/~0key~1x"),
                OperationNote.Origin.OPENAPI,
                "Workspace identifier")
            .isPresent());
    assertTrue(
        OperationNote.create(SITE, ordinary, OperationNote.Origin.OPENAPI, "x".repeat(4097))
            .isEmpty());
  }

  @Test
  void validatesSitesAndJsonPointersAtConstruction() {
    assertThrows(
        ToppleCatException.class, () -> new OperationNote.Site("AC-ONE", -1, "step()V", "create"));
    assertThrows(
        ToppleCatException.class, () -> new OperationNote.Expected("result", "/bad~2pointer"));
    assertThrows(ToppleCatException.class, () -> new OperationNote.Observed("relative/path"));
  }

  @Test
  void removesEveryConflictedPositionAndReturnsStableImmutableResults() {
    var summary = new OperationNote.Summary();
    var conflictedOne = note(SITE, summary, OperationNote.Origin.OPENAPI, "Workspace");
    var conflictedTwo = note(SITE, summary, OperationNote.Origin.GRAPHQL, "Project");
    var uniqueSite = new OperationNote.Site("AC-TWO", 1, "example.Stage#request()V", "create");
    var unique =
        note(
            uniqueSite,
            new OperationNote.Observed("/id"),
            OperationNote.Origin.OPENAPI,
            "Identifier");
    var input =
        note(
            SITE,
            new OperationNote.Input(
                new OperationInputBinding(
                    "title", OperationInputLocation.ARGUMENT, 0, "/inputs/title")),
            OperationNote.Origin.GRAPHQL,
            "Name");

    List<OperationNote> result =
        OperationNote.unambiguous(List.of(conflictedTwo, unique, input, conflictedOne));

    assertEquals(List.of(input, unique), result);
    assertFalse(result.contains(conflictedOne));
    assertThrows(UnsupportedOperationException.class, () -> result.add(unique));
  }

  private static OperationNote note(
      OperationNote.Site site, OperationNote.Slot slot, OperationNote.Origin origin, String text) {
    return OperationNote.create(site, slot, origin, text).orElseThrow();
  }
}

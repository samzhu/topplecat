package io.github.samzhu.topplecat.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.core.OperationInputBinding;
import io.github.samzhu.topplecat.core.OperationInputLocation;
import io.github.samzhu.topplecat.core.OperationTemplate;
import io.github.samzhu.topplecat.report.OperationNote;
import io.github.samzhu.topplecat.report.OperationNote.Expected;
import io.github.samzhu.topplecat.report.OperationNote.Input;
import io.github.samzhu.topplecat.report.OperationNote.Origin;
import io.github.samzhu.topplecat.report.OperationNote.Site;
import io.github.samzhu.topplecat.report.OperationNote.Summary;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class OpenApiDescriptionsTest {
  private final List<Path> temporaryDirectories = new ArrayList<>();

  @AfterEach
  void removeFixtures() throws IOException {
    for (Path directory : temporaryDirectories) {
      try (var paths = Files.walk(directory)) {
        for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) {
          Files.deleteIfExists(path);
        }
      }
    }
  }

  @Test
  void reusesOneRouteDescriptionWithoutCombiningTheTwoExpectedResults() throws Exception {
    Path classes = compile(fixtureSources());
    List<SelectedOperation> operations =
        List.of(
            selected("before", "GET", "/api/v1/me", "", new Summary(), new Expected("before", "")),
            selected("after", "GET", "/api/v1/me", "", new Summary(), new Expected("after", "")),
            selected(
                "sign-in",
                "POST",
                "/api/v1/session",
                "application/x-www-form-urlencoded",
                new Summary(),
                input("username", OperationInputLocation.FORM)));

    List<OperationNote> notes = OpenApiDescriptions.matchForReview(operations, List.of(classes));

    assertEquals(
        List.of("before:查詢自己的身分", "sign-in:送出登入表單", "after:查詢自己的身分"),
        notes.stream()
            .filter(note -> note.slot() instanceof Summary)
            .map(note -> note.site().operationId() + ":" + note.text())
            .toList());
    assertTrue(
        notes.stream()
            .anyMatch(note ->
                note.site().operationId().equals("sign-in")
                    && note.slot() instanceof Input
                    && note.text().equals("登入帳號")));
    assertFalse(notes.stream().anyMatch(note -> note.slot() instanceof Expected));
    assertFalse(System.getProperties().containsKey("fixture.controller.initialized"));
  }

  @Test
  void appliesAPrefixOnlyToTheRegisteredSiteAndExactCompiledHandler() throws Exception {
    Path classes = compile(fixtureSources());
    String handler = "fixture.Routes#me()Lorg/springframework/http/ResponseEntity;";
    var before = selected("before", "GET", "/tenant/api/v1/me", "", new Summary());
    var after =
        selected(
            "after",
            "GET",
            "/tenant/api/v1/me",
            "",
            new Summary(),
            new OperationNote.Observed("/username"));
    var unrelated = selected("other", "GET", "/tenant/accounts", "", new Summary());
    var selected = List.of(before, after, unrelated);
    assertTrue(OpenApiDescriptions.matchForReview(selected, List.of(classes)).isEmpty());

    var notes =
        OpenApiDescriptions.matchForVerification(
            selected, List.of(classes), Map.of(after.site(), handler, unrelated.site(), handler));
    assertEquals(List.of("查詢自己的身分", "登入帳號"), notes.stream().map(OperationNote::text).toList());
    assertTrue(notes.stream().allMatch(note -> note.site().equals(after.site())));
    assertTrue(
        OpenApiDescriptions.matchForVerification(
                selected,
                List.of(classes),
                Map.of(after.site(), "fixture.Routes#me()Lfixture/Profile;"))
            .isEmpty());

    var direct = selected("before", "GET", "/api/v1/me", "", new Summary());
    for (String conflict :
        List.of("", "fixture.Other#me()Lorg/springframework/http/ResponseEntity;")) {
      assertTrue(
          OpenApiDescriptions.matchForVerification(
                  List.of(direct), List.of(classes), Map.of(direct.site(), conflict))
              .isEmpty());
    }
    assertFalse(System.getProperties().containsKey("fixture.controller.initialized"));
  }

  @Test
  void matchesHeaderAndBodyFieldsButDoesNotTurnResponseExamplesIntoExpectations() throws Exception {
    Path classes = compile(fixtureSources());
    SelectedOperation create =
        selected(
            "create",
            "POST",
            "/api/v1/workspaces",
            "application/json",
            new Summary(),
            input("X-Locale", OperationInputLocation.HEADER),
            input("name", OperationInputLocation.BODY),
            new Expected("create", "/id"));

    List<OperationNote> notes =
        OpenApiDescriptions.matchForReview(List.of(create), List.of(classes));

    assertTrue(
        notes.stream()
            .anyMatch(note ->
                note.slot() instanceof Input input
                    && input.binding().name().equals("X-Locale")
                    && note.text().equals("顯示語系")));
    assertTrue(
        notes.stream()
            .anyMatch(note ->
                note.slot() instanceof Input input
                    && input.binding().name().equals("name")
                    && note.text().equals("工作區名稱")));
    assertTrue(
        notes.stream()
            .anyMatch(note -> note.slot() instanceof Expected && note.text().equals("工作區識別碼")));
    assertFalse(notes.stream().anyMatch(note -> note.text().contains("EXAMPLE_ONLY")));
  }

  @Test
  void matchesBodyNamesIndependentlyOfCasePointerOrArgumentIndex() throws Exception {
    Path classes = compile(fixtureSources());
    List<SelectedOperation> operations =
        List.of(
            selected(
                "create-name",
                "POST",
                "/api/v1/workspaces",
                "application/json",
                input("name", OperationInputLocation.BODY, 1, "/inputs/name")),
            selected(
                "create-original-name",
                "POST",
                "/api/v1/workspaces",
                "application/json",
                input("name", OperationInputLocation.BODY, 7, "/inputs/originalBusinessName")),
            selected(
                "create-header",
                "POST",
                "/api/v1/workspaces",
                "application/json",
                input("name", OperationInputLocation.HEADER, 1, "/inputs/name")),
            selected(
                "create-wrong-field",
                "POST",
                "/api/v1/workspaces",
                "application/json",
                input("title", OperationInputLocation.BODY, 1, "/inputs/name")),
            selected(
                "create-alias",
                "POST",
                "/api/v1/workspaces",
                "application/json",
                input("body.name", OperationInputLocation.BODY, 1, "/inputs/name")));

    List<OperationNote> notes = OpenApiDescriptions.matchForReview(operations, List.of(classes));

    assertEquals(
        List.of("create-name", "create-original-name"),
        notes.stream()
            .filter(note -> note.slot() instanceof Input && note.text().equals("工作區名稱"))
            .map(note -> note.site().operationId())
            .toList());
  }

  @Test
  void dependencyClassesWithoutApiDescriptionsProduceNoNotes() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put("fixture.ApiDoc", "package fixture; class ApiDoc {}");
    sources.put("fixture.Profile", "package fixture; record Profile(String username) {}");
    sources.put("fixture.Workspace", "package fixture; record Workspace(String id) {}");
    sources.put("fixture.CreateRequest", "package fixture; record CreateRequest(String name) {}");
    sources.put(
        "fixture.Routes",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        import org.springframework.http.ResponseEntity;
        @RestController @RequestMapping("/api/v1") class Routes {
          @GetMapping(path="/me", produces="application/json") ResponseEntity<Profile> me() { return null; }
          @PostMapping(path="/session", consumes="application/x-www-form-urlencoded")
          void signIn(@RequestParam("username") String username) {}
          @PostMapping(path="/workspaces", consumes="application/json")
          Workspace create(@RequestHeader("X-Locale") String locale, @RequestBody CreateRequest body) { return null; }
        }
        """);
    Path classes = compile(sources);

    List<OperationNote> notes =
        OpenApiDescriptions.matchForReview(
            List.of(
                selected(
                    "before",
                    "GET",
                    "/api/v1/me",
                    "",
                    new Summary(),
                    new Expected("before", "/username")),
                selected(
                    "sign-in",
                    "POST",
                    "/api/v1/session",
                    "application/x-www-form-urlencoded",
                    new Summary(),
                    input("username", OperationInputLocation.FORM))),
            List.of(classes));

    assertTrue(notes.isEmpty());
  }

  @Test
  void omitsHiddenAmbiguousDynamicMismatchedAndUnsafeDescriptions() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.ApiDoc",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.*;
        import io.swagger.v3.oas.annotations.info.Info;
        @OpenAPIDefinition(info = @Info(title = "Accounts")) class ApiDoc {}
        """);
    sources.put(
        "fixture.Routes",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        import org.springframework.http.ResponseEntity;
        import io.swagger.v3.oas.annotations.*;
        @RestController @RequestMapping("/api/v1") class Routes {
          @GetMapping("/hidden") @Hidden @Operation(summary="隱藏摘要") String hidden() { return ""; }
          @GetMapping("/duplicate") @Operation(summary="候選一") String one() { return ""; }
          @GetMapping("/duplicate") @Operation(summary="候選二") String two() { return ""; }
          @GetMapping("/{id}") @Operation(summary="動態摘要") String dynamic() { return ""; }
          @GetMapping("/unsafe") @Operation(summary="<script>bad()</script>") String unsafe() { return ""; }
        }
        """);
    Path classes = compile(sources);

    assertTrue(
        OpenApiDescriptions.matchForReview(
                List.of(
                    selected("hidden", "GET", "/api/v1/hidden", "", new Summary()),
                    selected("duplicate", "GET", "/api/v1/duplicate", "", new Summary()),
                    selected("dynamic", "GET", "/api/v1/42", "", new Summary()),
                    selected("unsafe", "GET", "/api/v1/unsafe", "", new Summary()),
                    selected("wrong-target", "GET", "/api/v1/me", "", new Summary())),
                List.of(classes))
            .isEmpty());
  }

  @Test
  void omitsRoutesHiddenOnTheClassOrMethod() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.HiddenRoutes",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        import io.swagger.v3.oas.annotations.*;
        @RestController @RequestMapping("/api/v1") class HiddenRoutes {
          @GetMapping("/class-hidden") @Operation(summary="Class hidden") @Hidden String hiddenByAnnotation() { return ""; }
          @GetMapping("/method-hidden") @Operation(summary="Method hidden", hidden=true) String hiddenByOperation() { return ""; }
        }
        @RestController @RequestMapping("/api/v1") @Operation(hidden=true)
        class HiddenController {
          @GetMapping("/type-hidden") @Operation(summary="Type hidden") String hiddenByOperation() { return ""; }
        }
        @RestController @RequestMapping("/api/v1") @Hidden
        class SwaggerHiddenController {
          @GetMapping("/hidden-class") @Operation(summary="Hidden class") String hiddenByAnnotation() { return ""; }
        }
        @RestController @RequestMapping("/api/v1") class VisibleShadow {
          @GetMapping("/hidden-class") @Operation(summary="Visible shadow") String shadow() { return ""; }
        }
        """);
    Path classes = compile(sources);

    List<OperationNote> notes =
        OpenApiDescriptions.matchForReview(
            List.of(
                selected("class-hidden", "GET", "/api/v1/class-hidden", "", new Summary()),
                selected("method-hidden", "GET", "/api/v1/method-hidden", "", new Summary()),
                selected("type-hidden", "GET", "/api/v1/type-hidden", "", new Summary()),
                selected("hidden-class", "GET", "/api/v1/hidden-class", "", new Summary())),
            List.of(classes));

    assertTrue(notes.isEmpty(), notes.toString());
  }

  @Test
  void omitsDescriptionsForHiddenRecordTypes() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.Profile",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.Hidden;
        @Hidden record Profile(String username) {}
        """);
    sources.put(
        "fixture.CreateRequest",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.media.Schema;
        @Schema(hidden=true) record CreateRequest(String name) {}
        """);
    Path classes = compile(sources);

    List<OperationNote> notes =
        OpenApiDescriptions.matchForReview(
            List.of(
                selected("before", "GET", "/api/v1/me", "", new Expected("before", "/username")),
                selected(
                    "create",
                    "POST",
                    "/api/v1/workspaces",
                    "application/json",
                    input("name", OperationInputLocation.BODY))),
            List.of(classes));

    assertTrue(notes.isEmpty(), notes.toString());
  }

  @Test
  void omitsRecordDescriptionsWhenSwaggerNamesConflictWithJavaComponents() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.Profile",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.media.Schema;
        record Profile(@Schema(name="displayName", description="Wrong response field") String username) {}
        """);
    sources.put(
        "fixture.CreateRequest",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.media.Schema;
        record CreateRequest(@Schema(name="label", description="Wrong request field") String name) {}
        """);
    Path classes = compile(sources);

    List<OperationNote> notes =
        OpenApiDescriptions.matchForReview(
            List.of(
                selected("before", "GET", "/api/v1/me", "", new Expected("before", "/username")),
                selected(
                    "create",
                    "POST",
                    "/api/v1/workspaces",
                    "application/json",
                    input("name", OperationInputLocation.BODY))),
            List.of(classes));

    assertTrue(notes.isEmpty(), notes.toString());
  }

  @Test
  void respectsParameterLocationContentTypeAndUnknownSerialization() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.Profile",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.media.Schema;
        import com.fasterxml.jackson.annotation.JsonProperty;
        record Profile(@Schema(description="不可安全對位") @JsonProperty("display_name") String username) {}
        """);
    Path classes = compile(sources);

    List<OperationNote> formNotes =
        OpenApiDescriptions.matchForReview(
            List.of(
                selected(
                    "sign-in",
                    "POST",
                    "/api/v1/session",
                    "application/x-www-form-urlencoded",
                    input("username", OperationInputLocation.FORM))),
            List.of(classes));
    List<OperationNote> queryNotes =
        OpenApiDescriptions.matchForReview(
            List.of(
                selected(
                    "sign-in",
                    "POST",
                    "/api/v1/session",
                    "application/x-www-form-urlencoded",
                    input("username", OperationInputLocation.QUERY))),
            List.of(classes));
    List<OperationNote> wrongContentType =
        OpenApiDescriptions.matchForReview(
            List.of(
                selected("sign-in", "POST", "/api/v1/session", "application/json", new Summary())),
            List.of(classes));
    List<OperationNote> unknownSerialization =
        OpenApiDescriptions.matchForReview(
            List.of(
                selected("before", "GET", "/api/v1/me", "", new Expected("before", "/username"))),
            List.of(classes));

    assertTrue(formNotes.stream().anyMatch(note -> note.text().equals("登入帳號")));
    assertTrue(queryNotes.isEmpty());
    assertTrue(wrongContentType.isEmpty());
    assertTrue(unknownSerialization.isEmpty(), unknownSerialization.toString());
  }

  @Test
  void omitsConditionalAndInheritedRoutes() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.BaseController",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        import io.swagger.v3.oas.annotations.Operation;
        class BaseController {
          @GetMapping("/inherited") @Operation(summary="繼承摘要") String inherited() { return ""; }
        }
        """);
    sources.put(
        "fixture.ConditionalController",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        import io.swagger.v3.oas.annotations.Operation;
        @RestController @RequestMapping("/api/v1") @org.springframework.context.annotation.Profile("active")
        class ConditionalController {
          @GetMapping("/conditional") @Operation(summary="條件摘要") String route() { return ""; }
        }
        """);
    sources.put(
        "fixture.ProfiledMethodController",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        import io.swagger.v3.oas.annotations.Operation;
        @RestController @RequestMapping("/api/v1") class ProfiledMethodController {
          @GetMapping("/conditional-method") @org.springframework.context.annotation.Profile("active")
          @Operation(summary="條件方法摘要") String route() { return ""; }
        }
        """);
    sources.put(
        "org.springframework.context.annotation.Conditional",
        """
        package org.springframework.context.annotation;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.TYPE,ElementType.METHOD})
        public @interface Conditional { Class<?>[] value() default {}; }
        """);
    sources.put(
        "fixture.ConditionalBean",
        """
        package fixture;
        class BeanCondition {}
        """);
    sources.put(
        "fixture.ConditionalController2",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        import io.swagger.v3.oas.annotations.Operation;
        @RestController @RequestMapping("/api/v1")
        @org.springframework.context.annotation.Conditional(BeanCondition.class)
        class ConditionalController2 {
          @GetMapping("/conditional-bean") @Operation(summary="Bean conditional") String route() { return ""; }
        }
        """);
    sources.put(
        "fixture.InheritedController",
        """
        package fixture;
        import org.springframework.web.bind.annotation.RestController;
        @RestController class InheritedController extends BaseController {}
        """);
    Path classes = compile(sources);

    List<OperationNote> notes =
        OpenApiDescriptions.matchForReview(
            List.of(
                selected("conditional", "GET", "/api/v1/conditional", "", new Summary()),
                selected(
                    "conditional-method", "GET", "/api/v1/conditional-method", "", new Summary()),
                selected("conditional-bean", "GET", "/api/v1/conditional-bean", "", new Summary()),
                selected("inherited", "GET", "/inherited", "", new Summary())),
            List.of(classes));
    assertTrue(notes.isEmpty(), notes.toString());
  }

  @Test
  void skipsAllRestNotesWhenMultipleOpenApiTitlesCouldMatchTheTarget() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.billing.ApiDoc",
        """
        package fixture.billing;
        import io.swagger.v3.oas.annotations.OpenAPIDefinition;
        import io.swagger.v3.oas.annotations.info.Info;
        @OpenAPIDefinition(info=@Info(title="Billing")) class ApiDoc {}
        """);
    sources.put(
        "fixture.billing.Routes",
        """
        package fixture.billing;
        import org.springframework.web.bind.annotation.*;
        import io.swagger.v3.oas.annotations.Operation;
        @RestController @RequestMapping("/api/v1") class Routes {
          @GetMapping("/me") @Operation(summary="Billing identity") String me() { return ""; }
        }
        """);
    Path classes = compile(sources);

    List<OperationNote> notes =
        OpenApiDescriptions.matchForReview(
            List.of(selected("me", "GET", "/api/v1/me", "", new Summary())), List.of(classes));

    assertTrue(notes.isEmpty(), notes.toString());
  }

  @Test
  void blankOpenApiTitleDoesNotEnableTheNoTitleFallback() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.ApiDoc",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.OpenAPIDefinition;
        import io.swagger.v3.oas.annotations.info.Info;
        @OpenAPIDefinition(info=@Info(title=" ")) class ApiDoc {}
        """);
    Path classes = compile(sources);

    List<OperationNote> notes =
        OpenApiDescriptions.matchForReview(
            List.of(selected("before", "GET", "/api/v1/me", "", new Summary())), List.of(classes));
    assertTrue(notes.isEmpty(), notes.toString());
  }

  @Test
  void allowsUniqueMatchingWhenTheModuleHasNoOpenApiTitle() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put("fixture.ApiDoc", "package fixture; class ApiDoc {}");
    Path classes = compile(sources);

    List<OperationNote> notes =
        OpenApiDescriptions.matchForReview(
            List.of(selected("before", "GET", "/api/v1/me", "", new Summary())), List.of(classes));

    assertEquals(List.of("查詢自己的身分"), notes.stream().map(OperationNote::text).toList());
  }

  @Test
  void neverAttributesRestTextToAnOperationWithABlankTarget() throws Exception {
    Path classes = compile(fixtureSources());

    List<OperationNote> notes =
        OpenApiDescriptions.matchForReview(
            List.of(
                new SelectedOperation(
                    new Site("AC-REST-001", 0, "fixture.Step#before", "before"),
                    new OperationTemplate(
                        "before", "", "GET", "/api/v1/me", "", "", List.of("before"), List.of()),
                    Set.of(new Summary()))),
            List.of(classes));

    assertTrue(notes.isEmpty(), notes.toString());
  }

  @Test
  void honorsStaticPostMappingsAndOmitsConditionalRouteShadows() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.Routes",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        import io.swagger.v3.oas.annotations.Operation;
        @RestController @RequestMapping(path="/api/v1", consumes="application/json") class Routes {
          @RequestMapping(value="/explicit", method=RequestMethod.POST)
          @Operation(summary="Explicit post") String explicit() { return ""; }
          @RequestMapping(path="/implicit")
          @Operation(summary="Implicit post") String implicit() { return ""; }
          @PostMapping(path="/conditional", headers="X-Mode=on")
          @Operation(summary="Conditional post") String conditional() { return ""; }
          @PostMapping(path="/conditional", consumes="application/json")
          @Operation(summary="Unconditional shadow") String shadowed() { return ""; }
        }
        """);
    Path classes = compile(sources);

    List<OperationNote> notes =
        OpenApiDescriptions.matchForReview(
            List.of(
                selected("explicit", "POST", "/api/v1/explicit", "application/json", new Summary()),
                selected("implicit", "POST", "/api/v1/implicit", "application/json", new Summary()),
                selected(
                    "conditional",
                    "POST",
                    "/api/v1/conditional",
                    "application/json",
                    new Summary())),
            List.of(classes));

    assertEquals(
        List.of("Explicit post", "Implicit post"),
        notes.stream()
            .filter(note -> note.slot() instanceof Summary)
            .map(OperationNote::text)
            .toList());
  }

  @Test
  void omitsStaticRouteNotesWhenAPathPatternCanShadowTheSelectedPath() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.Routes",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        import io.swagger.v3.oas.annotations.Operation;
        @RestController @RequestMapping("/api/v1") class Routes {
          @GetMapping("/me") @Operation(summary="Static identity") String me() { return ""; }
          @GetMapping("/{name}") @Operation(summary="Dynamic identity") String dynamic() { return ""; }
        }
        """);
    Path classes = compile(sources);

    List<OperationNote> notes =
        OpenApiDescriptions.matchForReview(
            List.of(selected("before", "GET", "/api/v1/me", "", new Summary())), List.of(classes));
    assertTrue(notes.isEmpty(), notes.toString());
  }

  @Test
  void rejectsConflictingPathAliasesAndControllerLevelHeaderOrParameterConditions()
      throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.Routes",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        import io.swagger.v3.oas.annotations.Operation;
        @RestController @RequestMapping("/api/v1") class Routes {
          @RequestMapping(path="/selected", value="/other", method=RequestMethod.POST)
          @Operation(summary="Conflicting path aliases") String aliases() { return ""; }
        }
        @RestController @RequestMapping(path="/api/v1", headers="X-Mode=on")
        class HeaderRoutes {
          @PostMapping("/header-conditional") @Operation(summary="Conditional class header") String route() { return ""; }
        }
        @RestController @RequestMapping(path="/api/v1", params="mode=on")
        class ParameterRoutes {
          @PostMapping("/param-conditional") @Operation(summary="Conditional class parameter") String route() { return ""; }
        }
        @RestController @RequestMapping(path="/api/v1", method=RequestMethod.DELETE)
        class DeleteRoutes {
          @PostMapping("/delete-only") @Operation(summary="Must not match POST") String route() { return ""; }
        }
        """);
    Path classes = compile(sources);

    assertTrue(
        OpenApiDescriptions.matchForReview(
                List.of(
                    selected("aliases", "POST", "/api/v1/selected", "", new Summary()),
                    selected("header", "POST", "/api/v1/header-conditional", "", new Summary()),
                    selected("params", "POST", "/api/v1/param-conditional", "", new Summary()),
                    selected("delete", "POST", "/api/v1/delete-only", "", new Summary())),
                List.of(classes))
            .isEmpty());
  }

  @Test
  void refusesToExpandMoreThanTheRouteBudget() throws Exception {
    String paths =
        java.util.stream.IntStream.range(0, 201)
            .mapToObj(index -> "\"/p" + index + "\"")
            .collect(java.util.stream.Collectors.joining(","));
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.Routes",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        @RestController @RequestMapping(path={%s}) class Routes {
          @GetMapping(path={%s}) String route() { return ""; }
        }
        """
            .formatted(paths, paths));
    Path classes = compile(sources);

    assertTrue(
        OpenApiDescriptions.matchForReview(
                List.of(selected("route", "GET", "/p1/p2", "", new Summary())), List.of(classes))
            .isEmpty());
  }

  @Test
  void describesEveryRepeatedOperationForTheSameRoute() throws Exception {
    Path classes = compile(fixtureSources());
    List<SelectedOperation> selected =
        java.util.stream.IntStream.range(0, 317)
            .mapToObj(index -> selected("scale-" + index, "GET", "/api/v1/me", "", new Summary()))
            .toList();

    List<OperationNote> notes = OpenApiDescriptions.matchForReview(selected, List.of(classes));

    assertEquals(317, notes.size());
    assertEquals(317, notes.stream().map(note -> note.site().operationId()).distinct().count());
    assertTrue(notes.stream().allMatch(note -> note.text().equals("查詢自己的身分")));
  }

  @Test
  void omitsNotesWhenDistinctRouteComparisonsExceedTheComparisonBudget() throws Exception {
    String paths =
        java.util.stream.IntStream.range(0, 317)
            .mapToObj(index -> "\"/route" + index + "\"")
            .collect(java.util.stream.Collectors.joining(","));
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.Routes",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        import io.swagger.v3.oas.annotations.Operation;
        @RestController @RequestMapping("/api/v1") class Routes {
          @GetMapping(path={%s}) @Operation(summary="查詢自己的身分") String me() { return ""; }
        }
        """
            .formatted(paths));
    Path classes = compile(sources);
    List<SelectedOperation> selected =
        java.util.stream.IntStream.range(0, 317)
            .mapToObj(index ->
                selected("route-scale-" + index, "GET", "/api/v1/route" + index, "", new Summary()))
            .toList();

    assertTrue(OpenApiDescriptions.matchForReview(selected, List.of(classes)).isEmpty());
  }

  @Test
  void refusesDescriptionsWhenRecordSerializationOrSchemaIdentityIsUnknown() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.Profile",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.media.Schema;
        import com.fasterxml.jackson.annotation.JsonProperty;
        record Profile(@Schema(description="隱藏角色", hidden=true) String username,
                       @Schema(description="可見角色") String role) {
          @JsonProperty("display_name") public String role() { return role; }
        }
        """);
    sources.put(
        "fixture.CreateRequest",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.media.Schema;
        import com.fasterxml.jackson.annotation.JsonProperty;
        record CreateRequest(@Schema(description="隱藏名稱", hidden=true) String name) {
          @JsonProperty("renamed") public String name() { return name; }
        }
        """);
    sources.put(
        "fixture.DirectRequest",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.media.Schema;
        import com.fasterxml.jackson.annotation.JsonProperty;
        record DirectRequest(@Schema(description="改名的值") @JsonProperty("renamed") String name) {}
        """);
    sources.put(
        "fixture.HiddenParameterRequest",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.Parameter;
        import io.swagger.v3.oas.annotations.media.Schema;
        record HiddenParameterRequest(@Schema(description="隱藏參數")
            @Parameter(hidden=true) String name) {}
        """);
    sources.put(
        "fixture.ExtraRoutes",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        @RestController @RequestMapping("/api/v1") class ExtraRoutes {
          @PostMapping(path="/direct", consumes="application/json")
          void direct(@RequestBody DirectRequest body) {}
          @PostMapping(path="/hidden", consumes="application/json")
          void hidden(@RequestBody HiddenParameterRequest body) {}
        }
        """);
    sources.put(
        "fixture.Workspace",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.media.Schema;
        record Workspace(@Schema(description="隱藏識別碼", hidden=true) String id) {}
        """);
    Path classes = compile(sources);

    List<OperationNote> notes =
        OpenApiDescriptions.matchForReview(
            List.of(
                selected("before", "GET", "/api/v1/me", "", new Expected("before", "/username")),
                selected("before", "GET", "/api/v1/me", "", new Expected("before", "/role")),
                selected(
                    "create",
                    "POST",
                    "/api/v1/workspaces",
                    "application/json",
                    new Expected("create", "/id")),
                selected(
                    "create",
                    "POST",
                    "/api/v1/workspaces",
                    "application/json",
                    input("name", OperationInputLocation.BODY)),
                selected(
                    "direct",
                    "POST",
                    "/api/v1/direct",
                    "application/json",
                    input("name", OperationInputLocation.BODY)),
                selected(
                    "hidden",
                    "POST",
                    "/api/v1/hidden",
                    "application/json",
                    input("name", OperationInputLocation.BODY))),
            List.of(classes));

    assertTrue(notes.isEmpty(), notes.toString());
  }

  @Test
  void resolvesRequestParamOnlyWhenItsDeclaredLocationIsUnambiguous() throws Exception {
    Path classes = compile(fixtureSources());
    List<OperationNote> query =
        OpenApiDescriptions.matchForReview(
            List.of(
                selected(
                    "search",
                    "GET",
                    "/api/v1/search",
                    "",
                    input("q", OperationInputLocation.QUERY))),
            List.of(classes));
    List<OperationNote> form =
        OpenApiDescriptions.matchForReview(
            List.of(
                selected(
                    "sign-in",
                    "POST",
                    "/api/v1/session",
                    "application/x-www-form-urlencoded",
                    input("username", OperationInputLocation.FORM))),
            List.of(classes));

    assertTrue(query.stream().anyMatch(note -> note.text().equals("搜尋文字")));
    assertTrue(form.stream().anyMatch(note -> note.text().equals("登入帳號")));
  }

  @Test
  void omitsSwaggerParameterMetadataThatConflictsWithSpringBinding() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.Routes",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        import io.swagger.v3.oas.annotations.*;
        @RestController @RequestMapping("/api/v1") class Routes {
          @PostMapping(path="/session", consumes="application/x-www-form-urlencoded")
          @Operation(summary="Sign in")
          void signIn(@RequestParam("username")
              @Parameter(name="password", in=ParameterIn.QUERY, description="錯誤欄位") String username) {}
        }
        """);
    Path classes = compile(sources);

    List<OperationNote> notes =
        OpenApiDescriptions.matchForReview(
            List.of(
                selected(
                    "sign-in",
                    "POST",
                    "/api/v1/session",
                    "application/x-www-form-urlencoded",
                    input("username", OperationInputLocation.FORM))),
            List.of(classes));

    assertTrue(notes.isEmpty());
  }

  @Test
  void omitsHiddenSwaggerParameters() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.Routes",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        import io.swagger.v3.oas.annotations.*;
        @RestController @RequestMapping("/api/v1") class Routes {
          @PostMapping(path="/session", consumes="application/x-www-form-urlencoded")
          void signIn(@RequestParam("username")
              @Parameter(hidden=true, description="Private account") String username) {}
        }
        """);
    Path classes = compile(sources);

    assertTrue(
        OpenApiDescriptions.matchForReview(
                List.of(
                    selected(
                        "sign-in",
                        "POST",
                        "/api/v1/session",
                        "application/x-www-form-urlencoded",
                        input("username", OperationInputLocation.FORM))),
                List.of(classes))
            .isEmpty());
  }

  @Test
  void doesNotUnwrapNestedGenericRawOrArrayResponseTypes() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.Routes",
        """
        package fixture;
        import java.util.List;
        import org.springframework.web.bind.annotation.*;
        import org.springframework.http.ResponseEntity;
        @RestController @RequestMapping("/api/v1") class Routes {
          @GetMapping("/nested") ResponseEntity<List<Profile>> nested() { return null; }
          @GetMapping("/array") ResponseEntity<Profile[]> array() { return null; }
          @GetMapping("/raw") ResponseEntity raw() { return null; }
          @GetMapping("/direct-array") Profile[] directArray() { return null; }
        }
        """);
    Path classes = compile(sources);

    List<OperationNote> notes =
        OpenApiDescriptions.matchForReview(
            List.of(
                selected(
                    "nested", "GET", "/api/v1/nested", "", new Expected("nested", "/username")),
                selected("array", "GET", "/api/v1/array", "", new Expected("array", "/username")),
                selected("raw", "GET", "/api/v1/raw", "", new Expected("raw", "/username")),
                selected(
                    "direct-array",
                    "GET",
                    "/api/v1/direct-array",
                    "",
                    new Expected("direct-array", "/username"))),
            List.of(classes));

    assertTrue(notes.isEmpty(), notes.toString());
  }

  @Test
  void unwrapsAConcreteResponseEntityTypeForItsDeclaredRecordField() throws Exception {
    Path classes = compile(fixtureSources());

    List<OperationNote> notes =
        OpenApiDescriptions.matchForReview(
            List.of(
                selected("before", "GET", "/api/v1/me", "", new Expected("before", "/username"))),
            List.of(classes));

    assertEquals(List.of("登入帳號"), notes.stream().map(OperationNote::text).toList());
  }

  @Test
  void usesTheSameMemberRecordForDirectAndWrappedResponses() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.Routes",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.media.Schema;
        import org.springframework.http.ResponseEntity;
        import org.springframework.web.bind.annotation.*;
        @RestController @RequestMapping("/api/v1") class Routes {
          record Profile(
              @Schema(description="帳號識別碼") String userId,
              @Schema(description="聯絡信箱") String email,
              @Schema(description="未選擇的欄位") String displayName) {}
          @GetMapping("/direct") Profile direct() { return null; }
          @GetMapping("/wrapped") ResponseEntity<Profile> wrapped() { return null; }
          @GetMapping("/unknown") ResponseEntity<? super Profile> unknown() { return null; }
        }
        """);
    Path classes = compile(sources);
    for (String route : List.of("direct", "wrapped", "unknown")) {
      var operation =
          selected(
              route,
              "GET",
              "/api/v1/" + route,
              "",
              new Expected(route, "/email"),
              new Expected(route, "/userId"));
      var notes = OpenApiDescriptions.matchForReview(List.of(operation), List.of(classes));
      assertEquals(
          route.equals("unknown") ? List.of() : List.of("帳號識別碼", "聯絡信箱"),
          notes.stream().map(OperationNote::text).sorted().toList(),
          route);
    }
  }

  @Test
  void reusesOnlySelectedInterfaceDescriptionsUntilTheControllerArrives() throws Exception {
    var sources = fixtureSources();
    sources.remove("fixture.ApiDoc");
    sources.put(
        "fixture.WorkspaceApi",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        import org.springframework.http.ResponseEntity;
        import io.swagger.v3.oas.annotations.*;
        import io.swagger.v3.oas.annotations.media.Schema;
        record Created(@Schema(description="識別碼") String id, @Schema(description="角色") String role,
            @Schema(description="回傳名稱") String name, @Schema(description="未選取") String extra) {}
        public interface WorkspaceApi {
          @Operation(summary="建立工作區")
          @RequestMapping(value="/jobs", method=RequestMethod.POST, consumes="application/json",
              produces="application/json")
          ResponseEntity<Created> add(@RequestHeader("X-Locale") @Parameter(description="語系") String locale,
              @RequestBody CreateRequest request);
        }
        """);
    var create =
        selected(
            "create",
            "POST",
            "/jobs",
            "application/json",
            new Summary(),
            input("X-Locale", OperationInputLocation.HEADER),
            input("name", OperationInputLocation.BODY),
            new Expected("create", "/role"),
            new OperationNote.Observed("/id"),
            new OperationNote.Observed("/name"));
    var classes = List.of(compile(sources));
    var notes = OpenApiDescriptions.matchForReview(List.of(create), classes);
    assertEquals(
        Set.of("建立工作區", "語系", "工作區名稱", "識別碼", "角色", "回傳名稱"),
        Set.copyOf(notes.stream().map(OperationNote::text).toList()));
    for (var note : notes) {
      assertEquals(
          note,
          OperationNote.fromOpenApiInterface(
                  create.site(), note.slot(), note.text(), "WorkspaceApi", "add")
              .orElseThrow());
    }
    assertTrue(
        OpenApiDescriptions.matchForVerification(List.of(create), classes, Map.of()).isEmpty());
    assertTrue(
        OpenApiDescriptions.matchForVerification(
                List.of(create), classes, Map.of(create.site(), "fixture.WorkspaceApi#add"))
            .isEmpty());
    var other =
        new SelectedOperation(
            new Site("AC-OTHER", 0, "steps#other", "other"),
            new OperationTemplate(
                "other",
                "Billing",
                "POST",
                "/jobs",
                "",
                "application/json",
                List.of("other"),
                List.of()),
            Set.of(new Summary()));
    assertTrue(OpenApiDescriptions.matchForReview(List.of(create, other), classes).isEmpty());
    assertTrue(
        OpenApiDescriptions.matchForReview(
                List.of(
                    selected(
                        "form",
                        "POST",
                        "/jobs",
                        "application/x-www-form-urlencoded",
                        new Summary())),
                classes)
            .isEmpty());

    sources.put(
        "fixture.CreatedController",
        """
        package fixture;
        import org.springframework.http.ResponseEntity;
        @org.springframework.web.bind.annotation.RestController
        class CreatedController implements WorkspaceApi {
          public ResponseEntity<Created> add(String locale, CreateRequest request) { throw new AssertionError(); }
        }
        """);
    var implemented = List.of(compile(sources));
    var expected =
        notes.stream()
            .map(n ->
                OperationNote.create(create.site(), n.slot(), Origin.OPENAPI, n.text())
                    .orElseThrow())
            .toList();
    assertEquals(expected, OpenApiDescriptions.matchForReview(List.of(create), implemented));
    assertEquals(
        expected, OpenApiDescriptions.matchForVerification(List.of(create), implemented, Map.of()));
  }

  @Test
  void declinesAmbiguousOrUnconfirmedMappingsAndNeverBypassesControllers() throws Exception {
    var sources = fixtureSources();
    sources.put(
        "org.springframework.web.bind.annotation.PutMapping",
        mappingAnnotation("PutMapping", "ElementType.METHOD"));
    sources.put(
        "org.springframework.web.service.annotation.GetExchange",
        """
        package org.springframework.web.service.annotation;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD)
        public @interface GetExchange { String value(); }
        """);
    sources.put(
        "fixture.AccountsApi",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        import io.swagger.v3.oas.annotations.*;
        public interface AccountsApi {
          @GetMapping("/api/v1/me") @Operation(summary="別的服務") Profile read();
          @GetMapping("/hidden") @Operation(summary="隱藏") Profile hidden();
          @GetMapping("/conditional") @Operation(summary="有條件") Profile conditional();
          @GetMapping("/multiple") @Operation(summary="衝突") Profile multiple();
          @GetMapping("/duplicate") @Operation(summary="重複") Profile duplicate();
          @GetMapping("/duplicate") @Operation(summary="另一份") Profile other();
          @GetMapping("/versioned") @Operation(summary="版本") Profile versioned();
          @GetMapping("/silent") Profile silent();
          @GetMapping("/wrong") @Operation(method="POST", summary="方法衝突") Profile wrong();
          @GetMapping(path="/pdf", produces="application/pdf") @Operation(summary="PDF") Profile pdf();
          @GetMapping(path="/formats", produces={"application/json","application/xml"})
          @Operation(summary="兩種格式") Profile formats();
          @PutMapping("/other") @GetMapping("/double") @Operation(summary="兩個路由") Profile doubleRoute();
          @org.springframework.web.service.annotation.GetExchange("/other")
          @GetMapping("/exchange") @Operation(summary="多重宣告") Profile exchange();
          @GetMapping("/wild/{id}") @Operation(summary="動態路徑") Profile wildcard();
          @GetMapping("/trailing/") @Operation(summary="不同路徑") Profile trailing();
          @GetMapping("/private") @Operation(hidden=true, summary="隱藏") Profile secret();
          @GetMapping(path="/params", params="page") @Operation(summary="參數") Profile page();
          @GetMapping(path="/version", version="2") @Operation(summary="版本") Profile version();
          @PostMapping("/any") @Operation(summary="未知格式") Profile post();
        }
        @RestController class Guarded {
          @Hidden @GetMapping("/hidden") Profile hidden() { return null; }
          @GetMapping(path="/conditional", headers="X-Flag") Profile conditional() { return null; }
          @GetMapping("/multiple") Profile one() { return null; }
          @GetMapping("/multiple") Profile two() { return null; }
          @GetMapping(path="/versioned", version="1") Profile versioned() { return null; }
        }
        """);
    var classes = List.of(compile(sources));
    var read = selected("read", "GET", "/api/v1/me", "", new Summary());
    assertEquals(
        List.of(
            OperationNote.create(read.site(), new Summary(), Origin.OPENAPI, "查詢自己的身分")
                .orElseThrow()),
        OpenApiDescriptions.matchForReview(List.of(read), classes));
    for (String path :
        List.of(
            "/hidden",
            "/conditional",
            "/multiple",
            "/duplicate",
            "/versioned",
            "/silent",
            "/wrong",
            "/pdf",
            "/double",
            "/exchange",
            "/formats",
            "/wild/2",
            "/trailing",
            "/private",
            "/params",
            "/version",
            "/any")) {
      var request =
          selected(
              "op",
              path.equals("/any") ? "POST" : "GET",
              path,
              "application/json",
              new Summary(),
              new Expected("op", "/username"));
      assertTrue(OpenApiDescriptions.matchForReview(List.of(request), classes).isEmpty(), path);
    }
  }

  @Test
  void rejectsClaimedNestedInheritedOrClientInterfacesAndConflictingTitles() throws Exception {
    var sources = fixtureSources();
    String api =
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        import io.swagger.v3.oas.annotations.*;
        public interface PublicApi {
          @GetMapping("/client") @Operation(summary="名稱") Profile me();
        }
        """;
    var selected = selected("read", "GET", "/client", "", new Summary());
    for (String code :
        List.of(
            api + "abstract class Other implements PublicApi {}",
            api + "interface Extended extends PublicApi {}",
            api.replace("public interface", "interface"),
            api.replace("public interface", "class Outer { public interface") + "}",
            api.replace("public interface", "@Hidden public interface"),
            api.replace("public interface", "@Deprecated public interface"),
            api.replace(
                "public interface PublicApi",
                "public interface PublicApi extends java.io.Serializable"))) {
      sources.put("fixture.PublicApi", code);
      assertTrue(
          OpenApiDescriptions.matchForReview(List.of(selected), List.of(compile(sources)))
              .isEmpty(),
          code);
    }
    sources.put("fixture.PublicApi", api);
    sources.compute("fixture.ApiDoc", (key, text) -> text.replace("Accounts", "Other"));
    assertTrue(
        OpenApiDescriptions.matchForReview(List.of(selected), List.of(compile(sources))).isEmpty());
  }

  @Test
  void matchesGeneratedOpenApiClassModelsAndDirectInterfaceRoutes() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.Workspace",
        generatedBean("Workspace", "id", "新工作區的識別碼", "name", "工作區顯示名稱", "role", "建立者在工作區的角色"));
    sources.put("fixture.NewWorkspace", generatedBean("NewWorkspace", "name", "新工作區的名稱"));
    sources.put(
        "fixture.RenamedWorkspace", generatedBean("RenamedWorkspace", "memberRole", "建立者在工作區的角色"));
    sources.put(
        "fixture.RenamedRoutes",
        """
        package fixture;
        @org.springframework.web.bind.annotation.RestController class RenamedRoutes {
          @org.springframework.web.bind.annotation.GetMapping("/api/v1/renamed") RenamedWorkspace renamed() { return null; }
        }
        """);
    sources.put(
        "fixture.WorkspaceApi",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        import org.springframework.http.ResponseEntity;
        import io.swagger.v3.oas.annotations.*;
        interface WorkspaceApi {
          @RequestMapping(path="/jobs", method=RequestMethod.POST, consumes="application/json")
          @Operation(summary="從規格建立工作區") ResponseEntity<Workspace> add(
            @Parameter(name="X-Locale", description="介面語系")
            @jakarta.validation.constraints.NotNull @RequestHeader("X-Locale") String locale,
            @jakarta.validation.Valid @RequestBody NewWorkspace request);
        }
        """);
    sources.put(
        "fixture.WorkspaceRoutes",
        """
        package fixture;
        import org.springframework.web.bind.annotation.RestController;
        import org.springframework.http.ResponseEntity;
        @RestController @org.springframework.web.bind.annotation.RequestMapping("/tenant") class WorkspaceRoutes implements WorkspaceApi {
          public ResponseEntity<Workspace> add(String locale, NewWorkspace request) { return null; }
        }
        """);
    sources.put(
        "jakarta.validation.Valid",
        """
        package jakarta.validation;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.PARAMETER,ElementType.FIELD,ElementType.METHOD,ElementType.TYPE_USE}) public @interface Valid {}
        """);
    sources.put(
        "jakarta.validation.constraints.NotNull",
        """
        package jakarta.validation.constraints;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.PARAMETER,ElementType.FIELD,ElementType.METHOD,ElementType.TYPE_USE}) public @interface NotNull {}
        """);
    sources.put(
        "com.fasterxml.jackson.annotation.JsonProperty",
        """
        package com.fasterxml.jackson.annotation;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.FIELD,ElementType.RECORD_COMPONENT,ElementType.PARAMETER,ElementType.METHOD}) public @interface JsonProperty { String value() default ""; Access access() default Access.AUTO; enum Access { AUTO, READ_ONLY, WRITE_ONLY, READ_WRITE } }
        """);
    sources.put(
        "io.swagger.v3.oas.annotations.media.Schema",
        """
        package io.swagger.v3.oas.annotations.media;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.TYPE,ElementType.FIELD,ElementType.RECORD_COMPONENT,ElementType.PARAMETER,ElementType.METHOD}) public @interface Schema { enum RequiredMode { AUTO, REQUIRED, NOT_REQUIRED } String description() default ""; String name() default ""; String example() default ""; boolean hidden() default false; RequiredMode requiredMode() default RequiredMode.AUTO; }
        """);
    Path classes = compile(sources);
    var site = new Site("AC-REST-001", 0, "fixture.Step#create", "create");
    var create =
        new SelectedOperation(
            site,
            new OperationTemplate(
                "create",
                "Accounts",
                "POST",
                "/tenant/jobs",
                "",
                "application/json",
                List.of("create"),
                List.of()),
            Set.of(
                new Summary(),
                input("X-Locale", OperationInputLocation.HEADER),
                input("name", OperationInputLocation.BODY),
                new Expected("create", "/id"),
                new Expected("create", "/name"),
                new Expected("create", "/role")));

    List<OperationNote> literal =
        OpenApiDescriptions.matchForReview(List.of(create), List.of(classes));
    assertEquals(6, literal.size());
    assertTrue(
        OpenApiDescriptions.matchForReview(
                List.of(
                    selected(
                        "renamed", "GET", "/api/v1/renamed", "", new Expected("renamed", "/role"))),
                List.of(classes))
            .isEmpty());
    for (String path : List.of("/jobs", "/v1/jobs")) {
      var absent =
          new SelectedOperation(
              site,
              new OperationTemplate(
                  "create",
                  "Accounts",
                  "POST",
                  path,
                  "",
                  "application/json",
                  List.of("create"),
                  List.of()),
              create.slots());
      assertTrue(OpenApiDescriptions.matchForReview(List.of(absent), List.of(classes)).isEmpty());
    }
    var prefixed =
        new SelectedOperation(
            site,
            new OperationTemplate(
                "create",
                "Accounts",
                "POST",
                "/v1/tenant/jobs",
                "",
                "application/json",
                List.of("create"),
                List.of()),
            create.slots());
    List<OperationNote> notes =
        OpenApiDescriptions.matchForVerification(
            List.of(prefixed),
            List.of(classes),
            Map.of(
                site,
                "fixture.WorkspaceRoutes#add(Ljava/lang/String;Lfixture/NewWorkspace;)Lorg/springframework/http/ResponseEntity;"));

    assertEquals(
        List.of("從規格建立工作區", "介面語系", "新工作區的名稱", "新工作區的識別碼", "工作區顯示名稱", "建立者在工作區的角色"),
        notes.stream().map(OperationNote::text).toList());
    assertTrue(notes.stream().allMatch(note -> note.site().equals(site)));
  }

  @Test
  void omitsInterfaceRoutesWithoutOneDirectExactImplementationAndRejectsMixedBeanMetadata()
      throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.BeanProfile",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.media.Schema;
        import com.fasterxml.jackson.annotation.JsonProperty;
        public class BeanProfile {
          private String username;
          @Schema(name="username", description="登入帳號") @JsonProperty("username")
          public String getUsername() { return username; }
          @JsonProperty("username") public void setUsername(String username) { this.username = username; }
        }
        """);
    sources.put(
        "fixture.BeanRoutes",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        interface BeanApi {
          @GetMapping("/api/v1/bean") @io.swagger.v3.oas.annotations.Operation(summary="讀取 bean") BeanProfile bean();
        }
        @RestController class BeanRoutes implements BeanApi {
          public BeanProfile bean() { return null; }
        }
        """);
    Path classes = compile(sources);
    var slot = new Expected("read", "/username");
    var selected = selected("read", "GET", "/api/v1/bean", "", new Summary(), slot);
    var notes = OpenApiDescriptions.matchForReview(List.of(selected), List.of(classes));

    assertEquals(List.of("讀取 bean", "登入帳號"), notes.stream().map(OperationNote::text).toList());

    Map<String, String> collision = fixtureSources();
    collision.put("fixture.BeanProfile", sources.get("fixture.BeanProfile"));
    collision.put(
        "fixture.BeanApi",
        "package fixture; interface BeanApi {"
            + " @org.springframework.web.bind.annotation.GetMapping(\"/api/v1/bean\")"
            + " @io.swagger.v3.oas.annotations.Operation(summary=\"讀取 bean\") BeanProfile bean();"
            + " }");
    collision.put(
        "fixture.OtherBeanApi",
        "package fixture; interface OtherBeanApi {"
            + " @org.springframework.web.bind.annotation.GetMapping(\"/api/v1/other\")"
            + " @io.swagger.v3.oas.annotations.Operation(summary=\"另一條路\") BeanProfile bean(); }");
    collision.put(
        "fixture.ValidBeanRoutes",
        "package fixture; @org.springframework.web.bind.annotation.RestController class"
            + " ValidBeanRoutes implements BeanApi { public BeanProfile bean() { return null; } }");
    collision.put(
        "fixture.AmbiguousRoutes",
        "package fixture; @org.springframework.web.bind.annotation.RestController class"
            + " AmbiguousRoutes implements BeanApi, OtherBeanApi { public BeanProfile bean() {"
            + " return null; } }");
    Path collisionClasses = compile(collision);
    assertTrue(
        OpenApiDescriptions.matchForReview(List.of(selected), List.of(collisionClasses)).isEmpty());
  }

  @Test
  void rejectsInterfaceVisibilityAndMixedImplementationMappings() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.Api",
        """
        package fixture;
        @org.springframework.web.bind.annotation.RequestMapping("/api")
        @io.swagger.v3.oas.annotations.Operation(hidden=true)
        interface Api {
          @org.springframework.web.bind.annotation.GetMapping("/me")
          @io.swagger.v3.oas.annotations.Operation(summary="private") Profile me();
        }
        """);
    sources.put(
        "fixture.HiddenImpl",
        """
        package fixture;
        @org.springframework.web.bind.annotation.RestController
        @org.springframework.web.bind.annotation.RequestMapping("/tenant")
        class HiddenImpl implements Api {
          @io.swagger.v3.oas.annotations.Hidden public Profile me() { return null; }
        }
        """);
    sources.put(
        "fixture.ConditionalImpl",
        """
        package fixture;
        @org.springframework.web.bind.annotation.RestController
        @org.springframework.web.bind.annotation.RequestMapping("/tenant")
        class ConditionalImpl implements Api {
          @org.springframework.context.annotation.Profile("enabled") public Profile me() { return null; }
        }
        """);
    Path classes = compile(sources);
    var selected =
        selected(
            "read", "GET", "/tenant/api/me", "", new Summary(), new Expected("read", "/username"));
    assertTrue(
        OpenApiDescriptions.matchForVerification(
                List.of(selected),
                List.of(classes),
                Map.of(selected.site(), "fixture.HiddenImpl#me()Lfixture/Profile;"))
            .isEmpty());
    assertTrue(
        OpenApiDescriptions.matchForVerification(
                List.of(selected),
                List.of(classes),
                Map.of(selected.site(), "fixture.ConditionalImpl#me()Lfixture/Profile;"))
            .isEmpty());
  }

  @Test
  void rejectsGetterSetterAndCrossPropertySerializationConflicts() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.BeanProfile",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.media.Schema;
        import com.fasterxml.jackson.annotation.JsonProperty;
        public class BeanProfile {
          private String username;
          private String alias;
          @Schema(name="username", description="登入帳號") @JsonProperty("username") public String getUsername() { return username; }
          @JsonProperty("other") @com.fasterxml.jackson.annotation.JsonIgnore
          public void setUsername(String username) { this.username = username; }
          public void setUsername(Object username) {}
          @JsonProperty("username") public void setAlias(String alias) { this.alias = alias; }
        }
        """);
    sources.put(
        "fixture.BeanRoutes",
        """
        package fixture;
        @org.springframework.web.bind.annotation.RestController class BeanRoutes {
          @org.springframework.web.bind.annotation.GetMapping("/api/v1/bean") BeanProfile bean() { return null; }
          @org.springframework.web.bind.annotation.PostMapping(path="/api/v1/bean", consumes="application/json")
          void create(@org.springframework.web.bind.annotation.RequestBody BeanProfile body) {}
        }
        """);
    Path classes = compile(sources);
    var expected = selected("read", "GET", "/api/v1/bean", "", new Expected("read", "/username"));
    var request =
        selected(
            "create",
            "POST",
            "/api/v1/bean",
            "application/json",
            input("username", OperationInputLocation.BODY));
    assertTrue(OpenApiDescriptions.matchForReview(List.of(expected), List.of(classes)).isEmpty());
    assertTrue(OpenApiDescriptions.matchForReview(List.of(request), List.of(classes)).isEmpty());
  }

  @Test
  void acceptsNeutralRecordJsonPropertyAndRejectsCompetingRecordAliases() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.SafeRecord",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.media.Schema;
        import com.fasterxml.jackson.annotation.JsonProperty;
        record SafeRecord(@Schema(name="username", description="登入帳號")
            @JsonProperty("username") String username) {}
        """);
    sources.put(
        "fixture.CollidingRecord",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.media.Schema;
        import com.fasterxml.jackson.annotation.JsonProperty;
        record CollidingRecord(@Schema(name="username", description="登入帳號")
            @JsonProperty("username") String username,
            @Schema(name="alias", description="另一個欄位") @JsonProperty("username") String alias) {}
        """);
    sources.put(
        "fixture.RecordRoutes",
        """
        package fixture;
        @org.springframework.web.bind.annotation.RestController class RecordRoutes {
          @org.springframework.web.bind.annotation.GetMapping("/api/v1/safe-record") SafeRecord safe() { return null; }
          @org.springframework.web.bind.annotation.PostMapping(path="/api/v1/safe-record", consumes="application/json")
          void create(@org.springframework.web.bind.annotation.RequestBody SafeRecord body) {}
          @org.springframework.web.bind.annotation.GetMapping("/api/v1/colliding-record") CollidingRecord collision() { return null; }
        }
        """);
    Path classes = compile(sources);
    var response =
        selected("safe", "GET", "/api/v1/safe-record", "", new Expected("safe", "/username"));
    var request =
        selected(
            "create",
            "POST",
            "/api/v1/safe-record",
            "application/json",
            input("username", OperationInputLocation.BODY));
    var collision =
        selected(
            "collision",
            "GET",
            "/api/v1/colliding-record",
            "",
            new Expected("collision", "/username"));
    assertEquals(
        List.of("登入帳號"),
        OpenApiDescriptions.matchForReview(List.of(response), List.of(classes)).stream()
            .map(OperationNote::text)
            .toList());
    assertEquals(
        List.of("登入帳號"),
        OpenApiDescriptions.matchForReview(List.of(request), List.of(classes)).stream()
            .map(OperationNote::text)
            .toList());
    assertTrue(OpenApiDescriptions.matchForReview(List.of(collision), List.of(classes)).isEmpty());
  }

  @Test
  void omitsBeanDescriptionWhenConstructorRenamesAPropertyOrCannotBeAttributed() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.Profile",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.media.Schema;
        import com.fasterxml.jackson.annotation.JsonProperty;
        public class Profile {
          private String username;
          public Profile(@JsonProperty("display_name") String username) { this.username = username; }
          @Schema(description="登入帳號") public String getUsername() { return username; }
          public void setUsername(String username) { this.username = username; }
        }
        """);
    sources.put(
        "fixture.Routes",
        """
        package fixture;
        @org.springframework.web.bind.annotation.RestController class Routes {
          @org.springframework.web.bind.annotation.GetMapping("/api/v1/bean") Profile profile() { return null; }
          @org.springframework.web.bind.annotation.PostMapping(path="/api/v1/bean", consumes="application/json")
          void create(@org.springframework.web.bind.annotation.RequestBody Profile body) {}
          @org.springframework.web.bind.annotation.GetMapping("/api/v1/hidden") HiddenProfile hidden() { return null; }
          @org.springframework.web.bind.annotation.GetMapping("/api/v1/safe") SafeProfile safe() { return null; }
        }
        """);
    sources.put(
        "fixture.HiddenProfile",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.media.Schema;
        public class HiddenProfile {
          private String username;
          public HiddenProfile(@Schema(hidden=true) String username) { this.username = username; }
          @Schema(description="隱藏帳號") public String getUsername() { return username; }
          public void setUsername(String username) { this.username = username; }
        }
        """);
    sources.put(
        "fixture.SafeProfile",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.media.Schema;
        import com.fasterxml.jackson.annotation.JsonProperty;
        public class SafeProfile {
          private String username;
          public SafeProfile(@JsonProperty("username") String username) { this.username = username; }
          @Schema(description="安全帳號") public String getUsername() { return username; }
          public void setUsername(String username) { this.username = username; }
        }
        """);
    var response = selected("read", "GET", "/api/v1/bean", "", new Expected("read", "/username"));
    var request =
        selected(
            "create",
            "POST",
            "/api/v1/bean",
            "application/json",
            input("username", OperationInputLocation.BODY));
    var hidden =
        selected("hidden", "GET", "/api/v1/hidden", "", new Expected("hidden", "/username"));
    var safe = selected("safe", "GET", "/api/v1/safe", "", new Expected("safe", "/username"));

    Path withParameterNames = compile(sources, true);
    Path withoutParameterNames = compile(sources, false);

    List<OperationNote> namedNotes =
        OpenApiDescriptions.matchForReview(
            List.of(response, request, hidden, safe), List.of(withParameterNames));
    assertEquals(List.of("安全帳號"), namedNotes.stream().map(OperationNote::text).toList());
    assertTrue(
        OpenApiDescriptions.matchForReview(
                List.of(response, request, hidden, safe), List.of(withoutParameterNames))
            .isEmpty());
  }

  @Test
  void omitsInterfaceRouteWhenImplementationChangesDeclaredHeader() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.LocaleApi",
        """
        package fixture;
        interface LocaleApi {
          @org.springframework.web.bind.annotation.GetMapping("/api/v1/locale")
          String locale(@org.springframework.web.bind.annotation.RequestHeader("X-Locale")
              @io.swagger.v3.oas.annotations.Parameter(description="介面語系") String locale);
        }
        """);
    sources.put(
        "fixture.LocaleRoutes",
        """
        package fixture;
        @org.springframework.web.bind.annotation.RestController class LocaleRoutes implements LocaleApi {
          public String locale(@org.springframework.web.bind.annotation.RequestHeader("X-Language") String locale) {
            return "";
          }
        }
        """);
    Path classes = compile(sources);
    var selected =
        selected(
            "locale",
            "GET",
            "/api/v1/locale",
            "",
            input("X-Locale", OperationInputLocation.HEADER));

    assertTrue(OpenApiDescriptions.matchForReview(List.of(selected), List.of(classes)).isEmpty());
  }

  @Test
  void doesNotDescribeArrayRequestBodyElementsAsSingleFields() throws Exception {
    Map<String, String> sources = fixtureSources();
    sources.put(
        "fixture.Routes",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        @RestController @RequestMapping("/api/v1") class Routes {
          @PostMapping(path="/batch", consumes="application/json")
          void batch(@RequestBody CreateRequest[] requests) {}
        }
        """);
    Path classes = compile(sources);

    assertTrue(
        OpenApiDescriptions.matchForReview(
                List.of(
                    selected(
                        "batch",
                        "POST",
                        "/api/v1/batch",
                        "application/json",
                        input("name", OperationInputLocation.BODY))),
                List.of(classes))
            .isEmpty());
  }

  private SelectedOperation selected(
      String id, String method, String uri, String contentType, OperationNote.Slot... slots) {
    return new SelectedOperation(
        new Site("AC-REST-001", id.equals("after") ? 2 : 0, "fixture.Step#" + id, id),
        new OperationTemplate(id, "Accounts", method, uri, "", contentType, List.of(id), List.of()),
        Set.of(slots));
  }

  private Input input(String name, OperationInputLocation location) {
    return new Input(new OperationInputBinding(name, location, 0, ""));
  }

  private Input input(
      String name, OperationInputLocation location, int argumentIndex, String jsonPointer) {
    return new Input(new OperationInputBinding(name, location, argumentIndex, jsonPointer));
  }

  private Path compile(Map<String, String> sources) throws IOException {
    return compile(sources, false);
  }

  private Path compile(Map<String, String> sources, boolean parameterNames) throws IOException {
    Path root = Files.createTempDirectory("topplecat-openapi-fixture-");
    temporaryDirectories.add(root);
    Path src = Files.createDirectories(root.resolve("src"));
    Path output = Files.createDirectories(root.resolve("classes"));
    List<String> arguments = new ArrayList<>(List.of("--release", "25"));
    if (parameterNames) arguments.add("-parameters");
    arguments.addAll(List.of("-d", output.toString()));
    for (Map.Entry<String, String> source : sources.entrySet()) {
      Path file = src.resolve(source.getKey().replace('.', '/') + ".java");
      Files.createDirectories(file.getParent());
      Files.writeString(file, source.getValue());
      arguments.add(file.toString());
    }
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    java.io.ByteArrayOutputStream diagnostics = new java.io.ByteArrayOutputStream();
    int result =
        compiler == null
            ? -1
            : compiler.run(null, diagnostics, diagnostics, arguments.toArray(String[]::new));
    assertTrue(
        result == 0, "synthetic Spring and Swagger fixture compiles on JDK 25\n" + diagnostics);
    return output;
  }

  private Map<String, String> fixtureSources() {
    Map<String, String> sources = new HashMap<>();
    sources.put(
        "io.swagger.v3.oas.annotations.info.Info",
        """
        package io.swagger.v3.oas.annotations.info;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target({}) public @interface Info { String title() default ""; }
        """);
    sources.put(
        "io.swagger.v3.oas.annotations.OpenAPIDefinition",
        """
        package io.swagger.v3.oas.annotations;
        import java.lang.annotation.*;
        import io.swagger.v3.oas.annotations.info.Info;
        @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE) public @interface OpenAPIDefinition { Info info() default @Info; }
        """);
    sources.put(
        "io.swagger.v3.oas.annotations.Operation",
        """
        package io.swagger.v3.oas.annotations;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.METHOD,ElementType.TYPE}) public @interface Operation { String summary() default ""; String method() default ""; boolean hidden() default false; }
        """);
    sources.put(
        "io.swagger.v3.oas.annotations.Hidden",
        """
        package io.swagger.v3.oas.annotations;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.METHOD,ElementType.TYPE}) public @interface Hidden {}
        """);
    sources.put(
        "io.swagger.v3.oas.annotations.ParameterIn",
        """
        package io.swagger.v3.oas.annotations;
        public enum ParameterIn { DEFAULT, HEADER, PATH, QUERY, COOKIE }
        """);
    sources.put(
        "io.swagger.v3.oas.annotations.Parameter",
        """
        package io.swagger.v3.oas.annotations;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.PARAMETER,ElementType.FIELD,ElementType.RECORD_COMPONENT,ElementType.METHOD}) public @interface Parameter { String name() default ""; String description() default ""; ParameterIn in() default ParameterIn.DEFAULT; boolean hidden() default false; }
        """);
    sources.put(
        "io.swagger.v3.oas.annotations.media.Schema",
        """
        package io.swagger.v3.oas.annotations.media;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.TYPE,ElementType.FIELD,ElementType.RECORD_COMPONENT,ElementType.PARAMETER,ElementType.METHOD}) public @interface Schema { enum RequiredMode { AUTO, REQUIRED, NOT_REQUIRED } String description() default ""; String name() default ""; String example() default ""; boolean hidden() default false; RequiredMode requiredMode() default RequiredMode.AUTO; }
        """);
    sources.put(
        "io.swagger.v3.oas.annotations.responses.ApiResponse",
        """
        package io.swagger.v3.oas.annotations.responses;
        import java.lang.annotation.*;
        import io.swagger.v3.oas.annotations.media.Content;
        @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD) @Repeatable(ApiResponses.class) public @interface ApiResponse { String responseCode() default "default"; String description() default ""; Content[] content() default {}; }
        """);
    sources.put(
        "io.swagger.v3.oas.annotations.responses.ApiResponses",
        """
        package io.swagger.v3.oas.annotations.responses;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD) public @interface ApiResponses { ApiResponse[] value(); }
        """);
    sources.put(
        "io.swagger.v3.oas.annotations.media.Content",
        """
        package io.swagger.v3.oas.annotations.media;
        import java.lang.annotation.*;
        import io.swagger.v3.oas.annotations.media.Schema;
        import io.swagger.v3.oas.annotations.media.ExampleObject;
        @Retention(RetentionPolicy.RUNTIME) @Target({}) public @interface Content { String mediaType() default ""; Schema schema() default @Schema; ExampleObject[] examples() default {}; }
        """);
    sources.put(
        "io.swagger.v3.oas.annotations.media.ExampleObject",
        """
        package io.swagger.v3.oas.annotations.media;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target({}) public @interface ExampleObject { String name() default ""; String value() default ""; }
        """);
    sources.put(
        "org.springframework.web.bind.annotation.RequestMethod",
        """
        package org.springframework.web.bind.annotation;
        public enum RequestMethod { GET, POST, PUT, DELETE }
        """);
    sources.put(
        "org.springframework.web.bind.annotation.RequestMapping",
        mappingAnnotation("RequestMapping", "{ElementType.TYPE,ElementType.METHOD}"));
    sources.put(
        "org.springframework.web.bind.annotation.GetMapping",
        mappingAnnotation("GetMapping", "ElementType.METHOD"));
    sources.put(
        "org.springframework.web.bind.annotation.PostMapping",
        mappingAnnotation("PostMapping", "ElementType.METHOD"));
    sources.put(
        "org.springframework.web.bind.annotation.RestController",
        controllerAnnotation("RestController"));
    sources.put(
        "org.springframework.web.bind.annotation.RequestBody",
        parameterAnnotation("RequestBody", ""));
    sources.put(
        "org.springframework.web.bind.annotation.RequestHeader",
        parameterAnnotation(
            "RequestHeader", "String name() default \"\"; String value() default \"\";"));
    sources.put(
        "org.springframework.web.bind.annotation.RequestParam",
        parameterAnnotation(
            "RequestParam", "String name() default \"\"; String value() default \"\";"));
    sources.put(
        "org.springframework.context.annotation.Profile",
        """
        package org.springframework.context.annotation;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.TYPE,ElementType.METHOD}) public @interface Profile { String[] value(); }
        """);
    sources.put(
        "org.springframework.http.ResponseEntity",
        """
        package org.springframework.http;
        public class ResponseEntity<T> {}
        """);
    sources.put(
        "com.fasterxml.jackson.annotation.JsonProperty",
        """
        package com.fasterxml.jackson.annotation;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.FIELD,ElementType.RECORD_COMPONENT,ElementType.PARAMETER,ElementType.METHOD}) public @interface JsonProperty { String value(); }
        """);
    sources.put(
        "com.fasterxml.jackson.annotation.JsonIgnore",
        """
        package com.fasterxml.jackson.annotation;
        import java.lang.annotation.*;
        @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.FIELD,ElementType.METHOD,ElementType.PARAMETER}) public @interface JsonIgnore {}
        """);
    sources.put(
        "fixture.ApiDoc",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.OpenAPIDefinition;
        import io.swagger.v3.oas.annotations.info.Info;
        @OpenAPIDefinition(info=@Info(title="Accounts")) class ApiDoc {}
        """);
    sources.put(
        "fixture.Profile",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.media.Schema;
        record Profile(@Schema(description="登入帳號") String username,
                       @Schema(description="使用者角色", example="EXAMPLE_ONLY") String role) {}
        """);
    sources.put(
        "fixture.Workspace",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.media.Schema;
        record Workspace(@Schema(description="工作區識別碼", example="EXAMPLE_ONLY") String id) {}
        """);
    sources.put(
        "fixture.CreateRequest",
        """
        package fixture;
        import io.swagger.v3.oas.annotations.media.Schema;
        record CreateRequest(@Schema(description="工作區名稱") String name) {}
        """);
    sources.put(
        "fixture.Routes",
        """
        package fixture;
        import org.springframework.web.bind.annotation.*;
        import org.springframework.http.ResponseEntity;
        import io.swagger.v3.oas.annotations.*;
        import io.swagger.v3.oas.annotations.media.*;
        import io.swagger.v3.oas.annotations.responses.ApiResponse;
        @RestController @RequestMapping("/api/v1") class Routes {
          static { System.setProperty("fixture.controller.initialized", "true"); }
          @GetMapping(path="/me", produces="application/json") @Operation(summary="查詢自己的身分")
          @ApiResponse(responseCode="200", content=@Content(examples=@ExampleObject(value="EXAMPLE_ONLY")))
          ResponseEntity<Profile> me() { return null; }
          @GetMapping(path="/search")
          String search(@RequestParam("q") @Parameter(description="搜尋文字") String query) { return ""; }
          @PostMapping(path="/session", consumes="application/x-www-form-urlencoded")
          @Operation(summary="送出登入表單")
          @ApiResponse(responseCode="204", content=@Content(examples=@ExampleObject(value="EXAMPLE_ONLY")))
          void signIn(@RequestParam("username") @Parameter(description="登入帳號") String username) {}
          @PostMapping(path="/workspaces", consumes="application/json") @Operation(summary="建立工作區")
          Workspace create(@RequestHeader("X-Locale") @Parameter(description="顯示語系") String locale,
                           @RequestBody CreateRequest body) { return null; }
        }
        """);
    return sources;
  }

  private static String generatedBean(String type, String... fields) {
    StringBuilder source =
        new StringBuilder(
            """
            package fixture;
            import io.swagger.v3.oas.annotations.media.Schema;
            import com.fasterxml.jackson.annotation.JsonProperty;
            import jakarta.validation.constraints.NotNull;
            public class %s {
            """
                .formatted(type));
    for (int i = 0; i < fields.length; i += 2) {
      String name = fields[i];
      String description = fields[i + 1];
      String suffix = Character.toUpperCase(name.charAt(0)) + name.substring(1);
      source
          .append("  private String ")
          .append(name)
          .append(";\n")
          .append("  @Schema(name=\"")
          .append(name)
          .append("\", description=\"")
          .append(description)
          .append("\", requiredMode=Schema.RequiredMode.REQUIRED)\n")
          .append("  @JsonProperty(\"")
          .append(name)
          .append("\")\n")
          .append("  public String get")
          .append(suffix)
          .append("() { return ")
          .append(name)
          .append("; }\n")
          .append("  @JsonProperty(\"")
          .append(name)
          .append("\")\n")
          .append("  public void set")
          .append(suffix)
          .append("(@NotNull String ")
          .append(name)
          .append(") { this.")
          .append(name)
          .append(" = ")
          .append(name)
          .append("; }\n");
    }
    return source.append("}\n").toString();
  }

  private String mappingAnnotation(String name, String target) {
    return """
    package org.springframework.web.bind.annotation;
    import java.lang.annotation.*;
    @Retention(RetentionPolicy.RUNTIME) @Target(%s) public @interface %s {
      String[] path() default {}; String[] value() default {}; RequestMethod[] method() default {};
      String version() default "";
      String[] consumes() default {}; String[] produces() default {}; String[] headers() default {}; String[] params() default {};
    }
    """
        .formatted(target, name);
  }

  private String controllerAnnotation(String name) {
    return """
    package org.springframework.web.bind.annotation;
    import java.lang.annotation.*;
    @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE) public @interface %s {}
    """
        .formatted(name);
  }

  private String parameterAnnotation(String name, String attributes) {
    return """
    package org.springframework.web.bind.annotation;
    import java.lang.annotation.*;
    @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.PARAMETER) public @interface %s { %s }
    """
        .formatted(name, attributes);
  }
}

package demo.generated;

import demo.ops.model.NewWorkspace;
import demo.ops.model.Workspace;
import io.github.samzhu.topplecat.junit.As;
import io.github.samzhu.topplecat.junit.Operation;
import io.github.samzhu.topplecat.junit.OperationInput;
import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
import io.github.samzhu.topplecat.junit.ToppleCase;
import io.github.samzhu.topplecat.junit.ToppleScenario;
import io.github.samzhu.topplecat.junit.ToppleStage;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.springframework.graphql.client.ClientGraphQlResponse;
import org.springframework.graphql.client.HttpSyncGraphQlClient;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("工作區建立與重名處理")
class GeneratedTypesAcceptanceTest {
  private static final String WORKSPACES_URI = "/api/v1/workspaces";
  private static final String GRAPHQL_URI = "/graphql";
  private static final String LOCALE_HEADER = "X-Locale";
  private static final String WORKSPACE_NAME_FIELD = "name";
  private static final String RESPONSE_ROLE_KEY = "role";
  private static final String TITLE_VARIABLE = "title";
  private static final String TITLE_INPUT = "variables." + TITLE_VARIABLE;
  private static GeneratedTypesApp.Running server;

  @BeforeAll
  static void start() {
    server = GeneratedTypesApp.start();
  }

  @AfterAll
  static void stop() {
    if (server != null) server.close();
  }

  @ToppleAcceptanceTest("AC-REST-001")
  @DisplayName("建立工作區後取得建立者角色")
  void rest(ToppleCase c, ToppleScenario scenario, RestSteps stage) {
    scenario.when(stage).create(c.input("locale", String.class), c.input("name", String.class));
    scenario.then(stage).check(c);
  }

  @ToppleAcceptanceTest("AC-WORKSPACE-001")
  @DisplayName("建立工作區時區分新名稱與重複名稱")
  void graphQl(ToppleCase c, ToppleScenario scenario, GraphQlSteps stage) {
    scenario.given(stage).current();
    scenario.when(stage).create(c.input("title", String.class));
    scenario.then(stage).check(c);
  }

  static class RestSteps extends ToppleStage {
    private JsonNode creation;

    @Operation(
        id = "create",
        target = "帳號服務",
        method = "POST",
        uri = WORKSPACES_URI,
        contentType = "application/json",
        expected = "create")
    void create(
        @OperationInput(name = LOCALE_HEADER, in = OperationInput.In.HEADER) String locale,
        @OperationInput(name = WORKSPACE_NAME_FIELD, in = OperationInput.In.BODY) String name) {
      var response =
          RestClient.create(server.baseUri())
              .post()
              .uri(WORKSPACES_URI)
              .header(LOCALE_HEADER, locale)
              .body(new NewWorkspace(name))
              .retrieve()
              .toEntity(String.class);
      JsonNode wire = JsonMapper.shared().readTree(response.getBody());
      Workspace typed = JsonMapper.shared().readValue(response.getBody(), Workspace.class);
      var observed =
          JsonMapper.shared()
              .createObjectNode()
              .put("status", response.getStatusCode().value())
              .put("id", typed.getId())
              .put("name", typed.getName());
      JsonNode role = wire.get(RESPONSE_ROLE_KEY);
      if (role != null) observed.set(RESPONSE_ROLE_KEY, role);
      creation = observed;
    }

    @As("核對建立結果與建立者在新工作區的角色。")
    void check(ToppleCase c) {
      c.verify("create", creation);
    }
  }

  static class GraphQlSteps extends ToppleStage {
    private final HttpSyncGraphQlClient client =
        HttpSyncGraphQlClient.create(
            RestClient.builder().baseUrl(server.baseUri().resolve(GRAPHQL_URI).toString()).build());
    private JsonNode current;
    private JsonNode created;

    @Operation(
        id = "current",
        target = "帳號服務",
        method = "POST",
        uri = GRAPHQL_URI,
        contentType = "application/json",
        expected = "current")
    void current() {
      current = result(client.documentName("Current").executeSync());
    }

    @Operation(
        id = "create",
        target = "帳號服務",
        method = "POST",
        uri = GRAPHQL_URI,
        contentType = "application/json",
        expected = "create")
    void create(@OperationInput(name = TITLE_INPUT, in = OperationInput.In.BODY) String title) {
      ClientGraphQlResponse response =
          client.documentName("Create").variable(TITLE_VARIABLE, title).executeSync();
      created = result(response);
    }

    @As("核對原有工作區、建立結果與錯誤代碼。")
    void check(ToppleCase c) {
      c.verify(
          "current",
          Map.of("data", current.path("data"), "errorCodes", current.path("errorCodes")));
      c.verify(
          "create", Map.of("data", created.path("data"), "errorCodes", created.path("errorCodes")));
    }

    private JsonNode result(ClientGraphQlResponse response) {
      JsonNode json = JsonMapper.shared().valueToTree(response.toMap());
      return JsonMapper.shared()
          .createObjectNode()
          .set("data", json.path("data"))
          .set(
              "errorCodes",
              JsonMapper.shared()
                  .valueToTree(
                      response.getErrors().stream()
                          .map(error -> Objects.toString(error.getExtensions().get("code"), ""))
                          .toList()));
    }
  }
}

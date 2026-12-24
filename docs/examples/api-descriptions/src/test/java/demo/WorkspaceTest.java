package demo;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;

import io.github.samzhu.topplecat.junit.*;
import java.util.ArrayList;
import java.util.Map;
import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/// 使用者先查詢目前的工作區，再嘗試建立另一個工作區。 名稱重複時，HTTP 仍回 200。此時不得建立工作區，錯誤代碼應為 NAME_TAKEN。
@DisplayName("工作區查詢與建立")
class WorkspaceTest {
  private static SampleApp.Running server;

  @BeforeAll
  static void start() {
    server = SampleApp.start();
  }

  @AfterAll
  static void stop() {
    if (server != null) server.close();
  }

  @ToppleAcceptanceTest("AC-WORKSPACE-001")
  @DisplayName("建立工作區時辨識重複名稱")
  public void workspace(ToppleCase c, ToppleScenario scenario, Workspaces stage) {
    scenario.given(stage).current();
    scenario.when(stage).create(c.input("title", String.class));
    scenario.then(stage).check(c);
    scenario.and(stage).verifyRequests();
  }

  static class Workspaces extends ToppleStage {
    private static final String ENDPOINT = "/graphql";
    private static final String SERVICE = "工作區服務";
    private static final String TITLE = "title";
    private final RestTestClient client =
        RestTestClient.bindToServer().baseUrl(server.baseUri().toString()).build();

    private record Reply(Map<String, Object> response, boolean sameQuery, JsonNode variables) {}

    private Reply current, created;

    @As("使用者已加入一個工作區，先查詢名稱和角色。")
    @Operation(
        id = "current",
        target = SERVICE,
        method = "POST",
        uri = ENDPOINT,
        contentType = "application/json",
        expected = "current")
    void current() {
      current = execute(ToppleGraphQl.document("Current"), Map.of());
    }

    @As("使用名稱 {title} 建立工作區。")
    @Operation(
        id = "create",
        target = SERVICE,
        method = "POST",
        uri = ENDPOINT,
        contentType = "application/json",
        expected = "create")
    void create(
        @OperationInput(name = "variables." + TITLE, in = OperationInput.In.BODY) String title) {
      created = execute(ToppleGraphQl.document("Create"), Map.of(TITLE, title));
      var variables = created.variables();
      step()
          .observe(
              "create",
              variables.has(TITLE)
                  ? Map.of("variables", Map.of(TITLE, variables.get(TITLE)))
                  : Map.of());
    }

    @As("核對查詢資料、建立結果和錯誤代碼。")
    void check(ToppleCase c) {
      c.verify("current", current.response());
      c.verify("create", created.response());
    }

    @As("核對兩次請求寫出的 query 與各自的查詢檔，並確認 variables.title 等於案例的工作區名稱。")
    @OperationCheck(
        operation = "create",
        field = "/variables/" + TITLE,
        operator = OperationCheck.Operator.EQUAL,
        otherOperation = "create",
        otherInput = "variables." + TITLE)
    void verifyRequests() {
      assertTrue(current.sameQuery(), "查詢工作區的 query 與查詢檔不一致。");
      assertTrue(created.sameQuery(), "建立工作區的 query 與查詢檔不一致。");
    }

    private Reply execute(String query, Map<String, String> variables) {
      var result =
          client
              .post()
              .uri(ENDPOINT)
              .contentType(APPLICATION_JSON)
              .body(Map.of("query", query, "variables", variables))
              .exchange()
              .returnResult(String.class);
      var json = JsonMapper.shared();
      var request = json.readTree(result.getRequestBodyContent());
      var actualQuery = request.path("query");
      boolean sameQuery = actualQuery.isString() && actualQuery.asString().equals(query);
      var body = json.readTree(result.getResponseBody());
      var codes = new ArrayList<String>();
      for (var error : body.path("errors")) codes.add(error.at("/extensions/code").asString());
      return new Reply(
          Map.of(
              "status", result.getStatus().value(), "data", body.path("data"), "errorCodes", codes),
          sameQuery,
          request.path("variables"));
    }
  }
}

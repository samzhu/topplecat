package demo;

import io.github.samzhu.topplecat.junit.*;
import java.util.Map;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

/// 以下皆為合成案例。登入前後使用同一支 API，兩次請求分別核對 Cookie 是否存在及回應狀態。 建立工作區時，核對回傳的名稱與角色。
@DisplayName("帳號登入與工作區建立")
@Execution(ExecutionMode.SAME_THREAD)
class ApiAcceptanceTest {
  private static SampleApp.Running server;

  @BeforeAll
  static void start() {
    server = SampleApp.start();
  }

  @AfterAll
  static void stop() {
    if (server != null) server.close();
  }

  @ToppleAcceptanceTest("AC-SESSION-001")
  @DisplayName("登入前拒絕查詢，登入後只回傳本人的資料")
  public void session(ToppleCase c, ToppleScenario scenario, ApiSteps api) throws Exception {
    scenario.given(api).newBrowser();
    scenario.when(api).beforeLogin();
    scenario.and(api).signIn(c.input("username", String.class));
    scenario.and(api).afterLogin();
    scenario.then(api).checkSession(c);
  }

  @ToppleAcceptanceTest("AC-REST-001")
  @DisplayName("以指定語系建立工作區")
  public void workspace(ToppleCase c, ToppleScenario scenario, ApiSteps api) throws Exception {
    scenario.given(api).newBrowser();
    scenario.when(api).create(c.input("locale", String.class), c.input("name", String.class));
    scenario.then(api).checkCreation(c);
  }

  static class ApiSteps extends ToppleStage {
    private Browser browser;
    private Browser.Reply before, login, profile, creation;

    @As("開啟一個沒有登入紀錄的瀏覽器。")
    void newBrowser() {
      browser = new Browser(server);
    }

    @Operation(
        id = "beforeLogin",
        target = "帳號服務",
        method = "GET",
        uri = Browser.CURRENT_USER,
        expected = "beforeLogin")
    void beforeLogin() throws Exception {
      before = browser.getMe();
    }

    @Operation(
        id = "signIn",
        target = "帳號服務",
        method = "POST",
        uri = Browser.SESSION,
        contentType = "application/x-www-form-urlencoded",
        expected = "signIn")
    void signIn(@OperationInput(name = "username", in = OperationInput.In.FORM) String username)
        throws Exception {
      login = browser.submit(username);
    }

    @Operation(
        id = "afterLogin",
        target = "帳號服務",
        method = "GET",
        uri = Browser.CURRENT_USER,
        expected = "afterLogin")
    @OperationCheck(
        operation = "afterLogin",
        field = "/username",
        operator = OperationCheck.Operator.EQUAL,
        otherOperation = "signIn",
        otherInput = "username")
    void afterLogin() throws Exception {
      profile = browser.getMe();
      step()
          .observe(
              "afterLogin",
              profile.body().has("username")
                  ? Map.of("username", profile.body().get("username"))
                  : Map.of());
    }

    @As("登入前沒有工作階段 Cookie，應收到 401。名稱須從表單送出。登入後帶 Cookie 再查詢應收到 200。")
    void checkSession(ToppleCase c) {
      c.verify("beforeLogin", before.sessionResult());
      c.verify("afterLogin", profile.sessionResult());
      c.verify(
          "signIn",
          Map.of("status", login.status(), "usernameLocation", login.trace().usernameLocation()));
    }

    @Operation(
        id = "create",
        target = "帳號服務",
        method = "POST",
        uri = Browser.WORKSPACES,
        contentType = "application/json",
        expected = "create")
    @OperationCheck(
        operation = "create",
        field = "/id",
        operator = OperationCheck.Operator.NON_BLANK)
    void create(
        @OperationInput(name = Browser.LOCALE_HEADER, in = OperationInput.In.HEADER) String locale,
        @OperationInput(name = Browser.WORKSPACE_NAME_FIELD, in = OperationInput.In.BODY)
            String name)
        throws Exception {
      creation = browser.create(locale, name);
      step().observe("create", Map.of("id", creation.body().path("id").asString()));
    }

    @As("核對回應狀態、工作區名稱及目前使用者的角色。")
    void checkCreation(ToppleCase c) {
      c.verify(
          "create",
          Map.of(
              "status",
              creation.status(),
              "name",
              creation.body().path("name").asString(),
              "role",
              creation.body().path("role").asString()));
    }
  }
}

package example.oidc;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.samzhu.topplecat.junit.As;
import io.github.samzhu.topplecat.junit.Operation;
import io.github.samzhu.topplecat.junit.OperationCheck;
import io.github.samzhu.topplecat.junit.OperationInput;
import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
import io.github.samzhu.topplecat.junit.ToppleCase;
import io.github.samzhu.topplecat.junit.ToppleScenario;
import io.github.samzhu.topplecat.junit.ToppleStage;
import java.net.URI;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/// 登入前查詢本人資料時，請求不帶登入 Cookie、username 查詢參數或本文，預期收到 401。
///
/// 登入入口回應的 Location 標頭提供授權網址。提交表單後，身分提供者回應的 Location 標頭提供回呼網址。
///
/// `acct-[a-z]+` 表示 `acct-` 後接一個以上小寫英文字母，只用於此合成範例。 登入後，回應的 userId 和 email 會與測試依已知 issuer 和 subject
/// 獨立查回的帳號比對。 ID 不同表示觀察值不一致，無法據此判定實際登入了哪個帳號。
///
/// 以下用 Alice 示範 HTTP 格式。各案例要送出的 `username`，請看該案例的 POST 表單。
///
/// ```http
/// POST <authorization-uri> HTTP/1.1
/// Content-Type: application/x-www-form-urlencoded
///
/// username=alice
/// ```
///
/// ```http
/// HTTP/1.1 302 Found
/// Location: <callback-uri>
/// ```
@DisplayName("登入後查詢自己的身分")
class IdentityAcceptanceTest {
  private static final ThreadLocal<CaseResources> ACTIVE_CASE = new ThreadLocal<>();
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @AfterEach
  void closeCaseResources() throws Exception {
    var resources = ACTIVE_CASE.get();
    ACTIVE_CASE.remove();
    if (resources != null) {
      resources.close();
    }
  }

  @ToppleAcceptanceTest("AC-OIDC-002")
  @DisplayName("完成登入後查詢自己的身分")
  public void startsSession(ToppleCase c, ToppleScenario scenario, IdentityStage identity)
      throws Exception {
    scenario.given(identity).noSession(c.input("username", String.class));
    scenario.when(identity).getCurrentUserWithoutSession();
    scenario.and(identity).requestAuthorization();
    scenario.and(identity).loadLoginForm();
    scenario.and(identity).submitLoginForm(c.input("username", String.class));
    scenario.and(identity).completeCallback();
    scenario.and(identity).getCurrentUserWithSession();
    scenario.then(identity).verifySession(c);
    scenario.and(identity).verifyLoginAccountReadback(c);
  }

  static class IdentityStage extends ToppleStage {
    private CaseResources resources;
    private String username;
    private URI authorizationUri;
    private URI callbackUri;
    private HttpResponse<String> beforeLogin;
    private HttpResponse<String> authorization;
    private HttpResponse<String> loginForm;
    private HttpResponse<String> formPost;
    private HttpResponse<String> callback;
    private HttpResponse<String> profile;
    private JsonNode actualProfile;

    @As("{username} 已有帳號，瀏覽器尚未登入。")
    void noSession(String username) throws Exception {
      resources = CaseResources.open();
      ACTIVE_CASE.set(resources);
      this.username = username;
    }

    @Operation(
        id = "beforeLogin",
        target = "應用程式",
        method = "GET",
        uri = "/api/v1/me",
        expected = "beforeLoginHttp")
    @As("未登入時查詢本人資料，不帶登入 Cookie、username 查詢參數或請求本文。")
    void getCurrentUserWithoutSession() throws Exception {
      beforeLogin = resources.get(resources.application.baseUri().resolve("api/v1/me"));
      assertFalse(
          resources.application.lastProfileRequestHadSessionCookie(),
          "initial profile GET must not send a session cookie");
    }

    @Operation(
        id = "authorization",
        target = "應用程式",
        method = "GET",
        uri = "/oauth2/authorization/entra-id",
        expected = "authorizationHttp")
    @As("從登入入口回應的 Location 標頭取得授權網址。")
    void requestAuthorization() throws Exception {
      authorization =
          resources.get(resources.application.baseUri().resolve("oauth2/authorization/entra-id"));
      authorizationUri =
          resources.application.baseUri().resolve(CaseResources.location(authorization));
    }

    @Operation(
        id = "loginForm",
        target = "身分提供者",
        method = "GET",
        uriFrom = "authorization",
        expected = "loginFormHttp")
    @As("確認身分提供者的登入表單有 username 欄位。")
    void loadLoginForm() throws Exception {
      loginForm = resources.get(authorizationUri);
    }

    @Operation(
        id = "form",
        target = "身分提供者",
        method = "POST",
        uriFrom = "authorization",
        contentType = "application/x-www-form-urlencoded",
        expected = "formPostHttp")
    @As("以表單送出案例中的 username，取得應用程式回呼網址。")
    void submitLoginForm(
        @OperationInput(name = "username", in = OperationInput.In.FORM) String username)
        throws Exception {
      formPost = resources.postForm(authorizationUri, "username", username);
      var location = formPost.headers().firstValue("Location");
      assertTrue(location.isPresent(), "form POST must return a callback Location");
      callbackUri = authorizationUri.resolve(location.get());
    }

    @Operation(
        id = "callback",
        target = "應用程式",
        method = "GET",
        uriFrom = "form",
        expected = "callbackHttp")
    @As("依回呼回應的 Location 標頭返回應用程式首頁。")
    void completeCallback() throws Exception {
      callback = resources.get(callbackUri);
      var homeLocation = callback.headers().firstValue("Location");
      assertTrue(homeLocation.isPresent(), "callback response must return a home Location");
      var homeUri = callbackUri.resolve(homeLocation.get());
      var applicationHome = resources.application.baseUri().resolve("/");
      assertTrue(
          Objects.equals(applicationHome.getScheme(), homeUri.getScheme())
              && Objects.equals(applicationHome.getAuthority(), homeUri.getAuthority())
              && "/".equals(homeUri.getPath()),
          "callback must redirect to the synthetic application home");
    }

    @Operation(
        id = "profile",
        target = "應用程式",
        method = "GET",
        uri = "/api/v1/me",
        expected = {"profileHttp", "apiResponse"})
    @As("帶著登入後的工作階段 Cookie 再查詢本人資料，不帶 username 查詢參數或請求本文。")
    void getCurrentUserWithSession() throws Exception {
      profile = resources.get(resources.application.baseUri().resolve("api/v1/me"));
      actualProfile = readProfile(profile.body());
      step().observe("profile", profileProjection(actualProfile));
      assertTrue(
          resources.application.lastProfileRequestHadSessionCookie(),
          "authenticated profile GET must send a session cookie");
    }

    @As("核對回應狀態碼、登入表單欄位和個人資料 email。")
    void verifySession(ToppleCase c) {
      c.verify("beforeLoginHttp", Map.of("status", beforeLogin.statusCode()));
      c.verify("authorizationHttp", Map.of("status", authorization.statusCode()));
      c.verify(
          "loginFormHttp",
          Map.of(
              "status", loginForm.statusCode(),
              "usernameFieldPresent", loginForm.body().contains("name=\"username\"")));
      c.verify("formPostHttp", Map.of("status", formPost.statusCode()));
      c.verify("callbackHttp", Map.of("status", callback.statusCode()));
      c.verify("profileHttp", Map.of("status", profile.statusCode()));
      c.verify("apiResponse", emailProjection(actualProfile));
    }

    @Operation(
        id = "accountReadback",
        target = "user_account",
        method = "SELECT",
        expected = "accountReadback")
    @OperationCheck(
        operation = "profile",
        field = "/userId",
        operator = OperationCheck.Operator.NON_BLANK)
    @OperationCheck(
        operation = "profile",
        field = "/userId",
        operator = OperationCheck.Operator.EQUAL,
        otherOperation = "form",
        otherInput = "username",
        negated = true)
    @OperationCheck(
        operation = "profile",
        field = "/userId",
        operator = OperationCheck.Operator.MATCHES,
        pattern = "acct-[a-z]+")
    @OperationCheck(
        operation = "profile",
        field = "/email",
        operator = OperationCheck.Operator.EQUAL,
        otherOperation = "accountReadback",
        otherField = "/user_account/email")
    @OperationCheck(
        operation = "profile",
        field = "/userId",
        operator = OperationCheck.Operator.EQUAL,
        otherOperation = "accountReadback",
        otherField = "/user_account/user_id")
    @As("依已知 issuer 和 subject 查回帳號，核對唯一資料列與回應的 userId、email。")
    void verifyLoginAccountReadback(ToppleCase c) throws Exception {
      var account = CaseResources.readAccount(resources.verificationDatabase, username);
      var actualReadback = new LinkedHashMap<String, Object>();
      actualReadback.put("rows", account.rows());
      if (account.rows() > 0) {
        actualReadback.put("email", account.email());
      }
      c.verify("accountReadback", actualReadback);
      step().observe("accountReadback", accountProjection(account));
    }
  }

  private static JsonNode readProfile(String json) {
    try {
      return JSON.readTree(json);
    } catch (tools.jackson.core.JacksonException exception) {
      throw new IllegalArgumentException("synthetic profile response is not valid JSON");
    }
  }

  private static Map<String, Object> profileProjection(JsonNode profile) {
    var projection = new LinkedHashMap<String, Object>();
    if (profile != null && profile.isObject() && profile.has("userId")) {
      projection.put("userId", profile.get("userId"));
    }
    if (profile != null && profile.isObject() && profile.has("email")) {
      projection.put("email", profile.get("email"));
    }
    return projection;
  }

  private static Map<String, Object> emailProjection(JsonNode profile) {
    var projection = new LinkedHashMap<String, Object>();
    if (profile != null && profile.isObject() && profile.has("email")) {
      projection.put("email", profile.get("email"));
    }
    return projection;
  }

  private static Map<String, Object> accountProjection(CaseResources.AccountReadback account) {
    var userAccount = new LinkedHashMap<String, Object>();
    userAccount.put("user_id", account.userId());
    userAccount.put("email", account.email());
    var projection = new LinkedHashMap<String, Object>();
    projection.put("user_account", userAccount);
    return projection;
  }
}

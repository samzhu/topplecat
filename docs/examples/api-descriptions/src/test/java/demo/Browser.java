package demo;

import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

final class Browser {
  static final String CURRENT_USER = "/api/v1/me";
  static final String SESSION = "/api/v1/session";
  static final String WORKSPACES = "/api/v1/workspaces";
  static final String LOCALE_HEADER = "X-Locale";
  static final String WORKSPACE_NAME_FIELD = "name";

  private static final JsonMapper JSON = JsonMapper.builder().build();
  private final SampleApp.Running app;
  private final CookieManager cookies =
      new CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER);

  Browser(SampleApp.Running app) {
    this.app = app;
  }

  record Reply(int status, JsonNode body, RequestProbe.Seen trace) {
    Map<String, Object> sessionResult() {
      return Map.of("status", status, "hasSessionCookie", trace.hasSessionCookie());
    }
  }

  Reply getMe() throws Exception {
    return exchange(HttpRequest.newBuilder(app.baseUri().resolve(CURRENT_USER)).GET());
  }

  Reply submit(String username) throws Exception {
    var field = "username=" + URLEncoder.encode(username, StandardCharsets.UTF_8);
    return exchange(
        HttpRequest.newBuilder(app.baseUri().resolve(SESSION))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(field)));
  }

  Reply create(String locale, String name) throws Exception {
    var json = JSON.writeValueAsString(Map.of(WORKSPACE_NAME_FIELD, name));
    return exchange(
        HttpRequest.newBuilder(app.baseUri().resolve(WORKSPACES))
            .header(LOCALE_HEADER, locale)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json)));
  }

  private Reply exchange(HttpRequest.Builder builder) throws Exception {
    var id = java.util.UUID.randomUUID().toString();
    var request =
        builder
            .header("Accept", "application/json")
            .header("X-Probe", id)
            .timeout(Duration.ofSeconds(10))
            .build();
    try (var client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
      var response = client.send(request, HttpResponse.BodyHandlers.ofString());
      var trace = app.context().getBean(RequestProbe.class).take(id);
      var body =
          response.body().isEmpty() ? JSON.createObjectNode() : JSON.readTree(response.body());
      return new Reply(response.statusCode(), body, trace);
    }
  }
}

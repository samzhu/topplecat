package example.oidc;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;

public final class SyntheticIdentityApplication implements AutoCloseable {
  private static final String ISSUER = "https://identity.example.invalid";
  private static final String FLOW_STATE = "sample-state";
  private static final String AUTHORIZATION_CODE = "sample-code";
  private static final String SESSION_ID = "sample-session";

  private final HttpServer server;
  private final Connection database;
  private String pendingSubject;
  private String sessionSubject;
  private volatile boolean lastProfileRequestHadSessionCookie;

  private SyntheticIdentityApplication(HttpServer server, Connection database) {
    this.server = server;
    this.database = database;
  }

  public static SyntheticIdentityApplication start(Connection database) throws IOException {
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    var application = new SyntheticIdentityApplication(server, database);
    server.createContext("/", application::handle);
    try {
      server.start();
      return application;
    } catch (RuntimeException failure) {
      server.stop(0);
      throw failure;
    }
  }

  public URI baseUri() {
    return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/");
  }

  public boolean lastProfileRequestHadSessionCookie() {
    return lastProfileRequestHadSessionCookie;
  }

  @Override
  public void close() {
    server.stop(0);
  }

  private void handle(HttpExchange exchange) throws IOException {
    try (exchange) {
      var path = exchange.getRequestURI().getPath();
      if (path.equals("/api/v1/me") && exchange.getRequestMethod().equals("GET")) {
        profile(exchange);
      } else if (path.equals("/oauth2/authorization/entra-id")
          && exchange.getRequestMethod().equals("GET")) {
        redirect(exchange, "/oauth2/authorize?state=" + FLOW_STATE);
      } else if (path.equals("/oauth2/authorize")) {
        authorization(exchange);
      } else if (path.equals("/login/oauth2/code/entra-id")
          && exchange.getRequestMethod().equals("GET")) {
        callback(exchange);
      } else if (path.equals("/") && exchange.getRequestMethod().equals("GET")) {
        respond(exchange, 200, "text/plain; charset=utf-8", "signed in");
      } else {
        respond(exchange, 404, "text/plain; charset=utf-8", "not found");
      }
    }
  }

  private void profile(HttpExchange exchange) throws IOException {
    var cookie = exchange.getRequestHeaders().getFirst("Cookie");
    lastProfileRequestHadSessionCookie = cookie != null && cookie.contains("TOPPLECAT_SESSION=");
    if (hasQueryParameter(exchange.getRequestURI(), "username")
        || exchange.getRequestBody().readAllBytes().length != 0) {
      respond(exchange, 400, "application/json", "{\"error\":\"unexpected profile input\"}");
      return;
    }
    if (!lastProfileRequestHadSessionCookie || sessionSubject == null) {
      respond(exchange, 401, "application/json", "{\"error\":\"unauthorized\"}");
      return;
    }
    try (var statement =
        database.prepareStatement(
            "SELECT a.user_id, a.email FROM user_account a "
                + "JOIN user_oauth_identity i ON i.user_id = a.user_id "
                + "WHERE i.issuer = ? AND i.subject = ?")) {
      statement.setString(1, ISSUER);
      statement.setString(2, sessionSubject);
      try (ResultSet rows = statement.executeQuery()) {
        if (!rows.next()) {
          respond(exchange, 401, "application/json", "{\"error\":\"account unavailable\"}");
          return;
        }
        var userId = rows.getString("user_id");
        var email = rows.getString("email");
        if (rows.next()) {
          respond(exchange, 409, "application/json", "{\"error\":\"account ambiguous\"}");
          return;
        }
        respond(
            exchange,
            200,
            "application/json",
            "{\"userId\":\"" + userId + "\",\"email\":\"" + email + "\"}");
      }
    } catch (java.sql.SQLException exception) {
      respond(exchange, 500, "application/json", "{\"error\":\"account lookup failed\"}");
    }
  }

  private void authorization(HttpExchange exchange) throws IOException {
    if (hasQueryParameter(exchange.getRequestURI(), "username")) {
      respond(exchange, 400, "text/plain; charset=utf-8", "username must be form data");
      return;
    }
    if (exchange.getRequestMethod().equals("GET")) {
      respond(exchange, 200, "text/html; charset=utf-8", "<form><input name=\"username\"></form>");
      return;
    }
    if (!exchange.getRequestMethod().equals("POST")) {
      respond(exchange, 405, "text/plain; charset=utf-8", "method not allowed");
      return;
    }
    var contentType = exchange.getRequestHeaders().getFirst("Content-Type");
    var fields =
        parseForm(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
    var username = fields.get("username");
    if (!"application/x-www-form-urlencoded".equals(contentType)
        || username == null
        || !FLOW_STATE.equals(queryValue(exchange.getRequestURI(), "state"))
        || !accountExists(username)) {
      respond(exchange, 401, "text/plain; charset=utf-8", "login rejected");
      return;
    }
    pendingSubject = username;
    redirect(
        exchange,
        "/login/oauth2/code/entra-id?code=" + AUTHORIZATION_CODE + "&state=" + FLOW_STATE);
  }

  private void callback(HttpExchange exchange) throws IOException {
    var uri = exchange.getRequestURI();
    if (!AUTHORIZATION_CODE.equals(queryValue(uri, "code"))
        || !FLOW_STATE.equals(queryValue(uri, "state"))
        || pendingSubject == null) {
      respond(exchange, 401, "text/plain; charset=utf-8", "callback rejected");
      return;
    }
    sessionSubject = pendingSubject;
    exchange
        .getResponseHeaders()
        .add("Set-Cookie", "TOPPLECAT_SESSION=" + SESSION_ID + "; Path=/; HttpOnly; SameSite=Lax");
    redirect(exchange, "/");
  }

  private boolean accountExists(String subject) throws IOException {
    try (var statement =
        database.prepareStatement(
            "SELECT 1 FROM user_oauth_identity WHERE issuer = ? AND subject = ?")) {
      statement.setString(1, ISSUER);
      statement.setString(2, subject);
      try (ResultSet rows = statement.executeQuery()) {
        return rows.next() && !rows.next();
      }
    } catch (java.sql.SQLException exception) {
      throw new IOException("synthetic account lookup failed");
    }
  }

  private static boolean hasQueryParameter(URI uri, String name) {
    var query = uri.getRawQuery();
    return query != null
        && java.util.Arrays.stream(query.split("&"))
            .map(part -> part.split("=", 2)[0])
            .anyMatch(name::equals);
  }

  private static String queryValue(URI uri, String name) {
    var query = uri.getRawQuery();
    if (query == null) {
      return null;
    }
    return java.util.Arrays.stream(query.split("&"))
        .map(part -> part.split("=", 2))
        .filter(parts -> parts.length == 2 && name.equals(parts[0]))
        .map(parts -> URLDecoder.decode(parts[1], StandardCharsets.UTF_8))
        .findFirst()
        .orElse(null);
  }

  private static java.util.Map<String, String> parseForm(String body) {
    var values = new java.util.HashMap<String, String>();
    for (var field : body.split("&")) {
      var pair = field.split("=", 2);
      if (pair.length == 2) {
        values.put(
            URLDecoder.decode(pair[0], StandardCharsets.UTF_8),
            URLDecoder.decode(pair[1], StandardCharsets.UTF_8));
      }
    }
    return values;
  }

  private static void redirect(HttpExchange exchange, String location) throws IOException {
    exchange.getResponseHeaders().add("Location", location);
    exchange.sendResponseHeaders(302, -1);
  }

  private static void respond(HttpExchange exchange, int status, String contentType, String body)
      throws IOException {
    var bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", contentType);
    exchange.sendResponseHeaders(status, bytes.length);
    exchange.getResponseBody().write(bytes);
  }
}

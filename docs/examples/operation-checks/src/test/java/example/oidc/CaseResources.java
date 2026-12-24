package example.oidc;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;

final class CaseResources implements AutoCloseable {
  private Path databaseFile;
  Connection applicationDatabase;
  Connection verificationDatabase;
  SyntheticIdentityApplication application;
  HttpClient client;

  static CaseResources open() throws Exception {
    var resources = new CaseResources();
    try {
      var databaseDirectory = Path.of("build", "operation-checks");
      Files.createDirectories(databaseDirectory);
      resources.databaseFile =
          Files.createTempFile(databaseDirectory, "topplecat-oidc-case-", ".sqlite");
      var url = "jdbc:sqlite:" + resources.databaseFile;
      resources.applicationDatabase = DriverManager.getConnection(url);
      seed(resources.applicationDatabase);
      resources.verificationDatabase = DriverManager.getConnection(url);
      resources.application = SyntheticIdentityApplication.start(resources.applicationDatabase);
      resources.client =
          HttpClient.newBuilder()
              .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
              .followRedirects(HttpClient.Redirect.NEVER)
              .build();
      return resources;
    } catch (Exception failure) {
      try {
        resources.close();
      } catch (Exception closeFailure) {
        failure.addSuppressed(closeFailure);
      }
      throw failure;
    }
  }

  @Override
  public void close() throws Exception {
    Exception failure = null;
    failure = close(client, failure);
    failure = close(application, failure);
    failure = close(verificationDatabase, failure);
    failure = close(applicationDatabase, failure);
    if (databaseFile != null) {
      try {
        Files.deleteIfExists(databaseFile);
      } catch (Exception exception) {
        failure = append(failure, exception);
      }
    }
    if (failure != null) {
      throw failure;
    }
  }

  private static void seed(Connection database) throws SQLException {
    try (var statement = database.createStatement()) {
      statement.execute(
          "CREATE TABLE user_account (user_id TEXT PRIMARY KEY, email TEXT NOT NULL)");
      statement.execute(
          "CREATE TABLE user_oauth_identity (issuer TEXT NOT NULL, subject TEXT NOT NULL, user_id"
              + " TEXT NOT NULL)");
      statement.execute("INSERT INTO user_account VALUES ('acct-bob', 'bob@example.invalid')");
      statement.execute("INSERT INTO user_account VALUES ('acct-alice', 'alice@example.invalid')");
      statement.execute(
          "INSERT INTO user_oauth_identity VALUES ('https://identity.example.invalid', 'bob',"
              + " 'acct-bob')");
      statement.execute(
          "INSERT INTO user_oauth_identity VALUES ('https://identity.example.invalid', 'alice',"
              + " 'acct-alice')");
    }
  }

  static AccountReadback readAccount(Connection database, String subject) throws SQLException {
    try (var statement =
        database.prepareStatement(
            "SELECT a.user_id, a.email FROM user_account a "
                + "JOIN user_oauth_identity i ON i.user_id = a.user_id "
                + "WHERE i.issuer = ? AND i.subject = ?")) {
      statement.setString(1, "https://identity.example.invalid");
      statement.setString(2, subject);
      try (ResultSet rows = statement.executeQuery()) {
        if (!rows.next()) {
          return new AccountReadback(null, null, 0);
        }
        var account = new AccountReadback(rows.getString("user_id"), rows.getString("email"), 1);
        return rows.next() ? new AccountReadback(null, null, 2) : account;
      }
    }
  }

  HttpResponse<String> get(URI uri) throws Exception {
    return client.send(
        HttpRequest.newBuilder(uri).GET().build(), HttpResponse.BodyHandlers.ofString());
  }

  HttpResponse<String> postForm(URI uri, String name, String value) throws Exception {
    var body = name + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8);
    var request =
        HttpRequest.newBuilder(uri)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
    return client.send(request, HttpResponse.BodyHandlers.ofString());
  }

  static String location(HttpResponse<?> response) {
    return response.headers().firstValue("Location").orElseThrow();
  }

  private static Exception close(AutoCloseable resource, Exception failure) {
    if (resource == null) {
      return failure;
    }
    try {
      resource.close();
      return failure;
    } catch (Exception exception) {
      return append(failure, exception);
    }
  }

  private static Exception append(Exception failure, Exception next) {
    if (failure == null) {
      return next;
    }
    failure.addSuppressed(next);
    return failure;
  }

  record AccountReadback(String userId, String email, int rows) {}
}

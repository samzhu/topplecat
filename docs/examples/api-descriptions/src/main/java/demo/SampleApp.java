package demo;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/// Synthetic service. Only a loopback listener on a random port, no external systems.
@OpenAPIDefinition(info = @Info(title = "帳號服務", version = "1"))
@SpringBootApplication
public class SampleApp {
  public static Running start() {
    return new Running(
        SpringApplication.run(
            SampleApp.class,
            "--server.port=0",
            "--server.address=127.0.0.1",
            "--spring.main.banner-mode=off",
            "--springdoc.api-docs.enabled=false",
            "--spring.graphql.schema.locations=classpath*:graphql/",
            "--spring.graphql.schema.introspection.enabled=false",
            "--spring.graphql.schema.printer.enabled=false",
            "--spring.graphql.graphiql.enabled=false"));
  }

  public record Running(ConfigurableApplicationContext context) implements AutoCloseable {
    public URI baseUri() {
      return URI.create(
          "http://127.0.0.1:" + context.getEnvironment().getRequiredProperty("local.server.port"));
    }

    public void close() {
      context.close();
    }
  }
}

record Profile(@Schema(description = "登入名稱") String username) {}

record Workspace(@Schema(description = "工作區識別碼") String id, String name, String role) {}

record NewWorkspace(@Schema(description = "工作區名稱") String name) {}

@RestController
@RequestMapping("/api/v1")
class AccountController {
  @GetMapping(path = "/me", produces = "application/json")
  @Operation(operationId = "getCurrentUser", summary = "查詢自己的身分")
  @ApiResponse(responseCode = "200", description = "回傳目前使用者")
  @ApiResponse(responseCode = "401", description = "尚未登入", content = @Content)
  ResponseEntity<Profile> me(HttpServletRequest request) {
    var session = request.getSession(false);
    if (session == null) return ResponseEntity.status(401).build();
    String user = (String) session.getAttribute("user");
    return ResponseEntity.ok(new Profile(user));
  }

  @PostMapping(path = "/session", consumes = "application/x-www-form-urlencoded")
  @Operation(operationId = "signIn", summary = "送出登入表單")
  @ApiResponse(responseCode = "204", description = "建立範例工作階段")
  ResponseEntity<Void> signIn(
      @RequestParam("username") String username, HttpServletRequest request) {
    request.getSession(true).setAttribute("user", username);
    return ResponseEntity.noContent().build();
  }

  @PostMapping(path = "/workspaces", consumes = "application/json", produces = "application/json")
  @Operation(operationId = "createRestWorkspace", summary = "建立工作區")
  Workspace add(
      @Parameter(description = "顯示語系") @RequestHeader("X-Locale") String locale,
      @RequestBody NewWorkspace body) {
    return new Workspace("w-2", body.name(), "MANAGER");
  }

  // Deliberately has no Swagger annotations. This exercises Spring's inferred parameters.
  @GetMapping("/workspaces/{id}")
  Workspace lookup(
      @PathVariable String id,
      @RequestParam(required = false) Boolean expand,
      @RequestHeader(name = "X-Locale", required = false) String locale,
      @CookieValue(name = "theme", required = false) String theme) {
    return new Workspace(id, "範例", "MANAGER");
  }
}

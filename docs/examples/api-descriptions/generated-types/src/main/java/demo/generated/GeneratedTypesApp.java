package demo.generated;

import graphql.GraphqlErrorBuilder;
import graphql.execution.DataFetcherResult;
import graphql.schema.DataFetchingEnvironment;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import java.net.URI;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

@OpenAPIDefinition(info = @Info(title = "帳號服務", version = "1"))
@SpringBootApplication
public class GeneratedTypesApp {
  public static Running start() {
    var context =
        SpringApplication.run(
            GeneratedTypesApp.class,
            "--server.port=0",
            "--server.address=127.0.0.1",
            "--spring.main.banner-mode=off",
            "--springdoc.api-docs.enabled=false",
            "--spring.graphql.schema.locations=classpath*:graphql/");
    return new Running(context);
  }

  public record Running(ConfigurableApplicationContext context) implements AutoCloseable {
    public URI baseUri() {
      return URI.create(
          "http://127.0.0.1:" + context.getEnvironment().getRequiredProperty("local.server.port"));
    }

    @Override
    public void close() {
      context.close();
    }
  }
}

@Controller
class GeneratedGraphQlController {
  @QueryMapping
  demo.gql.types.Workspace workspace() {
    return new demo.gql.types.Workspace("w-1", "既有空間", "VIEWER");
  }

  @MutationMapping
  DataFetcherResult<demo.gql.types.Workspace> createWorkspace(
      @Argument("name") String name, DataFetchingEnvironment environment) {
    var result = DataFetcherResult.<demo.gql.types.Workspace>newResult();
    if ("既有空間".equals(name)) {
      return result
          .error(
              GraphqlErrorBuilder.newError(environment)
                  .message("工作區名稱已存在")
                  .extensions(Map.of("code", "NAME_TAKEN"))
                  .build())
          .build();
    }
    return result.data(new demo.gql.types.Workspace("w-2", name, "MANAGER")).build();
  }
}

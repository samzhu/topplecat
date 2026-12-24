package demo;

import graphql.GraphqlErrorBuilder;
import graphql.execution.DataFetcherResult;
import graphql.schema.DataFetchingEnvironment;
import java.util.Map;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

@Controller
class WorkspaceController {
  record Workspace(String id, String name, String role) {}

  @QueryMapping
  Workspace workspace() {
    return new Workspace("w-1", "既有空間", "VIEWER");
  }

  @MutationMapping
  DataFetcherResult<Workspace> createWorkspace(
      @Argument("name") String name, DataFetchingEnvironment environment) {
    var result = DataFetcherResult.<Workspace>newResult();
    if ("既有空間".equals(name)) {
      return result
          .error(
              GraphqlErrorBuilder.newError(environment)
                  .message("工作區名稱已存在")
                  .extensions(Map.of("code", "NAME_TAKEN"))
                  .build())
          .build();
    }
    return result.data(new Workspace("w-2", name, "MANAGER")).build();
  }
}

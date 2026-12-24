package demo.generated;

import demo.ops.model.NewWorkspace;
import demo.ops.model.Workspace;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
class GeneratedWorkspaceController implements demo.ops.WorkspaceApi {
  @Override
  public ResponseEntity<Workspace> add(String xLocale, NewWorkspace newWorkspace) {
    return ResponseEntity.ok(new Workspace("w-2", newWorkspace.getName(), "MANAGER"));
  }
}

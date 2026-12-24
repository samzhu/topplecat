package demo.ops.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.annotation.Generated;
import jakarta.validation.constraints.*;
import java.util.*;
import java.util.Objects;
import org.springframework.lang.Nullable;

/** Workspace */
@Generated(
    value = "org.openapitools.codegen.languages.SpringCodegen",
    comments = "Generator version: 7.28.0")
public class Workspace {

  private String id;

  private String name;

  private String role;

  public Workspace() {
    super();
  }

  /** Constructor with only required parameters */
  public Workspace(String id, String name, String role) {
    this.id = id;
    this.name = name;
    this.role = role;
  }

  public Workspace id(String id) {
    this.id = id;
    return this;
  }

  /**
   * 新工作區的識別碼
   *
   * @return id
   */
  @NotNull
  @Schema(name = "id", description = "新工作區的識別碼", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("id")
  public String getId() {
    return id;
  }

  @JsonProperty("id")
  public void setId(String id) {
    this.id = id;
  }

  public Workspace name(String name) {
    this.name = name;
    return this;
  }

  /**
   * 工作區顯示名稱
   *
   * @return name
   */
  @NotNull
  @Schema(name = "name", description = "工作區顯示名稱", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("name")
  public String getName() {
    return name;
  }

  @JsonProperty("name")
  public void setName(String name) {
    this.name = name;
  }

  public Workspace role(String role) {
    this.role = role;
    return this;
  }

  /**
   * 建立者在工作區的角色
   *
   * @return role
   */
  @NotNull
  @Schema(name = "role", description = "建立者在工作區的角色", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("role")
  public String getRole() {
    return role;
  }

  @JsonProperty("role")
  public void setRole(String role) {
    this.role = role;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    Workspace workspace = (Workspace) o;
    return Objects.equals(this.id, workspace.id)
        && Objects.equals(this.name, workspace.name)
        && Objects.equals(this.role, workspace.role);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, name, role);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class Workspace {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
    sb.append("    role: ").append(toIndentedString(role)).append("\n");
    sb.append("}");
    return sb.toString();
  }

  /**
   * Convert the given object to string with each line indented by 4 spaces (except the first line).
   */
  private String toIndentedString(@Nullable Object o) {
    return o == null ? "null" : o.toString().replace("\n", "\n    ");
  }
}

package demo.gql.types;

import demo.gql.Generated;
import java.util.Objects;

@Generated
public class Workspace {
  /** 工作區識別碼 */
  private String id;

  /** 工作區名稱 */
  private String name;

  /** 目前使用者的角色 */
  private String role;

  public Workspace() {}

  public Workspace(String id, String name, String role) {
    this.id = id;
    this.name = name;
    this.role = role;
  }

  /** 工作區識別碼 */
  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

  /** 工作區名稱 */
  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  /** 目前使用者的角色 */
  public String getRole() {
    return role;
  }

  public void setRole(String role) {
    this.role = role;
  }

  @Override
  public String toString() {
    return "Workspace{id='" + id + "', name='" + name + "', role='" + role + "'}";
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    Workspace that = (Workspace) o;
    return Objects.equals(id, that.id)
        && Objects.equals(name, that.name)
        && Objects.equals(role, that.role);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, name, role);
  }

  public static Builder newBuilder() {
    return new Builder();
  }

  @Generated
  public static class Builder {
    /** 工作區識別碼 */
    private String id;

    /** 工作區名稱 */
    private String name;

    /** 目前使用者的角色 */
    private String role;

    public Workspace build() {
      Workspace result = new Workspace();
      result.id = this.id;
      result.name = this.name;
      result.role = this.role;
      return result;
    }

    /** 工作區識別碼 */
    public Builder id(String id) {
      this.id = id;
      return this;
    }

    /** 工作區名稱 */
    public Builder name(String name) {
      this.name = name;
      return this;
    }

    /** 目前使用者的角色 */
    public Builder role(String role) {
      this.role = role;
      return this;
    }
  }
}

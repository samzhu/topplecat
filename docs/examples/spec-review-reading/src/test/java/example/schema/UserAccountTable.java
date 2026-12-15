package example.schema;

import io.github.samzhu.topplecat.junit.SpecColumn;
import io.github.samzhu.topplecat.junit.SpecConstraint;
import io.github.samzhu.topplecat.junit.SpecTable;

@SpecTable(
    name = "public.user_account",
    title = "使用者帳號",
    columns = {
      @SpecColumn(
          name = "user_id",
          type = "VARCHAR(64)",
          nullable = false,
          description = "內部帳號識別碼",
          rule = "首次建帳時由應用程式產生，之後固定"),
      @SpecColumn(
          name = "email",
          type = "VARCHAR(254)",
          nullable = true,
          description = "使用者聯絡信箱",
          rule = "由使用者維護；再次登入不得覆蓋已修改值"),
      @SpecColumn(
          name = "created_by",
          type = "VARCHAR(64)",
          nullable = false,
          description = "建立者",
          defaultValue = "system"),
      @SpecColumn(
          name = "created_at",
          type = "TIMESTAMPTZ",
          nullable = false,
          description = "建立時間",
          defaultValue = "CURRENT_TIMESTAMP"),
      @SpecColumn(
          name = "updated_by",
          type = "VARCHAR(64)",
          nullable = false,
          description = "最後異動者",
          defaultValue = "system"),
      @SpecColumn(
          name = "updated_at",
          type = "TIMESTAMPTZ",
          nullable = false,
          description = "最後異動時間",
          defaultValue = "CURRENT_TIMESTAMP")
    },
    constraints = {
      @SpecConstraint(
          name = "pk_user_account",
          kind = SpecConstraint.Kind.PRIMARY_KEY,
          columns = {"user_id"})
    })
public final class UserAccountTable {}

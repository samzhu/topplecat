package example.schema;

import io.github.samzhu.topplecat.junit.SpecColumn;
import io.github.samzhu.topplecat.junit.SpecConstraint;
import io.github.samzhu.topplecat.junit.SpecTable;

@SpecTable(
    name = "public.user_oauth_identity",
    title = "外部登入身分",
    columns = {
      @SpecColumn(name = "id", type = "VARCHAR(64)", nullable = false, description = "身分綁定識別碼"),
      @SpecColumn(
          name = "user_id",
          type = "VARCHAR(64)",
          nullable = false,
          description = "內部帳號識別碼",
          rule = "多筆身分可指向同一帳號"),
      @SpecColumn(name = "issuer", type = "VARCHAR(255)", nullable = false, description = "識別碼發行者"),
      @SpecColumn(
          name = "subject",
          type = "VARCHAR(255)",
          nullable = false,
          description = "外部識別碼",
          rule = "只保存合成來源 A 的值，不代表服務商保證"),
      @SpecColumn(
          name = "email",
          type = "VARCHAR(254)",
          nullable = true,
          description = "來源信箱",
          rule = "本例未從服務商取得"),
      @SpecColumn(
          name = "display_name",
          type = "VARCHAR(255)",
          nullable = false,
          description = "顯示名稱",
          rule = "缺少名稱時使用 subject"),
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
          name = "pk_user_oauth_identity",
          kind = SpecConstraint.Kind.PRIMARY_KEY,
          columns = {"id"}),
      @SpecConstraint(
          name = "fk_identity_account",
          kind = SpecConstraint.Kind.FOREIGN_KEY,
          columns = {"user_id"},
          referencedTable = "public.user_account",
          referencedColumns = {"user_id"}),
      @SpecConstraint(
          name = "uk_identity_subject",
          kind = SpecConstraint.Kind.UNIQUE,
          columns = {"issuer", "subject"})
    })
public final class UserOauthIdentityTable {}

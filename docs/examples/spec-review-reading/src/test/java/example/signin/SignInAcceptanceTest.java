package example.signin;

import io.github.samzhu.topplecat.junit.As;
import io.github.samzhu.topplecat.junit.SpecColumn;
import io.github.samzhu.topplecat.junit.SpecConstraint;
import io.github.samzhu.topplecat.junit.SpecTable;
import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
import io.github.samzhu.topplecat.junit.ToppleCase;
import io.github.samzhu.topplecat.junit.ToppleScenario;
import io.github.samzhu.topplecat.junit.ToppleStage;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;

/// 本範例為完全虛構的登入整合。來源、識別碼、電子郵件與預期值皆為合成資料， 不代表任何服務商文件或真實交付紀錄。
///
/// ## 外部資料依據
///
/// | 來源 | 可確認的內容 | 適用範圍 |
/// | --- | --- | --- |
/// | 合成來源 A | 模擬回應包含 `sub` | 僅為本次觀察，服務商是否保證提供仍未知 |
/// | 合成來源 B | 名稱缺少時以 `subject` 作為顯示名稱 | 應用程式的轉換規則 |
/// | 聯絡信箱 | 本例未從外部取得信箱 | 使用者自行維護，再次登入時保留 |
///
/// 此處沒有可引用的服務商保證。上述範例只描述合成資料與本機規則。
///
/// ## 登入與建帳流程
///
/// 1. 使用者發起登入，應用程式依 issuer 與 subject 查詢外部身分綁定。
/// 2. 首次登入建立帳號與綁定。參見 {@link #createsAccountForFirstSignIn}。
/// 3. 再次登入沿用帳號並保留修改過的聯絡信箱。參見 {@link #keepsEditedEmailOnRepeatSignIn}。
/// 4. 寫入失敗時不得留下孤立帳號或登入工作階段。此分支待驗收，尚無 Acceptance Condition。
///
/// 一個帳號可關聯多筆外部登入身分。欄位名稱不會替其他專案決定關聯基數。 合成儲存層與 API 回應分開核對。
///
/// ## 閱讀用 SQL
///
/// ```sql
/// SELECT user_id, issuer, subject
/// FROM user_oauth_identity
/// WHERE issuer = ? AND subject = ?;
/// ```
///
/// ## JSON 閱讀範例
///
/// ```json
/// {"userId":"U001","displayName":"使用者","contact":{"email":null},"active":true,"count":1,"literal":"\\u4f7f\\u7528\\u8005"}
/// ```
@SpecTable(
    name = "user_account",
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
@SpecTable(
    name = "user_oauth_identity",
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
          referencedTable = "user_account",
          referencedColumns = {"user_id"}),
      @SpecConstraint(
          name = "uk_identity_subject",
          kind = SpecConstraint.Kind.UNIQUE,
          columns = {"issuer", "subject"})
    })
@DisplayName("外部登入與帳號建立")
class SignInAcceptanceTest {
  /// 首次登入建立內部帳號與外部身分綁定。
  ///
  /// 以下 JSON 僅供說明。可執行的輸入與預期值位於 YAML Typed Case Rows。
  ///
  /// ```json
  /// {"userId":"U001","displayName":"external-001"}
  /// ```
  @ToppleAcceptanceTest("AC-LOGIN-001")
  @DisplayName("首次登入建立帳號與外部身分綁定")
  public void createsAccountForFirstSignIn(
      ToppleCase c, ToppleScenario scenario, SignInStage signIn) {
    scenario.given(signIn).prepareFirstSignIn(c);
    scenario.when(signIn).signIn(c);
    scenario.then(signIn).checkResponse(c);
    scenario.and(signIn).checkStoredRecords(c);
  }

  /// 再次登入使用既有綁定，並保留使用者修改過的聯絡信箱。
  ///
  /// ```json
  /// {"userId":"U001","email":"new@example.invalid"}
  /// ```
  @ToppleAcceptanceTest("AC-LOGIN-002")
  @DisplayName("再次登入保留使用者修改的聯絡信箱")
  public void keepsEditedEmailOnRepeatSignIn(
      ToppleCase c, ToppleScenario scenario, SignInStage signIn) {
    scenario.given(signIn).prepareRepeatSignIn(c);
    scenario.when(signIn).signIn(c);
    scenario.then(signIn).checkResponse(c);
    scenario.and(signIn).checkStoredRecords(c);
  }

  static class SignInStage extends ToppleStage {
    private final SyntheticAccountStore store = new SyntheticAccountStore();
    private String issuer;
    private String subject;
    private String providerDisplayName;
    private String providerEmail;
    private SignInResponse response;

    @As("準備首次登入的合成外部身分")
    void prepareFirstSignIn(ToppleCase c) {
      ProviderProfile profile = c.input("providerProfile", ProviderProfile.class);
      issuer = profile.issuer();
      subject = profile.subject();
      providerDisplayName = profile.displayName();
      providerEmail = profile.email();
    }

    @As("準備已有帳號與使用者修改信箱的再次登入")
    void prepareRepeatSignIn(ToppleCase c) {
      Account account = c.input("account", Account.class);
      Identity identity = c.input("identity", Identity.class);
      ProviderProfile profile = c.input("providerProfile", ProviderProfile.class);
      store.seed(account, identity);
      issuer = profile.issuer();
      subject = profile.subject();
      providerDisplayName = profile.displayName();
      providerEmail = profile.email();
    }

    @As("執行合成登入並建立或沿用帳號")
    void signIn(ToppleCase c) {
      Account account = store.findByIdentity(issuer, subject);
      boolean firstSignIn = account == null;
      if (firstSignIn) {
        account = new Account(c.input("newUserId", String.class), null);
      }
      String displayName =
          providerDisplayName == null || providerDisplayName.isBlank()
              ? subject
              : providerDisplayName;
      Identity identity =
          new Identity("I001", account.userId(), issuer, subject, providerEmail, displayName);
      store.save(account, identity);
      response = new SignInResponse(account.userId(), account.email(), displayName);
    }

    @As("核對登入 API 回應")
    void checkResponse(ToppleCase c) {
      c.verify("response", response);
    }

    @As("獨立讀回並核對合成儲存資料")
    void checkStoredRecords(ToppleCase c) {
      c.verify("stored", store.readback(issuer, subject));
    }
  }

  record ProviderProfile(String issuer, String subject, String displayName, String email) {}

  record Account(String userId, String email) {}

  record Identity(
      String id, String userId, String issuer, String subject, String email, String displayName) {}

  record SignInResponse(String userId, String email, String displayName) {}

  record StoredRecords(Account account, Identity identity, int accountRows, int identityRows) {}

  static class SyntheticAccountStore {
    private final Map<String, Account> accounts = new HashMap<>();
    private final Map<String, Identity> identities = new HashMap<>();

    void seed(Account account, Identity identity) {
      save(account, identity);
    }

    Account findByIdentity(String issuer, String subject) {
      Identity identity = identities.get(key(issuer, subject));
      return identity == null ? null : accounts.get(identity.userId());
    }

    void save(Account account, Identity identity) {
      accounts.put(account.userId(), account);
      identities.put(key(identity.issuer(), identity.subject()), identity);
    }

    StoredRecords readback(String issuer, String subject) {
      Identity identity = identities.get(key(issuer, subject));
      Account account = identity == null ? null : accounts.get(identity.userId());
      return new StoredRecords(account, identity, accounts.size(), identities.size());
    }

    private static String key(String issuer, String subject) {
      return issuer + "|" + subject;
    }
  }
}

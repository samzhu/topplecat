package example.signin;

import example.schema.UserAccountTable;
import io.github.samzhu.topplecat.junit.As;
import io.github.samzhu.topplecat.junit.SpecTables;
import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
import io.github.samzhu.topplecat.junit.ToppleCase;
import io.github.samzhu.topplecat.junit.ToppleScenario;
import io.github.samzhu.topplecat.junit.ToppleStage;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;

/// 帳號設定畫面使用登入流程共用的 `user_account` 定義。
///
/// 本類別只含合成資料。它示範另一個 Spec 如何引用同一張資料表，並非真實交付證據。
@SpecTables(UserAccountTable.class)
@DisplayName("帳號設定")
class AccountSettingsAcceptanceTest {
  /// 使用者修改信箱並再次登入後，帳號設定顯示儲存的信箱。
  @ToppleAcceptanceTest("AC-LOGIN-003")
  @DisplayName("帳號設定顯示已儲存的聯絡信箱")
  public void showsSavedEmail(ToppleCase c, ToppleScenario scenario, SettingsStage settings) {
    scenario.given(settings).loadsAccount(c);
    scenario.when(settings).opensAccountSettings();
    scenario.then(settings).emailMatches(c);
  }

  static class SettingsStage extends ToppleStage {
    private final Map<String, Account> store = new HashMap<>();
    private Account account;
    private String visibleEmail;

    @As("載入合成帳號資料")
    void loadsAccount(ToppleCase c) {
      account = c.input("account", Account.class);
      store.put(account.userId(), account);
    }

    @As("開啟帳號設定並讀取聯絡信箱")
    void opensAccountSettings() {
      visibleEmail = store.get(account.userId()).email();
    }

    @As("核對畫面顯示的信箱")
    void emailMatches(ToppleCase c) {
      c.verify("email", visibleEmail);
    }
  }

  record Account(String userId, String email) {}
}

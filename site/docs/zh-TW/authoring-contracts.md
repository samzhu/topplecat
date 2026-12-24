---
title: 把規則寫成可執行檢查
description: 先寫清楚 Java 交付必須做到什麼，讓實作 AI 與 ToppleCat 面對同一份公開契約。
page_id: authoring-contracts
language_code: zh-TW
language_name: 繁體中文
language_label: 目前語言
alternate_url: ../authoring-contracts/
alternate_language: en
alternate_label: English
alternate_en: ../authoring-contracts/
alternate_zh_tw: ./authoring-contracts/
markdown_url: authoring-contracts.md
copy_label: Copy Markdown
copied_label: Copied
---

# 把業務規則寫成可執行檢查

ToppleCat 0.6.0 使用 JDK 25 啟動 Gradle 背景程序，ToppleCat 與使用端驗收程式碼的
編譯目標都是 Java 25。此 target 決定 source 語法、Java SE API 與 bytecode 版本。
Contract compiler 使用 daemon 的 JDK 25 system compiler。

在請 AI 實作功能前，先用看得見的結果回答一個問題：發生什麼情況時，你會相信這條
規則真的有作用？

## 先寫規則，再談程式標記 {#contract-example}

假設規則是：「訂單成立後，系統要回傳含有正確總額的收據。」接著寫一筆具體例子，
讓開發者、產品負責人和 AI 都能讀懂：這台購物車送進去，應該拿到這張收據。

ToppleCat 不會替你定義什麼叫訂單成立。它保存人選定的規則和例子，在實作完成後檢查
雙方原本同意的內容。

在 ToppleCat 裡，描述流程的 Java 方法叫做 **Acceptance Method（驗收方法）**，JSON
或 YAML 例子叫做 **Typed Case Row（型別案例資料列）**。兩者合在一起，就是公開的
**Executable Contract（可執行契約）**。

## 用 Java 描述行為 {#acceptance-method}

每條選定規則，也就是 Acceptance Condition，都有一個公開的
`@ToppleAcceptanceTest("AC-...")` 方法。方法名稱要說清楚業務結果：

```java
@ToppleAcceptanceTest("AC-CART-COUPON")
@DisplayName("SAVE100 reduces the order subtotal")
void appliesCoupon(ToppleCase c, ToppleScenario scenario, CouponStage coupon) {
    scenario.given(coupon).a_payable_cart(c.input("cart", Cart.class));
    scenario.when(coupon).checks_out();
    scenario.then(coupon).receipt_shows_discount_and_discounted_subtotal(c);
}
```

這個方法應該短到可以當成一段故事閱讀。`ToppleCase` 提供當次例子，
`ToppleScenario` 記錄 Given、When、Then 的順序，`CouponStage` 裡的方法負責真正的
準備工作、服務呼叫與斷言。

想看能實際執行的完整寫法，可以選擇閱讀
[JUnit cart-orders 學習專案](https://github.com/samzhu/topplecat/tree/main/samples/junit-cart-orders)。
它使用 0.6.0 套件。試用本機版本時，請先讀[範例安裝步驟](https://github.com/samzhu/topplecat/blob/main/samples/junit-cart-orders/README.zh-TW.md#需求)。五項合成課程完成後，各會留下本機
HTML 驗證報告於 `build/topplecat/demo-reports/`。不需要先執行範例才能照著本頁撰寫。

方法格式有明確限制：`ToppleCase` 必須放第一個，後面是一個 `ToppleScenario`，再
接一個或多個不同的具體 Stage。Stage 不能是 final，並且要有可存取的無參數
constructor。每一行直接呼叫 `scenario.given|when|then|and(stage).step(...)`；
條件判斷、helper 與 assertions 放在 Stage 方法裡。

`@DisplayName` 與 `@As` 應使用審閱者看得懂的業務文字。這些人寫的句子會原樣
保留在契約與報告中。

## 加入輸入與預期結果 {#typed-case-rows}

公開案例列放在 `src/test/resources/topplecat/cases/`：

```yaml
- caseId: order-public-example
  acId: AC-ORDER-CREATE
  inputs:
    request: {items: [{sku: example-sku, quantity: 1}]}
  expected:
    response: {accepted: true}
```

每一列有四個部分：案例自己的 ID、它所屬的規則、輸入，以及預期結果。公開案例讓
實作 AI 知道規則長什麼樣子。審閱者控制的案例重用同一條規則與同一個方法，但會
選擇不同的邊界。它們不是祕密的新需求。

AI 收到的是公開契約。正式驗證之後執行的也是同一份公開內容，ToppleCat 不會在
交付後偷換另一套公開規格。

## 準備 Java 審閱內容 {#java-review-context}

每筆案例都依 BDD 順序完整閱讀。先讀完 Bob 的全部流程，再讀 Alice 的完整案例。

依 API 介面閱讀每個操作，包括接收端、方法、路徑或重新導向來源、具名輸入及其位置，以及必要回應。
只有 Step 確實檢查的省略項目才寫在 `@As`，未提及的 Header 仍屬未知。

### 案例 01：Bob 登入後查詢個人資料

**Given 假設** Bob 已有帳號，瀏覽器沒有工作階段。

**When 當** 使用同一個瀏覽器依序執行以下操作：

1. 不帶工作階段 Cookie、username 或 Body，向應用程式 GET `/api/v1/me`。預期 `401`，並檢查這次請求沒有工作階段 Cookie。
2. 向應用程式 GET `/oauth2/authorization/entra-id`。預期 `302`，並將回應的 `Location` 作為授權網址。
3. 向身分提供者 GET 該授權網址。預期 `200`，表單含 `username` 欄位。這個頁面回應沒有提供下一個請求要用的網址。
4. POST 到同一個授權網址，表單內容為 `username=bob`，編碼為
   `application/x-www-form-urlencoded`。預期 `302`，並將這次 POST 回應的 `Location` 作為回呼網址。
5. 向應用程式 GET 回呼網址。預期 `302`，導向同源的應用程式首頁，測試會檢查這項結果。
6. 帶工作階段 Cookie、不帶 username 或 Body，向應用程式 GET `/api/v1/me`。檢查這次請求有工作階段 Cookie。預期狀態 `200`，信箱為 `bob@example.invalid`。
7. 依已知的 issuer 與 subject 獨立讀回帳號。

**Then 那麼** 讀回一筆資料。個人資料 ID 非空白、不等於 Bob 提交的 username、整段符合合成範例格式，並等於讀回 ID。信箱等於案例中的 `bob@example.invalid`，也等於讀回信箱。

### 案例 02：Alice 登入後查詢個人資料

**Given 假設** Alice 已有帳號，瀏覽器沒有工作階段。

**When 當** 使用同一個瀏覽器依序執行以下操作：

1. 不帶工作階段 Cookie、username 或 Body，向應用程式 GET `/api/v1/me`。預期 `401`，並檢查這次請求沒有工作階段 Cookie。
2. 向應用程式 GET `/oauth2/authorization/entra-id`。預期 `302`，並將回應的 `Location` 作為授權網址。
3. 向身分提供者 GET 該授權網址。預期 `200`，表單含 `username` 欄位。
4. POST 到同一個授權網址，表單內容為 `username=alice`，編碼為
   `application/x-www-form-urlencoded`。預期 `302`，並將這次 POST 回應的 `Location` 作為回呼網址。
5. 向應用程式 GET 回呼網址。預期 `302`，導向同源的應用程式首頁，測試會檢查這項結果。
6. 帶工作階段 Cookie、不帶 username 或 Body，向應用程式 GET `/api/v1/me`。檢查這次請求有工作階段 Cookie。預期狀態 `200`，信箱為 `alice@example.invalid`。
7. 依已知的 issuer 與 subject 獨立讀回 Alice 的帳號。

**Then 那麼** 讀回一筆資料。個人資料 ID 非空白、不等於 Alice 提交的 username、整段符合合成範例格式，並等於讀回 ID。信箱等於案例中的 `alice@example.invalid`，也等於讀回信箱。

### Java 節錄：操作與檢查

以下節錄來自[可執行 Java 範例](https://github.com/samzhu/topplecat/blob/main/docs/examples/operation-checks/src/test/java/example/oidc/IdentityAcceptanceTest.java)。`form` 操作宣告接收者、`username` 的傳送位置，以及使用的網址。

```java
@Operation(
    id = "form",
    target = "身分提供者",
    method = "POST",
    uriFrom = "authorization",
    contentType = "application/x-www-form-urlencoded",
    expected = "formPostHttp")
@As("以表單送出案例中的 username，取得應用程式回呼網址。")
void submitLoginForm(
    @OperationInput(name = "username", in = OperationInput.In.FORM) String username)
    throws Exception {
  formPost = resources.postForm(authorizationUri, "username", username);
  var location = formPost.headers().firstValue("Location");
  assertTrue(location.isPresent(), "form POST must return a callback Location");
  callbackUri = authorizationUri.resolve(location.get());
}
```

個人資料 Step 只記錄選取的回應欄位。Java 斷言也會檢查請求是否帶有工作階段 Cookie。

```java
@Operation(
    id = "profile",
    target = "應用程式",
    method = "GET",
    uri = "/api/v1/me",
    expected = {"profileHttp", "apiResponse"})
@As("帶著登入後的工作階段 Cookie 再查詢本人資料，不帶 username 查詢參數或請求本文。")
void getCurrentUserWithSession() throws Exception {
  profile = resources.get(resources.application.baseUri().resolve("api/v1/me"));
  actualProfile = readProfile(profile.body());
  step().observe("profile", profileProjection(actualProfile));
  assertTrue(
      resources.application.lastProfileRequestHadSessionCookie(),
      "authenticated profile GET must send a session cookie");
}
```

讀回 Step 宣告格式與身分的檢查。以下節錄分別展示格式檢查，以及與獨立查回帳號的比較。

```java
@OperationCheck(operation = "profile", field = "/userId",
    operator = OperationCheck.Operator.MATCHES, pattern = "acct-[a-z]+")
```

ID 比較會明確指定來源操作與欄位。

```java
@OperationCheck(operation = "profile", field = "/userId",
    operator = OperationCheck.Operator.EQUAL, otherOperation = "accountReadback",
    otherField = "/user_account/user_id")
```

Then 方法會比較完整的預期鍵 `apiResponse`。

```java
  c.verify("apiResponse", emailProjection(actualProfile));
```

`acct-other` 符合格式，但與讀回 ID `acct-bob` 不同。因此格式檢查可以通過，身分比較仍會失敗。單憑這項不符，無法判定應用程式實際使用哪個帳號。完整範例還包含非空白、username 不相等、信箱、狀態碼與資料筆數檢查。

`MATCHES` 要求整個值符合模式。`FIND` 會搜尋值中的任一位置。`LOOKING_AT` 要求模式符合開頭。`flags` 使用 Java `Pattern` 旗標。此例在 `flags = 0` 且沒有行內修飾符時區分大小寫。`Pattern.CASE_INSENSITIVE` 可忽略大小寫。有效旗標可用 `|` 組合。

正則檢查的觀察值與模式都必須是存在的 JSON 字串。案例列也必須提供指定的模式輸入。

相等檢查的兩端值都必須存在，且可以是任何 JSON 值。存在的 JSON `null` 算一個值，兩個 `null` 相等。相等比較依 JSON 等價性處理。不同型別會比較不相等，但不會讓檢查無效。

處理器會在編譯期間驗證 Java 中的固定模式與旗標。模式輸入必須是 JSON 字串，並在所屬 Step 執行時編譯。運算元缺少、正則值或模式不是字串，或輸入模式格式錯誤時，執行中的檢查結果無效。`negated = true` 不會讓無效檢查通過。Step 正常返回後才會執行檢查。

Review 顯示宣告、來源路徑和靜態值。Verify 只顯示該次執行實際記錄的結果。瀏覽器不會執行 Java 正則。

在 Spec 中，每個示意 HTTP 請求或回應都放在各自的 `http` 程式碼區塊。固定範例要標明是固定內容。如果程式碼區塊看起來包含多則訊息，Review 會跳脫並保留原文，附上提示，不會猜測 Body 的界線。Spec 使用 Markdown 和 Java，不要加入 HTML 或 CSS。

在 repository 根目錄執行 `./gradlew -p docs/examples/operation-checks test`，即可使用目前 source checkout 建置範例。

### 依 BDD 順序閱讀 API 案例 {#api-case-reading}

Review 和 Verify 可沿用本機 Spring MVC 路由上的 OpenAPI 註解與 GraphQL Schema 說明。直接實作的 Controller 介面可提供路由、摘要與 Header 文字。DTO 可提供直接 record 屬性或一般公開 Bean getter 的欄位說明；請求屬性也要有 setter。即使 Controller 內宣告的 record 包在 `ResponseEntity<T>`，仍可沿用欄位說明。允許同名 `@JsonProperty`、`@Valid` 和 `@NotNull`。改名、忽略、隱藏、衝突或無法判定的屬性不會顯示說明。

生成來源範例中，介面提供操作摘要與 `X-Locale` Header 說明。DTO 說明請求的 `name`，以及回應的 `id`、`name` 和 `role`。

**還沒寫 Controller 時**，用專案原本的流程，在同一模組編譯 Spring MVC 介面與 DTO，
再執行 `./gradlew toppleCatReview --language zh-TW`。若只有一份符合條件的宣告，
請在請求上方找 `WorkspaceApi#add`，核對它是否屬於要驗收的服務。
Review 從編譯結果讀取說明，不啟動 Spring，也不負責產生程式碼。
有對應的 Controller 後，優先採用它的路由。原始欄名與預期的 `role = MANAGER` 仍由案例決定。

混合範例的登入 POST 宣告表單欄位 `username=bob`。REST 建立工作區時，`X-Locale=zh-TW` 在 Header，`name=專案花園` 在 JSON 本文。只有表單位置經過獨立檢查。

若 Spring 加上路徑前綴，請依客戶端使用的路徑宣告，例如 `GET /tenant/api/v1/me`。
公開案例執行 Verify 時，可以從 Spring Test 已載入的 MVC 路由找到 `/api/v1/me` 的
OpenAPI 摘要。登入帳號仍只寫在 POST。外部表單若沒有本機 Controller，就沿用測試本身的說明，
不必增加設定。

單改服務的說明文字不必重新封印。若變動測試引用且已受保護的查詢檔，Verify 會在 JUnit 執行前停止。請先檢查差異，再決定是否重新封印。

合成的[API 說明範例](https://github.com/samzhu/topplecat/tree/main/docs/examples/api-descriptions)中，原始 `unique-name` 和 `duplicate-name` 都預期 HTTP `200`。`Current.graphql` 選取既有工作區的 `name` 和 `role`。`Create.graphql` 以 `identifier` 作為 `id` 的別名，並選取 `role`，但不選取 `name`。

唯一名稱案例預期 `data.created.identifier=w-2` 和 `data.created.role=MANAGER`。重複名稱案例預期 `data.created=null` 和 `errorCodes=[NAME_TAKEN]`。

選用的生成來源版本包含兩個 AC 和三個範例。它的 GraphQL 客戶端沒有提供 HTTP 狀態，因此不做 GraphQL 傳輸狀態斷言。REST 案例獨立檢查回應 JSON 的 `role` 鍵，不依賴生成 DTO getter。

Spec Review 可在每個相關 AC 顯示一次已確認的查詢檔名及其 Step 參照。若無法確認，報告會指出是哪個步驟。Verify 會先比對本次完整契約與封印。通過後，報告才會標為「與封印一致的測試查詢檔」。這不表示 HTTP 請求已送出。

範例沿用專案的 `RestTestClient`。兩個步驟各自選取查詢檔，交給同一個方法送出 HTTP 請求。
這段程式碼以靜態匯入方式使用 `ToppleGraphQl.document`。

```java
// 查詢步驟
current = execute(
  document("Current"),
  Map.of());

// 建立步驟
created = execute(
  document("Create"),
  Map.of("title", title));
```

請在受檢的公開步驟內直接呼叫，以常數指定不含副檔名的檔名。每個名稱只放一份 UTF-8 測試檔。
找不到檔案或有重名時，無法封印。[完整測試](https://github.com/samzhu/topplecat/blob/main/docs/examples/api-descriptions/src/test/java/demo/WorkspaceTest.java)
會核對兩次請求寫出的 `query`，並只在建立時核對 `variables.title`。

已在步驟內直接呼叫 `GraphQlClient.documentName(...)` 的專案可沿用原寫法。`HttpSyncGraphQlClient` 繼承了這個方法，
也符合此範圍。`GraphQlTester.documentName(...)` 屬於另一個 Spring API，不在此辨識範圍內。
使用 `GraphQlTester` 的測試仍可執行，但 ToppleCat 不會確認該查詢檔，也不會為這個呼叫加入
GraphQL 說明。Spring Client 預設從 classpath 的 `graphql-documents/` 載入檔案，Tester
預設使用 `graphql-test/`。ToppleCat 核對的命名查詢檔位於
`src/test/resources/graphql-documents/<name>.graphql` 或 `.gql`。保留專案現有的 Client 即可。

只有當已宣告的回應欄位路徑，依別名對應到查詢根欄位及其直接選取欄位時，才會顯示欄位說明。
例如，`query Members { members { role } }` 可配對 `members` 根欄位的摘要。
`/data/members/0/role` 無法配對 `role` 的 SDL 說明，因為路徑含有清單索引。
更深層的選取集合，例如 `query Team { team { members { role } } }`，可能讓該操作的所有說明都省略。
查詢檔辨認、選用的 SDL 文字和 Client 實際行為是不同資訊。Check 不會觀察回應。
若原始 JSON 中的 `role` 是否存在很重要，請在 JUnit 中斷言該鍵，並於 Verify 查看記錄結果。

這些說明只協助審閱者理解已宣告的欄位，不會設定預期值，也不能證明客戶端實際送出什麼。
Java 檢查與型別案例資料列仍是可執行契約。請見七操作[Java 範例](https://github.com/samzhu/topplecat/blob/main/docs/examples/operation-checks/src/test/java/example/oidc/IdentityAcceptanceTest.java)
及其[案例資料](https://github.com/samzhu/topplecat/blob/main/docs/examples/operation-checks/src/test/resources/topplecat/cases/oidc.yml)。

acceptance skill 可以把你提供的原始 Spec 草稿整理成 Java 驗收方法、Javadoc 與型別案例列。
保留已確認的規則與既有 AC ID。規則有歧義時，先請負責人確認。

類別 Javadoc 說明共享背景與涵蓋範圍。方法 Javadoc 說明情境背景，並標示參考範例。
類別上的 JUnit `@DisplayName` 可作為審閱頁標題。Java 實作可執行的斷言，JSON/YAML
保存預期值。審閱者可在索引開啟各類別的頁面，也可指定要審閱的完整類別名稱。

### 撰寫結構化模型文件 {#structured-model}

0.6.0 支援在驗收類別內宣告 `@SpecTable`，也能用 `@SpecTables` 引用共用資料表類別。
每張表包含名稱、標題、依序排列的 `@SpecColumn` 與具名限制。欄位必須明確指定可否為空。
欄位的 `generation` 會與 native SQL 型別分開記錄 identity。來源能觀察時，擷取會記錄
`GENERATED ALWAYS AS IDENTITY` 或 `GENERATED BY DEFAULT AS IDENTITY`。限制可宣告主鍵、唯一鍵或外鍵；
外鍵要寫出目標資料表與依序排列的目標欄位。這些註解描述人撰寫的模型，不會產生 SQL、
斷言或業務規則。

敘述使用 Markdown Javadoc（`///`）。使用 `{@link #methodName}` 連結同一類別的方法。
只有 compiler 能解析到已檢查 Acceptance Method 的引用才會成為連結。無法解析的引用保留原文。
[合成離線登入範例](https://github.com/samzhu/topplecat/blob/main/docs/examples/spec-review-reading/README.md)展示兩張資料表與可執行案例列。
[Spring Boot cart-orders 範例](https://github.com/samzhu/topplecat/tree/main/samples/spring-boot-cart-orders)
則展示在 Spring 測試環境中使用相同的驗收契約。

### 多個 Spec 共用資料表定義 {#shared-table-catalog}

登入與帳戶設定若共用 `user_account`，可只定義一次，再由相關驗收類別引用。若資料庫結構變更
將 `email` 從 `VARCHAR(120)` 擴充到 `VARCHAR(254)`，請執行一次更新工作並檢查產生的 Java 差異。
工作會在 ToppleCat 自己的暫時 PostgreSQL 容器中套用 Liquibase 變更檔，不會連到開發資料庫。
驗收方法仍須檢查回應，並讀回已儲存的 email。

若要手寫定義，請在 `src/test/java` 的 Java 類別上加 `@SpecTable`：

```java
@SpecTable(
    name = "public.user_account",
    title = "使用者帳號",
    columns = {
        @SpecColumn(
            name = "email",
            type = "VARCHAR(254)",
            nullable = true,
            description = "聯絡信箱")
    })
final class UserAccountTable {}
```

```java
@SpecTables(UserAccountTable.class)
class SignInAcceptanceTest { /* Acceptance Methods and Steps */ }
```

只供一個 Spec 使用的資料表可保留在驗收類別內宣告。共用類別也可手寫。請勿手動修改產生的類別。註解模型
無法表達所有資料庫物件，分享產生結果前請查看私有報告中的涵蓋缺口。

執行 `./gradlew toppleCatSchema`；子專案可使用完整路徑，例如
`./gradlew :backend:toppleCatSchema`。Check、test、Review 和 Verify 不會執行這項更新，預設流程也不需要
額外的 schema 設定。ToppleCat 只檢查主程式資源檔和已宣告的依賴，不會解析依賴、不會啟動 Spring，也不會執行測試。

Spring Boot 專案預設使用 `src/main/resources/db/changelog/db.changelog-master.yaml` 作為 Liquibase 主檔。
若主程式資源中有多個可能的主檔，請指定要使用的檔案。路徑相對於目前模組：

```kotlin
toppleCat {
  schema {
    rebuildSettings.put("changelog", "src/main/resources/db/changelog/application.yaml")
  }
}
```

重新建立資料庫結構需要 Docker 或相容的容器執行環境。專案也必須在主程式執行階段相依項中宣告 PostgreSQL JDBC driver；
只放在測試執行階段的 driver 不算。條件符合時，ToppleCat 會在自己的暫時 PostgreSQL 容器中套用 Liquibase 變更檔，
不會連接專案的 `DataSource` 或開發資料庫，也不會使用專案 URL 或憑證。若入口重複或無法解析、缺少主程式 PostgreSQL driver，
或資料庫類型的依賴宣告不明確或不受支援，Gradle 工作會報錯停止。結構擷取不完整時也會失敗，並保留先前產生的 Java 檔。
失敗原因可能只顯示在 Gradle 輸出中；若工作產生 `build/topplecat/schema/report.md`，請一併查看其中的涵蓋缺口。

`namespaces` 留空時，工作會在套用變更檔後自動尋找應用程式使用的資料庫結構。結果會排除 PostgreSQL 系統資料表、由擴充功能管理的資料表，以及 Liquibase 自己的紀錄表。預設會為所有結果產生 Java 類別；設定 `shareableTables` 可限制要產生的資料表。若找不到變更檔，也未設定離線快照，工作會正常結束並保留原始碼，不會產生資料表類別。
若要手動匯入離線來源，請明確設定 `snapshotFile`、`namespaces` 和 `shareableTables`：

```kotlin
toppleCat {
  schema {
    snapshotFile = layout.projectDirectory.file("schema/snapshot.json")
    namespaces = listOf("public")
    shareableTables = listOf("public.user_account")
    packageName = "example.schema"
  }
}
```

私有 `inventory.json`（結構清單）和 `report.md` 留在 `build/topplecat/schema/`。工作會先驗證，再替換受管理的 Java，
保留手寫與範圍外檔案；擷取失敗時也保留舊版。提交前請檢查 Java 差異。結構差異供人審閱，不會改變 Gate 判定。

## 確認預期結果真的有比較

讀取預期值不等於驗證它。使用 `c.verify("receipt", actual)`，把實際收據
和人寫下的完整預期收據比較。ToppleCat 會記錄每個最上層預期值是否真的被斷言、只是
被讀取，或根本沒有執行到。

如果一條規則應該對很多輸入都成立，可以再寫公開的 `@ToppleProperty`。例如：商品
順序改變不應影響訂單總額。性質檢查使用有界的產生輸入，透過自己的獨立檢查回報；
它不會取代具體案例。

## 決定要交給 AI 什麼 {#human-completeness}

AI 可以依照人已確認的規則，完成 Java 接線和案例檔案。把本頁、選定的業務規則與公開
例子交給它，要求每條規則只用一個 Acceptance Method，並比較完整、可觀察的結果。

規則與例子是否完整，仍由人決定。契約裡沒寫退款例外、VIP 折扣或法規要求，
ToppleCat 不會自行推論，也不會替組織批准交付。

接著閱讀[ToppleCat 如何檢查交付](verification-and-evidence.md#delivery-example)，了解同一份
公開契約如何變成這次執行的證據。精確的參數與
輸入產生器規則保留在 repository 的
[authoring guide](https://github.com/samzhu/topplecat/blob/main/docs/guide/authoring.md)。

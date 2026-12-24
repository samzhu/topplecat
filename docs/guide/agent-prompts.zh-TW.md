# ToppleCat 0.6.0｜在自己的專案安裝技能、準備驗收

把這份說明交給使用 Java、JUnit 和 Gradle 的團隊。以會員登入為例，先請 Agent 釐清「再次登入能否覆蓋使用者改過的信箱」，確認規則後才寫測試。審閱者能直接讀產生的 HTML，無須手寫網頁。

## 第一次安裝或更新

在**要驗收的專案根目錄**開啟 Codex。只需要 [topplecat-acceptance](https://github.com/samzhu/topplecat/tree/main/.agents/skills/topplecat-acceptance)。安裝技能讓 Agent 知道怎麼做，Gradle 外掛與 JUnit 才負責執行。兩者可以分開設定。

先閱讀技能來源。若專案已有自訂版，先保存並比對差異。下面的 Codex 指令會自動確認安裝，請勿直接覆蓋團隊修改。需要 Node.js 和 npx，無須全域安裝。其他 Agent 可省略 `--agent codex -y`，在互動選單選擇自己的 Agent 與專案範圍。

```bash
npx --yes skills@latest add samzhu/topplecat --skill topplecat-acceptance --agent codex -y
```

也可以直接貼給 Agent：

```text
請在目前 Git 專案根目錄安裝或更新 samzhu/topplecat 的 topplecat-acceptance。
只安裝此技能到專案，不改全域設定。先檢查既有技能與 skills-lock.json。
若有團隊自訂內容，先列出差異與保留方式，等我確認再覆蓋。
若沒有自訂內容，請執行
npx --yes skills@latest add samzhu/topplecat --skill topplecat-acceptance --agent codex -y
核對 .agents/skills/topplecat-acceptance/SKILL.md 的 topplecat-version 為 0.6.0，
檢查 references/ 內容並核對 skills-lock.json 的來源與檔案雜湊。回報變更，先不改業務程式。
```

團隊共用時，審查後把 `.agents/skills/topplecat-acceptance/` 和 `skills-lock.json` 一起納入版控。若目前對話找不到技能，從同一專案開新對話，請 Agent 先讀專案內的 SKILL.md。安裝指令取自上游目前版本，日後更新請再次核對版本。

**已封印的專案**請先依[升級步驟](../releases/0.6.0.zh-TW.md#安全升級已封印的契約)，由 Reviewer 用原版本還原並私下備份審閱者原始碼。

## 設定 Java 專案

```text
$topplecat-acceptance
請先讀專案內的技能，找出含 gradlew 的建置目錄及目標模組。
到該目錄檢查 ./gradlew --version 和現有 JUnit 設定。
確認 Gradle daemon 使用完整 JDK 25，編譯目標為 Java 25。若不符，先列出需要調整的地方。
從 Maven Central 解析 Gradle 外掛 io.github.samzhu.topplecat 和
測試依賴 io.github.samzhu.topplecat:topplecat-junit，兩者皆用 0.6.0。
檢查外掛與相依套件兩處的倉庫設定，沿用團隊的鏡像與版本管理。
若尚未上架，請回報兩者的解析結果。只有我指定本機試用時才切換來源。
只補缺漏，保留既有測試。執行 ./gradlew tasks --all 確認目標模組提供 toppleCatCheck 和 toppleCatReview。

檢查模組是否已有公開的 Java 驗收方法與對應的 JSON 或 YAML 案例列。
若尚未撰寫，先回報缺少的項目。只有我指定在私有空白模組預覽時，才執行 toppleCatInit。
範例包含審閱者資料，不要交給實作 Agent，也不要把示範案例視為正式業務驗收。
```

## 先討論規則

替換下面的功能與檔案名稱，提供已去識別化的資料。

```text
$topplecat-acceptance
請閱讀會員登入的需求、登入 API、資料表與現有測試。這一步只討論，不改檔。
依序整理首次登入、再次登入、寫入失敗時的流程，列出每一步讀寫哪些欄位。
區分外部服務承諾、範例觀察、內部轉換和未知事項。
先找現有 Spring MVC 介面、OpenAPI 註解、DTO、GraphQL Schema 與查詢檔。
若專案已有產生程式碼的流程，確認哪些型別已編譯進本模組。ToppleCat 不負責產生程式碼。
依請求順序列出方法、路徑、參數位置和原始欄名。文件說明、案例預期和實測結果請分開。
用具體輸入、預期回應和資料庫結果列出待確認的案例，先問我最影響驗收的問題。
```

## 確認後才寫驗收與預覽

以下是合成範例。請換成自己團隊確認過的 AC 編號與規則。

```text
$topplecat-acceptance
已確認 AC-LOGIN-002：再次登入時保留使用者自行修改的信箱。
原本儲存 me@example.com，外部服務回傳 old@example.com，
預期 API 回應與重新查詢的帳號信箱都是 me@example.com。
請用 Java/JUnit 撰寫 Given、When、Then，分別檢查回應和獨立回讀的資料。
在 Step 用 @Operation 宣告操作，@OperationInput 指出案例值實際放在哪裡。
例如 username 只放在登入表單。後續 GET 若只帶 Cookie，就不要重複列入 username。
用 c.verify 比對完整預期值。若要跨操作比對，只觀察必要欄位，再用 @OperationCheck 宣告關係。
沿用既有客戶端、登入與資料存取。使用 GraphQL 時，在 Step 直接選取已確認的查詢檔。
優先用 @SpecTables 引用已審閱的共用資料表。用 /// Markdown Javadoc 補充業務規則，
將輸入和預期放在 JSON 或 YAML。不要重抄 API 說明，也不要手寫 HTML 或 CSS。
保留原有測試與 AC，不改業務實作。執行 toppleCatCheck 和 toppleCatReview --language zh-TW，
給我 HTML 路徑、變更檔案與未決問題。停在預覽，不封印、不宣稱驗收通過。
```

開啟目標模組的 `build/topplecat/reports/review/index.html`。分享預覽時保留整個 review 目錄。若是多模組，請在任務前加上實際模組路徑，例如 `./gradlew :backend:toppleCatReview --language zh-TW`。

## 交付後檢查結果

審閱者先確認完整契約，在受控環境執行 `./gradlew toppleCatSeal`，再交付公開測試與案例給實作 Agent。完成後由審閱者執行 `./gradlew toppleCatVerify`。以下提示詞只給有審閱權限的 Agent。

```text
$topplecat-acceptance
請核對這次 Verify 的範圍和 build/topplecat/evidence.json，
說明實際執行哪些檢查、觀察到什麼、為何能或不能判定通過。
缺少本次證據時明確說明。不要用一般 test 成功或 HTML 預覽代替驗收。
給實作 Agent 的回饋只使用允許公開的資訊，不揭露審閱者專用資料。
```

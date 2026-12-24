---
title: ToppleCat 0.6.0 發行說明
description: 依 BDD 順序閱讀 API 操作和檢查，沿用既有介面說明，保護審閱過的 GraphQL 查詢檔。
page_id: release-notes
language_code: zh-TW
language_name: 繁體中文
language_label: 目前語言
alternate_url: ../release-notes/
alternate_language: en
alternate_label: English
alternate_en: ../release-notes/
alternate_zh_tw: ./release-notes/
markdown_url: release-notes.md
copy_label: 複製 Markdown
copied_label: 已複製
---

# ToppleCat 0.6.0 {#current-release}

從未登入的 401 到登入後讀回帳號，現在一份離線報告就能看完，測試也能沿用專案的 API 說明，省去逐案抄寫的工作。

## 安全升級已封印的契約 {#upgrade-a-sealed-contract-safely}

封印包含 ToppleCat 版本。升級後，舊封印和舊報告資料都無法作為新版驗收證據。

1. 升級前，Reviewer 先在受保護的工作目錄以**原本安裝的版本**執行 `./gradlew toppleCatRestore`，私下備份審閱者原始碼。若無法讀取舊狀態，請先用原工具還原已確認的原始碼。
2. 將 Gradle 外掛和 `topplecat-junit` 一起升級到 `0.6.0`。更新專案內的 `topplecat-acceptance` 技能，檢查本機修改是否保留。
3. 執行 `./gradlew toppleCatCheck` 和 `./gradlew toppleCatReview`。核對完整契約、驗證政策與引用的查詢檔。經授權審閱後才執行 `./gradlew toppleCatReseal`。首次封印請用 `./gradlew toppleCatSeal`。
4. 執行 `./gradlew toppleCatVerify`，查看這次產生的驗證報告與 `build/topplecat/evidence.json`。Verify 不會更新封印。

已停用的 Markdown `--spec` 選項仍不受支援。Review 和 Verify 可用 `--test-class` 選取類別。只有 Verify 能用 `--ac` 指定單一驗收條件。

## 看懂每個值屬於哪次請求

在[登入範例](https://github.com/samzhu/topplecat/tree/0.6.0/docs/examples/operation-checks)中，`username=bob` 放在 POST 表單。後面的 `GET /api/v1/me` 使用工作階段 Cookie。每一步各自列出 401、重新導向或 200。檢查登入頁有沒有指定欄位，則屬於對回應的驗證。

用 `@Operation` 與 `@OperationInput` 依 BDD 順序呈現個別案例。固定預期值留在案例資料列，每個預期項目都用 `c.verify(...)` 完整核對。若需跨步比較，用 `step().observe(...)` 記錄必要欄位。`@OperationCheck` 失敗時能指出比較的兩端，例如回應的 `userId` 和資料庫的 `user_account.user_id`。報告也區分非空白字串、正則整段比對、搜尋和前綴比對。缺少比較值時，即使反向判斷也無法通過。

Review 呈現測試宣告。Verify 才會加入本次記錄的結果與差異。實際送出的請求仍由測試觀察。請使用合成資料並妥善保管報告，遮蔽功能只涵蓋可辨識的憑證。

## 沿用專案既有的 API 說明

[REST 與 GraphQL 範例](https://github.com/samzhu/topplecat/tree/0.6.0/docs/examples/api-descriptions)展示如何沿用 Spring MVC 路由和 DTO 上可辨識的 OpenAPI 註解，包括 `ResponseEntity<T>` 包裝的 record。尚未實作 Controller 時，Review 可列出同一模組中唯一符合的已編譯介面，請確認它屬於預定的服務。有符合的 Controller 後會優先採用。

GraphQL 可沿用本機 Schema 說明查詢選取的欄位。`role` 必須等於 `MANAGER` 仍由案例決定。若回應是 `VIEWER`，Verify 會直接列出差異。無法明確配對的說明會省略。專案沿用自己的程式碼產生器、HTTP 客戶端和日誌設定。Review 讀取編譯產物，不啟動 Spring，也不送出請求。

## 保護審閱過的查詢檔

在公開 Step 中直接呼叫 `ToppleGraphQl.document("Create")` 或受支援的 Spring `GraphQlClient.documentName(...)`，並在 `src/test/resources/graphql-documents/` 放置唯一對應的 `.graphql` 或 `.gql` 測試檔。

封印涵蓋完整契約中已確認的查詢檔內容。即使只驗證部分案例，Verify 仍會先核對所有受保護的檔案。位元組不同時，完整性檢查會在 JUnit 執行前失敗。無法確認實際使用的資源時，完整性證據不足，也會停止執行。請比對原檔、建置處理後的副本與執行時資源。只改服務的 API 說明文字不必重新封印。

## 分辨哪些突變檢查已完成

若公開案例已通過，但 PIT 無法完成原始程式檢查，報告會保留公開案例的結果，並說明突變測試證據不足。ToppleCat 啟動 PIT 時保留 Gradle 測試類別路徑的順序，避免路徑排序讓相依套件的 `graphql/` 目錄排到應用程式的 Schema 前面。

執行期間可查看經過時間和已收到的結果數。報告分別計算不同的突變，以及各驗收條件漏掉的突變次數。PIT 的 `RUN_ERROR` 代表測試該次變更時發生執行錯誤。判斷原因或測試有沒有偵測到變更前，請先核對本次技術證據。

## 讓多份規格共用資料表定義

從 0.4.0 升級也能使用 `@SpecTables`。當 `email` 從 `VARCHAR(120)` 擴成 `VARCHAR(254)`，只需審查一份共用定義。原有的行內 `@SpecTable` 仍可使用。

需要更新產生的定義時，才執行 `./gradlew toppleCatSchema`。自動重建需要可唯一判定的 Liquibase 根檔、主程式執行階段已宣告的 PostgreSQL 驅動程式，以及相容 Docker 的容器環境。重建使用獨立的暫用資料庫。離線匯入 JSON 快照可設定 `snapshotFile`、`namespaces` 和 `shareableTables`。請審查產生的差異，實際寫入的值仍須由測試獨立讀回核對。

## 需求 {#jdk-25}

請用 JDK 25 執行 Gradle，驗收程式碼以 Java 25 為編譯目標。維持原有四個模組，沿用 API 說明不需要額外任務或相依套件。

讀取產生的 JSON 時，請核對格式識別碼 `topplecat.compiler-scenario.v3`、`topplecat.contract-definition.v4`、`topplecat.verification-run.v2`、`topplecat.review-view.v10` 和 `topplecat.verification-view.v13`。正式證據沿用 `topplecat.evidence.v2`。

## 手動移除舊報告 {#manual-output-cleanup}

請手動移除 `build/topplecat/` 下過期的報告輸出和 `evidence.json`，保留 Reviewer Custody 與專案原始碼，再針對目前的契約重新執行 Review 和 Verify。

## 完整變更

[比較 0.4.0 與 0.6.0](https://github.com/samzhu/topplecat/compare/0.4.0...0.6.0) · [自 0.5.0 標籤以來的變更](https://github.com/samzhu/topplecat/compare/0.5.0...0.6.0)

## 0.5.0 發行說明 {#release-050}

[0.5.0 發行說明](https://github.com/samzhu/topplecat/blob/0.5.0/docs/releases/0.5.0.zh-TW.md)

## 0.4.0 發行紀錄 {#release-040}

ToppleCat 0.4.0 推出以 Java 撰寫的 Spec Review，並要求使用 JDK 25 執行 Gradle 和契約編譯器。四個模組都以 Java 25 編譯。此版新增 Markdown Javadoc、結構化 Java 資料表宣告、離線 Review 導覽、範圍選擇，以及更清楚的 JSON 和報告閱讀方式。請看 [0.4.0 發行說明](https://github.com/samzhu/topplecat/blob/0.5.0/docs/releases/0.4.0.zh-TW.md)。

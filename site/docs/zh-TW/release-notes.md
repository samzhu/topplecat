---
title: ToppleCat 0.5.0 發行說明
description: 共用經審閱的 Java 資料表定義，並用明確的結構擷取工作更新。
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

# ToppleCat 0.5.0 {#current-release}

Liquibase 將 `email` 從 `VARCHAR(120)` 擴大到 `VARCHAR(254)` 後，執行一次 `./gradlew toppleCatSchema`。

提交前檢查產生的差異，確認相關 Spec 都反映更新後的欄位。例如登入與帳戶設定若共用帳號資料表，請一併確認兩邊。驗收仍會分別核對 API 回應，並獨立讀回資料庫中的信箱。

## 共用資料表定義

在 `src/test/java` 的 Java 類別上宣告 `@SpecTable`，再由驗收類別使用 `@SpecTables` 引用。Spec Review 會建立 Spec 與資料表的連結；資料表只會反向連到目前選取契約中的 Specs。既有在驗收類別內宣告的 `@SpecTable` 仍可使用。

引用的 Java 原始碼會納入完整 Mechanical Seal，即使 Review 只選一個類別也一樣。已封存內容變更時，仍須重新 Review 和 Reseal。資料表定義描述結構，不會增加斷言，也無法證明資料庫行為。

## 更新資料表目錄

執行 `./gradlew toppleCatSchema` 可更新目前模組；子專案請使用限定 task 路徑。不需要 schema 設定。工作會檢查主程式資源與已宣告的 PostgreSQL driver，不解析使用端依賴、不啟動 Spring，也不執行測試。

若要套用資料庫結構變更檔，主程式資源中必須只有一個明確的 Liquibase 主入口，主程式執行階段也必須宣告 PostgreSQL JDBC driver。符合這些條件後，重建還需要 Docker 相容的容器執行環境。

ToppleCat 會使用固定版本的獨立擷取相依套件，在自己的暫時 PostgreSQL 容器中套用變更檔；不會連接專案的 `DataSource`、使用專案憑證，也不會使用測試執行階段。Liquibase 管理的資料表不會列入產生目錄。設定與診斷方式請見[撰寫指南](https://github.com/samzhu/topplecat/blob/0.5.0/docs/guide/authoring.md#share-table-definitions-and-refresh-them)。

`namespaces` 留空時，工作會尋找應用程式使用的資料庫結構，並排除 PostgreSQL 系統資料表、由擴充功能管理的資料表，以及 Liquibase 資料表。`shareableTables` 可限制產生的內容。沒有資料庫結構變更檔且未提供 snapshot 時，工作會正常結束，不會管理或產生資料表類別。

離線匯入 JSON snapshot 時，請設定 `snapshotFile`、`namespaces` 和 `shareableTables`。Check、test、Review 和 Verify 都不會啟動擷取。私有結構清單和報告留在 `build/topplecat/schema/`。擷取失敗時，手寫檔案和上一版產生結果都會保留。提交前請檢查產生的 Java 差異，不要手動修改產生檔案。結構差異不會改變 Gate 判定。

## 封存完整契約

已停用的 Markdown `--spec` 選項仍不受支援。Review 和 Verify 可用 `--test-class` 指定 Java 測試類別，Verify 也可用 `--ac` 指定 AC。`toppleCatSeal` 永遠封存完整契約。

## 升級

Gradle plugin 和 JUnit library 都使用版本 `0.5.0`。既有在驗收類別內宣告的 `@SpecTable` 仍受支援。請將已停用的 `--spec` 選項改為 `--test-class`，或在 Verify 使用 `--ac`。

## 需求 {#jdk-25}

請使用 JDK 25 執行 Gradle，使用端驗收程式碼必須以 Java 25 為目標。若擷取工作需要套用資料庫結構變更檔，必須使用 Docker 相容的容器執行環境。

## 手動移除舊報告 {#manual-output-cleanup}

升級前，請刪除 `build/topplecat/` 下過期的 Spec Review HTML 與 `evidence.json`。保留 Reviewer Custody 和專案原始碼。升級後執行 Check 和 Review，再執行 Verify 產生新的當次證據。

## 完整變更

[比較 0.4.0 與 0.5.0](https://github.com/samzhu/topplecat/compare/0.4.0...0.5.0)

## 0.4.0 發行紀錄 {#release-040}

ToppleCat 0.4.0 推出以 Java 撰寫的 Spec Review，並要求使用 JDK 25 執行 Gradle 和契約編譯器。四個模組都以 Java 25 編譯。此版新增 Markdown Javadoc、結構化 Java 資料表宣告、離線 Review 導覽、範圍選擇，以及更清楚的 JSON 和報告閱讀方式。請看 [0.4.0 發行說明](https://github.com/samzhu/topplecat/blob/0.5.0/docs/releases/0.4.0.zh-TW.md)。

---
title: ToppleCat 0.5.0 開發說明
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

# ToppleCat 0.5.0 開發說明 {#current-release}

ToppleCat 0.5.0 仍在開發中，尚未發布。Maven Central 最新版本仍為 0.4.0。使用以下範例前，請先執行 `./gradlew publishToMavenLocal` 在本機建置候選版本。

多個驗收類別可共用一份 Java 資料表定義。明確執行 Gradle 工作更新產生的類別後，請先
檢查原始碼差異，再決定是否提交。

## Java 相容性與安裝 {#jdk-25}

請使用完整的 JDK 25 執行 Gradle 與契約編譯器，並以 Java 25 編譯採用專案的驗收原始碼。
Maven Central 發布 `0.5.0` 後，請從 Maven Central 安裝。發布前可依
[使用端設定參考](https://github.com/samzhu/topplecat/blob/main/.agents/skills/topplecat-acceptance/references/setup.md)
使用 repository 的 `publishToMavenLocal` 工作與 `mavenLocal()`。

## 共用資料表定義

在 `src/test/java` 的類別上宣告 `@SpecTable`，再由驗收類別使用 `@SpecTables` 引用。
Spec Review 會建立 Spec 與資料表之間的連結；資料表只會反向連到目前選取 bundle 中的
Specs。原本直接寫在驗收類別上的 inline `@SpecTable` 仍可使用。

引用的 Java 原始碼會納入完整 Mechanical Seal，即使這次 Review 只選一個驗收類別也一樣。
已封存輸入有變更時，仍須依既有流程重新 Review 和 Reseal。資料表定義描述結構，不會產生
斷言，也無法證明應用程式行為。

## 更新資料庫結構

執行 `./gradlew toppleCatSchema` 更新資料表目錄；子專案請指定完整 task 路徑。不需要 schema 設定。
工作只檢查 main resources 與已宣告依賴，不解析依賴、不啟動 Spring，也不執行測試。Spring Boot 預設
Liquibase root 是 `src/main/resources/db/changelog/db.changelog-master.yaml`。若 root 唯一，且專案宣告支援的
PostgreSQL driver，plugin 會在自己的暫時 PostgreSQL instance 套用 migrations，不會使用專案的 `DataSource`、
URL、credentials、test runtime 或開發資料庫。

`namespaces` 留空時會在 migrations 完成後尋找應用程式 namespaces，並排除 internal、extension-owned 與
Liquibase 資料表。預設產生全部回傳資料表；`shareableTables` 可縮小輸出。沒有 changelog 且未提供明確 snapshot
時，工作會以 unmanaged 成功結束。手動匯入 Liquibase JSON 使用 `snapshotFile`、`namespaces` 和
`shareableTables`。Check、test、Review 和 Verify 不會啟動擷取。私有 inventory 與報告留在
`build/topplecat/schema/`；手寫與範圍外檔案會保留，擷取失敗時也保留舊版產生結果。

結構差異是審閱項目，不會改變 Gate 判定。業務規則仍要在 Acceptance Method 中定義，並以斷言與讀回檢查驗證。

## 手動移除舊報告 {#manual-output-cleanup}

升級前，請刪除 `build/topplecat/` 下過期的 Spec Review HTML 與 `evidence.json`。保留
Reviewer Custody 和專案原始碼。升級後執行 Check 和 Review，再執行 Verify 產生新的當次證據。

閱讀[如何共用資料表並更新定義](authoring-contracts.md#shared-table-catalog)，以及
[離線連結的行為](verification-and-evidence.md#shared-table-links)。

## 0.4.0 發行紀錄 {#release-040}

ToppleCat 0.4.0 是目前發布到 Maven Central 的最新版本。此版本推出以 Java 撰寫的 Spec Review，
並要求使用 JDK 25 執行 Gradle 和契約編譯器。四個模組都以 Java 25 編譯。

0.4.0 新增 `///` Markdown Javadoc、`{@link #methodName}` 方法連結，以及結構化的
`@SpecTable`、`@SpecColumn` 和 `@SpecConstraint` 宣告。登入範例示範重複登入後保留已修改的信箱，
並分別核對回應與實際儲存的帳號。Java 步驟與 JSON 或 YAML 型別案例仍是可執行契約。

該版本也說明離線 Spec Review 的導覽方式、窄螢幕資料表捲動、JSON 格式化與範圍選擇。
Check 和 `toppleCatSeal` 涵蓋完整契約。Review 和 Verify 可用 `--test-class` 指定類別；
Verify 也可重複指定 `--ac`，但每次執行只能選一種範圍模式。

---
title: ToppleCat 0.4.0 發行說明
description: 升級至 JDK 25，使用結構化 Java 註解撰寫離線規格書。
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

# ToppleCat 0.4.0 發行說明 {#current-release}

現在可以直接用 Java 撰寫易讀的規格書，不必手寫 HTML，也不用另外維護一份測試案例表。

## 升級至 JDK 25 {#jdk-25}

**不相容變更。** Gradle 與契約編譯器都需要完整的 JDK 25。請將採用專案的 Java
工具鏈與編譯目標一併設為 25。四個模組都使用 Java 25 位元碼。只調整測試工具鏈，
不會更換 Gradle daemon 使用的 JVM。

請從 Maven Central 安裝 Gradle 外掛與 `topplecat-junit`，兩者版本皆為 `0.4.0`。
在採用專案的 settings 中，將 Maven Central 加入
`pluginManagement.repositories` 與 `dependencyResolutionManagement.repositories`。
Groovy、Kotlin 與多模組範例請見[使用端設定參考](https://github.com/samzhu/topplecat/blob/main/.agents/skills/topplecat-acceptance/references/setup.md)。

## 在 Java 中寫清楚業務流程

用 `///` Markdown Javadoc 說明流程，以 `{@link #methodName}` 將分支連到驗收方法。
使用 `@SpecTable` 宣告資料表、`@SpecColumn` 描述欄位、`@SpecConstraint` 列出具名約束。
宣告有誤時，Check 會指出 Java 原始碼位置。既有的傳統 Javadoc 仍可閱讀。

在[登入範例](https://github.com/samzhu/topplecat/tree/main/docs/examples/spec-review-reading)中，審閱者可以從再次登入的流程，
找到保留使用者已修改信箱的規則，再比對 API 回應與實際儲存的帳號資料。
新版 `topplecat-acceptance` 技能也會引導 Agent 分別核對兩者。
可執行契約仍由 Java 步驟與 JSON 或 YAML 型別案例組成。

## 離線閱讀規格書

導覽列會並列 AC 編號與情境標題。審閱者可以對照編譯出的 Scenario 和 Examples，
逐筆查看輸入與預期值。在窄螢幕上，寬表可在區塊內捲動。有效的 JSON 物件與陣列
會自動縮排及上色，保留數字精度與鍵順序。其他程式碼範例保留原文。
開啟 `build/topplecat/reports/review/index.html` 時，請保留整份報表資料夾。

## 選擇驗收範圍

舊的 `--spec` 選項已停用。Check 和 `toppleCatSeal` 涵蓋完整契約。
Review 和 Verify 都支援 `--test-class`。只有 Verify 支援重複指定 `--ac`，
每次執行擇一使用。規格書呈現待驗收內容，執行結果請查看當次 Verify 的證據。

## 手動清理舊輸出 {#manual-output-cleanup}

升級前，請手動移除 `build/topplecat/` 下過期的規格書 HTML 與 `evidence.json`。
請保留審閱者保管的資料、Java 原始碼與所有案例。升級後重新產生規格書與驗證證據。

[撰寫指南](authoring-contracts.md) · [驗證指南](verification-and-evidence.md)

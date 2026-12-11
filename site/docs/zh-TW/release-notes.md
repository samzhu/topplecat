---
title: ToppleCat 0.3.0 版本說明
description: 確認目前 ToppleCat 版本的 Java 要求、驗證流程、報告與限制。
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
copy_label: Copy Markdown
copied_label: Copied
---

# ToppleCat 0.3.0 版本說明

審閱結帳規則和驗證案例，使用的是同一組 Java 驗收測試。第一次接觸 ToppleCat，
可以先讀[ToppleCat 是什麼](index.md#documentation-home)。

## 審閱與驗證一個結帳類別 {#current-release}

例如，先審閱優惠券驗收類別，確認有哪些情境、型別化的輸入和預期值。
再用 Verify 執行綁定到這個類別的驗收條件。

```bash
./gradlew toppleCatReview --test-class sample.cartorders.CouponAcceptanceTest
./gradlew toppleCatVerify --test-class sample.cartorders.CouponAcceptanceTest
```

省略選取參數時，Review 產生離線索引和每個驗收類別的 HTML，Verify 則檢查完整可執行契約。
若要驗證個別條件，可為每個 ID 傳入一次 `--ac`。每次 Verify 只接受一種選取方式。

## 升級 {#upgrade-notes}

移除 Check、Review 和 Verify 的 `--spec`。用 acceptance skill 將人寫的草稿轉成 Java/JUnit
測試、Javadoc 和型別化的 JSON 或 YAML 案例列。Check 和 Seal 都使用完整契約。
[導入指南](getting-started.md#ai-assisted-authoring)說明如何安裝本機版本和執行完整契約流程。

## 要求與限制

Gradle 需在 JDK 21 或 25 執行。使用端原始碼可指定 Java 17、21 或 25 為目標版本。
Maven Central 發布完成前，請用 `./gradlew publishToMavenLocal` 建置 0.3.0，並設定
`mavenLocal()`。

Spec Review 和驗證報告供審閱者使用。範圍驗證通過只涵蓋選定的驗收條件。
業務規則是否完整、是否核准交付，由團隊決定。

## 文件與版本紀錄 {#documentation-surface}

可查看[完整的 0.3.0 發行說明](https://github.com/samzhu/topplecat/blob/main/docs/releases/0.3.0.zh-TW.md)，
或從 [0.2.2 發行說明](https://github.com/samzhu/topplecat/releases/tag/0.2.2)了解舊版 Markdown 流程。

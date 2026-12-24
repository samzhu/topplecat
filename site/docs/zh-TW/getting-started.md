---
title: 開始使用
description: 把 ToppleCat 加進 Java/JUnit 專案，再準備可供 AI 實作與驗證的驗收內容。
page_id: getting-started
language_code: zh-TW
language_name: 繁體中文
language_label: 目前語言
alternate_url: ../getting-started/
alternate_language: en
alternate_label: English
alternate_en: ../getting-started/
alternate_zh_tw: ./getting-started/
markdown_url: getting-started.md
copy_label: Copy Markdown
copied_label: Copied
---

# 把 ToppleCat 加進 Java 專案

請使用 JDK 25 執行 Gradle，並以 Java 25 編譯使用端程式。契約編譯器使用 Gradle daemon 的 JDK 25 system compiler。
完整的 Groovy 與 Kotlin 設定檔、多模組升級步驟及貢獻者專用流程，請見[使用端設定參考](https://github.com/samzhu/topplecat/blob/main/.agents/skills/topplecat-acceptance/references/setup.md)。

**已有封印的契約嗎？** 更新前請 Reviewer 先用原版本還原並私下備份審閱者原始碼。
詳見[升級步驟](release-notes.md#upgrade-a-sealed-contract-safely)。

這一頁會帶你完成三件事：安裝 ToppleCat、讓 AI 能把已確認的規則寫成可執行檢查，並知道
功能完成後該用哪個指令驗證。

## 它在檢查什麼 {#contract-example}

結帳規則是：使用 `SAVE100` 優惠券時，訂單小計折 100 元。開發者先把規則寫成一般的
Java/JUnit 驗收方法：

```java
@ToppleAcceptanceTest("AC-CART-COUPON")
@DisplayName("使用 SAVE100 折抵訂單小計")
void appliesCoupon(ToppleCase c, ToppleScenario scenario, CouponStage coupon) {
    scenario.given(coupon).a_payable_cart(c.input("cart", Cart.class));
    scenario.when(coupon).checks_out();
    scenario.then(coupon).receipt_shows_discount_and_discounted_subtotal(c);
}
```

JSON 或 YAML 案例列提供一台具體購物車，以及預期收到的收據。這個方法和案例列合在
一起，就是公開的可執行契約。實作 AI 可以讀它，也可以在開發時執行
`./gradlew test`。

正式驗證時，ToppleCat 會用審閱者另外選出的案例重跑同一個公開方法。AI 不需要先
知道那些案例，仍然可以照公開規則完成實作。

## 把 ToppleCat 和撰寫契約的 skill 加到專案 {#ai-assisted-authoring}

如果要讓實作 AI 和 ToppleCat 一起工作，要準備兩樣東西：

- Gradle plugin 在 Java/JUnit 專案裡執行 ToppleCat。
- `topplecat-acceptance` skill 告訴 AI，怎麼把你選定的驗收條件寫成
  Java/JUnit 能執行的驗收方法與案例。

技能裝在 Git 專案根目錄。Gradle 指令請在含有對應 `gradlew` 的建置目錄執行。
例如 `backend/gradlew` 管理獨立建置，就先執行 `cd backend`。若是多模組建置，
則在建置根目錄指定任務路徑，例如 `:backend:toppleCatReview`。

在使用端的 `settings.gradle.kts` 為外掛與相依套件設定 Maven Central。

```kotlin
pluginManagement {
    repositories {
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}
```

若要在 `0.6.0` 提供於 Maven Central 前預覽，請在 ToppleCat checkout 執行
`./gradlew publishToMavenLocal`，並在兩處 repository lists 中把 `mavenLocal()` 放在
`mavenCentral()` 前面。使用已發布套件時，請移除本機 repository 設定。

再到 `build.gradle.kts` 加入 plugin 與 JUnit dependencies：

```kotlin
plugins {
    java
    id("io.github.samzhu.topplecat") version "0.6.0"
}

dependencies {
    testImplementation("io.github.samzhu.topplecat:topplecat-junit:0.6.0")
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.1")
}

tasks.test { useJUnitPlatform() }
```

請在要驗收的專案根目錄操作。先閱讀[技能來源](https://github.com/samzhu/topplecat/tree/main/.agents/skills/topplecat-acceptance)，更新前保存團隊自訂內容。Codex 使用者可透過 Node.js 和 npx 執行：

```bash
npx --yes skills@latest add samzhu/topplecat --skill topplecat-acceptance --agent codex -y
```

核對技能版本為 0.6.0，審查後將 `.agents/skills/topplecat-acceptance/` 和 `skills-lock.json` 一起納入版控。若找不到技能，請在同一專案開新對話。

```text
$topplecat-acceptance
請先釐清再次登入時，外部服務能否覆蓋使用者已修改的信箱。
區分已確認規則和觀察到的資料，列出待確認的問題，先不要改程式。
```

[複製完整提示詞，從安裝、撰寫驗收到檢查結果](https://github.com/samzhu/topplecat/blob/main/docs/guide/agent-prompts.zh-TW.md)。

## 預覽第一個案例 {#first-preview}

Check 和 Review 需要公開的 Java 驗收方法，以及放在
`src/test/resources/topplecat/cases/`、AC ID 相同的 JSON 或 YAML 案例列。
已有這些檔案時，直接執行 Check 和 Review，略過 Init。

若只想在**私有的空白模組**預覽範例，請在 Gradle 建置根目錄執行以下指令。

```bash
./gradlew toppleCatInit
./gradlew toppleCatCheck
./gradlew toppleCatReview --language zh-TW
```

開啟 `build/topplecat/reports/review/index.html`，點選 `OrderAcceptanceTest`
查看 `AC-EXAMPLE-ORDER`。範例只比對輸入和固定預期值。
正式封印前，請換成能驗證實際業務行為的測試。

Init 只補上缺少的範例檔，其中包含審閱者專用案例。既有檔案與 `.gitignore` 都維持原狀。
請勿將審閱者資料放入公開交付內容或其 Git 歷史。

## 和 AI 準備一次交付 {#prepare-with-an-ai}

ToppleCat 可以和任何 SDD 開發流程一起用。團隊原本怎麼談需求、寫 Spec、安排工作、叫 AI
實作，就照原本方式進行；那些事仍由你的工作流負責。ToppleCat 從你選定驗收條件後才加入：
你用 Java/JUnit 將條件寫成可執行檢查，等 AI 說做完後再獨立驗證。

若團隊已使用 [Matt Pocock 的 skills](https://github.com/mattpocock/skills) 等工作流程，可以照常使用。下面的範例只需要上一節安裝的專案技能。

### 把確認過的規則寫成測試

```text
$topplecat-acceptance
AC-CART-COUPON 已確認的規則是符合條件的購物車使用 SAVE100 可固定折抵 100 元。
請寫公開的 Java/JUnit 驗收測試，並用型別案例列描述小計 500、折抵 100、應付 400。
沿用現有的呼叫方式，保留業務實作。
執行 toppleCatCheck 和 toppleCatReview --language zh-TW。
回報 HTML 路徑和待確認的問題，停在預覽，不要封印。
```

請核對測試和案例列的應付金額是否一致。另由 Reviewer 在受保護的工作目錄準備獨立案例。

規則有兩種可能意思時，先回答問題，不要讓 AI 自己選。例如，優惠券是否能套用到含有
排除商品的購物車？這種決定要由人寫回規則，skill 不能代替你決定。

這時你已經有寫下來的規則、公開的 Java 驗收程式和公開案例。下一步是看 Java 程式究竟
會檢查什麼。

### 在終端機裡：檢視準備好的驗收內容

Java 驗收方法與型別案例列準備好後，執行：

```bash
./gradlew toppleCatReview --language zh-TW
```

開啟審閱者的私人索引 `build/topplecat/reports/review/index.html`。每個類別各有一頁，
呈現 Javadoc、情境步驟、已檢查的案例資料及斷言原始碼。可用 `--test-class` 指定完整
Java 類別名稱。若只想檢查驗收方法與案例是否綁定，可執行 `./gradlew toppleCatCheck`。

若是服務專案，先[檢視一個 API 案例](authoring-contracts.md#api-case-reading)。
`username` 是否只出現在表單 POST？查詢個人資料的 GET 預期狀態是否正確？
Review 不必啟動服務，就能沿用本機的 OpenAPI 與 GraphQL 說明。實際回應留給 Verify 核對。
沿用專案的客戶端與日誌設定即可。

以購物車範例為例，只審閱優惠券的驗收類別：

```bash
./gradlew toppleCatReview --test-class sample.cartorders.CouponAcceptanceTest --language zh-TW
```

### 在 agent 對話裡：需要時才拆票

若已確認的規格包含多項可獨立完成的工作，在團隊的追蹤系統記錄各項任務與先後順序即可。小改動可以直接依規格實作。

### 在終端機裡：實作前保護驗收內容

看完 Spec Review 後，執行：

```bash
./gradlew toppleCatSeal
```

Seal 會把只給審閱者看的原始碼移到本機保管區，並記錄當時完整的驗收內容與驗證設定。
接下來實作 AI 只會看到公開專案。之後正式驗證時，ToppleCat 可以檢查這些內容或政策是否
在 Seal 後被改動。

Seal 是內容完整性記錄，不是加密、作業系統隔離，也不是人已經接受最後交付。

### 在 agent 對話裡：實作已確認的工作

將公開規格、公開驗收測試與公開案例交給實作 Agent，開發期間沿用專案原本的測試。
私人 Spec Review、審閱者案例與原始碼都由 Reviewer 保管。

AI 說完成後，回到終端機進行正式驗證。

## 驗證交付結果 {#formal-verify}

實作 AI 說工作完成後，執行：

```bash
./gradlew toppleCatVerify --language zh-TW
```

`toppleCatVerify` 會重跑公開契約、執行每一道已啟用的獨立檢查，並產生只給審閱者
看的 Verification Report。機器可讀的結論在 `build/topplecat/evidence.json`。這是 Gradle
指令，不是 agent skill。

審閱者可以用 `--test-class` 指定完整類別名稱，或重複使用 `--ac` 指定 AC ID。
購物車範例可以沿用交付前審閱的同一個類別：

```bash
./gradlew toppleCatVerify --test-class sample.cartorders.CouponAcceptanceTest
```

報告會清楚標示範圍。CI 應使用不帶選取條件的 `toppleCatVerify`，檢查完整契約。

## 根據證據做決定 {#human-decision}

`PASS` 表示封存政策要求的每一道檢查都在這次執行中通過。`FAIL` 表示某道完成的
檢查找到阻擋問題。`INCOMPLETE` 表示 ToppleCat 沒有取得足夠、可信的當次證據。

指定類別或 AC 的驗證，`PASS` 只涵蓋當次選取的 AC。這些結果都不會替人
判斷原始業務規則是否完整。人要讀清楚跑了什麼、發生什麼，再決定是否接受交付。

準備導入專案時，接著讀[把規則寫成可執行檢查](authoring-contracts.md#contract-example)。
要解讀報告時，讀[ToppleCat 如何檢查交付](verification-and-evidence.md#delivery-example)。

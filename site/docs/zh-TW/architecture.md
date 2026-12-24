---
title: 從規則到結果
description: 看一條業務規則如何成為可執行檢查，經過 AI 實作與重新驗證，最後變成人可以閱讀的結果。
page_id: architecture
language_code: zh-TW
language_name: 繁體中文
language_label: 目前語言
alternate_url: ../architecture/
alternate_language: en
alternate_label: English
alternate_en: ../architecture/
alternate_zh_tw: ./architecture/
markdown_url: architecture.md
copy_label: Copy Markdown
copied_label: Copied
---

# 從規則到結果

這一頁把完整流程串起來：人先寫下怎樣才算做對，AI 依公開內容實作，ToppleCat 再用
同一份約定重新驗證。後半段才說明技術模組與審閱者專用內容如何保管。

要把這套流程加進專案，先讀[開始使用](getting-started.md#ai-assisted-authoring)。

ToppleCat 0.6.0 使用 JDK 25 建置與執行，編譯目標為 Java 25，並使用 daemon 的 JDK 25
system compiler。使用端 source target 為 Java 25。

## 一次交付的完整流程 {#execution-flow}

```text
人選定規則與範例
    → 寫成公開的 Java/JUnit 可執行契約
    → 審閱者確認內容，封存完整契約
    → AI 使用一般測試完成實作
    → ToppleCat 執行新的公開與獨立檢查
    → 產生本次證據與私人驗證報告
    → 人決定如何處理交付
```

一般的 `./gradlew test` 會執行公開專案測試與驗收方法。它提供開發時的快速回饋，
不會產生正式的 ToppleCat 證據。

`./gradlew toppleCatVerify` 先確認完整契約與驗證設定仍符合機械封印
（Mechanical Seal），再執行公開驗收和每一道已啟用的獨立檢查。最後寫出本次證據、
私人報告與一個整體結果。

Spec Review 使用檢查過的 Java 資料。編譯器解析驗收方法與步驟，並擷取對應的 Javadoc
與原始碼。Review 按類別各產生一份規格審閱頁。

## 哪些內容決定「做對了」 {#contract-authority}

公開的 Java/JUnit 驗收方法，以及 JSON 或 YAML 案例資料，就是可執行契約。它們是
ToppleCat 判斷結果的依據。產生的 JSON 與 HTML 只說明檢查內容和觀察結果，不會變成
另一份規格。

每條規則由一個公開的 `@ToppleAcceptanceTest("AC-...")` 方法負責。公開案例和審閱者
另外準備的案例會分開執行，但使用同一個方法。`@ToppleProperty` 則描述一條公開的
不變條件，使用產生的輸入尋找反例。

這個安排讓 AI 開發時看見的公開契約，和 ToppleCat 正式驗證時使用的公開契約保持
一致。報告只呈現已經執行的內容，不會重新解讀業務規則。

## 四個 Java 模組 {#four-modules}

第一次使用時不必理解模組。需要追查程式責任時，再回來看這張表。

| 模組 | 負責內容 |
| --- | --- |
| `topplecat-core` | 案例、證據、審閱資料保管、性質檢查與安全回饋的資料模型 |
| `topplecat-junit` | 驗收標記、案例資料、共用資料表引用、情境執行、預期值檢查與性質導向測試 |
| `topplecat-report` | 私人的 Spec Review 與 Verification Report，包含共用資料表連結 |
| `topplecat-gradle-plugin` | Gradle 命令、結構擷取、原始碼更新、執行順序、驗證範圍、完整性與 mutation 檢查 |

公開網站和可執行範例用來說明、驗收產品本身，不是額外的執行模組。

## 共用資料表與結構擷取 {#shared-table-catalog}

驗收類別可保留 inline `@SpecTable`，也可用 `@SpecTables` 引用 Java 類別。Compiler 會將引用的
Java 原始碼納入完整契約封存。Review 會建立 Spec 與資料表連結，反向連結只列出目前選取 bundle
中的 Specs。

採用團隊執行 `toppleCatSchema` 以更新共用資料表類別，不需要 schema 設定。工作只檢查 main resources
和已宣告的依賴，不解析依賴、不啟動 Spring，也不執行專案測試。Spring Boot 預設 Liquibase root 是
`src/main/resources/db/changelog/db.changelog-master.yaml`。若 root 唯一，且專案宣告支援的
PostgreSQL driver，plugin 會進行自有的一次性 rebuild。證據模糊或不支援時會清楚失敗。Plugin 會在
自己的暫時 PostgreSQL instance 套用 migrations，再回傳經篩選的 `inventory.tables()`，包含應用程式
namespaces，並排除 internal、extension-owned 與 Liquibase 資料表。`namespaces` 留空會自動尋找這些
namespace；預設產生全部回傳資料表，只有設定 `shareableTables` 才會縮小輸出。

沒有 changelog 且未提供明確 snapshot 時，工作會以 unmanaged 成功結束並保留來源。手動 Liquibase JSON
snapshot 使用 `snapshotFile`、`namespaces` 和 `shareableTables`。工作不會使用專案的 `DataSource`、URL、
credentials、test runtime 或開發資料庫。Check、test、Review 和 Verify 都不會啟動擷取。

私有 inventory 和報告留在 `build/topplecat/schema/`，不會成為契約輸入。工作先驗證再替換受管理的 Java，
保留手寫與範圍外檔案，失敗時保留舊版。結構差異和涵蓋缺口供人審閱，不會改變 Gate 判定，也無法證明業務行為。

## 為什麼要分開檢查

審閱者案例、性質導向測試與 mutation 檢查回答不同問題。它們可以出現在同一份報告，
但不共用結果。額外案例通過，不能代替性質檢查；性質檢查通過，也不能證明公開驗收
一定會察覺暫時改壞的程式。

契約完整性通過後，即使公開案例失敗，額外案例和性質檢查仍會留下自己的結果。
Mutation Testing 比較特殊：公開驗收要先通過，才有可信的原始基準可供比較。

正式的 Mutation Testing 使用 ToppleCat 固定的 PIT 設定，並把 PIT 的觀察結果連回
精確的公開驗收方法。專案自己設定的 PIT 工作不會混入 ToppleCat 證據。

應用程式和相依套件可能都有 `graphql/` 目錄。ToppleCat 把這些資源交給 PIT 時，
會保留 Gradle 測試執行時的搜尋順序。即使搬移相依套件的快取目錄，也不會因此
讓套件裡的同名目錄排到應用程式的 Schema 前面。

ToppleCat 在 PIT 工具端統計每一批回報的結果，不在專案的測試執行路徑加入監聽器。
進度不參與驗收判定。Java 依同一份完整的突變紀錄產生
[本輪統計與各 AC 明細](verification-and-evidence.md#mutation-counts)。

## 審閱者專用內容如何保管 {#information-boundary}

`toppleCatSeal` 會把審閱者另外準備的原始碼移到本機保管區，並記錄完整契約與驗證設定
的內容。之後若有人更動這些內容，ToppleCat 可以察覺。

這個保管區是本機純文字儲存，不是加密，也不能隔離使用同一作業系統帳號的其他程序。
它的用途是讓實作 AI 只收到公開契約和不洩漏私人答案的回饋。

Spec Review、Verification Report、私人案例、反例、外部工具診斷與原始錯誤，都由
審閱者保管。公開網站只能使用清楚標示的合成示範，不能放入實際交付資料。

精確詞義請查[名詞解釋](glossary.md#executable-contract)。人的責任邊界請讀
[ToppleCat 適合什麼情境](product-definition.md#responsibility-boundary)。

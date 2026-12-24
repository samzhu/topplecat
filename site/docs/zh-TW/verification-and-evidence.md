---
title: ToppleCat 如何檢查交付
description: 認識 ToppleCat 用哪些方法重新檢查 AI 寫好的功能，以及 PASS、FAIL 和證據不足各代表什麼。
page_id: verification-and-evidence
language_code: zh-TW
language_name: 繁體中文
language_label: 目前語言
alternate_url: ../verification-and-evidence/
alternate_language: en
alternate_label: English
alternate_en: ../verification-and-evidence/
alternate_zh_tw: ./verification-and-evidence/
markdown_url: verification-and-evidence.md
copy_label: Copy Markdown
copied_label: Copied
---

# ToppleCat 如何檢查交付

ToppleCat 不會只給一個模糊分數。它把驗收拆成幾個不同問題：公開範例是否通過、
換一批合法案例會不會失敗、預期結果有沒有真的比較，以及原本的驗收能不能察覺暫時
改壞的程式。

每個問題各自留下結果。所有必要檢查都有可信的當次證據並通過，這次交付才會取得
`PASS`。

## 結帳功能會經過什麼 {#delivery-example}

公開優惠券案例通過，AI 寫的功能看起來沒有問題。ToppleCat 接著把審閱者另外選出的
例子送進同一個公開驗收方法，也會暫時改動程式行為，看看原本的方法能不能察覺。

如果折扣門檻暫時改變後，那個方法仍然通過，ToppleCat 找到的是這條規則的驗收弱點。
它沒有宣稱原始程式本來就含有這個暫時變更。驗證報告會寫清楚發生什麼、
觀察屬於哪條規則，以及這次執行為什麼不能取得 `PASS`。

## 報告回答哪些問題

每一道檢查回答不同問題，所以報告不會把它們混成一個分數：

| 這次交付要回答的問題 | 發現問題時代表什麼 | Gate 名稱 |
| --- | --- | --- |
| 現在執行的還是審閱者封存的契約嗎？ | 公開驗收內容或驗證政策在審閱後改變 | `CONTRACT_INTEGRITY` |
| 公開案例有通過嗎？ | 實作不符合 AI 原本看得到的例子 | `JUNIT` |
| 審閱者另外選出的案例也通過同一個方法嗎？ | 實作沒有處理某個獨立選出的邊界 | `REVIEWER_JUNIT` |
| 人寫下的預期結果真的有被斷言嗎？ | 測試只讀取或跳過結果，沒有實際比較 | `EXPECTED_CONSUMPTION` |
| 核准過的不變條件能通過多組產生輸入嗎？ | 找到反例，或 Property 沒有留下完整可信證據 | `PROPERTY` |
| 每個公開方法能察覺歸屬於它的暫時程式變更嗎？ | 驗收方法對相關變更沒有反應，或缺少可信 baseline | `MUTATION` |

其中一項通過，不能補另一項的洞。審閱者案例通過，不會抵銷性質導向測試找到的問題；
產生輸入都通過，也不代表公開方法一定能察覺暫時的程式變更。

## 執行流程

AI 開始實作前，審閱者先確認真正會執行的內容，再封存完整契約：

```bash
./gradlew toppleCatCheck
./gradlew toppleCatReview
./gradlew toppleCatSeal
```

Check 檢查完整的 Java 契約。Review 為各驗收類別產生一頁，連結收在
`build/topplecat/reports/review/index.html`。用 `--test-class` 加上完整類別名指定一頁。
若要縮小 Verify 的執行範圍，可指定同一類別，或重複用 `--ac` 選取 AC。

AI 使用一般的 `./gradlew test` 開發。它宣稱完成後，再執行：

```bash
./gradlew test
./gradlew toppleCatVerify
```

審閱者閱讀 `build/topplecat/reports/verification/index.html`，自動化流程讀取
`build/topplecat/evidence.json`。兩者都只描述這次執行；舊報告不能拿來補本次缺少的
證據。

Verify 的公開驗收步驟會在測試探索階段完成選取，測試還沒執行。完整、指定類別和指定 AC 的 Verify，
都只執行所選的公開 Acceptance Method 與公開 Typed Case Row。一般測試即使與驗收方法
在同一類別，也不會進入正式公開驗收。其他已啟用的防線仍依該範圍執行。一般的 `test` 任務
仍會一起執行專案測試與公開驗收。
例如，三筆工作區案例通過但獨立的資料表測試失敗時，Verify 只回報三筆案例，不會替資料表測試
下結論。需要兩種結果時，請執行兩個任務。採用專案的工作流程若要求完整測試套件，仍要執行
`./gradlew test`。範圍式 Verify 不能取代它。

## 分開看公開案例與 PIT 證據

公開案例通過後，PIT 仍可能在檢查原始程式時失敗。此時報告會保留案例通過的結果，並說明目前
無法評估突變偵測。當次證據可以同時顯示 `JUNIT=PASS` 與 `MUTATION=INCOMPLETE`。若 AC
沒有任何失敗檢查，狀態仍是 `NOT_REPORTED`。若公開案例也失敗，報告會保留兩項觀察，必要檢查
的失敗會讓整體判定為 `FAIL`。

在託管 PIT 設定下，即使 PIT 完成這輪檢查，沒有產生可評估的突變，突變測試仍是
`MUTATION=INCOMPLETE`。有可用證據時，若某條規則的公開方法涵蓋一項突變，卻沒有
該方法偵測到它的紀錄，報告會在該規則下列出這項突變。
矩陣遺失、過期、損壞、中斷或無法使用時，突變證據
不完整。PIT 的正式結果名稱維持原樣。單靠非零結束碼，不能指出失敗案例或 PIT 階段。只有當次
證據確認原始程式覆蓋率階段時，報告才會標明該階段。

### 兩項變更，為什麼有三筆未偵測紀錄？ {#mutation-counts}

訂單超過 100 元可折 10 元。第一條規則核對 120 元折扣後應付 110 元。
第二條用剛好 100 元的訂單，只檢查應付金額不能是負數。假設 PIT 分兩次做了以下變更。

| PIT 暫時改動的地方 | 兩條規則的反應 | PIT 結果 |
| --- | --- | --- |
| 移除折扣 | 第一條發現金額不對，第二條沒有察覺。 | `KILLED` |
| 剛好 100 元也打折 | 第一筆仍是 110 元。第二筆從 100 元變 90 元，仍符合非負數的檢查。 | `SURVIVED` |

驗證報告摘要會顯示，至少有一條驗收條件（AC）沒抓到的變更共有 **2 項**。
展開各 AC，會看到 **3 筆未偵測紀錄**。第二項變更同時出現在兩條規則下。
每條規則都要能自行察覺變更。這些數字描述測試的反應，不能當成產品缺陷數。

先看摘要中的 PIT 整體結果和能對應到公開驗收方法的數量，再展開各 AC 檢查細節。
即使 PIT 顯示 `KILLED`，也可能是其他方法抓到了。要有精確的偵測紀錄才能指出是哪一條規則。
`TIMED_OUT` 表示執行超過時限，`NO_COVERAGE` 表示沒有測試執行到該行。
兩者都要和 `SURVIVED` 分開看。

[PIT](https://pitest.org/quickstart/basic_concepts/) 回報 `RUN_ERROR` 時，表示它在測試
該項變更時遇到執行異常。即使 PIT 記錄 `detected=true`，也不能單憑這個旗標認定某條
AC 抓到了變更。請核對本輪方法的偵測紀錄，再判斷原因。

執行 Verify 時，Gradle 會顯示經過時間和 PIT 已回報的結果筆數。結果分批送達，
兩批之間數字可能暫時不動。最後請用本輪報告與 `evidence.json` 核對判定。

## 從觀察走到判定 {#three-evidence-layers}

需要深入診斷時，把一個結果拆成三層：

1. 外部工具先記錄它觀察到的事情。JUnit、性質檢查引擎與 PIT 都保留自己的正式
   結果名稱。
2. ToppleCat 把觀察連到負責這個問題的驗收方法、案例、Property 或封存政策。
3. 封存政策根據這份歸屬明確的證據，產生各項檢查結果與整體判定。

這個區分可以避免把工具訊息誤讀成業務結論。產生的 JSON 與 HTML 只報告已檢查的
契約和觀察結果，不會自行加入規則。

### 診斷操作失敗 {#operation-failure-example}

例如，查詢個人資料時，測試記錄的 `username` 是 `"BOB"`，登入表單宣告的值卻是
`"bob"`。問題摘要會標出參照值來自 POST 的表單欄位，點選即可回到該欄位。
後續 GET 沿用工作階段，沒有傳入 `username`。

若要自行製造狀態碼失敗，請在獨立的負向控制契約中將預期狀態從 `401` 改成 `418`。
為修改後的契約內容建立新的 Seal，再執行同一個應用程式。第一次未登入的
`GET /api/v1/me` 實際仍回傳 `401`。Then 應驗證 `beforeLoginHttp` 的預期 `418`
與實際 `401` 都歸屬於操作 1，也就是 `beforeLogin`。公開驗收因此失敗，
`JUNIT` Gate 與整體判定都是 `FAIL`。這個控制不會改動正常案例，正常案例的預期與實際狀態都是 `401`。

身分控制則保留個人資料狀態 `200` 和預期信箱，只把 `userId` 改為 `acct-other`。
獨立讀回的帳號則是 `user_account.user_id=acct-bob`。合成範例的
`acct-[a-z]+` 完整比對會通過，另一項相等檢查則會失敗。Verify 將觀察到的個人資料
`/userId` 與讀回的 `/user_account/user_id` 歸屬到該比較及其 Java 來源。`JUNIT` Gate 為 `FAIL`。

正則檢查範例格式。相等檢查確認個人資料 ID 是否屬於獨立讀回的帳號。每項比較都會在所屬 Step 正常返回後執行。不符時仍是 `JUNIT` 下的一般 JUnit 失敗，並歸屬到記錄 Step、比較兩端的操作與欄位，以及 Java 宣告。觀察資料只保留非機密欄位。

對應的 Java 與案例寫法請見[如何宣告操作與檢查](authoring-contracts.md#java-review-context)。

如果只有 Review 標出 `WorkspaceApi#add`，表示說明來自介面宣告，尚未確認服務歸屬與路由註冊。
Verify 不採用尚無實作的介面。要確認建立者是否真的取得 `MANAGER`，請看測試記錄的比對結果。

如果個人資料的摘要只在 Verify 出現，可能是公開測試註冊了靜態 Review 無法辨識的路徑前綴。
摘要說明這個操作的用途。登入前的 GET 是否回傳 401、帶工作階段的 GET 是否回傳 200，
請看測試記錄的比對結果。ToppleCat 不會為了取得說明啟動 Spring 或攔截請求。

合成 GraphQL 案例 `unique-name` 刻意將回應角色改成 `VIEWER`。Verify 顯示預期 `MANAGER`、
實際記錄 `VIEWER`，並連到 `create` 操作和比較回應的 Java 檢查。本機 Schema 說明 `role` 的意思，
Java 比較與案例預期決定結果。若檢查沒有記錄實際結果，介面文字不能補上缺少的證據。
請見[依 BDD 順序閱讀案例](authoring-contracts.md#api-case-reading)和
[可執行 API 說明範例](https://github.com/samzhu/topplecat/tree/main/docs/examples/api-descriptions)。

Spec Review 可在每個相關 AC 顯示一次已確認的公開 GraphQL 查詢檔名，並保留其 Step 參照。
若無法確認，報告會指出是哪個步驟。Verify 會先比對本次完整契約與封印。通過後，報告才會標為
「與封印一致的測試查詢檔」。這不表示 HTTP 請求已送出。
即使選對 `Create.graphql`，Client 仍可能寫錯 `variables.title`。
範例把請求寫出的名稱和案例輸入比對，並另外核對回應狀態、角色和錯誤代碼。

在 Verify 中，有宣告操作的 AC 會依 BDD 順序展開所有案例。先讀 Bob 的表單輸入與檢查，再讀 Alice 的案例。
沒有宣告操作的 AC 一開始只顯示結果。AC 狀態和五項防護檢查結果都會顯示。比對失敗時，報告會連到相關數值與 Java 宣告。
原始錯誤和技術證據保持收合。缺少或略過的比對會清楚標示，不會算作通過。

## 各項檢查與整體結果 {#gates-and-verdicts}

整體結果刻意只有三種：

- `PASS`：這次執行中，每一道必要檢查都通過。
- `FAIL`：某道完成的檢查找到阻擋問題。
- `INCOMPLETE`：ToppleCat 沒有取得足夠、可信的當次證據。

單一道檢查也可能被政策明確停用，或不適用於這次範圍；兩者都不會偷偷當成通過。

CI 的正常做法是驗證完整契約。審閱者若只想快速看某次交付，可以指定一個 Java 驗收類別，或用 AC ID 選取。有限範圍的 `PASS` 只表示列出的範圍通過，不代表整個專案
都通過。

## 審閱者的資訊邊界 {#reviewer-boundary}

Spec Review 與 Verification Report 只給審閱者閱讀。實作 AI 收到的是不洩漏私人答案
的檢查層級回饋：它會知道哪一類工作需要處理，但不會取得審閱者案例、值、路徑、
反例或原始私有 failure。

隱藏案例失敗時，Gradle 在一般和 `--info` 層級的主控台會省略每筆測試細節，
但報告仍可能含有私人值。請將報告留在審閱者保管範圍。

AI 可以摘要公開文件，也可以協助修改公開實作。私人報告由人保管，是否接受交付仍由
審閱者決定。

如果結果不符合預期，先看[排除問題](troubleshooting.md#symptom-map)。信任邊界與
資訊流向請讀[從規則到結果](architecture.md#execution-flow)。

## 閱讀共用資料表連結 {#shared-table-links}

驗收類別可以使用 `@SpecTables` 引用共用 Java 資料表定義。Spec Review 會從各頁連到
引用的資料表；資料表只會反向連到目前 Review bundle 內的 Specs。選擇單一類別時，其他
驗收類別不會因此出現在報表中。Review 會讀取目前工作目錄中的 Java 原始碼，也包含尚未
提交的修改。這些連結呈現的是準備審閱的模型與引用關係，不代表模型已核准，也無法證明
資料庫行為。詳見[如何共用資料表並更新定義](authoring-contracts.md#shared-table-catalog)。

---
title: 排除問題
description: 從眼前看到的 ToppleCat 訊息開始，弄清楚它代表什麼，以及下一步怎麼做。
page_id: troubleshooting
language_code: zh-TW
language_name: 繁體中文
language_label: 目前語言
alternate_url: ../troubleshooting/
alternate_language: en
alternate_label: English
alternate_en: ../troubleshooting/
alternate_zh_tw: ./troubleshooting/
markdown_url: troubleshooting.md
copy_label: Copy Markdown
copied_label: Copied
---

# 排除問題

## 先找你看到的症狀 {#symptom-map}

先從畫面或命令輸出開始。報告應該說清楚跑了什麼、發生什麼，以及為什麼得到目前的
結果。只有一個 `FAIL` 或 `INCOMPLETE`，還不足以診斷交付。

| 你看到的情況 | 從這裡開始 |
| --- | --- |
| `toppleCatCheck` 不接受 Java 方法 | [驗收方法無法編譯](#acceptance-method-does-not-compile) |
| 規格或案例找不到對應方法 | [規則沒有公開綁定](#missing-public-binding) |
| 公開案例和實作結果不一致 | [公開驗收失敗](#public-acceptance) |
| 某道檢查顯示無法評估 | [證據不完整](#incomplete-evidence) |
| 公開驗收案例通過，但 PIT 無法完成原始程式檢查 | [PIT 無法評估突變偵測](#pit-baseline-incomplete) |
| 審閱者案例或 mutation 證據不見了 | [獨立檢查沒有證據](#independent-check-missing) |
| 契約與封印不一致 | [契約完整性失敗](#contract-integrity-fails) |

## 驗收方法無法編譯 {#acceptance-method-does-not-compile}

這代表 ToppleCat 還無法把選定規則整理成可信的可執行契約。先讀第一個 Check 錯誤訊息；
它通常會指出是哪個方法、參數、Stage 或 Scenario 呼叫不符合格式。

`ToppleCase` 放第一個，後面是一個 `ToppleScenario`，再接不同的具體 Stage。Stage
不能是 final，並且要有可存取的無參數 constructor。準備工作、條件判斷、服務呼叫與
assertions 都放進 Stage 方法。

修正後重新執行 `./gradlew toppleCatCheck`。檢查命令還不能描述完整契約前，不要封存
或正式驗證。

## API 說明沒出現，或查詢檔有變動 {#api-descriptions}

先核對[操作與欄位的配對條件](authoring-contracts.md#api-case-reading)。Review 讀取已編譯的宣告。
若路由前綴由執行環境決定，可能要等到 Verify 才能配對。來源不明確時保留測試自己的說明。
Check 無法確認服務回應是否改了欄名。若原始欄名很重要，請在 JUnit 直接核對。

受保護的 GraphQL 查詢檔有差異時，先比對本輪選中的測試資源和已審閱的來源。
還原原本約定的檔案，或將刻意修改的查詢送回完整審閱流程。請勿為了跳過差異直接重新封印。

## 規則沒有公開綁定 {#missing-public-binding}

Check 若顯示 `No public ToppleCat JSON/YAML cases found`，先核對目標模組與
`src/test/resources/topplecat/cases/`，補上與 Java 驗收方法相符的公開案例。
若用空白模組練習，請見[預覽第一個案例](getting-started.md#first-preview)。

選定規格或案例列使用的 AC ID，找不到可編譯的公開 `@ToppleAcceptanceTest` 方法。
請修正 ID，或補上缺少的方法。審閱者控制的案例只能檢查既有規則，不能建立一條實作
AI 從未看過的新規則。

## 公開驗收失敗 {#public-acceptance}

在 Verification Report 打開失敗的公開案例。先看輸入，再看預期結果與實際結果；
這會指出哪一筆人寫的例子和實作不一致。

實作錯了就修正式程式。若人寫的規則或預期結果有誤，才修改契約。任何預期中的
契約變更都要重新檢查、審閱與封存。

這次 Mutation Testing 會因為沒有通過的公開 baseline 而不完整。審閱者案例和
Properties 是獨立檢查，仍可能留下有用的當次結果。

## PIT 無法評估突變偵測 {#pit-baseline-incomplete}

如果公開驗收已通過，但 PIT 在檢查原始程式時失敗，報告應保留公開案例通過的結果，並說明
Mutation Testing 尚無法評估。`JUNIT=PASS` 和 `MUTATION=INCOMPLETE` 說明的是不同觀察。
若 AC 沒有其他失敗檢查，仍會是 `NOT_REPORTED`。只有當次 PIT 證據確認階段時，報告才會指出
原始程式檢查；未知中斷仍維持未知。不要用結束碼或舊執行推測失敗案例或階段。

請閱讀 Mutation Testing 旁的當次原因。即使 PIT 完成檢查但沒有產生可評估的突變，
`MUTATION` 仍是 `INCOMPLETE`。這和公開驗收方法未偵測到精確歸屬的突變不同。矩陣遺失、
過期、損壞、中斷或無法使用時，不能判定是哪一種。若公開案例
也失敗，報告應保留兩項原因，且必要檢查的失敗會讓整體判定為 `FAIL`。

只有在當次證據能確認原因時才處理該原因。原因不明時，請先檢查本次 PIT 證據，了解狀況後再
執行正式 Verify。不要為了清除此錯誤而停用防線或重新封印契約。

### 單筆突變逾時，或在多條規則下看到同一項變更

即使原始程式檢查通過，後續執行個別變更仍可能逾時。先確認報告摘要，再展開各 AC。
同一項變更可能重複出現，請參考[如何核對數量](verification-and-evidence.md#mutation-counts)。

## 證據不完整 {#incomplete-evidence}

`INCOMPLETE` 表示 ToppleCat 沒有足夠的當次可信證據，不能支持通過或失敗。可能是
工作被中斷、當次附帶資料遺失，或性質檢查事件與封存宣告對不上。

先讀該檢查旁邊的原因，修正後重新執行正式驗證。舊輸出可以協助追查歷史，但不能
補進新的執行。

## 獨立檢查沒有證據 {#independent-check-missing}

如果政策啟用了審閱者案例，每條選定規則都需要一筆實際執行的審閱者案例。補上案例、
重新審閱完整契約，再次封存。若團隊確定不使用這道檢查，應明確修改政策並重新封印；
不能拿別的檢查代替。

Mutation Testing 沒有可用結果時，先確認 Public Acceptance 是否通過，再讀 managed
外部工具的原因。ToppleCat 使用固定的 PIT 設定與當次報告；專案自己的 PIT 工作
或舊報告不能取代。

## 契約完整性失敗 {#contract-integrity-fails}

公開驗收內容、Gradle logic、semantic definition 或 verification policy 已經和
Mechanical Seal 不一致。若變更是預期的，先還原審閱者資料，執行檢查與審閱，再重新
封存完整契約；若不是預期變更，就復原契約。

正式驗證不會自行建立缺少的封印，也不會默默批准新的契約內容。

## 安全的下一步 {#safe-next-action}

訊息仍然看不懂時，可以把公開 error、本頁 Markdown 與相關公開程式交給 AI，請它說明
實際跑了什麼，並提出公開範圍內的修正。不要把私人 Verification Report 或審閱者控制
的值交給它。

審閱者應先讀白話原因，有需要再展開技術證據。無法解釋的狀態本身
就是報告問題，不要靠猜測理解 `FAIL` 或 `INCOMPLETE`。

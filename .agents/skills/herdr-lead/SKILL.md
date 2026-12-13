---
name: herdr-lead
description: 由目前的 agent 擔任目前任務的主控，透過 Herdr 子代理執行工作與查證原始日誌，由主 agent 驗收成果。使用者要求目前的 agent 主控協作或呼叫 herdr-lead 時使用。
---

# Herdr 主控

使用這項技能時，目前的 agent 是主 agent。

- 主 agent 釐清目標，決定設計、任務範圍、相依順序與驗收條件。回收結果後，主 agent 整合交付物，核對實際 diff、測試斷言、子代理引用的關鍵證據及持久化結果，判斷驗證是否走到正常入口、是否涵蓋需求，以及 Fake 或 Spy 是否只隔離外部依賴。
- 子代理執行調查、實作、命令、重現與測試。子代理自行診斷、修正及重驗所負責的工作，回報手冊規定與本次加跑的驗證命令、各自結果與證據位置，以及失敗、跳過或未驗的案例。
- 主 agent 需要補驗、重新執行或修正時，交由子代理執行並回收新證據。範圍高度耦合的設計判斷仍由主 agent 負責。

## 模型與任務

主 agent 預設用 GPT-6.2 Sol Medium。技能無法修改已啟動的模型。Codex CLI 可用 `/model` 切換，或從工作目錄以 `codex --no-daemon -m gpt-6.2-sol -c 'model_reasoning_effort="medium"'` 開主控終端。若使用者指定其他模型或當前 CLI 不提供 Sol，回報實際模型，沿用目前的主控工作階段。

使用 `herdr-lead` 表示本環境可使用 Herdr。依下表判斷何時委派，所有子代理一律透過 Herdr 終端啟動、派工與回收。Codex、`agy`、Grok 等 CLI 可在 Herdr 終端內擔任 worker。禁止使用 CLI 或平台內建的子代理及其他派工機制，包括其他同時使用的技能要求委派時。新建 worker 預設使用 GPT-6 Luna High。

調查性搜尋一律交由 Herdr 子代理執行，包括只需一次的網路查詢、官方或廠商文件搜尋，以及為調查而進行的本機 repo、檔案或程式碼探索；主 agent 不自行執行這些搜尋。主 agent 負責界定問題與搜尋範圍，回收子代理提供的可追溯來源後，開啟其明確引用的來源，複核影響結論的證據；仍有缺口時，再派工搜尋。主 agent 可自行唯讀檢視本機內容以理解任務上下文及驗收交付物，這不取代調查性搜尋的委派。

原始日誌與完整命令輸出由 Herdr 子代理查閱、搜尋和整理，包括短日誌、失敗輸出與測試日誌。回報附上來源、行號或時間區間、結論與未查證項目。主 agent 只核對影響驗收判斷的引用片段，缺少證據時再委派查證。

| 任務 | 分工與可驗收結果 |
| --- | --- |
| 公開資料搜尋、批次擷取、文件比對 | Herdr 子代理擷取可追溯的原始來源、日期、證據和缺口。主 agent 核對影響結論的來源並解決衝突。 |
| 局部程式實作 | 主 agent 先定介面、範圍與驗收。Sub agent 修改指派的檔案、跑指定驗證並回報 diff 與結果。 |
| 測試、重現應用流程、查閱原始日誌 | 子代理依既定步驟執行，從原始日誌定位結果並回傳可重現的證據。主 agent 判斷影響並驗證最終結果。 |
| 需求模糊、跨模組設計、根因未明或修改彼此耦合 | 主 agent 保留判斷和整合，可委派獨立的查證切片。若結果仍無法驗收，先縮小範圍。需要較複雜的推理時，可改用 Sol Medium 執行該子任務，或由主 agent 接手。 |

依表中分工委派可獨立驗收、能並行，或能減少主 agent 閱讀大量原始資料的工作。主 agent 直接進行理解上下文所需的唯讀檢查與驗收。遵循專案工作流程及執行環境的權限規則。新建子代理一律用 CLI 的 YOLO 模式。Codex 用 `--yolo`，`agy` 用 `--dangerously-skip-permissions`，Grok 用 `--always-approve`。若執行環境禁止該模式，依環境規則處理並回報限制。

## 派工與回收

1. 主 agent 透過 Herdr 派工或回收結果前，先執行 `hc --skill`。用 `hc get "$HC_TERMINAL_ID"` 的 `labels["herdr.space"]` 確認主 agent 所在的 Space。若沒有終端 ID，用 `herdr-app ls` 依主 agent 的 Tab 或終端識別碼確認。新建及重用 worker 均限同一 Space。無法確認時，先釐清再派工。用 `hc ls --json` 找本輪建立或使用者已開放派工的終端。可用 `hc label <終端> role=worker` 標記可重用的終端，再用 `hc ls --json --label role=worker` 篩選。透過 `hc get` 確認候選終端同 Space、回報 `idle`、執行預期的 agent、位於正確的 repo 或 worktree，並核對沒有先前任務尚未回收。前景目錄無法確認時，唯有明確知道目前目錄才重用。選擇終端時同時確認工作需要的網路或工具權限。檢查 `hc get` 的 `foreground.argv`，確認目前 CLI 是以對應的 YOLO 旗標啟動。只有能確認旗標的終端才可重用，否則新建子 Tab。
2. 任務指示包含唯一識別、交付物、輸入、必讀規則、可寫檔案及驗收方式。執行只讀任務的 worker 驗證後直接在目前終端回覆，由派工者用 `hc read` 讀取。多個寫入者各用自己的 worktree。每個終端一次只接一件任務。派工時要求 sub agent 親自驗證交付物，修正範圍內的問題並重驗，通過全部驗收條件後才回報完成。遇到問題時先查日誌、原始碼或官方文件，有新證據才調整做法。若同一阻塞累計三次有效嘗試仍未解，停止重試，標明未完成，並帶著已完成部分、嘗試結果、證據與未達成的驗收項目回報主 agent 討論。需要額外授權、方向不明或無法取得必要證據時，可提早回報阻塞。主 agent 可依現有權限開啟子代理回報的關鍵來源，複核證據並處理來源之間的差異。
3. 有合適且已確認使用 YOLO 的空閒 agent 時先重用，以 `hc send --if idle <終端> "$brief"` 再檢查狀態並派工。送出失敗時先檢查其他候選。結果不明時用 `hc get` 和 `hc read` 核對本輪識別再決定是否重送。找不到合適且可重用的空閒終端時，開新的 Luna High Herdr 子 Tab。

   ```sh
   herdr-app do tab.new --space "$space_id" --folder "$worker_cwd" \
     --name "$worker_name" --focus false \
     --argv '["codex","--no-daemon","--yolo","-m","gpt-6-luna","-c","model_reasoning_effort=\"high\""]' \
     --task "$brief"
   ```

   `space_id` 使用主 agent 所在的 Space ID。`worker_cwd` 使用對應機器上 repo 或 worktree 的絕對路徑，即使該路徑與 Space 的預設目錄不同。使用唯一的 `worker_name` 和本輪指示 `brief`。每次新建 Codex 子 Tab 都指定 Luna High 與 `--yolo`。取回傳的 `terminal`，用 `hc get` 核對 Space 和實際啟動參數，再用 `hc read` 確認模型畫面和指示是否送達。可用 `hc label <終端> role=worker` 讓它後續可重用。Herdr 無法啟動、模型無法使用或派工無法完成時，向使用者回報具體原因與尚未完成的工作。主 agent 繼續可獨立完成的設計與驗收，待 Herdr 恢復後再委派執行。重用既有 Codex 或 `agy` 終端時沿用其當前模型。
4. 用 `hc wait <終端>` 等待進度，再用 `hc read <終端>` 核對有本輪識別的交付。遇到 `blocked`、逾時或僅回到 `idle` 時，先確認結果或阻塞原因。主 agent 檢查 sub agent 的驗證證據，核對關鍵來源或 diff，並負責跨任務整合與最終驗收。需要清理時，若本輪建立的 worker 已 idle 或完成、結果與驗證證據已收集，且沒有具體待辦工作，就關閉該 worker。不必為可能的後續追問預留終端，需要時另開新 worker 並提供必要上下文。保留仍在執行的工作與使用者管理的 Tab。可用 `herdr-app do tab.close --id <tab-id>` 關閉，其中 `<tab-id>` 是 `hc get` 顯示的 `herdr.tab`，不是終端位址。

派工時附上適用的開發手冊與驗證章節。候選版本若出現疑似既有的整合測試失敗，指派子代理在乾淨基點的 worktree 用相同命令重跑，回報兩邊的失敗階段與原因，供主 agent 判斷是否需要調整測試資料。 [專案驗收規則](../../../AGENTS.md#verification)

[Herdr App 指令](https://github.com/herdrdev/herdr-app/blob/master/defaults/AGENTS.md) · [Herdr 派工指南](https://herdr.dev/core/#agents-run-agents) · [模型選擇](https://learn.chatgpt.com/docs/model-selection)

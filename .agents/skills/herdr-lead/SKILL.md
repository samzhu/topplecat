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

1. 先解析 workspace。執行 `hc --skill`、`herdr-app ls` 和 `pwd -P`。Git 專案再讀取實體 `--show-toplevel` 和 `--git-common-dir`，以 common directory 比對 linked worktree。沿目前 shell 的 parent chain 讀取 PID、parent PID 和 process name，與 `hc get.foreground.pid` 比對。唯一相符項只識別 terminal，不代表 workspace 已確認。也將 `$HC_TERMINAL_ID` 當成候選；不輸出環境內容或完整 command arguments。

   對 PID 或環境 ID 候選使用 `hc get` 交叉核對 `foreground.cwd`、foreground agent、`labels["herdr.space"]`，以及 `herdr-app ls` 的 Space 和 tab。候選必須對應目前實體 cwd，或 Git common directory 相同的 repository，且 Space 標籤必須與清單一致。若 PID 命中其他 repository、Space 不符，或候選是 worker，就拒絕並繼續 fallback，不可因 PID 命中而停止搜尋。

   Fallback 依序搜尋相同實體 cwd，再搜尋相同 Git common directory。排除 `role=worker`、目前任務派工記錄中的 worker、child agent 和 `sub_agents` 中列出的 worker。相同實體 cwd 的候選優先於 linked-worktree 候選。將最高優先級的候選依 `labels["herdr.space"]` 分組。若只剩一個匹配 Space，就使用該 Space，即使其中有多個匹配 tab。若仍有多個匹配 Space 且沒有已驗證的 primary terminal identity，停止並請使用者釐清。active 或 focused 狀態不能單獨消除 Space 歧義。非 Git 專案只接受實體 cwd 完全相同的候選。不要用 Space 預設資料夾、tab 名稱、路徑前綴或相似名稱判斷身份。找不到候選時也停止，不得跨 Space fallback。

2. 每個任務指示包含唯一識別、交付物、輸入、必讀規則、可寫檔案及驗收方式。每個 terminal 一次只接一件任務。多個寫入者各用自己的 worktree。派工前確認權限、工具需求和 YOLO 旗標。要求 worker 驗證交付物並修正範圍內的失敗。只讀 worker 直接在目前 terminal 回覆，由派工者用 `hc read` 讀取。若同一阻塞有三次有證據的失敗嘗試仍未解，停止並回報已完成部分、證據及未達成項目。

3. 重用既有 worker 時，用 `herdr-app ls` 和 `hc get` 確認它是本輪建立或使用者開放派工的 terminal，位於已解析的 Space、回報 `idle`、執行預期 agent、foreground cwd 與任務要求的實體目錄完全相同，而且沒有未回收任務。檢查 `foreground.argv` 的 YOLO 旗標和工具權限。確認後才用 `hc send --if idle <terminal> "$brief"`。若傳送失敗或結果不明，先用 `hc get` 和 `hc read` 確認是否已送達，再決定是否重試，不要盲目重送。

4. 新建 worker 時用已解析的 `space_id` 和明確的 `worker_cwd` 呼叫 `herdr-app do tab.new`，不要附上 `--task`。先用 `hc get` 確認 `labels["herdr.space"]` 等於 `space_id`，foreground cwd 的實體路徑完全等於 `worker_cwd`，agent 和 YOLO 旗標正確。再用 `hc read` 確認終端就緒且沒有其他任務。接著執行 `hc label <terminal> role=worker`，並用 `hc get` 確認標籤已設好。全部檢查通過後才用 `hc send --if idle <terminal> "$brief"`。傳送成功後用 `hc read` 確認指示已送達。傳送失敗或結果不明時先讀取狀態，不要盲目重送。

   ```sh
   herdr-app do tab.new --space "$space_id" --folder "$worker_cwd" \
     --name "$worker_name" --focus false \
     --argv '["codex","--no-daemon","--yolo","-m","gpt-6-luna","-c","model_reasoning_effort=\"high\""]'
   ```

   `space_id` 使用已驗證的 Space ID。`worker_cwd` 使用對應機器上的 repository 或 worktree 實體絕對路徑。新建 Codex 子 Tab 使用 Luna High 與 `--yolo`。若建立、標記或派工失敗，回報具體原因和未完成項目。只清理本輪建立且已完成的 worker，保留仍在執行的工作和使用者管理的 Tab。

5. 用 `hc wait <terminal>` 等待進度。回收前再次用 `hc get` 確認同一 terminal 仍在已解析的 Space 和要求的 cwd，並用 `hc read` 核對本輪識別。Space 或 cwd 不符時，不讀取該結果，也不從其他 Space 尋找替代終端。遇到 `blocked`、逾時或只回到 `idle` 時，先確認結果或阻塞原因。檢查 worker 的驗證證據並核對關鍵引用。
派工時附上適用的開發手冊與驗證章節。候選版本若出現疑似既有的整合測試失敗，指派子代理在乾淨基點的 worktree 用相同命令重跑，回報兩邊的失敗階段與原因，供主 agent 判斷是否需要調整測試資料。 [專案驗收規則](../../../AGENTS.md#verification)

[Herdr App 指令](https://github.com/herdrdev/herdr-app/blob/master/defaults/AGENTS.md) · [Herdr 派工指南](https://herdr.dev/core/#agents-run-agents) · [模型選擇](https://learn.chatgpt.com/docs/model-selection)

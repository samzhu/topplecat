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

1. 先確認主 agent 的 workspace，再派工或回收。執行 `hc --skill`、`herdr-app ls` 和 `pwd -P`。用 `ps -o pid=,ppid=,comm=` 沿目前 shell 的 parent chain 找到 host process PID，再比對 Herdr terminal 的 `hc get.foreground.pid`。唯一相符的 PID 可識別目前 terminal。只讀 PID、parent PID 和 process name，不輸出環境或完整 command arguments。若沒有唯一相符項，將 `$HC_TERMINAL_ID` 當成候選並交叉驗證。PID 或環境 ID 都只能識別候選 terminal，仍須驗證其 `foreground.cwd`、`labels["herdr.space"]`、`herdr-app ls` 的 Space 和 tab，以及 worker 身分。若目前目錄在 Git repository，執行 `git rev-parse --show-toplevel` 和 `git rev-parse --path-format=absolute --git-common-dir`，並將結果解析成實體路徑。Git common directory 可識別同一 repository 的 linked worktree。

   將 `$HC_TERMINAL_ID` 當成待驗證候選，不要直接信任。用 `herdr-app ls` 找到它所屬的 Space 和 tab，再用 `hc get <terminal>` 核對 Space 標籤、foreground agent 和 cwd。只有當清單與 `hc get.labels["herdr.space"]` 指向同一個 Space，且 foreground cwd 符合目前目錄時，才採用該 terminal。若有 `role=worker` 標籤、它是已知的本輪 worker，或 `hc get` 與 `herdr-app ls` 顯示它是另一個 agent 的 child，就拒絕。cwd 完全相同表示相同實體目錄。Git common directory 相同表示相同 repository，可用來確認 linked worktree；在候選目錄執行相同的 `git rev-parse --path-format=absolute --git-common-dir` 命令後比較結果。非 Git 專案只接受實體 cwd 完全相同的候選。無法在候選 terminal 所在的機器驗證 cwd 時，拒絕該候選。

   若環境 ID 不通過驗證，從 `herdr-app ls` 的 Space 和 tab 清單搜尋相同實體 cwd 的 primary-agent 候選，再搜尋 Git common directory 相同的候選。排除 `role=worker`、已知的本輪 worker、child agent 和 `sub_agents` 中列出的 worker。不要用 tab 名稱識別 primary agent。唯一候選優先；有多個候選時，只有唯一一個位於 active Space 且 active tab 的候選才可勝出。否則停止並請使用者釐清。不可用 Space 預設資料夾、tab 名稱相似度、路徑前綴或其他寬鬆比對推斷身份，也不得退回其他 Space。

2. 任務指示包含唯一識別、交付物、輸入、必讀規則、可寫檔案及驗收方式。執行只讀任務的 worker 驗證後直接在目前終端回覆，由派工者用 `hc read` 讀取。多個寫入者各用自己的 worktree。每個終端一次只接一件任務。派工時要求 sub agent 親自驗證交付物，修正範圍內的問題並重驗，通過全部驗收條件後才回報完成。遇到問題時先查日誌、原始碼或官方文件，有新證據才調整做法。若同一阻塞累計三次有效嘗試仍未解，停止重試，標明未完成，並帶著已完成部分、嘗試結果、證據與未達成的驗收項目回報主 agent 討論。需要額外授權、方向不明或無法取得必要證據時，可提早回報阻塞。主 agent 可依現有權限開啟子代理回報的關鍵來源，複核證據並處理來源之間的差異。
3. 重用 worker 前，用 `herdr-app ls` 和 `hc get` 確認它位於已解析的 Space、回報 `idle`、執行預期的 agent、foreground cwd 與任務要求的實體目錄完全相同，且沒有尚未回收的任務。檢查 `foreground.argv` 的 YOLO 旗標及工作需要的網路或工具權限。只從本輪建立或使用者開放派工的終端中選取候選。確認後才用 `hc send --if idle <terminal> "$brief"` 派工。若傳送失敗或結果不明，先用 `hc get` 和 `hc read` 查明任務是否已送達，再決定是否重試。不要盲目重送。若無法確認任一條件，不要重用。

4. 新建 worker 時用解析出的 `space_id` 和明確的 `worker_cwd` 呼叫 `herdr-app do tab.new`。建立時不要附上 `--task`，避免驗證前派工。取得 terminal 後，先用 `hc get` 確認 `labels["herdr.space"]` 等於 `space_id`，且 `foreground.cwd` 的實體路徑與要求的 `worker_cwd` 完全相同。檢查 agent 和 YOLO 旗標，再用 `hc read` 確認終端已就緒且沒有其他任務。以上檢查通過後，才用 `hc send --if idle <terminal> "$brief"` 派工。傳送成功後用 `hc read` 確認指示已送達。若傳送失敗或結果不明，先用 `hc get` 和 `hc read` 查明任務是否已送達，再決定是否重試。不要盲目重送。任一驗證不符就停止，不要改派到其他 Space。

   ```sh
   herdr-app do tab.new --space "$space_id" --folder "$worker_cwd" \
     --name "$worker_name" --focus false \
     --argv '["codex","--no-daemon","--yolo","-m","gpt-6-luna","-c","model_reasoning_effort=\"high\""]'
   ```

   `space_id` 使用已驗證的主 agent Space ID。`worker_cwd` 使用對應機器上的 repository 或 worktree 實體絕對路徑，即使它與 Space 預設資料夾不同。使用唯一的 `worker_name` 和本輪指示 `brief`。新建 Codex 子 Tab 都指定 Luna High 與 `--yolo`。取得 `terminal` 後，用 `hc get` 再次核對 Space、cwd 和啟動參數，再用 `hc read` 確認模型畫面和指示是否送達。Herdr 無法啟動、模型無法使用或派工無法完成時，回報具體原因與尚未完成的工作。主 agent 繼續可獨立完成的設計與驗收，待 Herdr 恢復後再委派執行。重用既有 Codex 或 `agy` 終端時沿用目前模型。

5. 回收前再次用 `hc get` 確認同一 terminal 仍在已解析的 Space 和要求的 cwd，並用 `hc read` 核對本輪識別。Space 或 cwd 不符時，不讀取該結果，也不從其他 Space 尋找替代終端。若同一阻塞累計三次有效嘗試仍未解，停止重試並回報已完成部分、證據和未達成項目。

6. 用 `hc wait <terminal>` 等待進度，再以 `hc read <terminal>` 核對有本輪識別的交付。遇到 `blocked`、逾時或只回到 `idle` 時，先確認結果或阻塞原因。檢查驗證證據並核對關鍵引用。只關閉本輪建立、已 idle 或完成且沒有待辦工作的 worker。保留仍在執行的工作和使用者管理的 Tab。關閉時用 `herdr-app do tab.close --id <tab-id>`；`<tab-id>` 使用 `hc get` 顯示的 `herdr.tab`，不是 terminal 位址。

派工時附上適用的開發手冊與驗證章節。候選版本若出現疑似既有的整合測試失敗，指派子代理在乾淨基點的 worktree 用相同命令重跑，回報兩邊的失敗階段與原因，供主 agent 判斷是否需要調整測試資料。 [專案驗收規則](../../../AGENTS.md#verification)

[Herdr App 指令](https://github.com/herdrdev/herdr-app/blob/master/defaults/AGENTS.md) · [Herdr 派工指南](https://herdr.dev/core/#agents-run-agents) · [模型選擇](https://learn.chatgpt.com/docs/model-selection)

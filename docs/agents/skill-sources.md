# 網站設計使用的 Skill：來源與實作方式

最後確認日期：2026-08-26

這份說明讓讀者了解這個網站是如何設計出來的：五個本機設計 skill 各自
負責哪一種判斷，以及最後落在網站哪些地方。Codex 實際讀取的是
`~/.codex/skills/` 下的安裝檔案；下方 GitHub 連結則是公開的
上游檔案。

簡單說，網站不是由一個 skill 自動套出來的模板：先由
`design-taste-frontend` 讀懂需求與既有風格，`gpt-taste` 提供創意方向，
`apple-design` 和 `emil-design-eng` 檢查動效與元件細節，最後由
`pick-ui-library` 判斷是否真的需要新的前端套件，再在瀏覽器中反覆確認。

## 來源確認

我們在上述日期將本機檔案與對應的 `main` 分支檔案比對。每一組的 SHA-256
都相同，因此在確認當下，本機檔案就是下表列出的上游檔案副本。

| 本機 Skill | 公開上游專案 | 上游檔案 | 本機 SHA-256 |
| --- | --- | --- | --- |
| `apple-design` | [emilkowalski/skills](https://github.com/emilkowalski/skills) | [`skills/apple-design/SKILL.md`](https://github.com/emilkowalski/skills/blob/main/skills/apple-design/SKILL.md) | `11840b24a11d7f94f39c6aaab074750ae4e4de4ef54ee4b1dd97e16ebd485e61` |
| `design-taste-frontend` | [Leonxlnx/taste-skill](https://github.com/Leonxlnx/taste-skill) | [`skills/taste-skill/SKILL.md`](https://github.com/Leonxlnx/taste-skill/blob/main/skills/taste-skill/SKILL.md) | `aa194351b246b8b4799099d4ed7b033d29eab6e6e3d58d8d2172978be7b3ec89` |
| `emil-design-eng` | [emilkowalski/skills](https://github.com/emilkowalski/skills) | [`skills/emil-design-eng/SKILL.md`](https://github.com/emilkowalski/skills/blob/main/skills/emil-design-eng/SKILL.md) | `e71de849347050c2c573c1cf24d742d5a13459557ecffa6e562f08006f46b5b7` |
| `gpt-taste` | [Leonxlnx/taste-skill](https://github.com/Leonxlnx/taste-skill) | [`skills/gpt-tasteskill/SKILL.md`](https://github.com/Leonxlnx/taste-skill/blob/main/skills/gpt-tasteskill/SKILL.md) | `2e64c269953f2656c21bf5a0fa6b4568e82fe0c72b36e8f84758e090349966a5` |
| `pick-ui-library` | [emilkowalski/skills](https://github.com/emilkowalski/skills) | [`skills/pick-ui-library/SKILL.md`](https://github.com/emilkowalski/skills/blob/main/skills/pick-ui-library/SKILL.md) | `4b889bd6c08358499ac4a7202b8af71ffbd3485d2468f7b09d0613bbe7b24bf4` |

`Leonxlnx/taste-skill` 裡的兩個 skill，資料夾名稱和安裝名稱不同：資料夾是
`gpt-tasteskill`，skill 名稱則是 `gpt-taste`。因此本機目錄名稱和 GitHub
路徑不會完全一樣。

## 每個 Skill 負責什麼

| Skill | 白話說明 | 適合在什麼時候用 | 不要把它當成 |
| --- | --- | --- | --- |
| `design-taste-frontend` | 先讀懂需求，找出視覺方向，檢查現有頁面，再移除制式的前端樣式。 | Landing page、行銷頁、作品集或既有網站改版需要一致的視覺方向時。既有網站先選擇保留原有風格的模式。 | 產品 Dashboard 或資料表的設計系統、產品需求文件，或整頁重做資訊架構的授權。 |
| `apple-design` | 讓互動的空間關係穩定、動作連貫：立即回饋、固定錨點、可中斷的動效，以及減少動畫時的替代行為。 | Hero 動畫、拖曳、Sheet、Popover、轉場或位移問題需要檢查行為時。 | 一句「做得像 Apple」的通用指令、取代品牌決策的規則，或把每個元素都加上動畫的理由。 |
| `emil-design-eng` | 打磨元件細節與動效決策：按鈕回饋、緩動、Spring、變形原點，以及不容易被注意到的例外情況。UI 審查使用 `Before / After / Why` 表格。 | 具體元件或 CSS／動畫實作需要細節檢查時。最好同時提供明確問題或程式碼。 | 版面需求、產品策略，或自動重做整個頁面的指令。 |
| `gpt-taste` | 把創意型 Landing page 推向更高的視覺變化、寬版編排字體、AIDA 結構，以及 GSAP 動效。 | 新做、明確要求電影感或獎項級視覺的行銷頁時。 | 小修正、保留原風格的改版、文件頁面，或資訊密度高的產品介面。 |
| `pick-ui-library` | 先檢查現有依賴，再從它整理的清單中，替一個具體 UI 工作配對一個套件。 | 確實需要 Dialog、Toast、Command menu、圖表、拖放、虛擬列表、狀態管理等套件決策時。這個 skill 只在明確指定時使用。 | 沒有具體 UI 問題就要求加套件，或為了換套件而換掉原本能用的依賴。 |

這些 skill 是互補工具，不是每次都要整包套用。通常由一個 skill 負責主要
決策，另一個只檢查較窄的問題。例如，`design-taste-frontend` 可以負責保留
原風格的 Landing page 審查，再由 `apple-design` 檢查其中一段 Hero 轉場。
只有在確實需要更強烈的創意方向時，才讓 `gpt-taste` 主導。

## 這個網站的設計流程

網站是既有的行銷頁，因此採用「保留品牌、逐段改善」的方式，而不是套用
一個全新的模板。五個 skill 的分工如下：

1. 先用 `design-taste-frontend` 讀 brief、確認受眾和現有品牌，再決定哪些
   地方值得調整。
2. 用 `gpt-taste` 提供更有個性的版面與標題方向，作為創意參考；只有符合
   需求的部分才採用。
3. 用 `apple-design` 檢查互動的空間關係和動效連貫性。
4. 用 `emil-design-eng` 做元件層級的細節打磨，確認按鈕、轉場與動畫在實際
   瀏覽器中看起來自然。
5. 需要選擇前端套件時才使用 `pick-ui-library`，先看現有依賴，再決定是否
   真的需要增加套件。
6. 每次改動都在瀏覽器中截圖，檢查桌面版、窄版與減少動畫狀態，再回頭微調。

## Skill 實際落在網站哪裡

### `design-taste-frontend`：整體視覺方向與案例區塊

這是既有行銷網站的主要設計 skill。它先確認網站的受眾、品牌資產與現有
版面，再使用 preserve 模式逐步調整：

- 保留深綠、米白、琥珀色的 ToppleCat 配色和既有導覽列。
- 維持 Hero 的主標題、按鈕與插畫構圖，不因加入案例而重做整頁。
- 規劃案例展示區的資訊層級，讓讀者先看到案例標題和結果，再展開查看
  Verification Report 截圖。
- 調整中英文標題、說明文字與留白，讓非 IT 讀者也能快速理解畫面。

### `gpt-taste`：創意參考，不是整頁改版命令

這個 skill 用來提供更大膽的版面、寬版標題、AIDA 節奏和 GSAP 動效方向，
幫助 Hero 和案例區塊避免變成一般的卡片模板。網站實作時只取適合現有品牌
的部分，例如標題的視覺份量、區塊之間的節奏和動態的戲劇性。

它要求的隨機版面、Bento 與強烈的 GSAP 滾動效果沒有全部套用，因為這次是
既有網站的局部調整，不是重新製作一個電影感 Landing page。

### `apple-design`：Hero 貓咪與杯子的空間和動效

這個 skill 用在 Hero 插畫的定位與動畫檢查：

- 貓咪的可見身體以自己的中心線置中，不把杯子算進貓咪的中心。
- 貓咪在不同動畫狀態使用同一個座標系統，避免 Keyframe 切換時突然跳位。
- 杯子可以移動或翻倒，但不應讓貓咪看起來瞬間換了位置。
- 動畫有減少動畫的替代狀態，讓不需要動效的使用者仍能看懂 Hero。

### `emil-design-eng`：按鈕和轉場的最後一輪打磨

這個 skill 用來看「實際操作起來順不順」：檢查按鈕按下回饋、轉場的緩動、
圖片或區塊的變形原點，以及動畫停止時是否有突兀的接縫。它適合針對一個
元件提出 Before / After / Why，而不是拿來決定整個網站要長什麼樣子。

### `pick-ui-library`：套件選擇的守門員

這個網站目前的 `site/package.json` 已有 React、Vite、GSAP 和 Shiki。案例
區塊與貓咪動畫用既有 HTML／CSS 和 GSAP 就能完成，所以沒有為了設計效果
額外加入 UI 套件。

如果之後要新增 Dialog、Toast、Command menu 或長列表，才用這個 skill 先
確認需求，再從清單推薦一個套件，避免同一個功能重複安裝多套工具。

## 這五個 Skill 怎麼搭配

它們不是固定要一起使用的套裝。這次網站工作的搭配方式是：

| 設計問題 | 主要 Skill | 輔助 Skill | 網站成果 |
| --- | --- | --- | --- |
| 既有網站要不要重做 | `design-taste-frontend` | `gpt-taste`（只取創意參考） | 保留品牌的 Hero 與新增案例區塊 |
| 貓咪是否會位移或瞬間跳動 | `apple-design` | `emil-design-eng` | 貓咪獨立置中、動效座標穩定、可減少動畫 |
| 要不要新增前端套件 | `pick-ui-library` | 無 | 先沿用 React、CSS、GSAP、Shiki |
| 元件細節是否自然 | `emil-design-eng` | `apple-design` | 按鈕回饋、轉場和動畫停止狀態 |

## 之後的任務怎麼使用

請用具體的問題呼叫 skill，讓它知道自己負責哪一段：

```text
使用 design-taste-frontend，採用保留原風格的改版模式。請檢查這個現有的
Landing page，只提出最小幅度的層級和間距調整。
```

```text
使用 apple-design 檢查這段 Hero 動畫，確認空間錨點、可中斷性、減少動畫時
的行為，以及元素是否會跳動。
```

```text
使用 emil-design-eng 檢查這段 CSS。請用一個 Before / After / Why 表格回覆，
聚焦在時間、緩動、Transform origin 和按下時的回饋。
```

```text
新做一個有電影感的行銷頁時使用 gpt-taste。請遵循它的設計計畫與 GSAP
要求，不要把它套在這個既有頁面的小修正上。
```

```text
使用 pick-ui-library。我們需要一個具備焦點管理的無障礙 Modal。請先檢查
site/package.json，再從整理過的清單推薦一個套件。
```

如果沒有附上具體問題就呼叫 `emil-design-eng`，它的第一次回覆有特殊規則，
只會表示自己準備好了。若要得到可執行的建議，請在同一個請求中附上審查
問題或程式碼。

## 專案工作 Skill（補充）

以上五個是外部設計 skill，負責網站的視覺與互動品質。若任務同時涉及
儲存庫本身的產品或工程工作，才使用對應的專案 skill：

| 需求 | ToppleCat Skill | 來源 |
| --- | --- | --- |
| Web 標準、瀏覽器相容性與無障礙 | [`modern-web-guidance`](../../.agents/skills/modern-web-guidance/SKILL.md) | [Google Chrome 上游版本與授權](../../.agents/skills/modern-web-guidance/SOURCE.md) |
| 使用 Herdr 分工與驗收 | `herdr-lead` | [專案協作手冊](../../.agents/skills/herdr-lead/SKILL.md) |
| 產品行為、範圍與 Product Frame | `topplecat-product-design` | [`samzhu/topplecat/.agents/skills/topplecat-product-design`](https://github.com/samzhu/topplecat/tree/main/.agents/skills/topplecat-product-design) |
| Java／JUnit 驗收契約與案例資料 | `topplecat-acceptance` | [`samzhu/topplecat/.agents/skills/topplecat-acceptance`](https://github.com/samzhu/topplecat/tree/main/.agents/skills/topplecat-acceptance) |
| Release 準備與驗證 | `topplecat-release` | [`samzhu/topplecat/.agents/skills/topplecat-release`](https://github.com/samzhu/topplecat/tree/main/.agents/skills/topplecat-release) |

使用 Herdr 時，整合前先核對每個工作目錄的差異與測試結果。確認變更已合併後，移除該次任務的工作目錄。

## 選擇原則

只選能涵蓋需求的最少 skill：

1. 先判斷任務是產品行為、行銷網站修改、元件動效問題，還是套件選擇。
2. 為主要決策選一個主 skill。
3. 只有在需要處理另一個獨立問題，例如動效品質或套件選擇時，才再加第二個
   skill。
4. 如果任務改變了視覺行為，就在瀏覽器中確認結果。

這樣可以保留每個上游理念的來源，也不會讓創意 skill 在沒有說明的情況下，
覆蓋網站原本的品牌方向，或把小幅調整變成整頁重做。

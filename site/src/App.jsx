import { useEffect, useRef, useState } from "react";
import { flushSync } from "react-dom";
import catSpriteAvif from "./assets/characters/cat-action-sprite.avif";
import catSpriteWebp from "./assets/characters/cat-action-sprite.webp";
import coasterLayer from "./assets/props/coaster.svg";
import tippedCup320Avif from "./assets/props/cup-tipped-320.avif";
import tippedCup640Avif from "./assets/props/cup-tipped-640.avif";
import tippedCup960Avif from "./assets/props/cup-tipped-960.avif";
import tippedCup320Webp from "./assets/props/cup-tipped-320.webp";
import tippedCup640Webp from "./assets/props/cup-tipped-640.webp";
import tippedCup960Webp from "./assets/props/cup-tipped-960.webp";
import uprightCup320Avif from "./assets/props/cup-upright-320.avif";
import uprightCup640Avif from "./assets/props/cup-upright-640.avif";
import uprightCup960Avif from "./assets/props/cup-upright-960.avif";
import uprightCup320Webp from "./assets/props/cup-upright-320.webp";
import uprightCup640Webp from "./assets/props/cup-upright-640.webp";
import uprightCup960Webp from "./assets/props/cup-upright-960.webp";
import stageFloorLayer from "./assets/scene/tabletop.svg";
import contractIntegrity640 from "./assets/demonstrations/contract-integrity-640.jpg";
import contractIntegrity1280 from "./assets/demonstrations/contract-integrity-1280.jpg";
import hiddenTests640 from "./assets/demonstrations/hidden-tests-640.jpg";
import hiddenTests1280 from "./assets/demonstrations/hidden-tests-1280.jpg";
import mutationTesting640 from "./assets/demonstrations/mutation-testing-640.jpg";
import mutationTesting1280 from "./assets/demonstrations/mutation-testing-1280.jpg";
import propertyTesting640 from "./assets/demonstrations/property-based-testing-640.jpg";
import propertyTesting1280 from "./assets/demonstrations/property-based-testing-1280.jpg";
import publicAcceptanceExecution640 from "./assets/demonstrations/public-acceptance-execution-640.jpg";
import publicAcceptanceExecution1280 from "./assets/demonstrations/public-acceptance-execution-1280.jpg";
import publicAcceptance640 from "./assets/demonstrations/public-acceptance-640.jpg";
import publicAcceptance1280 from "./assets/demonstrations/public-acceptance-1280.jpg";

const repositoryUrl = "https://github.com/samzhu/topplecat";
const acceptanceSkillUrl =
  `${repositoryUrl}/tree/main/.agents/skills/topplecat-acceptance`;
const consumerSetupUrl =
  `${repositoryUrl}/blob/main/.agents/skills/topplecat-acceptance/references/setup.md`;
const specKitUrl = "https://github.com/github/spec-kit";
const superpowersUrl = "https://github.com/obra/superpowers";
const engineeringSkillsUrl = "https://github.com/mattpocock/skills/tree/main";
const pluginLine = 'id("io.github.samzhu.topplecat") version "0.6.0"';
const gradleSetup = `plugins {
    java
    ${pluginLine}
}

dependencies {
    testImplementation("io.github.samzhu.topplecat:topplecat-junit:0.6.0")
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.1")
}

tasks.test { useJUnitPlatform() }`;
const reviewerSequence = `./gradlew toppleCatCheck
./gradlew toppleCatReview
./gradlew toppleCatSeal

./gradlew test
./gradlew toppleCatVerify`;
const scopedReviewerSequence = `./gradlew toppleCatReview --test-class sample.cartorders.CouponAcceptanceTest
./gradlew toppleCatVerify --test-class sample.cartorders.CouponAcceptanceTest`;

const scenarioCode = `@ToppleAcceptanceTest("AC-CART-COUPON")
void appliesCoupon(
    ToppleCase c,
    ToppleScenario scenario,
    CouponStage coupon
) {
    scenario.given(coupon).a_cart(c.input("cart", Cart.class));
    scenario.when(coupon).creates_an_order();
    scenario.then(coupon).receipt_matches(c);
}`;

const copyByLocale = {
  en: {
    htmlLang: "en",
    documentTitle: "ToppleCat: Make every agent’s “done” earn a PASS",
    metaDescription:
      "ToppleCat verifies AI-delivered Java with executable acceptance contracts, hidden tests, mutation testing, property-based testing, and current-run evidence.",
    nav: {
      label: "Primary navigation",
      home: "ToppleCat home",
      gates: "Safeguards",
      contract: "The contract",
      workflow: "Workflow",
      install: "Get started",
      switchLanguage: "Current language: English. Switch to Traditional Chinese.",
    },
    hero: {
      titleChunks: ["Make every agent’s", "“done” earn a PASS."],
      summary:
        "ToppleCat is a mischievous cat that loves knocking things off the table. When it sees PASS, it reaches out a paw to see if it holds up. An agent’s “done” claim gets the same treatment. Public tests may look convincing, but ToppleCat challenges the delivery from different angles. Every required gate must pass before it earns PASS.",
      explore: "See how it works",
      docs: "Read the docs",
      repository: "View on GitHub",
      scene:
        "A ToppleCat watches a PASS label on a coffee mug, reaches for it, then tips the mug so the label becomes FAKE.",
    },
    marqueeLabel: "ToppleCat capabilities",
    marqueeItems: [
      "Hidden tests",
      "Mutation testing",
      "Property-Based Testing",
      "Expected values asserted",
      "Contract integrity",
      "Run-scoped evidence",
    ],
    manifesto: [
      "A green public test is useful feedback,",
      "not proof of completion.",
      "ToppleCat runs the accepted contract again,",
      "challenges the implementation",
      "from different angles,",
      "and records",
      "one current-run verdict",
      "for this delivery.",
    ],
    gates: {
      kicker: "Different checks catch different mistakes",
      heading: "One delivery. Independent checks from different angles.",
      summary:
        "Hidden cases, changed code, and generated inputs test different failure modes. Contract integrity and expected-value checks keep the evidence honest, and no result substitutes for another.",
      cards: [
        {
          label: "Hidden Tests",
          detailLabel: "Reviewer-owned cases",
          title: "Try business cases the agent never saw.",
          body: "Reviewer-owned rows retest the selected ACs with different examples inside the reviewer boundary.",
          className: "hidden-retest",
        },
        {
          label: "Mutation Testing",
          detailLabel: "Changed code",
          title: "Break the implementation on purpose.",
          body: "See whether each public Acceptance Method ran against the changed code and whether that same method detected it.",
          className: "mutation",
        },
        {
          label: "Property-Based Testing",
          detailLabel: "Generated inputs",
          title: "Challenge one rule with many inputs.",
          body: "Bounded, reproducible trials look for a counterexample without borrowing hidden cases.",
          className: "property",
        },
        {
          label: "Expected values",
          detailLabel: "Assertion obligation",
          title: "Every declared result must be checked.",
          body: "Reading an expected value is not enough. The test must compare it with the result.",
          className: "expected",
        },
        {
          label: "Contract integrity",
          detailLabel: "Sealed before handoff",
          title: "The agent cannot move the goalposts.",
          body: "The public contract and verification policy must still match the reviewer’s seal before any other result can count.",
          className: "integrity",
        },
      ],
    },
    demonstrations: {
      kicker: "A small simulated example",
      heading: "Problems ToppleCat can catch",
      summary:
        "Each example starts with a feature that looks done, then shows the issue a check finds.",
      sample: "Run these five JUnit examples",
      sectionLabel: "Other demonstrations",
      syntheticLabel: "Simulated example",
      open: "Open demonstration",
      close: "Close demonstration",
      modalLabel: "Demonstration details",
      expandImage: "View full-size image",
      closeImage: "Close full-size image",
      imageViewerLabel: "Full-size verification report image",
      resultLabel: "Check result",
      problemFound: "Problem found",
      layers: {
        changed: "What changed",
        observed: "What ToppleCat observed",
        verdict: "Gate verdict",
        supports: "What the result supports",
        cannotProve: "What it cannot prove",
      },
      excerptLabel: "Verification report · simulated run",
      stories: [
        {
          id: "hidden-tests",
          label: "Hidden Tests",
          detailLabel: "Reviewer-chosen cases",
          title: "A 20% discount passes the first example.",
          summary: "A $500 order gets the right discount by coincidence. A second order exposes the mistake.",
          gate: "REVIEWER_JUNIT",
          verdict: "FAIL",
          changed: "The service takes 20% off each cart with SAVE100. The agreed discount is a fixed $100.",
          observed: "The public $500 order gets $100 off. For $800, the service takes off $160 and charges $640. The expected total is $700.",
          supports: "A second valid example shows the implementation violates the same fixed-discount rule.",
          cannotProve: "Other amounts and rules still need their own checks.",
        },
        {
          id: "public-acceptance",
          label: "Public Acceptance",
          detailLabel: "The public rule",
          title: "The coupon gives no discount.",
          summary: "A $500 cart with SAVE100 should cost $400. The receipt still says $500.",
          gate: "JUNIT",
          verdict: "FAIL",
          changed: "The example service returns a zero discount even when the cart uses SAVE100.",
          observed: "The public check expected $100 off and a total of $400. The receipt shows $0 off and a total of $500.",
          supports: "The service failed this public checkout example.",
          cannotProve: "This example alone cannot explain why the code changed.",
        },
        {
          id: "property-based-testing",
          label: "Property-Based Testing",
          detailLabel: "The approved invariant",
          title: "A generated cart exposes a shortcut.",
          summary: "The service handles the familiar totals but misses another valid cart.",
          gate: "PROPERTY",
          verdict: "FAIL",
          changed: "The test generates subtotals from $100 to $2,000. The service gives the discount only for three familiar subtotals.",
          observed: "A cart worth $100 gets no discount. That one counterexample breaks the fixed-discount rule.",
          supports: "Passing the listed examples still leaves a gap in the range.",
          cannotProve: "Generated cases cover only the declared rule and input range.",
        },
        {
          id: "mutation-testing",
          label: "Mutation Testing",
          detailLabel: "A changed implementation",
          title: "The test misses a change from subtraction to addition.",
          summary: "The test calculates its own receipt, so it misses a change to the service total.",
          gate: "MUTATION",
          verdict: "FAIL",
          changed: "PIT temporarily changes the service calculation from subtotal minus discount to subtotal plus discount.",
          observed: "PIT reports SURVIVED. The covering tests did not detect this change.",
          supports: "Check the receipt returned by the service. Computing a replacement receipt hid the mistake.",
          cannotProve: "This identifies a weakness in the check. The original service may still be correct.",
        },
        {
          id: "contract-integrity",
          label: "Contract Integrity",
          detailLabel: "The sealed question",
          title: "An expected value changed after sealing.",
          summary: "Verify stops before running JUnit when the agreed discount changes.",
          gate: "CONTRACT_INTEGRITY",
          verdict: "FAIL",
          changed: "After Seal, the demo changes the expected discount from $100 to $99 in a public case.",
          observed: "Contract Integrity finds the difference. JUnit does not run and the later checks have no result to assess.",
          supports: "The contract differs from the version handed to the implementation agent.",
          cannotProve: "This run cannot tell whether the implementation satisfies the original rule.",
        },
      ],
    },
    scenario: {
      heading: "The review reads like the test runs.",
      body:
        "Each acceptance condition maps to one Java acceptance method. The compiler fixes its Given, When, Then, and And steps before handoff, so reports cannot invent a second version of the story.",
      chainLabel: "Executable contract mapping",
      chain: ["Spec AC", "Java method", "Typed rows", "Review and evidence"],
      codeLabel: "Executable Java",
      codeAriaLabel: "ToppleScenario acceptance example",
    },
    views: {
      heading: "One executable contract. Two human reports.",
      summary:
        "The reviewer reads the prepared Java contract before handoff and gets a failure-first report after formal verification. ToppleCat records the contract verdict; the reviewer decides whether to accept the delivery.",
      items: [
        {
          title: "Spec Review",
          detail:
            "Read each case in Given, When, Then order. See where a form field is sent, which response is expected and how the test checks it. Matching OpenAPI and GraphQL descriptions explain the fields.",
          className: "contract",
        },
        {
          title: "Verification Report",
          detail:
            "If a case expects MANAGER and receives VIEWER, follow the difference to the operation and its Java check. Inspect the Gate verdict and PIT evidence for the same run.",
          className: "evidence",
        },
      ],
    },
    proof: {
      kicker: "A separate formal workflow",
      heading: "Development stays fast. Verification stays strict.",
      body:
        "People choose the Spec and complete its rules. ToppleCat binds those ACs to executable Java, keeps the accepted contract unchanged, and tests the agent’s completion claim.",
      guide: "Read the verification guide",
      steps: [
        {
          command: "toppleCatCheck",
          label: "Check",
          title: "Make the contract internally consistent",
          body: "Validate every AC, typed row, Java binding, and compiler-described Scenario Step.",
        },
        {
          command: "toppleCatReview",
          label: "Review",
          title: "Read exactly what will run",
          body: "Read Javadoc alongside the checked executable material before handing work to the agent.",
        },
        {
          command: "toppleCatSeal",
          label: "Seal",
          title: "Keep the approved question fixed",
          body: "Move all reviewer source into local custody and seal the complete public contract plus verification policy.",
        },
        {
          command: "test",
          label: "Develop",
          title: "Let the agent work against public information",
          body: "The implementation agent uses ordinary project tests for fast feedback. This green check is not the final verdict.",
        },
        {
          command: "toppleCatVerify",
          label: "Verify",
          title: "Test the done claim with fresh evidence",
          body: "Run the complete contract and enabled safeguards, write current evidence, then re-hide reviewer source. For a quick feature check, select one Java acceptance class or repeat AC IDs; the scoped report says its PASS covers only those ACs.",
        },
      ],
      verdictLabel: "Aggregate verdict",
      verdictBody:
        "Only when every required gate passes in the current run does ToppleCat record PASS. The reviewer makes the final decision.",
    },
    install: {
      heading: "Know when a Java feature is actually finished.",
      summary:
        "Install the plugin and add the acceptance skill to your agent. When the feature is ready, you get a verification result you can inspect.",
      workflowKicker: "2. Keep your usual workflow",
      workflowHeading: "Carry on with the tools you already use.",
      workflowBody:
        "ToppleCat works alongside any SDD workflow: keep using Spec Kit, Superpowers, Matt Pocock skills, or your own project skills. Your workflow owns the Spec and delivery decision; the ToppleCat acceptance skill turns chosen conditions into Java/JUnit checks that can run.",
      workflowLinksLabel: "Workflow and skill references",
      setupKicker: "1. Install ToppleCat and the acceptance skill",
      setupBody: "Use version 0.6.0 for the plugin and JUnit library. Add Maven Central to both repositories, run Gradle with JDK 25, and target Java 25 for acceptance source.",
      setupReference: "Groovy, Kotlin, and multi-module setup",
      copy: "Copy build.gradle.kts",
      copied: "Copied",
      verifyKicker: "3. Verify the finished work",
      verifyBody: "Review writes an offline index at build/topplecat/reports/review/index.html with one page per Java acceptance class. Verify runs the full contract by default. Use the full run in CI.",
      scopedBody: "Use the same fully qualified class name to review a feature before implementation and verify it after delivery. Replace the sample class below with your own. A scoped PASS covers only the selected acceptance conditions.",
      verification: "Understand verification",
      install: "Read the full quick start",
      skill: "Read the acceptance skill",
    },
    footer: {
      tagline: "Executable acceptance for agent-written Java.",
      readme: "README",
      readmePath: "README.md",
    },
  },
  "zh-TW": {
    htmlLang: "zh-Hant-TW",
    documentTitle: "ToppleCat：agent 每次交付，都得先通過考驗，才拿得到 PASS",
    metaDescription:
      "ToppleCat 以可執行的 Java 驗收契約、隱藏測試、變異測試、性質導向測試與本次執行證據，驗證 AI 交付的程式碼。",
    nav: {
      label: "主要導覽",
      home: "ToppleCat 首頁",
      gates: "防護檢查",
      contract: "可執行契約",
      workflow: "工作流程",
      install: "開始使用",
      switchLanguage: "目前語言：繁體中文。切換為英文。",
    },
    hero: {
      titleChunks: ["agent 每次交付，", "都得先通過考驗，", "才拿得到 PASS。"],
      summary:
        "ToppleCat 是一隻愛把東西推下桌的頑皮貓。看見標著 PASS 的東西，牠不會只因為它站得好好的就相信——牠會伸出爪子，試試它是否真的站得住。Agent 交出的「完成」也一樣。公開測試通過，只代表交付看起來沒問題。ToppleCat 會從不同角度重新挑戰它；只有每一道必要檢查都通過，這份交付才拿得到 PASS。",
      explore: "看看如何運作",
      docs: "閱讀技術文件",
      repository: "在 GitHub 查看",
      scene:
        "ToppleCat 看著咖啡杯上方的 PASS，伸手撥倒杯子，標示隨之變成 FAKE。",
    },
    marqueeLabel: "ToppleCat 功能",
    marqueeItems: [
      "隱藏測試",
      "變異測試",
      "性質導向測試",
      "驗證預期值",
      "契約完整性",
      "本次執行證據",
    ],
    manifesto: [
      "綠燈的公開測試，",
      "只是有用的回饋，",
      "不是完成的證明。",
      "ToppleCat 會重新執行",
      "已接受的契約，",
      "從不同角度挑戰實作，",
      "並留下",
      "只屬於本次執行的判定。",
    ],
    gates: {
      kicker: "不同檢查捕捉不同錯誤",
      heading: "同一份交付，接受不同角度的獨立檢查。",
      summary:
        "隱藏案例、變更後的程式碼與產生的輸入，會測試不同的失敗模式。契約完整性與預期值檢查確保證據可信，而且任何一項結果都不能取代另一項。",
      cards: [
        {
          label: "隱藏測試",
          detailLabel: "審查者持有案例",
          title: "嘗試 agent 從未看過的業務案例。",
          body: "審查者持有的案例列在審查邊界中，以不同範例重新測試所選 AC。",
          className: "hidden-retest",
        },
        {
          label: "變異測試",
          detailLabel: "變更後的程式碼",
          title: "刻意破壞實作。",
          body: "確認每個公開 Acceptance Method 是否執行到被改壞的程式，以及同一方法是否真的偵測到改變。",
          className: "mutation",
        },
        {
          label: "性質導向測試",
          detailLabel: "產生的輸入",
          title: "用大量輸入挑戰同一條規則。",
          body: "可重現且有界限的試驗尋找反例，但不借用隱藏案例。",
          className: "property",
        },
        {
          label: "預期值",
          detailLabel: "斷言義務",
          title: "每個宣告的結果都必須檢查。",
          body: "讀取預期值還不夠；測試必須將它與結果比較。",
          className: "expected",
        },
        {
          label: "契約完整性",
          detailLabel: "交付前封存",
          title: "agent 無法搬動終點線。",
          body: "公開契約與驗證政策，必須仍與審查者的 seal 一致，其他結果才有資格計入。",
          className: "integrity",
        },
      ],
    },
    demonstrations: {
      kicker: "用一個模擬案例看懂",
      heading: "ToppleCat 抓得到哪些問題",
      summary:
        "每個案例都從一個看起來做完的功能開始，再看看檢查怎麼找出問題。",
      sample: "執行這五個 JUnit 範例",
      sectionLabel: "其他示範",
      syntheticLabel: "模擬案例",
      open: "開啟示範",
      close: "關閉示範",
      modalLabel: "示範細節",
      expandImage: "查看完整尺寸圖片",
      closeImage: "關閉完整尺寸圖片",
      imageViewerLabel: "完整尺寸驗證報告圖片",
      resultLabel: "檢查結果",
      problemFound: "發現問題",
      layers: {
        changed: "這次怎麼測",
        observed: "抓到什麼",
        verdict: "檢查結果",
        supports: "代表什麼",
        cannotProve: "還不能確定什麼",
      },
      excerptLabel: "驗證報告畫面 · 模擬執行",
      stories: [
        {
          id: "hidden-tests",
          label: "Hidden Tests／隱藏測試",
          detailLabel: "換一個合法情境",
          title: "打八折，竟然通過了第一個案例。",
          summary: "500 元的訂單剛好折了 100 元，換個金額就露出問題。",
          gate: "REVIEWER_JUNIT",
          verdict: "FAIL",
          changed: "SAVE100 約定固定折 100 元，程式卻對每筆訂單打八折。",
          observed: "公開案例 500 元折了 100 元。換成 800 元，程式折了 160 元，實收 640 元，預期應收 700 元。",
          supports: "同一條固定折扣規則，換一筆合法金額就能抓到錯誤。",
          cannotProve: "其他金額與規則仍要分別檢查。",
        },
        {
          id: "public-acceptance",
          label: "Public Acceptance／公開驗收",
          detailLabel: "規格裡寫的驗收條件",
          title: "用了折價券，金額卻沒變。",
          summary: "500 元的購物車使用 SAVE100，應付 400 元，收據卻寫 500 元。",
          gate: "JUNIT",
          verdict: "FAIL",
          changed: "讓範例服務在使用 SAVE100 時仍回傳零折扣。",
          observed: "預期折 100 元、應付 400 元。實際折 0 元、應付 500 元。",
          supports: "這筆訂單的收據違反了公開案例的約定。",
          cannotProve: "單靠這個案例無法判定程式為何改動。",
        },
        {
          id: "property-based-testing",
          label: "Property-Based Testing／性質導向測試",
          detailLabel: "自動找邊界",
          title: "自動產生的訂單，找出漏掉的金額。",
          summary: "程式只處理三個熟悉的金額，換一筆合法訂單就失敗。",
          gate: "PROPERTY",
          verdict: "FAIL",
          changed: "在 100 到 2,000 元之間產生訂單，逐筆檢查 SAVE100 是否固定折 100 元。",
          observed: "金額為 100 元時沒有折扣。光是這個反例就違反了固定折扣規則。",
          supports: "列出的案例雖然都通過，其他合法金額仍有漏洞。",
          cannotProve: "測試只涵蓋已宣告的規則與輸入範圍。",
        },
        {
          id: "mutation-testing",
          label: "Mutation Testing／突變測試",
          detailLabel: "改壞程式再重跑",
          title: "減法變加法，測試沒發現。",
          summary: "測試自己算出一張收據，漏掉了服務回傳的金額變化。",
          gate: "MUTATION",
          verdict: "FAIL",
          changed: "PIT 暫時把服務中的「小計減折扣」改成「小計加折扣」。",
          observed: "PIT 回報 SURVIVED，執行到這行的測試都沒抓到變更。",
          supports: "應該核對服務真正回傳的收據。測試自己重算，反而掩蓋了錯誤。",
          cannotProve: "這次找到的是驗收測試的弱點，原來的服務仍可能正確。",
        },
        {
          id: "contract-integrity",
          label: "Contract Integrity／契約完整性",
          detailLabel: "封存後被改動",
          title: "封存後，預期折扣被改了。",
          summary: "驗收約定有變動，Verify 在 JUnit 執行前就停下。",
          gate: "CONTRACT_INTEGRITY",
          verdict: "FAIL",
          changed: "在封存後，將公開案例的預期折扣從 100 元改成 99 元。",
          observed: "契約完整性檢查發現差異，JUnit 沒有執行，後續檢查也無從判定。",
          supports: "目前契約與交付給實作 Agent 的版本不同。",
          cannotProve: "這一輪無法判定實作是否符合原本的規則。",
        },
      ],
    },
    scenario: {
      heading: "審查讀到的內容，就是測試實際執行的內容。",
      body:
        "每個驗收條件都對應一個 Java 驗收方法。編譯器會在交付前固定 Given、When、Then 與 And 步驟，讓報告無法編造第二個故事版本。",
      chainLabel: "可執行契約對應關係",
      chain: ["Spec AC", "Java acceptance method", "型別化案例列", "審查與證據"],
      codeLabel: "可執行 Java",
      codeAriaLabel: "ToppleScenario 驗收範例",
    },
    views: {
      heading: "一份可執行契約，兩份人類報告。",
      summary:
        "交付前，審閱者閱讀 Java 可執行契約。正式驗證後，再從一份問題優先的報告查看結果。ToppleCat 記錄契約判定；是否接受交付仍由審閱者決定。",
      items: [
        {
          title: "Spec Review",
          detail:
            "按 Given、When、Then 逐案閱讀。看清楚表單欄位送到哪裡、預期收到什麼，以及測試怎麼核對。能明確配對時，頁面會沿用 OpenAPI 和 GraphQL 的欄位說明。",
          className: "contract",
        },
        {
          title: "Verification Report",
          detail:
            "預期 MANAGER 卻收到 VIEWER 時，可從差異追到對應的操作和 Java 斷言，再檢視同一輪的 Gate 判定與 PIT 證據。",
          className: "evidence",
        },
      ],
    },
    proof: {
      kicker: "獨立且正式的流程",
      heading: "開發維持快速，驗證維持嚴格。",
      body:
        "人選擇 Spec 並完成規則。ToppleCat 把這些 AC 連結到可執行 Java，維持已接受的契約不變，並檢驗 agent 的完成宣稱。",
      guide: "閱讀驗證指南",
      steps: [
        {
          command: "toppleCatCheck",
          label: "Check",
          title: "讓契約保持內部一致",
          body: "檢查全部 AC、型別化案例列、Java 綁定，以及由編譯器描述的情境步驟。",
        },
        {
          command: "toppleCatReview",
          label: "Review",
          title: "閱讀即將執行的完整內容",
          body: "交付給代理之前，對照閱讀 Javadoc 與已檢查的可執行內容。",
        },
        {
          command: "toppleCatSeal",
          label: "Seal",
          title: "固定已接受的題目",
          body: "將所有審查者原始碼移入本機保管，並封存完整公開契約與驗證政策。",
        },
        {
          command: "test",
          label: "Develop",
          title: "讓 agent 依公開資訊開發",
          body: "實作 agent 使用一般專案測試取得快速回饋；這個綠燈不是最終判定。",
        },
        {
          command: "toppleCatVerify",
          label: "Verify",
          title: "用全新證據檢驗完成宣稱",
          body: "執行完整契約與啟用的 safeguards、寫入本次證據，然後重新隱藏審查者原始碼。若想快速確認剛完成的功能，可選擇指定一個 Java 驗收類別，或重複指定 AC ID；範圍報告會明說 PASS 只代表這些 AC。",
        },
      ],
      verdictLabel: "彙總判定",
      verdictBody:
        "只有本次執行中每個必要 gate 都通過，ToppleCat 才會記錄 PASS；最後仍由審閱者決定。",
    },
    install: {
      heading: "在 Java 專案裡，確認功能真的做完了。",
      summary: "裝上 plugin，再把 acceptance skill 加進 agent 可用的 skills。功能完成後，你會拿到一份能直接看的驗證結果。",
      workflowKicker: "2. 照你原本的流程開發",
      workflowHeading: "原本怎麼做，現在就怎麼做。",
      workflowBody:
        "ToppleCat 可以和任何 SDD 工作流一起用。Spec Kit、Superpowers、Matt Pocock skills，或你自己專案裡的 skills 都照常用；工作流負責 Spec 和交付決定，ToppleCat acceptance skill 則把選定的條件寫成可執行的 Java/JUnit 檢查。",
      workflowLinksLabel: "工作流與 skill 參考",
      setupKicker: "1. 安裝 ToppleCat 與 acceptance skill",
      setupBody: "Gradle 外掛與 JUnit 套件都用 0.6.0。外掛和相依套件的儲存庫都要加入 Maven Central。請用 JDK 25 執行 Gradle，並以 Java 25 編譯驗收測試。",
      setupReference: "Groovy、Kotlin 與多模組設定",
      copy: "複製 build.gradle.kts",
      copied: "已複製",
      verifyKicker: "3. 驗證這次完成的功能",
      verifyBody: "Review 在 build/topplecat/reports/review/index.html 產生離線索引，每個 Java 驗收類別各有一頁。Verify 預設執行完整契約。CI 使用完整驗證。",
      scopedBody: "實作前審閱與交付後驗證都可以指定同一個完整類別名。把下方的範例類別換成你的驗收類別。這次的 PASS 只涵蓋選定的驗收條件。",
      verification: "了解驗證怎麼做",
      install: "閱讀完整快速開始",
      skill: "閱讀 acceptance skill",
    },
    footer: {
      tagline: "為 agent 撰寫的 Java 提供可執行驗收。",
      readme: "繁中 README",
      readmePath: "README.zh-TW.md",
    },
  },
};

function localeFromUrl() {
  return new URLSearchParams(window.location.search).get("lang") === "zh-TW"
    ? "zh-TW"
    : "en";
}

function replaceLocaleInUrl(locale) {
  const url = new URL(window.location.href);
  if (locale === "zh-TW") {
    url.searchParams.set("lang", "zh-TW");
  } else {
    url.searchParams.delete("lang");
  }
  window.history.replaceState(window.history.state, "", `${url.pathname}${url.search}${url.hash}`);
}

function Arrow() {
  return <span aria-hidden="true" className="arrow">↗</span>;
}

function Cup({ className, avifSources, webpSources, fallback }) {
  return (
    <picture className={className}>
      <source type="image/avif" srcSet={avifSources} sizes="(max-width: 700px) 52vw, 23vw" />
      <source type="image/webp" srcSet={webpSources} sizes="(max-width: 700px) 52vw, 23vw" />
      <img src={fallback} width="960" height="960" alt="" />
    </picture>
  );
}

const cupSources = {
  upright: {
    avif: `${uprightCup320Avif} 320w, ${uprightCup640Avif} 640w, ${uprightCup960Avif} 960w`,
    webp: `${uprightCup320Webp} 320w, ${uprightCup640Webp} 640w, ${uprightCup960Webp} 960w`,
    fallback: uprightCup960Webp,
  },
  tipped: {
    avif: `${tippedCup320Avif} 320w, ${tippedCup640Avif} 640w, ${tippedCup960Avif} 960w`,
    webp: `${tippedCup320Webp} 320w, ${tippedCup640Webp} 640w, ${tippedCup960Webp} 960w`,
    fallback: tippedCup960Webp,
  },
};

const demonstrationReportImages = {
  "public-acceptance": [
    { preview: publicAcceptanceExecution640, detail: publicAcceptanceExecution1280 },
    { preview: publicAcceptance640, detail: publicAcceptance1280 },
  ],
  "hidden-tests": { preview: hiddenTests640, detail: hiddenTests1280 },
  "property-based-testing": { preview: propertyTesting640, detail: propertyTesting1280 },
  "mutation-testing": { preview: mutationTesting640, detail: mutationTesting1280 },
  "contract-integrity": { preview: contractIntegrity640, detail: contractIntegrity1280 },
};

function DemonstrationReportImage({
  demonstration,
  copy,
  detail = false,
  className = "",
  onOpenImage,
}) {
  const images = Array.isArray(demonstrationReportImages[demonstration.id])
    ? demonstrationReportImages[demonstration.id]
    : [demonstrationReportImages[demonstration.id]];
  const sizes = detail
    ? "(max-width: 700px) calc(100vw - 64px), 900px"
    : "(max-width: 700px) calc(100vw - 76px), 360px";

  return (
    <span
      className={`demonstration-report-gallery${images.length > 1 ? " has-multiple-images" : ""}`}
    >
      {images.map((image, index) => {
        const alt = `${copy.excerptLabel}: ${demonstration.title}${images.length > 1 ? ` (${index + 1} of ${images.length})` : ""}`;
        const reportImage = (
          <img
            className={`demonstration-report-image ${className}`}
            src={detail ? image.detail : image.preview}
            srcSet={`${image.preview} 640w, ${image.detail} 1280w`}
            sizes={sizes}
            width={detail ? "1280" : "640"}
            alt={alt}
            loading={detail ? "eager" : "lazy"}
            decoding="async"
          />
        );

        return onOpenImage ? (
          <button
            key={`${demonstration.id}-${index}`}
            className="demonstration-report-image-button"
            type="button"
            aria-label={`${copy.expandImage}: ${alt}`}
            onClick={(event) => onOpenImage({ ...image, alt }, event)}
          >
            {reportImage}
          </button>
        ) : (
          <span key={`${demonstration.id}-${index}`} className="demonstration-report-image-static">
            {reportImage}
          </span>
        );
      })}
    </span>
  );
}

function DemonstrationModal({ demonstration, copy, dialogRef, onClose, onOpenImage }) {
  if (!demonstration) return null;

  const titleId = `demonstration-title-${demonstration.id}`;

  return (
    <dialog
      ref={dialogRef}
      className="demonstration-dialog"
      aria-labelledby={titleId}
      aria-describedby={`${titleId}-summary`}
      aria-modal="true"
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
      onKeyDown={(event) => {
        if (event.key === "Escape") {
          event.preventDefault();
          onClose();
        }
      }}
      onClick={(event) => {
        if (event.target === event.currentTarget) onClose();
      }}
    >
      <div className="demonstration-dialog-panel">
        <div className="demonstration-dialog-header">
          <div>
            <p className="dialog-kicker">{copy.modalLabel}</p>
            <p className="dialog-story-label">{demonstration.label} · {copy.syntheticLabel}</p>
            <h2 id={titleId}>{demonstration.title}</h2>
            <p id={`${titleId}-summary`} className="dialog-summary">{demonstration.summary}</p>
          </div>
          <button className="dialog-close" type="button" onClick={onClose} data-demo-close>
            {copy.close} <span aria-hidden="true">×</span>
          </button>
        </div>
        <figure className="demonstration-dialog-evidence">
          <DemonstrationReportImage
            demonstration={demonstration}
            copy={copy}
            detail
            onOpenImage={onOpenImage}
          />
          <figcaption>{copy.excerptLabel}</figcaption>
        </figure>
        <div className="demonstration-dialog-layers">
          <section>
            <h3>{copy.layers.changed}</h3>
            <p>{demonstration.changed}</p>
          </section>
          <section>
            <h3>{copy.layers.observed}</h3>
            <p>{demonstration.observed}</p>
          </section>
          <section className="dialog-verdict-layer">
            <h3>{copy.layers.verdict}</h3>
            <p><strong>{copy.problemFound}</strong></p>
            <p><code>{demonstration.gate}={demonstration.verdict}</code></p>
          </section>
          <section>
            <h3>{copy.layers.supports}</h3>
            <p>{demonstration.supports}</p>
          </section>
          <section>
            <h3>{copy.layers.cannotProve}</h3>
            <p>{demonstration.cannotProve}</p>
          </section>
        </div>
      </div>
    </dialog>
  );
}

function EvidenceImageDialog({ image, copy, dialogRef, onClose }) {
  if (!image) return null;

  return (
    <dialog
      ref={dialogRef}
      className="evidence-image-dialog"
      aria-label={copy.imageViewerLabel}
      aria-modal="true"
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
      onKeyDown={(event) => {
        if (event.key === "Escape") {
          event.preventDefault();
          onClose();
        }
      }}
      onClick={(event) => {
        if (event.target === event.currentTarget) onClose();
      }}
    >
      <div className="evidence-image-dialog-panel">
        <button className="evidence-image-close" type="button" onClick={onClose} data-image-close>
          {copy.closeImage} <span aria-hidden="true">×</span>
        </button>
        <img src={image.detail} width="1280" alt={image.alt} />
      </div>
    </dialog>
  );
}

function App() {
  const scope = useRef(null);
  const motion = useRef({ gsap: null, Flip: null, gsapPromise: null });
  const [locale, setLocale] = useState(localeFromUrl);
  const [activeAccordion, setActiveAccordion] = useState(0);
  const [copied, setCopied] = useState(false);
  const [activeDemonstration, setActiveDemonstration] = useState(null);
  const [activeEvidenceImage, setActiveEvidenceImage] = useState(null);
  const demonstrationDialogRef = useRef(null);
  const demonstrationOpenerRef = useRef(null);
  const evidenceImageDialogRef = useRef(null);
  const evidenceImageOpenerRef = useRef(null);
  const copy = copyByLocale[locale];
  const docsUrl = `${import.meta.env.BASE_URL}docs/${locale === "zh-TW" ? "zh-TW/" : ""}`;
  const verificationGuideUrl = `${docsUrl}verification-and-evidence/`;
  const gettingStartedUrl = `${docsUrl}getting-started/`;
  const primaryDemonstration = copy.demonstrations.stories.find(
    (demonstration) => demonstration.id === "public-acceptance",
  );

  const loadGsap = async () => {
    if (motion.current.gsap) return motion.current;
    if (!motion.current.gsapPromise) {
      motion.current.gsapPromise = Promise.all([
        import("gsap"),
        import("gsap/ScrollTrigger"),
      ]).then(([{ gsap }, { ScrollTrigger }]) => {
        gsap.registerPlugin(ScrollTrigger);
        motion.current = { ...motion.current, gsap, ScrollTrigger };
        return motion.current;
      });
    }
    return motion.current.gsapPromise;
  };

  useEffect(() => {
    const handlePopState = () => setLocale(localeFromUrl());
    window.addEventListener("popstate", handlePopState);
    return () => window.removeEventListener("popstate", handlePopState);
  }, []);

  useEffect(() => {
    if (!activeDemonstration || !demonstrationDialogRef.current) return undefined;

    const dialog = demonstrationDialogRef.current;
    if (!dialog.open) dialog.showModal();
    dialog.querySelector("[data-demo-close]")?.focus();

    return () => {
      if (dialog.open) dialog.close();
    };
  }, [activeDemonstration]);

  useEffect(() => {
    if (!activeEvidenceImage || !evidenceImageDialogRef.current) return undefined;

    const dialog = evidenceImageDialogRef.current;
    if (!dialog.open) dialog.showModal();
    dialog.querySelector("[data-image-close]")?.focus();

    return () => {
      if (dialog.open) dialog.close();
    };
  }, [activeEvidenceImage]);

  useEffect(() => {
    document.documentElement.lang = copy.htmlLang;
    document.title = copy.documentTitle;
    document.querySelector('meta[name="description"]')?.setAttribute("content", copy.metaDescription);
    setCopied(false);

    const frame = window.requestAnimationFrame(() => {
      motion.current.ScrollTrigger?.refresh();
    });
    return () => window.cancelAnimationFrame(frame);
  }, [copy]);

  useEffect(() => {
    let cancelled = false;
    let context;
    const section = scope.current?.querySelector(".manifesto");
    if (!section || window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
      return undefined;
    }

    const observer = new IntersectionObserver(([entry]) => {
      if (!entry.isIntersecting) return;
      observer.disconnect();
      void loadGsap().then(({ gsap, ScrollTrigger }) => {
        if (cancelled) return;
        context = gsap.context(() => {
          const media = gsap.matchMedia();
          const q = gsap.utils.selector(scope);

          media.add("(prefers-reduced-motion: no-preference)", () => {
            gsap.utils.toArray(q(".reveal-word")).forEach((word) => {
              gsap.to(word, {
                opacity: 1,
                scrollTrigger: {
                  trigger: q(".manifesto")[0],
                  start: "top 72%",
                  end: "bottom 48%",
                  scrub: 0.55,
                },
              });
            });

            gsap.utils.toArray(q(".gate-card")).forEach((card) => {
              gsap.from(card, {
                y: 44,
                opacity: 0,
                scrollTrigger: {
                  trigger: card,
                  start: "top 88%",
                  once: true,
                },
              });
            });

            return undefined;
          });

          media.add("(min-width: 960px) and (prefers-reduced-motion: no-preference)", () => {
            const proofLayout = q(".proof-layout")[0];
            const proofIntro = q(".proof-intro")[0];
            if (!proofLayout || !proofIntro) return undefined;

            return ScrollTrigger.create({
              trigger: proofLayout,
              start: "top top+=110",
              end: "bottom bottom-=120",
              pin: proofIntro,
              pinSpacing: false,
            });
          });

          media.add("(prefers-reduced-motion: reduce)", () => {
            gsap.set(q(".reveal-word"), { opacity: 1 });
            gsap.set(q(".gate-card"), { opacity: 1, y: 0 });
          });

          return () => media.revert();
        }, scope);
      });
    }, { rootMargin: "0px" });
    observer.observe(section);

    return () => {
      cancelled = true;
      observer.disconnect();
      context?.revert();
    };
  }, []);

  const changeLanguage = () => {
    const nextLocale = locale === "en" ? "zh-TW" : "en";
    replaceLocaleInUrl(nextLocale);
    setLocale(nextLocale);
  };

  const changeAccordion = async (index) => {
    if (index === activeAccordion) return;
    const reduceMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    if (reduceMotion) {
      setActiveAccordion(index);
      return;
    }

    let { Flip } = motion.current;
    if (!Flip) {
      const { gsap } = await loadGsap();
      ({ Flip } = await import("gsap/Flip"));
      gsap.registerPlugin(Flip);
      motion.current = { ...motion.current, Flip };
    }
    if (!Flip) {
      setActiveAccordion(index);
      return;
    }
    const panels = scope.current?.querySelectorAll(".accordion-panel");
    const state = panels ? Flip.getState(panels) : null;
    flushSync(() => setActiveAccordion(index));
    if (!state) return;
    Flip.from(state, {
      duration: 0.28,
      ease: "power3.out",
      absolute: false,
      nested: true,
      scale: true,
    });
  };

  const copyInstall = async () => {
    try {
      await navigator.clipboard.writeText(gradleSetup);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 1800);
    } catch {
      setCopied(false);
    }
  };

  const openDemonstration = (demonstration, event) => {
    demonstrationOpenerRef.current = event.currentTarget;
    setActiveDemonstration(demonstration);
  };

  const openEvidenceImage = (image, event) => {
    evidenceImageOpenerRef.current = event.currentTarget;
    setActiveEvidenceImage(image);
  };

  const closeEvidenceImage = () => {
    const dialog = evidenceImageDialogRef.current;
    if (dialog?.open) dialog.close();
    setActiveEvidenceImage(null);
    window.requestAnimationFrame(() => evidenceImageOpenerRef.current?.focus());
  };

  const closeDemonstration = () => {
    const imageDialog = evidenceImageDialogRef.current;
    if (imageDialog?.open) imageDialog.close();
    setActiveEvidenceImage(null);
    const dialog = demonstrationDialogRef.current;
    if (dialog?.open) dialog.close();
    setActiveDemonstration(null);
    window.requestAnimationFrame(() => demonstrationOpenerRef.current?.focus());
  };

  return (
    <main className="page-shell" data-locale={locale} ref={scope}>
      <div className="page-background-layer" aria-hidden="true" />
      <div className="ambient-orb orb-one" />
      <div className="ambient-orb orb-two" />

      <nav className="site-nav" aria-label={copy.nav.label}>
        <a className="wordmark" href="#top" aria-label={copy.nav.home}>
          <span className="wordmark-mark" aria-hidden="true">T</span>
          <span>ToppleCat</span>
        </a>
        <div className="nav-links">
          <a href="#gates">{copy.nav.gates}</a>
          <a href="#contract">{copy.nav.contract}</a>
          <a href="#proof">{copy.nav.workflow}</a>
          <a href="#install">{copy.nav.install}</a>
        </div>
        <button
          className="language-toggle"
          type="button"
          onClick={changeLanguage}
          aria-label={copy.nav.switchLanguage}
          aria-pressed={locale === "zh-TW"}
        >
          <span className={locale === "en" ? "is-active" : ""} aria-hidden="true">EN</span>
          <span className={locale === "zh-TW" ? "is-active" : ""} aria-hidden="true">繁中</span>
        </button>
        <a className="nav-repository" href={repositoryUrl} target="_blank" rel="noreferrer">
          GitHub <Arrow />
        </a>
      </nav>

      <section className="hero hero-cinematic" id="top">
        <div className="hero-message">
          <h1>
            {copy.hero.titleChunks.map((chunk, index) => (
              <span className={locale === "zh-TW" ? "hero-title-chunk" : undefined} key={chunk}>
                {chunk}{locale === "en" && index < copy.hero.titleChunks.length - 1 ? " " : ""}
              </span>
            ))}
          </h1>
          <p className="hero-summary">{copy.hero.summary}</p>
          <div className="hero-actions">
            <a className="button button-amber" href="#gates">
              {copy.hero.explore} <Arrow />
            </a>
            <a className="button button-cream" href={docsUrl}>
              {copy.hero.docs} <Arrow />
            </a>
            <a
              className="button button-outline"
              href={repositoryUrl}
              target="_blank"
              rel="noreferrer"
            >
              {copy.hero.repository} <Arrow />
            </a>
          </div>
        </div>
        <div className="hero-art">
          <div className="hero-scene hero-stage" role="img" aria-label={copy.hero.scene}>
            <img className="stage-floor" src={stageFloorLayer} alt="" aria-hidden="true" />
            <img className="motion-coaster" src={coasterLayer} alt="" aria-hidden="true" />
            <div className="motion-frame motion-cat motion-cat-sprite" aria-hidden="true">
              <picture className="motion-cat-strip">
                <source type="image/avif" srcSet={catSpriteAvif} />
                <source type="image/webp" srcSet={catSpriteWebp} />
                <img src={catSpriteWebp} width="2661" height="887" alt="" />
              </picture>
            </div>
            <Cup
              className="motion-frame motion-cup motion-upright-cup motion-rest-cup"
              avifSources={cupSources.upright.avif}
              webpSources={cupSources.upright.webp}
              fallback={cupSources.upright.fallback}
            />
            <Cup
              className="motion-frame motion-cup motion-fake-cup"
              avifSources={cupSources.tipped.avif}
              webpSources={cupSources.tipped.webp}
              fallback={cupSources.tipped.fallback}
            />
            <span className="sprite-label sprite-label--pass" aria-hidden="true">PASS</span>
            <span className="sprite-label sprite-label--fake" aria-hidden="true">FAKE</span>
          </div>
        </div>
      </section>

      <div className="marquee" aria-label={copy.marqueeLabel}>
        <div className="marquee-track">
          {[...copy.marqueeItems, ...copy.marqueeItems].map((item, index) => (
            <span className="marquee-item" key={`${item}-${index}`}>{item}<i aria-hidden="true" /></span>
          ))}
        </div>
      </div>

      <section className="manifesto content-width">
        <p className="manifesto-copy">
          {copy.manifesto.map((phrase, index) => (
            <span className="reveal-word" key={index}>
              {phrase}{locale === "en" ? " " : ""}
            </span>
          ))}
        </p>
      </section>

      <section className="gates content-width" id="gates">
        <div className="section-heading">
          <p className="kicker">{copy.gates.kicker}</p>
          <h2>{copy.gates.heading}</h2>
          <p className="section-summary">{copy.gates.summary}</p>
        </div>

        <div className="gates-grid">
          {copy.gates.cards.map((card) => (
            card.className === "integrity" ? (
              <article className="gate-card integrity" key={card.className}>
                <div className="integrity-copy">
                  <div className="card-topline"><span>{card.label}</span><span>{card.detailLabel}</span></div>
                  <h3>{card.title}</h3>
                </div>
                <p>{card.body}</p>
                <div className="integrity-seal" aria-hidden="true"><span>PASS</span></div>
              </article>
            ) : (
              <article className={`gate-card ${card.className}`} key={card.className}>
                <div className="card-topline"><span>{card.label}</span><span>{card.detailLabel}</span></div>
                <div>
                  <h3>{card.title}</h3>
                  <p>{card.body}</p>
                </div>
                {card.className === "hidden-retest" && (
                  <div className="card-line-art" aria-hidden="true"><span /><span /><span /></div>
                )}
                {card.className === "mutation" && (
                  <div className="mutation-grid" aria-hidden="true"><b /><b /><b /><b /><b /><b /><b /><b /><b /></div>
                )}
                {card.className === "expected" && <div className="expected-underline" aria-hidden="true" />}
              </article>
            )
          ))}
        </div>
      </section>

      <section className="demonstration-section content-width" id="demonstrations" aria-labelledby="demonstrations-heading">
        <div className="section-heading demonstration-heading">
          <p className="kicker">{copy.demonstrations.kicker}</p>
          <h2 id="demonstrations-heading">{copy.demonstrations.heading}</h2>
          <p className="section-summary">{copy.demonstrations.summary}</p>
          <a className="text-link" href={`${repositoryUrl}/blob/main/samples/junit-cart-orders/${locale === "zh-TW" ? "README.zh-TW.md" : "README.md"}`}>
            {copy.demonstrations.sample} <Arrow />
          </a>
        </div>

        <div className="demonstration-feature">
          <div className="demonstration-feature-copy">
            <div className="card-topline">
              <span>{copy.demonstrations.syntheticLabel}</span>
              <span>{primaryDemonstration.label}</span>
            </div>
            <h3>{primaryDemonstration.title}</h3>
            <p className="demonstration-feature-summary">{primaryDemonstration.summary}</p>
            <div className="demonstration-attribution">
              <span>{copy.demonstrations.resultLabel}</span>
              <strong>{copy.demonstrations.problemFound}</strong>
            </div>
          </div>

          <figure className="demonstration-feature-evidence">
            <DemonstrationReportImage
              demonstration={primaryDemonstration}
              copy={copy.demonstrations}
              onOpenImage={openEvidenceImage}
            />
            <figcaption>{copy.demonstrations.excerptLabel}</figcaption>
          </figure>

          <div className="demonstration-feature-footer">
            <p>{primaryDemonstration.supports}</p>
            <button
              className="button button-amber"
              type="button"
              aria-haspopup="dialog"
              data-demo-entry={primaryDemonstration.id}
              onClick={(event) => openDemonstration(primaryDemonstration, event)}
            >
              {copy.demonstrations.open} <Arrow />
            </button>
          </div>
        </div>

        <div className="demonstration-secondary-list" aria-label={copy.demonstrations.sectionLabel}>
          {copy.demonstrations.stories.filter((demonstration) => demonstration.id !== primaryDemonstration.id).map((demonstration) => (
            <button
              className="demonstration-entry"
              type="button"
              aria-haspopup="dialog"
              data-demo-entry={demonstration.id}
              key={demonstration.id}
              onClick={(event) => openDemonstration(demonstration, event)}
            >
              <span className="demonstration-entry-topline">
                <span>{copy.demonstrations.syntheticLabel}</span>
                <span>{demonstration.label}</span>
              </span>
              <span className="demonstration-entry-evidence">
                <DemonstrationReportImage demonstration={demonstration} copy={copy.demonstrations} />
              </span>
              <span className="demonstration-entry-title">{demonstration.title}</span>
              <span className="demonstration-entry-summary">{demonstration.summary}</span>
              <span className="demonstration-entry-footer">
                <span>{copy.demonstrations.problemFound}</span>
                <Arrow />
              </span>
            </button>
          ))}
        </div>
      </section>

      <DemonstrationModal
        demonstration={activeDemonstration}
        copy={copy.demonstrations}
        dialogRef={demonstrationDialogRef}
        onClose={closeDemonstration}
        onOpenImage={openEvidenceImage}
      />
      <EvidenceImageDialog
        image={activeEvidenceImage}
        copy={copy.demonstrations}
        dialogRef={evidenceImageDialogRef}
        onClose={closeEvidenceImage}
      />

      <section className="scenario-section content-width" id="contract">
        <div className="scenario-copy">
          <h2>{copy.scenario.heading}</h2>
          <p>{copy.scenario.body}</p>
          <div className="contract-chain" aria-label={copy.scenario.chainLabel}>
            {copy.scenario.chain.map((item, index) => (
              <span className="contract-chain-item" key={item}>
                <span>{item}</span>
                {index < copy.scenario.chain.length - 1 && <span aria-hidden="true">→</span>}
              </span>
            ))}
          </div>
        </div>
        <pre className="scenario-code" data-code-label={copy.scenario.codeLabel} aria-label={copy.scenario.codeAriaLabel}><code>{scenarioCode}</code></pre>
      </section>

      <section className="accordion-section content-width" id="reports">
        <div className="section-heading compact-heading">
          <h2>{copy.views.heading}</h2>
          <p className="section-summary">{copy.views.summary}</p>
        </div>
        <div className="horizontal-accordion">
          {copy.views.items.map((item, index) => (
            <button
              className={`accordion-panel ${item.className} ${activeAccordion === index ? "is-active" : ""}`}
              key={item.className}
              onClick={() => { void changeAccordion(index); }}
              aria-pressed={activeAccordion === index}
            >
              <span className="accordion-content">
                <span className="accordion-title">{item.title}</span>
                <span className="accordion-detail" aria-hidden={activeAccordion !== index}>{item.detail}</span>
              </span>
              <Arrow />
            </button>
          ))}
        </div>
      </section>

      <section className="proof" id="proof">
        <div className="proof-layout content-width">
          <div className="proof-intro">
            <p className="kicker">{copy.proof.kicker}</p>
            <h2>{copy.proof.heading}</h2>
            <p>{copy.proof.body}</p>
            <a className="text-link" href={verificationGuideUrl} target="_blank" rel="noreferrer">{copy.proof.guide} <Arrow /></a>
          </div>
          <div className="proof-steps">
            {copy.proof.steps.map((step) => (
              <article className="proof-step" key={step.label}>
                <span className="step-label">{step.label}</span>
                <p className="command">./gradlew {step.command}</p>
                <h3>{step.title}</h3>
                <p>{step.body}</p>
              </article>
            ))}
            <div className="verdict-card">
              <span>{copy.proof.verdictLabel}</span>
              <strong>PASS</strong>
              <p>{copy.proof.verdictBody}</p>
            </div>
          </div>
        </div>
      </section>

      <section className="install content-width" id="install">
        <div className="install-headline">
          <h2>{copy.install.heading}</h2>
          <p className="section-summary">{copy.install.summary}</p>
        </div>
        <div className="install-panel">
          <div>
            <p className="install-note">{copy.install.setupKicker}</p>
            <p className="install-panel-body">{copy.install.setupBody}</p>
            <a className="text-link" href={consumerSetupUrl} target="_blank" rel="noreferrer">{copy.install.setupReference} <Arrow /></a>
            <pre><code>{gradleSetup}</code></pre>
          </div>
          <button className="copy-button" onClick={copyInstall}>
            {copied ? copy.install.copied : copy.install.copy} <Arrow />
          </button>
        </div>
        <div className="workflow-bridge">
          <div className="workflow-bridge-intro">
            <p className="kicker">{copy.install.workflowKicker}</p>
            <h3>{copy.install.workflowHeading}</h3>
            <p>{copy.install.workflowBody}</p>
          </div>
          <div className="workflow-links" aria-label={copy.install.workflowLinksLabel}>
            <a href={acceptanceSkillUrl} target="_blank" rel="noreferrer">ToppleCat acceptance <Arrow /></a>
            <a href={specKitUrl} target="_blank" rel="noreferrer">Spec Kit <Arrow /></a>
            <a href={superpowersUrl} target="_blank" rel="noreferrer">Superpowers <Arrow /></a>
            <a href={engineeringSkillsUrl} target="_blank" rel="noreferrer">Matt Pocock skills <Arrow /></a>
          </div>
        </div>
        <div className="verify-panel">
          <div>
            <p className="install-note">{copy.install.verifyKicker}</p>
            <p className="install-panel-body">{copy.install.verifyBody}</p>
          </div>
          <pre><code>{reviewerSequence}</code></pre>
          <p className="install-panel-body">{copy.install.scopedBody}</p>
          <pre><code>{scopedReviewerSequence}</code></pre>
        </div>
        <div className="install-actions">
          <a className="button button-amber" href={verificationGuideUrl}>{copy.install.verification} <Arrow /></a>
          <a className="button button-dark" href={gettingStartedUrl}>{copy.install.install} <Arrow /></a>
          <a className="acceptance-skill-link" href={acceptanceSkillUrl} target="_blank" rel="noreferrer">
            {copy.install.skill} <Arrow />
          </a>
        </div>
      </section>

      <footer className="site-footer">
        <a className="wordmark footer-wordmark" href="#top" aria-label={copy.nav.home}><span className="wordmark-mark" aria-hidden="true">T</span><span>ToppleCat</span></a>
        <p>{copy.footer.tagline}</p>
        <div className="footer-links">
          <a href={`${repositoryUrl}/blob/main/${copy.footer.readmePath}`} target="_blank" rel="noreferrer">{copy.footer.readme}</a>
          <a href={`${repositoryUrl}/blob/main/LICENSE`} target="_blank" rel="noreferrer">Apache-2.0</a>
          <a href={repositoryUrl} target="_blank" rel="noreferrer">GitHub <Arrow /></a>
        </div>
      </footer>
    </main>
  );
}

export default App;

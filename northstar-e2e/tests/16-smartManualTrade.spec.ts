import { expect, test, type NorthstarApp } from "../support/northstar";
import type { Page } from "@playwright/test";

test.describe.configure({ mode: "serial" });

const providers = [
  { name: "KIMI", displayName: "Kimi", available: true, defaultModel: "kimi-e2e-stub" },
  { name: "DEEPSEEK", displayName: "DeepSeek", available: false, defaultModel: "deepseek-chat" }
];

const modelCatalog = {
  provider: "KIMI",
  models: ["kimi-e2e-stub", "kimi-e2e-long"],
  configuredModel: "kimi-e2e-stub",
  fallback: false
};

function sseBody(chunks: string[], done: unknown) {
  return [
    ...chunks.map(chunk => `event: chunk\ndata: ${JSON.stringify(chunk)}\n`),
    `event: done\ndata: ${JSON.stringify(done)}\n`
  ].join("\n");
}

function strategyDetail() {
  return {
    id: "st-e2e",
    name: "E2E蒸馏策略",
    accountId: "复盘账户",
    prompt: "突破后回踩入场，跌破前低止损",
    enabled: true,
    provider: "KIMI",
    createdAt: 1750000000000,
    updatedAt: 1750000000000,
    cases: [
      {
        accountId: "复盘账户",
        contractId: "9902@SIM@FUTURES@SIM",
        symbol: "模拟合约9902",
        direction: "PD_Long",
        volume: 1,
        openPrice: 3000,
        closePrice: 3050,
        openTimestamp: 1750000000000,
        closeTimestamp: 1750003600000,
        profit: 500,
        transactionFee: 10,
        outcome: "WIN",
        verdict: "POSITIVE",
        perspectives: [{ interval: "M15", comment: "多头排列" }],
        openReason: "放量突破前高",
        closeReason: "到达目标位",
        tags: ["突破入场"]
      }
    ]
  };
}

type StrategyDetail = ReturnType<typeof strategyDetail>;

function strategyVo(detail: StrategyDetail) {
  return {
    id: detail.id,
    name: detail.name,
    accountId: detail.accountId,
    enabled: detail.enabled,
    caseCount: detail.cases.length,
    provider: detail.provider,
    createdAt: detail.createdAt,
    updatedAt: detail.updatedAt
  };
}

async function stubLlmCatalog(page: Page) {
  await page.route("**/northstar/review/llm/providers", route => route.fulfill({ json: providers }));
  await page.route("**/northstar/review/llm/providers/*/models", route =>
    route.fulfill({ json: modelCatalog })
  );
}

async function stubStrategyApis(page: Page) {
  let current: StrategyDetail | null = strategyDetail();
  await page.route("**/northstar/review/strategies", route =>
    route.fulfill({ json: current ? [strategyVo(current)] : [] })
  );
  await page.route("**/northstar/review/strategy/st-e2e", async route => {
    const method = route.request().method();
    if (method === "GET") {
      await route.fulfill({ json: current });
    } else if (method === "PUT") {
      current = { ...current!, ...route.request().postDataJSON() };
      await route.fulfill({ json: current });
    } else if (method === "DELETE") {
      current = null;
      await route.fulfill({ json: {} });
    } else {
      await route.continue();
    }
  });
}

async function openReviewPage(app: NorthstarApp) {
  await app.goto("/trade/review");
  await app.selectOption("optReviewAccount", "复盘账户");
  await expect(app.page.locator(".record-table")).toBeVisible();
}

async function expectSameRow(app: NorthstarApp, first: string, second: string) {
  const firstBox = await app.selectRoot(first).boundingBox();
  const secondBox = await app.selectRoot(second).boundingBox();
  expect(firstBox).not.toBeNull();
  expect(secondBox).not.toBeNull();
  expect(Math.abs(firstBox!.y - secondBox!.y)).toBeLessThan(2);
}

test.describe("智能手工交易测试", () => {
  test.beforeAll(async ({ workerApp }) => {
    await workerApp.login();
    await workerApp.newMarketGateway("SIM", ["模拟合约9902"]);
    await workerApp.newTradeGateway("SIM", "复盘账户", "SIM");
    await workerApp.moneyIO("复盘账户", 1999999);
    await workerApp.connectGateway("复盘账户");
    await workerApp.toggleTradePanel();
    await workerApp.buyOpen("复盘账户", "模拟合约9902", 1, "市价");
    await workerApp.closePosition("复盘账户", "模拟合约9902", "多", 1, "市价");
  });

  test.beforeEach(async ({ app }) => {
    await app.login();
  });

  test("复盘页能看到账户的回合交易记录", async ({ page, app }) => {
    await openReviewPage(app);
    await expect(page.locator(".record-table .el-table__row")).toHaveCount(1);
    await expect(page.locator(".record-table .el-table__row")).toContainText("模拟合约9902");
    await expect(page.locator(".record-table .el-table__row")).toContainText("未复盘");
    await expect(page.locator(".filter-bar .el-select")).toHaveCount(3);
    await expect(page.locator("#btnReviewPreference")).toBeVisible();
    await expect(page.locator("#btnSmartSummary")).toBeEnabled();
  });

  test("能选中记录补写批注并保存，记录状态更新为正例", async ({ page, app }) => {
    await openReviewPage(app);
    await page.locator(".record-table .el-table__row").first().click();
    await page.locator("#btnSaveNote").click();
    await expect(page.locator(".el-message").filter({ hasText: "请先判定该笔交易为正例还是反例" })).toBeVisible();
    await page.locator("#rdoVerdict").getByText("正例", { exact: true }).click();
    await page.locator("#txtOpenReason").fill("放量突破前高");
    await page.locator("#txtCloseReason").fill("到达目标位");
    await page.locator("#btnSaveNote").click();
    await expect(page.locator(".el-message").filter({ hasText: "复盘批注已保存" })).toBeVisible();
    await expect(page.locator(".record-table .el-table__row")).toContainText("正例");
  });

  test("AI起草总结：平台与模型同行显示，流式起草后可确认定稿", async ({ page, app }) => {
    await stubLlmCatalog(page);
    await page.route("**/northstar/review/note/*/summary", async route => {
      const match = new URL(route.request().url()).pathname.match(/note\/([^/]+)\/summary/);
      await route.fulfill({
        contentType: "text/event-stream",
        body: sseBody(["本次交易", "执行良好"], {
          id: match![1],
          summary: "本次交易执行良好",
          summaryStatus: "DRAFT"
        })
      });
    });
    await openReviewPage(app);
    await page.locator(".record-table .el-table__row").first().click();
    await page.locator("#btnDraftSummary").click();
    await expect(page.locator("#popDraftSummary")).toBeVisible();
    await expectSameRow(app, "optSummaryProvider", "optSummaryModel");
    await expect(app.selectRoot("optSummaryModel")).toContainText("kimi-e2e-stub");
    const requestPromise = page.waitForRequest(
      request => request.method() === "POST" && /\/northstar\/review\/note\/[^/]+\/summary/.test(request.url())
    );
    await page.locator("#btnStartDraft").click();
    expect((await requestPromise).postDataJSON()).toMatchObject({ provider: "KIMI", model: "kimi-e2e-stub" });
    await expect(page.locator("#txtSummaryDraft")).toHaveValue("本次交易执行良好");
    await expect(page.locator("#popDraftSummary")).toContainText("草稿");
    await page.locator("#btnConfirmSummary").click();
    await expect(page.locator(".el-message").filter({ hasText: "总结已确认定稿" })).toBeVisible();
    await expect(page.locator("#popDraftSummary")).toContainText("已确认");
  });

  test("智能总结：按已判定记录蒸馏生成AI策略并跳转策略页", async ({ page, app }) => {
    await stubLlmCatalog(page);
    const detail = strategyDetail();
    await page.route("**/northstar/review/strategy/distill", route =>
      route.fulfill({
        contentType: "text/event-stream",
        body: sseBody(["蒸馏中"], strategyVo(detail))
      })
    );
    await page.route("**/northstar/review/strategies", route =>
      route.fulfill({ json: [strategyVo(detail)] })
    );
    await openReviewPage(app);
    await page.locator("#btnSmartSummary").click();
    await expect(page.locator("#popSmartSummary")).toBeVisible();
    await expect(page.locator("#popSmartSummary")).toContainText("已复盘记录");
    await expect(page.locator("#popSmartSummary")).toContainText("正例");
    await expectSameRow(app, "optDistillProvider", "optDistillModel");
    const requestPromise = page.waitForRequest(
      request => request.method() === "POST" && request.url().includes("/northstar/review/strategy/distill")
    );
    await page.locator("#btnConfirmDistill").click();
    expect((await requestPromise).postDataJSON()).toMatchObject({
      accountId: "复盘账户",
      provider: "KIMI",
      model: "kimi-e2e-stub"
    });
    await expect(page.locator(".el-message").filter({ hasText: "AI策略已生成" })).toBeVisible();
    await expect(page).toHaveURL(/\/trade\/smart-strategy/);
    await expect(page.locator(".strategy-table .el-table__row")).toContainText("E2E蒸馏策略");
  });

  test("AI策略页：查看详情、修改名称与提示词、启停切换", async ({ page, app }) => {
    await stubStrategyApis(page);
    await app.goto("/trade/smart-strategy");
    await page.locator(".strategy-table .el-table__row").getByText("E2E蒸馏策略", { exact: true }).click();
    await expect(page.locator("#txtStrategyPrompt")).toHaveValue("突破后回踩入场，跌破前低止损");
    await expect(page.locator(".case-table .el-table__row")).toContainText("模拟合约9902");
    await expect(page.locator(".case-table .el-table__row")).toContainText("正例");
    await page.locator("#txtStrategyName").fill("E2E策略改名");
    await page.locator("#txtStrategyPrompt").fill("调整后的提示词");
    await page.locator("#btnSaveStrategy").click();
    await expect(page.locator(".el-message").filter({ hasText: "策略已保存" })).toBeVisible();
    await expect(page.locator(".strategy-table .el-table__row")).toContainText("E2E策略改名");
    await page.locator(".strategy-table .el-table__row .el-switch").click();
    await expect(page.locator(".strategy-table .el-table__row .is-disabled")).toContainText("E2E策略改名");
  });

  test("AI行情分析：选择合约后流式生成三态断言结果", async ({ page, app }) => {
    await stubLlmCatalog(page);
    await stubStrategyApis(page);
    await page.route("**/northstar/review/assert", route => {
      const body = route.request().postDataJSON() as { contractId: string };
      return route.fulfill({
        contentType: "text/event-stream",
        body: sseBody(["量价齐升，"], {
          id: "assert-e2e",
          accountId: "复盘账户",
          contractId: body.contractId,
          verdict: "FAVORABLE",
          confidence: 80,
          reasoning: "量价齐升，突破确认",
          keyLevels: { entryZoneLow: 3000, entryZoneHigh: 3050, stopLoss: 2950, takeProfit: 3200 },
          provider: "KIMI",
          createdAt: Date.now()
        })
      });
    });
    await app.goto("/trade/smart-analysis");
    await expect(app.selectRoot("optAnalysisAccount")).toContainText("复盘账户");
    await expect(app.selectRoot("optAnalysisStrategy")).toContainText("E2E蒸馏策略");
    await app.searchAndSelect("optAnalysisContract", "9902", "模拟合约9902");
    await expect(page.locator("#analysisChart")).toBeVisible();
    const requestPromise = page.waitForRequest(
      request => request.method() === "POST" && request.url().includes("/northstar/review/assert")
    );
    await page.locator("#btnAnalyze").click();
    expect((await requestPromise).postDataJSON()).toMatchObject({ accountId: "复盘账户", provider: "KIMI" });
    await expect(page.locator(".result-card")).toContainText("适合入场");
    await expect(page.locator(".result-card")).toContainText("量价齐升，突破确认");
    await expect(page.locator(".result-card")).toContainText("入场区间");
    await expect(page.locator(".result-card")).toContainText("分析结果仅供参考");
  });

  test("AI策略页：删除策略后列表清空", async ({ page, app }) => {
    await stubStrategyApis(page);
    await app.goto("/trade/smart-strategy");
    await page.locator(".strategy-table .el-table__row").getByText("E2E蒸馏策略", { exact: true }).click();
    await page.locator("#btnDeleteStrategy").click();
    await expect(page.locator(".el-message-box")).toContainText("确认删除策略");
    await page.locator(".el-message-box .el-button--primary").click();
    await expect(page.locator(".el-message").filter({ hasText: "策略已删除" })).toBeVisible();
    await expect(page.getByText("暂无AI策略").first()).toBeVisible();
    await expect(page.getByText("选择左侧策略查看详情").first()).toBeVisible();
  });

  test.afterAll(async ({ workerApp }) => {
    await workerApp.reset();
  });
});

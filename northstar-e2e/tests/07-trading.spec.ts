import { expect, test } from "../support/northstar";

test.describe.configure({ mode: "serial" });

test.describe("交易测试", () => {
  test.beforeAll(async ({ workerApp }) => {
    await workerApp.login();
    await workerApp.newMarketGateway("SIM", ["模拟合约9902", "模拟合约9903"]);
    await workerApp.newTradeGateway("SIM", "模拟账户", "SIM");
    await workerApp.moneyIO("模拟账户", 1999999);
    await workerApp.connectGateway("模拟账户");
  });

  test.beforeEach(async ({ app }) => {
    await app.login();
  });

  test("能正常买开操作，并在持仓获取到多头持仓，能查询到订单与成交", async ({ app }) => {
    await app.toggleTradePanel();
    await app.buyOpen("模拟账户", "模拟合约9902", 3, "市价");
    const positions = await app.getPositions("模拟账户");
    await expect(positions).toHaveCount(1);
    await expect(
      positions.first().locator(".el-table__cell").nth(3).locator(".cell")
    ).toContainText("3");
    await expect(await app.getOrders("模拟账户")).toHaveCount(1);
    await expect(await app.getTrades("模拟账户")).toHaveCount(1);
  });

  test("能正常卖平操作，多头持仓减少", async ({ app }) => {
    await app.toggleTradePanel();
    await app.closePosition("模拟账户", "模拟合约9902", "多", 3, "市价");
    await expect(await app.getPositions("模拟账户")).toHaveCount(0);
    await expect(await app.getOrders("模拟账户")).toHaveCount(2);
    await expect(await app.getTrades("模拟账户")).toHaveCount(2);
  });

  test("能正常卖开操作，并在持仓获取到空头持仓，能查询到订单与成交", async ({ app }) => {
    await app.toggleTradePanel();
    await app.sellOpen("模拟账户", "模拟合约9903", 2, "市价");
    const positions = await app.getPositions("模拟账户");
    await expect(positions).toHaveCount(1);
    await expect(
      positions.first().locator(".el-table__cell").nth(3).locator(".cell")
    ).toContainText("2");
    await expect(await app.getOrders("模拟账户")).toHaveCount(3);
    await expect(await app.getTrades("模拟账户")).toHaveCount(3);
  });

  test("能正常买平操作，空头持仓减少", async ({ app }) => {
    await app.toggleTradePanel();
    await app.closePosition("模拟账户", "模拟合约9903", "空", 2, "市价");
    await expect(await app.getPositions("模拟账户")).toHaveCount(0);
  });

  test("能正常进行加减仓操作", async ({ app }) => {
    await app.toggleTradePanel();
    await app.buyOpen("模拟账户", "模拟合约9902", 2, "市价");
    let positions = await app.getPositions("模拟账户");
    await expect(
      positions.first().locator(".el-table__cell").nth(3).locator(".cell")
    ).toContainText("2");
    await app.buyOpen("模拟账户", "模拟合约9902", 3, "市价");
    positions = await app.getPositions("模拟账户");
    await expect(
      positions.first().locator(".el-table__cell").nth(3).locator(".cell")
    ).toContainText("5");
    await app.closePosition("模拟账户", "模拟合约9902", "多", 4, "市价");
    positions = await app.getPositions("模拟账户");
    await expect(
      positions.first().locator(".el-table__cell").nth(3).locator(".cell")
    ).toContainText("1");
    await app.closePosition("模拟账户", "模拟合约9902", "多", 1);
    await expect(await app.getPendingOrders("模拟账户")).toHaveCount(0);
  });

  for (const side of ["buy", "sell"] as const) {
    test(`用${side === "buy" ? "低于市价买开" : "高于市价卖开"}，能查询到挂单，并可以撤单`, async ({
      app
    }) => {
      await app.toggleTradePanel();
      if (side === "buy") {
        await app.buyOpen("模拟账户", "模拟合约9902", 3, "限价", 1000);
      } else {
        await app.sellOpen("模拟账户", "模拟合约9902", 3, "限价", 90000);
      }
      const orders = await app.getPendingOrders("模拟账户");
      await expect(orders).toHaveCount(1);
      await orders.first().locator(".el-button").click();
      await expect(await app.getPendingOrders("模拟账户")).toHaveCount(0);
    });
  }

  test("平仓数量比持仓数量要大，提示“不合法订单被拒绝”，并在订单列表出现废单", async ({ app }) => {
    await app.toggleTradePanel();
    await app.sellOpen("模拟账户", "模拟合约9902", 1, "市价");
    await app.closePosition("模拟账户", "模拟合约9902", "空", 4);
    await app.catchErrorMessage("不合法订单被拒绝");
  });

  test("账户绩效窗口正确展示真实交易明细、统计指标、盈亏分布和曲线", async ({ app }) => {
    type DealRecord = {
      name?: string;
      symbol: string;
      dir: string;
      vol: number;
      openPrice: string | number;
      closePrice: string | number;
      profit: number;
      transactionFee: number;
      openTimestamp: number;
      closeTimestamp: number;
    };
    const formatTime = (timestamp: number) => {
      const date = new Date(timestamp);
      const pad = (value: number) => String(value).padStart(2, "0");
      return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`;
    };

    await app.toggleTradePanel();
    const loaded = app.page.waitForResponse(
      response =>
        response.request().method() === "GET" &&
        new URL(response.url()).pathname === "/northstar/trade/deals"
    );
    await app.selectOption("optAccountId", "模拟账户");
    expect((await loaded).ok()).toBeTruthy();

    const refreshed = app.page.waitForResponse(
      response =>
        response.request().method() === "GET" &&
        new URL(response.url()).pathname === "/northstar/trade/deals"
    );
    await app.page.locator('span[title="账户绩效"] .button').click();
    const records = (await (await refreshed).json()) as DealRecord[];
    expect(records.length).toBeGreaterThan(0);

    const dialog = app.page.locator(".el-dialog").filter({ hasText: "账户绩效" }).last();
    await expect(dialog).toBeVisible();
    const rows = dialog.locator(".el-tab-pane:visible .el-table__row");
    await expect(rows).toHaveCount(records.length);
    for (let index = 0; index < records.length; index++) {
      const record = records[index];
      const cells = rows.nth(index).locator(".el-table__cell");
      await expect(cells.nth(0)).toHaveText(record.name || record.symbol);
      await expect(cells.nth(1)).toHaveText(record.dir === "PD_Long" ? "多" : "空");
      await expect(cells.nth(2)).toHaveText(String(record.vol));
      await expect(cells.nth(3)).toHaveText(String(record.openPrice));
      await expect(cells.nth(4)).toHaveText(String(record.closePrice));
      await expect(cells.nth(5)).toHaveText(String(record.profit));
      await expect(cells.nth(6)).toHaveText(String(record.transactionFee));
      await expect(cells.nth(7)).toHaveText(formatTime(record.openTimestamp));
      await expect(cells.nth(8)).toHaveText(formatTime(record.closeTimestamp));
    }

    await dialog.getByRole("tab", { name: "交易统计" }).click();
    const wins = records.filter(record => record.profit > 0);
    const losses = records.filter(record => record.profit < 0);
    const totalProfit = records.reduce((sum, record) => sum + record.profit, 0);
    const totalFee = records.reduce((sum, record) => sum + record.transactionFee, 0);
    const profit = wins.reduce((sum, record) => sum + record.profit, 0);
    const loss = Math.abs(losses.reduce((sum, record) => sum + record.profit, 0));
    const statistic = (id: string) => dialog.locator(`#${id} .el-statistic__number`);

    await expect(statistic("txtTrades")).toHaveText(String(records.length));
    await expect(statistic("txtWinRate")).toHaveText(
      String(Math.trunc((wins.length / records.length) * 100))
    );
    await expect(statistic("txtPnLRatio")).toHaveText(
      loss === 0 ? "NaN" : (Math.trunc((profit / loss) * 10) / 10).toFixed(1)
    );
    await expect(statistic("txtTotalProfit")).toHaveText(
      Math.trunc(totalProfit).toLocaleString("en-US")
    );
    await expect(statistic("txtTotalFee")).toHaveText(Math.trunc(totalFee).toLocaleString("en-US"));

    const distribution = new Map<number, { trades: number; totalProfit: number }>();
    records.forEach(record => {
      const bucket = Math.ceil(record.profit / 1000);
      const current = distribution.get(bucket) || { trades: 0, totalProfit: 0 };
      current.trades++;
      current.totalProfit += record.profit;
      distribution.set(bucket, current);
    });
    const buckets = [...distribution.entries()].sort(([left], [right]) => left - right);
    const distributionRows = dialog.locator(".el-tab-pane:visible .el-table__row");
    await expect(distributionRows).toHaveCount(buckets.length);
    for (let index = 0; index < buckets.length; index++) {
      const [bucket, summary] = buckets[index];
      const cells = distributionRows.nth(index).locator(".el-table__cell");
      await expect(cells.nth(0)).toHaveText(`${bucket}K`);
      await expect(cells.nth(1)).toHaveText(String(summary.trades));
      const bar = cells.nth(2).locator("div[title]");
      await expect(bar).toHaveAttribute("title", String(summary.totalProfit));
      await expect(bar).toHaveCSS(
        "background-color",
        summary.totalProfit > 0 ? "rgb(209, 36, 20)" : "rgb(3, 129, 106)"
      );
    }

    await dialog.getByRole("tab", { name: "盈亏曲线" }).click();
    const canvas = dialog.locator(".el-tab-pane:visible canvas").first();
    await expect(canvas).toBeVisible();
    await expect
      .poll(() => canvas.evaluate(element => (element as HTMLCanvasElement).toDataURL().length))
      .toBeGreaterThan(1_000);
  });

  test("账户没连线发单，提示“未连线账户无法进行交易”", async ({ app }) => {
    await app.disconnectGateway("模拟账户");
    await app.toggleTradePanel();
    await app.sellOpen("模拟账户", "模拟合约9902", 1);
    await app.catchErrorMessage("未连线账户无法进行交易");
  });

  test.afterAll(async ({ workerApp }) => {
    await workerApp.reset();
  });
});

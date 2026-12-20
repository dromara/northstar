import { expect, test, type NorthstarApp } from "../support/northstar";

test.describe.configure({ mode: "serial" });

const periods = [
  { value: "M1", label: "1m" },
  { value: "M3", label: "3m" },
  { value: "M5", label: "5m" },
  { value: "M10", label: "10m" },
  { value: "M15", label: "15m" },
  { value: "M30", label: "30m" },
  { value: "H1", label: "1h" },
  { value: "H2", label: "2h" },
  { value: "H4", label: "4h" },
  { value: "D1", label: "1d" },
  { value: "WK1", label: "1wk" }
];

async function statistic(app: NorthstarApp, id: string) {
  const value = await app.page
    .locator(`[id="${id}"] > .el-statistic__content > .el-statistic__number`)
    .innerText();
  return Number(value.replaceAll(",", ""));
}

async function assertPosition(app: NorthstarApp, volume: string, price: string) {
  const rows = app.page.locator("#tblModulePosition .el-table__row");
  await expect(rows).toHaveCount(1);
  await expect(rows.first().locator(".el-table__cell").nth(3).locator(".cell")).toHaveText(volume);
  await expect(rows.first().locator(".el-table__cell").nth(4).locator(".cell")).toHaveText(price);
}

test.describe("模组运行时测试", () => {
  test.beforeAll(async ({ workerApp }) => {
    await workerApp.login();
    await workerApp.newMarketGateway(
      "PLAYBACK",
      ["螺纹钢指数"],
      {
        preStartDate: "2024-01-01",
        startDate: "2024-05-01",
        endDate: "2024-08-01",
        precision: "低",
        speed: "极速"
      },
      "螺纹钢指数"
    );
    await workerApp.newTradeGateway("SIM", "模拟账户", "PLAYBACK");
    await workerApp.moneyIO("模拟账户", 1999999);
    await workerApp.connectGateway("模拟账户");
    await workerApp.createModule({
      name: "测试模组",
      initBalance: 150000,
      usage: "回测",
      bindedAccounts: ["模拟账户"],
      bindedContracts: [{ name: "螺纹钢指数" }],
      strategySetting: {
        name: "指标策略",
        settings: [{ name: "indicatorSymbol", value: "rb0000@SHFE@FUTURES" }]
      }
    });
  });

  test.beforeEach(async ({ app }) => {
    await app.login();
  });

  test("没有选择模组时，访问模组运行时界面，会自动跳转到模组管理页", async ({ page, app }) => {
    await app.goto("/module/rt/desktop");
    await expect(page).not.toHaveURL(/module\/rt/);
    await app.goto("/module/rt/mobile");
    await expect(page).not.toHaveURL(/module\/rt/);
  });

  test("模组能通过历史回放完成回测", async ({ app }) => {
    test.setTimeout(360_000);
    await app.moduleAction("测试模组", "启用");
    await expect(await app.getModule("测试模组")).toContainText("已启用");
    const headers = await app.csrfHeaders();
    const preload = await app.page.request.get("/northstar/playback/preload", { headers });
    expect(preload.ok()).toBeTruthy();
    await app.waitPlaybackState("PRELOADED");
    const start = await app.page.request.get("/northstar/playback/start", { headers });
    expect(start.ok()).toBeTruthy();
    await app.waitPlaybackState("FINISHED");
  });

  test("模组回测后，运行时状态面板的值有所变动", async ({ page, app }) => {
    await app.moduleAction("测试模组", "运行时状态");
    expect(await statistic(app, "txtInitBalance")).toBe(150000);
    expect(await statistic(app, "txtAvailable")).not.toBe(150000);
    expect(await statistic(app, "txtBalance")).toBeGreaterThan(0);
    expect(await statistic(app, "txtNetPL")).not.toBe(0);
    expect(await statistic(app, "txtRealizedPL")).not.toBe(0);
    expect(await statistic(app, "txtTrades")).toBeGreaterThan(0);
    expect(await statistic(app, "txtTotalFees")).toBeGreaterThan(0);
    expect(await statistic(app, "txtMaxDrawdown")).toBeGreaterThan(0);
    expect(await statistic(app, "txtMaxDrawdown%")).toBeGreaterThan(0);
    await expect(page.locator("#txtModuleState")).toContainText("持仓");
    await expect(page.locator("#txtModuleState")).not.toHaveText("无持仓");
  });

  test("模组K线图表在每个周期都有K线数据", async ({ page, app }) => {
    test.setTimeout(180_000);
    const chartResponse = page.waitForResponse(
      response =>
        response.request().method() === "GET" &&
        /\/northstar\/module\/[^/]+\/chart/.test(new URL(response.url()).pathname)
    );
    await app.moduleAction("测试模组", "运行时状态");
    const body = (await (await chartResponse).json()) as {
      data: Record<string, Array<{ timedValues: unknown[] }>>;
    };
    for (const period of periods) {
      expect(body.data[period.value]?.length, `周期 ${period.value} 应返回图表数据`).toBeGreaterThan(0);
      for (const chart of body.data[period.value]) {
        expect(chart.timedValues.length).toBeGreaterThan(0);
      }
    }
    await page.locator(".module-rt .el-overlay").click();
    await expect(page.locator(".module-rt .el-overlay")).toBeHidden();
    for (const period of periods) {
      const select = page.locator(".module-rt .el-select").first();
      const input = select.locator("[aria-controls]").first();
      await select.click();
      const controls = await input.getAttribute("aria-controls");
      await page
        .locator(`[id="${controls}"]`)
        .getByText(period.label, { exact: true })
        .click();
      await expect
        .poll(async () =>
          page.locator(".module-rt canvas").evaluateAll(canvases => {
            const colors = [
              [216, 41, 20],
              [3, 145, 119]
            ];
            return canvases.some(element => {
              const canvas = element as HTMLCanvasElement;
              if (!canvas.width || !canvas.height) return false;
              const context = canvas.getContext("2d");
              if (!context) return false;
              const pixels = context.getImageData(0, 0, canvas.width, canvas.height).data;
              for (let index = 0; index < pixels.length; index += 4) {
                if (
                  colors.some(
                    ([red, green, blue]) =>
                      pixels[index] === red && pixels[index + 1] === green && pixels[index + 2] === blue
                  )
                ) {
                  return true;
                }
              }
              return false;
            });
          })
        )
        .toBe(true);
    }
  });

  test("能重置模组，账户回到初始状态，持仓清空", async ({ page, app }) => {
    await app.moduleAction("测试模组", "重置");
    const resetResponse = page.waitForResponse(response => {
      const url = new URL(response.url());
      return (
        response.request().method() === "PUT" &&
        url.pathname === "/northstar/module" &&
        url.searchParams.get("reset") === "true"
      );
    });
    await page.locator(".el-message-box:visible").getByText("确定", { exact: true }).click();
    expect((await resetResponse).ok()).toBeTruthy();
    await app.moduleAction("测试模组", "运行时状态");
    await page.waitForTimeout(1_000);
    await expect
      .poll(async () => statistic(app, "txtBalance"))
      .toBe(150000);
    await expect(page.locator("#txtModuleState")).toContainText("无持仓");
  });

  for (const [title, action, price, volume, expectedVolume, expectedPrice, state] of [
    ["能创建新的模组持仓", "开多", 4000, 1, "1", "4000", "多头持仓"],
    ["能调整已有模组持仓 - 加仓", "开多", 5000, 1, "2", "4500", "多头持仓"],
    ["能调整已有模组持仓 - 减仓", "平多", 5000, 1, "1", "5000", "多头持仓"],
    ["重新开仓持仓价格重新计算", "开多", 8000, 1, "1", "8000", "多头持仓"]
  ] as const) {
    test(title, async ({ page, app }) => {
      if (title === "重新开仓持仓价格重新计算") {
        await app.moduleAction("测试模组", "运行时状态");
        await app.moduleAdjustment("螺纹", "平多", 5000, 1);
        await expect(page.locator("#txtModuleState")).toContainText("无持仓");
      }
      await app.moduleAction("测试模组", "运行时状态");
      await app.moduleAdjustment("螺纹", action, price, volume);
      await expect(page.locator("#txtModuleState")).toContainText(state);
      await assertPosition(app, expectedVolume, expectedPrice);
    });
  }

  test("能移除现有模组持仓", async ({ page, app }) => {
    await app.moduleAction("测试模组", "运行时状态");
    await app.moduleAdjustment("螺纹", "平多", 5000, 1);
    await expect(page.locator("#txtModuleState")).toContainText("无持仓");
    await expect(page.locator("#tblModulePosition .el-table__row")).toHaveCount(0);
  });

  test.afterAll(async ({ workerApp }) => {
    await workerApp.reset();
  });
});

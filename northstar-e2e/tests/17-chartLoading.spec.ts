import { expect, test, type NorthstarApp } from "../support/northstar";

test.describe.configure({ mode: "serial" });

async function setLinkedSource(app: NorthstarApp, chartId: string) {
  await app.page.locator(chartId).click({ button: "right" });
  await app.page.locator(".mx-context-menu-item-wrapper").getByText("联动图源", { exact: true }).click();
}

async function dragChart(app: NorthstarApp, chartId: string, fromX: number, toX: number) {
  const canvas = app.page.locator(`${chartId} canvas`).first();
  const box = await canvas.boundingBox();
  expect(box).not.toBeNull();
  await app.page.mouse.move(box!.x + fromX, box!.y + 300);
  await app.page.mouse.down();
  await app.page.mouse.move(box!.x + toX, box!.y + 300, { steps: 10 });
  await app.page.mouse.up();
}

test.describe("图表加载机制测试", () => {
  const requests = { "15m": 0, "1h": 0 };
  const requestUrls: string[] = [];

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
    workerApp.page.on("request", request => {
      if (request.method() !== "GET") return;
      const match = new URL(request.url()).pathname.match(/\/northstar\/playback\/chart\/[^/]+\/(15m|1h)$/);
      if (match) {
        requests[match[1] as "15m" | "1h"]++;
        requestUrls.push(request.url());
      }
    });
  });

  test("单图表首屏加载及按需自动补数正常，且加载态及时关闭", async ({ workerApp: app }) => {
    requests["15m"] = 0;
    requests["1h"] = 0;
    requestUrls.length = 0;
    await app.makeChart(1, "PLAYBACK", ["螺纹钢指数"], ["15m"]);
    await expect.poll(() => requests["15m"]).toBeGreaterThanOrEqual(1);
    await app.page.waitForTimeout(3_000);
    expect(requests["15m"], requestUrls.join("\n")).toBeGreaterThanOrEqual(1);
    expect(requests["15m"], requestUrls.join("\n")).toBeLessThanOrEqual(2);
    await expect(app.page.locator("#chart1 .chart-loading")).toHaveCount(0);
  });

  test("双图表（不同周期）首屏分别按需加载和自动补数", async ({ workerApp: app }) => {
    requests["15m"] = 0;
    requests["1h"] = 0;
    requestUrls.length = 0;
    await app.makeChart(2, "PLAYBACK", ["螺纹钢指数"], ["15m", "1h"]);
    await expect.poll(() => requests["15m"]).toBeGreaterThanOrEqual(1);
    await expect.poll(() => requests["1h"]).toBeGreaterThanOrEqual(1);
    await app.page.waitForTimeout(3_000);
    expect(requests["15m"]).toBeLessThanOrEqual(2);
    expect(requests["1h"]).toBeLessThanOrEqual(2);
    await expect(app.page.locator("#chart1 .chart-loading")).toHaveCount(0);
    await expect(app.page.locator("#chart2 .chart-loading")).toHaveCount(0);
  });

  test("联动滚动：焦点时间在目标图表已加载区间内时不发起新请求", async ({ workerApp: app }) => {
    const minuteRequestsBefore = requests["15m"];
    const hourRequestsBefore = requests["1h"];
    await setLinkedSource(app, "#chart1");
    await dragChart(app, "#chart1", 700, 400);
    await app.page.waitForTimeout(2_500);
    expect(requests["15m"]).toBe(minuteRequestsBefore);
    expect(requests["1h"]).toBe(hourRequestsBefore);
    await expect(app.page.locator("#chart2 .chart-loading")).toHaveCount(0);
  });

  test("联动定位超出已加载区间时，目标图表仅补一次数据且加载态关闭", async ({ workerApp: app }) => {
    const minuteRequestsBefore = requests["15m"];
    await setLinkedSource(app, "#chart2");
    for (let index = 0; index < 4 && requests["15m"] < minuteRequestsBefore + 1; index++) {
      await dragChart(app, "#chart2", 100, 700);
      await app.page.waitForTimeout(300);
    }
    await expect.poll(() => requests["15m"]).toBe(minuteRequestsBefore + 1);
    await app.page.waitForTimeout(3_000);
    expect(requests["15m"]).toBe(minuteRequestsBefore + 1);
    await expect(app.page.locator("#chart1 .chart-loading")).toHaveCount(0);
  });

  test("图表内切换周期只发起一次新周期请求", async ({ workerApp: app }) => {
    const hourRequestsBefore = requests["1h"];
    const minuteRequestsBefore = requests["15m"];
    await app.page.locator("#chart1").click({ button: "right" });
    await app.page.waitForTimeout(300);
    const periodMenu = app.page
      .locator(".mx-context-menu-item-wrapper")
      .getByText("图表周期", { exact: true });
    if (!(await periodMenu.isVisible())) {
      await app.page.locator("#chart1").click({ button: "right" });
    }
    await periodMenu.click();
    await app.page.locator(".mx-context-menu-item-wrapper").getByText("1h", { exact: true }).click();
    await expect.poll(() => requests["1h"]).toBe(hourRequestsBefore + 1);
    await app.page.waitForTimeout(3_000);
    expect(requests["1h"]).toBe(hourRequestsBefore + 1);
    expect(requests["15m"]).toBe(minuteRequestsBefore);
    await expect(app.page.locator("#chart1 .chart-loading")).toHaveCount(0);
  });

  test.afterAll(async ({ workerApp }) => {
    await workerApp.reset();
  });
});

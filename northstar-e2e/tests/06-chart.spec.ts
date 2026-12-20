import { expect, test, type NorthstarApp } from "../support/northstar";

test.describe.configure({ mode: "serial" });

type Point = { x: number; y: number };

async function menu(app: NorthstarApp, ...items: string[]) {
  const chart = app.page.locator("#chart1");
  await chart.click({ button: "right" });
  await app.page.waitForTimeout(300);
  for (let index = 0; index < items.length; index++) {
    const item = app.page
      .locator(".mx-context-menu-item-wrapper")
      .getByText(items[index], { exact: true });
    if (index === 0 && !(await item.isVisible())) {
      await chart.click({ button: "right" });
    }
    const removal =
      items[index] === "清空画线"
        ? app.page.waitForResponse(
            response =>
              response.request().method() === "DELETE" &&
              /\/northstar\/multicharts\/overlays\//.test(response.url())
          )
        : null;
    await item.click();
    if (removal) {
      expect((await removal).ok()).toBeTruthy();
    }
  }
}

async function drawLine(app: NorthstarApp, start: Point, end: Point) {
  const chart = app.page.locator("#chart1");
  const saved = app.page.waitForResponse(
    response =>
      response.request().method() === "POST" &&
      /\/northstar\/multicharts\/overlay\//.test(response.url())
  );
  await chart.click({ position: start });
  await chart.click({ position: end });
  await chart.click({ position: end });
  expect((await saved).ok()).toBeTruthy();
}

test.describe("图表功能测试", () => {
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
    await workerApp.makeChart(1, "PLAYBACK", ["螺纹钢指数"], ["15m"]);
    await expect(workerApp.page.locator("#chart1")).toBeVisible();
  });

  test("能创建一个画线，并且能持久化", async ({ workerApp: app }) => {
    await app.page.waitForTimeout(1_000);
    await menu(app, "清空画线");
    await app.page.waitForTimeout(500);
    const start = { x: 300, y: 500 };
    const end = { x: 650, y: 500 };
    await menu(app, "画线工具", "线", "线段");
    await drawLine(app, start, end);
    await expect(app.page.locator("#chart1 #overlayActionBar")).toBeVisible();
    await app.page.waitForTimeout(500);
    await app.makeChart(1, "PLAYBACK", ["螺纹钢指数"], ["15m"]);
    await app.page.waitForTimeout(1_000);
    await app.page.locator("#chart1").click({ position: { x: 475, y: 500 } });
    await expect(app.page.locator("#overlayActionBar")).toBeVisible();
  });

  test("能移除画线，并且能永久移除", async ({ workerApp: app }) => {
    const start = { x: 400, y: 400 };
    const end = { x: 700, y: 400 };
    await menu(app, "清空画线");
    await menu(app, "画线工具", "线", "线段");
    await drawLine(app, start, end);
    await expect(app.page.locator("#overlayActionBar")).toBeVisible();
    const removed = app.page.waitForResponse(
      response =>
        response.request().method() === "DELETE" &&
        /\/northstar\/multicharts\/overlay\/[^/]+$/.test(new URL(response.url()).pathname)
    );
    await app.page.locator("#btnRemoveOverlay").click();
    expect((await removed).ok()).toBeTruthy();
    await expect(app.page.locator("#overlayActionBar")).toBeHidden();
    await app.page.waitForTimeout(500);
    await app.page.locator("#btnRefresh").click();
    await app.page.waitForTimeout(500);
    await app.makeChart(1, "PLAYBACK", ["螺纹钢指数"], ["15m"]);
    await app.page.waitForTimeout(500);
    await app.page.locator("#chart1").click({ position: start });
    await expect(app.page.locator("#overlayActionBar")).toBeHidden();
  });

  test("能实现连续画线", async ({ workerApp: app }) => {
    await menu(app, "清空画线");
    await app.page.waitForTimeout(500);
    await menu(app, "连续画线");
    await app.page.waitForTimeout(500);
    await menu(app, "画线工具", "线", "线段");
    await app.page.waitForTimeout(500);
    const lines = [
      { start: { x: 300, y: 350 }, end: { x: 450, y: 350 } },
      { start: { x: 500, y: 450 }, end: { x: 650, y: 450 } },
      { start: { x: 700, y: 550 }, end: { x: 850, y: 550 } }
    ];
    for (const line of lines) {
      await drawLine(app, line.start, line.end);
      await app.page.waitForTimeout(500);
    }
    await menu(app, "连续画线");
    for (const line of lines) {
      await app.page.locator("#chart1").click({
        position: {
          x: (line.start.x + line.end.x) / 2,
          y: (line.start.y + line.end.y) / 2
        }
      });
      await expect(app.page.locator("#overlayActionBar")).toBeVisible();
    }
  });

  test("能克隆一个画线", async ({ workerApp: app }) => {
    const originalStart = { x: 666, y: 300 };
    const originalEnd = { x: 888, y: 500 };
    await menu(app, "清空画线");
    await menu(app, "画线工具", "线", "线段");
    await drawLine(app, originalStart, originalEnd);
    await expect(app.page.locator("#overlayActionBar")).toBeVisible();
    await app.page.waitForTimeout(500);
    const cloned = app.page.waitForResponse(
      response =>
        response.request().method() === "POST" &&
        /\/northstar\/multicharts\/overlay\//.test(response.url())
    );
    await app.page.locator("#btnCloneOverlay").click();
    expect((await cloned).ok()).toBeTruthy();
    const response = await app.page.request.get(
      `/northstar/multicharts/overlay/${encodeURIComponent("rb0000@SHFE@FUTURES@PLAYBACK")}/15m`,
      { headers: await app.csrfHeaders() }
    );
    expect(response.ok()).toBeTruthy();
    const overlays = (await response.json()) as Array<{ id: string; points: unknown[] }>;
    expect(overlays).toHaveLength(2);
    expect(overlays[0].id).not.toBe(overlays[1].id);
    expect(overlays[0].points).not.toEqual(overlays[1].points);
  });

  test("能清空画线", async ({ workerApp: app }) => {
    await menu(app, "清空画线");
    await app.page.waitForTimeout(500);
    await menu(app, "连续画线");
    await app.page.waitForTimeout(500);
    await menu(app, "画线工具", "线", "线段");
    await app.page.waitForTimeout(500);
    const lines = [
      { start: { x: 300, y: 350 }, end: { x: 450, y: 350 } },
      { start: { x: 500, y: 450 }, end: { x: 650, y: 450 } },
      { start: { x: 700, y: 550 }, end: { x: 850, y: 550 } }
    ];
    for (const line of lines) {
      await drawLine(app, line.start, line.end);
      await app.page.waitForTimeout(500);
    }
    await menu(app, "连续画线");
    await menu(app, "清空画线");
    for (const line of lines) {
      await app.page.locator("#chart1").click({ position: line.start });
      await expect(app.page.locator("#overlayActionBar")).toBeHidden();
    }
  });

  test("能切换全屏模式", async ({ workerApp: app }) => {
    await app.page.locator("#btnRefresh").click();
    await menu(app, "全屏显示");
    const viewport = app.page.viewportSize();
    const fullscreen = await app.page.locator(".kline-container").boundingBox();
    expect(viewport).not.toBeNull();
    expect(fullscreen).not.toBeNull();
    expect(fullscreen!.width).toBeGreaterThan(viewport!.width - 2);
    expect(fullscreen!.height).toBeGreaterThan(viewport!.height - 2);
    await menu(app, "退出全屏");
    const normal = await app.page.locator(".kline-container").boundingBox();
    expect(normal!.width).toBeLessThan(viewport!.width);
    expect(normal!.height).toBeLessThan(viewport!.height);
  });

  test.afterAll(async ({ workerApp }) => {
    await workerApp.reset();
  });
});

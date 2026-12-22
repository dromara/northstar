import { expect, test, type NorthstarApp } from "../support/northstar";

test.describe.configure({ mode: "serial" });

type ChartData = {
  indicators: Array<{
    metadata: { specType?: string; placement: string };
  }>;
};

const chartDataResponse = (app: NorthstarApp, period: string) =>
  app.page.waitForResponse(
    response =>
      response.request().method() === "GET" &&
      new URL(response.url()).pathname.endsWith(`/${period}`) &&
      /\/northstar\/playback\/chart\//.test(new URL(response.url()).pathname)
  );

const menuItem = (app: NorthstarApp, label: string) =>
  app.page.locator(".mx-context-menu-item").filter({
    has: app.page.locator(":scope > .mx-item-row > span.label").getByText(label, { exact: true })
  });

async function openMenu(app: NorthstarApp, chartId = "#chart1") {
  await app.page.locator(chartId).click({ button: "right", position: { x: 500, y: 250 } });
  await expect(app.page.locator(".mx-context-menu").last()).toBeVisible();
}

async function menu(app: NorthstarApp, ...items: string[]) {
  await openMenu(app);
  for (const item of items) {
    await menuItem(app, item).click();
  }
}

async function expectMenuChecked(app: NorthstarApp, ...items: string[]) {
  await openMenu(app);
  for (const item of items.slice(0, -1)) {
    await menuItem(app, item).click();
  }
  await expect(menuItem(app, items[items.length - 1]).locator(".mx-checked-mark")).toBeVisible();
  await app.page.keyboard.press("Escape");
}

async function expectMenuDisabled(app: NorthstarApp, ...items: string[]) {
  await openMenu(app);
  for (const item of items.slice(0, -1)) {
    await menuItem(app, item).click();
  }
  await expect(menuItem(app, items[items.length - 1])).toHaveClass(/disabled/);
  await app.page.keyboard.press("Escape");
}

async function canvasSnapshot(app: NorthstarApp, chartId: string) {
  return app.page.locator(`${chartId} canvas`).evaluateAll(canvases =>
    canvases.map(canvas => {
      const element = canvas as HTMLCanvasElement;
      const data = element.toDataURL();
      let hash = 0;
      for (let index = 0; index < data.length; index++) {
        hash = (Math.imul(hash, 31) + data.charCodeAt(index)) | 0;
      }
      return `${element.width}x${element.height}:${hash}`;
    })
  );
}

async function dragChart(app: NorthstarApp, chartId: string, fromX: number, toX: number) {
  const canvas = app.page.locator(`${chartId} canvas`).first();
  const box = await canvas.boundingBox();
  expect(box).not.toBeNull();
  const y = Math.min(300, box!.height / 2);
  await app.page.mouse.move(box!.x + fromX, box!.y + y);
  await app.page.mouse.down();
  await app.page.mouse.move(box!.x + toX, box!.y + y, { steps: 10 });
  await app.page.mouse.up();
  await app.page.mouse.move(0, 0);
}

async function clickCandle(app: NorthstarApp, chartId: string) {
  const canvas = app.page.locator(`${chartId} canvas`).first();
  const point = await canvas.evaluate(element => {
    const chartCanvas = element as HTMLCanvasElement;
    const context = chartCanvas.getContext("2d");
    if (!context) return null;
    const pixels = context.getImageData(0, 0, chartCanvas.width, chartCanvas.height).data;
    for (let x = Math.floor(chartCanvas.width * 0.3); x < chartCanvas.width * 0.7; x++) {
      for (let y = 80; y < chartCanvas.height - 80; y++) {
        const offset = (y * chartCanvas.width + x) * 4;
        const red = pixels[offset];
        const green = pixels[offset + 1];
        const blue = pixels[offset + 2];
        if (pixels[offset + 3] > 200 && green > 100 && red < 80 && blue < 180) {
          return {
            x: (x * chartCanvas.clientWidth) / chartCanvas.width,
            y: (y * chartCanvas.clientHeight) / chartCanvas.height
          };
        }
      }
    }
    return null;
  });
  expect(point).not.toBeNull();
  await canvas.click({ position: point!, force: true });
}

async function selectToolbarOption(app: NorthstarApp, group: number, option: string) {
  const dropdown = app.page.locator("#chart1 #menuBar > .el-dropdown").nth(group);
  await dropdown.hover();
  const menu = app.page.locator(".el-dropdown-menu:visible").last();
  await expect(menu).toBeVisible();
  await menu.getByText(option, { exact: true }).click();
  await expect(app.page.locator(`#chart1 #menuBar button[title="${option}"]`)).toBeVisible();
  await app.page.locator("#chart1").click({ button: "right", position: { x: 900, y: 600 } });
  await app.page.waitForTimeout(350);
}

test.describe("多图同列交互测试", () => {
  test.beforeAll(async ({ workerApp: app }) => {
    await app.page.reload();
    await app.login();
    await app.newMarketGateway(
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
    await app.makeChart(2, "PLAYBACK", ["螺纹钢指数"], ["15m", "1h"]);
    await expect(app.page.locator("#chart1 .chart-loading")).toHaveCount(0);
    await expect(app.page.locator("#chart2 .chart-loading")).toHaveCount(0);
  });

  test("右键菜单可切换图表周期和三种蜡烛图类型", async ({ workerApp: app }) => {
    const changed = chartDataResponse(app, "30m");
    await menu(app, "图表周期", "30m");
    expect((await changed).ok()).toBeTruthy();
    await expect(app.page.locator("#chart1 .chart-loading")).toHaveCount(0);
    await expectMenuDisabled(app, "图表周期", "30m");
    await expectMenuChecked(app, "图表周期", "30m");

    for (const type of ["面积图", "OHLC", "蜡烛图"]) {
      await menu(app, "蜡烛图类型", type);
      await expectMenuDisabled(app, "蜡烛图类型", type);
    }

    const restored = chartDataResponse(app, "15m");
    await menu(app, "图表周期", "15m");
    expect((await restored).ok()).toBeTruthy();
  });

  test("右键菜单可增删主图与副图指标并获取对应指标序列", async ({ workerApp: app }) => {
    const addMain = chartDataResponse(app, "15m");
    await menu(app, "主图指标", "MA（移动均线）");
    const mainData = (await (await addMain).json()) as ChartData;
    expect(
      mainData.indicators.some(
        indicator => indicator.metadata.specType === "MA" && indicator.metadata.placement === "MAIN"
      )
    ).toBeTruthy();
    await expectMenuChecked(app, "主图指标", "MA（移动均线）");

    const panesBefore = await app.page.locator("#chart1 canvas").count();
    const addSub = chartDataResponse(app, "15m");
    await menu(app, "副图指标", "MACD（均线收敛背离指标）");
    const subData = (await (await addSub).json()) as ChartData;
    const macdLines = subData.indicators.filter(
      indicator => indicator.metadata.specType === "MACD" && indicator.metadata.placement === "SUB"
    );
    expect(macdLines.length).toBeGreaterThanOrEqual(3);
    await expect
      .poll(() => app.page.locator("#chart1 canvas").count())
      .toBeGreaterThan(panesBefore);
    await expectMenuChecked(app, "副图指标", "MACD（均线收敛背离指标）");

    const removeMain = chartDataResponse(app, "15m");
    await menu(app, "主图指标", "MA（移动均线）");
    const withoutMain = (await (await removeMain).json()) as ChartData;
    expect(
      withoutMain.indicators.some(indicator => indicator.metadata.specType === "MA")
    ).toBeFalsy();

    const removeSub = chartDataResponse(app, "15m");
    await menu(app, "副图指标", "MACD（均线收敛背离指标）");
    const withoutSub = (await (await removeSub).json()) as ChartData;
    expect(
      withoutSub.indicators.some(indicator => indicator.metadata.specType === "MACD")
    ).toBeFalsy();
    await expect.poll(() => app.page.locator("#chart1 canvas").count()).toBe(panesBefore);
  });

  test("右键菜单可隐藏显示画线、切换连续画线并跳至最新价", async ({ workerApp: app }) => {
    await menu(app, "画线工具", "线", "线段");
    const chart = app.page.locator("#chart1");
    const saved = app.page.waitForResponse(
      response =>
        response.request().method() === "POST" &&
        /\/northstar\/multicharts\/overlay\//.test(response.url())
    );
    await chart.click({ position: { x: 300, y: 350 } });
    await chart.click({ position: { x: 450, y: 350 } });
    await chart.click({ position: { x: 450, y: 350 } });
    expect((await saved).ok()).toBeTruthy();
    await expect(app.page.locator("#chart1 #overlayActionBar")).toBeVisible();

    await menu(app, "隐藏画线");
    await openMenu(app);
    await expect(menuItem(app, "显示画线")).toBeVisible();
    await app.page.keyboard.press("Escape");
    await menu(app, "显示画线");
    await openMenu(app);
    await expect(menuItem(app, "隐藏画线")).toBeVisible();
    await app.page.keyboard.press("Escape");

    await menu(app, "连续画线");
    await expectMenuChecked(app, "连续画线");
    await menu(app, "连续画线");

    const cleared = app.page.waitForResponse(
      response =>
        response.request().method() === "DELETE" &&
        /\/northstar\/multicharts\/overlays\//.test(response.url())
    );
    await menu(app, "清空画线");
    expect((await cleared).ok()).toBeTruthy();
    await app.page.waitForTimeout(1_000);

    const latest = await canvasSnapshot(app, "#chart1");
    await dragChart(app, "#chart1", 700, 400);
    await app.page.waitForTimeout(800);
    const dragged = await canvasSnapshot(app, "#chart1");
    expect(dragged).not.toEqual(latest);
    await menu(app, "跳至最新价");
    await expect.poll(() => canvasSnapshot(app, "#chart1")).not.toEqual(dragged);
  });

  test("右键画线交易入口在未选择账户时均给出明确提示", async ({ workerApp: app }) => {
    for (const direction of ["多头", "空头"]) {
      for (const action of ["交易计划", "止盈", "止损"]) {
        await menu(app, "画线交易", direction, action);
        await expect(
          app.page
            .locator(".el-message--warning")
            .filter({ hasText: "画线交易前，需要先在交易面板指定一个交易账户" })
            .last()
        ).toBeVisible();
      }
    }
  });

  test("全屏工具栏的画线、状态、截图、周期切换和退出功能正常", async ({ workerApp: app }) => {
    await menu(app, "全屏显示");
    await expect(app.page.locator("#chart1")).toHaveClass(/fullScreen/);
    await expect(app.page.locator("#chart1 #menuBar")).toBeVisible();
    await expect(app.page.locator("#chart1 #periodBar")).toBeVisible();

    for (const [group, option] of [
      [0, "直线"],
      [1, "价格通道线"],
      [2, "圆型"],
      [3, "三浪"],
      [4, "范围统计"]
    ] as const) {
      await selectToolbarOption(app, group, option);
    }
    await app.page.locator('#chart1 #menuBar button[title="文字"]').click();
    await app.page.locator("#chart1").click({ button: "right", position: { x: 900, y: 600 } });
    await app.page.waitForTimeout(350);

    await selectToolbarOption(app, 0, "线段");
    await app.page.locator('#chart1 #menuBar button[title="线段"]').click();
    const chart = app.page.locator("#chart1");
    const saved = app.page.waitForResponse(
      response =>
        response.request().method() === "POST" &&
        /\/northstar\/multicharts\/overlay\//.test(response.url())
    );
    await chart.click({ position: { x: 500, y: 400 } });
    await chart.click({ position: { x: 800, y: 450 } });
    await chart.click({ position: { x: 800, y: 450 } });
    expect((await saved).ok()).toBeTruthy();
    await expect(app.page.locator("#chart1 #overlayActionBar")).toBeVisible();

    await app.page.locator('#chart1 #menuBar button[title="隐藏画线"]').click();
    await expect(app.page.locator('#chart1 #menuBar button[title="显示画线"]')).toBeVisible();
    await app.page.locator('#chart1 #menuBar button[title="显示画线"]').click();
    await expect(app.page.locator('#chart1 #menuBar button[title="隐藏画线"]')).toBeVisible();

    const keepDrawing = app.page.locator('#chart1 #menuBar button[title="连续画线"]');
    await keepDrawing.click();
    await expect
      .poll(() => keepDrawing.evaluate(element => getComputedStyle(element).backgroundColor))
      .not.toBe("rgba(0, 0, 0, 0)");
    await expect(keepDrawing).toHaveCSS("color", "rgb(0, 0, 0)");
    await keepDrawing.click();
    await expect(keepDrawing).toHaveCSS("background-color", "rgba(0, 0, 0, 0)");

    await app.page.locator('#chart1 #menuBar button[title="清空画线"]').click();
    await expect(app.page.locator("#chart1 #overlayActionBar")).toBeHidden();

    const downloaded = app.page.waitForEvent("download");
    await app.page.locator('#chart1 #menuBar button[title="屏幕截图"]').click();
    const download = await downloaded;
    expect(download.suggestedFilename()).toContain("螺纹钢指数");
    expect(await download.failure()).toBeNull();

    const changed = chartDataResponse(app, "1h");
    await app.page.locator("#chart1 #periodBar").getByText("1h", { exact: true }).click();
    expect((await changed).ok()).toBeTruthy();
    await expect(
      app.page.locator("#chart1 #periodBar .el-button--primary").filter({ hasText: "1h" })
    ).toBeVisible();
    const restored = chartDataResponse(app, "15m");
    await app.page.locator("#chart1 #periodBar").getByText("15m", { exact: true }).click();
    expect((await restored).ok()).toBeTruthy();

    await app.page.locator('#chart1 #menuBar button[title="退出全屏"]').click();
    await expect(app.page.locator("#chart1")).not.toHaveClass(/fullScreen/);
    await expect(app.page.locator("#chart1 #menuBar")).toHaveCount(0);
  });

  test("联动图源滚动和点击会同步目标图表，取消联动后互不影响", async ({ workerApp: app }) => {
    await menu(app, "联动图源");
    await expectMenuChecked(app, "联动图源");
    await app.page.waitForTimeout(2_100);

    const beforeScroll = await canvasSnapshot(app, "#chart2");
    const sourceBeforeScroll = await canvasSnapshot(app, "#chart1");
    await dragChart(app, "#chart1", 150, 850);
    await expect.poll(() => canvasSnapshot(app, "#chart1")).not.toEqual(sourceBeforeScroll);
    await expect.poll(() => canvasSnapshot(app, "#chart2")).not.toEqual(beforeScroll);
    await expect(app.page.locator("#chart2 .chart-loading")).toHaveCount(0);

    await app.page.waitForTimeout(2_100);
    const beforeClick = await canvasSnapshot(app, "#chart2");
    await clickCandle(app, "#chart1");
    await app.page.mouse.move(0, 0);
    await expect.poll(() => canvasSnapshot(app, "#chart2")).not.toEqual(beforeClick);

    await menu(app, "联动图源");
    await app.page.waitForTimeout(2_100);
    const unlinked = await canvasSnapshot(app, "#chart2");
    await dragChart(app, "#chart1", 400, 700);
    await app.page.waitForTimeout(1_000);
    expect(await canvasSnapshot(app, "#chart2")).toEqual(unlinked);
  });

  test.afterAll(async ({ workerApp: app }) => {
    await app.reset();
  });
});

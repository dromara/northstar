import { expect, test, type NorthstarApp } from "../support/northstar";

test.describe.configure({ mode: "serial" });

const preStartDate = "2024-08-01";
const startDate = "2024-09-02";
const endDate = "2024-09-06";
const startOfDay = (date: string) => new Date(`${date}T00:00:00`).getTime();

async function openPlaybackPanel(app: NorthstarApp) {
  const menu = await app.openGatewayMenu("PLAYBACK");
  await menu.getByText("回放", { exact: true }).click();
  await expect(app.page.locator(".playback-panel")).toBeVisible();
}

test.describe("PLAYBACK网关回放测试", () => {
  test.beforeAll(async ({ workerApp }) => {
    await workerApp.login();
    await workerApp.newMarketGateway(
      "PLAYBACK",
      ["螺纹钢指数"],
      {
        preStartDate,
        startDate,
        endDate,
        precision: "低",
        speed: "极速"
      },
      "螺纹钢指数"
    );
    await expect(await workerApp.getGateway("PLAYBACK")).toBeVisible();
  });

  test.beforeEach(async ({ app }) => {
    await app.login();
  });

  test("回放预热正常：预加载后状态推进到PRELOADED，时间线定位到回放开始日", async ({ page, app }) => {
    test.setTimeout(360_000);
    const initial = await app.playbackStatus();
    expect(initial.state).toBe("INITIAL");
    expect(initial.playingTimestamp).toBe(startOfDay(preStartDate));
    await openPlaybackPanel(app);
    await page.locator('.playback-panel [title="数据预加载"]').click();
    await app.waitPlaybackState("PRELOADED");
    const preloaded = await app.playbackStatus();
    expect(preloaded.playingTimestamp).toBeGreaterThanOrEqual(startOfDay(startDate));
    expect(preloaded.playingTimestamp).toBeLessThan(startOfDay(startDate) + 86_400_000);
    await expect(page.locator(".playback-panel .el-date-editor input")).toHaveValue(new RegExp(startDate));
  });

  test("历史回放正常：从PRELOADED启动后能自动回放至FINISHED", async ({ page, app }) => {
    test.setTimeout(360_000);
    await openPlaybackPanel(app);
    await page.locator('.playback-panel [title="开始回放"]').click();
    await app.waitPlaybackState("FINISHED");
    expect((await app.playbackStatus()).playingTimestamp).toBeGreaterThanOrEqual(startOfDay(endDate));
    await expect(page.locator('.playback-panel [title="数据预加载"]')).toBeDisabled();
  });

  test("逐K回放符合预期：每次推进一根K线且不改变回放状态", async ({ page, app }) => {
    test.setTimeout(360_000);
    await openPlaybackPanel(app);
    await page.locator('.playback-panel [title="状态重置"]').click();
    await app.waitPlaybackState("INITIAL");
    await page.locator('.playback-panel [title="数据预加载"]').click();
    await app.waitPlaybackState("PRELOADED");
    const timestamp0 = (await app.playbackStatus()).playingTimestamp;
    const nextResponse = page.waitForResponse(response =>
      /\/northstar\/playback\/next\/[^/]+$/.test(new URL(response.url()).pathname)
    );
    await page.locator('.playback-panel [title="逐K回放"]').click();
    const next = await nextResponse;
    expect(next.status(), await next.text()).toBe(200);
    await app.waitPlaybackTimestampAfter(timestamp0);
    const status1 = await app.playbackStatus();
    expect(status1.state).toBe("PRELOADED");
    await page.locator('.playback-panel [title="逐K回放"]').click();
    await app.waitPlaybackTimestampAfter(status1.playingTimestamp);
    const status2 = await app.playbackStatus();
    expect(status2.state).toBe("PRELOADED");
    expect(status2.playingTimestamp - status1.playingTimestamp).toBe(60_000);
  });

  test("状态重置正常：重置后回到INITIAL，时间线回到预热起始日", async ({ page, app }) => {
    await openPlaybackPanel(app);
    await page.locator('.playback-panel [title="状态重置"]').click();
    await app.waitPlaybackState("INITIAL");
    expect((await app.playbackStatus()).playingTimestamp).toBe(startOfDay(preStartDate));
    await expect(page.locator('.playback-panel [title="数据预加载"]')).toBeEnabled();
  });

  test.afterAll(async ({ workerApp }) => {
    await workerApp.reset();
  });
});

import { expect, type NorthstarApp } from "./northstar";

export async function prepareRlGateway(app: NorthstarApp) {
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
}

export function rlTaskRow(app: NorthstarApp) {
  return app.page.locator(".el-table__row").filter({ hasText: "dqn-demo" }).first();
}

export async function createRlTask(app: NorthstarApp) {
  await app.goto("/module/rl/training");
  await app.page.locator("#btnNewRLTask").click();
  await app.selectOption("optRLStrategy", "RL测试策略");
  await expect(app.selectRoot("optRLModel")).not.toHaveClass(/is-disabled/);
  await app.searchAndSelect("optRLContracts", "螺纹钢指数");
  for (const [id, value] of [
    ["txtRLTrainStart", "2024-05-01"],
    ["txtRLValidationStart", "2024-07-01"]
  ]) {
    await app.page.locator(`#${id}`).fill(value);
    await app.page.locator(`#${id}`).press("Enter");
  }
  await app.page.locator("#txtRLTotalRounds").fill("2");
  await app.page.locator("#txtRLEpisodesPerRound").fill("2");
  await app.page.locator("#btnSubmitRLTask").click();
  await expect(rlTaskRow(app)).toBeVisible();
}

export async function openRlTaskDetail(app: NorthstarApp) {
  await app.goto("/module/rl/training");
  await rlTaskRow(app).getByText("详情", { exact: true }).click();
  await expect(app.page.getByText("版本演进", { exact: true })).toBeVisible();
}

export async function loadAndStartRlTask(app: NorthstarApp) {
  await app.goto("/module/rl/training");
  await expect(rlTaskRow(app)).toBeVisible();
  if (await rlTaskRow(app).getByText("加载数据").count()) {
    await rlTaskRow(app).getByText("加载数据").first().click({ force: true });
    await expect(rlTaskRow(app).getByText("待训练", { exact: true })).toBeVisible({
      timeout: 120_000
    });
    await rlTaskRow(app).getByText("开始训练", { exact: true }).click({ force: true });
    await app.page.waitForTimeout(2_000);
  }
}

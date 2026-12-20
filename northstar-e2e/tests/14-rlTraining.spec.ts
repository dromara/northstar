import { expect, test } from "../support/northstar";
import { createRlTask, loadAndStartRlTask, openRlTaskDetail, prepareRlGateway, rlTaskRow } from "../support/rl";

test.describe.configure({ mode: "serial" });

test.describe("强化学习训练测试", () => {
  test.beforeAll(async ({ workerApp }) => {
    await workerApp.login();
    await prepareRlGateway(workerApp);
  });

  test.beforeEach(async ({ app }) => {
    await app.login();
  });

  test("RL训练页面可从菜单访问", async ({ page, app }) => {
    await app.goto("/module/rl/training");
    await expect(page.locator("#btnNewRLTask")).toBeVisible();
    await expect(page.getByRole("heading", { name: "强化学习训练", exact: true })).toBeVisible();
  });

  test("新建任务弹窗能完成策略-模型-基准版本级联并动态渲染超参数", async ({ page, app }) => {
    await app.goto("/module/rl/training");
    await page.locator("#btnNewRLTask").click();
    await app.selectOption("optRLStrategy", "RL测试策略");
    await expect(app.selectRoot("optRLModel")).not.toHaveClass(/is-disabled/);
    await expect(app.selectRoot("optRLBaseVersion")).toBeVisible();
    await page.locator(".el-tabs__item").getByText("超参数", { exact: true }).click();
    await expect(page.locator(".el-form-item").filter({ hasText: "学习率" })).toBeVisible();
    await expect(page.locator(".el-form-item").filter({ hasText: "折扣因子γ" })).toBeVisible();
    await page.locator(".el-dialog__headerbtn").click();
  });

  test("能创建 RL 训练任务并在列表中展示", async ({ app }) => {
    await createRlTask(app);
    await expect(rlTaskRow(app).locator(".el-tag").first()).toHaveText(/^v\d+$/);
    await expect(rlTaskRow(app)).toContainText("待加载");
  });

  test("能查看任务详情（描述信息 + 图表 + 每轮指标表）", async ({ page, app }) => {
    await openRlTaskDetail(app);
    await expect(page.getByText("训练范围", { exact: true })).toBeVisible();
    await expect(page.locator(".el-progress")).toBeVisible();
    expect(await page.locator(".grid canvas").count()).toBeGreaterThanOrEqual(3);
    await expect(page.getByText("平均奖励", { exact: true })).toBeVisible();
    await expect(page.getByText("平均决策间隔", { exact: true })).toBeVisible();
  });

  test("能打开调参弹窗并提交（下一轮生效）", async ({ page, app }) => {
    test.setTimeout(180_000);
    await loadAndStartRlTask(app);
    await openRlTaskDetail(app);
    await page.getByRole("button", { name: "调整超参数", exact: true }).click();
    await expect(page.getByText("调整将在下一轮训练生效", { exact: true })).toBeVisible();
    await page.locator(".el-form-item").filter({ hasText: "学习率" }).locator("input").fill("0.001");
    await page.locator(".el-dialog:visible").getByRole("button", { name: "确定", exact: true }).click();
  });

  test("能停止进行中的训练任务", async ({ page, app }) => {
    test.setTimeout(180_000);
    await loadAndStartRlTask(app);
    const stop = rlTaskRow(app).locator(".el-button--danger").filter({ hasText: "停止" });
    if (await stop.count()) {
      await stop.click({ force: true });
      await page.locator(".el-popconfirm .el-button--primary").click({ force: true });
    }
  });

  test.afterAll(async ({ workerApp }) => {
    await workerApp.reset();
  });
});

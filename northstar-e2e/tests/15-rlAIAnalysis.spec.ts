import { expect, test } from "../support/northstar";
import { createRlTask, openRlTaskDetail, prepareRlGateway } from "../support/rl";

test.describe.configure({ mode: "serial" });

test.describe("强化学习AI分析测试", () => {
  test.beforeAll(async ({ workerApp }) => {
    await workerApp.login();
    await prepareRlGateway(workerApp);
  });

  test.beforeEach(async ({ app }) => {
    await app.login();
  });

  test("能创建 RL 训练任务作为分析用例的载体", async ({ app }) => {
    await createRlTask(app);
  });

  test("详情页应渲染 AI 分析数据卡片与各分析页签", async ({ page, app }) => {
    await openRlTaskDetail(app);
    await expect(page.getByText("AI 分析数据", { exact: true })).toBeVisible();
    for (const tab of ["AI 分析工作区", "训练健康度", "合约表现", "实验上下文", "分析反馈"]) {
      await expect(page.locator(".el-tabs__item").getByText(tab, { exact: true })).toBeVisible();
    }
    for (const text of [
      "数据不足",
      "分析范围",
      "数据就绪度与限制",
      "训练轮次",
      "尚未生成 AI 报告",
      "分析边界"
    ]) {
      await expect(page.getByText(text).first()).toBeVisible();
    }
    await expect(page.locator("#rl-ai-analysis")).toBeDisabled();
    await page.locator(".el-tabs__item").getByText("训练健康度", { exact: true }).click();
    await expect(page.getByText("暂无训练指标，开始训练后可查看分析数据", { exact: true })).toBeVisible();
    await page.locator(".el-tabs__item").getByText("实验上下文", { exact: true }).click();
    await expect(page.getByText("数据快照", { exact: true })).toBeVisible();
    await expect(page.getByText("参数变更历史", { exact: true })).toBeVisible();
  });

  test("未配置大模型平台时降级为只读提示并禁用 AI 操作", async ({ page, app }) => {
    await page.route("**/northstar/rl/analysis/capability", route =>
      route.fulfill({ json: { defaultProvider: null, providers: [] } })
    );
    await openRlTaskDetail(app);
    await expect(page.getByText("未配置可用的大模型平台，请设置任一平台的 API Key 环境变量", { exact: true })).toBeVisible();
    await expect(page.locator("#rl-ai-analysis")).toBeDisabled();
    await expect(page.locator("#rl-ai-chat")).toBeDisabled();
    await expect(page.locator(".selector-provider")).toHaveCount(0);
  });

  test("有可用平台时可通过指标问答弹窗完成一轮对话", async ({ page, app }) => {
    await page.route("**/northstar/rl/analysis/capability", route =>
      route.fulfill({
        json: {
          defaultProvider: "KIMI",
          providers: [
            {
              provider: "KIMI",
              displayName: "Kimi",
              defaultModel: "kimi-e2e-stub",
              configuredModel: "kimi-e2e-stub"
            }
          ]
        }
      })
    );
    await page.route("**/northstar/rl/analysis/providers/KIMI/models", route =>
      route.fulfill({
        json: {
          provider: "KIMI",
          models: ["kimi-e2e-stub", "kimi-e2e-long"],
          configuredModel: "kimi-e2e-stub",
          fallback: false
        }
      })
    );
    const detailResponse = page.waitForResponse(response => {
      const path = new URL(response.url()).pathname;
      return response.request().method() === "GET" && /\/northstar\/rl\/training\/[^/]+$/.test(path);
    });
    await openRlTaskDetail(app);
    const detail = (await (await detailResponse).json()) as Record<string, unknown>;
    const now = Date.now();
    await page.route("**/northstar/rl/training/*/analysis/chat", async route => {
      const request = route.request();
      expect(request.method()).toBe("POST");
      await route.fulfill({
        json: {
          ...detail,
          analysisMessages: [
            {
              messageId: "e2e-msg-user",
              role: "USER",
              content: "如何理解 loss？",
              createdAt: now,
              basedOnRound: 0
            },
            {
              messageId: "e2e-msg-assistant",
              role: "ASSISTANT",
              content: "离线问答回答",
              createdAt: now + 1,
              provider: "KIMI",
              model: "kimi-e2e-stub",
              basedOnRound: 0,
              usage: { promptTokens: 50, completionTokens: 25, totalTokens: 75 },
              reasoningContent: "离线思考过程"
            }
          ]
        }
      });
    });
    await expect(page.locator(".selector-provider")).toBeVisible();
    await expect(page.locator(".selector-model")).toBeVisible();
    await expect(page.locator("#rl-ai-chat")).toBeEnabled();
    await expect(page.locator("#rl-ai-analysis")).toBeDisabled();
    await page.locator("#rl-ai-chat").click();
    await expect(page.locator("#rl-ai-chat-dialog")).toBeVisible();
    await expect(page.getByText("如何解读 loss 和 TD error？", { exact: true })).toBeVisible();
    await expect(page.locator("#rl-ai-chat-send")).toBeDisabled();
    await expect(page.getByText("尚无对话，可直接询问指标含义，无需先生成报告", { exact: true })).toBeVisible();
    await page.locator("#rl-ai-chat-dialog textarea").fill("如何理解 loss？");
    await page.locator("#rl-ai-chat-send").click();
    await expect(page.locator(".message-bubble").filter({ hasText: "如何理解 loss？" })).toBeVisible();
    await expect(page.locator(".message-bubble").filter({ hasText: "离线问答回答" })).toBeVisible();
    await expect(page.getByText("75 tokens", { exact: true })).toBeVisible();
    await expect(page.getByText("累计 75 tokens", { exact: true })).toBeVisible();
    await page.getByText("查看思考过程", { exact: true }).click();
    await expect(page.locator(".reasoning-content")).toContainText("离线思考过程");
    await expect(page.locator("#rl-ai-chat-send")).toBeDisabled();
    await page.locator("#rl-ai-chat-dialog .el-dialog__headerbtn").click();
  });

  test("能在分析反馈页签手动记录建议并更新采纳决策", async ({ page, app }) => {
    const suggestion = "E2E验证建议：降低学习率至0.001";
    await openRlTaskDetail(app);
    await page.locator(".el-tabs__item").getByText("分析反馈", { exact: true }).click();
    await page.getByRole("button", { name: "记录建议", exact: true }).click();
    await page.locator(".el-dialog:visible textarea").first().fill(suggestion);
    await page.locator(".el-dialog:visible .el-form-item").filter({ hasText: "参数" }).locator("input").fill("lr");
    await page.locator(".el-dialog:visible").getByRole("button", { name: "确定", exact: true }).click();
    const row = page.locator(".el-table__row").filter({ hasText: suggestion });
    await expect(row).toContainText("待处理");
    await row.getByText("修改", { exact: true }).click();
    await page.locator(".el-dialog:visible .el-form-item").filter({ hasText: "采纳决策" }).locator(".el-select").click();
    await page.locator(".el-select-dropdown:visible").getByText("已采纳", { exact: true }).click();
    await page.locator(".el-dialog:visible").getByRole("button", { name: "确定", exact: true }).click();
    await expect(row).toContainText("已采纳");
  });

  test.afterAll(async ({ workerApp }) => {
    await workerApp.reset();
  });
});

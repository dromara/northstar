import { expect, test } from "../support/northstar";

test.describe.configure({ mode: "serial" });

const stoppedActions = ["启用", "修改", "复制", "运行时状态", "查看日志", "重置", "移除"];
const enabledActions = ["停用", "复制", "运行时状态", "查看日志", "重置"];

test.describe("模组管理测试", () => {
  test.beforeAll(async ({ workerApp }) => {
    await workerApp.login();
    await workerApp.newMarketGateway("SIM", ["模拟合约9901", "模拟合约9902", "模拟合约9903"]);
    await workerApp.newTradeGateway("SIM", "模拟账户", "SIM");
    await workerApp.moneyIO("模拟账户", 1999999);
    await workerApp.connectGateway("模拟账户");
  });

  test.beforeEach(async ({ app }) => {
    await app.login();
  });

  test("不提供名称、策略、账户、合约，无法创建模组", async ({ app }) => {
    await app.createModule({
      name: " ",
      initBalance: 1111111,
      weeksOfDataForPreparation: 2,
      bindedAccounts: null,
      bindedContracts: null,
      strategySetting: null
    });
    for (const message of ["模组名称不能为空", "模组策略未设置", "模组账户未设置", "模组合约未设置"]) {
      await app.catchErrorMessage(message);
    }
  });

  test("能创建一个模组，然后在模组列表能找到这个模组", async ({ app }) => {
    await app.createModule({
      name: "测试模组",
      initBalance: 1111111,
      usage: "回测",
      bindedAccounts: ["模拟账户"],
      bindedContracts: [{ name: "模拟合约9901" }],
      strategySetting: {
        name: "指标策略",
        settings: [{ name: "indicatorSymbol", value: "sim9901@SHFE@FUTURES" }]
      }
    });
    await expect(await app.getModule("测试模组")).toBeVisible();
  });

  test("能查看这个模组的信息，信息都正确且没有空项", async ({ page, app }) => {
    await app.moduleAction("测试模组", "修改");
    await expect(page.locator("#txtName")).toHaveValue("测试模组");
    await expect(page.locator("#txtInitBalance")).toHaveValue("1111111");
    await expect(app.selectRoot("optUsage")).toContainText("回测");
    await expect(app.selectRoot("optType")).toContainText("投机");
    await expect(app.selectRoot("optClosingPolicy")).toContainText("先开先平");
    await expect(page.locator("#txtCacheSize")).toHaveValue("500");
    await expect(page.locator("#txtDefaultVol")).toHaveValue("1");
    await page.locator("#tabStrategy").click();
    await expect(page.locator("#popModuleForm")).toContainText("指标策略");
    await page.locator("#tabAccounts").click();
    await expect(app.selectRoot("optAccounts")).toContainText("模拟账户");
    await expect(app.selectRoot("optContracts")).toContainText("模拟合约9901");
  });

  test("能复制一个模组，除了模组名称外，其他模组信息与原有模组一样", async ({ page, app }) => {
    await app.moduleAction("测试模组", "复制");
    await page.locator("#txtName").fill("回测模组");
    await app.selectOption("optUsage", "回测");
    await page.locator("#btnSaveModule").click();
    await expect(await app.getModule("回测模组")).toBeVisible();
    await expect(await app.getModule("测试模组")).toBeVisible();
  });

  test("能移除一个模组", async ({ page, app }) => {
    await app.moduleAction("回测模组", "移除");
    await page.locator(".el-message-box__btns").getByText("确定", { exact: true }).click();
    await expect(await app.getModule("回测模组")).toHaveCount(0);
  });

  test("无法创建同名的模组，提示“已经存在，不能重复创建”", async ({ app }) => {
    await app.createModule({
      name: "测试模组",
      initBalance: 1111111,
      weeksOfDataForPreparation: 2,
      bindedAccounts: ["模拟账户"],
      bindedContracts: [{ name: "模拟合约9901" }],
      strategySetting: {
        name: "指标策略",
        settings: [{ name: "indicatorSymbol", value: "sim9901@SHFE@FUTURES" }]
      }
    });
    await app.catchErrorMessage("已经存在，不能重复创建");
  });

  for (const [usage, firstState, firstActions, action, secondState, secondActions] of [
    ["回测", "已停用", stoppedActions, "启用", "已启用", enabledActions],
    ["模拟盘", "已停用", stoppedActions, "启用", "已启用", enabledActions]
  ] as const) {
    if (usage === "模拟盘") {
      test("能修改一个模组的信息，其中模组名称、交易策略不允许被修改，把模组修改为模拟盘", async ({ app }) => {
        await expect(await app.getModule("测试模组")).toContainText("回测");
        await app.moduleAction("测试模组", "修改");
        await app.selectOption("optUsage", "模拟盘");
        await app.page.locator("button#btnUpdateModule").click();
        await expect(await app.getModule("测试模组")).toContainText("模拟盘");
      });
    }

    test(`${usage}模组处于停用状态时，操作栏应该显示完整操作`, async ({ app }) => {
      await expect(await app.getModule("测试模组")).toContainText(firstState);
      const menu = await app.openModuleMenu("测试模组");
      for (const item of firstActions) {
        await expect(menu.getByText(item, { exact: true })).toBeVisible();
      }
    });

    test(`点击启用${usage}模组，模组会切换到已启用状态`, async ({ app }) => {
      await app.moduleAction("测试模组", action);
      await expect(await app.getModule("测试模组")).toContainText(secondState);
    });

    test(`${usage}模组处于启用状态时，操作栏应该显示运行操作`, async ({ app }) => {
      const menu = await app.openModuleMenu("测试模组");
      for (const item of secondActions) {
        await expect(menu.getByText(item, { exact: true })).toBeVisible();
      }
      await app.page.keyboard.press("Escape");
    });

    if (usage === "回测") {
      test("点击停用模组，模组会切换到“已停用”状态", async ({ app }) => {
        await app.moduleAction("测试模组", "停用");
        await expect(await app.getModule("测试模组")).toContainText("已停用");
      });

      test("能跳转到模组日志界面，所显示的内容正确", async ({ page, app }) => {
        await app.moduleAction("测试模组", "查看日志");
        await expect(page).toHaveURL(new RegExp(`/logging/module\\?moduleName=${encodeURI("测试模组")}`));
        await expect(page.locator("#txtLogContent")).toContainText("测试模组");
      });
    }
  }

  test.afterAll(async ({ workerApp }) => {
    await workerApp.reset();
  });
});

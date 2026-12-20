import { expect, test } from "../support/northstar";

test.describe.configure({ mode: "serial" });

test.describe("网关管理测试", () => {
  test.beforeEach(async ({ app }) => {
    await app.login();
  });

  test("用户能正常创建一个SIM行情网关，并绑定合约", async ({ app }) => {
    await app.newMarketGateway("SIM", ["模拟合约9902", "模拟合约9903"]);
    await expect(await app.getGateway("SIM")).toBeVisible();
  });

  test("用户创建网关重名时，提示“网关XX已存在，不能重复创建”", async ({ app }) => {
    await app.newMarketGateway("SIM", [], null, undefined, false);
    await app.catchErrorMessage("不能重复创建");
  });

  test("用户能正常创建一个SIM账户网关", async ({ app }) => {
    await app.newTradeGateway("SIM", "模拟账户", "SIM");
    await expect(await app.getGateway("模拟账户")).toBeVisible();
  });

  test("用户能正常对模拟账户进行入金", async ({ page, app }) => {
    await app.connectGateway("模拟账户");
    await app.moneyIO("模拟账户", 55555);
    await expect(page.locator("#simBalance")).toContainText("55,555");
    await app.toggleTradePanel();
    await app.selectOption("optAccountId", "模拟账户");
    await expect(page.locator("#accBalance")).toContainText("55,555");
    await app.disconnectGateway("模拟账户");
  });

  test("用户能正常对模拟账户进行出金", async ({ page, app }) => {
    await app.moneyIO("模拟账户", -1555);
    await expect(page.locator("#simBalance")).toContainText("54,000");
  });

  test("用户能正常创建一个PLAYBACK行情网关，并不绑定合约", async ({ app }) => {
    await app.newMarketGateway("PLAYBACK", [], {
      startDate: "2024-09-09",
      endDate: "2024-09-10",
      precision: "低",
      speed: "正常"
    });
    await expect(await app.getGateway("PLAYBACK")).toBeVisible();
  });

  test("用户能看到PLAYBACK网关的配置信息，例如订阅合约、回放设置等信息正确", async ({ app }) => {
    await app.viewAndUpdateMarketGateway("PLAYBACK", {
      startDate: "2024-09-09",
      endDate: "2024-09-10",
      precision: "低",
      speed: "正常"
    });
  });

  test("用户修改网关时，不能修改网关ID、渠道、用途，可以修改自动连接、订阅合约、网关配置，修改后能看到信息更新", async ({ app }) => {
    const settings = {
      startDate: "2024-09-10",
      endDate: "2024-09-15",
      precision: "中",
      speed: "极速"
    };
    await app.viewAndUpdateMarketGateway("PLAYBACK", {}, settings);
    await app.viewAndUpdateMarketGateway("PLAYBACK", settings);
  });

  test("当网关被其他网关关联时，提示“要先删除关联网关或断开关联关系”", async ({ app }) => {
    await app.removeGateway("SIM");
    await app.catchErrorMessage("请先解除其关联");
  });

  test("当网关没有被其他组件关联时，用户能正常删除一个网关", async ({ page, app }) => {
    await app.removeGateway("模拟账户");
    await app.removeGateway("SIM");
    await expect(page.locator(".list-card-item")).toHaveCount(1);
  });

  test("用户没填完网关配置的必填项时，提示“XXX不能为空”", async ({ app }) => {
    await app.newMarketGateway("PLAYBACK", [], null, undefined, false);
    await app.catchErrorMessage("不能为空");
  });

  test.afterAll(async ({ workerApp }) => {
    await workerApp.reset();
  });
});

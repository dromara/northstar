import { expect, test } from "../support/northstar";

test.describe.configure({ mode: "serial" });

test.describe("活跃行情报价测试", () => {
  test.beforeAll(async ({ workerApp }) => {
    await workerApp.login();
    await workerApp.newMarketGateway("SIM", ["模拟合约9901", "模拟合约9902", "模拟合约9903"]);
  });

  test("能看到所有已订阅合约的报价", async ({ page, app }) => {
    await app.login();
    await app.goto("/trade/priceboard");
    await expect(page.locator(".el-table__row")).toHaveCount(3);
  });

  test.afterAll(async ({ workerApp }) => {
    await workerApp.reset();
  });
});

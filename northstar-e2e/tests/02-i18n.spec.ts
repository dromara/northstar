import { test } from "../support/northstar";

test.describe.configure({ mode: "serial" });

test.describe("国际化测试", () => {
  test.beforeEach(async ({ app }) => {
    await app.login("English");
  });

  test("用户没填完网关配置的必填项时，提示“Gateway settings must not be empty”", async ({ app }) => {
    await app.newMarketGateway("PLAYBACK", [], null, undefined, false);
    await app.catchErrorMessage("is required");
  });

  test("当网关被其他网关关联时，提示“is being binded by another gateway or module, please unbind it before removal”", async ({ app }) => {
    await app.newMarketGateway("SIM", ["模拟合约9901"]);
    await app.newTradeGateway("SIM", "模拟账户", "SIM");
    await app.removeGateway("SIM");
    await app.catchErrorMessage(
      "is being binded by another gateway or module, please unbind it before removal"
    );
  });

  test("用户创建网关重名时，提示“no duplication allowed”", async ({ app }) => {
    await app.newMarketGateway("SIM", ["模拟合约9901"], null, undefined, false);
    await app.catchErrorMessage("no duplication allowed");
  });

  test("账户没连线发单，提示“The account is not tradable without connection”", async ({ app }) => {
    await app.toggleTradePanel();
    await app.sellOpen("模拟账户", "模拟合约9901", 1);
    await app.catchErrorMessage("The account is not tradable without connection");
  });

  test("平仓数量比持仓数量要大，提示“Illegal order will be rejected”，并在订单列表出现废单", async ({ app }) => {
    await app.connectGateway("SIM");
    await app.connectGateway("模拟账户");
    await app.moneyIO("模拟账户", 1999999);
    await app.toggleTradePanel();
    await app.sellOpen("模拟账户", "模拟合约9901", 1);
    await app.closePosition("模拟账户", "sim9901", "Short", 4);
    await app.catchErrorMessage("Illegal order will be rejected");
  });

  test("用户输入错误的用户名或密码，提示“Incorrect username or password”", async ({ page, app }) => {
    await app.goto("/login");
    await page.locator("#username").fill("admin");
    await page.locator("#password").fill("123456");
    await page.locator("#btnLogin").click();
    await app.catchErrorMessage("Incorrect username or password");
  });

  test.afterAll(async ({ workerApp }) => {
    await workerApp.reset();
  });
});

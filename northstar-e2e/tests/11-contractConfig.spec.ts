import { expect, test, type NorthstarApp } from "../support/northstar";
import type { Locator } from "@playwright/test";

test.describe.configure({ mode: "serial" });

async function openConfig(app: NorthstarApp) {
  await app.goto("/contract-config");
  await expect(app.page.locator("#tblContractConfig")).toBeVisible();
}

function contractRows(app: NorthstarApp) {
  return app.page.locator("#tblContractConfig .el-table__body-wrapper .el-table__row");
}

function playbackRows(app: NorthstarApp, playback: boolean) {
  const gatewayCell = app.page.locator("td:nth-child(5) .cell");
  const playbackCell = gatewayCell.getByText("PLAYBACK", { exact: true });
  return contractRows(app).filter(
    playback ? { has: playbackCell } : { has: gatewayCell, hasNot: playbackCell }
  );
}

async function rememberContracts(rows: Locator, modified: string[]) {
  await expect(rows.first()).toBeVisible();
  const count = Math.min(await rows.count(), 2);
  for (let index = 0; index < count; index++) {
    modified.push((await rows.nth(index).locator("td .cell").first().innerText()).trim());
  }
}

async function selectRows(rows: Locator, count = 2) {
  await expect(rows.first()).toBeVisible();
  const available = Math.min(await rows.count(), count);
  expect(available).toBeGreaterThan(0);
  for (let index = 0; index < available; index++) {
    await rows.nth(index).locator(".el-checkbox__input").click();
  }
}

async function setCustomOption(app: NorthstarApp, selector: string) {
  const checkbox = app.page.locator(selector);
  if (!(await checkbox.getAttribute("class"))?.includes("is-checked")) {
    await checkbox.click();
  }
}

test.describe("合约配置测试", () => {
  const modifiedContractIds: string[] = [];

  test.beforeEach(async ({ app }) => {
    await app.login();
  });

  test.afterEach(async ({ app }) => {
    for (const id of modifiedContractIds) {
      if (id) await app.resetContractConfig(id);
    }
    modifiedContractIds.length = 0;
  });

  test("用户能正常访问合约配置页面，并看到合约列表", async ({ page, app }) => {
    await openConfig(app);
    for (const selector of [
      "#tblContractConfig",
      "#btnImport",
      "#btnExport",
      "#txtSearchKeyword",
      "[data-cy='optExchangeFilter']",
      "[data-cy='chkOnlyCustom']",
      "#paginationContractConfig"
    ]) {
      await expect(page.locator(selector)).toBeVisible();
    }
  });

  test("用户能通过搜索框筛选合约", async ({ page, app }) => {
    await openConfig(app);
    await page.locator("#txtSearchKeyword").fill("rb");
    await expect(page.locator("#tblContractConfig")).toBeVisible();
    await page.locator("#txtSearchKeyword").fill("");
  });

  test("用户能通过交易所筛选合约", async ({ page, app }) => {
    await openConfig(app);
    for (let index = 0; index < 2; index++) {
      await page.locator("[data-cy='optExchangeFilter']").click();
      await page.locator(".el-select-dropdown__list:visible").getByText("SHFE", { exact: true }).click();
    }
    await expect(page.locator("#tblContractConfig")).toBeVisible();
  });

  test("用户能通过点击行打开合约编辑抽屉", async ({ page, app }) => {
    await openConfig(app);
    await contractRows(app).first().click();
    await expect(page.locator("#drawerContractConfig")).toBeVisible();
    for (const selector of ["#tabLeverage", "#tabCommission", "#tabTradeTime"]) {
      await expect(page.locator(selector)).toBeAttached();
    }
    await page.locator("#btnCancelConfig").click();
  });

  test("非PLAYBACK合约的编辑抽屉为只读状态", async ({ page, app }) => {
    await openConfig(app);
    await page.locator("#txtSearchKeyword").fill("SIM");
    const rows = playbackRows(app, false);
    await expect(rows.first()).toBeVisible();
    expect(await rows.count()).toBeGreaterThan(0);
    await rows.first().click();
    await expect(page.locator("#drawerContractConfig")).toBeVisible();
    await expect(page.locator(".readonly-alert")).toBeVisible();
    await page.locator("#tab-leverage").click();
    await expect(page.locator("[data-cy='chkUseCustomLeverage']")).toHaveClass(/is-disabled/);
    await page.locator("#tab-commission").click();
    await expect(page.locator("[data-cy='chkUseCustomCommission']")).toHaveClass(/is-disabled/);
    await expect(page.locator("#btnSaveConfig")).toBeDisabled();
    await page.locator("#btnCancelConfig").click();
  });

  test("用户能为PLAYBACK合约设置自定义杠杆", async ({ page, app }) => {
    await openConfig(app);
    const rows = playbackRows(app, true);
    await rememberContracts(rows, modifiedContractIds);
    await rows.first().click();
    await page.locator("#tab-leverage").click();
    await setCustomOption(app, "[data-cy='chkUseCustomLeverage']");
    await expect(page.locator("#customLeveragePanel")).toBeVisible();
    await page.locator("#numMarginRatio").fill("15");
    await expect(page.locator("#numLeverage")).toHaveValue("7");
    await page.locator("#tagLeveragePreset10").click();
    await page.locator("#btnSaveConfig").click();
    await expect(page.locator("#drawerContractConfig")).toBeHidden();
  });

  test("用户能为PLAYBACK合约设置固定手续费", async ({ page, app }) => {
    await openConfig(app);
    const rows = playbackRows(app, true);
    await rememberContracts(rows, modifiedContractIds);
    await rows.first().click();
    await page.locator("#tab-commission").click();
    await setCustomOption(app, "[data-cy='chkUseCustomCommission']");
    await expect(page.locator("#customCommissionPanel")).toBeVisible();
    await page.locator("#rgCommissionType .el-radio-button").first().click();
    await page.locator("#numCommissionFee").fill("5.00");
    await page.locator("#btnSaveConfig").click();
    await expect(page.locator("#drawerContractConfig")).toBeHidden();
  });

  test("用户能为PLAYBACK合约设置比例手续费", async ({ page, app }) => {
    await openConfig(app);
    const rows = playbackRows(app, true);
    await rememberContracts(rows, modifiedContractIds);
    await rows.first().click();
    await page.locator("#tab-commission").click();
    await setCustomOption(app, "[data-cy='chkUseCustomCommission']");
    await expect(page.locator("#customCommissionPanel")).toBeVisible();
    await page.locator("#rgCommissionType .el-radio-button").last().click();
    await expect(page.locator("#rateFeeInput")).toBeVisible();
    await page.locator("#numCommissionRate").fill("2.5");
    await page.locator("#btnSaveConfig").click();
    await expect(page.locator("#drawerContractConfig")).toBeHidden();
  });

  test("用户能查看合约的交易时间设置", async ({ page, app }) => {
    await openConfig(app);
    await contractRows(app).first().click();
    await page.locator("#tab-tradeTime").click();
    await expect(page.locator("#drawerContractConfig")).toContainText("交易时段");
    await page.locator("#btnCancelConfig").click();
  });

  test("用户能通过复选框选择多个合约进行批量操作", async ({ page, app }) => {
    await openConfig(app);
    await selectRows(playbackRows(app, true));
    await expect(page.locator("#btnBatchOperations")).toBeVisible();
  });

  test("用户能对多个PLAYBACK合约批量设置杠杆", async ({ page, app }) => {
    await openConfig(app);
    const rows = playbackRows(app, true);
    await rememberContracts(rows, modifiedContractIds);
    await selectRows(rows);
    await page.locator("#btnBatchOperations").click();
    await page.locator("#btnBatchSetLeverage").click();
    await expect(page.locator("#dialogBatchOperation")).toBeVisible();
    await expect(page.locator("#step1Select")).toBeVisible();
    await page.locator("#btnNextStep").click();
    await expect(page.locator("#step2Config")).toBeVisible();
    await setCustomOption(app, "[data-cy='chkUseCustomLeverage']");
    await expect(page.locator("#customLeveragePanel")).toBeVisible();
    await page.locator("#tagLeveragePreset8").click();
    await page.locator("#btnNextStep").click();
    await expect(page.locator("#step3Preview")).toBeVisible();
    await page.locator("#btnConfirmApply").click();
    await expect(page.locator("#dialogBatchOperation")).toHaveCount(0);
  });

  test("用户能对多个PLAYBACK合约批量设置手续费", async ({ page, app }) => {
    await openConfig(app);
    const rows = playbackRows(app, true);
    await rememberContracts(rows, modifiedContractIds);
    await selectRows(rows);
    await page.locator("#btnBatchOperations").click();
    await page.locator("#btnBatchSetCommission").click();
    await expect(page.locator("#dialogBatchOperation")).toBeVisible();
    await page.locator("#btnNextStep").click();
    await setCustomOption(app, "[data-cy='chkUseCustomCommission']");
    await expect(page.locator("#customCommissionPanel")).toBeVisible();
    await page.locator("#numCommissionFee").fill("3.50");
    await page.locator("#btnNextStep").click();
    await page.locator("#btnConfirmApply").click();
    await expect(page.locator("#dialogBatchOperation")).toHaveCount(0);
  });

  test("用户能取消批量操作", async ({ page, app }) => {
    await openConfig(app);
    await selectRows(playbackRows(app, true), 1);
    await page.locator("#btnBatchOperations").click();
    await page.locator("#btnBatchSetLeverage").click();
    await page.locator("#btnCancelBatch").click();
    await expect(page.locator("#dialogBatchOperation")).toHaveCount(0);
  });

  test("用户能导出合约配置", async ({ page, app }) => {
    await openConfig(app);
    await page.locator("#btnExport").click();
  });

  test("用户能勾选'仅看自定义'筛选有自定义配置的合约", async ({ page, app }) => {
    await openConfig(app);
    await page.locator("[data-cy='chkOnlyCustom']").click();
    await expect(page.locator("#tblContractConfig")).toBeVisible();
    await page.locator("[data-cy='chkOnlyCustom']").click();
  });

  test.afterAll(async ({ workerApp }) => {
    await workerApp.reset();
  });
});

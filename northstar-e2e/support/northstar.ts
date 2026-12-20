import { expect, test as base, type Locator, type Page } from "@playwright/test";

export type GatewaySettings = Record<string, string>;

export type ModuleDescription = {
  name: string;
  initBalance?: number;
  usage?: string;
  weeksOfDataForPreparation?: number;
  bindedAccounts: string[] | null;
  bindedContracts: Array<{ name: string }> | null;
  strategySetting: {
    name: string;
    settings: Array<{ name: string; value: string | number }>;
  } | null;
};

export type PlaybackStatus = {
  state: string;
  playingTimestamp: number;
};

export class NorthstarApp {
  constructor(readonly page: Page) {}

  async goto(path = "/") {
    await this.page.goto(`/#${path}`);
  }

  async login(lang = "中文") {
    const username = process.env.E2E_USERNAME ?? "e2e";
    const password = process.env.E2E_PASSWORD ?? "654321";
    await this.goto("/login");
    await expect(this.page.locator("#btnLogin")).toBeVisible();
    if (lang !== "中文") {
      const language = this.page.locator("#optLang");
      await language.click();
      const controls = await language.getAttribute("aria-controls");
      await this.page.locator(`[id="${controls}"]`).getByText(lang, { exact: true }).click();
    }
    await this.page.locator("#username").fill(username);
    await this.page.locator("#password").fill(password);
    await this.page.locator("#btnLogin").click();
    await expect(this.page.locator("h1")).toContainText("欢迎使用Northstar盈富量化平台");
    await this.goto();
  }

  async logout() {
    await this.page.locator("#sysUser").click();
    await this.page.locator("#actQuit").click();
  }

  selector(selectionId: string) {
    return selectionId.startsWith("[") || selectionId.startsWith("#")
      ? selectionId
      : `#${selectionId}`;
  }

  selectRoot(selectionId: string) {
    const input = this.page.locator(this.selector(selectionId));
    return input.locator("xpath=ancestor::*[contains(concat(' ', normalize-space(@class), ' '), ' el-select ')][1]");
  }

  async selectOption(selectionId: string, option: string | string[]) {
    const input = this.page.locator(this.selector(selectionId));
    const options = Array.isArray(option) ? option : [option];
    await this.selectRoot(selectionId).click();
    const controls = await input.getAttribute("aria-controls");
    const dropdown = controls
      ? this.page.locator(`[id="${controls}"]`)
      : this.page.locator(".el-select-dropdown:visible").last();
    await expect(dropdown).toBeVisible();
    for (let index = 0; index < options.length; index++) {
      await dropdown.locator("li").filter({ hasText: options[index] }).first().click();
      if (index < options.length - 1) {
        await expect(input).toBeVisible();
      }
    }
    if (!Array.isArray(option)) {
      await expect(dropdown).toBeHidden();
    } else {
      await this.page.waitForTimeout(350);
      if (await dropdown.isVisible()) {
        await input.press("Escape");
        await this.page.waitForTimeout(350);
      }
      if (await dropdown.isVisible()) {
        await this.selectRoot(selectionId).click();
      }
      await expect(dropdown).toBeHidden();
    }
  }

  async searchAndSelect(selectionId: string, keyword: string, option = keyword) {
    const input = this.page.locator(this.selector(selectionId));
    await input.fill(keyword);
    await input.dispatchEvent("input");
    const dropdown = this.page.locator(".el-select-dropdown:visible").last();
    await expect(dropdown.locator("li").filter({ hasText: option }).first()).toBeVisible();
    await dropdown.locator("li").filter({ hasText: option }).first().click();
  }

  async catchErrorMessage(content: string) {
    await expect(
      this.page.locator(".el-message--error").filter({ hasText: content }).last()
    ).toBeVisible();
  }

  gateway(gatewayId: string): Locator {
    return this.page
      .locator(".list-card-item")
      .filter({ has: this.page.locator("h2").getByText(gatewayId, { exact: true }) });
  }

  async getGateway(gatewayId: string) {
    await this.goto("/gateway/all");
    const card = this.gateway(gatewayId);
    await expect(card).toBeVisible();
    return card;
  }

  async openGatewayMenu(gatewayId: string) {
    const card = await this.getGateway(gatewayId);
    const trigger = card.locator(".el-tooltip__trigger").first();
    await trigger.click();
    const controls = await trigger.getAttribute("aria-controls");
    const menu = controls
      ? this.page.locator(`[id="${controls}"]`)
      : this.page.locator(".el-popper:visible").last();
    await expect(menu).toBeVisible();
    return menu;
  }

  async fillGatewaySettings(settings: GatewaySettings) {
    await this.page.locator("#btnGatewaySettings").click({ force: true });
    for (const [id, value] of Object.entries(settings)) {
      const field = this.page.locator(`#${id}`);
      if ((await field.getAttribute("readonly")) !== null) {
        await this.selectOption(id, value);
      } else {
        await field.fill(value);
        await field.press("Enter");
      }
    }
    await this.page.locator("#btnSaveGatewaySettings").click();
    await expect(this.page.locator("#btnSaveGatewaySettings")).toBeHidden();
  }

  async newMarketGateway(
    channel: string,
    contracts: string[],
    settings?: GatewaySettings | null,
    contractFilter?: string,
    waitForClose = true
  ) {
    await this.goto("/gateway/all");
    await this.page.locator("#btnCreateGateway").click();
    const usage = this.page.locator("#optGatewayUsage");
    await this.selectRoot("optGatewayUsage").click();
    const controls = await usage.getAttribute("aria-controls");
    await this.page.locator(`[id="${controls}"] li`).first().click();
    await this.selectOption("optChannel", channel);
    if (contractFilter) {
      const contractsInput = this.page.locator("#optSubscribedContracts");
      await contractsInput.fill(contractFilter);
      await contractsInput.dispatchEvent("input");
    }
    if (contracts.length) {
      await this.selectOption("optSubscribedContracts", contracts);
    }
    if (settings) {
      await this.fillGatewaySettings(settings);
    }
    await this.page.locator("#btnSaveGateway").click({ force: true });
    if (waitForClose) {
      await expect(this.page.locator("#btnSaveGateway")).toBeHidden();
    }
  }

  async newTradeGateway(
    channel: string,
    gatewayId: string,
    bindedGatewayId: string,
    settings?: GatewaySettings | null
  ) {
    await this.goto("/gateway/all");
    await this.page.locator("#btnCreateGateway").click();
    await this.page.locator("#txtId").fill(gatewayId);
    const usage = this.page.locator("#optGatewayUsage");
    await this.selectRoot("optGatewayUsage").click();
    const controls = await usage.getAttribute("aria-controls");
    await this.page.locator(`[id="${controls}"] li`).nth(1).click();
    await this.selectOption("optChannel", channel);
    await this.selectOption("optMktGateway", bindedGatewayId);
    if (settings) {
      await this.fillGatewaySettings(settings);
    }
    await this.page.locator("#btnSaveGateway").click({ force: true });
    await expect(this.page.locator("#btnSaveGateway")).toBeHidden();
  }

  async connectGateway(gatewayId: string) {
    await (await this.openGatewayMenu(gatewayId)).locator("#btnConnect").click();
  }

  async disconnectGateway(gatewayId: string) {
    await (await this.openGatewayMenu(gatewayId)).locator("#btnDisconnect").click();
  }

  async removeGateway(gatewayId: string) {
    let menu = await this.openGatewayMenu(gatewayId);
    if (await menu.locator("#btnDisconnect").count()) {
      await menu.locator("#btnDisconnect").click();
      await expect(menu).toBeHidden();
      menu = await this.openGatewayMenu(gatewayId);
    }
    await menu.locator("#btnRemove").click();
    await this.page.locator(".el-message-box").locator(".el-button--primary").click();
  }

  async viewAndUpdateMarketGateway(
    gatewayId: string,
    settings: GatewaySettings,
    newSettings?: GatewaySettings
  ) {
    await (await this.openGatewayMenu(gatewayId)).locator("#btnEdit").click();
    await this.page.locator("#btnGatewaySettings").click();
    for (const [id, value] of Object.entries(settings)) {
      const field = this.page.locator(`#${id}`);
      if ((await field.getAttribute("readonly")) !== null) {
        await expect(this.selectRoot(id)).toContainText(value);
      } else {
        await expect(field).toHaveValue(value);
      }
    }
    if (newSettings) {
      for (const [id, value] of Object.entries(newSettings)) {
        const field = this.page.locator(`#${id}`);
        if ((await field.getAttribute("readonly")) !== null) {
          await this.selectOption(id, value);
        } else {
          await field.fill(value);
          await field.press("Enter");
        }
      }
      await this.page.locator("#btnSaveGatewaySettings").click();
      await expect(this.page.locator("#btnSaveGatewaySettings")).toBeHidden();
      await this.page.locator("#btnSaveGateway").click();
    }
  }

  async moneyIO(gatewayId: string, amount: number) {
    await (await this.openGatewayMenu(gatewayId)).locator("#btnDeposit").click();
    await this.page.locator("#popMoneyIO input").fill(String(amount));
    await this.page.locator("#btnSaveDeposit").click();
    const close = this.page.locator(
      "#popMoneyIO > .el-dialog__header > .el-dialog__headerbtn > .el-icon"
    );
    if (await close.isVisible()) {
      await close.click();
    }
  }

  async toggleTradePanel() {
    await this.page.locator("#btnToggleTradePanel").click();
  }

  async prepareOrder(
    accountId: string,
    contract: string,
    volume: number,
    priceType?: string,
    price?: number
  ) {
    await this.selectOption("optAccountId", accountId);
    await this.selectOption("optTradeContract", contract);
    await this.page.locator("#txtTradeVol").fill(String(volume));
    if (priceType) {
      await this.selectOption("optPriceType", priceType);
    }
    if (price !== undefined) {
      await this.page.locator("#txtTradePrice").fill(String(price));
    }
  }

  async buyOpen(
    accountId: string,
    contract: string,
    volume: number,
    priceType?: string,
    price?: number
  ) {
    await this.prepareOrder(accountId, contract, volume, priceType, price);
    await this.page.locator("#btnBuy").click();
  }

  async sellOpen(
    accountId: string,
    contract: string,
    volume: number,
    priceType?: string,
    price?: number
  ) {
    await this.prepareOrder(accountId, contract, volume, priceType, price);
    await this.page.locator("#btnSell").click();
  }

  positions(accountId?: string) {
    return this.page.locator("#tblHolding .el-table__row");
  }

  async getPositions(accountId: string) {
    await this.selectOption("optAccountId", accountId);
    await this.page.locator("#tab-0").click();
    return this.positions();
  }

  async getPendingOrders(accountId: string) {
    await this.selectOption("optAccountId", accountId);
    await this.page.locator("#tab-1").click();
    return this.page.locator("#tblPending .el-table__row");
  }

  async getOrders(accountId: string) {
    await this.selectOption("optAccountId", accountId);
    await this.page.locator("#tab-3").click();
    return this.page.locator("#tblOrder .el-table__row");
  }

  async getTrades(accountId: string) {
    await this.selectOption("optAccountId", accountId);
    await this.page.locator("#tab-4").click();
    return this.page.locator("#tblTrade .el-table__row");
  }

  async closePosition(
    accountId: string,
    contract: string,
    direction: string,
    volume: number,
    priceType?: string,
    price?: number
  ) {
    const positions = await this.getPositions(accountId);
    await positions
      .filter({ hasText: contract })
      .getByText(direction, { exact: true })
      .click();
    await this.page.waitForTimeout(300);
    await this.page.locator("#txtTradeVol").fill(String(volume));
    if (priceType) {
      await this.selectOption("optPriceType", priceType);
    }
    if (price !== undefined) {
      await this.page.locator("#txtTradePrice").fill(String(price));
    }
    await this.page.locator("#btnClose").click();
  }

  async makeChart(numberOfChart: number, channel: string, items: string[], periods: string[]) {
    await this.goto("/trade/multicharts");
    await this.selectOption("optNumOfChart", String(numberOfChart));
    await this.selectOption("optChannel", channel);
    await this.selectOption("optItems", items);
    await this.selectOption("optPeriods", periods);
    await this.page.locator("#btnRefresh").click();
  }

  module(name: string) {
    return this.page.locator(".el-table__row").filter({ hasText: name });
  }

  async getModule(name: string) {
    await this.goto("/module/mgmt");
    return this.module(name).first();
  }

  async openModuleMenu(name: string) {
    const row = await this.getModule(name);
    await expect(row).toBeVisible();
    const dropdown = row.locator(".el-dropdown");
    await dropdown.click();
    const controls = await row.locator(".el-dropdown > svg").getAttribute("aria-controls");
    const menu = controls
      ? this.page.locator(`[id="${controls}"]`)
      : this.page.locator(".el-dropdown-menu:visible").last();
    await expect(menu).toBeVisible();
    return menu;
  }

  async moduleAction(name: string, action: string) {
    await (await this.openModuleMenu(name)).getByText(action, { exact: true }).click();
  }

  async createModule(description: ModuleDescription) {
    await this.goto("/module/mgmt");
    await this.page.locator("#btnCreateModule").click();
    const form = this.page.locator("#popModuleForm");
    await form.locator("#txtName").fill(description.name);
    await form.locator("#txtInitBalance").fill(String(description.initBalance ?? ""));
    if (description.usage) {
      await this.selectOption("optUsage", description.usage);
    }
    if (description.weeksOfDataForPreparation) {
      await form
        .locator("#txtPreloadWeeks")
        .fill(String(description.weeksOfDataForPreparation));
    }
    if (description.strategySetting) {
      await this.page.locator("#tabStrategy").click();
      await this.page.locator(".el-checkbox__label").first().click();
      await this.selectOption("optStrategy", description.strategySetting.name);
      for (const setting of description.strategySetting.settings) {
        await this.page.locator(`#txt_${setting.name}`).fill(String(setting.value));
      }
    }
    if (description.bindedAccounts) {
      await this.page.locator("#tabAccounts").click();
      await this.selectOption("optAccounts", description.bindedAccounts);
    }
    if (description.bindedContracts) {
      await this.page.locator("#tabAccounts").click();
      await this.selectOption(
        "optContracts",
        description.bindedContracts.map(item => item.name)
      );
    }
    await this.page.locator("#btnSaveModule").click();
  }

  async moduleAdjustment(item: string, action: string, price: number, volume: number) {
    await this.page.locator("#btnManualAdjustment").click();
    await this.selectOption("optMockTradeItem", item);
    await this.selectOption("optMockTradeAction", action);
    await this.page.locator("#txtMockTradePrice").fill(String(price));
    await this.page.locator("#txtMockTradeVolume").fill(String(volume));
    await this.page.locator("#btnSubmitMockTrade").click();
    await this.page.locator("#btnManualAdjustment").click();
  }

  async csrfHeaders() {
    const cookies = await this.page.context().cookies();
    const token = cookies.find(cookie => cookie.name === "authorized-token")?.value ?? "";
    return { CSRF_token: token };
  }

  async playbackStatus(): Promise<PlaybackStatus> {
    const response = await this.page.request.get("/northstar/playback/status", {
      headers: await this.csrfHeaders()
    });
    expect(response.ok()).toBeTruthy();
    return (await response.json()) as PlaybackStatus;
  }

  async waitPlaybackState(state: string, timeout = 300_000) {
    await expect
      .poll(async () => (await this.playbackStatus()).state, {
        timeout,
        intervals: [1_000]
      })
      .toBe(state);
  }

  async waitPlaybackTimestampAfter(timestamp: number, timeout = 30_000) {
    await expect
      .poll(async () => (await this.playbackStatus()).playingTimestamp, {
        timeout,
        intervals: [500]
      })
      .toBeGreaterThan(timestamp);
  }

  async resetContractConfig(contractId: string) {
    await this.page.request.post(`/northstar/contract-config/${contractId}/reset`, {
      headers: await this.csrfHeaders()
    });
  }

  async reset() {
    const response = await this.page.request.delete("/northstar/reset", {
      headers: await this.csrfHeaders()
    });
    expect(response.ok()).toBeTruthy();
  }
}

export const test = base.extend<{ app: NorthstarApp }, { workerApp: NorthstarApp }>({
  app: async ({ page }, use) => {
    await use(new NorthstarApp(page));
  },
  workerApp: [
    async ({ browser }, use) => {
      const page = await browser.newPage({
        baseURL: process.env.E2E_BASE_URL ?? "https://localhost",
        ignoreHTTPSErrors: true,
        viewport: { width: 1920, height: 1080 }
      });
      const app = new NorthstarApp(page);
      await use(app);
      await page.close();
    },
    { scope: "worker" }
  ]
});

export { expect };

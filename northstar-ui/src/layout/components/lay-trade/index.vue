<script setup lang="ts">
import tradeApi from "@/api/trade";
import OverlapIcon from "@/assets/svg/overlapping.svg?component";
import ReportIcon from "@/assets/svg/report.svg?component";
import InfoIcon from "@/assets/svg/info.svg?component";
import ContractSelection from "@/components/ContractSelection/index.vue";
import { DirectionEnum } from "@/lib/xyz/redtorch/pb/core_enum";
import { useGatewayStoreHook } from "@/store/modules/gateway";
import { useTradePanelStoreHook } from "@/store/modules/tradePanel";
import numeral from "numeraljs";
import { ContractSimpleInfo, OrderVO, PositionVO } from "types/northstar";
import { computed, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import AccountPerformancePopup from "./components/AccountPerformancePopup.vue";
import DealsDataGrid from "./components/DealsDataGrid.vue";
import HoldingsDataGrid from "./components/HoldingsDataGrid.vue";
import HorizontalBarCenterCollapse from "./components/HorizontalBarCenterCollapse.vue";
import OrdersDataGrid from "./components/OrdersDataGrid.vue";
import PendingsDataGrid from "./components/PendingsDataGrid.vue";
import LineTradersDataGrid from "./components/LineTradersDataGrid.vue";
import TradeButton from "./components/TradeButton.vue";
import DataBoardIcon from "@/assets/svg/data_board.svg?component";
import DataChartIcon from "@/assets/svg/data_chart.svg?component";

const tradePanelStore = useTradePanelStoreHook();
const gatewayStore = useGatewayStoreHook();
const accountPerfVisible = ref(false);
const { t } = useI18n();

const form = ref({
  item: null,
  volume: 1,
  priceType: "OPP",
  price: 0
});

watch(
  () => form.value.volume,
  val => {
    tradePanelStore.updateTradeVolume(val);
  }
);

watch(
  () => form.value.priceType,
  val => {
    tradePanelStore.updatePriceType(val);
  }
);

watch(
  () => tradePanelStore.selectedPosition,
  pos => {
    if (pos) {
      form.value.volume = Number(pos.total);
    }
  }
);

const accountChannel = computed(() => {
  return tradePanelStore.currentAccountGateway?.description.bindedMktGatewayId;
});

const accountList = computed(() => {
  return gatewayStore.gatewayList.filter(item => item.description.gatewayUsage === "TRADE");
});

const balanceVal = computed(() => {
  return numeral(tradePanelStore.currentAccount?.balance || 0).format("0,0");
});

const availableVal = computed(() => {
  return numeral(tradePanelStore.currentAccount?.available || 0).format("0,0");
});

const usageRateVal = computed(() => {
  if (!tradePanelStore.currentAccount?.balance) {
    return "0.00%";
  }
  return numeral(
    1 - tradePanelStore.currentAccount.available / tradePanelStore.currentAccount.balance
  ).format("0.00%");
});

const formatPrice = (price): string => {
  const precision = tradePanelStore.selectedContract?.precision || 0;
  const precisionFormat = Math.pow(0.1, precision).toFixed(precision);
  return numeral(price).format(precisionFormat);
};

const askPrice = computed(() => {
  const price = tradePanelStore.freshTick?.askPrice[0] || tradePanelStore.freshTick?.lastPrice;
  return formatPrice(price);
});

const bidPrice = computed(() => {
  const price = tradePanelStore.freshTick?.bidPrice[0] || tradePanelStore.freshTick?.lastPrice;
  return formatPrice(price);
});

const buyLimit = computed(() => {
  const price = tradePanelStore.freshTick?.upperLimit || tradePanelStore.freshTick?.lastPrice;
  return formatPrice(price);
});

const sellLimit = computed(() => {
  const price = tradePanelStore.freshTick?.lowerLimit || tradePanelStore.freshTick?.lastPrice;
  return formatPrice(price);
});

const buyPrice = computed(() => {
  if (form.value.priceType === "ANY") return buyLimit.value;
  if (form.value.priceType === "OPP") return askPrice.value;
  if (form.value.priceType === "WAIT") return bidPrice.value;
  return `${form.value.price}`;
});

const sellPrice = computed(() => {
  if (form.value.priceType === "ANY") return sellLimit.value;
  if (form.value.priceType === "OPP") return bidPrice.value;
  if (form.value.priceType === "WAIT") return askPrice.value;
  return `${form.value.price}`;
});

const closePrice = computed(() => {
  if (canClose.value) {
    if (tradePanelStore.selectedPosition.closingDir === DirectionEnum.D_Buy) {
      return buyPrice.value;
    }
    return sellPrice.value;
  }
  return t("tradePanel.action.FIFO");
});

const onContractSelected = (contract: ContractSimpleInfo) => {
  tradePanelStore.selectedContract = contract;
  form.value.priceType = "OPP";
};

const canOpen = computed(() => {
  return !!tradePanelStore.currentAccountGateway && !!tradePanelStore.selectedContract;
});

const canClose = computed(() => {
  return (
    tradePanelStore.selectedPosition &&
    tradePanelStore.selectedPosition.contractId === tradePanelStore.selectedContract?.id
  );
});

const buyOpen = () => {
  tradeApi.submitOrder({
    gatewayId: tradePanelStore.currentAccountGateway.description.gatewayId,
    contractId: tradePanelStore.selectedContract.id,
    price: form.value.priceType === "ANY" ? 0 : parseFloat(buyPrice.value),
    volume: form.value.volume,
    action: "BK"
  });
};

const sellOpen = () => {
  tradeApi.submitOrder({
    gatewayId: tradePanelStore.currentAccountGateway.description.gatewayId,
    contractId: tradePanelStore.selectedContract.id,
    price: form.value.priceType === "ANY" ? 0 : parseFloat(sellPrice.value),
    volume: form.value.volume,
    action: "SK"
  });
};

const closePosition = () => {
  tradeApi.submitOrder({
    gatewayId: tradePanelStore.currentAccountGateway.description.gatewayId,
    contractId: tradePanelStore.selectedContract.id,
    price: form.value.priceType === "ANY" ? 0 : parseFloat(closePrice.value),
    volume: form.value.volume,
    action: tradePanelStore.selectedPosition.closingDir === DirectionEnum.D_Buy ? "BP" : "SP"
  });
};

const handleCancelOrder = (item: OrderVO) => {
  console.log("cancel", item);
  tradeApi.cancelOrder({
    gatewayId: item.gatewayId,
    originOrderId: item.originOrderId,
    orderId: item.orderId
  });
};
const handlePositionSelected = (item: PositionVO) => {
  tradePanelStore.onChoosePosition(item);
};

const openAccountReport = () => {
  accountPerfVisible.value = true;
};

const toggleHistoricalPosition = flag => {
  tradePanelStore.showHistoricalPosition = flag;
};

const selectContent = (e: Event) => {
  // @ts-ignore
  e.target.select();
};
</script>
<template>
  <div
    class="w-full trade-bar"
    :class="[
      tradePanelStore.isTradePanelOpen ? 'open' : '',
      tradePanelStore.panelOverlap ? 'is-overlapping' : ''
    ]"
  >
    <HorizontalBarCenterCollapse
      :is-active="tradePanelStore.isTradePanelOpen"
      @toggle-click="tradePanelStore.toggleTradePanel"
    />
    <div class="px-6 pt-6 flex h-full">
      <el-scrollbar class="w-[50%] max-w-[920px] mr-4">
        <div class="w-[920px] h-full">
          <el-form :inline="true" :model="form">
            <el-row>
              <el-form-item :label="t('tradePanel.account')" label-width="70px">
                <el-select
                  id="optAccountId"
                  v-model="tradePanelStore.currentAccountGateway"
                  value-key="description.gatewayId"
                  :style="{ width: '140px' }"
                >
                  <el-option
                    v-for="(item, i) in accountList"
                    :key="i"
                    :label="item.description.gatewayId"
                    :value="item"
                  />
                </el-select>
              </el-form-item>
              <el-form-item :label="t('tradePanel.balance')">
                <el-text id="accBalance">{{ balanceVal }}</el-text>
              </el-form-item>
              <el-form-item :label="t('tradePanel.available')">
                <el-text>{{ availableVal }}</el-text>
              </el-form-item>
              <el-form-item :label="t('tradePanel.usageRate')">
                <el-text>{{ usageRateVal }}</el-text>
              </el-form-item>
              <el-form-item>
                <span :title="t('tradePanel.modeOverlap')" class="text-center">
                  <OverlapIcon
                    class="button"
                    :class="`${!tradePanelStore.panelOverlap ? 'inactive' : ''}`"
                    @click="() => (tradePanelStore.panelOverlap = !tradePanelStore.panelOverlap)"
                  />
                </span>
                <span
                  v-if="
                    tradePanelStore.currentAccountGateway?.description.channelType === 'SIM' &&
                    tradePanelStore.showHistoricalPosition
                  "
                  :title="t('moduleRt.btnTitles.hideHoldings')"
                  class="ml-2 text-center"
                >
                  <DataChartIcon
                    class="button"
                    style="width: 22px; height: 22px"
                    @click="toggleHistoricalPosition(!tradePanelStore.showHistoricalPosition)"
                  />
                </span>
                <span
                  v-if="
                    tradePanelStore.currentAccountGateway?.description.channelType === 'SIM' &&
                    !tradePanelStore.showHistoricalPosition
                  "
                  :title="t('moduleRt.btnTitles.showHoldings')"
                  class="ml-2 text-center"
                >
                  <DataBoardIcon
                    class="button"
                    style="width: 22px; height: 22px"
                    @click="toggleHistoricalPosition(!tradePanelStore.showHistoricalPosition)"
                  />
                </span>
                <span :title="t('tradePanel.accountPerformance.title')" class="ml-3 text-center">
                  <ReportIcon
                    v-if="tradePanelStore.currentAccountGateway?.description.channelType === 'SIM'"
                    class="button"
                    @click="openAccountReport"
                  />
                </span>
              </el-form-item>
            </el-row>
            <el-row>
              <el-form-item :label="t('tradePanel.contract')" label-width="70px">
                <ContractSelection
                  id="optTradeContract"
                  v-model="tradePanelStore.selectedContract"
                  :style="{ width: '140px' }"
                  subscribed-only
                  :channel-type="accountChannel"
                  @change="onContractSelected"
                />
              </el-form-item>
              <el-form-item :label="t('tradePanel.volume')" label-width="60px">
                <el-input
                  id="txtTradeVol"
                  v-model="form.volume"
                  type="number"
                  :min="0"
                  :style="{ width: '130px' }"
                  @focus="selectContent"
                />
              </el-form-item>
              <el-form-item :label="t('tradePanel.priceType')">
                <el-select id="optPriceType" v-model="form.priceType" :style="{ width: '120px' }">
                  <el-option :label="t('tradePanel.priceTypeOpt.marketPrice')" value="ANY" />
                  <el-option :label="t('tradePanel.priceTypeOpt.oppPrice')" value="OPP" />
                  <el-option :label="t('tradePanel.priceTypeOpt.waitPrice')" value="WAIT" />
                  <el-option :label="t('tradePanel.priceTypeOpt.limitPrice')" value="LIMIT" />
                </el-select>
              </el-form-item>
              <el-form-item :label="t('tradePanel.price')">
                <el-input
                  id="txtTradePrice"
                  v-model="form.price"
                  type="number"
                  :style="{ width: '120px' }"
                  :disabled="form.priceType !== 'LIMIT'"
                  @focus="selectContent"
                />
              </el-form-item>
            </el-row>
            <el-row class="px-10">
              <div class="flex space-x-10 w-full">
                <TradeButton
                  id="btnBuy"
                  :price="buyPrice"
                  :label="t('tradePanel.action.buyOpen')"
                  color="red"
                  :disabled="!canOpen"
                  @click="buyOpen"
                />
                <TradeButton
                  id="btnSell"
                  :price="sellPrice"
                  :label="t('tradePanel.action.sellOpen')"
                  color="green"
                  :disabled="!canOpen"
                  @click="sellOpen"
                />
                <TradeButton
                  id="btnClose"
                  :price="closePrice"
                  :label="t('tradePanel.action.closing')"
                  :disabled="!canClose"
                  @click="closePosition"
                />
              </div>
            </el-row>
          </el-form>
        </div>
      </el-scrollbar>
      <el-scrollbar class="flex-1 min-w-[50%]">
        <div class="account-part" style="width: 100%">
          <el-tabs tab-position="right">
            <el-tab-pane
              id="tabHolding"
              class="h-[160px]"
              :label="t('tradePanel.table.tabHoldings')"
            >
              <HoldingsDataGrid
                id="tblHolding"
                :data="tradePanelStore.positionList"
                @selected="handlePositionSelected"
              />
            </el-tab-pane>
            <el-tab-pane
              id="tabPending"
              class="h-[160px]"
              :label="t('tradePanel.table.tabPendingOrders')"
            >
              <PendingsDataGrid
                id="tblPending"
                :data="tradePanelStore.pendingOrderList"
                @cancel-order="handleCancelOrder"
              />
            </el-tab-pane>
            <el-tab-pane id="tabTrader" class="h-[160px]" :label="t('tradePanel.table.tabTraders')">
              <LineTradersDataGrid id="tblTrader" />
            </el-tab-pane>
            <el-tab-pane id="tabOrder" class="h-[160px]" :label="t('tradePanel.table.tabOrders')">
              <OrdersDataGrid id="tblOrder" :data="tradePanelStore.orderList" />
            </el-tab-pane>
            <el-tab-pane id="tabTrade" class="h-[160px]" :label="t('tradePanel.table.tabDeals')">
              <DealsDataGrid id="tblTrade" :data="tradePanelStore.tradeList" />
            </el-tab-pane>
          </el-tabs>
        </div>
      </el-scrollbar>
      <AccountPerformancePopup v-model:visible="accountPerfVisible" />
    </div>
  </div>
</template>
<style scoped>
.trade-bar {
  position: absolute;
  bottom: 0;
  z-index: 99;
  height: 0;
  background-color: var(--el-bg-color);
  transition: height 0.3s ease;
}

:deep(.el-tabs__item) {
  padding: 0;
  padding-left: 20px;
}

.trade-bar.open {
  height: 200px;
}

.el-tabs--left .el-tabs__content {
  height: 100%;
}

.button {
  cursor: pointer;
}

.button.inactive {
  opacity: 0.6;
}

.button:active {
  opacity: 0.3;
}

.is-overlapping {
  border-top: 1px solid grey;
}

.el-table {
  --el-table-current-row-bg-color: var(--el-color-info-light-5) !important;
}
</style>

<script setup lang="ts">
import DownloadIcon from "@/assets/svg/download.svg?component";
import InfoIcon from "@/assets/svg/info.svg?component";
import OkayIcon from "@/assets/svg/ok.svg?component";
import TradeIcon from "@/assets/svg/trade.svg?component";
import "@/components/Chart/i18n";
import { getTheme } from "@/components/Chart/kline-utils";
import HoldingsDataGrid from "@/layout/components/lay-trade/components/HoldingsDataGrid.vue";
import { useModuleStoreHook } from "@/store/modules/module";
import { message } from "@/utils/message";
import type { TabsPaneContext } from "element-plus";
import jsonToCsvExport from "json-to-csv-export";
import { CandleType, Chart, dispose, init, KLineData, registerIndicator } from "klinecharts";
import moment from "moment";
import {
  ContractSimpleInfo,
  ModuleDealRecordVO,
  ModuleMockTradeDTO,
  ModuleRuntimeVO
} from "types/northstar";
import { computed, onUnmounted, ref, watch } from "vue";
import { useI18n } from "vue-i18n";

const props = defineProps({
  moduleContracts: {
    type: Object as PropType<ContractSimpleInfo[]>,
    default: null
  },
  dealRecordsData: {
    type: Object as PropType<ModuleDealRecordVO[]>,
    default: null
  },
  moduleRuntime: {
    type: Object as PropType<ModuleRuntimeVO>,
    default: null
  }
});
const emit = defineEmits(["submitMockTrade"]);

const moduleRuntime = ref<ModuleRuntimeVO>(props.moduleRuntime);
const dealRecords = ref<ModuleDealRecordVO[]>(props.dealRecordsData);

watch(
  () => props.dealRecordsData,
  val => (dealRecords.value = val)
);

watch(
  () => props.moduleRuntime,
  val => (moduleRuntime.value = val)
);

const tab = ref<string | number>("present");
const { t, locale } = useI18n();
const moduleStore = useModuleStoreHook();
const handleTagChange = (tabContext: TabsPaneContext) => {
  tab.value = tabContext.paneName;
};

/* 模组信息相关 */
const manualTradeFormVisible = ref(false);
const mockTradeRef = ref<ModuleMockTradeDTO>({
  moduleName: "",
  item: null,
  price: 0,
  volume: 1,
  direction: "",
  offsetFlag: ""
});

watch(
  () => manualTradeFormVisible.value,
  () => (mockTradeRef.value.item = props.moduleContracts[0])
);

const actOfMockTrade = ref("BK");
const accRuntime = computed(() => moduleRuntime.value?.accountRt);

const closedTrades = computed(() => {
  return dealRecords.value?.length || 0;
});

const modulePositions = computed(() => {
  return accRuntime.value?.modulePositions;
});

const visibleDealRecords = computed(() => {
  const size = dealRecords.value.length;
  if (size < 100) {
    return dealRecords.value;
  }
  return dealRecords.value.slice(0, 100);
});

const canBuyClose = computed(() => {
  if (!mockTradeRef.value.item) {
    return false;
  }
  const contractId = mockTradeRef.value.item.id;
  return modulePositions.value
    .filter(p => p.contractId === contractId)
    .filter(p => p.dir === "PD_Short")
    .filter(p => parseInt(p.available) > 0).length;
});

const canSellClose = computed(() => {
  if (!mockTradeRef.value.item) {
    return false;
  }
  const contractId = mockTradeRef.value.item.id;
  return modulePositions.value
    .filter(p => p.contractId === contractId)
    .filter(p => p.dir === "PD_Long")
    .filter(p => parseInt(p.available) > 0).length;
});

const downloadDealRecords = () => {
  if (!dealRecords.value?.length) {
    message(t("message.nothingToDownload"), { type: "error" });
    return;
  }
  const data = dealRecords.value.map((item: ModuleDealRecordVO) => {
    const obj = {};
    obj[t("tradePanel.table.itemName")] = item.symbol;
    obj[t("tradePanel.table.direction")] = {
      PD_Long: t("tradePanel.direction.long"),
      PD_Short: t("tradePanel.direction.short")
    }[item.dir];
    obj[t("tradePanel.table.actionVol")] = item.vol;
    obj[t("tradePanel.table.openPrice")] = item.openPrice;
    obj[t("tradePanel.table.closePrice")] = item.closePrice;
    obj[t("tradePanel.table.profit")] = item.profit;
    obj[t("tradePanel.table.transactionFee")] = item.transactionFee;
    obj[t("tradePanel.table.openTime")] = moment(item.openTimestamp).format("YYYY-MM-DD HH:mm");
    obj[t("tradePanel.table.closeTime")] = moment(item.closeTimestamp).format("YYYY-MM-DD HH:mm");
    return obj;
  });

  jsonToCsvExport({ data });
};

const submitMockTrade = () => {
  mockTradeRef.value.direction = actOfMockTrade.value.startsWith("B") ? "D_Buy" : "D_Sell";
  mockTradeRef.value.offsetFlag = actOfMockTrade.value.endsWith("K") ? "OF_Open" : "OF_Close";
  emit("submitMockTrade", mockTradeRef.value);
};
/* 模组信息相关 */

/* 绩效图表相关 */
let chart: Chart;
const perfChart = ref();
const theme = getTheme("dark");

registerIndicator({
  name: "accFee",
  shortName: t("moduleRt.overview.totalFees"),
  calcParams: [],
  figures: [{ key: "accFee", title: `${t("moduleRt.overview.totalFees")}: `, type: "line" }],
  precision: 0,
  calc: (dataList: KLineData[]) => dataList,
  // @ts-expect-error
  createTooltipDataSource: () => {
    return { icons: [] };
  }
});

const loadPerformanceChart = () => {
  if (perfChart.value) {
    const rect = perfChart.value.getBoundingClientRect();
    if (rect.height === 0) {
      return;
    }
  }
  if (chart) {
    let sumProfit = 0;
    let accFee = 0;
    const data: KLineData[] = dealRecords.value.reverse().map(r => {
      sumProfit += r.profit;
      accFee += r.transactionFee;
      return {
        close: sumProfit,
        open: undefined,
        high: undefined,
        low: undefined,
        timestamp: r.closeTimestamp,
        accFee: accFee
      };
    });
    const initData = {
      timestamp: dealRecords.value[0]?.openTimestamp || 0,
      high: 0,
      low: 0,
      open: 0,
      close: 0,
      accFee: 0
    };
    chart.clearData();
    chart.applyNewData([initData, ...data]);
    chart.createIndicator("accFee", false, { id: "candle_pane" });
  }
};

watch(
  () => perfChart.value,
  val => {
    if (val) {
      chart = init(val);
      chart.setLocale(locale.value);
      chart.setStyles(theme);
      chart.setStyles({ candle: { type: CandleType.Area } });
      chart.setStyles({
        candle: {
          tooltip: {
            custom: [
              { title: "time", value: "{time}" },
              { title: "realizedPL", value: "{close}" }
            ]
          }
        }
      });
      loadPerformanceChart();
    }
  }
);

watch(
  () => dealRecords.value,
  () => loadPerformanceChart()
);

onUnmounted(() => {
  if (chart) {
    dispose(chart);
    chart = null;
  }
});

/* 图表相关 */
</script>
<template>
  <el-tabs v-model="tab" class="h-full" stretch @tab-click="handleTagChange">
    <el-tab-pane
      id="tabRealTime"
      class="flex flex-col h-full"
      :label="t('moduleRt.tab.present')"
      name="present"
      lazy
    >
      <el-divider
        >{{ t("moduleRt.overview.title") }}
        <el-tag type="warning" class="ml-3">{{
          {
            PLAYBACK: t("module.usageVal.playback"),
            UAT: t("module.usageVal.uat"),
            PROD: t("module.usageVal.prod")
          }[moduleStore.currentModule?.description.usage]
        }}</el-tag>
      </el-divider>
      <el-row class="mb-1">
        <el-col :span="6">
          <el-statistic
            id="txtInitBalance"
            :title="t('moduleRt.overview.initBalance')"
            :value="accRuntime?.initBalance"
          />
        </el-col>
        <el-col :span="6">
          <el-statistic
            id="txtAvailable"
            :title="t('moduleRt.overview.available')"
            :value="accRuntime?.available"
          />
        </el-col>
        <el-col :span="6">
          <el-statistic
            :title="t('moduleRt.overview.marginUtilized')"
            :value="accRuntime?.marginUtilized"
          />
        </el-col>
        <el-col :span="6">
          <el-statistic
            id="txtBalance"
            :title="t('moduleRt.overview.balance')"
            :value="accRuntime?.balance"
          />
        </el-col>
      </el-row>
      <el-row class="mb-1">
        <el-col :span="6">
          <el-statistic
            id="txtNetPL"
            :title="t('moduleRt.overview.netProfitLoss')"
            :value="accRuntime?.netPL"
          />
        </el-col>
        <el-col :span="6">
          <el-statistic
            id="txtRealizedPL"
            :title="t('moduleRt.overview.realizedProfitLoss')"
            :value="accRuntime?.realizedPL"
          />
        </el-col>
        <el-col :span="6">
          <el-statistic
            id="txtUnrealizedPL"
            :title="t('moduleRt.overview.unrealizedProfitLoss')"
            :value="accRuntime?.unrealizedPL"
          />
        </el-col>
        <el-col :span="6">
          <el-statistic
            id="txtTotalFees"
            :title="t('moduleRt.overview.totalFees')"
            :value="accRuntime?.totalFees"
          />
        </el-col>
      </el-row>
      <el-row class="mb-1">
        <el-col :span="6">
          <el-statistic
            id="txtTrades"
            :title="t('moduleRt.overview.trades')"
            :value="closedTrades"
          />
        </el-col>
        <el-col :span="6">
          <el-statistic
            id="txtWinRate"
            :title="t('moduleRt.overview.winRate')"
            :value="Number(accRuntime?.winRate || 0)"
          >
            <template #suffix> % </template>
          </el-statistic>
        </el-col>
        <el-col :span="6">
          <el-statistic
            id="txtPLRatio"
            :title="t('moduleRt.overview.profitLossRatio')"
            :value="accRuntime?.profitLossRatio"
            :formatter="(v: number | null) => (v == null ? '-' : v.toFixed(1))"
          >
            <template #suffix> / 1</template>
          </el-statistic>
        </el-col>
        <el-col :span="6">
          <el-statistic
            id="txtAnnualizedReturn"
            :title="t('moduleRt.overview.annualizedReturn')"
            :value="accRuntime?.annualizedReturnRate"
          >
            <template #suffix> % </template>
          </el-statistic>
        </el-col>
      </el-row>
      <el-row class="mb-1">
        <el-col :span="6">
          <el-statistic
            id="txtMaxDrawdown"
            :title="t('moduleRt.overview.maxDrawdown')"
            :value="accRuntime?.maxDrawdown"
          />
        </el-col>
        <el-col :span="6">
          <el-statistic
            id="txtMaxDrawdown%"
            :title="t('moduleRt.overview.maxDrawdownRate')"
            :value="accRuntime?.maxDrawdownRate"
            :precision="1"
          >
            <template #suffix> % </template>
          </el-statistic>
        </el-col>
      </el-row>
      <el-divider v-if="manualTradeFormVisible">
        {{ t("moduleRt.adjustment.title") }}
        <el-button
          id="btnSubmitMockTrade"
          link
          class="ml-3 link-btn !text-white"
          :title="t('moduleRt.adjustment.submit')"
          @click="submitMockTrade"
        >
          <OkayIcon />
        </el-button>
      </el-divider>
      <el-form v-if="manualTradeFormVisible" v-model="mockTradeRef" label-width="auto" inline>
        <el-row>
          <el-col :span="12">
            <el-form-item :label="t('module.contracts')">
              <el-select
                id="optMockTradeItem"
                v-model="mockTradeRef.item"
                value-key="id"
                style="width: 130px"
              >
                <el-option
                  v-for="(item, i) in props.moduleContracts"
                  :key="i"
                  :label="locale === 'zh' ? item.name : item.symbol"
                  :value="item"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item prop="act" :label="t('module.actions')">
              <el-select id="optMockTradeAction" v-model="actOfMockTrade" style="width: 130px">
                <el-option :label="t('moduleRt.adjustment.bk')" value="BK" />
                <el-option :label="t('moduleRt.adjustment.sk')" value="SK" />
                <el-option
                  :disabled="!canBuyClose"
                  :label="t('moduleRt.adjustment.bp')"
                  value="BP"
                />
                <el-option
                  :disabled="!canSellClose"
                  :label="t('moduleRt.adjustment.sp')"
                  value="SP"
                />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row>
          <el-col :span="12">
            <el-form-item prop="price" :label="t('tradePanel.price')">
              <el-input
                id="txtMockTradePrice"
                v-model="mockTradeRef.price"
                type="number"
                style="width: 130px"
                @click="e => e.target.select()"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item prop="volume" :label="t('tradePanel.volume')">
              <el-input
                id="txtMockTradeVolume"
                v-model="mockTradeRef.volume"
                type="number"
                style="width: 130px"
                @click="e => e.target.select()"
              />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <el-divider>
        {{ t("moduleRt.account") }}
        <el-tag
          id="txtModuleState"
          :type="moduleStore.currentModule?.state.includes('EMPTY') ? 'info' : 'warning'"
          class="ml-3"
        >
          {{
            {
              EMPTY: t("module.holdingVal.empty"),
              EMPTY_HEDGE: t("module.holdingVal.netEmpty"),
              HOLDING_LONG: t("module.holdingVal.long"),
              HOLDING_SHORT: t("module.holdingVal.short"),
              HOLDING_HEDGE: t("module.holdingVal.hedging")
            }[moduleStore.currentModule?.state] || t("module.holdingVal.pending")
          }}
        </el-tag>
        <el-button
          id="btnManualAdjustment"
          link
          class="ml-3 link-btn !text-white"
          :title="t('moduleRt.adjustment.title')"
          @click="() => (manualTradeFormVisible = !manualTradeFormVisible)"
        >
          <TradeIcon />
        </el-button>
      </el-divider>
      <div class="flex-1 overflow-hidden">
        <HoldingsDataGrid id="tblModulePosition" :data="modulePositions" />
      </div>
    </el-tab-pane>
    <el-tab-pane
      id="tabHistory"
      class="h-full"
      :label="t('moduleRt.tab.passed')"
      name="passed"
      lazy
    >
      <div id="elPanePassed" class="flex flex-col h-full">
        <el-divider>
          {{ t("moduleRt.performance") }}
        </el-divider>
        <div ref="perfChart" class="h-[300px] w-full" :style="{ height: '300px' }" />
        <el-divider>
          {{ t("moduleRt.dealRecords.title") }}
          <el-button link class="ml-3 link-btn !text-white" @click="downloadDealRecords">
            <DownloadIcon />
          </el-button>
        </el-divider>
        <p v-if="visibleDealRecords.length !== dealRecords.length" class="warning-msg mb-2 flex">
          <InfoIcon class="w-4 h-4 mr-1" /><span> {{ t("message.tooManyDealsToShow") }}</span>
        </p>
        <div class="flex-1 overflow-hidden">
          <el-table height="100%" :data="visibleDealRecords" border size="small">
            <el-table-column
              prop="symbol"
              :label="t('tradePanel.table.itemName')"
              width="120"
              align="center"
            >
              <template #default="scope">
                {{ locale === "zh" ? scope.row.name : scope.row.symbol }}
              </template>
            </el-table-column>
            <el-table-column
              prop="dir"
              :label="t('tradePanel.table.direction')"
              width="60"
              align="center"
            >
              <template #default="scope">
                {{
                  {
                    PD_Long: t("tradePanel.direction.long"),
                    PD_Short: t("tradePanel.direction.short")
                  }[scope.row.dir]
                }}
              </template>
            </el-table-column>
            <el-table-column
              prop="vol"
              :label="t('tradePanel.table.actionVol')"
              align="center"
              width="60"
            />
            <el-table-column
              prop="openPrice"
              :label="t('tradePanel.table.openPrice')"
              align="center"
              width="90"
            />
            <el-table-column
              prop="closePrice"
              :label="t('tradePanel.table.closePrice')"
              align="center"
              width="90"
            />
            <el-table-column
              prop="profit"
              :label="t('tradePanel.table.profit')"
              align="center"
              width="70"
            />
            <el-table-column
              prop="transactionFee"
              :label="t('tradePanel.table.transactionFee')"
              align="center"
              width="60"
            />
            <el-table-column :label="t('tradePanel.table.openTime')" align="center" width="120">
              <template #default="scope">
                {{ moment(scope.row.openTimestamp).format("YYYY-MM-DD HH:mm") }}
              </template>
            </el-table-column>
            <el-table-column :label="t('tradePanel.table.closeTime')" align="center" width="120">
              <template #default="scope">
                {{ moment(scope.row.closeTimestamp).format("YYYY-MM-DD HH:mm") }}
              </template>
            </el-table-column>
          </el-table>
        </div>
      </div>
    </el-tab-pane>
  </el-tabs>
</template>
<style>
.el-tabs__content .el-statistic__content {
  font-size: inherit;
}

.warning-msg {
  font-size: 12px;
  color: yellow;
}

.link-btn:active {
  opacity: 0.5;
}
</style>

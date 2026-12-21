<script setup lang="ts">
import { TabsPaneContext } from "element-plus";
import moment from "moment";
import { computed, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import { useTradePanelStoreHook } from "@/store/modules/tradePanel";
import { CandleType, Chart, init, KLineData } from "klinecharts";
import { getTheme } from "@/components/Chart/kline-utils";
import { nextTick } from "process";
import "@/components/Chart/i18n";

const props = defineProps({
  visible: {
    type: Boolean,
    default: false
  }
});

const formVisible = ref(false);
const chartContainer = ref();
const tradePanelStore = useTradePanelStoreHook();
const tabId = ref<string | number>("tabDeals");
const { t, locale } = useI18n();
const emit = defineEmits(["update:visible"]);
const darkTheme = getTheme("dark");
let pChart: Chart;

const distribution = ref([]);

const updatePerformanceChart = () => {
  if (pChart) {
    pChart.setStyles({ candle: { type: CandleType.Area } });
    pChart.setStyles({
      candle: {
        tooltip: {
          custom: [
            { title: "time", value: "{time}" },
            { title: "netPL", value: "{close}" }
          ]
        }
      }
    });
    let sumProfit = 0;
    const data: KLineData[] = tradePanelStore.dealRecords.map(r => {
      sumProfit += r.profit;
      return {
        close: sumProfit,
        open: undefined,
        high: undefined,
        low: undefined,
        timestamp: r.closeTimestamp
      };
    });
    const initData = {
      timestamp: tradePanelStore.dealRecords[0]?.openTimestamp || 0,
      high: 0,
      low: 0,
      open: 0,
      close: 0
    };
    pChart.clearData();
    pChart.applyNewData([initData, ...data]);
    pChart.resize();
  }
};

watch(
  () => props.visible,
  val => {
    formVisible.value = val;
    if (val) {
      tradePanelStore.updateDealRecords();
      nextTick(() => {
        if (!pChart) {
          pChart = init(chartContainer.value);
          window.addEventListener("resize", () => {
            pChart.resize();
          });
          pChart.setLocale(locale.value);
          const styleOptions = darkTheme;
          styleOptions.indicator.tooltip = undefined;
          pChart.setStyles(styleOptions);
        }
      });
    }
  }
);

watch(
  () => tradePanelStore.dealRecords,
  dealRecords => {
    const buckets = {};
    dealRecords.forEach(rec => {
      const bucketKey = Math.ceil(rec.profit / 1000);
      (buckets[bucketKey] ||= []).push(rec);
    });
    const distVal = [];
    Object.keys(buckets)
      .sort((a, b) => Number(a) - Number(b))
      .forEach(key => {
        const trades = buckets[key];
        distVal.push({
          bucket: `${key}K`,
          trades: trades.length,
          totalProfit: trades.reduce((sum, rec) => sum + rec.profit, 0)
        });
      });

    distribution.value = distVal;
  }
);

watch(
  () => tabId.value,
  val => {
    nextTick(() => {
      if (val === "tabProfitLoss") {
        pChart.clearData();
        updatePerformanceChart();
      }
    });
  }
);

watch(
  () => formVisible.value,
  val => {
    if (!val) {
      emit("update:visible", false);
    }
  }
);

const winRate = computed(() => {
  if (tradePanelStore.dealRecords.length === 0) return 0;
  const winTrades = tradePanelStore.dealRecords.filter(record => record.profit > 0).length;
  return (winTrades / tradePanelStore.dealRecords.length) * 100;
});
const pnlRatio = computed(() => {
  if (tradePanelStore.dealRecords.length === 0) return 0;
  const totalProfit = tradePanelStore.dealRecords
    .filter(record => record.profit > 0)
    .reduce((sum, record) => sum + record.profit, 0);
  const totalLoss = Math.abs(
    tradePanelStore.dealRecords
      .filter(record => record.profit < 0)
      .reduce((sum, record) => sum + record.profit, 0)
  );
  if (totalLoss === 0) return NaN;
  return totalProfit / totalLoss;
});
const totalProfit = computed(() => {
  return tradePanelStore.dealRecords.reduce((sum, record) => sum + record.profit, 0);
});
const totalTrades = computed(() => {
  return tradePanelStore.dealRecords.length;
});
const totalFee = computed(() => {
  return tradePanelStore.dealRecords.reduce((sum, record) => sum + record.transactionFee, 0);
});
const maxProfit = computed(() => {
  if (distribution.value.length === 0) return 0;
  return distribution.value.reduce(
    (max, item) => (item.totalProfit > max ? item.totalProfit : max),
    0
  );
});
</script>

<template>
  <el-dialog
    v-model="formVisible"
    :title="t('tradePanel.accountPerformance.title')"
    width="860px"
    draggable
    :modal="false"
  >
    <el-tabs
      v-model="tabId"
      stretch
      @tab-click="(tabContext: TabsPaneContext) => (tabId = tabContext.paneName)"
    >
      <el-tab-pane :label="t('tradePanel.accountPerformance.tabDeals')" name="tabDeals">
        <el-table height="400px" :data="tradePanelStore.dealRecords" border size="small">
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
            :label="t('tradePanel.table.realizedProfit')"
            align="center"
            width="100"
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
      </el-tab-pane>
      <el-tab-pane
        :label="t('tradePanel.accountPerformance.tabSummary')"
        name="tabDealsDistribution"
      >
        <el-row class="mb-2" justify="space-evenly">
          <el-col :span="4" class="justify-center flex">
            <el-statistic
              id="txtTrades"
              class="text-center"
              :title="t('moduleRt.overview.trades')"
              :value="totalTrades"
            />
          </el-col>
          <el-col :span="4" class="justify-center flex">
            <el-statistic
              id="txtWinRate"
              class="text-center"
              :title="t('moduleRt.overview.winRate')"
              :value="Number(winRate)"
            >
              <template #suffix> % </template>
            </el-statistic>
          </el-col>
          <el-col :span="4" class="justify-center flex">
            <el-statistic
              id="txtPnLRatio"
              class="text-center"
              :title="t('moduleRt.overview.profitLossRatio')"
              :value="pnlRatio"
              :precision="1"
            >
              <template #suffix> / 1 </template>
            </el-statistic>
          </el-col>
          <el-col :span="4" class="justify-center flex">
            <el-statistic
              id="txtTotalProfit"
              class="text-center"
              :title="t('moduleRt.overview.realizedProfitLoss')"
              :value="totalProfit"
            />
          </el-col>
          <el-col :span="4" class="justify-center flex">
            <el-statistic
              id="txtTotalFee"
              class="text-center"
              :title="t('moduleRt.overview.totalFees')"
              :value="totalFee"
            />
          </el-col>
        </el-row>
        <el-table :data="distribution" border size="small">
          <el-table-column
            prop="bucket"
            :label="t('accountPerf.table.profitLossDistribution')"
            width="100"
            align="center"
          />
          <el-table-column
            prop="trades"
            :label="t('accountPerf.table.trades')"
            width="100"
            align="center"
          />
          <el-table-column prop="totalProfit" :label="t('accountPerf.table.sumPnL')" align="center">
            <template #default="scope">
              <div
                :style="{
                  width: `${((600 * Math.abs(scope.row.totalProfit)) / maxProfit).toFixed(0)}px`,
                  backgroundColor: `${scope.row.totalProfit > 0 ? '#d12414' : '#03816a'}`,
                  height: '16px'
                }"
                :title="`${scope.row.totalProfit}`"
              />
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
      <el-tab-pane :label="t('tradePanel.accountPerformance.tabProfitLoss')" name="tabProfitLoss">
        <div ref="chartContainer" :style="{ height: '400px' }" />
      </el-tab-pane>
    </el-tabs>
  </el-dialog>
</template>

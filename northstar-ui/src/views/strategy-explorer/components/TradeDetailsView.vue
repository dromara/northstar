<script setup lang="ts">
import type {
  ModuleDealRecordVO,
  BacktestModuleVO,
  BacktestModuleTradeDetailsVO,
  ContractChartDescription,
  ContractSimpleInfo,
  IndicatorGroup,
  IndicatorMetadata,
  KlineInterval,
  ModuleChartDescription
} from "types/northstar";
import { computed, nextTick, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import moment from "moment";
import "@/components/Chart/i18n";
import MinusIcon from "@/assets/svg/minus.svg?component";
import PlusIcon from "@/assets/svg/plus.svg?component";
import TrashCanIcon from "@/assets/svg/trash_can.svg?component";
import {
  ActionType,
  CandleType,
  Chart,
  dispose,
  init,
  KLineData,
  registerIndicator,
  utils
} from "klinecharts";
import { getTheme } from "@/components/Chart/kline-utils";
import { makeTemplate } from "@/utils/indicatorTemplate";
import { handleIndicatorTooltipIconClick } from "@/utils/indicatorStyleDialog";
import { groupIndicators, useModuleChartIndicators } from "@/utils/moduleChartIndicators";
import strategyExplorerApi from "@/api/strategyExplorer";

const props = defineProps({
  visible: {
    type: Boolean,
    default: false
  },
  module: {
    type: Object as PropType<BacktestModuleVO>,
    default: null
  }
});

const formVisible = ref(false);
const { t, locale } = useI18n();
const closeDialog = () => {
  formVisible.value = false;
};
const emit = defineEmits(["update:visible"]);
watch(
  () => formVisible.value,
  val => {
    emit("update:visible", val);
  }
);

function binarySearchNearest<T>(dataList: T[], valueKey: keyof T, targetValue: any): number {
  let left = 0;
  let right = 0;
  for (right = dataList.length - 1; left !== right; ) {
    const midIndex = Math.floor((right + left) / 2);
    const mid = right - left;
    const midValue = dataList[midIndex][valueKey];
    if (targetValue === dataList[left][valueKey]) {
      return left;
    }
    if (targetValue === dataList[right][valueKey]) {
      return right;
    }
    if (targetValue === midValue) {
      return midIndex;
    }

    if (targetValue > midValue) {
      left = midIndex;
    } else {
      right = midIndex;
    }

    if (mid <= 2) {
      break;
    }
  }
  return left;
}

const FOCUS_MODAL = "FOCUS_MODAL";

const paddingTimestamp = (data: KLineData[], time: number) => {
  return data.filter(item => item.timestamp >= time)[0]?.timestamp || Number.NaN;
};

const addFocus = (chart: Chart, deal: ModuleDealRecordVO) => {
  const dataList = chart.getDataList();
  chart.createOverlay({
    groupId: FOCUS_MODAL,
    name: "segment",
    lock: true,
    points: [
      {
        timestamp: paddingTimestamp(dataList, deal.openTimestamp),
        value: parseFloat(deal.openPrice)
      },
      {
        timestamp: paddingTimestamp(dataList, deal.closeTimestamp),
        value: parseFloat(deal.closePrice)
      }
    ],
    styles: {
      line: {
        color: deal.dir === "PD_Long" ? "#FF0000" : "#00FF00",
        size: 4
      }
    }
  });

  setTimeout(() => {
    chart.removeOverlay({ groupId: FOCUS_MODAL });
  }, 1000);
};

/* 绩效图表相关 */
const perfChart = ref();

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

/* 交易记录相关 */
const dealRecords = ref<ModuleDealRecordVO[]>([]);
const handleRowClick = (row: ModuleDealRecordVO, isOpen: boolean) => {
  if (mChart) {
    const dataList = mChart.getDataList();
    const dataIndex = isOpen
      ? binarySearchNearest(dataList, "timestamp", row.openTimestamp)
      : binarySearchNearest(dataList, "timestamp", row.closeTimestamp);
    mChart.scrollToDataIndex(Math.min(dataIndex + 100, dataList.length), 500);
    addFocus(mChart, row);
  }
};

/* 行情图表相关 */
const selectedContract = ref<string>();
const selectedIndicator = ref<IndicatorGroup[]>([]);
const SEGMENT_GROUP = "POS_SEGMENT";
const chartLoading = ref(false);
const moduleChart = ref();
const chartData = ref<ModuleChartDescription["data"]>();

// K线周期选项，value 与后端 Interval 枚举名一致，label 与其别名一致
const INTERVAL_OPTIONS: { value: KlineInterval; label: string }[] = [
  { value: "M1", label: "1m" },
  { value: "M3", label: "3m" },
  { value: "M5", label: "5m" },
  { value: "M10", label: "10m" },
  { value: "M15", label: "15m" },
  { value: "M30", label: "30m" },
  { value: "H1", label: "1h" },
  { value: "H2", label: "2h" },
  { value: "H4", label: "4h" },
  { value: "D1", label: "1d" },
  { value: "WK1", label: "1wk" }
];
const selectedInterval = ref<KlineInterval>();
const currentChartDescriptions = computed<ContractChartDescription[]>(
  () => (selectedInterval.value && chartData.value?.[selectedInterval.value]) || []
);
const currentChartDescription = computed<ContractChartDescription>(
  () =>
    currentChartDescriptions.value.find(item => item.contract.id === selectedContract.value) ||
    currentChartDescriptions.value[0]
);
// 合约选择禁用，优先使用模组绑定的合约，否则使用图表数据中的合约
const chartContract = computed<ContractSimpleInfo>(
  () => props.module?.contract || currentChartDescription.value?.contract
);
const moduleIndicatorGroups = computed<IndicatorGroup[]>(() =>
  groupIndicators(currentChartDescription.value?.indicators || [])
);
// 已注册过的指标模板，避免重复注册导致指标颜色不断变化
const registeredIndicators = new Set<string>();
const registerIndicators = (indicators: IndicatorMetadata[]) => {
  indicators
    .filter(ind => !registeredIndicators.has(ind.name))
    .forEach(ind => {
      registerIndicator(makeTemplate(ind));
      registeredIndicators.add(ind.name);
    });
};

let mChart: Chart;
let pChart: Chart;

const darkTheme = getTheme("dark");

const makeChart = (refID: string) => {
  const chart: Chart = init(refID);
  window.addEventListener("resize", () => {
    chart.resize();
  });
  chart.setLocale(locale.value);
  chart.setStyles(darkTheme);
  // 指标 tooltip 图标：显隐切换 + 样式设置（颜色/线宽，本地缓存跨会话生效）
  chart.subscribeAction(ActionType.OnTooltipIconClick, data => {
    handleIndicatorTooltipIconClick(chart, data);
  });
  return chart;
};

// 指标组设置本地缓存（按 模组 + 合约 持久化，跨周期共享）
const indicatorStore = useModuleChartIndicators({
  storageKey: () =>
    selectedContract.value && `${props.module.moduleName}_${selectedContract.value}`,
  availableIndicators: () => moduleIndicatorGroups.value.flatMap(group => group.members),
  getChart: () => mChart
});

const addIndicator = () => indicatorStore.add(selectedIndicator.value);

const removeIndicator = () => indicatorStore.remove(selectedIndicator.value);

const clearIndicator = () => indicatorStore.clear();

const updatePerformanceChart = () => {
  if (pChart) {
    pChart.setStyles({ candle: { type: CandleType.Area } });
    pChart.setStyles({
      candle: {
        tooltip: {
          custom: [
            { title: "time", value: "{time}" },
            { title: "realizedPL", value: "{close}" }
          ]
        }
      }
    });
    let sumProfit = 0;
    let accFee = 0;
    const data: KLineData[] = dealRecords.value.map(r => {
      sumProfit += r.profit;
      accFee += r.transactionFee;
      return {
        accFee: accFee,
        close: sumProfit,
        open: undefined,
        high: undefined,
        low: undefined,
        timestamp: r.closeTimestamp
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
    pChart.clearData();
    pChart.applyNewData([initData, ...data]);
    pChart.createIndicator("accFee", true, { id: "candle_pane" });
  }
};

const getChartData = (): KLineData[] => {
  if (!currentChartDescription.value) {
    return [];
  }
  const fields = currentChartDescription.value.fields;
  const data: KLineData[] = currentChartDescription.value.timedValues.map(tv =>
    fields.reduce(
      (obj, field, i) => {
        obj[field] = tv.values[i];
        return obj;
      },
      { timestamp: 0, high: 0, low: 0, open: 0, close: 0 }
    )
  );
  return data;
};

const makePositionLines = () => {
  mChart.removeOverlay({ groupId: SEGMENT_GROUP });
  const data: KLineData[] = getChartData();
  if (data.length > 2) {
    const startTime = data[0].timestamp;
    dealRecords.value.forEach(item => {
      if (startTime > item.closeTimestamp) {
        return;
      }
      mChart.createOverlay(
        {
          groupId: SEGMENT_GROUP,
          name: "segment",
          lock: true,
          points: [
            {
              timestamp: paddingTimestamp(data, item.openTimestamp),
              value: parseFloat(item.openPrice)
            },
            {
              timestamp: paddingTimestamp(data, item.closeTimestamp),
              value: parseFloat(item.closePrice)
            }
          ],
          styles: {
            line: {
              color: item.dir === "PD_Long" ? "#FF0000" : "#00FF00",
              size: 2
            }
          }
        },
        "candle_pane"
      );
    });
  }
};

const applyChartData = () => {
  if (!mChart) return;
  mChart.removeOverlay({ groupId: SEGMENT_GROUP });
  mChart.clearData();
  mChart.applyNewData(getChartData());
  // 恢复当前周期下可用的缓存指标
  indicatorStore.restore();
  makePositionLines();
};

watch(
  () => props.visible,
  val => {
    formVisible.value = val;

    nextTick(() => {
      if (val) {
        mChart = makeChart(moduleChart.value);

        pChart = makeChart(perfChart.value);
        chartLoading.value = true;
        chartData.value = undefined;
        dealRecords.value = [];
        selectedContract.value = undefined;
        selectedInterval.value = undefined;

        strategyExplorerApi
          .getModuleTradeDetails(props.module.moduleName)
          .then((vo: BacktestModuleTradeDetailsVO) => {
            dealRecords.value = vo.dealRecords || [];
            chartData.value = vo.chartData?.data;
            if (!vo.chartData) {
              chartLoading.value = false;
              return;
            }
            selectedContract.value =
              props.module.contract?.id || currentChartDescription.value?.contract?.id;
            // 默认选中第一个有数据的K线周期，否则默认1分钟
            selectedInterval.value =
              INTERVAL_OPTIONS.find(opt =>
                chartData.value?.[opt.value]?.some(item => item.timedValues.length)
              )?.value || "M1";

            updatePerformanceChart();
          });
      } else {
        dispose(moduleChart.value);
        dispose(perfChart.value);
      }
    });
  }
);
watch(
  () => selectedInterval.value,
  val => {
    if (!val || !mChart) return;
    selectedIndicator.value = [];
    // 注册当前周期下尚未注册过的指标模板
    currentChartDescriptions.value.forEach(item => registerIndicators(item.indicators));
    applyChartData();
    chartLoading.value = false;
  }
);
</script>
<template>
  <el-dialog v-model="formVisible" fullscreen :before-close="closeDialog">
    <el-container v-loading="chartLoading" style="height: calc(100vh - 48px)">
      <el-aside class="flex flex-col pr-4" width="500px">
        <el-divider>
          {{ t("moduleRt.performance") }}
        </el-divider>
        <div ref="perfChart" class="h-[300px] w-full" :style="{ height: '300px' }" />
        <el-divider>
          {{ t("moduleRt.dealRecords.title") }}
        </el-divider>
        <div class="flex-1 overflow-hidden">
          <el-table
            height="100%"
            :data="dealRecords"
            border
            size="small"
            :row-style="{ cursor: 'pointer' }"
            @row-click="row => handleRowClick(row, true)"
            @row-dblclick="row => handleRowClick(row, false)"
          >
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
              width="90"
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
      </el-aside>
      <el-container>
        <el-header>
          <div class="w-full mb-3 flex justify-end mr-16">
            <el-select id="optChartPeriod" v-model="selectedInterval" class="ml-3 max-w-[80px]">
              <el-option
                v-for="item in INTERVAL_OPTIONS"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
            <el-select
              v-model="selectedContract"
              class="ml-3 max-w-[160px]"
              value-key="id"
              disabled
              :placeholder="t('moduleRt.placeholder.constract')"
            >
              <el-option
                v-if="chartContract"
                :label="locale === 'zh' ? chartContract.name : chartContract.symbol"
                :value="chartContract.id"
              />
            </el-select>
            <el-select
              v-model="selectedIndicator"
              class="ml-3 max-w-[180px]"
              :placeholder="t('moduleRt.placeholder.indicator')"
              value-key="name"
              multiple
              collapse-tags
              clearable
            >
              <el-option
                v-for="(item, i) in moduleIndicatorGroups"
                :key="i"
                :label="item.name"
                :value="item"
              />
            </el-select>
            <el-button :title="t('moduleRt.btnTitles.addIndicator')" @click="addIndicator"
              ><PlusIcon
            /></el-button>
            <el-button :title="t('moduleRt.btnTitles.removeIndicator')" @click="removeIndicator"
              ><MinusIcon
            /></el-button>
            <el-button :title="t('moduleRt.btnTitles.clearIndicator')" @click="clearIndicator"
              ><TrashCanIcon
            /></el-button>
          </div>
        </el-header>
        <el-main class="p-0">
          <div ref="moduleChart" class="h-full w-full" />
        </el-main>
      </el-container>
    </el-container>
  </el-dialog>
</template>

<script setup lang="ts">
import moduleApi from "@/api/module";
import DataBoardIcon from "@/assets/svg/data_board.svg?component";
import DataChartIcon from "@/assets/svg/data_chart.svg?component";
import DownloadIcon from "@/assets/svg/download.svg?component";
import MinusIcon from "@/assets/svg/minus.svg?component";
import PinOffIcon from "@/assets/svg/pin-off.svg?component";
import PinIcon from "@/assets/svg/pin.svg?component";
import PlusIcon from "@/assets/svg/plus.svg?component";
import RefreshOffIcon from "@/assets/svg/refresh-off.svg?component";
import RefreshIcon from "@/assets/svg/refresh.svg?component";
import TrashCanIcon from "@/assets/svg/trash_can.svg?component";
import "@/components/Chart/i18n";
import { getTheme } from "@/components/Chart/kline-utils";
import { useModuleStoreHook } from "@/store/modules/module";
import { makeTemplate } from "@/utils/indicatorTemplate";
import { handleIndicatorTooltipIconClick } from "@/utils/indicatorStyleDialog";
import { groupIndicators, useModuleChartIndicators } from "@/utils/moduleChartIndicators";
import { message } from "@/utils/message";
import { useMouseInElement } from "@vueuse/core";
import jsonToCsvExport from "json-to-csv-export";

import { ActionType, Chart, init, KLineData, registerIndicator } from "klinecharts";
import moment from "moment";
import {
  ContractChartDescription,
  ContractSimpleInfo,
  IndicatorGroup,
  IndicatorMetadata,
  KlineInterval,
  ListValue,
  ModuleChartDescription,
  ModuleDealRecordVO,
  ModuleMockTradeDTO,
  ModuleRuntimeVO
} from "types/northstar";
import { computed, onMounted, onUnmounted, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import { useRouter } from "vue-router";
import SmartLayout from "../../SmartLayout.vue";
import ModuleAccount from "../components/ModuleAccount.vue";

const moduleStore = useModuleStoreHook();
const { t, locale } = useI18n();
const router = useRouter();

const chartDescription = ref<ModuleChartDescription["data"]>();
const strategyInfos = ref([]);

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
const selectedInterval = ref<KlineInterval>("H1");

// K线周期选择按模组持久化到本地，下次打开同一模组运行时界面时默认使用上次选择的周期
const INTERVAL_STORAGE_PREFIX = "moduleRtInterval_";
const intervalStorageKey = () =>
  `${INTERVAL_STORAGE_PREFIX}${moduleStore.currentModule.description.name}`;
const saveIntervalPreference = (interval: KlineInterval) => {
  localStorage.setItem(intervalStorageKey(), interval);
};
const restoreIntervalPreference = () => {
  const saved = localStorage.getItem(intervalStorageKey());
  if (!saved) {
    return;
  }
  if (INTERVAL_OPTIONS.some(opt => opt.value === saved)) {
    selectedInterval.value = saved as KlineInterval;
  } else {
    // 清理无效的历史数据
    localStorage.removeItem(intervalStorageKey());
  }
};

const currentChartDescriptions = computed<ContractChartDescription[]>(
  () => (selectedInterval.value && chartDescription.value?.[selectedInterval.value]) || []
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
const displayInfos = ref<ListValue>();
const dealRecords = ref<ModuleDealRecordVO[]>([]);
const moduleRt = ref<ModuleRuntimeVO>();

/* 控制栏相关 START */
const showDeal = ref(false);
const selectedContract = ref<ContractSimpleInfo>();
const moduleContracts = computed(() => {
  if (!moduleStore.currentModule) {
    return [];
  }
  return moduleStore.currentModule.description.bindedContracts;
});
const selectedIndicator = ref<IndicatorGroup[]>();
const moduleIndicatorGroups = computed(() => {
  if (!selectedContract.value) {
    return [];
  }
  return groupIndicators(
    currentChartDescriptions.value
      .filter(item => item.contract.id === selectedContract.value.id)
      .flatMap(item => item.indicators)
  );
});

// 指标组设置本地缓存（按 模组 + 合约 持久化，跨周期共享）
const indicatorStore = useModuleChartIndicators({
  storageKey: () =>
    selectedContract.value &&
    `${moduleStore.currentModule.description.name}_${selectedContract.value.id}`,
  availableIndicators: () => moduleIndicatorGroups.value.flatMap(group => group.members),
  getChart: () => chart
});

const addIndicator = () => {
  if (selectedIndicator.value) {
    indicatorStore.add(selectedIndicator.value);
  }
};

const removeIndicator = () => {
  if (selectedIndicator.value) {
    indicatorStore.remove(selectedIndicator.value);
  }
};

const clearIndicator = () => indicatorStore.clear();

const getChartData = (): KLineData[] => {
  if (!selectedContract.value) {
    return [];
  }
  const contractChartDescription: ContractChartDescription = currentChartDescriptions.value.find(
    item => item.contract.id === selectedContract.value.id
  );
  if (!contractChartDescription) {
    return [];
  }
  const fields = contractChartDescription.fields;
  const data: KLineData[] = contractChartDescription.timedValues.map(tv =>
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
const downloadChartData = () => {
  const data = getChartData().map(item => {
    item["time"] = moment(item.timestamp).format("YYYY-MM-DD HH:mm");
    return item;
  });
  if (!data.length) {
    return;
  }
  jsonToCsvExport({ data });
};

const SEGMENT_GROUP = "POS_SEGMENT";

const paddingTimestamp = (data: KLineData[], time: number) => {
  return data.filter(item => item.timestamp >= time)[0]?.timestamp || Number.NaN;
};

const makePositionLines = () => {
  chart.removeOverlay({ groupId: SEGMENT_GROUP });
  const chartData: KLineData[] = getChartData();
  if (chartData.length > 2) {
    const startTime = chartData[0].timestamp;
    const createSegmentLine = (
      dir: string,
      openTimestamp: number,
      openPrice: number,
      closeTimestamp: number,
      closePrice: number
    ) => {
      const startTs = paddingTimestamp(chartData, openTimestamp);
      const endTs = paddingTimestamp(chartData, closeTimestamp);
      if (isNaN(startTs) || isNaN(endTs)) {
        return;
      }
      chart.createOverlay(
        {
          groupId: SEGMENT_GROUP,
          name: "segment",
          lock: true,
          points: [
            { timestamp: startTs, value: openPrice },
            { timestamp: endTs, value: closePrice }
          ],
          styles: {
            line: {
              color: dir === "PD_Long" ? "#FF0000" : "#00FF00",
              size: 2
            }
          }
        },
        "candle_pane"
      );
    };
    dealRecords.value
      .filter(item => item.contractId === selectedContract.value.id)
      .forEach(item => {
        if (startTime > item.closeTimestamp) {
          return;
        }
        createSegmentLine(
          item.dir,
          item.openTimestamp,
          parseFloat(item.openPrice),
          item.closeTimestamp,
          parseFloat(item.closePrice)
        );
      });
    // 持仓中的头寸：按每一笔实际开仓成交绘制持仓线，终点为图表最后一根K线的收盘价
    const lastBar = chartData[chartData.length - 1];
    moduleRt.value?.accountRt?.modulePositions
      ?.filter(item => item.contractId === selectedContract.value.id)
      .forEach(item => {
        (item.openTrades || [])
          .filter(t => t.timestamp && t.timestamp <= lastBar.timestamp)
          .forEach(t => {
            createSegmentLine(
              item.dir,
              t.timestamp,
              parseFloat(t.price),
              lastBar.timestamp,
              lastBar.close
            );
          });
      });
  }
};
const togglePositionLines = () => {
  if (!chart) return;
  showDeal.value = !showDeal.value;
  if (showDeal.value) {
    makePositionLines();
  } else {
    chart.removeOverlay({ groupId: SEGMENT_GROUP });
  }
};
watch([() => dealRecords.value, () => moduleRt.value], () => {
  if (showDeal.value) {
    makePositionLines();
  }
});

/* 控制栏相关 END */

/* 图表相关 START */
const chartLoading = ref(false);
const moduleChart = ref();

let chart: Chart;

const loadData = () => {
  const req1 = moduleApi
    .moduleDealRecords(moduleStore.currentModule.description.name)
    .then(result => (dealRecords.value = result));
  const req2 = moduleApi
    .moduleRuntime(moduleStore.currentModule.description.name)
    .then(rt => (moduleRt.value = rt));
  const req3 = moduleApi
    .moduleChartDescription(moduleStore.currentModule.description.name)
    .then((result: ModuleChartDescription) => {
      chartDescription.value = result.data;
      strategyInfos.value = result.strategyInfos;
      // 默认选中第一个有数据的K线周期
      if (!selectedInterval.value || !currentChartDescriptions.value.length) {
        selectedInterval.value =
          INTERVAL_OPTIONS.find(opt => chartDescription.value?.[opt.value]?.length)?.value || "M1";
      }
    })
    .finally(() => (chartLoading.value = false));
  return Promise.all([req1, req2, req3]);
};

onMounted(() => {
  if (!moduleStore.currentModule) {
    message(t("message.chooseAModuleFirst"), { type: "warning" });
    router.push({ name: "ModuleManagement" });
    return;
  }
  if (moduleStore.currentModule) {
    chart = init(moduleChart.value);
    window.addEventListener("resize", () => {
      chart.resize();
    });
    chart.setLocale(locale.value);
    chart.setStyles(getTheme("dark"));
    // 指标 tooltip 图标：显隐切换 + 样式设置（颜色/线宽，本地缓存跨会话生效）
    chart.subscribeAction(ActionType.OnTooltipIconClick, data => {
      handleIndicatorTooltipIconClick(chart, data);
    });

    restoreIntervalPreference();
    chartLoading.value = true;
    loadData().then(() => {
      currentChartDescriptions.value.forEach(item => {
        if (!selectedContract.value) {
          selectedContract.value = item.contract;
          // 当合约为空时，代表了第一次加载，只有第一次加载时才注册指标，避免指标颜色不断变化
          registerIndicators(item.indicators);
        }
      });
    });
  }
});

watch(
  () => selectedContract.value,
  val => {
    if (val) {
      selectedIndicator.value = [];
      showDeal.value = false;
      chart.removeOverlay({ groupId: SEGMENT_GROUP });
      // 注册该合约在当前周期下的指标模板，确保恢复缓存指标时模板可用
      currentChartDescriptions.value
        .filter(item => item.contract.id === val.id)
        .forEach(item => registerIndicators(item.indicators));
      chart.clearData();
      chart.applyNewData(getChartData());
      // 恢复当前周期与合约下可用的缓存指标
      indicatorStore.restore();
    }
  }
);

watch(
  () => chartDescription.value,
  val => {
    chart.clearData();
    chart.applyNewData(getChartData());
  }
);

watch(
  () => selectedInterval.value,
  () => {
    if (!chart || !selectedContract.value) return;
    selectedIndicator.value = [];
    // 注册当前周期下尚未注册过的指标模板
    currentChartDescriptions.value.forEach(item => registerIndicators(item.indicators));
    chart.clearData();
    chart.applyNewData(getChartData());
    // 切换周期后自动恢复当前周期下可用的缓存指标
    indicatorStore.restore();
    if (showDeal.value) {
      makePositionLines();
    }
  }
);
/* 图表相关 END*/

/* 活动面板相关 START */
const autoRefresh = ref(false);
const hasOpen = ref(true);
const pinned = ref(false);
const layout = ref();
const { x, isOutside } = useMouseInElement(layout);
watch(
  () => x.value,
  val => {
    if (!isOutside.value && val < 20) {
      hasOpen.value = true;
    } else if (hasOpen.value && (isOutside.value || val > 500) && !pinned.value) {
      hasOpen.value = false;
    }
  }
);
let timer;
watch(
  () => autoRefresh.value,
  val => {
    if (val) {
      timer = setInterval(async () => {
        if (chart) {
          await loadData();
          const data = getChartData();
          chart.clearData();
          chart.applyNewData(data);
        }
      }, 4000);
    } else if (timer) {
      clearInterval(timer);
    }
  }
);

const handleMockTrade = (mock: ModuleMockTradeDTO) => {
  mock.moduleName = moduleStore.currentModule.description.name;
  moduleApi.submitMockTrade(mock).then(loadData);
};
/* 活动面板相关 END */

onUnmounted(() => {
  if (timer) {
    clearInterval(timer);
  }
});
</script>

<template>
  <SmartLayout ref="layout" v-loading="chartLoading" class="module-rt">
    <template #header>
      <div class="w-full mb-3 flex justify-end mr-16">
        <el-select
          v-model="selectedInterval"
          class="ml-3 max-w-[80px]"
          @change="saveIntervalPreference"
        >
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
          :placeholder="t('moduleRt.placeholder.constract')"
        >
          <el-option
            v-for="(item, i) in moduleContracts"
            :key="i"
            :label="locale === 'zh' ? item.name : item.symbol"
            :value="item"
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
        <el-button
          :title="
            showDeal ? t('moduleRt.btnTitles.hideHoldings') : t('moduleRt.btnTitles.showHoldings')
          "
          @click="togglePositionLines"
        >
          <DataChartIcon v-if="showDeal" />
          <DataBoardIcon v-else />
        </el-button>
        <el-select
          v-if="strategyInfos.length"
          v-model="displayInfos"
          class="ml-3 max-w-[140px]"
          :placeholder="t('moduleRt.placeholder.infos')"
          value-key="name"
          clearable
        >
          <el-option v-for="(item, i) in strategyInfos" :key="i" :label="item.name" :value="item" />
        </el-select>
        <el-button
          class="!ml-12"
          :title="t('moduleRt.btnTitles.downloadChartData')"
          @click="downloadChartData"
          ><DownloadIcon
        /></el-button>
      </div>
    </template>
    <template #default>
      <div
        v-if="displayInfos"
        class="flex flex-col fixed right-[100px] opacity-50 z-20 bg-slate-800 p-3 rounded-lg"
      >
        <h4>{{ displayInfos.name }}</h4>
        <dl v-for="(item, i) in displayInfos.value" :key="i" class="flex">
          <dt class="mr-3">{{ item.name }}</dt>
          <dd>{{ item.value }}</dd>
        </dl>
      </div>
      <div ref="moduleChart" class="h-full w-full" />
    </template>
    <template #popups>
      <el-drawer v-model="hasOpen" direction="ltr" :size="500" :show-close="false">
        <template #header="{ titleId, titleClass }">
          <h2 :id="titleId" :class="titleClass">
            {{ t("moduleRt.title", { moduleName: moduleStore.currentModule?.description.name }) }}
          </h2>
          <el-tag v-if="moduleStore.currentModule?.enabled" class="mr-3" type="success">{{
            t("module.enableVal.enabled")
          }}</el-tag>
          <el-tag v-else class="mr-3">{{ t("module.enableVal.disabled") }}</el-tag>
          <div class="flex">
            <el-checkbox
              v-model="autoRefresh"
              class="toggle-button !mx-3"
              :title="t('moduleRt.auto-refreshing')"
            >
              <RefreshIcon v-if="autoRefresh" />
              <RefreshOffIcon v-else />
            </el-checkbox>
            <el-checkbox v-model="pinned" class="toggle-button" :title="t('moduleRt.pinPanel')">
              <PinIcon v-if="pinned" />
              <PinOffIcon v-else />
            </el-checkbox>
          </div>
        </template>
        <ModuleAccount
          :deal-records-data="dealRecords"
          :module-runtime="moduleRt"
          :module-contracts="moduleContracts"
          @submit-mock-trade="handleMockTrade"
        />
      </el-drawer>
    </template>
  </SmartLayout>
</template>

<style>
.module-rt .el-overlay {
  position: absolute !important;
  background-color: transparent;
  border-top: 1px solid var(--pure-border-color);
  border-right: 1px solid var(--pure-border-color);
}

.main-content .el-drawer__header {
  margin-bottom: 0;
  color: rgb(254 254 254 / 90%);
}

.toggle-button .el-checkbox__inner {
  display: none;
}
</style>

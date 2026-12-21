<script setup lang="ts">
import FastForwardIcon from "@/assets/svg/btn_fast_forward.svg?component";
import MoreIcon from "@/assets/svg/more.svg?component";
import PlayNextIcon from "@/assets/svg/btn_play_next.svg?component";
import PauseIcon from "@/assets/svg/btn_pause.svg?component";
import PlayIcon from "@/assets/svg/btn_play.svg?component";
import ChartIcon from "@/assets/svg/chart.svg?component";
import ChartComponent from "@/components/Chart";
import ContractSelection from "@/components/ContractSelection/index.vue";
import { useGatewayStoreHook } from "@/store/modules/gateway";
import { useTradePanelStoreHook } from "@/store/modules/tradePanel";
import { Bottom, Refresh, Tools, Top } from "@element-plus/icons-vue";
import { ChartSettings, GatewayVO, PlaybackStatusVO } from "types/northstar";
import { computed, nextTick, onMounted, reactive, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import SmartLayout from "../SmartLayout.vue";
import PlaybackControllerForm from "../gateway/components/PlaybackControllerForm.vue";
import ChartPreference from "./ChartPreference.vue";
import { useBreakpoints } from "@vueuse/core";
import { usePlaybackStoreHook } from "@/store/modules/playback";
import { message } from "@/utils/message";
import playbackApi from "@/api/playback";
import marketDataApi from "@/api/marketData";
import { useTags } from "@/layout/hooks/useTag";
import { useResizeObserver } from "@pureadmin/utils";

defineOptions({
  name: "MultiCharts"
});

const { pureSetting } = useTags();
const tradePanelStore = useTradePanelStoreHook();
const gatewayStore = useGatewayStoreHook();
const playbackStore = usePlaybackStoreHook();
const { t } = useI18n();

const playbackController = ref();
const settings = ref<ChartSettings[]>([]);
const updateCnt = ref(0);

const channel = ref();
const playbackPanelVisible = ref(false);
const preferenceVisible = ref(false);
const charts = ref(1);
const openTour = ref(false);
const disableTour = ref(false);

watch(
  () => tradePanelStore.isTradePanelOpen,
  () => {
    if (!tradePanelStore.panelOverlap) updateCnt.value++;
  }
);
watch(
  () => tradePanelStore.panelOverlap,
  () => updateCnt.value++
);
watch(
  () => pureSetting.hiddenSideBar,
  () => {
    updateCnt.value++;
  }
);

watch(
  () => disableTour.value,
  val => {
    if (val) {
      localStorage.setItem("disableTour_Multicharts", "true");
    }
  }
);

useResizeObserver(".pageLayout", () => {
  updateCnt.value++;
});

onMounted(() => {
  const disableTourVal = localStorage.getItem("disableTour_Multicharts");
  if (disableTourVal) {
    disableTour.value = true;
  }
});

const scrollingTop = () => {
  const el = document.querySelector(".scrolling-content .el-scrollbar__wrap");
  el.scrollTop = 0;
};

const scrollingBottom = () => {
  const el = document.querySelector(".scrolling-content .el-scrollbar__wrap");
  el.scrollTop = el.scrollHeight;
};

const periodsOpt = ["1m", "3m", "5m", "10m", "15m", "30m", "1h", "2h", "4h", "1d", "1wk"];
const gridColMap = {
  1: "grid-cols-1",
  2: "grid-cols-2",
  3: "grid-cols-2",
  4: "grid-cols-2",
  5: "grid-cols-3",
  6: "grid-cols-3",
  9: "grid-cols-3",
  12: "grid-cols-3"
};

/* 选择图表数、品种与周期 */
const form = reactive({
  numOfChart: 1,
  period: undefined,
  item: undefined,
  periods: [],
  items: []
});

const isProgrammaticChange = ref(false);

watch(
  () => form.numOfChart,
  (val, oldVal) => {
    if (isProgrammaticChange.value) return;
    if (val < oldVal) {
      form.items = [];
      form.periods = [];
    }
  }
);

const isSingleItem = computed(() => {
  return form.numOfChart === 1;
});

const isSinglePeriod = computed(() => {
  return form.numOfChart === 1;
});

const selectedItems = computed(() => {
  if (isSingleItem.value) {
    return form.item ? [form.item] : [];
  }
  return form.items;
});

const selectedPeriods = computed(() => {
  if (isSinglePeriod.value) {
    return form.period ? [form.period] : [];
  }
  return form.periods;
});

const makeSettings = () => {
  const arr: ChartSettings[] = [];
  while (arr.length < form.numOfChart) {
    for (let i = 0; i < selectedItems.value.length; i++) {
      for (let j = 0; j < selectedPeriods.value.length; j++) {
        arr.push({
          item: selectedItems.value[i],
          period: selectedPeriods.value[j],
          dataType: channel.value
        });
        if (arr.length === form.numOfChart) {
          return arr;
        }
      }
    }
  }
};

const onPageSettingsUpdate = async () => {
  if (!selectedItems.value.length || !selectedPeriods.value.length) {
    return;
  }
  // 以 contract + interval 为唯一键，当图表数过大时提示并中止操作
  const uniqueKeysCount = selectedItems.value.length * selectedPeriods.value.length;
  if (form.numOfChart > uniqueKeysCount) {
    const newNum = uniqueKeysCount;
    isProgrammaticChange.value = true;
    form.numOfChart = newNum;
    nextTick(() => {
      isProgrammaticChange.value = false;
    });
    message(t("message.numOfChartAutoAdjusted", { newNum }), { type: "warning" });
    return;
  }
  const arr = periodsOpt;
  for (var i = 0; i < arr.length; i++) {
    if (selectedPeriods.value.includes(arr[i]) && !["1d", "1wk"].includes(arr[i])) {
      playbackStore.stepInterval = arr[i];
      break;
    }
  }
  let status: PlaybackStatusVO = null;
  if (channel.value === "PLAYBACK") {
    status = await playbackApi.getStatus();
    await playbackApi.pause();
  }
  if (channel.value === "PLAYBACK" && playbackStore.playbackState === "PRELOADING") {
    message(t("message.notAllowToUpdateCharts"), { type: "warning" });
    return;
  }
  updateCnt.value++;
  settings.value = makeSettings();
  marketDataApi.subscribeContracts(
    [...new Set(settings.value.map(item => item.item.id)).values()],
    [...new Set(settings.value.map(item => item.period)).values()]
  );
  charts.value = form.numOfChart;
  if (form.numOfChart > 6 && !disableTour.value) {
    openTour.value = true;
  }
  if (status?.state === "PLAYING") {
    await playbackApi.start();
  }
  setTimeout(() => {
    if (channel.value === "PLAYBACK") {
      playbackStore.refreshStatus();
    }
  }, 1000);
};

const onTogglePreference = () => {
  preferenceVisible.value = true;
};

const canRefresh = computed(() => {
  return !!selectedItems.value?.length && !!selectedPeriods.value?.length;
});

const showPlaybackCtrl = computed(() => {
  return channel.value === "PLAYBACK";
});

const availableChannel = computed(() => {
  return gatewayStore.gatewayList
    .filter((item: GatewayVO) => item.description.gatewayUsage === "MARKET_DATA")
    .map((item: GatewayVO) => item.description.gatewayId);
});

const chartHeight = computed(() => {
  return i => {
    const divider =
      (i === 0 && (settings.value.length === 3 || settings.value.length === 5)) ||
      settings.value.length < 3
        ? 1
        : 2;
    return `calc(${100 / divider}vh - ${(tradePanelStore.fixedOccupationHeight + tradePanelStore.panelHeight) / divider}px) !important`;
  };
});

const gridCols = computed(() => {
  return gridColMap[charts.value];
});

const onChannelChange = () => {
  form.item = undefined;
  form.items = [];
};

const handlePreload = () => {
  playbackStore.preload();
};

const handlePause = () => {
  playbackStore.pause();
};

const handleStart = () => {
  playbackStore.start();
};

const handlePlayNext = () => {
  playbackStore.playByStep();
};

const canReset = computed(() => {
  return playbackStore.playbackState !== "PLAYING" && playbackStore.playbackState !== "PRELOADING";
});

const canStart = computed(() => {
  return playbackStore.playbackState === "PRELOADED";
});

const canPause = computed(() => {
  return playbackStore.playbackState === "PLAYING";
});

const canPreload = computed(() => {
  return playbackStore.playbackState === "INITIAL";
});

const { greater } = useBreakpoints({ compact: 1520 });
const enoughSpace = greater("compact");
</script>

<template>
  <SmartLayout class="pageLayout">
    <template #header>
      <el-form :inline="true" :model="form" class="demo-form-inline">
        <el-form-item
          v-if="enoughSpace"
          :label="`${enoughSpace ? t('multicharts.numOfCharts') : ''}`"
        >
          <el-select
            id="optNumOfChart"
            v-model="form.numOfChart"
            :style="{ width: '60px' }"
            :title="`${!enoughSpace ? t('multicharts.numOfCharts') : ''}`"
          >
            <el-option label="1" :value="1" />
            <el-option label="2" :value="2" />
            <el-option label="3" :value="3" />
            <el-option label="4" :value="4" />
            <el-option label="5" :value="5" />
            <el-option label="6" :value="6" />
            <el-option label="9" :value="9" />
            <el-option label="12" :value="12" />
          </el-select>
        </el-form-item>
        <el-form-item :label="`${enoughSpace ? t('priceboard.channelType') : ''}`">
          <el-select
            id="optChannel"
            v-model="channel"
            :style="{ width: '130px' }"
            :title="`${!enoughSpace ? t('priceboard.channelType') : ''}`"
            @change="onChannelChange"
          >
            <el-option v-for="(item, i) in availableChannel" :key="i" :label="item" :value="item" />
          </el-select>
        </el-form-item>
        <el-form-item :label="`${enoughSpace ? t('multicharts.items') : ''}`">
          <ContractSelection
            v-if="isSingleItem"
            id="optItems"
            v-model="form.item"
            subscribed-only
            :channel-type="channel"
            :style="{ width: '240px' }"
            :title="`${!enoughSpace ? t('multicharts.items') : ''}`"
          />
          <ContractSelection
            v-else
            id="optItems"
            v-model="form.items"
            multiple
            subscribed-only
            :channel-type="channel"
            :multiple-limit="form.numOfChart"
            :style="{ width: '240px' }"
            :title="`${!enoughSpace ? t('multicharts.items') : ''}`"
          />
        </el-form-item>
        <el-form-item :label="`${enoughSpace ? t('multicharts.periods') : ''}`">
          <el-select
            v-if="isSinglePeriod"
            id="optPeriods"
            v-model="form.period"
            :style="{ width: '140px' }"
            :title="`${!enoughSpace ? t('multicharts.periods') : ''}`"
          >
            <el-option v-for="(item, i) in periodsOpt" :key="i" :label="item" :value="item" />
          </el-select>
          <el-select
            v-else
            id="optPeriods"
            v-model="form.periods"
            multiple
            collapse-tags
            clearable
            :multiple-limit="form.numOfChart"
            :style="{ width: '140px' }"
            :title="`${!enoughSpace ? t('multicharts.periods') : ''}`"
          >
            <el-option v-for="(item, i) in periodsOpt" :key="i" :label="item" :value="item" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button
            v-if="enoughSpace"
            id="btnRefresh"
            :disabled="!canRefresh"
            :icon="Refresh"
            @click="onPageSettingsUpdate"
          >
            {{ t("action.refresh") }}
          </el-button>
          <el-button
            v-else
            id="btnRefresh"
            :disabled="!canRefresh"
            :icon="Refresh"
            :title="t('action.refresh')"
            @click="onPageSettingsUpdate"
          />
          <el-button
            v-if="enoughSpace"
            id="btnChartSettings"
            :icon="Tools"
            @click="onTogglePreference"
          >
            {{ t("action.preference") }}
          </el-button>
          <el-button
            v-else
            id="btnChartSettings"
            :icon="Tools"
            :title="t('action.preference')"
            @click="onTogglePreference"
          />
        </el-form-item>
        <!-- 回放控制 -->
        <el-form-item
          v-if="showPlaybackCtrl"
          :label="enoughSpace ? t('action.playbackControl') : ''"
          class="px-4 h-8"
          style="border: 1px solid var(--el-border-color); border-radius: 5px"
        >
          <el-button
            v-if="!canStart && !canPause"
            ref="btnPreload"
            :class="canPreload ? `!text-white` : ''"
            text
            size="small"
            :disabled="!canPreload"
            :title="t('gateway.playback.preload')"
            @click="handlePreload"
            ><FastForwardIcon style="width: 24px; height: 24px" />
          </el-button>
          <el-button
            v-if="canStart"
            ref="btnPlay"
            style="margin-left: 0"
            :class="canStart ? `!text-white` : ''"
            text
            size="small"
            :title="t('gateway.playback.play')"
            @click="handleStart"
            ><PlayIcon style="width: 18px; height: 18px" />
          </el-button>
          <el-button
            v-if="canPause"
            ref="btnPause"
            style="margin-left: 0"
            :class="canPause ? `!text-white` : ''"
            text
            size="small"
            :title="t('gateway.playback.pause')"
            @click="handlePause"
            ><PauseIcon style="width: 18px; height: 18px" />
          </el-button>
          <el-button
            ref="btnPlayNext"
            :disabled="!canStart"
            style="margin-left: 0"
            :class="canStart ? `!text-white` : ''"
            text
            size="small"
            :title="t('gateway.playback.playNext')"
            @click="handlePlayNext"
            ><PlayNextIcon style="width: 24px; height: 24px" />
          </el-button>
          <el-button
            text
            size="small"
            style="margin-left: 0"
            :title="t('multicharts.playbackSettingsFull')"
            @click="() => (playbackPanelVisible = true)"
          >
            <MoreIcon />
          </el-button>
        </el-form-item>
      </el-form>
    </template>
    <template #default>
      <el-scrollbar class="scrolling-content">
        <div
          v-if="settings.length"
          class="multichart-container"
          :class="['grid', gridCols]"
          :style="{ height: `100%` }"
        >
          <ChartComponent
            v-for="(item, i) in settings"
            :id="`chart${i + 1}`"
            :key="`${i}.${updateCnt}`"
            :settings="item"
            :class="i === 0 && (settings.length === 3 || settings.length === 5) ? 'row-span-2' : ''"
            :height="chartHeight(i)"
          />
          <div
            v-if="settings.length > 6"
            class="fixed right-[100px] bottom-[100px] z-50 flex flex-row"
          >
            <el-button id="btnTop" circle size="large" :icon="Top" @click="scrollingTop" />
            <el-button id="btnBottom" circle size="large" :icon="Bottom" @click="scrollingBottom" />
          </div>
        </div>
        <div v-else class="flex flex-col justify-items-center" :style="{ height: chartHeight(1) }">
          <el-empty class="h-full" :description="t('multicharts.chartsToBeAdded')">
            <template #image>
              <ChartIcon :style="{ height: `100%` }" />
            </template>
          </el-empty>
        </div>
      </el-scrollbar>
    </template>
    <template #popups>
      <PlaybackControllerForm
        v-if="!!gatewayStore.getGateway('PLAYBACK')"
        ref="playbackController"
        v-model:visible="playbackPanelVisible"
        @update-running-time="onPageSettingsUpdate"
      />
      <ChartPreference v-model:visible="preferenceVisible" />
      <el-tour v-model="openTour">
        <el-tour-step
          target="#btnBottom"
          :title="t('multicharts.tour.title')"
          :description="t('multicharts.tour.nextPage')"
        />
        <el-tour-step
          :title="t('multicharts.tour.title')"
          :description="t('multicharts.tour.prevPage')"
          placement="left"
          target="#btnTop"
        />
        <template #indicators="{ current, total }">
          <span class="text-sm align-text-bottom">{{ current + 1 }} / {{ total }}</span>
          <el-checkbox v-model="disableTour" class="ml-10">{{
            t("multicharts.tour.neverShow")
          }}</el-checkbox>
        </template>
      </el-tour>
    </template>
  </SmartLayout>
</template>
<style scoped>
@media screen and (width > 420px) {
  .card-width {
    width: 300px;
  }
}

.multichart-container .kline-container {
  border: 1px solid rgb(66 66 66);
}
</style>

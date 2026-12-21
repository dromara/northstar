<script setup lang="ts">
import ChartIcon from "@/assets/svg/chart.svg?component";
import ChartComponent from "@/components/Chart";
import ContractSelection from "@/components/ContractSelection/index.vue";
import { useGatewayStoreHook } from "@/store/modules/gateway";
import { useTradePanelStoreHook } from "@/store/modules/tradePanel";
import { Tools } from "@element-plus/icons-vue";
import { ChartSettings, GatewayVO } from "types/northstar";
import { computed, onMounted, reactive, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import SmartLayout from "../SmartLayout.vue";
import ChartPreference from "../multicharts/ChartPreference.vue";
import { usePlaybackStoreHook } from "@/store/modules/playback";
import { message } from "@/utils/message";
import marketDataApi from "@/api/marketData";
import { useResizeObserver } from "@pureadmin/utils";

defineOptions({
  name: "MobileChart"
});

const tradePanelStore = useTradePanelStoreHook();
const gatewayStore = useGatewayStoreHook();
const playbackStore = usePlaybackStoreHook();
const { t } = useI18n();

const settings = ref<ChartSettings[]>([]);
const updateCnt = ref(0);
const preferenceVisible = ref(false);
const channel = ref<string>("");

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

const periodsOpt = ["1m", "3m", "5m", "10m", "15m", "30m", "1h", "2h", "4h", "1d", "1wk"];

/* 表单数据 */
const form = reactive({
  period: "30m" as string | undefined,
  item: undefined as any
});

onMounted(() => {
  // 默认选择第一个可用行情网关
  if (availableChannel.value.length > 0 && !channel.value) {
    channel.value = availableChannel.value[0];
  }
});

const makeSettings = (): ChartSettings[] => {
  if (!form.item || !form.period || !channel.value) {
    return [];
  }
  return [
    {
      item: form.item,
      period: form.period,
      dataType: channel.value
    }
  ];
};

const availableChannel = computed(() => {
  return gatewayStore.gatewayList
    .filter((item: GatewayVO) => item.description.gatewayUsage === "MARKET_DATA")
    .map((item: GatewayVO) => item.description.gatewayId);
});

const onChannelChange = () => {
  form.item = undefined;
};

const onPageSettingsUpdate = async () => {
  if (!form.item || !form.period) {
    return;
  }

  if (playbackStore.playbackState === "PRELOADING") {
    message(t("message.notAllowToUpdateCharts"), { type: "warning" });
    return;
  }

  updateCnt.value++;
  settings.value = makeSettings();
  marketDataApi.subscribeContracts(
    [...new Set(settings.value.map(item => item.item.id)).values()],
    [...new Set(settings.value.map(item => item.period)).values()]
  );
};

// 监听表单变化自动刷新
watch(
  () => [form.item, form.period, channel.value],
  () => {
    if (form.item && form.period && channel.value) {
      onPageSettingsUpdate();
    }
  },
  { deep: true }
);

const onTogglePreference = () => {
  preferenceVisible.value = true;
};

useResizeObserver(".chartLayout", () => {
  updateCnt.value++;
});
</script>

<template>
  <SmartLayout class="chartLayout">
    <template #header>
      <div class="flex items-center gap-2 py-2">
        <el-select
          id="optChannel"
          v-model="channel"
          :placeholder="t('priceboard.channelType')"
          class="flex-1"
          style="min-width: 90px; max-width: 120px"
          @change="onChannelChange"
        >
          <el-option v-for="(item, i) in availableChannel" :key="i" :label="item" :value="item" />
        </el-select>
        <ContractSelection
          id="optItems"
          v-model="form.item"
          subscribed-only
          :channel-type="channel"
          :placeholder="t('multicharts.items')"
          class="flex-1"
          style="min-width: 100px; max-width: 120px"
        />
        <el-dropdown @command="(cmd: string) => (form.period = cmd)">
          <el-button :style="{ width: '60px' }">
            {{ form.period }}
          </el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item v-for="(item, i) in periodsOpt" :key="i" :command="item">
                {{ item }}
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        <el-button
          id="btnChartSettings"
          :icon="Tools"
          :title="t('action.preference')"
          @click="onTogglePreference"
        />
      </div>
    </template>
    <template #default>
      <div v-if="settings.length" class="mobile-chart-container">
        <ChartComponent id="chart1" :key="`0.${updateCnt}`" :settings="settings[0]" height="100%" />
      </div>
      <div v-else class="flex flex-col justify-center items-center h-full">
        <el-empty :description="t('multicharts.chartsToBeAdded')">
          <template #image>
            <ChartIcon style="height: 200px" />
          </template>
        </el-empty>
      </div>
    </template>
    <template #popups>
      <ChartPreference v-model:visible="preferenceVisible" />
    </template>
  </SmartLayout>
</template>

<style scoped>
.mobile-chart-container {
  width: 100%;
  height: 100%;
}

.mobile-chart-container :deep(.kline-container) {
  height: 100% !important;
  border: 1px solid rgb(66 66 66);
}
</style>

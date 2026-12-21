<script setup lang="ts">
/**
 * AI行情分析页
 * 选择已有的AI策略，把当前图表的指标清单（名称+参数）发给后端，
 * 由服务端按同一口径生成当下图表数据（最近N根K线+重算指标序列），
 * 再经 /northstar/review/assert（SSE 流式）调用大模型给出三态结论 + 置信度 + 理由 + 参考价位。
 * 分析结果仅供参考，用户自行判断是否操作；操作通过既有交易面板手工完成。
 */
import { computed, onMounted, onUnmounted, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import { MagicStick, ShoppingCart } from "@element-plus/icons-vue";
import SmartLayout from "../SmartLayout.vue";
import ChartComponent from "@/components/Chart";
import ContractSelection from "@/components/ContractSelection/index.vue";
import marketDataApi from "@/api/marketData";
import reviewApi, { periodToInterval } from "@/api/review";
import { message } from "@/utils/message";
import { useGatewayStoreHook } from "@/store/modules/gateway";
import { useSmartStrategyStoreHook } from "@/store/modules/smartStrategy";
import { useTradePanelStoreHook } from "@/store/modules/tradePanel";
import type {
  ChartSettings,
  ContractSimpleInfo,
  GatewayVO,
  LlmProviderVO,
  SmartAnalysisResult,
  SmartStrategyVO
} from "types/northstar";

defineOptions({
  name: "SmartAnalysis"
});

const { t } = useI18n();
const gatewayStore = useGatewayStoreHook();
const strategyStore = useSmartStrategyStoreHook();
const tradePanelStore = useTradePanelStoreHook();

const accountId = ref("");
const strategyId = ref("");
const provider = ref("");
const providers = ref<LlmProviderVO[]>([]);
const channel = ref();
const contract = ref<ContractSimpleInfo>();
const period = ref("15m");
const chartSettings = ref<ChartSettings[]>([]);
const chartKey = ref(0);
const chartRef = ref();
const analyzing = ref(false);
const result = ref<SmartAnalysisResult | null>(null);
/** 流式输出中的推理文本（done 事件到达前展示在结果卡片中） */
const streamingText = ref("");
/** 选中策略的提示词预览（列表为摘要视图，按需拉取详情缓存） */
const strategyPrompts = ref<Map<string, string>>(new Map());
let assertAbort: AbortController | null = null;

const periodOptions = ["1m", "3m", "5m", "10m", "15m", "30m", "1h", "2h", "4h", "1d", "1wk"];

const strategies = computed(() => strategyStore.list);

const currentStrategy = computed<SmartStrategyVO | undefined>(() =>
  strategyId.value ? strategyStore.getById(strategyId.value) : undefined
);

const currentStrategyPrompt = computed(
  () => (strategyId.value && strategyPrompts.value.get(strategyId.value)) || ""
);

const availableProviders = computed(() => providers.value.filter(p => p.available));

const tradeAccounts = computed(() =>
  gatewayStore.gatewayList.filter((item: GatewayVO) => item.description?.gatewayUsage === "TRADE")
);

const availableChannel = computed(() =>
  gatewayStore.gatewayList
    .filter((item: GatewayVO) => item.description?.gatewayUsage === "MARKET_DATA")
    .map((item: GatewayVO) => item.description.gatewayId)
);

// 默认选第一个可用交易账号（优先交易面板当前账号）、行情渠道、启用策略与可用平台
watch(
  tradeAccounts,
  val => {
    if (!accountId.value && val.length) {
      const panelAccount = tradePanelStore.currentAccountGateway?.description?.gatewayId;
      accountId.value =
        panelAccount && val.some(g => g.description.gatewayId === panelAccount)
          ? panelAccount
          : val[0].description.gatewayId;
    }
  },
  { immediate: true }
);
watch(
  availableChannel,
  val => {
    if (!channel.value && val.length) channel.value = val[0];
  },
  { immediate: true }
);
watch(
  strategies,
  val => {
    if (!strategyId.value && val.length) {
      strategyId.value = (val.find(s => s.enabled) || val[0]).id;
    }
  },
  { immediate: true }
);
watch(availableProviders, val => {
  if (!provider.value && val.length) provider.value = val[0].name;
});

watch(strategyId, async id => {
  if (!id || strategyPrompts.value.has(id)) return;
  try {
    const detail = await reviewApi.getStrategy(id);
    strategyPrompts.value.set(id, detail.prompt);
  } catch {
    // 策略可能被删除，预览留空
  }
});

const canAnalyze = computed(
  () =>
    !!accountId.value &&
    !!strategyId.value &&
    !!provider.value &&
    !!contract.value &&
    !analyzing.value
);

const refreshChart = () => {
  if (!contract.value || !channel.value) {
    chartSettings.value = [];
    return;
  }
  marketDataApi.subscribeContracts([contract.value.id], [period.value]);
  chartSettings.value = [{ item: contract.value, period: period.value, dataType: channel.value }];
  chartKey.value++;
};

watch([contract, period, channel], refreshChart);

const onChannelChange = () => {
  contract.value = undefined;
};

// 交易面板开合影响布局高度时重建图表（与多图同列同一处理）
watch(
  () => tradePanelStore.isTradePanelOpen,
  () => chartKey.value++
);

const verdictMeta = (verdict: string) => {
  if (verdict === "FAVORABLE")
    return { type: "success" as const, label: t("analysis.verdict.favorable") };
  if (verdict === "UNFAVORABLE")
    return { type: "danger" as const, label: t("analysis.verdict.unfavorable") };
  return { type: "warning" as const, label: t("analysis.verdict.neutral") };
};

const analyze = () => {
  if (!canAnalyze.value) return;
  // 指标清单（名称+参数）取自当前图表生效的指标规格，数值由服务端重算，保证与复盘图表同一口径
  const indicators = chartRef.value?.getChartProxy()?.getIndicatorSpecs() ?? [];
  analyzing.value = true;
  result.value = null;
  streamingText.value = "";
  assertAbort = new AbortController();
  reviewApi.assertEntryStream(
    {
      accountId: accountId.value,
      strategyId: strategyId.value,
      contractId: contract.value.id,
      interval: periodToInterval(period.value),
      indicators,
      provider: provider.value
    },
    {
      onChunk: delta => {
        streamingText.value += delta;
      },
      onDone: record => {
        result.value = {
          strategyId: strategyId.value,
          strategyName: currentStrategy.value?.name || "",
          contractId: contract.value.id,
          symbol: contract.value.name || contract.value.symbol,
          period: period.value,
          verdict: record.verdict,
          confidence: record.confidence,
          reasoning: record.reasoning,
          keyLevels: record.keyLevels,
          createdAt: record.createdAt
        };
        analyzing.value = false;
      },
      onError: err => {
        analyzing.value = false;
        message(err, { type: "error", duration: 5000 });
      }
    },
    assertAbort.signal
  );
};

const openTradePanel = () => {
  if (!tradePanelStore.isTradePanelOpen) {
    tradePanelStore.toggleTradePanel();
  }
};

onMounted(() => {
  reviewApi.listProviders().then(list => (providers.value = list));
});

onUnmounted(() => {
  assertAbort?.abort();
});
</script>

<template>
  <SmartLayout>
    <template #header>
      <el-form :inline="true" class="demo-form-inline">
        <el-form-item :label="t('review.account')">
          <el-select
            id="optAnalysisAccount"
            v-model="accountId"
            :placeholder="t('review.selectAccountTip')"
            :style="{ width: '160px' }"
          >
            <el-option
              v-for="item in tradeAccounts"
              :key="item.description.gatewayId"
              :label="item.description.gatewayId"
              :value="item.description.gatewayId"
            />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('analysis.strategy')">
          <el-select
            id="optAnalysisStrategy"
            v-model="strategyId"
            :placeholder="t('analysis.selectStrategy')"
            :style="{ width: '220px' }"
          >
            <el-option
              v-for="item in strategies"
              :key="item.id"
              :label="item.enabled ? item.name : `${item.name}（${t('strategy.disabled')}）`"
              :value="item.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('analysis.provider')">
          <el-select
            id="optAnalysisProvider"
            v-model="provider"
            :placeholder="t('analysis.noProvider')"
            :style="{ width: '140px' }"
          >
            <el-option
              v-for="p in providers"
              :key="p.name"
              :label="p.displayName + (p.available ? '' : `（${t('analysis.unavailable')}）`)"
              :value="p.name"
              :disabled="!p.available"
            />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('priceboard.channelType')">
          <el-select
            id="optAnalysisChannel"
            v-model="channel"
            :style="{ width: '120px' }"
            @change="onChannelChange"
          >
            <el-option v-for="(item, i) in availableChannel" :key="i" :label="item" :value="item" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('multicharts.items')">
          <ContractSelection
            id="optAnalysisContract"
            v-model="contract"
            subscribed-only
            :channel-type="channel"
            :style="{ width: '220px' }"
          />
        </el-form-item>
        <el-form-item :label="t('multicharts.periods')">
          <el-select id="optAnalysisPeriod" v-model="period" :style="{ width: '90px' }">
            <el-option v-for="p in periodOptions" :key="p" :label="p" :value="p" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button
            id="btnAnalyze"
            type="primary"
            :icon="MagicStick"
            :loading="analyzing"
            :disabled="!canAnalyze"
            @click="analyze"
          >
            {{ analyzing ? t("analysis.analyzing") : t("analysis.analyze") }}
          </el-button>
          <el-button id="btnOpenTradePanel" :icon="ShoppingCart" @click="openTradePanel">
            {{ t("analysis.openTradePanel") }}
          </el-button>
        </el-form-item>
      </el-form>
    </template>
    <template #default>
      <div class="analysis-body">
        <!-- 左侧：实时K线 -->
        <div class="chart-area">
          <ChartComponent
            v-if="chartSettings.length"
            id="analysisChart"
            ref="chartRef"
            :key="chartKey"
            :settings="chartSettings[0]"
            height="100%"
          />
          <div v-else class="empty-tip">
            <el-empty :description="t('analysis.selectContractTip')" />
          </div>
        </div>

        <!-- 右侧：策略与分析结果 -->
        <div class="side-panel">
          <template v-if="currentStrategy">
            <div class="strategy-brief">
              <p class="area-label">
                {{ t("analysis.strategyPrompt") }}：{{ currentStrategy.name }}
                <el-tag :type="currentStrategy.enabled ? 'success' : 'info'" size="small">
                  {{ currentStrategy.enabled ? t("strategy.enabled") : t("strategy.disabled") }}
                </el-tag>
              </p>
              <pre class="prompt-preview">{{ currentStrategyPrompt }}</pre>
            </div>
          </template>
          <div v-else class="empty-tip">
            <el-empty :description="t('analysis.noStrategy')" />
          </div>

          <div v-if="analyzing && streamingText" class="result-card">
            <div class="result-row">
              <span class="row-label">{{ t("analysis.reasoning") }}</span>
              <p class="reasoning-text">{{ streamingText }}</p>
            </div>
          </div>

          <div v-if="result" class="result-card" :class="`verdict-${result.verdict.toLowerCase()}`">
            <div class="result-header">
              <el-tag :type="verdictMeta(result.verdict).type" size="large">
                {{ verdictMeta(result.verdict).label }}
              </el-tag>
            </div>
            <div class="result-row">
              <span>{{ t("analysis.confidence") }}</span>
              <el-progress :percentage="result.confidence" :stroke-width="10" />
            </div>
            <div class="result-row">
              <span class="row-label">{{ t("analysis.reasoning") }}</span>
              <p class="reasoning-text">{{ result.reasoning }}</p>
            </div>
            <div v-if="result.keyLevels" class="result-row">
              <span class="row-label">{{ t("analysis.keyLevels") }}</span>
              <p>
                {{ t("analysis.entryZone") }}: {{ result.keyLevels.entryZoneLow }} ~
                {{ result.keyLevels.entryZoneHigh }}；{{ t("analysis.stopLoss") }}:
                {{ result.keyLevels.stopLoss }}；{{ t("analysis.takeProfit") }}:
                {{ result.keyLevels.takeProfit }}
              </p>
            </div>
            <div class="result-footer">
              <el-alert type="warning" :closable="false" :title="t('analysis.disclaimer')" />
              <el-button
                id="btnResultTradePanel"
                type="primary"
                size="small"
                :icon="ShoppingCart"
                @click="openTradePanel"
              >
                {{ t("analysis.openTradePanel") }}
              </el-button>
            </div>
          </div>
        </div>
      </div>
    </template>
  </SmartLayout>
</template>

<style scoped>
.analysis-body {
  display: flex;
  gap: 8px;
  height: 100%;
}

.chart-area {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
}

.side-panel {
  display: flex;
  flex-direction: column;
  gap: 10px;
  width: 380px;
  min-width: 340px;
  padding: 10px;
  overflow-y: auto;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
}

.area-label {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-bottom: 6px;
  font-size: 13px;
  font-weight: 600;
}

.prompt-preview {
  max-height: 160px;
  padding: 8px;
  overflow-y: auto;
  font-size: 12px;
  word-break: break-all;
  white-space: pre-wrap;
  background: var(--el-fill-color-light);
  border-radius: 4px;
}

.result-card {
  padding: 12px;
  border: 1px solid var(--el-border-color);
  border-radius: 6px;
}

.result-card.verdict-favorable {
  border-color: var(--el-color-success);
}

.result-card.verdict-unfavorable {
  border-color: var(--el-color-danger);
}

.result-card.verdict-neutral {
  border-color: var(--el-color-warning);
}

.result-header {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-bottom: 10px;
}

.result-row {
  margin-bottom: 10px;
}

.row-label {
  display: block;
  margin-bottom: 4px;
  font-size: 12px;
  font-weight: 600;
  color: var(--el-text-color-secondary);
}

.reasoning-text {
  font-size: 13px;
  line-height: 1.6;
  white-space: pre-wrap;
}

.result-footer {
  display: flex;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
}

.empty-tip {
  display: flex;
  flex: 1;
  align-items: center;
  justify-content: center;
}
</style>

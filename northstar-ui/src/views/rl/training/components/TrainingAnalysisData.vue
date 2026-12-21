<script setup lang="ts">
import rlApi from "@/api/rl";
import type {
  RLAnalysisCapabilityVO,
  RLAnalysisFeedback,
  RLAnalysisRequest,
  RLContractMetrics,
  RLEvaluationMetrics,
  RLRoundMetrics,
  RLTrainingTaskDetailVO
} from "types/rl";
import { computed, nextTick, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import AIAnalysisChatDialog from "./AIAnalysisChatDialog.vue";
import AIAnalysisReportDialog from "./AIAnalysisReportDialog.vue";
import AIAnalysisWorkspace from "./AIAnalysisWorkspace.vue";
import AnalysisTrendCharts from "./AnalysisTrendCharts.vue";
import { useAnalysisModels } from "./useAnalysisModels";

const props = defineProps<{
  detail: RLTrainingTaskDetailVO;
  capability?: RLAnalysisCapabilityVO;
}>();
const emit = defineEmits(["refresh", "updated"]);
const { t } = useI18n();
const activeTab = ref("workspace");
const tabsRef = ref();
const selectedRound = ref<number>();
const compareRound = ref<number>();
const reportDialogVisible = ref(false);
const chatDialogVisible = ref(false);
const feedbackCreatingIndex = ref<number>();

/** 共享的 AI 平台/模型/思考强度选择：AI 分析、指标问答、生成反馈共用，并持久化到本地存储 */
const capabilityRef = computed(() => props.capability);
const analysisSelection = useAnalysisModels(
  capabilityRef,
  computed(() => true),
  {
    persistKey: "rl-analysis-selection"
  }
);
const feedbackVisible = ref(false);
const feedbackSaving = ref(false);
const feedbackForm = ref<RLAnalysisFeedback>({ suggestion: "", decision: "PENDING" });

watch(
  () => props.detail.metrics.length,
  () => {
    selectedRound.value = props.detail.metrics.at(-1)?.round;
  },
  { immediate: true }
);

const currentMetric = computed(() =>
  props.detail.metrics.find(item => item.round === selectedRound.value)
);
const latestEvaluatedMetric = computed(() =>
  [...props.detail.metrics]
    .reverse()
    .find(item => item.evalStatus || item.evalWinRate !== undefined)
);
const contracts = computed<RLContractMetrics[]>(() => currentMetric.value?.contractMetrics || []);
const actionCounts = computed(() => currentMetric.value?.actionCounts || {});
const bufferActionCounts = computed(() => currentMetric.value?.bufferActionCounts || {});
const feedbacks = computed(() => props.detail.analysisFeedback || []);

const fmt = (value?: number | null, digits = 2) =>
  value === undefined || value === null || Number.isNaN(value) ? "-" : value.toFixed(digits);
const pct = (value?: number | null, fraction = false) =>
  value === undefined || value === null ? "-" : `${fmt(fraction ? value * 100 : value)}%`;
const mapText = (values: Record<string, number>) =>
  Object.entries(values)
    .map(([key, value]) => `${key}: ${value}`)
    .join(" · ") || "-";
const evaluationOf = (metric?: RLRoundMetrics): RLEvaluationMetrics | undefined =>
  metric?.testEvaluation;
const compareMetric = computed(() =>
  props.detail.metrics.find(item => item.round === compareRound.value)
);
const comparisonRows = computed(() => {
  if (!currentMetric.value || !compareMetric.value) return [];
  const rows: [string, keyof RLRoundMetrics, number?][] = [
    [t("rl.metric.newSamples"), "newSamples"],
    [t("rl.metric.trainedSteps"), "trainedSteps"],
    [t("rl.metric.zeroSampleEpisodes"), "zeroSampleEpisodes"],
    [t("rl.metric.avgEpisodeReward"), "avgEpisodeReward"],
    [t("rl.metric.loss"), "loss", 4],
    [t("rl.metric.gradNormMean"), "gradNormMean", 4],
    [t("rl.metric.evalReturn"), "evalReturn"],
    [t("rl.metric.evalMaxDrawdown"), "evalMaxDrawdown"],
    [t("rl.metric.evalTrades"), "evalTrades"]
  ];
  return rows.map(([label, key, digits]) => ({
    label,
    current: fmt(currentMetric.value?.[key] as number, digits ?? 2),
    compare: fmt(compareMetric.value?.[key] as number, digits ?? 2)
  }));
});

const openFeedback = (row?: RLAnalysisFeedback) => {
  feedbackForm.value = row
    ? { ...row }
    : { suggestion: "", decision: "PENDING", effectiveRound: props.detail.task.currentRound };
  feedbackVisible.value = true;
};

/** 页签内容高度差异大，切换后回到页签顶部，避免沿用长页签的滚动位置停在底部 */
const scrollToTabTop = async () => {
  await nextTick();
  (tabsRef.value?.$el as HTMLElement | undefined)?.scrollIntoView({ block: "start" });
};

/** 一键回填：AI 归纳报告中的建议，经 function calling 自动生成分析反馈记录 */
const createFeedbackFromSuggestion = async (payload: {
  analysisId: string;
  suggestionIndex: number;
}) => {
  feedbackCreatingIndex.value = payload.suggestionIndex;
  try {
    const detail = await rlApi.createFeedbackFromSuggestion(props.detail.task.taskId, {
      ...payload,
      provider: analysisSelection.provider.value || undefined,
      model: analysisSelection.model.value || undefined,
      reasoningEffort: (analysisSelection.reasoningEffort.value || undefined) as
        | RLAnalysisRequest["reasoningEffort"]
        | undefined
    });
    emit("updated", detail);
    activeTab.value = "feedback";
    await scrollToTabTop();
  } finally {
    feedbackCreatingIndex.value = undefined;
  }
};

const saveFeedback = async () => {
  const form = feedbackForm.value;
  if (!form.suggestion?.trim()) return;
  feedbackSaving.value = true;
  try {
    if (form.feedbackId) {
      await rlApi.updateFeedback(props.detail.task.taskId, form.feedbackId, form);
    } else {
      await rlApi.addFeedback(props.detail.task.taskId, form);
    }
    feedbackVisible.value = false;
    emit("refresh");
  } finally {
    feedbackSaving.value = false;
  }
};
</script>

<template>
  <el-card class="mt-4" shadow="never">
    <template #header>
      <div class="flex items-center justify-between">
        <span>{{ t("rl.analysis.title") }}</span>
        <el-select v-model="selectedRound" class="w-32" size="small">
          <el-option
            v-for="metric in detail.metrics"
            :key="metric.round"
            :value="metric.round"
            :label="t('rl.metric.round') + ' ' + metric.round"
          />
        </el-select>
      </div>
    </template>
    <el-tabs ref="tabsRef" v-model="activeTab">
      <el-tab-pane :label="t('rl.workspace.tab')" name="workspace">
        <AIAnalysisWorkspace
          :detail="detail"
          :metric="currentMetric"
          :capability="capability"
          :creating-feedback-index="feedbackCreatingIndex"
          :provider="analysisSelection.provider.value"
          :model="analysisSelection.model.value"
          :reasoning-effort="analysisSelection.reasoningEffort.value"
          :models="analysisSelection.models.value"
          :catalog-loading="analysisSelection.catalogLoading.value"
          :catalog-warning="analysisSelection.catalogWarning.value"
          @generate="reportDialogVisible = true"
          @chat="chatDialogVisible = true"
          @history-chat="chatDialogVisible = true"
          @create-feedback="createFeedbackFromSuggestion"
          @update:provider="value => (analysisSelection.provider.value = value)"
          @update:model="value => analysisSelection.selectModel(value)"
          @update:reasoning-effort="value => analysisSelection.selectReasoningEffort(value)"
        />
      </el-tab-pane>
      <el-tab-pane :label="t('rl.analysis.health')" name="health">
        <el-empty v-if="!currentMetric" :description="t('rl.analysis.noMetrics')" />
        <div v-if="currentMetric" class="compare-toolbar">
          <span>{{ t("rl.workspace.compareRound") }}</span>
          <el-select
            v-model="compareRound"
            clearable
            class="w-40"
            size="small"
            :placeholder="t('rl.workspace.comparePlaceholder')"
          >
            <el-option
              v-for="item in detail.metrics"
              :key="item.round"
              :value="item.round"
              :label="`${t('rl.metric.round')} ${item.round}`"
            />
          </el-select>
        </div>
        <el-table
          v-if="comparisonRows.length"
          :data="comparisonRows"
          size="small"
          border
          class="mb-4"
        >
          <el-table-column
            prop="label"
            :label="t('rl.workspace.comparisonMetric')"
            min-width="180"
          />
          <el-table-column :label="`${t('rl.metric.round')} ${selectedRound}`" min-width="130"
            ><template #default="scope">{{ scope.row.current }}</template></el-table-column
          >
          <el-table-column :label="`${t('rl.metric.round')} ${compareRound}`" min-width="130"
            ><template #default="scope">{{ scope.row.compare }}</template></el-table-column
          >
        </el-table>
        <el-descriptions v-if="currentMetric" :column="4" border size="small">
          <el-descriptions-item :label="t('rl.metric.newTransitions')">{{
            currentMetric.newTransitions ?? "-"
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.newSamples')">{{
            currentMetric.newSamples ?? "-"
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.trainedSteps')">
            {{ currentMetric.trainedSteps ?? "-" }} / {{ currentMetric.requestedGradSteps ?? "-" }}
          </el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.bufferSize')">{{
            currentMetric.bufferSize ?? "-"
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.effectiveGamma')">{{
            fmt(currentMetric.effectiveGamma, 6)
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.episodeCount')">{{
            currentMetric.episodeCount ?? "-"
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.zeroSampleEpisodes')">{{
            currentMetric.zeroSampleEpisodes ?? "-"
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.zeroTradeEpisodes')">{{
            currentMetric.zeroTradeEpisodes ?? "-"
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.warmupIncompleteEpisodes')">{{
            currentMetric.warmupIncompleteEpisodes ?? "-"
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.terminatedTruncated')">
            {{ currentMetric.terminatedEpisodes ?? "-" }} /
            {{ currentMetric.truncatedEpisodes ?? "-" }}
          </el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.avgEpisodeReward')">{{
            fmt(currentMetric.avgEpisodeReward)
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.avgRewardPerBar')">{{
            fmt(currentMetric.avgRewardPerBar, 4)
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.rewardDistribution')">
            {{ fmt(currentMetric.rewardMin) }} / {{ fmt(currentMetric.rewardStdDev) }} /
            {{ fmt(currentMetric.rewardMax) }}
          </el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.trainingDuration')"
            >{{ currentMetric.trainingDurationMs ?? "-" }} ms</el-descriptions-item
          >
          <el-descriptions-item :label="t('rl.metric.qAndTarget')">
            {{ fmt(currentMetric.qMean, 4) }} / {{ fmt(currentMetric.targetQMean, 4) }}
          </el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.tdErrorMean')">{{
            fmt(currentMetric.tdErrorMean, 4)
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.lossDistribution')">
            {{ fmt(currentMetric.lossStdDev, 4) }} / {{ fmt(currentMetric.lossMax, 4) }}
          </el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.gradNormMean')">
            {{ fmt(currentMetric.gradNormMean, 4) }} ({{
              pct(currentMetric.gradClippedRatio, true)
            }})
          </el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.evalStatus')">{{
            currentMetric.evalStatus || "-"
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.evalMaxDrawdown')">{{
            pct(currentMetric.evalMaxDrawdown)
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.evalAvgWinLoss')"
            >{{ fmt(currentMetric.evalAvgWin) }} /
            {{ fmt(currentMetric.evalAvgLoss) }}</el-descriptions-item
          >
          <el-descriptions-item :label="t('rl.metric.evalGrossProfitLoss')"
            >{{ fmt(currentMetric.evalGrossProfit) }} /
            {{ fmt(currentMetric.evalGrossLoss) }}</el-descriptions-item
          >
          <el-descriptions-item :label="t('rl.metric.evalTurnover')">{{
            fmt(currentMetric.evalTurnover)
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.evalAvgHoldingBars')">{{
            fmt(currentMetric.evalAvgHoldingBars)
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.evalMaxConsecutiveLosses')">{{
            currentMetric.evalMaxConsecutiveLosses ?? "-"
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.evaluationDuration')"
            >{{ currentMetric.evaluationDurationMs ?? "-" }} ms</el-descriptions-item
          >
          <el-descriptions-item :label="t('rl.metric.evalDrawdownPeriod')">
            {{ currentMetric.evalDrawdownStart || "-" }} ~
            {{ currentMetric.evalDrawdownEnd || "-" }}
          </el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.effectiveHyperParams')" :span="3">
            {{ mapText(currentMetric.effectiveHyperParams || {}) }}
          </el-descriptions-item>
        </el-descriptions>
        <el-alert
          class="mt-3"
          type="info"
          :closable="false"
          :title="t('rl.metric.actionCounts')"
          :description="mapText(actionCounts)"
        />
        <el-alert
          class="mt-2"
          type="info"
          :closable="false"
          :title="t('rl.metric.explorationActionCounts')"
          :description="mapText(currentMetric?.explorationActionCounts || {})"
        />
        <el-alert
          class="mt-2"
          type="info"
          :closable="false"
          :title="t('rl.metric.exploitationActionCounts')"
          :description="mapText(currentMetric?.exploitationActionCounts || {})"
        />
        <el-alert
          class="mt-2"
          type="info"
          :closable="false"
          :title="t('rl.metric.bufferActionCounts')"
          :description="mapText(bufferActionCounts)"
        />
        <el-alert
          class="mt-2"
          type="info"
          :closable="false"
          :title="t('rl.metric.bufferContractCounts')"
          :description="`${mapText(currentMetric?.bufferContractCounts || {})}；${t('rl.metric.bufferTerminatedRatio')}: ${pct(currentMetric?.bufferTerminatedRatio, true)}`"
        />
        <el-table
          class="mt-3"
          :data="currentMetric?.featureMetrics || []"
          size="small"
          border
          max-height="260"
        >
          <el-table-column prop="feature" :label="t('rl.metric.feature')" min-width="130" />
          <el-table-column prop="samples" :label="t('rl.metric.samples')" width="100" />
          <el-table-column prop="invalidValues" :label="t('rl.metric.invalidValues')" width="100" />
          <el-table-column :label="t('rl.metric.mean')"
            ><template #default="scope">{{ fmt(scope.row.mean, 5) }}</template></el-table-column
          >
          <el-table-column :label="t('rl.metric.stdDev')"
            ><template #default="scope">{{ fmt(scope.row.stdDev, 5) }}</template></el-table-column
          >
          <el-table-column :label="t('rl.metric.minMax')" min-width="150"
            ><template #default="scope"
              >{{ fmt(scope.row.min, 4) }} / {{ fmt(scope.row.max, 4) }}</template
            ></el-table-column
          >
        </el-table>
        <AnalysisTrendCharts :metrics="detail.metrics" />
      </el-tab-pane>

      <el-tab-pane :label="t('rl.analysis.contracts')" name="contracts">
        <el-table :data="contracts" size="small" border>
          <el-table-column prop="contract" :label="t('rl.field.contracts')" min-width="170" fixed />
          <el-table-column prop="transitions" :label="t('rl.metric.newTransitions')" width="90" />
          <el-table-column
            prop="zeroSampleEpisodes"
            :label="t('rl.metric.zeroSampleEpisodes')"
            width="90"
          />
          <el-table-column
            prop="trainingTrades"
            :label="t('rl.metric.trainingTrades')"
            width="90"
          />
          <el-table-column :label="t('rl.metric.avgEpisodeReturn')" width="110"
            ><template #default="scope">{{
              pct(scope.row.avgEpisodeReturn)
            }}</template></el-table-column
          >
          <el-table-column :label="t('rl.metric.evalTrades')" width="90"
            ><template #default="scope">{{
              scope.row.evaluation?.trades ?? "-"
            }}</template></el-table-column
          >
          <el-table-column :label="t('rl.metric.evalWinRate')" width="100"
            ><template #default="scope">{{
              pct(scope.row.evaluation?.winRate, true)
            }}</template></el-table-column
          >
          <el-table-column :label="t('rl.metric.evalReturn')" width="100"
            ><template #default="scope">{{
              pct(scope.row.evaluation?.returnPct)
            }}</template></el-table-column
          >
          <el-table-column :label="t('rl.metric.evalMaxDrawdown')" width="110"
            ><template #default="scope">{{
              pct(scope.row.evaluation?.maxDrawdownPct)
            }}</template></el-table-column
          >
          <el-table-column :label="t('rl.metric.evalFee')" width="100"
            ><template #default="scope">{{
              fmt(scope.row.evaluation?.fee)
            }}</template></el-table-column
          >
          <el-table-column :label="t('rl.metric.evalExposure')" width="100"
            ><template #default="scope">{{
              pct(scope.row.evaluation?.exposurePct)
            }}</template></el-table-column
          >
          <el-table-column :label="t('rl.metric.actionCounts')" min-width="180"
            ><template #default="scope">{{
              mapText(scope.row.actionCounts || {})
            }}</template></el-table-column
          >
        </el-table>
      </el-tab-pane>

      <el-tab-pane :label="t('rl.analysis.context')" name="context">
        <el-descriptions :column="3" border size="small">
          <el-descriptions-item :label="t('rl.field.optimizationObjective')">{{
            detail.task.optimizationObjective || "RETURN"
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.field.maxAcceptableDrawdown')">{{
            pct(detail.task.maxAcceptableDrawdown)
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.field.minEvalTrades')">{{
            detail.task.minEvalTrades ?? "-"
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.field.maxFeeToProfitRatio')">{{
            detail.task.maxFeeToProfitRatio ?? "-"
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.field.strategySemanticVersion')">{{
            detail.task.strategySemanticVersion || "-"
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.field.testStart')">{{
            detail.task.testStartDate || "-"
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.field.experimentNote')" :span="3">{{
            detail.task.experimentNote || "-"
          }}</el-descriptions-item>
        </el-descriptions>
        <h4>{{ t("rl.analysis.dataSnapshots") }}</h4>
        <el-table :data="detail.dataSnapshots" size="small" border>
          <el-table-column prop="contract" :label="t('rl.field.contracts')" min-width="160" />
          <el-table-column prop="interval" label="Interval" width="80" />
          <el-table-column prop="source" :label="t('rl.analysis.dataSource')" min-width="140" />
          <el-table-column :label="t('rl.analysis.actualRange')" min-width="190"
            ><template #default="scope"
              >{{ scope.row.firstDay }} ~ {{ scope.row.lastDay }}</template
            ></el-table-column
          >
          <el-table-column prop="barCount" :label="t('rl.analysis.barCount')" width="100" />
          <el-table-column
            prop="duplicateTimestamps"
            :label="t('rl.analysis.duplicates')"
            width="90"
          />
          <el-table-column prop="invalidBars" :label="t('rl.metric.invalidValues')" width="90" />
          <el-table-column :label="t('rl.analysis.contentHash')" min-width="140"
            ><template #default="scope">{{
              scope.row.contentHash?.slice(0, 12)
            }}</template></el-table-column
          >
        </el-table>
        <h4>{{ t("rl.analysis.parameterChanges") }}</h4>
        <el-table :data="detail.parameterChanges" size="small" border>
          <el-table-column
            prop="effectiveRound"
            :label="t('rl.analysis.effectiveRound')"
            width="100"
          />
          <el-table-column prop="source" :label="t('rl.analysis.source')" width="100" />
          <el-table-column :label="t('rl.analysis.oldValues')" min-width="180"
            ><template #default="scope">{{
              mapText(scope.row.oldValues)
            }}</template></el-table-column
          >
          <el-table-column :label="t('rl.analysis.newValues')" min-width="180"
            ><template #default="scope">{{
              mapText(scope.row.newValues)
            }}</template></el-table-column
          >
          <el-table-column :label="t('rl.field.createdAt')" width="170"
            ><template #default="scope">{{
              new Date(scope.row.changedAt).toLocaleString()
            }}</template></el-table-column
          >
        </el-table>
        <el-divider />
        <el-alert
          v-if="detail.parentComparisonNotes?.length"
          type="warning"
          :closable="false"
          :title="t('rl.analysis.notComparable')"
          :description="detail.parentComparisonNotes.join('；')"
        />
        <el-descriptions v-if="detail.parentMetrics" class="mt-3" :column="4" border size="small">
          <el-descriptions-item :label="t('rl.analysis.parentRound')">{{
            detail.parentMetrics.round
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.evalReturn')">{{
            pct(detail.parentMetrics.evalReturn)
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.evalWinRate')">{{
            pct(detail.parentMetrics.evalWinRate, true)
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.evalMaxDrawdown')">{{
            pct(detail.parentMetrics.evalMaxDrawdown)
          }}</el-descriptions-item>
        </el-descriptions>
        <el-descriptions v-if="detail.robustness" class="mt-3" :column="4" border size="small">
          <el-descriptions-item :label="t('rl.analysis.robustnessSamples')">{{
            detail.robustness.sampleSize
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.analysis.returnMeanStd')"
            >{{ pct(detail.robustness.returnMean) }} /
            {{ fmt(detail.robustness.returnStdDev) }}</el-descriptions-item
          >
          <el-descriptions-item :label="t('rl.analysis.returnRange')"
            >{{ pct(detail.robustness.returnMin) }} ~
            {{ pct(detail.robustness.returnMax) }}</el-descriptions-item
          >
          <el-descriptions-item :label="t('rl.analysis.independentTests')">{{
            detail.robustness.independentTestCount
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.analysis.robustnessNote')" :span="4">{{
            detail.robustness.note
          }}</el-descriptions-item>
        </el-descriptions>
        <div v-if="detail.robustness" class="mt-3">
          <el-alert
            type="info"
            :closable="false"
            :title="t('rl.workspace.robustnessCriteria')"
            :description="t('rl.workspace.robustnessCriteriaText')"
          />
          <div class="mt-2">
            <span class="mr-2">{{ t("rl.workspace.robustnessTasks") }}</span>
            <el-tag
              v-for="taskId in detail.robustness.taskIds"
              :key="taskId"
              size="small"
              class="mr-1"
              effect="plain"
              >{{ taskId.slice(0, 8) }}</el-tag
            >
          </div>
        </div>
        <el-descriptions
          v-if="evaluationOf(latestEvaluatedMetric)"
          class="mt-3"
          :column="4"
          border
          size="small"
        >
          <el-descriptions-item :label="t('rl.analysis.testStatus')">{{
            evaluationOf(latestEvaluatedMetric)?.status
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.evalReturn')">{{
            pct(evaluationOf(latestEvaluatedMetric)?.returnPct)
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.evalWinRate')">{{
            pct(evaluationOf(latestEvaluatedMetric)?.winRate, true)
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.metric.evalMaxDrawdown')">{{
            pct(evaluationOf(latestEvaluatedMetric)?.maxDrawdownPct)
          }}</el-descriptions-item>
        </el-descriptions>
      </el-tab-pane>

      <el-tab-pane :label="t('rl.analysis.feedback')" name="feedback">
        <el-button size="small" type="primary" @click="openFeedback()">{{
          t("rl.analysis.addFeedback")
        }}</el-button>
        <el-table class="mt-3" :data="feedbacks" size="small" border>
          <el-table-column prop="suggestion" :label="t('rl.analysis.suggestion')" min-width="220" />
          <el-table-column prop="parameter" :label="t('rl.analysis.parameter')" width="120" />
          <el-table-column
            prop="suggestedValue"
            :label="t('rl.analysis.suggestedValue')"
            width="100"
          />
          <el-table-column prop="actualValue" :label="t('rl.analysis.actualValue')" width="100" />
          <el-table-column :label="t('rl.analysis.decision')" width="110"
            ><template #default="scope">{{
              scope.row.decision ? t(`rl.feedback.${scope.row.decision}`) : "-"
            }}</template></el-table-column
          >
          <el-table-column
            prop="effectiveRound"
            :label="t('rl.analysis.effectiveRound')"
            width="100"
          />
          <el-table-column prop="outcome" :label="t('rl.analysis.outcome')" min-width="180" />
          <el-table-column :label="t('rl.actions')" width="80"
            ><template #default="scope"
              ><el-button link type="primary" @click="openFeedback(scope.row)">{{
                t("action.edit")
              }}</el-button></template
            ></el-table-column
          >
        </el-table>
      </el-tab-pane>
    </el-tabs>
  </el-card>

  <AIAnalysisReportDialog
    v-model:visible="reportDialogVisible"
    :detail="detail"
    :capability="capability"
    :provider="analysisSelection.provider.value"
    :model="analysisSelection.model.value"
    :reasoning-effort="analysisSelection.reasoningEffort.value"
    @done="emit('refresh')"
  />
  <AIAnalysisChatDialog
    v-model:visible="chatDialogVisible"
    :detail="detail"
    :capability="capability"
    :provider="analysisSelection.provider.value"
    :model="analysisSelection.model.value"
    :reasoning-effort="analysisSelection.reasoningEffort.value"
    @refreshed="emit('updated', $event)"
  />

  <el-dialog v-model="feedbackVisible" :title="t('rl.analysis.feedback')" width="560">
    <el-form :model="feedbackForm" label-width="130px">
      <el-form-item :label="t('rl.analysis.suggestion')" required
        ><el-input v-model="feedbackForm.suggestion" type="textarea" :rows="3"
      /></el-form-item>
      <el-form-item :label="t('rl.analysis.parameter')"
        ><el-input v-model="feedbackForm.parameter"
      /></el-form-item>
      <el-form-item :label="t('rl.analysis.suggestedValue')"
        ><el-input-number v-model="feedbackForm.suggestedValue"
      /></el-form-item>
      <el-form-item :label="t('rl.analysis.decision')">
        <el-select v-model="feedbackForm.decision"
          ><el-option
            v-for="value in ['PENDING', 'ACCEPTED', 'REJECTED', 'MODIFIED']"
            :key="value"
            :value="value"
            :label="t(`rl.feedback.${value}`)"
        /></el-select>
      </el-form-item>
      <el-form-item :label="t('rl.analysis.actualValue')"
        ><el-input-number v-model="feedbackForm.actualValue"
      /></el-form-item>
      <el-form-item :label="t('rl.analysis.effectiveRound')"
        ><el-input-number v-model="feedbackForm.effectiveRound" :min="0"
      /></el-form-item>
      <el-form-item :label="t('rl.analysis.outcome')"
        ><el-input v-model="feedbackForm.outcome" type="textarea" :rows="2"
      /></el-form-item>
    </el-form>
    <template #footer
      ><el-button @click="feedbackVisible = false">{{ t("action.cancel") }}</el-button
      ><el-button type="primary" :loading="feedbackSaving" @click="saveFeedback">{{
        t("action.confirm")
      }}</el-button></template
    >
  </el-dialog>
</template>

<style scoped>
.compare-toolbar {
  display: flex;
  gap: 12px;
  align-items: center;
  margin-bottom: 12px;
}

h4 {
  margin: 18px 0 8px;
}
</style>

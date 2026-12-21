<script setup lang="ts">
import rlApi from "@/api/rl";
import { useTradePanelStoreHook } from "@/store/modules/tradePanel";
import type { ECharts } from "echarts/core";
import type {
  RLAnalysisCapabilityVO,
  RLRoundMetrics,
  RLTrainingStatus,
  RLTrainingTaskDetailVO,
  RLTrainingTaskVO
} from "types/rl";
import { computed, nextTick, onMounted, onUnmounted, ref } from "vue";
import { useI18n } from "vue-i18n";
import { useRoute, useRouter } from "vue-router";
import echarts from "@/plugins/echarts";
import SmartLayout from "../../SmartLayout.vue";
import {
  buildEpsilonLrOption,
  buildEvalOption,
  buildLossOption,
  buildRewardOption,
  hasEvalData as checkEvalData,
  type RLChartLabels
} from "./chartOptions";
import HyperParamsDialog from "./components/HyperParamsDialog.vue";
import TrainingAnalysisData from "./components/TrainingAnalysisData.vue";

defineOptions({
  name: "RLTrainingDetail"
});

const { t } = useI18n();
const route = useRoute();
const router = useRouter();
const tradePanelStore = useTradePanelStoreHook();

const taskId = route.query.taskId as string;
const task = ref<RLTrainingTaskVO>();
const detailData = ref<RLTrainingTaskDetailVO>();
const analysisCapability = ref<RLAnalysisCapabilityVO>();
const metrics = ref<RLRoundMetrics[]>([]);
const evalInterval = ref<number>();
const paramsDialogVisible = ref(false);

const isActive = computed(() => task.value && ["RUNNING", "PAUSED"].includes(task.value.status));

const statusTagType = (status: RLTrainingStatus) => {
  return {
    CREATED: "info",
    LOADING: "warning",
    READY: "success",
    RUNNING: "primary",
    PAUSED: "warning",
    FINISHED: "success",
    FAILED: "danger"
  }[status] as "info" | "primary" | "warning" | "success" | "danger";
};

/* ---------- 图表相关 ---------- */
const rewardChartRef = ref();
const lossChartRef = ref();
const epsilonLrChartRef = ref();
const evalChartRef = ref();

let rewardChart: ECharts;
let lossChart: ECharts;
let epsilonLrChart: ECharts;
let evalChart: ECharts;

const hasEvalData = computed(() => checkEvalData(metrics.value));

const textColor = () =>
  document.documentElement.classList.contains("dark") ? "#cccccc" : "#333333";

const chartLabels = (): RLChartLabels => ({
  rewardTitle: t("rl.chart.reward"),
  lossTitle: t("rl.chart.loss"),
  epsilonLrTitle: t("rl.chart.epsilonLr"),
  evalTitle: t("rl.chart.eval"),
  cumulativeReward: t("rl.metric.cumulativeReward"),
  avgReward: t("rl.metric.avgReward"),
  loss: t("rl.metric.loss"),
  lr: t("rl.metric.lr"),
  winRate: t("rl.chart.winRate"),
  profitFactor: t("rl.chart.profitFactor")
});

const makeCharts = () => {
  rewardChart = echarts.init(rewardChartRef.value);
  lossChart = echarts.init(lossChartRef.value);
  epsilonLrChart = echarts.init(epsilonLrChartRef.value);
};

const updateCharts = () => {
  if (!rewardChart) return;
  const labels = chartLabels();
  const color = textColor();
  rewardChart.setOption(buildRewardOption(metrics.value, labels, color));
  lossChart.setOption(buildLossOption(metrics.value, labels, color));
  epsilonLrChart.setOption(buildEpsilonLrOption(metrics.value, labels, color));
  updateEvalChart();
};

// 验证集图表在有 eval 数据时才渲染，需等 v-if 挂载后再初始化
const updateEvalChart = () => {
  if (!hasEvalData.value) return;
  nextTick(() => {
    if (!evalChartRef.value) return;
    if (!evalChart) {
      evalChart = echarts.init(evalChartRef.value);
    }
    evalChart.setOption(buildEvalOption(metrics.value, chartLabels(), textColor()));
  });
};

const resizeCharts = () => {
  rewardChart?.resize();
  lossChart?.resize();
  epsilonLrChart?.resize();
  evalChart?.resize();
};

/* ---------- 数据轮询 ---------- */
const applyDetail = (data: RLTrainingTaskDetailVO) => {
  detailData.value = data;
  task.value = data.task;
  metrics.value = data.metrics;
  evalInterval.value = data.evalInterval;
  updateCharts();
};

const fetchDetail = () => {
  return rlApi.taskDetail(taskId).then(applyDetail);
};

let timer: ReturnType<typeof setInterval>;
onMounted(() => {
  makeCharts();
  fetchDetail();
  rlApi.analysisCapability().then(data => (analysisCapability.value = data));
  timer = setInterval(() => {
    if (task.value?.status === "RUNNING") {
      fetchDetail();
    }
  }, 2500);
  window.addEventListener("resize", resizeCharts);
});

onUnmounted(() => {
  clearInterval(timer);
  window.removeEventListener("resize", resizeCharts);
  rewardChart?.dispose();
  lossChart?.dispose();
  epsilonLrChart?.dispose();
  evalChart?.dispose();
});

/* ---------- 操作 ---------- */
/** 操作防重复提交：请求返回前屏蔽再次点击（按钮进入 loading 态），失败提示由 HTTP 拦截器统一弹出 */
const actionPending = ref(false);

const runAction = (fn: () => Promise<unknown>) => {
  if (actionPending.value) return;
  actionPending.value = true;
  fn()
    .then(fetchDetail)
    .finally(() => (actionPending.value = false));
};

const handlePause = () => {
  runAction(() => rlApi.pauseTask(taskId));
};

const handleResume = () => {
  runAction(() => rlApi.resumeTask(taskId));
};

const handleRetry = () => {
  runAction(() => rlApi.retryTask(taskId));
};

const handleStop = () => {
  runAction(() => rlApi.stopTask(taskId));
};

const handleBack = () => {
  router.push("/module/rl/training");
};
</script>

<template>
  <SmartLayout>
    <template #header>
      <div class="w-full flex justify-between mb-4">
        <h3 class="mx-2">{{ t("rl.title.detail") }}</h3>
        <div class="flex mr-[10px]">
          <el-button
            v-if="task?.status === 'RUNNING'"
            type="warning"
            size="small"
            :loading="actionPending"
            @click="handlePause"
          >
            {{ t("rl.action.pause") }}
          </el-button>
          <el-button
            v-else-if="task?.status === 'PAUSED'"
            type="primary"
            size="small"
            :loading="actionPending"
            @click="handleResume"
          >
            {{ t("rl.action.resume") }}
          </el-button>
          <el-popconfirm
            v-else-if="task?.status === 'FAILED'"
            class="box-item"
            :title="t('rl.confirmRetry')"
            placement="bottom-end"
            @confirm="handleRetry"
          >
            <template #reference>
              <el-button type="warning" size="small" :loading="actionPending">
                {{ t("rl.action.retry") }}
              </el-button>
            </template>
          </el-popconfirm>
          <el-popconfirm
            v-if="isActive"
            class="box-item"
            :title="t('rl.confirmStop', { taskId })"
            placement="bottom-end"
            @confirm="handleStop"
          >
            <template #reference>
              <el-button class="ml-2" type="danger" size="small" :loading="actionPending">{{
                t("rl.action.stop")
              }}</el-button>
            </template>
          </el-popconfirm>
          <el-button
            class="ml-2"
            size="small"
            :disabled="!isActive && task?.status !== 'FAILED'"
            @click="paramsDialogVisible = true"
          >
            {{ t("rl.title.adjustParams") }}
          </el-button>
          <el-button class="ml-2" size="small" @click="handleBack">{{
            t("action.back")
          }}</el-button>
        </div>
      </div>
    </template>
    <template #default>
      <div
        class="overflow-y-auto overflow-x-hidden pr-2"
        :style="{
          height: `calc(100vh - ${tradePanelStore.fixedOccupationHeight}px - ${tradePanelStore.panelHeight}px)`
        }"
      >
        <el-descriptions v-if="task" border :column="3">
          <el-descriptions-item :label="t('rl.field.strategy')">{{
            task.strategyName
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.field.model')">
            {{ task.modelName }} ({{ task.algo }})
          </el-descriptions-item>
          <el-descriptions-item :label="t('rl.field.versionLineage')">
            <el-tag size="small" effect="plain">v{{ task.baseVersion }}</el-tag>
            <span class="mx-1">→</span>
            <el-tag size="small" type="success" effect="plain">v{{ task.targetVersion }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item :label="t('rl.field.status')">
            <el-tag :type="statusTagType(task.status)">{{
              t(`rl.statusOpt.${task.status}`)
            }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item :label="t('rl.field.contracts')">
            <el-tag v-for="c in task.contracts" :key="c" class="mr-1" size="small">{{ c }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item :label="t('rl.field.episodesPerRound')">
            {{ task.episodesPerRound }}
          </el-descriptions-item>
          <el-descriptions-item :label="t('rl.range.train')">
            {{ task.trainStartDate }} ~ {{ task.validationStartDate }}
          </el-descriptions-item>
          <el-descriptions-item :label="t('rl.range.validation')">
            {{ task.validationStartDate }} ~ {{ t("rl.range.openEnd") }}
          </el-descriptions-item>
          <el-descriptions-item :label="t('rl.field.progress')">
            <el-progress
              :percentage="
                task.totalRounds ? Math.round((task.currentRound / task.totalRounds) * 100) : 0
              "
              :status="task.status === 'FINISHED' ? 'success' : undefined"
            >
              <span>{{ task.currentRound }} / {{ task.totalRounds }}</span>
            </el-progress>
          </el-descriptions-item>
        </el-descriptions>

        <TrainingAnalysisData
          v-if="detailData"
          :detail="detailData"
          :capability="analysisCapability"
          @refresh="fetchDetail"
          @updated="applyDetail"
        />

        <div class="grid grid-cols-1 lg:grid-cols-2 gap-4 mt-4">
          <div ref="rewardChartRef" class="h-[280px] w-full" />
          <div ref="lossChartRef" class="h-[280px] w-full" />
          <div ref="epsilonLrChartRef" class="h-[280px] w-full" />
          <div v-if="hasEvalData" ref="evalChartRef" class="h-[280px] w-full" />
        </div>

        <div v-if="evalInterval" class="mt-4 text-xs font-bold" style="color: #f7c948">
          {{ t("rl.metric.evalIntervalHint", { n: evalInterval }) }}
        </div>
        <el-table class="mt-2" border :data="metrics" :row-key="row => row.round">
          <el-table-column
            prop="round"
            :label="t('rl.metric.round')"
            width="70px"
            align="center"
            fixed
          />
          <el-table-column :label="t('rl.metric.trainSet')" align="center">
            <el-table-column :label="t('rl.metric.avgReward')" align="center">
              <template #default="scope">{{ scope.row.avgReward.toFixed(2) }}</template>
            </el-table-column>
            <el-table-column :label="t('rl.metric.cumulativeReward')" align="center">
              <template #default="scope">{{ scope.row.cumulativeReward.toFixed(2) }}</template>
            </el-table-column>
            <el-table-column :label="t('rl.metric.loss')" align="center">
              <template #default="scope">{{
                scope.row.loss == null ? "-" : scope.row.loss.toFixed(4)
              }}</template>
            </el-table-column>
            <el-table-column :label="t('rl.metric.epsilon')" align="center">
              <template #default="scope">{{ scope.row.epsilon.toFixed(3) }}</template>
            </el-table-column>
            <el-table-column prop="lr" :label="t('rl.metric.lr')" align="center" />
            <el-table-column :label="t('rl.metric.avgDecisionInterval')" align="center">
              <template #default="scope">
                {{
                  scope.row.avgDecisionInterval === undefined
                    ? "-"
                    : scope.row.avgDecisionInterval.toFixed(1)
                }}
              </template>
            </el-table-column>
          </el-table-column>
          <el-table-column :label="t('rl.metric.validSet')" align="center">
            <el-table-column :label="`${t('rl.metric.evalWinRate')}(%)`" align="center">
              <template #default="scope">
                {{
                  scope.row.evalWinRate === undefined || scope.row.evalWinRate === null
                    ? "-"
                    : (scope.row.evalWinRate * 100).toFixed(1)
                }}
              </template>
            </el-table-column>
            <el-table-column :label="t('rl.metric.evalProfitFactor')" align="center">
              <template #default="scope">
                {{
                  scope.row.evalProfitFactor === undefined || scope.row.evalProfitFactor === null
                    ? "-"
                    : scope.row.evalProfitFactor.toFixed(2)
                }}
              </template>
            </el-table-column>
            <el-table-column :label="t('rl.metric.evalTrades')" align="center">
              <template #default="scope">
                {{
                  scope.row.evalTrades === undefined || scope.row.evalTrades === null
                    ? "-"
                    : scope.row.evalTrades
                }}
              </template>
            </el-table-column>
            <el-table-column :label="`${t('rl.metric.evalReturn')}(%)`" align="center">
              <template #default="scope">
                {{
                  scope.row.evalReturn === undefined || scope.row.evalReturn === null
                    ? "-"
                    : scope.row.evalReturn.toFixed(1)
                }}
              </template>
            </el-table-column>
            <el-table-column :label="t('rl.metric.evalProfit')" align="center">
              <template #default="scope">
                {{
                  scope.row.evalProfit === undefined || scope.row.evalProfit === null
                    ? "-"
                    : scope.row.evalProfit.toFixed(2)
                }}
              </template>
            </el-table-column>
            <el-table-column :label="t('rl.metric.evalFee')" align="center">
              <template #default="scope">
                {{
                  scope.row.evalFee === undefined || scope.row.evalFee === null
                    ? "-"
                    : scope.row.evalFee.toFixed(2)
                }}
              </template>
            </el-table-column>
          </el-table-column>
        </el-table>
      </div>
    </template>
    <template #popups>
      <HyperParamsDialog
        v-model:visible="paramsDialogVisible"
        :task-id="taskId"
        :model-id="task?.modelId"
        :params="task?.hyperParams"
        @saved="fetchDetail"
      />
    </template>
  </SmartLayout>
</template>

<style scoped lang="scss">
.el-table {
  --el-table-header-bg-color: #181818 !important;
  --el-table-tr-bg-color: #181818 !important;
  --el-table-current-row-bg-color: var(--el-color-info-light-5) !important;
}
</style>

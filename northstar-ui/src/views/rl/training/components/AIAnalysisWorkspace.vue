<script setup lang="ts">
import type { RLAnalysisCapabilityVO, RLRoundMetrics, RLTrainingTaskDetailVO } from "types/rl";
import { computed, ref, watch } from "vue";
import { useI18n } from "vue-i18n";

const props = defineProps<{
  detail: RLTrainingTaskDetailVO;
  metric?: RLRoundMetrics;
  capability?: RLAnalysisCapabilityVO;
  /** 正在回填生成的反馈建议索引；undefined 表示空闲 */
  creatingFeedbackIndex?: number;
  /** 外层共享的模型选择：AI 分析、指标问答、生成反馈共用 */
  provider?: string;
  model?: string;
  reasoningEffort?: string;
  models?: string[];
  catalogLoading?: boolean;
  catalogWarning?: string;
}>();
const emit = defineEmits<{
  generate: [];
  chat: [];
  "history-chat": [];
  "create-feedback": [payload: { analysisId: string; suggestionIndex: number }];
  "update:provider": [value: string];
  "update:model": [value: string];
  "update:reasoning-effort": [value: string];
}>();
const { t } = useI18n();

const selectedAnalysisId = ref("");
const hasProvider = computed(() => (props.capability?.providers.length ?? 0) > 0);
/** 仅允许对最新轮次分析；最新轮次已生成过报告则禁止重复分析 */
const latestRoundAnalyzed = computed(() => {
  const latest = props.detail.metrics.at(-1)?.round;
  return (
    latest !== undefined &&
    (props.detail.analysisHistory || []).some(item => item.basedOnRound === latest)
  );
});
const canGenerate = computed(
  () => hasProvider.value && props.detail.metrics.length > 0 && !latestRoundAnalyzed.value
);
const hasMessages = computed(() => (props.detail.analysisMessages?.length ?? 0) > 0);
const report = computed(
  () =>
    props.detail.analysisHistory?.find(item => item.analysisId === selectedAnalysisId.value) ??
    props.detail.aiAnalysis
);
watch(
  () => props.detail.aiAnalysis?.analysisId,
  value => (selectedAnalysisId.value = value || ""),
  { immediate: true }
);
const hasEvaluation = computed(
  () => props.metric?.evalStatus !== undefined || props.metric?.evalWinRate !== undefined
);
const dataIssues = computed(() => {
  const issues: { type: "info" | "warning" | "error"; text: string }[] = [];
  if (!props.detail.metrics.length) {
    issues.push({ type: "info", text: t("rl.workspace.issueNoMetrics") });
  } else if (!hasEvaluation.value) {
    issues.push({ type: "info", text: t("rl.workspace.issueNoEvaluation") });
  }
  if (!props.detail.dataSnapshots.length) {
    issues.push({ type: "warning", text: t("rl.workspace.issueNoSnapshot") });
  }
  const duplicates = props.detail.dataSnapshots.reduce(
    (sum, item) => sum + item.duplicateTimestamps,
    0
  );
  const invalidBars = props.detail.dataSnapshots.reduce((sum, item) => sum + item.invalidBars, 0);
  if (duplicates > 0 || invalidBars > 0) {
    issues.push({
      type: "warning",
      text: t("rl.workspace.issueDataQuality", { duplicates, invalidBars })
    });
  }
  if ((props.metric?.zeroSampleEpisodes ?? 0) > 0) {
    issues.push({
      type: "warning",
      text: t("rl.workspace.issueZeroSamples", { count: props.metric?.zeroSampleEpisodes })
    });
  }
  const trades = props.metric?.evalTrades;
  const requiredTrades = props.detail.task.minEvalTrades ?? 100;
  if (trades !== undefined && trades < requiredTrades) {
    issues.push({
      type: "warning",
      text: t("rl.workspace.issueTrades", { trades, requiredTrades })
    });
  }
  if ((props.metric?.featureMetrics || []).some(item => item.invalidValues > 0)) {
    issues.push({ type: "error", text: t("rl.workspace.issueFeatures") });
  }
  props.detail.parentComparisonNotes.forEach(note => issues.push({ type: "warning", text: note }));
  if ((props.detail.robustness?.sampleSize ?? 0) < 2) {
    issues.push({ type: "info", text: t("rl.workspace.issueRobustness") });
  }
  return issues;
});
const readiness = computed(() => {
  if (!props.detail.metrics.length) return "INSUFFICIENT";
  if (!hasEvaluation.value || dataIssues.value.some(item => item.type !== "info")) return "LIMITED";
  return "READY";
});
const readinessText = computed(() => t(`rl.workspace.readiness.${readiness.value}`));
const readinessType = computed(() =>
  readiness.value === "READY" ? "success" : readiness.value === "LIMITED" ? "warning" : "info"
);
const snapshotId = computed(() => props.detail.dataSnapshots[0]?.contentHash?.slice(0, 12) || "-");
const experimentNote = computed(() => props.detail.task.experimentNote || "-");
</script>

<template>
  <div class="workspace">
    <div class="workspace-heading">
      <div>
        <h3>{{ t("rl.workspace.title") }}</h3>
        <div class="workspace-subtitle">{{ t("rl.workspace.subtitle") }}</div>
      </div>
      <div class="workspace-actions">
        <el-tag :type="readinessType" class="mr-6" effect="plain">{{ readinessText }}</el-tag>
        <el-button
          id="rl-ai-analysis"
          type="primary"
          :disabled="!canGenerate"
          @click="emit('generate')"
        >
          {{ t("rl.analysis.reportAction") }}
        </el-button>
        <el-button id="rl-ai-chat" :disabled="!hasProvider" @click="emit('chat')">
          {{ t("rl.chat.title") }}
        </el-button>
        <el-button v-if="!hasProvider && hasMessages" @click="emit('history-chat')">
          {{ t("rl.chat.history") }}
        </el-button>
      </div>
    </div>
    <div v-if="hasProvider" class="model-selectors">
      <el-select
        :model-value="provider"
        size="small"
        class="selector-provider"
        @update:model-value="value => emit('update:provider', value == null ? '' : String(value))"
      >
        <el-option
          v-for="item in capability?.providers || []"
          :key="item.provider"
          :value="item.provider"
          :label="item.displayName"
        />
      </el-select>
      <el-select
        :model-value="model"
        size="small"
        filterable
        class="selector-model"
        :loading="catalogLoading"
        :placeholder="t('rl.analysis.model')"
        @update:model-value="value => emit('update:model', value == null ? '' : String(value))"
      >
        <el-option v-for="item in models || []" :key="item" :value="item" :label="item" />
      </el-select>
      <el-select
        :model-value="reasoningEffort"
        size="small"
        clearable
        class="selector-effort"
        :placeholder="t('rl.analysis.reasoningEffort')"
        @update:model-value="value => emit('update:reasoning-effort', String(value ?? ''))"
      >
        <el-option :value="''" :label="t('rl.analysis.effortDefault')" />
        <el-option value="minimal" :label="t('rl.analysis.effort.minimal')" />
        <el-option value="low" :label="t('rl.analysis.effort.low')" />
        <el-option value="medium" :label="t('rl.analysis.effort.medium')" />
        <el-option value="high" :label="t('rl.analysis.effort.high')" />
      </el-select>
      <span class="selector-hint">{{ t("rl.analysis.selectionShared") }}</span>
    </div>
    <el-alert
      v-if="catalogWarning"
      class="mb-4"
      type="warning"
      :closable="false"
      :title="catalogWarning"
    />
    <el-alert
      v-if="!hasProvider"
      class="mb-4"
      type="info"
      :closable="false"
      :title="t('rl.analysis.noProvider')"
      :description="t('rl.analysis.noProviderHint')"
    />

    <div class="workspace-grid">
      <div class="min-w-0">
        <el-card shadow="never" class="scope-card">
          <template #header>{{ t("rl.workspace.scope") }}</template>
          <el-descriptions :column="1" border size="small">
            <el-descriptions-item :label="t('rl.field.model')">
              {{ detail.task.modelName }} · v{{ detail.task.baseVersion }} → v{{
                detail.task.targetVersion
              }}
            </el-descriptions-item>
            <el-descriptions-item :label="t('rl.metric.round')">{{
              metric?.round ?? "-"
            }}</el-descriptions-item>
            <el-descriptions-item :label="t('rl.field.optimizationObjective')">
              {{ detail.task.optimizationObjective || "RETURN" }}
            </el-descriptions-item>
            <el-descriptions-item :label="t('rl.field.strategySemanticVersion')">
              {{ detail.task.strategySemanticVersion || "-" }}
            </el-descriptions-item>
            <el-descriptions-item :label="t('rl.analysis.contentHash')">{{
              snapshotId
            }}</el-descriptions-item>
            <el-descriptions-item :label="t('rl.field.experimentNote')">{{
              experimentNote
            }}</el-descriptions-item>
          </el-descriptions>
        </el-card>
      </div>
      <div class="min-w-0">
        <el-card shadow="never" class="scope-card">
          <template #header>{{ t("rl.workspace.dataGate") }}</template>
          <div class="gate-grid">
            <div>
              {{ t("rl.workspace.gateMetrics")
              }}<el-tag size="small" :type="detail.metrics.length ? 'success' : 'info'">{{
                detail.metrics.length ? t("rl.workspace.pass") : t("rl.workspace.wait")
              }}</el-tag>
            </div>
            <div>
              {{ t("rl.workspace.gateEvaluation")
              }}<el-tag size="small" :type="hasEvaluation ? 'success' : 'info'">{{
                hasEvaluation ? t("rl.workspace.pass") : t("rl.workspace.wait")
              }}</el-tag>
            </div>
            <div>
              {{ t("rl.workspace.gateSnapshot")
              }}<el-tag size="small" :type="detail.dataSnapshots.length ? 'success' : 'warning'">{{
                detail.dataSnapshots.length ? t("rl.workspace.pass") : t("rl.workspace.wait")
              }}</el-tag>
            </div>
            <div>
              {{ t("rl.workspace.gateRobustness")
              }}<el-tag
                size="small"
                :type="(detail.robustness?.sampleSize ?? 0) >= 2 ? 'success' : 'info'"
                >{{ detail.robustness?.sampleSize ?? 0 }}</el-tag
              >
            </div>
          </div>
          <el-alert
            v-for="(issue, index) in dataIssues"
            :key="index"
            class="mt-2"
            :type="issue.type"
            :title="issue.text"
            :closable="false"
          />
        </el-card>
      </div>
    </div>

    <el-card shadow="never" class="mt-4">
      <template #header>
        <div class="report-header">
          <span>{{ t("rl.workspace.report") }}</span>
          <div class="workspace-actions">
            <el-select
              v-if="detail.analysisHistory?.length"
              v-model="selectedAnalysisId"
              size="small"
              class="w-64"
              :placeholder="t('rl.analysis.history')"
            >
              <el-option
                v-for="item in detail.analysisHistory"
                :key="item.analysisId"
                :value="item.analysisId"
                :label="`${t('rl.metric.round')} ${item.basedOnRound} · ${item.generatedAt ? new Date(item.generatedAt).toLocaleString() : ''}`"
              />
            </el-select>
            <el-tag size="small" effect="plain" :type="report ? 'success' : 'info'">
              {{ report ? t("rl.workspace.reportReady") : t("rl.workspace.reportPending") }}
            </el-tag>
          </div>
        </div>
      </template>
      <template v-if="report">
        <el-alert
          v-if="report.stale"
          type="warning"
          :closable="false"
          :title="t('rl.workspace.stale')"
        />
        <el-descriptions :column="3" border size="small" class="mb-4">
          <el-descriptions-item :label="t('rl.metric.round')">{{
            report.basedOnRound
          }}</el-descriptions-item>
          <el-descriptions-item :label="t('rl.workspace.model')">
            {{ report.provider || "-" }} · {{ report.model || "-" }}
          </el-descriptions-item>
          <el-descriptions-item :label="t('rl.field.createdAt')">
            {{ report.generatedAt ? new Date(report.generatedAt).toLocaleString() : "-" }}
          </el-descriptions-item>
          <el-descriptions-item :label="t('rl.analysis.tokenUsage')">
            {{
              report.usage?.totalTokens != null
                ? t("rl.chat.tokens", { count: report.usage.totalTokens })
                : "-"
            }}
          </el-descriptions-item>
          <el-descriptions-item :label="t('rl.analysis.contentHash')">
            {{ report.inputHash?.slice(0, 12) || "-" }}
          </el-descriptions-item>
          <el-descriptions-item :label="t('rl.analysis.reportStatus')">
            {{ report.status }}
          </el-descriptions-item>
          <el-descriptions-item :label="t('rl.analysis.analysisId')">
            {{ report.analysisId.slice(0, 8) }}
          </el-descriptions-item>
        </el-descriptions>
        <el-alert type="success" :closable="false" :title="report.summary" />
        <el-collapse v-if="report.reasoningContent" class="mt-2">
          <el-collapse-item :title="t('rl.chat.reasoning')" name="reasoning">
            <div class="reasoning-pre">{{ report.reasoningContent }}</div>
          </el-collapse-item>
        </el-collapse>
        <h4>{{ t("rl.workspace.findings") }}</h4>
        <el-table :data="report.findings" border size="small">
          <el-table-column prop="category" :label="t('rl.workspace.category')" width="120" />
          <el-table-column prop="severity" :label="t('rl.workspace.severity')" width="100" />
          <el-table-column
            prop="observation"
            :label="t('rl.workspace.observation')"
            min-width="200"
          />
          <el-table-column
            prop="interpretation"
            :label="t('rl.workspace.interpretation')"
            min-width="200"
          />
          <el-table-column :label="t('rl.workspace.evidence')" min-width="200">
            <template #default="scope">{{ scope.row.evidence.join("；") }}</template>
          </el-table-column>
          <el-table-column prop="confidence" :label="t('rl.workspace.confidence')" width="100" />
        </el-table>
        <h4>{{ t("rl.workspace.suggestions") }}</h4>
        <el-table :data="report.suggestions" border size="small">
          <el-table-column prop="parameter" :label="t('rl.analysis.parameter')" width="130" />
          <el-table-column :label="t('rl.analysis.suggestedValue')" width="120">
            <template #default="scope"
              >{{ scope.row.currentValue ?? "-" }} → {{ scope.row.suggestedValue }}</template
            >
          </el-table-column>
          <el-table-column prop="reason" :label="t('rl.workspace.reason')" min-width="220" />
          <el-table-column
            prop="expectedMetric"
            :label="t('rl.workspace.expectedMetric')"
            min-width="150"
          />
          <el-table-column prop="risk" :label="t('rl.workspace.risk')" min-width="180" />
          <el-table-column prop="scope" :label="t('rl.workspace.scope')" width="130" />
          <el-table-column :label="t('rl.actions')" width="110" fixed="right">
            <template #default="scope">
              <el-button
                link
                type="primary"
                :disabled="creatingFeedbackIndex !== undefined"
                :loading="creatingFeedbackIndex === scope.$index"
                @click="
                  emit('create-feedback', {
                    analysisId: report.analysisId,
                    suggestionIndex: scope.$index
                  })
                "
                >{{ t("rl.workspace.createFeedback") }}</el-button
              >
            </template>
          </el-table-column>
        </el-table>
        <el-alert
          v-if="report.experimentPlan"
          class="mt-3"
          type="info"
          :closable="false"
          :title="report.experimentPlan"
        />
        <el-alert
          v-for="item in report.limitations"
          :key="item"
          class="mt-2"
          type="warning"
          :closable="false"
          :title="item"
        />
      </template>
      <el-empty v-else :description="t('rl.workspace.emptyReport')" />
    </el-card>

    <el-card shadow="never" class="mt-4">
      <template #header>{{ t("rl.workspace.boundaries") }}</template>
      <div class="boundary-grid">
        <div>
          <strong>{{ t("rl.workspace.facts") }}</strong
          ><span>{{ t("rl.workspace.factsText") }}</span>
        </div>
        <div>
          <strong>{{ t("rl.workspace.inference") }}</strong
          ><span>{{ t("rl.workspace.inferenceText") }}</span>
        </div>
        <div>
          <strong>{{ t("rl.workspace.advice") }}</strong
          ><span>{{ t("rl.workspace.adviceText") }}</span>
        </div>
      </div>
      <el-alert
        class="mt-3"
        type="info"
        :closable="false"
        :title="t('rl.workspace.drawdownBoundary')"
      />
      <el-alert
        class="mt-2"
        type="info"
        :closable="false"
        :title="t('rl.workspace.overfitBoundary')"
      />
    </el-card>
  </div>
</template>

<style scoped>
@media (width >= 1200px) {
  .workspace-grid {
    grid-template-columns: minmax(0, 1fr) minmax(0, 2fr);
  }
}

@media (width <= 900px) {
  .boundary-grid {
    grid-template-columns: 1fr;
  }
}

.workspace-heading,
.report-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.workspace-actions {
  display: flex;
  gap: 8px;
  align-items: center;
}

.model-selectors {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin-bottom: 12px;
}

.selector-provider {
  width: 140px;
}

.selector-model {
  width: 240px;
}

.selector-effort {
  width: 140px;
}

.selector-hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.reasoning-pre {
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}

.workspace-heading h3 {
  margin: 0 0 4px;
}

/* 用 grid 替代 el-row/el-col：el-row 的 gutter 负边距会向容器外溢出 16px，
   是详情页偶发横向滚动条的来源；minmax(0,…) 允许子项收缩，内部表格各自滚动 */
.workspace-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 16px;
}

.workspace-subtitle {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.scope-card {
  height: 100%;
}

.gate-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.gate-grid > div {
  display: flex;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
}

.boundary-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}

.boundary-grid > div {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.boundary-grid span {
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}
</style>

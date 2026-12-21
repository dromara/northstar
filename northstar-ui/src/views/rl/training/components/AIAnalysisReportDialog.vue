<script setup lang="ts">
import rlApi from "@/api/rl";
import type { RLAnalysisCapabilityVO, RLAnalysisRequest, RLTrainingTaskDetailVO } from "types/rl";
import { computed, nextTick, ref, watch } from "vue";
import { useI18n } from "vue-i18n";

const props = defineProps<{
  visible: boolean;
  detail: RLTrainingTaskDetailVO;
  capability?: RLAnalysisCapabilityVO;
  /** 外层共享的模型选择（工作台统一选择，三个功能共用） */
  provider?: string;
  model?: string;
  reasoningEffort?: string;
}>();
const emit = defineEmits<{
  "update:visible": [value: boolean];
  done: [];
}>();
const { t } = useI18n();
const visible = computed({
  get: () => props.visible,
  set: value => emit("update:visible", value)
});
const streaming = ref(false);
const streamedChars = ref(0);
const streamedReasoning = ref("");
const streamError = ref("");
const reasoningRef = ref<HTMLElement>();
let abortController: AbortController | undefined;

/** 仅允许对最新轮次分析；同一轮次已生成过报告则禁止重复分析 */
const latestRound = computed(() => props.detail.metrics.at(-1)?.round ?? 0);
const alreadyAnalyzed = computed(() =>
  (props.detail.analysisHistory || []).some(item => item.basedOnRound === latestRound.value)
);
const providerDisplay = computed(
  () =>
    props.capability?.providers.find(item => item.provider === props.provider)?.displayName ||
    props.provider ||
    "-"
);
const canSubmit = computed(
  () =>
    !!latestRound.value &&
    !alreadyAnalyzed.value &&
    !!props.provider &&
    !!props.model &&
    !streaming.value
);

const scrollReasoning = async () => {
  await nextTick();
  if (reasoningRef.value) {
    reasoningRef.value.scrollTop = reasoningRef.value.scrollHeight;
  }
};

watch(visible, value => {
  if (!value) {
    abortController?.abort();
    streaming.value = false;
  } else {
    streamedChars.value = 0;
    streamedReasoning.value = "";
    streamError.value = "";
  }
});

const submit = async () => {
  if (!canSubmit.value) return;
  streaming.value = true;
  streamedChars.value = 0;
  streamedReasoning.value = "";
  streamError.value = "";
  abortController = new AbortController();
  try {
    await rlApi.generateAnalysisStream(
      props.detail.task.taskId,
      {
        round: latestRound.value,
        provider: props.provider,
        model: props.model,
        reasoningEffort: (props.reasoningEffort ||
          undefined) as RLAnalysisRequest["reasoningEffort"]
      },
      {
        onChunk: delta => {
          streamedChars.value += delta.length;
        },
        onReasoning: delta => {
          streamedReasoning.value += delta;
          scrollReasoning();
        },
        onDone: () => {
          streaming.value = false;
          visible.value = false;
          emit("done");
        },
        onError: message => {
          streaming.value = false;
          streamError.value = message;
        }
      },
      abortController.signal
    );
  } catch (e) {
    streaming.value = false;
    if ((e as Error).name !== "AbortError") {
      streamError.value = t("rl.analysis.streamFailed");
    }
  }
};
</script>

<template>
  <el-dialog
    id="rl-ai-report-dialog"
    v-model="visible"
    :title="t('rl.analysis.reportAction')"
    width="560px"
    :close-on-click-modal="!streaming"
  >
    <el-alert type="info" :closable="false" :title="t('rl.analysis.manualOnly')" class="mb-4" />
    <el-form label-width="110px">
      <el-form-item :label="t('rl.metric.round')">
        <span>{{ t("rl.metric.round") }} {{ latestRound }}</span>
        <span class="round-hint">（{{ t("rl.analysis.latestRoundOnly") }}）</span>
      </el-form-item>
      <el-form-item :label="t('rl.analysis.modelSelection')">
        <span>
          {{ providerDisplay }} · {{ model || "-" }}
          <template v-if="reasoningEffort">
            · {{ t(`rl.analysis.effort.${reasoningEffort}`) }}
          </template>
        </span>
      </el-form-item>
    </el-form>
    <el-alert
      v-if="alreadyAnalyzed"
      type="warning"
      :closable="false"
      :title="t('rl.analysis.roundAnalyzed')"
      class="mb-2"
    />
    <el-alert v-if="streamError" type="error" :closable="false" :title="streamError" class="mt-2" />
    <div v-if="streaming" class="streaming-panel">
      <div class="streaming-status">
        <span>{{ t("rl.analysis.streaming", { count: streamedChars }) }}</span>
      </div>
      <div v-if="streamedReasoning" ref="reasoningRef" class="streaming-reasoning">
        {{ streamedReasoning }}
      </div>
    </div>
    <template #footer>
      <el-button @click="visible = false">{{ t("action.cancel") }}</el-button>
      <el-button
        id="rl-ai-report-submit"
        type="primary"
        :loading="streaming"
        :disabled="!canSubmit"
        @click="submit"
      >
        {{ t("rl.analysis.generate") }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.round-hint {
  margin-left: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.streaming-panel {
  margin-top: 12px;
}

.streaming-status {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-bottom: 8px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.streaming-reasoning {
  max-height: 180px;
  padding: 10px 12px;
  overflow-y: auto;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
  overflow-wrap: anywhere;
  white-space: pre-wrap;
  background: var(--el-fill-color-light);
  border-radius: 6px;
}
</style>

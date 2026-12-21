<script setup lang="ts">
import rlApi from "@/api/rl";
import type {
  RLAnalysisCapabilityVO,
  RLAnalysisChatRequest,
  RLTrainingTaskDetailVO
} from "types/rl";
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
  refreshed: [detail: RLTrainingTaskDetailVO];
}>();
const { t } = useI18n();
const visible = computed({
  get: () => props.visible,
  set: value => emit("update:visible", value)
});
const input = ref("");
const sending = ref(false);
const contextRound = ref(0);
const contextOpenedAt = ref(0);
const dataUpdated = ref(false);
const expandedReasoning = ref<string[]>([]);
const messageListRef = ref<HTMLElement>();

const toggleReasoning = (messageId: string) => {
  expandedReasoning.value = expandedReasoning.value.includes(messageId)
    ? expandedReasoning.value.filter(id => id !== messageId)
    : [...expandedReasoning.value, messageId];
};

const messages = computed(() => props.detail.analysisMessages || []);
const latestRound = computed(() => props.detail.metrics.at(-1)?.round ?? 0);
const hasProvider = computed(() => !!props.provider);
const providerDisplay = computed(
  () =>
    props.capability?.providers.find(item => item.provider === props.provider)?.displayName ||
    props.provider ||
    "-"
);
/** 会话累计 token：各轮 AI 回答单次调用消耗之和（业界通行做法：按轮标注 + 头部汇总） */
const totalTokens = computed(() =>
  messages.value.reduce((sum, item) => sum + (item.usage?.totalTokens ?? 0), 0)
);
const contextHash = computed(() => {
  const message = [...messages.value]
    .reverse()
    .find(item => item.basedOnRound === contextRound.value && item.inputHash);
  return message?.inputHash?.slice(0, 12) || "-";
});
const quickQuestions = computed(() => [
  t("rl.chat.quickLoss"),
  t("rl.chat.quickSamples"),
  t("rl.chat.quickParams")
]);

const scrollToBottom = async () => {
  await nextTick();
  if (messageListRef.value) {
    messageListRef.value.scrollTop = messageListRef.value.scrollHeight;
  }
};

watch(visible, value => {
  if (value) {
    contextRound.value = latestRound.value;
    contextOpenedAt.value = Date.now();
    dataUpdated.value = false;
    input.value = "";
    scrollToBottom();
  }
});

watch(latestRound, value => {
  if (visible.value && value > contextRound.value) dataUpdated.value = true;
});
watch(messages, scrollToBottom, { deep: true });

const refreshContext = () => {
  contextRound.value = latestRound.value;
  contextOpenedAt.value = Date.now();
  dataUpdated.value = false;
};

const send = async () => {
  const content = input.value.trim();
  if (!content || sending.value || !props.provider || !props.model) return;
  sending.value = true;
  try {
    const detail = await rlApi.analysisChat(props.detail.task.taskId, {
      message: content,
      provider: props.provider,
      model: props.model,
      round: contextRound.value || undefined,
      reasoningEffort: (props.reasoningEffort || undefined) as
        | RLAnalysisChatRequest["reasoningEffort"]
        | undefined
    });
    input.value = "";
    emit("refreshed", detail);
  } finally {
    sending.value = false;
  }
};

const handleEnter = (event: KeyboardEvent) => {
  if (event.shiftKey) return;
  event.preventDefault();
  send();
};
</script>

<template>
  <el-dialog
    id="rl-ai-chat-dialog"
    v-model="visible"
    :title="t('rl.chat.title')"
    width="760px"
    class="ai-chat-dialog"
  >
    <div class="chat-context">
      <el-tag size="small" effect="plain">
        {{ detail.task.modelName }} · v{{ detail.task.targetVersion }}
      </el-tag>
      <span>{{ t("rl.chat.contextRound", { round: contextRound }) }}</span>
      <span>{{ t("rl.analysis.contentHash") }}: {{ contextHash }}</span>
      <span>{{ t("rl.chat.totalTokens", { count: totalTokens }) }}</span>
      <span v-if="contextOpenedAt">
        {{ new Date(contextOpenedAt).toLocaleTimeString() }}
      </span>
    </div>
    <el-alert
      v-if="dataUpdated"
      class="mb-2"
      type="warning"
      :closable="false"
      :title="t('rl.chat.dataUpdated')"
    >
      <el-button size="small" @click="refreshContext">{{ t("rl.chat.refreshContext") }}</el-button>
    </el-alert>
    <div v-if="hasProvider" class="chat-selection">
      {{ providerDisplay }} · {{ model || "-" }}
      <template v-if="reasoningEffort">
        · {{ t(`rl.analysis.effort.${reasoningEffort}`) }}</template
      >
    </div>
    <el-alert
      v-if="!hasProvider"
      type="info"
      :closable="false"
      :title="t('rl.analysis.noProvider')"
    />
    <div ref="messageListRef" class="message-list">
      <el-empty v-if="!messages.length" :description="t('rl.chat.empty')" />
      <div
        v-for="item in messages"
        :key="item.messageId"
        class="message-row"
        :class="item.role === 'USER' ? 'user-message' : 'assistant-message'"
      >
        <div class="message-meta">
          <span>{{ t(`rl.chat.role.${item.role}`) }}</span>
          <span>{{ new Date(item.createdAt).toLocaleString() }}</span>
          <span v-if="item.role === 'ASSISTANT'">{{ item.provider }} · {{ item.model }}</span>
          <span
            v-if="item.usage?.totalTokens != null"
            :title="
              t('rl.chat.tokenDetail', {
                prompt: item.usage.promptTokens ?? '-',
                completion: item.usage.completionTokens ?? '-'
              })
            "
            >{{ t("rl.chat.tokens", { count: item.usage.totalTokens }) }}</span
          >
        </div>
        <div class="message-bubble">{{ item.content }}</div>
        <template v-if="item.reasoningContent">
          <el-button
            link
            size="small"
            class="reasoning-toggle"
            @click="toggleReasoning(item.messageId)"
          >
            {{
              expandedReasoning.includes(item.messageId)
                ? t("rl.chat.hideReasoning")
                : t("rl.chat.showReasoning")
            }}
          </el-button>
          <div v-if="expandedReasoning.includes(item.messageId)" class="reasoning-content">
            {{ item.reasoningContent }}
          </div>
        </template>
      </div>
      <div v-if="sending" class="message-row assistant-message">
        <div class="message-bubble">{{ t("rl.chat.thinking") }}</div>
      </div>
    </div>
    <div v-if="hasProvider" class="quick-questions">
      <el-button
        v-for="question in quickQuestions"
        :key="question"
        size="small"
        round
        @click="input = question"
      >
        {{ question }}
      </el-button>
    </div>
    <template v-if="hasProvider">
      <el-input
        id="rl-ai-chat-input"
        v-model="input"
        type="textarea"
        :rows="3"
        :maxlength="4000"
        show-word-limit
        :placeholder="t('rl.chat.placeholder')"
        :disabled="sending"
        @keydown.enter="handleEnter"
      />
      <div class="chat-footer">
        <span>{{ t("rl.chat.noAutoAction") }}</span>
        <el-button
          id="rl-ai-chat-send"
          type="primary"
          :loading="sending"
          :disabled="!input.trim() || !provider || !model"
          @click="send"
        >
          {{ t("rl.chat.send") }}
        </el-button>
      </div>
    </template>
  </el-dialog>
</template>

<style scoped>
.chat-context,
.chat-selection,
.chat-footer,
.quick-questions {
  display: flex;
  gap: 12px;
  align-items: center;
  margin-bottom: 12px;
}

.chat-context {
  flex-wrap: wrap;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.chat-selection {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.message-list {
  height: 380px;
  padding: 12px;
  margin: 12px 0;
  overflow-y: auto;
  background: var(--el-fill-color-light);
  border-radius: 6px;
}

.message-row {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  margin-bottom: 16px;
}

.user-message {
  align-items: flex-end;
}

.message-meta {
  display: flex;
  gap: 8px;
  margin-bottom: 4px;
  font-size: 11px;
  color: var(--el-text-color-secondary);
}

.message-bubble {
  max-width: 85%;
  padding: 10px 12px;
  line-height: 1.6;
  overflow-wrap: anywhere;
  white-space: pre-wrap;
  background: var(--el-bg-color);
  border-radius: 8px;
}

.user-message .message-bubble {
  color: var(--el-color-white);
  background: var(--el-color-primary);
}

.reasoning-toggle {
  margin-top: 2px;
}

.reasoning-content {
  max-width: 85%;
  padding: 8px 12px;
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
  overflow-wrap: anywhere;
  white-space: pre-wrap;
  background: var(--el-fill-color);
  border-left: 2px solid var(--el-color-primary-light-5);
  border-radius: 4px;
}

.quick-questions {
  flex-wrap: wrap;
}

.quick-questions .el-button {
  margin-left: 0;
}

.chat-footer {
  justify-content: space-between;
  margin-top: 12px;
  margin-bottom: 0;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>

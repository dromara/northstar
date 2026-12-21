<script setup lang="ts">
/**
 * AI策略维护页
 * 由「智能总结」从复盘记录蒸馏生成的策略在此维护：
 * 翻查案例（生成时冻结的原始交易记录快照，账户/记录移除后仍可查）、
 * 查看与修改 LLM 策略提示词、启用/禁用、删除。
 * 列表为摘要视图（SmartStrategyVO），选中后按 id 拉取完整详情（含提示词与案例）。
 */
import { computed, ref } from "vue";
import { useI18n } from "vue-i18n";
import { Delete } from "@element-plus/icons-vue";
import { ElMessageBox } from "element-plus";
import dayjs from "dayjs";
import SmartLayout from "../SmartLayout.vue";
import reviewApi, { intervalToPeriod } from "@/api/review";
import { message } from "@/utils/message";
import { useSmartStrategyStoreHook } from "@/store/modules/smartStrategy";
import type { SmartStrategy, SmartStrategyCase, SmartStrategyVO } from "types/northstar";

defineOptions({
  name: "SmartStrategy"
});

const { t } = useI18n();
const strategyStore = useSmartStrategyStoreHook();

const currentId = ref("");
/** 当前策略完整详情（含提示词与案例快照；列表仅摘要视图） */
const current = ref<SmartStrategy | null>(null);
const promptDraft = ref("");
const nameDraft = ref("");

const strategies = computed(() => strategyStore.list);

const fmtTime = (ts: number) => dayjs(ts).format("YYYY-MM-DD HH:mm");
const fmtShortTime = (ts: number) => dayjs(ts).format("MM-DD HH:mm");

const dirLabel = (dir: string) => (dir === "PD_Short" ? t("review.short") : t("review.long"));

const verdictType = (verdict: string): "success" | "danger" | "info" => {
  if (verdict === "POSITIVE") return "success";
  if (verdict === "NEGATIVE") return "danger";
  return "info";
};

const verdictLabel = (verdict: string) => {
  if (verdict === "POSITIVE") return t("review.verdict.positive");
  if (verdict === "NEGATIVE") return t("review.verdict.negative");
  return "-";
};

const onSelect = async (row: SmartStrategyVO | null) => {
  if (!row) return;
  currentId.value = row.id;
  current.value = await reviewApi.getStrategy(row.id);
  promptDraft.value = current.value.prompt;
  nameDraft.value = current.value.name;
};

const saveStrategy = async () => {
  if (!current.value) return;
  const saved = await reviewApi.updateStrategy(current.value.id, {
    name: nameDraft.value.trim() || current.value.name,
    prompt: promptDraft.value
  });
  current.value = saved;
  await strategyStore.refresh();
  message(t("strategy.saved"), { type: "success" });
};

const onToggleEnabled = (row: SmartStrategyVO) => {
  strategyStore.toggleEnabled(row.id);
  if (current.value?.id === row.id) {
    current.value = { ...current.value, enabled: !row.enabled };
  }
};

const removeStrategy = async () => {
  if (!current.value) return;
  await ElMessageBox.confirm(
    t("strategy.deleteConfirm", { name: current.value.name }),
    t("strategy.delete"),
    { type: "warning" }
  );
  await strategyStore.removeStrategy(current.value.id);
  currentId.value = "";
  current.value = null;
  message(t("strategy.deleted"), { type: "success" });
};

const caseTags = (item: SmartStrategyCase) => (item.tags || []).join("、");
</script>

<template>
  <SmartLayout>
    <template #header>
      <el-form :inline="true" class="demo-form-inline">
        <el-form-item>
          <span class="strategy-count">
            {{ t("strategy.total") }}：<b>{{ strategies.length }}</b>
          </span>
        </el-form-item>
      </el-form>
    </template>
    <template #default>
      <div class="strategy-body">
        <!-- 左侧：策略列表 -->
        <div class="strategy-panel">
          <el-table
            :data="strategies"
            highlight-current-row
            size="small"
            class="strategy-table"
            :empty-text="t('strategy.emptyList')"
            @current-change="onSelect"
          >
            <el-table-column prop="name" :label="t('strategy.name')" min-width="130">
              <template #default="{ row }">
                <span :class="{ 'is-disabled': !row.enabled }">{{ row.name }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="accountId" :label="t('strategy.account')" width="110" />
            <el-table-column :label="t('strategy.caseCount')" width="70" align="center">
              <template #default="{ row }">{{ row.caseCount }}</template>
            </el-table-column>
            <el-table-column :label="t('strategy.status')" width="70" align="center">
              <template #default="{ row }">
                <el-switch
                  :model-value="row.enabled"
                  size="small"
                  @change="onToggleEnabled(row)"
                  @click.stop
                />
              </template>
            </el-table-column>
          </el-table>
        </div>

        <!-- 右侧：策略详情 -->
        <div class="detail-panel">
          <template v-if="current">
            <div class="detail-header">
              <el-input
                id="txtStrategyName"
                v-model="nameDraft"
                class="name-input"
                :placeholder="t('strategy.name')"
              />
              <el-tag :type="current.enabled ? 'success' : 'info'" size="small">
                {{ current.enabled ? t("strategy.enabled") : t("strategy.disabled") }}
              </el-tag>
              <el-button
                id="btnDeleteStrategy"
                type="danger"
                size="small"
                :icon="Delete"
                @click="removeStrategy"
              >
                {{ t("strategy.delete") }}
              </el-button>
            </div>
            <div class="detail-meta">
              <span>{{ t("strategy.account") }}: {{ current.accountId }}</span>
              <span>{{ t("strategy.createdAt") }}: {{ fmtTime(current.createdAt) }}</span>
              <span>{{ t("strategy.updatedAt") }}: {{ fmtTime(current.updatedAt) }}</span>
              <span>{{ t("strategy.caseCount") }}: {{ current.cases.length }}</span>
            </div>

            <!-- 策略提示词 -->
            <div class="prompt-area">
              <p class="area-label">{{ t("strategy.prompt") }}</p>
              <el-input
                id="txtStrategyPrompt"
                v-model="promptDraft"
                type="textarea"
                :rows="10"
                :placeholder="t('strategy.promptPlaceholder')"
              />
              <div class="prompt-actions">
                <el-button id="btnSaveStrategy" size="small" type="primary" @click="saveStrategy">
                  {{ t("action.save") }}
                </el-button>
              </div>
            </div>

            <!-- 案例（原始交易记录快照） -->
            <div class="case-area">
              <p class="area-label">{{ t("strategy.cases") }}</p>
              <el-table :data="current.cases" size="small" class="case-table">
                <el-table-column type="expand">
                  <template #default="{ row }">
                    <div class="case-detail">
                      <p v-if="row.perspectives?.length">
                        <b>{{ t("review.perspective.comment") }}:</b>
                        <span
                          v-for="p in row.perspectives"
                          :key="p.interval"
                          class="perspective-item"
                        >
                          [{{ intervalToPeriod(p.interval) }}] {{ p.comment || "-" }}
                        </span>
                      </p>
                      <p>
                        <b>{{ t("review.note.openReason") }}:</b> {{ row.openReason || "-" }}
                      </p>
                      <p>
                        <b>{{ t("review.note.closeReason") }}:</b> {{ row.closeReason || "-" }}
                      </p>
                      <p v-if="row.tags?.length">
                        <b>{{ t("review.note.tags") }}:</b> {{ caseTags(row) }}
                      </p>
                    </div>
                  </template>
                </el-table-column>
                <el-table-column :label="t('review.table.closeTime')" width="95">
                  <template #default="{ row }">{{ fmtShortTime(row.closeTimestamp) }}</template>
                </el-table-column>
                <el-table-column prop="symbol" :label="t('review.table.symbol')" min-width="90" />
                <el-table-column :label="t('review.table.direction')" width="50" align="center">
                  <template #default="{ row }">
                    <el-tag
                      :type="row.direction === 'PD_Short' ? 'success' : 'danger'"
                      size="small"
                    >
                      {{ dirLabel(row.direction) }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column
                  prop="volume"
                  :label="t('review.table.volume')"
                  width="55"
                  align="center"
                />
                <el-table-column :label="t('review.table.profit')" width="80" align="right">
                  <template #default="{ row }">
                    <span :style="{ color: row.profit >= 0 ? '#f56c6c' : '#67c23a' }">
                      {{ row.profit }}
                    </span>
                  </template>
                </el-table-column>
                <el-table-column :label="t('review.verdict.label')" width="70" align="center">
                  <template #default="{ row }">
                    <el-tag :type="verdictType(row.verdict)" size="small">
                      {{ verdictLabel(row.verdict) }}
                    </el-tag>
                  </template>
                </el-table-column>
              </el-table>
            </div>
          </template>
          <div v-else class="empty-tip">
            <el-empty :description="t('strategy.selectTip')" />
          </div>
        </div>
      </div>
    </template>
  </SmartLayout>
</template>

<style scoped>
.strategy-body {
  display: flex;
  gap: 8px;
  height: 100%;
}

.strategy-count {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.strategy-panel {
  width: 380px;
  min-width: 320px;
  overflow: hidden;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
}

.strategy-table {
  height: 100%;
}

.is-disabled {
  color: var(--el-text-color-disabled);
  text-decoration: line-through;
}

.detail-panel {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
  padding: 8px 12px;
  overflow-y: auto;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
}

.detail-header {
  display: flex;
  gap: 12px;
  align-items: center;
  margin-bottom: 6px;
}

.name-input {
  max-width: 320px;
}

.detail-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  margin-bottom: 10px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.area-label {
  margin-bottom: 4px;
  font-size: 13px;
  font-weight: 600;
}

.prompt-area {
  margin-bottom: 12px;
}

.prompt-actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 6px;
}

.case-area {
  flex: 1;
  min-height: 0;
}

.case-table {
  width: 100%;
}

.case-detail {
  padding: 4px 16px;
  font-size: 12px;
}

.case-detail p {
  margin: 4px 0;
}

.perspective-item {
  margin-right: 12px;
}

.empty-tip {
  display: flex;
  flex: 1;
  align-items: center;
  justify-content: center;
}
</style>

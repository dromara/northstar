<script setup lang="ts">
/**
 * 智能手工交易 - 复盘页
 * 交易记录与批注均来自后端 /northstar/review/** 接口（dealRecord ⋈ ReviewNote 合并视图），
 * 点击记录按图表偏好预设渲染K线（含持仓起止标注），用户补写开仓/平仓理由；
 * 「AI起草总结」与「智能总结（蒸馏）」为大模型 SSE 流式调用。
 */
import { computed, onMounted, onUnmounted, reactive, ref, watch } from "vue";
import type { Ref } from "vue";
import { useI18n } from "vue-i18n";
import { useRouter } from "vue-router";
import { Tools, MagicStick, Close } from "@element-plus/icons-vue";
import dayjs from "dayjs";
import SmartLayout from "../SmartLayout.vue";
import ReviewChart from "./components/ReviewChart.vue";
import ReviewPreference from "./components/ReviewPreference.vue";
import { specsFromPreference } from "./indicatorSpecs";
import reviewApi, { intervalToPeriod, periodToInterval } from "@/api/review";
import { message } from "@/utils/message";
import { useGatewayStoreHook } from "@/store/modules/gateway";
import { useReviewChartPreferenceStoreHook } from "@/store/modules/reviewChartPreference";
import { useIndicatorTypesStoreHook } from "@/store/modules/indicatorTypes";
import { useSmartStrategyStoreHook } from "@/store/modules/smartStrategy";
import type {
  GatewayVO,
  LlmProviderVO,
  ModuleDealRecordVO,
  ReviewNoteVO,
  ReviewPerspective,
  ReviewRecordVO,
  ReviewState,
  ReviewVerdict
} from "types/northstar";

defineOptions({
  name: "TradeReview"
});

const { t } = useI18n();
const router = useRouter();
const gatewayStore = useGatewayStoreHook();
const preferenceStore = useReviewChartPreferenceStoreHook();
const strategyStore = useSmartStrategyStoreHook();

const accountId = ref("");
const records = ref<ReviewRecordVO[]>([]);
const recordsLoading = ref(false);
const currentRecord = ref<ReviewRecordVO | null>(null);
/** 左栏页签：records=成交历史，note=复盘内容 */
const sideTab = ref("records");
/** 当前记录的已保存批注（无批注时为 null；AI 起草总结要求批注已落库） */
const currentNote = ref<ReviewNoteVO | null>(null);
/** 多周期视角：每个视角含图表周期与本周期观察，随批注按周期结构化保存 */
const perspectives = ref<ReviewPerspective[]>([]);
const activePeriod = ref("");
const addPeriodValue = ref(null);
const preferenceVisible = ref(false);
const distillVisible = ref(false);
const chartRefreshKey = ref(0);

/** 大模型平台可选项（总结起草/蒸馏共用） */
const providers = ref<LlmProviderVO[]>([]);

const summaryVisible = ref(false);
const summaryProvider = ref("");
const summaryDraft = ref("");
const summaryStreaming = ref(false);
let summaryAbort: AbortController | null = null;

const distillProvider = ref("");
const distillStream = ref("");
const distillRunning = ref(false);
let distillAbort: AbortController | null = null;

const filters = reactive({
  contractId: "",
  outcome: "",
  reviewStatus: ""
});

const noteForm = reactive({
  verdict: "" as "" | ReviewVerdict,
  openReason: "",
  closeReason: "",
  tags: [] as string[]
});

const periodOptions = ["1m", "3m", "5m", "10m", "15m", "30m", "1h", "2h", "4h", "1d", "1wk"];

/** 持仓时长 → 建议周期（偏好预设未设默认周期时使用） */
const suggestPeriod = (record: ReviewRecordVO): string => {
  const duration = record.closeTimestamp - record.openTimestamp;
  if (duration < 3_600_000) return "1m";
  if (duration < 14_400_000) return "5m";
  if (duration < 86_400_000) return "15m";
  if (duration < 3 * 86_400_000) return "30m";
  if (duration < 7 * 86_400_000) return "1h";
  return "1d";
};

const tradeAccounts = computed(() =>
  gatewayStore.gatewayList.filter((item: GatewayVO) => item.description?.gatewayUsage === "TRADE")
);

const availableProviders = computed(() => providers.value.filter(p => p.available));

/**
 * 大模型模型选择：平台切换时按目录加载可选模型，目录不可用时回退平台默认模型，支持手动输入；
 * 模型归属平台，平台变更时重置为该平台默认模型
 */
const useModelCatalog = (providerRef: Ref<string>) => {
  const model = ref("");
  const models = ref<string[]>([]);
  const warning = ref("");
  const loading = ref(false);
  let sequence = 0;
  const load = async () => {
    const requested = providerRef.value;
    model.value = "";
    if (!requested) {
      models.value = [];
      warning.value = "";
      return;
    }
    const current = ++sequence;
    // 目录加载前先以平台默认模型占位，无需等待即可发起调用
    const preset = providers.value.find(p => p.name === requested)?.defaultModel || "";
    model.value = preset;
    models.value = preset ? [preset] : [];
    loading.value = true;
    warning.value = "";
    try {
      const catalog = await reviewApi.listModels(requested);
      if (current !== sequence || requested !== providerRef.value) return;
      models.value = catalog.models;
      warning.value = catalog.warning || "";
      if (!model.value) model.value = catalog.configuredModel;
    } finally {
      if (current === sequence) loading.value = false;
    }
  };
  watch(providerRef, load, { immediate: true });
  return { model, models, warning, loading };
};

const {
  model: summaryModel,
  models: summaryModels,
  warning: summaryModelWarning,
  loading: summaryModelLoading
} = useModelCatalog(summaryProvider);

const {
  model: distillModel,
  models: distillModels,
  warning: distillModelWarning,
  loading: distillModelLoading
} = useModelCatalog(distillProvider);

/** ReviewChart 组件复用交易记录形态，此处把合并视图映射回去 */
const chartRecord = computed<ModuleDealRecordVO | null>(() => {
  const r = currentRecord.value;
  if (!r) return null;
  return {
    symbol: r.symbol,
    dir: r.direction,
    vol: r.volume,
    openPrice: String(r.openPrice),
    closePrice: String(r.closePrice),
    profit: r.profit,
    transactionFee: r.transactionFee,
    closeTimestamp: r.closeTimestamp,
    openTimestamp: r.openTimestamp,
    contractId: r.contractId,
    openTradeId: r.openTradeId,
    closeTradeId: r.closeTradeId
  };
});

const stateTagType = (state: ReviewState): "success" | "danger" | "warning" | "info" => {
  if (state === "POSITIVE") return "success";
  if (state === "NEGATIVE") return "danger";
  if (state === "PENDING_VERDICT") return "warning";
  return "info";
};

const stateLabel = (state: ReviewState): string => {
  if (state === "POSITIVE") return t("review.verdict.positive");
  if (state === "NEGATIVE") return t("review.verdict.negative");
  if (state === "PENDING_VERDICT") return t("review.verdict.pending");
  return t("review.unreviewed");
};

const contractOptions = computed(() => {
  const map = new Map<string, string>();
  records.value.forEach(item => map.set(item.contractId, item.symbol));
  return [...map.entries()].map(([value, label]) => ({ value, label }));
});

const filteredRecords = computed(() =>
  records.value.filter(item => {
    if (filters.contractId && item.contractId !== filters.contractId) return false;
    if (filters.outcome && item.outcome !== filters.outcome) return false;
    if (filters.reviewStatus && item.reviewState !== filters.reviewStatus) return false;
    return true;
  })
);

const fmtTime = (ts: number) => dayjs(ts).format("YY-MM-DD HH:mm");

const dirLabel = (dir: string) => (dir === "PD_Short" ? t("review.short") : t("review.long"));

const loadRecords = async () => {
  if (!accountId.value) return;
  recordsLoading.value = true;
  currentRecord.value = null;
  currentNote.value = null;
  sideTab.value = "records";
  try {
    records.value = await reviewApi.listRecords(accountId.value);
  } finally {
    recordsLoading.value = false;
  }
};

const onRecordSelect = async (record: ReviewRecordVO | null) => {
  if (!record) return;
  currentRecord.value = record;
  currentNote.value = null;
  sideTab.value = "note";
  if (record.noteId) {
    try {
      currentNote.value = await reviewApi.getNote(record.noteId);
    } catch {
      // 批注可能已被孤儿清理，按无批注处理
    }
  }
  const note = currentNote.value;
  const preference = preferenceStore.loadPreference();
  // 恢复已保存的多周期视角；无批注时按偏好默认周期（或持仓时长建议）创建首个视角
  perspectives.value = note?.perspectives?.length
    ? note.perspectives.map(p => ({ period: intervalToPeriod(p.interval), comment: p.comment }))
    : [{ period: preference.defaultPeriod || suggestPeriod(record), comment: "" }];
  activePeriod.value = perspectives.value[0].period;
  noteForm.verdict = note?.verdict || "";
  noteForm.openReason = note?.openReason || "";
  noteForm.closeReason = note?.closeReason || "";
  noteForm.tags = note?.tags ? [...note.tags] : [];
};

const activePerspective = computed(() =>
  perspectives.value.find(item => item.period === activePeriod.value)
);

const availablePeriodOptions = computed(() =>
  periodOptions.filter(p => !perspectives.value.some(item => item.period === p))
);

const addPerspective = (p: string) => {
  if (!p) return;
  if (!perspectives.value.some(item => item.period === p)) {
    perspectives.value.push({ period: p, comment: "" });
  }
  activePeriod.value = p;
  addPeriodValue.value = null;
};

const removePerspective = (p: string) => {
  const idx = perspectives.value.findIndex(item => item.period === p);
  if (idx === -1) return;
  perspectives.value.splice(idx, 1);
  if (activePeriod.value === p) {
    activePeriod.value = perspectives.value[0]?.period || "";
  }
};

const saveNote = async () => {
  if (!currentRecord.value) return;
  // 非空检查：判定、开仓理由、平仓理由为必填项
  if (!noteForm.verdict) {
    message(t("review.note.verdictRequired"), { type: "warning" });
    return;
  }
  if (!noteForm.openReason.trim()) {
    message(t("review.note.openReasonRequired"), { type: "warning" });
    return;
  }
  if (!noteForm.closeReason.trim()) {
    message(t("review.note.closeReasonRequired"), { type: "warning" });
    return;
  }
  const record = currentRecord.value;
  currentNote.value = await reviewApi.saveNote({
    accountId: accountId.value,
    openTradeId: record.openTradeId,
    closeTradeId: record.closeTradeId,
    openTimestamp: record.openTimestamp,
    closeTimestamp: record.closeTimestamp,
    verdict: noteForm.verdict,
    openReason: noteForm.openReason.trim(),
    closeReason: noteForm.closeReason.trim(),
    tags: noteForm.tags,
    perspectives: perspectives.value.map(p => ({
      interval: periodToInterval(p.period),
      comment: p.comment
    }))
  });
  message(t("review.note.saveSuccess"), { type: "success" });
  // 刷新列表以同步复盘状态/判定列
  const selectedId = `${record.openTradeId}#${record.closeTradeId}`;
  await loadRecords();
  currentRecord.value =
    records.value.find(r => `${r.openTradeId}#${r.closeTradeId}` === selectedId) ?? null;
};

const onPreferenceSaved = () => {
  // 周期页签由用户自行维护，偏好保存只触发图表按新指标/配色重渲染
  chartRefreshKey.value++;
};

const tagPresets = computed(() => [
  t("review.tag.breakout"),
  t("review.tag.pullback"),
  t("review.tag.impulse"),
  t("review.tag.trendFollow"),
  t("review.tag.stopLoss"),
  t("review.tag.takeProfit"),
  t("review.tag.bottomFishing")
]);

/** 智能总结统计：当前账号已完成正例/反例判定的记录分布（蒸馏输入以已判定记录为准） */
const distillStats = computed(() => {
  const judged = records.value.filter(
    item => item.reviewState === "POSITIVE" || item.reviewState === "NEGATIVE"
  );
  return {
    total: judged.length,
    positive: judged.filter(item => item.reviewState === "POSITIVE").length,
    negative: judged.filter(item => item.reviewState === "NEGATIVE").length
  };
});

/**
 * 复盘偏好预设的指标（名称 + localStorage 缓存参数）映射为服务端 IndicatorSpec，
 * 服务端按同一规格重算指标序列（复盘图表渲染与 LLM 总结共用同一口径）
 */
const buildIndicatorSpecs = specsFromPreference;

const summaryStatusLabel = (status: string) => {
  if (status === "DRAFT") return t("review.ai.statusDraft");
  if (status === "CONFIRMED") return t("review.ai.statusConfirmed");
  return t("review.ai.statusNone");
};

const openSummaryDialog = () => {
  summaryDraft.value = currentNote.value?.summary || "";
  summaryVisible.value = true;
};

const draftSummary = async () => {
  if (!currentNote.value || summaryStreaming.value) return;
  summaryStreaming.value = true;
  summaryDraft.value = "";
  summaryAbort = new AbortController();
  // 指标规格构建依赖服务端指标类型注册表：启动时加载失败（如当时未登录）在此补一次重试
  await useIndicatorTypesStoreHook().load();
  reviewApi.draftSummaryStream(
    currentNote.value.id,
    {
      interval: periodToInterval(activePeriod.value),
      indicators: buildIndicatorSpecs(),
      provider: summaryProvider.value,
      model: summaryModel.value || undefined
    },
    {
      onChunk: delta => {
        summaryDraft.value += delta;
      },
      onDone: note => {
        currentNote.value = note;
        summaryDraft.value = note.summary || summaryDraft.value;
        summaryStreaming.value = false;
      },
      onError: err => {
        summaryStreaming.value = false;
        message(err, { type: "error", duration: 5000 });
      }
    },
    summaryAbort.signal
  );
};

const confirmSummary = async () => {
  if (!currentNote.value || !summaryDraft.value.trim()) return;
  currentNote.value = await reviewApi.confirmSummary(
    currentNote.value.id,
    summaryDraft.value.trim()
  );
  message(t("review.ai.confirmed"), { type: "success" });
};

const confirmDistill = () => {
  if (!distillStats.value.total || distillRunning.value) return;
  distillRunning.value = true;
  distillStream.value = "";
  distillAbort = new AbortController();
  reviewApi.distillStrategyStream(
    {
      accountId: accountId.value,
      provider: distillProvider.value,
      model: distillModel.value || undefined
    },
    {
      onChunk: delta => {
        distillStream.value += delta;
      },
      onDone: () => {
        distillRunning.value = false;
        distillVisible.value = false;
        message(t("review.distill.created"), { type: "success" });
        strategyStore.refresh();
        router.push("/trade/smart-strategy");
      },
      onError: err => {
        distillRunning.value = false;
        message(err, { type: "error", duration: 5000 });
      }
    },
    distillAbort.signal
  );
};

watch(accountId, () => {
  records.value = [];
  filters.contractId = "";
  loadRecords();
});

watch(distillVisible, visible => {
  if (visible) {
    distillProvider.value = availableProviders.value[0]?.name || "";
    distillStream.value = "";
  }
});

watch(summaryVisible, visible => {
  if (visible) {
    summaryProvider.value = availableProviders.value[0]?.name || "";
  } else {
    summaryAbort?.abort();
  }
});

onMounted(() => {
  reviewApi.listProviders().then(list => (providers.value = list));
});

onUnmounted(() => {
  summaryAbort?.abort();
  distillAbort?.abort();
});
</script>

<template>
  <SmartLayout>
    <template #header>
      <el-form :inline="true" class="demo-form-inline">
        <el-form-item :label="t('review.account')">
          <el-select
            id="optReviewAccount"
            v-model="accountId"
            :placeholder="t('review.selectAccountTip')"
            :style="{ width: '200px' }"
          >
            <el-option
              v-for="item in tradeAccounts"
              :key="item.description.gatewayId"
              :label="item.description.gatewayId"
              :value="item.description.gatewayId"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button id="btnReviewPreference" :icon="Tools" @click="preferenceVisible = true">
            {{ t("review.preference.entry") }}
          </el-button>
          <el-button
            id="btnSmartSummary"
            :icon="MagicStick"
            :disabled="!accountId"
            @click="distillVisible = true"
          >
            {{ t("review.distill.entry") }}
          </el-button>
        </el-form-item>
      </el-form>
    </template>
    <template #default>
      <div class="review-body">
        <!-- 左侧：交易记录列表 + 批注补写区 -->
        <div class="side-panel">
          <el-tabs v-model="sideTab" class="side-tabs" stretch>
            <el-tab-pane :label="t('review.tab.records')" name="records" class="records-pane">
              <div class="filter-bar">
                <el-select
                  v-model="filters.contractId"
                  clearable
                  :placeholder="t('review.filter.contract')"
                  size="small"
                  :style="{ width: '130px' }"
                >
                  <el-option
                    v-for="opt in contractOptions"
                    :key="opt.value"
                    :label="opt.label"
                    :value="opt.value"
                  />
                </el-select>
                <el-select
                  v-model="filters.outcome"
                  clearable
                  :placeholder="t('review.filter.outcome')"
                  size="small"
                  :style="{ width: '90px' }"
                >
                  <el-option :label="t('review.win')" value="WIN" />
                  <el-option :label="t('review.loss')" value="LOSS" />
                  <el-option :label="t('review.breakeven')" value="BREAKEVEN" />
                </el-select>
                <el-select
                  v-model="filters.reviewStatus"
                  clearable
                  :placeholder="t('review.filter.status')"
                  size="small"
                  :style="{ width: '100px' }"
                >
                  <el-option :label="t('review.verdict.positive')" value="POSITIVE" />
                  <el-option :label="t('review.verdict.negative')" value="NEGATIVE" />
                  <el-option :label="t('review.verdict.pending')" value="PENDING_VERDICT" />
                  <el-option :label="t('review.unreviewed')" value="UNREVIEWED" />
                </el-select>
              </div>
              <el-table
                v-loading="recordsLoading"
                :data="filteredRecords"
                highlight-current-row
                size="small"
                class="record-table"
                :empty-text="accountId ? t('review.noRecords') : t('review.selectAccountTip')"
                @current-change="onRecordSelect"
              >
                <el-table-column :label="t('review.table.closeTime')" width="100">
                  <template #default="{ row }">{{ fmtTime(row.closeTimestamp) }}</template>
                </el-table-column>
                <el-table-column prop="name" :label="t('review.table.symbol')" min-width="70" />
                <el-table-column :label="t('review.table.direction')" width="44" align="center">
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
                  width="46"
                  align="center"
                />
                <el-table-column :label="t('review.table.profit')" width="70" align="right">
                  <template #default="{ row }">
                    <span :style="{ color: row.profit >= 0 ? '#f56c6c' : '#67c23a' }">
                      {{ row.profit }}
                    </span>
                  </template>
                </el-table-column>
                <el-table-column :label="t('review.table.status')" width="95" align="center">
                  <template #default="{ row }">
                    <el-tag :type="stateTagType(row.reviewState)" size="small">
                      {{ stateLabel(row.reviewState) }}
                    </el-tag>
                  </template>
                </el-table-column>
              </el-table>
            </el-tab-pane>
            <el-tab-pane
              :label="t('review.tab.note')"
              name="note"
              :disabled="!currentRecord"
              class="note-pane"
            >
              <div v-if="currentRecord" class="note-area">
                <div class="note-field verdict-field">
                  <p class="note-label required">{{ t("review.verdict.label") }}</p>
                  <div class="verdict-row">
                    <el-radio-group id="rdoVerdict" v-model="noteForm.verdict" size="small">
                      <el-radio-button value="POSITIVE">
                        {{ t("review.verdict.positive") }}
                      </el-radio-button>
                      <el-radio-button value="NEGATIVE">
                        {{ t("review.verdict.negative") }}
                      </el-radio-button>
                    </el-radio-group>
                    <span class="verdict-hint">{{ t("review.verdict.hint.positive") }}</span>
                    <span class="verdict-hint">{{ t("review.verdict.hint.negative") }}</span>
                  </div>
                </div>
                <div v-if="activePerspective" class="note-field grow">
                  <p class="note-label">
                    {{ t("review.perspective.comment") }}（{{ activePeriod }}）
                  </p>
                  <el-input
                    id="txtPerspectiveComment"
                    v-model="activePerspective.comment"
                    type="textarea"
                    :rows="2"
                    :placeholder="t('review.perspective.commentPlaceholder')"
                  />
                </div>
                <div class="note-field grow">
                  <p class="note-label required">{{ t("review.note.openReason") }}</p>
                  <el-input
                    id="txtOpenReason"
                    v-model="noteForm.openReason"
                    type="textarea"
                    :rows="2"
                    :placeholder="t('review.note.openReasonPlaceholder')"
                  />
                </div>
                <div class="note-field grow">
                  <p class="note-label required">{{ t("review.note.closeReason") }}</p>
                  <el-input
                    id="txtCloseReason"
                    v-model="noteForm.closeReason"
                    type="textarea"
                    :rows="2"
                    :placeholder="t('review.note.closeReasonPlaceholder')"
                  />
                </div>
                <div class="note-footer">
                  <el-select
                    v-model="noteForm.tags"
                    multiple
                    filterable
                    allow-create
                    :placeholder="t('review.note.tags')"
                    size="small"
                    class="tag-select"
                  >
                    <el-option v-for="tag in tagPresets" :key="tag" :label="tag" :value="tag" />
                  </el-select>
                  <div class="note-actions">
                    <el-tooltip
                      :content="currentNote ? '' : t('review.ai.saveFirstNote')"
                      placement="top"
                      :disabled="!!currentNote"
                    >
                      <span>
                        <el-button
                          id="btnDraftSummary"
                          size="small"
                          :disabled="!currentNote"
                          @click="openSummaryDialog"
                        >
                          {{ t("review.ai.draftSummary") }}
                        </el-button>
                      </span>
                    </el-tooltip>
                    <el-button id="btnSaveNote" size="small" type="primary" @click="saveNote">
                      {{ t("action.save") }}
                    </el-button>
                  </div>
                </div>
              </div>
            </el-tab-pane>
          </el-tabs>
        </div>

        <!-- 右侧：K线复盘区 -->
        <div class="review-panel">
          <template v-if="currentRecord">
            <div class="record-detail">
              <span>{{ currentRecord.name }}</span>
              <span>{{ dirLabel(currentRecord.direction) }} × {{ currentRecord.volume }}</span>
              <span>
                {{ fmtTime(currentRecord.openTimestamp) }} @ {{ currentRecord.openPrice }} →
                {{ fmtTime(currentRecord.closeTimestamp) }} @ {{ currentRecord.closePrice }}
              </span>
              <span>
                {{ t("review.detail.profit") }}: {{ currentRecord.profit }} （{{
                  t("review.detail.fee")
                }}: {{ currentRecord.transactionFee }}）
              </span>
            </div>
            <div class="chart-area">
              <div class="perspective-bar">
                <span
                  v-for="p in perspectives"
                  :key="p.period"
                  class="period-chip"
                  :class="{ active: p.period === activePeriod }"
                  @click="activePeriod = p.period"
                >
                  {{ p.period }}
                  <el-icon
                    v-if="perspectives.length > 1"
                    class="chip-close"
                    @click.stop="removePerspective(p.period)"
                  >
                    <Close />
                  </el-icon>
                </span>
                <el-select
                  v-model="addPeriodValue"
                  size="small"
                  :placeholder="t('review.perspective.add')"
                  :style="{ width: '120px' }"
                  @change="addPerspective"
                >
                  <el-option
                    v-for="opt in availablePeriodOptions"
                    :key="opt"
                    :label="opt"
                    :value="opt"
                  />
                </el-select>
              </div>
              <div class="chart-body">
                <ReviewChart
                  v-if="chartRecord"
                  :record="chartRecord"
                  :period="activePeriod"
                  :account-id="accountId"
                  :refresh-key="chartRefreshKey"
                />
              </div>
            </div>
          </template>
          <div v-else class="empty-tip">
            <el-empty :description="t('review.selectRecordTip')" />
          </div>
        </div>
      </div>
    </template>
    <template #popups>
      <ReviewPreference v-model:visible="preferenceVisible" @saved="onPreferenceSaved" />
      <!-- AI 起草总结 -->
      <el-dialog
        id="popDraftSummary"
        v-model="summaryVisible"
        :title="t('review.ai.summaryTitle')"
        :width="560"
      >
        <div class="summary-body">
          <div class="summary-toolbar">
            <div class="llm-selector-row">
              <span class="llm-label">{{ t("review.ai.provider") }}：</span>
              <el-select
                id="optSummaryProvider"
                v-model="summaryProvider"
                class="llm-provider"
                :disabled="summaryStreaming"
              >
                <el-option
                  v-for="p in providers"
                  :key="p.name"
                  :label="p.displayName + (p.available ? '' : `（${t('review.ai.unavailable')}）`)"
                  :value="p.name"
                  :disabled="!p.available"
                />
              </el-select>
              <span class="llm-label">{{ t("review.ai.model") }}：</span>
              <el-select
                id="optSummaryModel"
                v-model="summaryModel"
                class="llm-model"
                filterable
                allow-create
                default-first-option
                :loading="summaryModelLoading"
                :disabled="summaryStreaming"
              >
                <el-option v-for="m in summaryModels" :key="m" :label="m" :value="m" />
              </el-select>
            </div>
            <div class="summary-meta">
              <span class="llm-label">{{ t("review.period") }}：</span>
              <span>{{ activePeriod }}</span>
              <el-tag
                v-if="currentNote"
                size="small"
                :type="currentNote.summaryStatus === 'CONFIRMED' ? 'success' : 'info'"
              >
                {{ summaryStatusLabel(currentNote.summaryStatus) }}
              </el-tag>
            </div>
          </div>
          <el-alert
            v-if="summaryModelWarning"
            class="mb-2"
            type="warning"
            :closable="false"
            :title="summaryModelWarning"
          />
          <el-input
            id="txtSummaryDraft"
            v-model="summaryDraft"
            type="textarea"
            :rows="10"
            :readonly="summaryStreaming"
            :placeholder="t('review.ai.summaryPlaceholder')"
          />
        </div>
        <template #footer>
          <el-button
            id="btnStartDraft"
            type="primary"
            :loading="summaryStreaming"
            :disabled="!summaryProvider"
            @click="draftSummary"
          >
            {{ summaryStreaming ? t("review.ai.drafting") : t("review.ai.startDraft") }}
          </el-button>
          <el-button
            id="btnConfirmSummary"
            :disabled="summaryStreaming || !summaryDraft.trim()"
            @click="confirmSummary"
          >
            {{ t("review.ai.confirm") }}
          </el-button>
          <el-button @click="summaryVisible = false">{{ t("action.cancel") }}</el-button>
        </template>
      </el-dialog>
      <!-- 智能总结（策略蒸馏） -->
      <el-dialog
        id="popSmartSummary"
        v-model="distillVisible"
        :title="t('review.distill.title')"
        :width="580"
      >
        <div class="distill-body">
          <p>
            {{ t("review.distill.account") }}：<b>{{ accountId }}</b>
          </p>
          <p>
            {{ t("review.distill.total") }}：<b>{{ distillStats.total }}</b> （{{
              t("review.verdict.positive")
            }}
            {{ distillStats.positive }} / {{ t("review.verdict.negative") }}
            {{ distillStats.negative }}）
          </p>
          <div class="llm-selector-row">
            <span class="llm-label">{{ t("review.ai.provider") }}：</span>
            <el-select
              id="optDistillProvider"
              v-model="distillProvider"
              class="llm-provider"
              :disabled="distillRunning"
            >
              <el-option
                v-for="p in providers"
                :key="p.name"
                :label="p.displayName + (p.available ? '' : `（${t('review.ai.unavailable')}）`)"
                :value="p.name"
                :disabled="!p.available"
              />
            </el-select>
            <span class="llm-label">{{ t("review.ai.model") }}：</span>
            <el-select
              id="optDistillModel"
              v-model="distillModel"
              class="llm-model"
              filterable
              allow-create
              default-first-option
              :loading="distillModelLoading"
              :disabled="distillRunning"
            >
              <el-option v-for="m in distillModels" :key="m" :label="m" :value="m" />
            </el-select>
          </div>
          <el-alert
            v-if="distillModelWarning"
            class="mb-2"
            type="warning"
            :closable="false"
            :title="distillModelWarning"
          />
          <el-alert type="info" :closable="false" :title="t('review.distill.localNote')" />
          <pre v-if="distillStream" class="distill-stream">{{ distillStream }}</pre>
        </div>
        <template #footer>
          <el-button :disabled="distillRunning" @click="distillVisible = false">
            {{ t("action.cancel") }}
          </el-button>
          <el-button
            id="btnConfirmDistill"
            type="primary"
            :loading="distillRunning"
            :disabled="!distillStats.total || !distillProvider"
            @click="confirmDistill"
          >
            {{ distillRunning ? t("review.distill.generating") : t("review.distill.confirm") }}
          </el-button>
        </template>
      </el-dialog>
    </template>
  </SmartLayout>
</template>

<style scoped>
.review-body {
  display: flex;
  gap: 8px;
  height: 100%;
}

.side-panel {
  display: flex;
  flex-direction: column;
  width: 470px;
  min-width: 430px;
  overflow: hidden;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
}

.side-panel :deep(.el-table .cell) {
  padding: 0 6px;
}

.side-tabs {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
}

.side-tabs :deep(.el-tabs__header) {
  padding: 0 8px;
  margin-bottom: 0;
}

.side-tabs :deep(.el-tabs__content) {
  flex: 1;
  min-height: 0;
}

.records-pane,
.note-pane {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.filter-bar {
  display: flex;
  gap: 8px;
  padding: 8px;
  border-bottom: 1px solid var(--el-border-color);
}

.record-table {
  flex: 1;
}

.review-panel {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
  overflow: hidden;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
}

.record-detail {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  padding: 8px 12px;
  font-size: 13px;
  border-bottom: 1px solid var(--el-border-color);
}

.chart-area {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 320px;
}

.perspective-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  padding: 6px 8px;
  border-bottom: 1px solid var(--el-border-color);
}

.period-chip {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  padding: 2px 10px;
  font-size: 12px;
  cursor: pointer;
  user-select: none;
  border: 1px solid var(--el-border-color);
  border-radius: 12px;
}

.period-chip.active {
  color: #fff;
  background: var(--el-color-primary);
  border-color: var(--el-color-primary);
}

.chip-close {
  font-size: 12px;
  border-radius: 50%;
}

.chip-close:hover {
  background: rgb(255 255 255 / 30%);
}

.chart-body {
  flex: 1;
  min-height: 0;
}

.note-area {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
  padding: 8px 12px;
  overflow-y: auto;
}

.note-field {
  margin-bottom: 6px;
}

.note-field.grow {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 72px;
}

.note-field.grow :deep(.el-textarea) {
  flex: 1;
  min-height: 0;
}

.note-field.grow :deep(.el-textarea__inner) {
  height: 100%;
  resize: none;
}

.note-label {
  margin-bottom: 4px;
  font-size: 13px;
  font-weight: 600;
}

.note-label.required::before {
  margin-right: 2px;
  color: var(--el-color-danger);
  content: "*";
}

.note-footer {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
}

.verdict-row {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  align-items: center;
}

.verdict-row :deep(.el-radio-group) {
  flex-shrink: 0;
}

.verdict-hint {
  flex-basis: 100%;
  font-size: 12px;
  line-height: 1.5;
  color: var(--el-text-color-secondary);
}

.tag-select {
  flex: 1;
}

.note-actions {
  display: flex;
  gap: 8px;
}

.empty-tip {
  display: flex;
  flex: 1;
  align-items: center;
  justify-content: center;
}

.distill-body p {
  margin-bottom: 8px;
  font-size: 13px;
}

.distill-stream {
  max-height: 240px;
  padding: 8px;
  margin-top: 8px;
  overflow-y: auto;
  font-size: 12px;
  word-break: break-all;
  white-space: pre-wrap;
  background: var(--el-fill-color-light);
  border-radius: 4px;
}

.summary-body {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.summary-toolbar {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

/* 平台 + 模型同行显示：平台框定宽，模型框占满剩余宽度 */
.llm-selector-row {
  display: flex;
  gap: 8px;
  align-items: center;
  white-space: nowrap;
}

.llm-label {
  flex-shrink: 0;
  font-size: 14px;
  color: var(--el-text-color-regular);
}

.llm-provider {
  flex-shrink: 0;
  width: 130px;
  margin-right: 10px;
}

.llm-model {
  flex: 1;
  min-width: 0;
}

.summary-meta {
  display: flex;
  gap: 8px;
  align-items: center;
  font-size: 14px;
  color: var(--el-text-color-regular);
}
</style>

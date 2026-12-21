<script setup lang="ts">
import rlApi from "@/api/rl";
import ContractSelection from "@/components/ContractSelection/index.vue";
import { message } from "@/utils/message";
import { hyperPrecisionOf } from "@/views/rl/training/hyperParams";
import { InfoFilled } from "@element-plus/icons-vue";
import type { FormInstance, FormRules } from "element-plus";
import type { ContractSimpleInfo } from "types/northstar";
import type { RLHyperParams, RLModelVO, RLStrategyVO } from "types/rl";
import { computed, ref, watch } from "vue";
import { useI18n } from "vue-i18n";

const props = defineProps({
  visible: {
    type: Boolean,
    default: false
  }
});

const emit = defineEmits(["update:visible", "saved"]);

const { t } = useI18n();
const ruleFormRef = ref<FormInstance>();
const formVisible = ref(false);
const submitting = ref(false);
const strategies = ref<RLStrategyVO[]>([]);
const models = ref<RLModelVO[]>([]);
const activeTab = ref("task");

// RL 训练合约与策略探索一致：PLAYBACK 渠道（回放网关订阅的指数合约，规避具体合约到期问题）
const RL_CONTRACT_CHANNEL = "PLAYBACK";

type RLTaskForm = {
  strategyClass: string;
  modelId: string;
  baseVersion: number;
  /** 是否继承基准版本权重：仅 baseVersion > 0 时展示与生效 */
  inheritWeights: boolean;
  contracts: ContractSimpleInfo[];
  trainStartDate: string;
  validationStartDate: string;
  totalRounds: number;
  episodesPerRound: number;
  /** 沙箱每局初始资金 */
  initBalance: number;
  /** 决策点超时强触发 bar 数 */
  maxHoldingBars: number;
  /** 权益击穿阈值（相对初始资金的最大回撤比例，(0,1)） */
  ruinThreshold: number;
  /** 单局最长天数（采样预算；从 episode 起点所在交易日算起） */
  maxEpisodeDays: number;
  /** 默认开仓数量（沙箱模组默认下单量） */
  defaultVolume: number;
  /** 超参数值表：字段清单由所选模型的 hyperParamFields 决定 */
  hyperParams: RLHyperParams;
  testStartDate: string;
  optimizationObjective: string;
  maxAcceptableDrawdown?: number;
  minEvalTrades?: number;
  maxFeeToProfitRatio?: number;
  experimentNote: string;
};

const defaultForm = (): RLTaskForm => ({
  strategyClass: "",
  modelId: "",
  baseVersion: 0,
  inheritWeights: true,
  contracts: [],
  trainStartDate: "",
  validationStartDate: "",
  totalRounds: 30,
  episodesPerRound: 20,
  initBalance: 100000,
  maxHoldingBars: 240,
  ruinThreshold: 0.5,
  maxEpisodeDays: 300,
  defaultVolume: 1,
  hyperParams: {},
  testStartDate: "",
  optimizationObjective: "RETURN",
  maxAcceptableDrawdown: 20,
  minEvalTrades: 100,
  maxFeeToProfitRatio: 0.3,
  experimentNote: ""
});

const form = ref<RLTaskForm>(defaultForm());

const filteredModels = computed(() =>
  models.value.filter(item => item.strategyClass === form.value.strategyClass)
);

const selectedModel = computed<RLModelVO | undefined>(() =>
  filteredModels.value.find(item => item.modelId === form.value.modelId)
);

const noModelForStrategy = computed(
  () => !!form.value.strategyClass && filteredModels.value.length === 0
);

const versionOptions = computed(() => {
  const options = [{ value: 0, label: t("rl.field.fromScratch") }];
  (selectedModel.value?.versionDetails || []).forEach(v => {
    options.push({ value: v.version, label: `v${v.version}` });
  });
  return options;
});

// 超参数字段清单：来自所选模型的 Hyperparameter 定义，按 order 排序
const hyperParamFields = computed(() =>
  [...(selectedModel.value?.hyperParamFields || [])].sort((a, b) => (a.order ?? 0) - (b.order ?? 0))
);

// 基准版本决定超参数预填值：0（从零训练）取字段默认值，否则取该版本 metadata 保存的取值
const applyHyperParamDefaults = () => {
  const model = selectedModel.value;
  if (!model) {
    form.value.hyperParams = {};
    return;
  }
  if (form.value.baseVersion === 0) {
    form.value.hyperParams = Object.fromEntries(
      (model.hyperParamFields || []).map(f => [f.name, Number(f.value ?? 0)])
    );
    return;
  }
  const versionMeta = model.versionDetails.find(v => v.version === form.value.baseVersion);
  form.value.hyperParams = { ...(versionMeta?.hyperParams ?? {}) };
};

const handleStrategyChange = () => {
  // 模型与策略强绑定，切换策略时重置模型与基准版本
  form.value.modelId = "";
  form.value.baseVersion = 0;
  form.value.inheritWeights = true;
  form.value.hyperParams = {};
  if (filteredModels.value.length === 1) {
    form.value.modelId = filteredModels.value[0].modelId;
    handleModelChange();
  }
};

const handleModelChange = () => {
  form.value.baseVersion = selectedModel.value?.latestVersion ?? 0;
  applyHyperParamDefaults();
};

const dateFields = ["trainStartDate", "validationStartDate", "testStartDate"] as const;

// 任一日期变化后，交叉刷新其余日期字段的顺序校验提示（由 picker 的 change 事件触发，禁止在 validator 内调用，否则相互触发导致栈溢出）
const revalidateDates = (changedField: string) => {
  dateFields
    .filter(field => field !== changedField)
    .forEach(field => ruleFormRef.value?.validateField(field, () => {}));
};

const makeDateValidator =
  (fieldLabel: string, required = true) =>
  (_rule: any, value: string, callback: any) => {
    if (!value) {
      if (required) {
        callback(new Error(t("message.fieldIsRequired", { field: fieldLabel })));
      } else {
        callback();
      }
      return;
    }
    const { trainStartDate, validationStartDate, testStartDate } = form.value;
    if (
      (trainStartDate && validationStartDate && !(trainStartDate < validationStartDate)) ||
      (validationStartDate && testStartDate && !(validationStartDate < testStartDate))
    ) {
      callback(new Error(t("rl.dateOrderInvalid")));
      return;
    }
    callback();
  };

const rules: FormRules = {
  strategyClass: [
    {
      required: true,
      message: t("message.fieldIsRequired", { field: t("rl.field.strategy") }),
      trigger: "change"
    }
  ],
  modelId: [
    {
      required: true,
      message: t("message.fieldIsRequired", { field: t("rl.field.model") }),
      trigger: "change"
    }
  ],
  contracts: [
    {
      required: true,
      type: "array",
      min: 1,
      message: t("message.fieldIsRequired", { field: t("rl.field.contracts") }),
      trigger: "change"
    }
  ],
  trainStartDate: [
    {
      required: true,
      trigger: "change",
      validator: makeDateValidator(t("rl.field.trainStart"))
    }
  ],
  validationStartDate: [
    {
      required: true,
      trigger: "change",
      validator: makeDateValidator(t("rl.field.validationStart"))
    }
  ],
  testStartDate: [
    {
      trigger: "change",
      validator: makeDateValidator(t("rl.field.testStart"), false)
    }
  ]
};

const closeDialog = () => {
  formVisible.value = false;
};

const submitForm = async (formEl: FormInstance | undefined) => {
  if (!formEl) return;
  await formEl.validate(valid => {
    if (!valid) return;
    submitting.value = true;
    rlApi
      .createTask({
        strategyClass: form.value.strategyClass,
        modelId: form.value.modelId,
        baseVersion: form.value.baseVersion,
        // baseVersion = 0 时不可携带 inheritWeights（后端会因"继承权重但无基准版本"拒绝），缺省由后端兜底
        ...(form.value.baseVersion > 0 ? { inheritWeights: form.value.inheritWeights } : {}),
        contracts: form.value.contracts.map(item => item.unifiedSymbol),
        trainStartDate: form.value.trainStartDate,
        validationStartDate: form.value.validationStartDate,
        totalRounds: form.value.totalRounds,
        episodesPerRound: form.value.episodesPerRound,
        initBalance: form.value.initBalance,
        maxHoldingBars: form.value.maxHoldingBars,
        ruinThreshold: form.value.ruinThreshold,
        maxEpisodeDays: form.value.maxEpisodeDays,
        defaultVolume: form.value.defaultVolume,
        hyperParams: form.value.hyperParams,
        ...(form.value.testStartDate ? { testStartDate: form.value.testStartDate } : {}),
        optimizationObjective: form.value.optimizationObjective,
        maxAcceptableDrawdown: form.value.maxAcceptableDrawdown,
        minEvalTrades: form.value.minEvalTrades,
        maxFeeToProfitRatio: form.value.maxFeeToProfitRatio,
        experimentNote: form.value.experimentNote
      })
      .then(() => {
        message(t("rl.createSuccess"), { type: "success" });
        emit("saved");
        closeDialog();
      })
      .catch(() => {
        // 创建失败（校验/数据加载/落盘等）：错误消息已由 http 拦截器弹出，弹窗保持打开便于修正后重试
      })
      .finally(() => {
        submitting.value = false;
      });
  });
};

watch(
  () => formVisible.value,
  val => {
    emit("update:visible", val);
  }
);

watch(
  () => props.visible,
  val => {
    formVisible.value = val;
    if (val) {
      form.value = defaultForm();
      rlApi.findRLStrategies().then((data: RLStrategyVO[]) => {
        strategies.value = data;
      });
      rlApi.findModels().then((data: RLModelVO[]) => {
        models.value = data;
      });
    } else {
      activeTab.value = "task";
    }
  }
);
</script>

<template>
  <el-dialog
    v-model="formVisible"
    :title="t('rl.title.createTask')"
    :width="900"
    draggable
    :before-close="closeDialog"
  >
    <el-form ref="ruleFormRef" :model="form" :rules="rules" label-width="200px">
      <el-tabs v-model="activeTab">
        <el-tab-pane :label="t('rl.tab.task')" class="mt-4" name="task">
          <el-row :gutter="16">
            <el-col :span="12">
              <el-form-item :label="t('rl.field.strategy')" prop="strategyClass">
                <el-select
                  id="optRLStrategy"
                  v-model="form.strategyClass"
                  class="w-full"
                  @change="handleStrategyChange"
                >
                  <el-option
                    v-for="item in strategies"
                    :key="item.className"
                    :label="item.name"
                    :value="item.className"
                  />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item :label="t('rl.field.model')" prop="modelId">
                <el-select
                  id="optRLModel"
                  v-model="form.modelId"
                  class="w-full"
                  :disabled="!form.strategyClass || noModelForStrategy"
                  @change="handleModelChange"
                >
                  <el-option
                    v-for="item in filteredModels"
                    :key="item.modelId"
                    :label="item.name"
                    :value="item.modelId"
                  />
                </el-select>
                <div v-if="selectedModel" class="text-xs leading-5 text-gray-400">
                  <template v-if="selectedModel.network">
                    {{ selectedModel.algo }} · MLP[{{ selectedModel.network.hidden.join(", ") }}]
                  </template>
                  <template v-else>{{ selectedModel.algo }}</template>
                </div>
                <div
                  v-if="noModelForStrategy"
                  class="text-xs leading-5"
                  style="color: var(--el-color-warning)"
                >
                  {{ t("rl.noModelForStrategy") }}
                </div>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item :label="t('rl.field.baseVersion')" prop="baseVersion">
                <el-select
                  id="optRLBaseVersion"
                  v-model="form.baseVersion"
                  class="w-full"
                  :disabled="!form.modelId"
                  @change="applyHyperParamDefaults"
                >
                  <el-option
                    v-for="item in versionOptions"
                    :key="item.value"
                    :label="item.label"
                    :value="item.value"
                  />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col v-if="form.baseVersion > 0" :span="12">
              <el-form-item>
                <template #label>
                  <span :title="t('rl.field.inheritWeightsHint')">
                    {{ t("rl.field.inheritWeights") }}
                    <el-icon class="label-hint-icon"><InfoFilled /></el-icon>
                  </span>
                </template>
                <el-switch
                  id="swRLInheritWeights"
                  v-model="form.inheritWeights"
                  :active-text="t('rl.field.inheritWeightsOn')"
                  :inactive-text="t('rl.field.inheritWeightsOff')"
                />
              </el-form-item>
            </el-col>
            <el-col :span="24">
              <el-divider content-position="left" class="mb-10">
                {{ t("rl.group.training") }}
              </el-divider>
            </el-col>
            <el-col :span="12">
              <el-form-item :label="t('rl.field.trainStart')" prop="trainStartDate">
                <el-date-picker
                  id="txtRLTrainStart"
                  v-model="form.trainStartDate"
                  type="date"
                  value-format="YYYY-MM-DD"
                  class="w-full"
                  @change="revalidateDates('trainStartDate')"
                />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item :label="t('rl.field.validationStart')" prop="validationStartDate">
                <el-date-picker
                  id="txtRLValidationStart"
                  v-model="form.validationStartDate"
                  type="date"
                  value-format="YYYY-MM-DD"
                  class="w-full"
                  @change="revalidateDates('validationStartDate')"
                />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item :label="t('rl.field.totalRounds')" prop="totalRounds">
                <el-input-number
                  id="txtRLTotalRounds"
                  v-model="form.totalRounds"
                  :min="1"
                  :precision="0"
                />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item :label="t('rl.field.episodesPerRound')" prop="episodesPerRound">
                <el-input-number
                  id="txtRLEpisodesPerRound"
                  v-model="form.episodesPerRound"
                  :min="1"
                  :precision="0"
                />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item :label="t('rl.field.contracts')" prop="contracts">
                <ContractSelection
                  id="optRLContracts"
                  v-model="form.contracts"
                  class="w-full"
                  :channel-type="RL_CONTRACT_CHANNEL"
                  multiple
                />
              </el-form-item>
            </el-col>
          </el-row>
        </el-tab-pane>
        <el-tab-pane :label="t('rl.tab.sandbox')" class="mt-4" name="sandbox">
          <el-row :gutter="16">
            <el-col :span="11">
              <el-form-item :label="t('rl.field.initBalance')" prop="initBalance">
                <el-input-number
                  id="txtRLInitBalance"
                  v-model="form.initBalance"
                  :min="1"
                  :step="10000"
                  :precision="0"
                  class="w-full"
                />
              </el-form-item>
            </el-col>
            <el-col :span="13">
              <el-form-item
                :label="t('rl.field.maxHoldingBars')"
                label-width="200px"
                prop="maxHoldingBars"
              >
                <el-input-number
                  id="txtRLMaxHoldingBars"
                  v-model="form.maxHoldingBars"
                  :min="1"
                  :precision="0"
                  class="w-full"
                />
              </el-form-item>
            </el-col>
            <el-col :span="11">
              <el-form-item :label="t('rl.field.ruinThreshold')" prop="ruinThreshold">
                <el-input-number
                  id="txtRLRuinThreshold"
                  v-model="form.ruinThreshold"
                  :min="0.01"
                  :max="0.99"
                  :step="0.05"
                  :precision="2"
                  class="w-full"
                />
              </el-form-item>
            </el-col>
            <el-col :span="13">
              <el-form-item
                :label="t('rl.field.maxEpisodeDays')"
                label-width="200px"
                prop="maxEpisodeDays"
              >
                <el-input-number
                  id="txtRLMaxEpisodeDays"
                  v-model="form.maxEpisodeDays"
                  :min="1"
                  :step="10"
                  :precision="0"
                  class="w-full"
                />
              </el-form-item>
            </el-col>
            <el-col :span="11">
              <el-form-item :label="t('rl.field.defaultVolume')" prop="defaultVolume">
                <div class="flex w-full items-center">
                  <el-input-number
                    id="txtRLDefaultVolume"
                    v-model="form.defaultVolume"
                    class="flex-1"
                  />
                  <span class="ml-3 shrink-0">{{ t("module.unit.tradeUnit") }}</span>
                </div>
              </el-form-item>
            </el-col>
          </el-row>
        </el-tab-pane>
        <el-tab-pane :label="t('rl.tab.objective')" class="mt-4" name="objective">
          <el-alert
            class="mb-4"
            type="info"
            :closable="false"
            :title="t('rl.contract.title')"
            :description="t('rl.contract.description')"
          />
          <el-row :gutter="16">
            <el-col :span="12">
              <el-form-item :label="t('rl.field.optimizationObjective')">
                <el-select v-model="form.optimizationObjective" class="w-full">
                  <el-option value="RETURN" :label="t('rl.objective.RETURN')" />
                  <el-option value="STABILITY" :label="t('rl.objective.STABILITY')" />
                  <el-option value="DRAWDOWN" :label="t('rl.objective.DRAWDOWN')" />
                  <el-option
                    value="SAMPLE_EFFICIENCY"
                    :label="t('rl.objective.SAMPLE_EFFICIENCY')"
                  />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item :label="t('rl.field.testStart')" prop="testStartDate">
                <el-date-picker
                  v-model="form.testStartDate"
                  type="date"
                  value-format="YYYY-MM-DD"
                  class="w-full"
                  :placeholder="t('rl.field.testStartHint')"
                  @change="revalidateDates('testStartDate')"
                />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item :label="t('rl.field.maxAcceptableDrawdown')">
                <el-input-number
                  v-model="form.maxAcceptableDrawdown"
                  :min="0.1"
                  :max="100"
                  class="w-full"
                />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item :label="t('rl.field.minEvalTrades')">
                <el-input-number
                  v-model="form.minEvalTrades"
                  :min="1"
                  :precision="0"
                  class="w-full"
                />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item :label="t('rl.field.maxFeeToProfitRatio')">
                <el-input-number
                  v-model="form.maxFeeToProfitRatio"
                  :min="0"
                  :step="0.05"
                  class="w-full"
                />
              </el-form-item>
            </el-col>
            <el-col :span="24">
              <el-form-item :label="t('rl.field.experimentNote')">
                <el-input
                  v-model="form.experimentNote"
                  type="textarea"
                  :rows="2"
                  :placeholder="t('rl.field.experimentNotePlaceholder')"
                  maxlength="500"
                  show-word-limit
                />
              </el-form-item>
            </el-col>
          </el-row>
        </el-tab-pane>
        <el-tab-pane
          v-if="hyperParamFields.length"
          class="mt-4"
          :label="t('rl.tab.hyper')"
          name="hyper"
        >
          <el-row :gutter="16">
            <el-col v-for="item in hyperParamFields" :key="item.name" :span="12">
              <el-form-item label-width="200px" :prop="`hyperParams.${item.name}`">
                <template #label>
                  <span :title="item.description || undefined">
                    {{ item.label }}
                    <el-icon v-if="item.description" class="label-hint-icon">
                      <InfoFilled />
                    </el-icon>
                  </span>
                </template>
                <el-input-number
                  v-model="form.hyperParams[item.name]"
                  :min="item.min"
                  :max="item.max"
                  :precision="hyperPrecisionOf(item.type, form.hyperParams[item.name])"
                  :step="item.type === 'INTEGER' ? 1 : 0.0001"
                />
              </el-form-item>
            </el-col>
          </el-row>
        </el-tab-pane>
      </el-tabs>
    </el-form>
    <template #footer>
      <el-button @click="closeDialog">{{ t("action.cancel") }}</el-button>
      <el-button
        id="btnSubmitRLTask"
        type="primary"
        :loading="submitting"
        @click="submitForm(ruleFormRef)"
      >
        {{ t("action.confirm") }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped lang="scss">
// 中英 label 均不允许换行
:deep(.el-form-item__label) {
  white-space: nowrap;
}

// label 上悬停提示的问号图标
.label-hint-icon {
  font-size: 13px;
  color: var(--el-text-color-secondary);
  vertical-align: -1px;
}
</style>

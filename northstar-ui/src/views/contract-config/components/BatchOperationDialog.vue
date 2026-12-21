<script setup lang="ts">
import type { CommissionType, ContractConfig, ContractConfigDTO } from "types/contract-config";
import { computed, PropType, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import { useContractConfigStoreHook } from "@/store/modules/contractConfig";
import { TrendCharts, Money } from "@element-plus/icons-vue";
import CommissionSetting from "./CommissionSetting.vue";
import LeverageSetting from "./LeverageSetting.vue";

const { t } = useI18n();
const configStore = useContractConfigStoreHook();

const props = defineProps({
  visible: {
    type: Boolean,
    default: false
  },
  type: {
    type: String as PropType<"leverage" | "commission" | null>,
    default: null
  },
  contracts: {
    type: Array as PropType<ContractConfig[]>,
    default: () => []
  }
});

const emit = defineEmits(["update:visible", "completed"]);

// 弹窗可见性
const dialogVisible = computed({
  get: () => props.visible,
  set: val => emit("update:visible", val)
});

// 当前步骤
const currentStep = ref(1);
const totalSteps = 3;

// 表单状态
const useCustomLeverage = ref(true);
const marginRatio = ref(0.1);
const leverage = ref(10);

const useCustomCommission = ref(true);
const commissionType = ref<CommissionType>("FIXED");
const commissionFee = ref(0);
const commissionRate = ref(0.0001);

// 应用状态
const applying = ref(false);

// 批量操作类型配置
const typeConfig = computed(() => {
  switch (props.type) {
    case "leverage":
      return {
        title: t("contractConfig.batchSetLeverage"),
        icon: TrendCharts,
        color: "#409eff"
      };
    case "commission":
      return {
        title: t("contractConfig.batchSetCommission"),
        icon: Money,
        color: "#67c23a"
      };

    default:
      return {
        title: "",
        icon: null,
        color: ""
      };
  }
});

// 步骤1：预览已选合约
const selectedContractsPreview = computed(() => {
  return props.contracts.map(c => ({
    contractId: c.contractId,
    symbol: c.symbol,
    name: c.name || c.symbol,
    exchange: c.exchange,
    hasCustomConfig: !!c.customConfig
  }));
});

// 步骤2：配置预览
const configPreview = computed(() => {
  const items: { label: string; value: string }[] = [];

  if (props.type === "leverage" && useCustomLeverage.value && marginRatio.value) {
    items.push({
      label: t("contractConfig.leverage"),
      value: `${(marginRatio.value * 100).toFixed(0)}% (${leverage.value}x)`
    });
  }

  if (props.type === "commission" && useCustomCommission.value) {
    if (commissionType.value === "FIXED") {
      items.push({
        label: t("contractConfig.commission"),
        value: `${commissionFee.value ?? 0}元/手`
      });
    } else {
      items.push({
        label: t("contractConfig.commission"),
        value: `${((commissionRate.value ?? 0) * 10000).toFixed(2)}‱`
      });
    }
  }

  return items;
});

// 是否可以进入下一步
const canProceed = computed(() => {
  if (props.type === "leverage") {
    return useCustomLeverage.value && (marginRatio.value ?? 0) > 0;
  }
  if (props.type === "commission") {
    if (!useCustomCommission.value) return false;
    if (commissionType.value === "FIXED") {
      return (commissionFee.value ?? 0) >= 0;
    }
    return (commissionRate.value ?? 0) >= 0;
  }

  return false;
});

// 下一步
const handleNext = () => {
  if (currentStep.value < totalSteps) {
    currentStep.value++;
  } else {
    handleApply();
  }
};

// 上一步
const handlePrev = () => {
  if (currentStep.value > 1) {
    currentStep.value--;
  }
};

// 关闭弹窗
const handleClose = () => {
  dialogVisible.value = false;
};

// 构建批量保存的数据
const buildBatchData = (): ContractConfigDTO[] => {
  return props.contracts.map(c => {
    if (props.type === "leverage") {
      return {
        contractId: c.contractId,
        marginRatio: marginRatio.value,
        leverage: leverage.value
      };
    }

    if (props.type === "commission") {
      return {
        contractId: c.contractId,
        commissionType: commissionType.value,
        commissionFee: commissionFee.value,
        commissionRate: commissionRate.value
      };
    }

    return { contractId: c.contractId };
  });
};

// 应用批量设置
const handleApply = async () => {
  applying.value = true;
  try {
    const batchData = buildBatchData();
    await configStore.saveBatch(batchData);
    dialogVisible.value = false;
    emit("completed");
  } catch (error) {
    // 错误已在store中处理
  } finally {
    applying.value = false;
  }
};

// 监听弹窗打开，重置状态
watch(
  () => props.visible,
  val => {
    if (val) {
      currentStep.value = 1;
      // 重置表单数据
      useCustomLeverage.value = true;
      marginRatio.value = 0.1;
      leverage.value = 10;
      useCustomCommission.value = true;
      commissionType.value = "FIXED";
      commissionFee.value = 0;
      commissionRate.value = 0.0001;
      applying.value = false;
    }
  }
);

// 监听类型变化，重置步骤
watch(
  () => props.type,
  () => {
    currentStep.value = 1;
  }
);
</script>

<template>
  <el-dialog
    id="dialogBatchOperation"
    v-model="dialogVisible"
    :title="typeConfig.title"
    width="700px"
    destroy-on-close
    :close-on-click-modal="false"
  >
    <!-- 步骤条 -->
    <el-steps id="stepsBatch" :active="currentStep" finish-status="success" class="batch-steps">
      <el-step :title="t('contractConfig.selectConfirm')" />
      <el-step :title="t('contractConfig.configSettings')" />
      <el-step :title="t('contractConfig.previewApply')" />
    </el-steps>

    <!-- 步骤1：已选合约列表 -->
    <div v-if="currentStep === 1" id="step1Select" class="step-content">
      <div class="step-header">
        <el-alert
          :title="t('contractConfig.selectedContractsCount', { count: contracts.length })"
          type="info"
          :closable="false"
        />
      </div>

      <el-table
        id="tblSelectedContracts"
        :data="selectedContractsPreview"
        size="small"
        border
        height="350"
      >
        <el-table-column type="index" width="50" align="center" />
        <el-table-column
          :label="t('contractConfig.symbol')"
          prop="symbol"
          width="120"
          align="center"
        />
        <el-table-column :label="t('contractConfig.name')" prop="name" align="center">
          <template #default="{ row }">
            {{ row.name || row.symbol }}
          </template>
        </el-table-column>
        <el-table-column
          :label="t('contractConfig.exchange')"
          prop="exchange"
          width="100"
          align="center"
        >
          <template #default="{ row }">
            <el-tag size="small">{{ row.exchange }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('contractConfig.status')" width="100" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.hasCustomConfig" type="success" size="small">
              {{ t("contractConfig.custom") }}
            </el-tag>
            <el-tag v-else type="info" size="small">
              {{ t("contractConfig.default") }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 步骤2：配置设置 -->
    <div v-if="currentStep === 2" id="step2Config" class="step-content">
      <!-- 杠杆设置 -->
      <template v-if="type === 'leverage'">
        <LeverageSetting
          v-model:use-custom="useCustomLeverage"
          v-model:margin-ratio="marginRatio"
          v-model:leverage="leverage"
          :default-margin-ratio="0.12"
        />
      </template>

      <!-- 手续费设置 -->
      <template v-if="type === 'commission'">
        <CommissionSetting
          v-model:use-custom="useCustomCommission"
          v-model:commission-type="commissionType"
          v-model:commission-fee="commissionFee"
          v-model:commission-rate="commissionRate"
          :default-commission-fee="3"
          :default-commission-rate="0.0001"
        />
      </template>
    </div>

    <!-- 步骤3：预览确认 -->
    <div v-if="currentStep === 3" id="step3Preview" class="step-content">
      <el-alert type="warning" :closable="false" class="preview-alert">
        <template #title>
          {{ t("contractConfig.willApplyBatchConfig", { count: contracts.length }) }}
        </template>
      </el-alert>

      <div class="preview-section">
        <h4 class="preview-title">{{ t("contractConfig.configChanges") }}</h4>
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item
            v-for="(item, index) in configPreview"
            :key="index"
            :label="item.label"
          >
            <span class="highlight-value">{{ item.value }}</span>
          </el-descriptions-item>
        </el-descriptions>
      </div>

      <div class="preview-section">
        <h4 class="preview-title">{{ t("contractConfig.affectedContracts") }}</h4>
        <div class="contracts-tags">
          <el-tag
            v-for="c in contracts.slice(0, 20)"
            :key="c.contractId"
            size="small"
            class="contract-tag"
          >
            {{ c.symbol }}
          </el-tag>
          <el-tag v-if="contracts.length > 20" size="small" type="info">
            {{ t("contractConfig.andMore", { count: contracts.length - 20 }) }}
          </el-tag>
        </div>
      </div>
    </div>

    <template #footer>
      <div class="dialog-footer">
        <el-button v-if="currentStep > 1" id="btnPrevStep" @click="handlePrev">
          {{ t("action.prev") }}
        </el-button>
        <el-button id="btnCancelBatch" @click="handleClose">{{ t("action.cancel") }}</el-button>
        <el-button
          v-if="currentStep < totalSteps"
          id="btnNextStep"
          type="primary"
          :disabled="currentStep === 2 && !canProceed"
          @click="handleNext"
        >
          {{ t("action.next") }}
        </el-button>
        <el-button
          v-else
          id="btnConfirmApply"
          type="primary"
          :loading="applying"
          @click="handleApply"
        >
          {{ t("action.confirmApply") }}
        </el-button>
      </div>
    </template>
  </el-dialog>
</template>

<style scoped lang="scss">
.batch-steps {
  margin-bottom: 24px;
}

.step-content {
  min-height: 400px;
}

.step-header {
  margin-bottom: 16px;
}

.preview-alert {
  margin-bottom: 16px;
}

.preview-section {
  margin-bottom: 20px;

  .preview-title {
    margin: 0 0 12px;
    font-size: 14px;
    font-weight: 500;
    color: var(--el-text-color-primary);
  }
}

.highlight-value {
  font-weight: 500;
  color: var(--el-color-primary);
}

.contracts-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  max-height: 150px;
  padding: 12px;
  overflow-y: auto;
  background: var(--el-fill-color-light);
  border-radius: 4px;

  .contract-tag {
    margin: 0;
  }
}

.dialog-footer {
  display: flex;
  gap: 12px;
  justify-content: flex-end;
}
</style>

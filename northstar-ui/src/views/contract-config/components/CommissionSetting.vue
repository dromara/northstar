<script setup lang="ts">
import type { CommissionType } from "types/contract-config";
import { computed } from "vue";
import { useI18n } from "vue-i18n";

const { t } = useI18n();

const props = defineProps({
  useCustom: {
    type: Boolean,
    default: false
  },
  commissionType: {
    type: String as () => CommissionType | undefined,
    default: undefined
  },
  commissionFee: {
    type: Number,
    default: undefined
  },
  commissionRate: {
    type: Number,
    default: undefined
  },
  disabled: {
    type: Boolean,
    default: false
  },
  defaultCommissionFee: {
    type: Number,
    default: 3.0
  },
  defaultCommissionRate: {
    type: Number,
    default: 0.0001
  },
  defaultCommissionType: {
    type: String as () => CommissionType | undefined,
    default: undefined
  }
});

const emit = defineEmits([
  "update:useCustom",
  "update:commissionType",
  "update:commissionFee",
  "update:commissionRate"
]);

// 是否使用自定义手续费
const useCustomCommission = computed({
  get: () => props.useCustom,
  set: val => {
    emit("update:useCustom", val);
    if (!val) {
      emit("update:commissionType", undefined);
      emit("update:commissionFee", undefined);
      emit("update:commissionRate", undefined);
    } else {
      emit("update:commissionType", "FIXED");
      emit("update:commissionFee", props.defaultCommissionFee);
      emit("update:commissionRate", props.defaultCommissionRate);
    }
  }
});

// 手续费类型选项
const commissionTypeOptions = [
  { label: t("contractConfig.fixedFee"), value: "FIXED" },
  { label: t("contractConfig.rateFee"), value: "RATE" }
];

// 当前手续费类型
const commissionTypeValue = computed<CommissionType | undefined>({
  get: () => props.commissionType,
  set: val => emit("update:commissionType", val)
});

// 手续费率百分比显示
const commissionRatePercent = computed({
  get: () => (props.commissionRate || 0) * 10000,
  set: val => emit("update:commissionRate", val / 10000)
});

// 固定手续费值
const commissionFeeValue = computed({
  get: () => props.commissionFee,
  set: val => emit("update:commissionFee", val)
});
</script>

<template>
  <div id="commissionSetting" class="commission-setting">
    <div class="setting-header">
      <el-checkbox
        id="chkUseCustomCommission"
        v-model="useCustomCommission"
        data-cy="chkUseCustomCommission"
        :disabled="disabled"
        size="large"
      >
        <span class="checkbox-label">{{ t("contractConfig.useCustomCommission") }}</span>
      </el-checkbox>
    </div>

    <div v-if="!useCustomCommission" id="defaultCommissionInfo" class="default-info">
      <el-alert type="info" :closable="false">
        <template #title>
          <div class="default-content">
            <span class="label">{{ t("contractConfig.currentDefault") }}:</span>
            <span v-if="defaultCommissionType === 'FIXED'" class="value">
              {{ defaultCommissionFee }} {{ t("contractConfig.yuanPerHand") }}
            </span>
            <span v-else-if="defaultCommissionType === 'RATE'" class="value">
              {{ (defaultCommissionRate * 10000).toFixed(0) }} ‱
            </span>
            <span v-else class="value">
              {{ defaultCommissionFee }} {{ t("contractConfig.yuanPerHand") }}
            </span>
          </div>
        </template>
      </el-alert>
    </div>

    <div v-else id="customCommissionPanel" class="custom-setting">
      <!-- 手续费类型选择 -->
      <div class="setting-section">
        <div class="section-label">{{ t("contractConfig.commissionType") }}</div>
        <el-radio-group
          id="rgCommissionType"
          v-model="commissionTypeValue"
          size="large"
          :disabled="disabled"
        >
          <el-radio-button v-for="opt in commissionTypeOptions" :key="opt.value" :value="opt.value">
            {{ opt.label }}
          </el-radio-button>
        </el-radio-group>
      </div>

      <!-- 手续费数值设置 -->
      <div class="setting-section">
        <div class="section-label">
          {{
            commissionTypeValue === "FIXED"
              ? t("contractConfig.openFee")
              : t("contractConfig.openRate")
          }}
        </div>

        <!-- 固定费用 -->
        <div v-if="commissionTypeValue === 'FIXED'" id="fixedFeeInput" class="input-row">
          <el-input-number
            id="numCommissionFee"
            v-model="commissionFeeValue"
            :min="0"
            :step="0.01"
            :precision="2"
            :disabled="disabled"
            controls-position="right"
            class="fee-input"
          />
          <span class="unit"> {{ t("contractConfig.yuanPerHand") }}</span>
        </div>

        <!-- 比例费用 -->
        <div v-if="commissionTypeValue === 'RATE'" id="rateFeeInput" class="input-row">
          <el-input-number
            id="numCommissionRate"
            v-model="commissionRatePercent"
            :min="0"
            :step="0.01"
            :precision="2"
            :disabled="disabled"
            controls-position="right"
            class="rate-input"
          />
          <span class="unit"> ‱（万分之）</span>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss">
.commission-setting {
  .setting-header {
    padding-bottom: 16px;
    margin-bottom: 20px;
    border-bottom: 1px solid var(--el-border-color-lighter);

    .checkbox-label {
      font-size: 15px;
      font-weight: 500;
    }
  }

  .default-info {
    margin-top: 8px;

    .default-content {
      display: flex;
      gap: 8px;
      align-items: center;

      .label {
        color: var(--el-text-color-secondary);
      }

      .value {
        font-weight: 500;
        color: var(--el-text-color-primary);
      }
    }
  }

  .custom-setting {
    .setting-section {
      padding: 16px;
      margin-bottom: 20px;
      background: var(--el-fill-color-light);
      border-radius: 8px;

      .section-label {
        margin-bottom: 12px;
        font-size: 14px;
        font-weight: 500;
        color: var(--el-text-color-primary);
      }

      .input-row {
        display: flex;
        gap: 12px;
        align-items: center;

        .fee-input,
        .rate-input {
          width: 140px;
        }

        .unit {
          font-size: 14px;
          color: var(--el-text-color-secondary);
        }
      }
    }
  }
}
</style>

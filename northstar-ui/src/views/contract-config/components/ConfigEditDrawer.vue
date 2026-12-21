<script setup lang="ts">
import type { ContractConfig, ContractConfigDTO } from "types/contract-config";
import { computed, PropType, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import LeverageSetting from "./LeverageSetting.vue";
import CommissionSetting from "./CommissionSetting.vue";
import TradeTimeSetting from "./TradeTimeSetting.vue";
import { useContractConfigStoreHook } from "@/store/modules/contractConfig";
import { rawObject } from "@/utils/helper";

const { t } = useI18n();
const configStore = useContractConfigStoreHook();

const props = defineProps({
  visible: {
    type: Boolean,
    default: false
  },
  config: {
    type: Object as PropType<ContractConfig | null>,
    default: null
  }
});

const emit = defineEmits(["update:visible", "saved"]);

// 表单数据（内部状态，用于编辑）
interface FormState {
  useCustomLeverage: boolean;
  marginRatio?: number;
  leverage?: number;
  useCustomCommission: boolean;
  commissionType?: "FIXED" | "RATE";
  commissionFee?: number;
  commissionRate?: number;
}

const defaultFormData = (): FormState => ({
  useCustomLeverage: false,
  useCustomCommission: false
});

const activeTab = ref("leverage");
const saving = ref(false);
const formData = ref<FormState>(defaultFormData());

// 初始表单数据（用于对比是否有变更）
const initialFormData = ref<FormState>(defaultFormData());

// 抽屉可见性
const drawerVisible = computed({
  get: () => props.visible,
  set: val => emit("update:visible", val)
});

// 标题
const drawerTitle = computed(() => {
  if (!props.config) return t("contractConfig.editConfig");
  return t("contractConfig.editConfigFor", { symbol: props.config.symbol });
});

// 交易所颜色映射（与列表页保持一致）
const exchangeColorMap: Record<string, string> = {
  SHFE: "#1677FF",
  DCE: "#52C41A",
  CZCE: "#FA8C16",
  CFFEX: "#F5222D",
  INE: "#8C8C8C",
  GFEX: "#722ED1",
  SIM: "#13C2C2",
  // 国内交易所
  SSE: "#F5222D",
  SZSE: "#52C41A",
  BSE: "#FA8C16",
  // 港股
  HKEX: "#1677FF",
  // 国际交易所
  NYSE: "#F5222D",
  NASDAQ: "#52C41A",
  // 加密货币交易所
  BINANCE: "#F0B90B",
  OKX: "#8C8C8C"
};

const exchangeColor = computed(() => {
  return exchangeColorMap[props.config?.exchange || ""] || "#1677FF";
});

// 监听配置变化
watch(
  () => props.config,
  val => {
    if (val && val.contractId) {
      const custom = val.customConfig;
      const newFormData = {
        // 杠杆配置
        useCustomLeverage: !!custom?.marginRatio,
        marginRatio: custom?.marginRatio,
        leverage: custom?.leverage,
        // 手续费配置
        useCustomCommission: !!custom?.commissionType,
        commissionType: custom?.commissionType,
        commissionFee: custom?.commissionFee,
        commissionRate: custom?.commissionRate
      };
      formData.value = newFormData;
      // 保存初始值作为对比基准
      initialFormData.value = JSON.parse(JSON.stringify(newFormData));
      activeTab.value = "leverage";
    } else {
      formData.value = defaultFormData();
      initialFormData.value = defaultFormData();
    }
  },
  { immediate: true, deep: true }
);

// 构建保存的 DTO
const buildSaveDto = (): ContractConfigDTO => {
  const config = props.config!;
  return {
    id: config.customConfig?.id,
    contractId: config.contractId,
    // 杠杆配置（如果启用自定义）
    marginRatio: formData.value.useCustomLeverage ? formData.value.marginRatio : undefined,
    leverage: formData.value.useCustomLeverage ? formData.value.leverage : undefined,
    // 手续费配置（如果启用自定义）
    commissionType: formData.value.useCustomCommission ? formData.value.commissionType : undefined,
    commissionFee: formData.value.useCustomCommission ? formData.value.commissionFee : undefined,
    commissionRate: formData.value.useCustomCommission ? formData.value.commissionRate : undefined
  };
};

// 保存配置
const handleSave = async () => {
  if (!props.config?.contractId) return;

  saving.value = true;
  try {
    const dto = buildSaveDto();
    await configStore.saveConfig(rawObject(dto));
    drawerVisible.value = false;
    emit("saved");
  } catch (error) {
    // 错误已在store中处理
  } finally {
    saving.value = false;
  }
};

// 关闭抽屉
const handleClose = () => {
  drawerVisible.value = false;
};

// 是否为只读合约（非 PLAYBACK 网关的合约不可编辑）
const isReadonly = computed(() => props.config?.channelType !== "PLAYBACK");

// 判断表单是否有变更
const hasChanges = computed(() => {
  return JSON.stringify(formData.value) !== JSON.stringify(initialFormData.value);
});
</script>

<template>
  <el-drawer
    id="drawerContractConfig"
    v-model="drawerVisible"
    :title="drawerTitle"
    :size="600"
    destroy-on-close
  >
    <div v-if="config" class="config-edit-content">
      <!-- 合约信息卡片 -->
      <el-card class="contract-info-card" shadow="never">
        <div class="contract-info">
          <div class="info-row">
            <span class="info-label">{{ t("contractConfig.contractId") }}:</span>
            <span class="info-value">{{ config.contractId }}</span>
          </div>
          <div class="info-row">
            <span class="info-label">{{ t("contractConfig.name") }}:</span>
            <span class="info-value">{{ config.name }}</span>
          </div>
          <div class="info-row">
            <span class="info-label">{{ t("contractConfig.exchange") }}:</span>
            <span
              class="exchange-badge"
              :style="{ backgroundColor: exchangeColor + '20', color: exchangeColor }"
            >
              {{ config.exchange }}
            </span>
          </div>
          <div class="info-row">
            <span class="info-label">{{ t("contractConfig.productClass") }}:</span>
            <span class="info-value">{{ config.productClass }}</span>
          </div>
          <div class="info-row">
            <span class="info-label">{{ t("contractConfig.pricePrecision") }}:</span>
            <span class="info-value">{{ config.pricePrecision }}</span>
          </div>
          <div class="info-row">
            <span class="info-label">{{ t("contractConfig.quantityPrecision") }}:</span>
            <span class="info-value">{{ config.quantityPrecision }}</span>
          </div>
        </div>
      </el-card>

      <!-- 只读提示 -->
      <el-alert v-if="isReadonly" type="warning" :closable="false" class="readonly-alert">
        <template #title>
          {{ t("contractConfig.playbackOnlyEdit") }}
        </template>
      </el-alert>

      <!-- 配置标签页 -->
      <el-tabs id="tabConfig" v-model="activeTab" class="config-tabs">
        <el-tab-pane id="tabLeverage" :label="t('contractConfig.leverageTab')" name="leverage">
          <LeverageSetting
            v-model:use-custom="formData.useCustomLeverage"
            v-model:margin-ratio="formData.marginRatio"
            v-model:leverage="formData.leverage"
            :default-margin-ratio="config.defaultMarginRatio"
            :disabled="isReadonly"
          />
        </el-tab-pane>

        <el-tab-pane
          id="tabCommission"
          :label="t('contractConfig.commissionTab')"
          name="commission"
        >
          <CommissionSetting
            v-model:use-custom="formData.useCustomCommission"
            v-model:commission-type="formData.commissionType"
            v-model:commission-fee="formData.commissionFee"
            v-model:commission-rate="formData.commissionRate"
            :default-commission-fee="config.defaultCommissionFee"
            :default-commission-rate="config.defaultCommissionRate"
            :default-commission-type="config.defaultCommissionType"
            :disabled="isReadonly"
          />
        </el-tab-pane>

        <el-tab-pane id="tabTradeTime" :label="t('contractConfig.tradeTimeTab')" name="tradeTime">
          <TradeTimeSetting :config="config" />
        </el-tab-pane>
      </el-tabs>
    </div>

    <template #footer>
      <div class="drawer-footer">
        <el-button id="btnCancelConfig" @click="handleClose">{{ t("action.cancel") }}</el-button>
        <el-button
          id="btnSaveConfig"
          type="primary"
          :loading="saving"
          :disabled="isReadonly || !hasChanges"
          @click="handleSave"
        >
          {{ t("action.save") }}
        </el-button>
      </div>
    </template>
  </el-drawer>
</template>

<style scoped lang="scss">
.config-edit-content {
  padding: 0 4px;
}

.contract-info-card {
  margin-bottom: 20px;
  background: var(--el-fill-color-light);

  :deep(.el-card__body) {
    padding: 16px;
  }
}

.contract-info {
  .info-row {
    display: flex;
    align-items: center;
    margin-bottom: 8px;

    &:last-child {
      margin-bottom: 0;
    }

    .info-label {
      width: 100px;
      font-size: 13px;
      color: var(--el-text-color-secondary);
    }

    .info-value {
      font-size: 13px;
      color: var(--el-text-color-primary);
    }
  }
}

.exchange-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 2px 10px;
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.5px;
  border-radius: 4px;
}

.readonly-alert {
  margin-bottom: 16px;
}

.config-tabs {
  :deep(.el-tabs__header) {
    margin-bottom: 20px;
  }

  :deep(.el-tab-pane) {
    min-height: 300px;
  }
}

.drawer-footer {
  display: flex;
  gap: 12px;
  justify-content: flex-end;
}
</style>

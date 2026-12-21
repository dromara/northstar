<script setup lang="ts">
import type { ContractConfig, TimeSlot } from "types/contract-config";
import { computed, PropType } from "vue";
import { useI18n } from "vue-i18n";

const { t } = useI18n();

const props = defineProps({
  config: {
    type: Object as PropType<ContractConfig>,
    default: () => ({})
  },
  disabled: {
    type: Boolean,
    default: false
  }
});

// 交易时段列表（使用系统默认值，只读）
const timeSlots = computed(() => props.config?.defaultTradeTimeSlots || []);

// 周末休市（使用系统默认值，只读）
const weekendClosure = computed(() => props.config?.defaultWeekendClosure ?? true);

// 格式化时段显示
const formatTime = (time: string | any[]): string => {
  if (!time) return "";

  // 字符串格式直接返回
  if (typeof time === "string") {
    return time;
  }

  // 数组格式 [hour, minute] 转换为 "HH:mm"
  if (Array.isArray(time)) {
    const hours = (time[0] ?? 0).toString().padStart(2, "0");
    const minutes = (time[1] ?? 0).toString().padStart(2, "0");
    return `${hours}:${minutes}`;
  }

  return "";
};

const formatSlot = (slot: TimeSlot) => {
  return `${formatTime(slot.start)} - ${formatTime(slot.end)}`;
};
</script>

<template>
  <div class="trade-time-setting">
    <div class="readonly-content">
      <!-- 时段列表（只读） -->
      <div class="time-slots-section">
        <div class="section-header">
          <span class="section-title">{{ t("contractConfig.tradeTimeSlots") }}</span>
          <span class="section-subtitle">{{ t("contractConfig.systemDefault") }}</span>
        </div>

        <el-table :data="timeSlots" size="small" border class="slots-table" empty-text="-">
          <el-table-column type="index" width="30" align="center" />
          <el-table-column :label="t('contractConfig.timeRange')" align="center">
            <template #default="{ row }">
              {{ formatSlot(row) }}
            </template>
          </el-table-column>
        </el-table>
      </div>

      <!-- 其他设置（只读） -->
      <el-divider />

      <el-form-item>
        <el-checkbox v-model="weekendClosure" disabled>
          {{ t("contractConfig.weekendClosure") }}
        </el-checkbox>
      </el-form-item>
    </div>
  </div>
</template>

<style scoped lang="scss">
.trade-time-setting {
  .setting-header {
    margin-bottom: 16px;
  }

  .readonly-content {
    padding: 16px;
    background: var(--el-fill-color-light);
    border-radius: 4px;
  }

  .time-slots-section {
    .section-header {
      display: flex;
      align-items: center;
      justify-content: space-between;
      margin-bottom: 12px;

      .section-title {
        font-weight: 500;
        color: var(--el-text-color-primary);
      }

      .section-subtitle {
        font-size: 12px;
        color: var(--el-text-color-secondary);
      }
    }

    .slots-table {
      margin-bottom: 12px;
    }
  }
}
</style>

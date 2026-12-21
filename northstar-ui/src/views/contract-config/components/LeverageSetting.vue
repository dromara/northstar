<script setup lang="ts">
import { computed } from "vue";
import { useI18n } from "vue-i18n";
import { InfoFilled } from "@element-plus/icons-vue";

const { t } = useI18n();

const props = defineProps({
  useCustom: {
    type: Boolean,
    default: false
  },
  marginRatio: {
    type: Number,
    default: undefined
  },
  leverage: {
    type: Number,
    default: undefined
  },
  disabled: {
    type: Boolean,
    default: false
  },
  defaultMarginRatio: {
    type: Number,
    default: 0.12
  }
});

const emit = defineEmits(["update:useCustom", "update:marginRatio", "update:leverage"]);

// 是否使用自定义杠杆
const useCustomLeverage = computed({
  get: () => props.useCustom,
  set: val => {
    emit("update:useCustom", val);
    if (!val) {
      emit("update:marginRatio", undefined);
      emit("update:leverage", undefined);
    } else {
      emit("update:marginRatio", props.defaultMarginRatio);
      emit("update:leverage", Math.round(1 / props.defaultMarginRatio));
    }
  }
});

// 保证金率 (0.01 - 1.0)
const marginRatioValue = computed({
  get: () => Math.round((props.marginRatio || 0) * 100),
  set: val => {
    emit("update:marginRatio", val / 100);
    // 同步更新杠杆倍数
    if (val > 0) {
      emit("update:leverage", Math.min(100, Math.max(1, Math.round(100 / val))));
    }
  }
});

// 杠杆倍数 (1 - 100)
const leverageValue = computed({
  get: () => {
    const ratio = props.marginRatio;
    if (!ratio || ratio <= 0) return 1;
    return Math.min(100, Math.max(1, Math.round(1 / ratio)));
  },
  set: val => {
    if (val > 0) {
      emit("update:marginRatio", Math.max(0.01, Math.min(1, 1 / val)));
      emit("update:leverage", val);
    }
  }
});

// 默认杠杆倍数
const defaultLeverage = computed(() => {
  if (!props.defaultMarginRatio || props.defaultMarginRatio <= 0) return 8;
  return Math.round(1 / props.defaultMarginRatio);
});

// 快速选择预设杠杆
const leveragePresets = [5, 8, 10, 15, 20, 25, 50];

const selectPreset = (preset: number) => {
  leverageValue.value = preset;
};
</script>

<template>
  <div id="leverageSetting" class="leverage-setting">
    <!-- 启用自定义杠杆 -->
    <div class="setting-header">
      <el-checkbox
        id="chkUseCustomLeverage"
        v-model="useCustomLeverage"
        data-cy="chkUseCustomLeverage"
        :disabled="disabled"
        size="large"
      >
        <span class="checkbox-label">{{ t("contractConfig.useCustomLeverage") }}</span>
      </el-checkbox>
    </div>

    <!-- 未启用自定义时显示默认信息 -->
    <div v-if="!useCustomLeverage" id="defaultLeverageInfo" class="default-info">
      <el-alert type="info" :closable="false">
        <template #title>
          <div class="default-content">
            <span class="label">{{ t("contractConfig.currentDefault") }}:</span>
            <span class="value">
              {{ t("contractConfig.marginRatio") }} {{ (defaultMarginRatio * 100).toFixed(0) }}%
              <span class="separator">|</span>
              {{ defaultLeverage }}x {{ t("contractConfig.leverage") }}
            </span>
          </div>
        </template>
      </el-alert>
    </div>

    <!-- 自定义设置面板 -->
    <div v-else id="customLeveragePanel" class="custom-setting">
      <!-- 保证金率设置 -->
      <div class="setting-section">
        <div class="section-label">{{ t("contractConfig.marginRatio") }}</div>
        <div class="slider-row">
          <el-slider
            id="sliderMarginRatio"
            v-model="marginRatioValue"
            :min="1"
            :max="100"
            :step="1"
            show-stops
            :disabled="disabled"
            :marks="{ 5: '5%', 10: '10%', 20: '20%', 50: '50%', 100: '100%' }"
          />
          <div class="input-wrapper">
            <el-input-number
              id="numMarginRatio"
              v-model="marginRatioValue"
              :min="1"
              :max="100"
              :step="1"
              :precision="0"
              :disabled="disabled"
              controls-position="right"
              class="ratio-input"
            />
            <span class="unit">%</span>
          </div>
        </div>
      </div>

      <!-- 杠杆倍数设置 -->
      <div class="setting-section">
        <div class="section-label">{{ t("contractConfig.equalToLeverage") }}</div>
        <div class="leverage-row">
          <el-input-number
            id="numLeverage"
            v-model="leverageValue"
            :min="1"
            :max="100"
            :step="1"
            :disabled="disabled"
            controls-position="right"
            class="leverage-input"
          />
          <span class="leverage-unit">x</span>
        </div>

        <!-- 快速选择 -->
        <div class="preset-tags">
          <span class="preset-label">快速选择:</span>
          <el-tag
            v-for="preset in leveragePresets"
            :id="`tagLeveragePreset${preset}`"
            :key="preset"
            :type="leverageValue === preset ? 'primary' : 'info'"
            size="small"
            class="preset-tag"
            :class="{ disabled: disabled }"
            @click="!disabled && selectPreset(preset)"
          >
            {{ preset }}x
          </el-tag>
        </div>
      </div>

      <!-- 提示信息 -->
      <div class="tip-box">
        <el-icon class="tip-icon"><InfoFilled /></el-icon>
        <span class="tip-text">{{ t("contractConfig.leverageTip") }}</span>
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss">
.leverage-setting {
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

        .separator {
          margin: 0 8px;
          color: var(--el-text-color-secondary);
        }
      }
    }
  }

  .custom-setting {
    .setting-section {
      padding: 16px;
      margin-bottom: 24px;
      background: var(--el-fill-color-light);
      border-radius: 8px;

      .section-label {
        margin-bottom: 16px;
        font-size: 14px;
        font-weight: 500;
        color: var(--el-text-color-primary);
      }

      .slider-row {
        display: flex;
        gap: 16px;
        align-items: center;

        :deep(.el-slider) {
          flex: 1;

          .el-slider__marks-text {
            font-size: 12px;
            color: var(--el-text-color-secondary);
          }
        }

        .input-wrapper {
          display: flex;
          flex-shrink: 0;
          gap: 8px;
          align-items: center;

          .ratio-input {
            width: 90px;
          }

          .unit {
            font-size: 14px;
            font-weight: 500;
            color: var(--el-text-color-secondary);
          }
        }
      }

      .leverage-row {
        display: flex;
        gap: 8px;
        align-items: center;
        margin-bottom: 12px;

        .leverage-input {
          width: 100px;
        }

        .leverage-unit {
          font-size: 16px;
          font-weight: 600;
          color: var(--el-color-primary);
        }
      }

      .preset-tags {
        display: flex;
        flex-wrap: wrap;
        gap: 8px;
        align-items: center;

        .preset-label {
          margin-right: 4px;
          font-size: 13px;
          color: var(--el-text-color-secondary);
        }

        .preset-tag {
          cursor: pointer;
          transition: all 0.2s;

          &:hover {
            transform: scale(1.05);
          }

          &.disabled {
            cursor: not-allowed;
            opacity: 0.6;

            &:hover {
              transform: none;
            }
          }
        }
      }
    }

    .tip-box {
      display: flex;
      gap: 10px;
      align-items: flex-start;
      padding: 12px 16px;
      background: var(--el-color-warning-light-9);
      border: 1px solid var(--el-color-warning-light-7);
      border-radius: 6px;

      .tip-icon {
        flex-shrink: 0;
        margin-top: 2px;
        font-size: 16px;
        color: var(--el-color-warning);
      }

      .tip-text {
        font-size: 13px;
        line-height: 1.6;
        color: var(--el-text-color-primary);
      }
    }
  }
}
</style>

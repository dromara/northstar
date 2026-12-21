<script lang="ts" setup>
import { computed, ref, watch } from "vue";
import { ElMessage } from "element-plus";
import { useI18n } from "vue-i18n";
import { mainIndicatorOptions, subIndicatorOptions } from "@/components/Chart/indicators";
import { ChartPreferenceSettings } from "types/northstar";
import { useMultichartsStoreHook } from "@/store/modules/multicharts";
import { useIndicatorTypesStoreHook } from "@/store/modules/indicatorTypes";
import { indicatorChnName, indicatorEngName } from "@/components/Chart/indicators";
import { effectiveParamsOf, paramDefaultsOf, saveIndicatorParams } from "@/utils/indicatorSpecs";
import ArrowUp from "@/assets/svg/arrow_up.svg?component";
import ArrowDown from "@/assets/svg/arrow_down.svg?component";
import { Star, StarFilled } from "@element-plus/icons-vue";

const props = defineProps({
  visible: {
    type: Boolean,
    default: false
  }
});
const preferenceStore = useMultichartsStoreHook();
const { t, locale } = useI18n();
const emit = defineEmits(["update:visible"]);
const formVisible = ref(props.visible);
const preference = ref<ChartPreferenceSettings>({
  klineColorPreference: "followLocale",
  mainIndicators: [],
  subIndicators: []
});
const refreshKey = ref(0);

/** 指标参数编辑草稿（逗号分隔的原始输入串，按指标名索引；无参指标不出现），与交易复盘偏好同一交互 */
const paramsDraft = ref<Record<string, string>>({});

/** 初始化参数草稿：缓存参数优先，缺省回落到默认参数 */
const initParamsDraft = () => {
  const draft: Record<string, string> = {};
  [...mainIndicatorOptions(), ...subIndicatorOptions()].forEach(name => {
    if (paramDefaultsOf(name)) {
      draft[name] = effectiveParamsOf(name).join(",");
    }
  });
  paramsDraft.value = draft;
};

/** 解析参数输入：逗号/空格分隔的正数；全部无效时回落默认参数 */
const parseParams = (name: string): number[] => {
  const parsed = (paramsDraft.value[name] || "")
    .split(/[,，\s]+/)
    .map(s => Number(s))
    .filter(n => Number.isFinite(n) && n > 0);
  return parsed.length ? parsed : paramDefaultsOf(name);
};

const closeDialog = () => {
  emit("update:visible", false);
};

// 清理 preference 中已不存在的指标（指标类型注册表未就绪时不清理，避免竞态误删）
const cleanupInvalidIndicators = () => {
  if (!useIndicatorTypesStoreHook().loaded) {
    return;
  }
  const allIndicators = new Set([...mainIndicatorOptions(), ...subIndicatorOptions()]);

  const originalMainCount = preference.value.mainIndicators?.length || 0;
  const originalSubCount = preference.value.subIndicators?.length || 0;

  // 过滤掉已不存在的指标
  preference.value.mainIndicators = (preference.value.mainIndicators || []).filter(name =>
    allIndicators.has(name)
  );
  preference.value.subIndicators = (preference.value.subIndicators || []).filter(name =>
    allIndicators.has(name)
  );

  // 如果有变化，自动保存
  const hasChanges =
    originalMainCount !== (preference.value.mainIndicators?.length || 0) ||
    originalSubCount !== (preference.value.subIndicators?.length || 0);

  if (hasChanges) {
    preferenceStore.savePreference(preference.value);
  }
};

watch(
  () => props.visible,
  val => {
    formVisible.value = val;
    if (val) {
      preference.value = preferenceStore.loadPreference();
      // 清理已不存在的指标
      cleanupInvalidIndicators();
      initParamsDraft();
    }
  }
);

// 获取指标描述（根据语言环境显示对应语言描述）
const getIndicatorDescription = (name: string): string => {
  return locale.value === "zh" ? indicatorChnName(name) : indicatorEngName(name);
};

// 主图指标表格数据
const mainTableData = computed(() => {
  refreshKey.value;
  return mainIndicatorOptions().map(name => ({
    name,
    description: getIndicatorDescription(name),
    favorite: preference.value.mainIndicators?.includes(name) || false
  }));
});

// 副图指标表格数据
const subTableData = computed(() => {
  refreshKey.value;
  return subIndicatorOptions().map(name => ({
    name,
    description: getIndicatorDescription(name),
    favorite: preference.value.subIndicators?.includes(name) || false
  }));
});

// 判断指标是否为主图指标
const isMainIndicator = (name: string): boolean => {
  return mainIndicatorOptions().includes(name);
};

// 判断指标是否为副图指标
const isSubIndicator = (name: string): boolean => {
  return subIndicatorOptions().includes(name);
};

// 切换收藏状态（同时更新 preference 对象）
const toggleFavorite = (row: { name: string }) => {
  const isCurrentlyFavorite =
    preference.value.mainIndicators?.includes(row.name) ||
    preference.value.subIndicators?.includes(row.name);

  if (isMainIndicator(row.name)) {
    const current = preference.value.mainIndicators || [];
    preference.value.mainIndicators = isCurrentlyFavorite
      ? current.filter(n => n !== row.name)
      : [...current, row.name];
  }

  if (isSubIndicator(row.name)) {
    const current = preference.value.subIndicators || [];
    preference.value.subIndicators = isCurrentlyFavorite
      ? current.filter(n => n !== row.name)
      : [...current, row.name];
  }

  refreshKey.value++;
  ElMessage.success(
    !isCurrentlyFavorite
      ? t("multicharts.preferenceForm.favoriteSuccess")
      : t("multicharts.preferenceForm.unfavoriteSuccess")
  );
};

const saveSettings = () => {
  // 持久化收藏指标的计算参数（indicatorPreference_<name> 缓存，与交易复盘共用同一缓存键，
  // 保存后图表按新参数请求服务端重算）
  [...(preference.value.mainIndicators || []), ...(preference.value.subIndicators || [])]
    .filter(name => paramDefaultsOf(name))
    .forEach(name => saveIndicatorParams(name, parseParams(name)));
  preferenceStore.savePreference(preference.value);
  closeDialog();
};
</script>

<template>
  <el-dialog
    id="popChartPreference"
    v-model="formVisible"
    :title="t('multicharts.preferenceForm.title')"
    :width="960"
    :before-close="closeDialog"
  >
    <!-- 表单内容 -->
    <div class="flex flex-col justify-items-stretch">
      <!-- K线颜色设置 -->
      <div class="flex mb-4">
        <div class="inline-block">
          <p class="font-bold text-sm">{{ t("multicharts.preferenceForm.klineColor") }}</p>
          <el-radio-group v-model="preference.klineColorPreference" size="small">
            <el-radio value="followLocale">{{
              t("multicharts.preferenceForm.followLocale")
            }}</el-radio>
            <el-radio value="redUpGreenDown">
              <div class="flex flex-row">
                <ArrowUp style="color: #d82914" /> <ArrowDown style="color: #039177" />
              </div>
            </el-radio>
            <el-radio value="greenUpRedDown">
              <div class="flex flex-row">
                <ArrowUp style="color: #039177" /> <ArrowDown style="color: #d82914" />
              </div>
            </el-radio>
          </el-radio-group>
        </div>
      </div>

      <!-- 主副图指标表格（左右排列）-->
      <p class="text-xs preference-tip">{{ t("multicharts.preferenceForm.paramsTip") }}</p>
      <div class="flex gap-4">
        <!-- 主图指标表格 -->
        <div class="flex-1">
          <p class="font-bold text-sm mb-2">{{ t("multicharts.preferenceForm.mainIndicator") }}</p>
          <el-table
            :data="mainTableData"
            size="small"
            border
            class="indicator-table compact-table"
            :max-height="280"
          >
            <el-table-column
              prop="name"
              :label="t('multicharts.preferenceForm.shortName')"
              width="80"
              align="center"
            />
            <el-table-column
              prop="description"
              :label="t('multicharts.preferenceForm.description')"
              align="center"
              show-overflow-tooltip
            />
            <el-table-column
              :label="t('multicharts.preferenceForm.params')"
              width="140"
              align="center"
            >
              <template #default="{ row }">
                <el-input
                  v-if="paramDefaultsOf(row.name)"
                  v-model="paramsDraft[row.name]"
                  size="small"
                  :disabled="!row.favorite"
                  :placeholder="paramDefaultsOf(row.name).join(',')"
                />
                <span v-else>-</span>
              </template>
            </el-table-column>
            <el-table-column :label="t('action.actions')" width="80" align="center" fixed="right">
              <template #default="{ row }">
                <div class="action-buttons">
                  <!-- 收藏按钮 -->
                  <el-button
                    link
                    :type="row.favorite ? 'warning' : 'info'"
                    :class="{ 'is-favorite': row.favorite }"
                    @click="toggleFavorite(row)"
                  >
                    <el-icon><StarFilled v-if="row.favorite" /><Star v-else /></el-icon>
                  </el-button>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </div>

        <!-- 副图指标表格 -->
        <div class="flex-1">
          <p class="font-bold text-sm mb-2">{{ t("multicharts.preferenceForm.subIndicator") }}</p>
          <el-table
            :data="subTableData"
            size="small"
            border
            class="indicator-table compact-table"
            :max-height="280"
          >
            <el-table-column
              prop="name"
              :label="t('multicharts.preferenceForm.shortName')"
              width="80"
              align="center"
            />
            <el-table-column
              prop="description"
              :label="t('multicharts.preferenceForm.description')"
              align="center"
              show-overflow-tooltip
            />
            <el-table-column
              :label="t('multicharts.preferenceForm.params')"
              width="140"
              align="center"
            >
              <template #default="{ row }">
                <el-input
                  v-if="paramDefaultsOf(row.name)"
                  v-model="paramsDraft[row.name]"
                  size="small"
                  :disabled="!row.favorite"
                  :placeholder="paramDefaultsOf(row.name).join(',')"
                />
                <span v-else>-</span>
              </template>
            </el-table-column>
            <el-table-column :label="t('action.actions')" width="80" align="center" fixed="right">
              <template #default="{ row }">
                <div class="action-buttons">
                  <!-- 收藏按钮 -->
                  <el-button
                    link
                    :type="row.favorite ? 'warning' : 'info'"
                    :class="{ 'is-favorite': row.favorite }"
                    @click="toggleFavorite(row)"
                  >
                    <el-icon><StarFilled v-if="row.favorite" /><Star v-else /></el-icon>
                  </el-button>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </div>
    </div>

    <template #footer>
      <div class="dialog-footer">
        <el-button id="btnSaveChartPreference" type="primary" @click="saveSettings">
          {{ t("action.save") }}
        </el-button>
      </div>
    </template>
  </el-dialog>
</template>

<style lang="scss" scoped>
.dialog-footer {
  display: flex;
  align-items: center;
  justify-content: flex-end;
}

.indicator-table {
  width: 100%;
}

.preference-tip {
  color: var(--el-text-color-secondary);
}

.compact-table {
  :deep(.el-table__header-wrapper) {
    th {
      height: 32px;
      padding: 4px 0;
      font-size: 12px;
    }
  }

  :deep(.el-table__body-wrapper) {
    td {
      height: 28px;
      padding: 2px 0;
      font-size: 12px;
    }
  }

  :deep(.el-table__cell) {
    padding: 2px 4px;
  }
}

.action-buttons {
  display: flex;
  gap: 4px;
  align-items: center;
  justify-content: center;

  .el-button {
    height: 20px;
    padding: 2px;
    font-size: 14px;

    .el-icon {
      font-size: 14px;
    }

    &:hover {
      transform: scale(1.1);
    }
  }

  .is-favorite {
    :deep(.el-icon) {
      color: #f7ba2a;
    }
  }
}
</style>

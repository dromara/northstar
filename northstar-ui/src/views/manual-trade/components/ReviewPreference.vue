<script setup lang="ts">
/**
 * 复盘图表偏好设置：默认K线周期、上下文K线数、K线颜色、主/副图默认指标。
 * 存储于 localStorage（reviewChartPreference），与多图同列偏好互不干扰。
 */
import { computed, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import { Star, StarFilled } from "@element-plus/icons-vue";
import ArrowUp from "@/assets/svg/arrow_up.svg?component";
import ArrowDown from "@/assets/svg/arrow_down.svg?component";
import {
  mainIndicatorOptions,
  subIndicatorOptions,
  indicatorChnName,
  indicatorEngName
} from "@/components/Chart/indicators";
import { effectiveParamsOf, paramDefaultsOf, saveIndicatorParams } from "../indicatorSpecs";
import { useReviewChartPreferenceStoreHook } from "@/store/modules/reviewChartPreference";
import { useIndicatorTypesStoreHook } from "@/store/modules/indicatorTypes";
import type { ReviewChartPreference } from "types/northstar";

const props = defineProps({
  visible: {
    type: Boolean,
    default: false
  }
});

const emit = defineEmits(["update:visible", "saved"]);

const preferenceStore = useReviewChartPreferenceStoreHook();
const { t, locale } = useI18n();

const formVisible = ref(props.visible);
const preference = ref<ReviewChartPreference>({
  klineColorPreference: "followLocale",
  mainIndicators: [],
  subIndicators: [],
  defaultPeriod: "",
  contextBarsBefore: 120,
  contextBarsAfter: 20
});

/** 指标参数编辑草稿（逗号分隔的原始输入串，按指标名索引；无参指标不出现） */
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

const periodOptions = ["1m", "3m", "5m", "10m", "15m", "30m", "1h", "2h", "4h", "1d", "1wk"];

const closeDialog = () => {
  emit("update:visible", false);
};

watch(
  () => props.visible,
  async val => {
    formVisible.value = val;
    if (val) {
      // 指标选项来自服务端注册表：启动时加载失败（如当时未登录）在此补一次重试，
      // 否则注册表为空会导致指标清单渲染为空
      await useIndicatorTypesStoreHook().load();
      preference.value = { ...preferenceStore.loadPreference() };
      cleanupInvalidIndicators();
      initParamsDraft();
    }
  }
);

// 清理 preference 中已不存在的指标（指标类型注册表未就绪时不清理，避免竞态误删）
const cleanupInvalidIndicators = () => {
  if (!useIndicatorTypesStoreHook().loaded) {
    return;
  }
  const allIndicators = new Set([...mainIndicatorOptions(), ...subIndicatorOptions()]);
  preference.value.mainIndicators = (preference.value.mainIndicators || []).filter(name =>
    allIndicators.has(name)
  );
  preference.value.subIndicators = (preference.value.subIndicators || []).filter(name =>
    allIndicators.has(name)
  );
};

const getIndicatorDescription = (name: string): string => {
  return locale.value === "zh" ? indicatorChnName(name) : indicatorEngName(name);
};

const mainTableData = computed(() =>
  mainIndicatorOptions().map(name => ({
    name,
    description: getIndicatorDescription(name),
    favorite: preference.value.mainIndicators?.includes(name) || false
  }))
);

const subTableData = computed(() =>
  subIndicatorOptions().map(name => ({
    name,
    description: getIndicatorDescription(name),
    favorite: preference.value.subIndicators?.includes(name) || false
  }))
);

const toggleFavorite = (row: { name: string }, isMain: boolean) => {
  const key = isMain ? "mainIndicators" : "subIndicators";
  const current = preference.value[key] || [];
  preference.value[key] = current.includes(row.name)
    ? current.filter(n => n !== row.name)
    : [...current, row.name];
};

const saveSettings = () => {
  // 持久化收藏指标的参数（与多图同列共用 indicatorPreference_<name> 缓存，
  // 保存后复盘图表会按新参数请求服务端重算）
  [...(preference.value.mainIndicators || []), ...(preference.value.subIndicators || [])]
    .filter(name => paramDefaultsOf(name))
    .forEach(name => saveIndicatorParams(name, parseParams(name)));
  preferenceStore.savePreference(preference.value);
  emit("saved", preference.value);
  closeDialog();
};
</script>

<template>
  <el-dialog
    id="popReviewPreference"
    v-model="formVisible"
    :title="t('review.preference.title')"
    :width="880"
    :before-close="closeDialog"
  >
    <div class="flex flex-col gap-4">
      <!-- 默认周期与上下文K线数 -->
      <div class="flex gap-8 items-center flex-wrap">
        <div>
          <p class="font-bold text-sm mb-1">{{ t("review.preference.defaultPeriod") }}</p>
          <el-select
            id="optReviewDefaultPeriod"
            v-model="preference.defaultPeriod"
            clearable
            :placeholder="t('review.preference.autoByHolding')"
            :style="{ width: '160px' }"
          >
            <el-option v-for="p in periodOptions" :key="p" :label="p" :value="p" />
          </el-select>
        </div>
        <div>
          <p class="font-bold text-sm mb-1">
            {{ t("review.preference.contextBefore") }}
          </p>
          <el-input-number
            id="numReviewContextBefore"
            v-model="preference.contextBarsBefore"
            :min="0"
            :max="500"
          />
        </div>
        <div>
          <p class="font-bold text-sm mb-1">
            {{ t("review.preference.contextAfter") }}
          </p>
          <el-input-number
            id="numReviewContextAfter"
            v-model="preference.contextBarsAfter"
            :min="0"
            :max="200"
          />
        </div>
      </div>

      <!-- K线颜色设置 -->
      <div>
        <p class="font-bold text-sm mb-1">{{ t("multicharts.preferenceForm.klineColor") }}</p>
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

      <!-- 主副图指标表格（左右排列）-->
      <p class="text-xs preference-tip">{{ t("review.preference.paramsTip") }}</p>
      <div class="flex gap-4">
        <div class="flex-1">
          <p class="font-bold text-sm mb-2">{{ t("multicharts.preferenceForm.mainIndicator") }}</p>
          <el-table
            :data="mainTableData"
            size="small"
            border
            class="indicator-table"
            :max-height="280"
          >
            <el-table-column
              prop="name"
              :label="t('multicharts.preferenceForm.shortName')"
              width="90"
              align="center"
            />
            <el-table-column
              prop="description"
              :label="t('multicharts.preferenceForm.description')"
              align="center"
              show-overflow-tooltip
            />
            <el-table-column :label="t('review.preference.params')" width="140" align="center">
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
            <el-table-column :label="t('action.actions')" width="70" align="center" fixed="right">
              <template #default="{ row }">
                <el-button
                  link
                  :type="row.favorite ? 'warning' : 'info'"
                  :class="{ 'is-favorite': row.favorite }"
                  @click="toggleFavorite(row, true)"
                >
                  <el-icon><StarFilled v-if="row.favorite" /><Star v-else /></el-icon>
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>
        <div class="flex-1">
          <p class="font-bold text-sm mb-2">{{ t("multicharts.preferenceForm.subIndicator") }}</p>
          <el-table
            :data="subTableData"
            size="small"
            border
            class="indicator-table"
            :max-height="280"
          >
            <el-table-column
              prop="name"
              :label="t('multicharts.preferenceForm.shortName')"
              width="90"
              align="center"
            />
            <el-table-column
              prop="description"
              :label="t('multicharts.preferenceForm.description')"
              align="center"
              show-overflow-tooltip
            />
            <el-table-column :label="t('review.preference.params')" width="140" align="center">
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
            <el-table-column :label="t('action.actions')" width="70" align="center" fixed="right">
              <template #default="{ row }">
                <el-button
                  link
                  :type="row.favorite ? 'warning' : 'info'"
                  :class="{ 'is-favorite': row.favorite }"
                  @click="toggleFavorite(row, false)"
                >
                  <el-icon><StarFilled v-if="row.favorite" /><Star v-else /></el-icon>
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </div>
    </div>

    <template #footer>
      <el-button id="btnSaveReviewPreference" type="primary" @click="saveSettings">
        {{ t("action.save") }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.indicator-table {
  width: 100%;
}

.is-favorite {
  :deep(.el-icon) {
    color: #f7ba2a;
  }
}

.preference-tip {
  color: var(--el-text-color-secondary);
}
</style>

import rlApi from "@/api/rl";
import type { RLAnalysisCapabilityVO } from "types/rl";
import { computed, ref, watch, type Ref } from "vue";

interface PersistedSelection {
  provider?: string;
  model?: string;
  reasoningEffort?: string;
}

export const useAnalysisModels = (
  capability: Ref<RLAnalysisCapabilityVO | undefined>,
  visible: Ref<boolean>,
  options: { persistKey?: string } = {}
) => {
  const provider = ref("");
  const model = ref("");
  const reasoningEffort = ref("");
  const models = ref<string[]>([]);
  const catalogWarning = ref("");
  const catalogLoading = ref(false);
  let requestSequence = 0;
  /** 持久化恢复的模型名：在恢复后的首次目录加载中不被覆盖，用完即清 */
  let restoredModel = "";
  /** 模型是否经用户确认：平台变更后复位，只有用户重新选择模型后才允许写回持久化 */
  let modelTouched = false;
  /** 恢复流程中置位：由恢复触发的平台变更不作废持久化 */
  let restoring = false;

  const providerInfo = computed(() =>
    capability.value?.providers.find(item => item.provider === provider.value)
  );

  const applyConfiguredModel = () => {
    if (restoredModel) {
      model.value = restoredModel;
      restoredModel = "";
      models.value = model.value ? [model.value] : [];
      return;
    }
    model.value = providerInfo.value?.configuredModel || "";
    models.value = model.value ? [model.value] : [];
  };

  const persist = () => {
    if (!options.persistKey || typeof localStorage === "undefined") return;
    // 只持久化“平台 + 用户已确认模型”的完整配对；
    // 平台变更后 modelTouched 复位，自动填入的配置模型不会携带旧平台的模型写入
    if (!provider.value || !modelTouched) return;
    localStorage.setItem(
      options.persistKey,
      JSON.stringify({
        provider: provider.value,
        model: model.value,
        reasoningEffort: reasoningEffort.value
      } satisfies PersistedSelection)
    );
  };

  const clearPersisted = () => {
    if (!options.persistKey || typeof localStorage === "undefined") return;
    localStorage.removeItem(options.persistKey);
  };

  const restore = () => {
    const providers = capability.value?.providers || [];
    if (!options.persistKey || !providers.length || typeof localStorage === "undefined")
      return false;
    try {
      const saved = JSON.parse(
        localStorage.getItem(options.persistKey) || "null"
      ) as PersistedSelection | null;
      if (saved?.provider && providers.some(item => item.provider === saved.provider)) {
        // 先置 restoredModel 再赋值 provider：provider 的 sync watch 会立即触发 applyConfiguredModel 消费它
        restoring = true;
        restoredModel = saved.model || "";
        reasoningEffort.value = saved.reasoningEffort || "";
        provider.value = saved.provider;
        restoring = false;
        // 恢复的模型本就是历史用户选择，视为已确认
        modelTouched = true;
        return true;
      }
    } catch {
      // 持久化内容损坏时忽略，回退默认选择
    }
    return false;
  };

  const loadModels = async () => {
    if (!provider.value) return;
    const requestedProvider = provider.value;
    const sequence = ++requestSequence;
    applyConfiguredModel();
    catalogWarning.value = "";
    catalogLoading.value = true;
    try {
      const catalog = await rlApi.analysisModels(requestedProvider);
      if (sequence !== requestSequence || requestedProvider !== provider.value) return;
      // 合并而非替换：当前已选模型（持久化恢复或手动输入的自定义名）必须保留在选项中，
      // 否则 el-select 无法解析 label，会把选项框显示为空
      models.value =
        model.value && !catalog.models.includes(model.value)
          ? [model.value, ...catalog.models]
          : catalog.models;
      catalogWarning.value = catalog.warning || "";
      // 已显式选择（含持久化恢复或手动输入）的模型不被目录覆盖
      if (!model.value) {
        model.value = catalog.configuredModel;
      }
    } finally {
      if (sequence === requestSequence) catalogLoading.value = false;
    }
  };

  const ensureProvider = () => {
    const providers = capability.value?.providers || [];
    if (!providers.length) {
      provider.value = "";
      applyConfiguredModel();
      return;
    }
    if (!providers.some(item => item.provider === provider.value)) {
      if (restore()) return;
      provider.value = capability.value?.defaultProvider || providers[0].provider;
    }
  };

  /** 用户确认选择模型：标记后写回持久化 */
  const selectModel = (value: string) => {
    modelTouched = true;
    model.value = value;
    persist();
  };

  /** 用户调整思考强度：随当前已确认模型一并持久化 */
  const selectReasoningEffort = (value: string) => {
    reasoningEffort.value = value;
    persist();
  };

  // 注意：provider watch 必须先于 capability watch 注册——capability 在创建时已就绪的情况下，
  // immediate 回调内赋 provider 需要由已注册的 provider watch 同步补载模型，否则 model 永远为空
  watch(
    provider,
    () => {
      if (visible.value) loadModels();
      if (restoring) return;
      // 平台变更即作废原持久化对象：旧平台的模型绝不能随新平台写入，
      // 等用户重新选中该平台对应的模型后再写回（selectModel）
      modelTouched = false;
      clearPersisted();
    },
    { flush: "sync" }
  );

  watch(
    capability,
    () => {
      if (visible.value) ensureProvider();
    },
    { immediate: true, deep: true }
  );

  watch([provider, model, reasoningEffort], persist);

  watch(visible, value => {
    if (value) {
      const previousProvider = provider.value;
      ensureProvider();
      if (previousProvider === provider.value) loadModels();
    } else {
      requestSequence++;
      catalogLoading.value = false;
    }
  });

  return {
    provider,
    model,
    reasoningEffort,
    models,
    providerInfo,
    catalogWarning,
    catalogLoading,
    selectModel,
    selectReasoningEffort,
    reloadModels: loadModels
  };
};

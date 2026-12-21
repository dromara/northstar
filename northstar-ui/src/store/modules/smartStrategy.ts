import { defineStore } from "pinia";
import { store } from "..";
import reviewApi from "@/api/review";
import type { SmartStrategyUpdateDTO, SmartStrategyVO } from "types/northstar";
import { computed, ref } from "vue";

/**
 * AI策略存储：后端 /northstar/review/strategy 系列接口的列表缓存。
 * 列表为摘要视图（SmartStrategyVO，不含提示词与案例快照全文）；
 * 需要完整内容时由页面按 id 调用 reviewApi.getStrategy 获取。
 */
const useSmartStrategyStore = defineStore("smartStrategyStore", () => {
  const strategies = ref<SmartStrategyVO[]>([]);

  const refresh = async () => {
    strategies.value = await reviewApi.listStrategies();
  };

  const list = computed(() => [...strategies.value].sort((a, b) => b.updatedAt - a.updatedAt));

  const getById = (id: string): SmartStrategyVO | undefined =>
    strategies.value.find(item => item.id === id);

  const updateStrategy = async (id: string, patch: SmartStrategyUpdateDTO) => {
    await reviewApi.updateStrategy(id, patch);
    await refresh();
  };

  const removeStrategy = async (id: string) => {
    await reviewApi.deleteStrategy(id);
    await refresh();
  };

  const toggleEnabled = async (id: string) => {
    const strategy = getById(id);
    if (strategy) {
      await updateStrategy(id, { enabled: !strategy.enabled });
    }
  };

  refresh().catch(() => {
    // 首次加载失败（如未登录）不阻塞，页面操作时会再次拉取
  });

  return {
    strategies,
    list,
    refresh,
    getById,
    updateStrategy,
    removeStrategy,
    toggleEnabled
  };
});

export function useSmartStrategyStoreHook() {
  return useSmartStrategyStore(store);
}

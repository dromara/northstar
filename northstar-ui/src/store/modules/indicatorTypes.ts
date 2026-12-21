import { defineStore } from "pinia";
import { store } from "..";
import metadataApi from "@/api/metadata";
import type { IndicatorTypeInfo } from "types/northstar";
import { ref } from "vue";

/**
 * 图表指标类型元数据（服务端 IndicatorTypeRegistry 下发）：
 * 前端指标选项、参数默认值、多值/多周期判定的统一事实来源，不再前端硬编码。
 * 应用启动时加载一次（见 main.ts），之后同步读取。
 */
export const useIndicatorTypesStore = defineStore("indicatorTypesStore", () => {
  const types = ref<IndicatorTypeInfo[]>([]);
  const loaded = ref(false);

  const load = async () => {
    if (loaded.value) return;
    try {
      types.value = await metadataApi.indicatorTypes();
      loaded.value = true;
    } catch {
      // 未登录或网络异常时不置位，后续调用自动重试（图表取数前会再次加载）
      console.warn("图表指标类型元数据加载失败，待登录后重试");
    }
  };

  const ofType = (name: string): IndicatorTypeInfo | undefined =>
    types.value.find(item => item.type === name.toUpperCase());

  /** 是否支持多周期展开：单参数的单值指标（如 MA(5,10,20) 展开为三条线） */
  const multiPeriodOf = (name: string): boolean => {
    const info = ofType(name);
    return !!info && !info.multiValued && info.paramCount === 1;
  };

  return { types, loaded, load, ofType, multiPeriodOf };
});

export function useIndicatorTypesStoreHook() {
  return useIndicatorTypesStore(store);
}

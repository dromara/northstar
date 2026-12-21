import type { IndicatorSpec } from "types/northstar";
import { buildSpecs } from "@/utils/indicatorSpecs";
import { useReviewChartPreferenceStoreHook } from "@/store/modules/reviewChartPreference";

/**
 * 复盘场景的指标规格入口：复盘图表渲染、LLM 总结与入场断言统一把「指标名称 + 参数」
 * 映射为服务端 IndicatorSpec，指标数值一律由服务端按规格重算（同一口径）。
 * 通用的参数缺省值、缓存读写与规格构建逻辑见 @/utils/indicatorSpecs。
 */
export {
  paramDefaultsOf,
  effectiveParamsOf,
  saveIndicatorParams,
  supportedTypes
} from "@/utils/indicatorSpecs";

/** 复盘图表偏好预设 → 指标规格清单 */
export const specsFromPreference = (): IndicatorSpec[] => {
  const preference = useReviewChartPreferenceStoreHook().loadPreference();
  return buildSpecs([...(preference.mainIndicators || []), ...(preference.subIndicators || [])]);
};

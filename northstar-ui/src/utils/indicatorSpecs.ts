import { useIndicatorTypesStoreHook } from "@/store/modules/indicatorTypes";
import type { IndicatorSpec } from "types/northstar";

/**
 * 指标规格构建工具：多图同列、复盘图表渲染、LLM 总结与入场断言统一把「指标名称 + 参数」
 * 映射为服务端 IndicatorSpec，指标数值一律由服务端按规格重算（同一口径）。
 * 指标类型的元数据（参数个数、默认值、是否多值、是否支持多周期展开）
 * 由服务端 IndicatorTypeRegistry 统一下发，前端不再硬编码。
 */

/** 该指标是否有可编辑参数（无参指标返回 undefined） */
export const paramDefaultsOf = (name: string): number[] | undefined => {
  const info = useIndicatorTypesStoreHook().ofType(name);
  return info && info.paramCount > 0 ? info.defaultParams : undefined;
};

/** 该指标是否支持多周期展开（单参数的单值指标，如 MA(5,10,20) 展开为三条线） */
const multiPeriodOf = (name: string): boolean => useIndicatorTypesStoreHook().multiPeriodOf(name);

/** 读取指标本地缓存的计算参数（多图同列与复盘图表共用的 indicatorPreference_<name> 缓存） */
const cachedParams = (name: string): number[] => {
  const cached = JSON.parse(localStorage.getItem(`indicatorPreference_${name}`) || "{}");
  return Array.isArray(cached.params) ? cached.params : [];
};

/** 读取指标当前生效的计算参数（缓存优先，缺省回落到默认参数） */
export const effectiveParamsOf = (name: string): number[] => {
  const cached = cachedParams(name);
  return cached.length ? cached : paramDefaultsOf(name) ?? [];
};

/** 保存指标参数到本地缓存（多图同列与复盘图表共用同一缓存键） */
export const saveIndicatorParams = (name: string, params: number[]) => {
  const cached = JSON.parse(localStorage.getItem(`indicatorPreference_${name}`) || "{}");
  localStorage.setItem(`indicatorPreference_${name}`, JSON.stringify({ ...cached, params }));
};

/** 服务端支持重算的指标类型（服务端注册表下发） */
export const supportedTypes = (): Set<string> =>
  new Set(useIndicatorTypesStoreHook().types.map(info => info.type));

/** 单个指标（名称 + 参数）→ 指标规格清单；多周期展开类单值指标按每个周期展开为一条规格 */
const toSpecs = (name: string, params: number[]): IndicatorSpec[] => {
  const type = name.toUpperCase();
  const info = useIndicatorTypesStoreHook().ofType(type);
  if (!info) return [];
  const effective = params.length ? params : info.defaultParams;
  if (multiPeriodOf(type)) {
    return effective.map(p => ({ type, params: { p1: p } }));
  }
  const paramsObj: Record<string, number> = {};
  effective.forEach((p, i) => (paramsObj[`p${i + 1}`] = p));
  return [{ type, params: paramsObj }];
};

/** 指标名称清单 → 指标规格清单（参数取自本地缓存，缺省回落到默认参数） */
export const buildSpecs = (names: string[]): IndicatorSpec[] =>
  names.flatMap(name => toSpecs(name, cachedParams(name)));

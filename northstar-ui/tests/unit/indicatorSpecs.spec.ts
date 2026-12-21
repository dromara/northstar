import { beforeEach, describe, expect, it, vi } from "vitest";

// 隔离 API 层（避免拉入 http/i18n 依赖链）
vi.mock("@/api/metadata", () => ({
  default: {
    indicatorTypes: () => Promise.resolve([])
  }
}));

import { useIndicatorTypesStoreHook } from "@/store/modules/indicatorTypes";
import { buildSpecs, effectiveParamsOf, paramDefaultsOf } from "@/utils/indicatorSpecs";
import type { IndicatorTypeInfo } from "types/northstar";

// Node 环境没有 localStorage，用内存 Map 打桩
const storage = new Map<string, string>();
vi.stubGlobal("localStorage", {
  getItem: (key: string) => storage.get(key) ?? null,
  setItem: (key: string, value: string) => storage.set(key, value),
  removeItem: (key: string) => storage.delete(key),
  clear: () => storage.clear()
});

/**
 * 指标规格构建（服务端 IndicatorTypeRegistry 元数据驱动）：
 * - 单参数的单值指标支持多周期展开（不再前端硬编码名单）
 * - 多值指标与多参数单值指标不做展开
 */
const TYPES: IndicatorTypeInfo[] = [
  { type: "MA", multiValued: false, paramCount: 1, defaultParams: [20], placement: "MAIN" },
  { type: "SMA", multiValued: false, paramCount: 2, defaultParams: [20, 1], placement: "MAIN" },
  { type: "MACD", multiValued: true, paramCount: 3, defaultParams: [12, 26, 9], placement: "SUB" },
  { type: "VOL", multiValued: false, paramCount: 0, defaultParams: [], placement: "SUB" },
  { type: "CCI", multiValued: false, paramCount: 1, defaultParams: [20], placement: "SUB" }
];

describe("indicatorSpecs（服务端注册表驱动）", () => {
  beforeEach(() => {
    const store = useIndicatorTypesStoreHook();
    store.types = TYPES;
    store.loaded = true;
    localStorage.clear();
  });

  it("单参数单值指标支持多周期展开", () => {
    expect(buildSpecs(["MA"])).toEqual([{ type: "MA", params: { p1: 20 } }]);
    // 缓存多周期参数 → 每个周期展开为一条规格
    localStorage.setItem("indicatorPreference_MA", JSON.stringify({ params: [5, 10, 20] }));
    expect(buildSpecs(["MA"])).toEqual([
      { type: "MA", params: { p1: 5 } },
      { type: "MA", params: { p1: 10 } },
      { type: "MA", params: { p1: 20 } }
    ]);
    // CCI 同样按「单参数单值」规则支持多周期（规则驱动，不依赖前端名单）
    localStorage.setItem("indicatorPreference_CCI", JSON.stringify({ params: [14, 20] }));
    expect(buildSpecs(["CCI"])).toEqual([
      { type: "CCI", params: { p1: 14 } },
      { type: "CCI", params: { p1: 20 } }
    ]);
  });

  it("多值指标与多参数单值指标不做多周期展开", () => {
    expect(buildSpecs(["MACD"])).toEqual([{ type: "MACD", params: { p1: 12, p2: 26, p3: 9 } }]);
    expect(buildSpecs(["SMA"])).toEqual([{ type: "SMA", params: { p1: 20, p2: 1 } }]);
  });

  it("无参指标与未知指标", () => {
    expect(buildSpecs(["VOL"])).toEqual([{ type: "VOL", params: {} }]);
    expect(buildSpecs(["UNKNOWN"])).toEqual([]);
    expect(paramDefaultsOf("VOL")).toBeUndefined();
    expect(effectiveParamsOf("MACD")).toEqual([12, 26, 9]);
  });
});

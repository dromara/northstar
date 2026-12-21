import { beforeEach, describe, expect, it, vi } from "vitest";
import type { IndicatorGroup, IndicatorMetadata } from "types/northstar";

// 告警提示依赖 element-plus 的 DOM 环境，mock 之
const { messageMock } = vi.hoisted(() => ({ messageMock: vi.fn() }));
vi.mock("@/utils/message", () => ({ message: messageMock }));
// 国际化插件依赖运行时配置，测试中直接透传 key
vi.mock("@/plugins/i18n", () => ({ transformI18n: (key: string) => key }));

import { groupIndicators, useModuleChartIndicators } from "@/utils/moduleChartIndicators";

// node 环境无 localStorage，用内存 Map 实现替身
const storageData = new Map<string, string>();
vi.stubGlobal("localStorage", {
  getItem: (key: string) => storageData.get(key) ?? null,
  setItem: (key: string, value: string) => void storageData.set(key, String(value)),
  removeItem: (key: string) => void storageData.delete(key),
  clear: () => storageData.clear()
});

const STORAGE_KEY = "mod_rb0000@SHFE@FUTURES";

const ind = (name: string, group = "", placement: "MAIN" | "SUB" = "SUB"): IndicatorMetadata => ({
  name,
  style: "LINES",
  group,
  placement
});

const makeChart = () => ({
  createIndicator: vi.fn(),
  removeIndicator: vi.fn()
});

const makeStore = (chart: any, available: IndicatorMetadata[] = []) =>
  useModuleChartIndicators({
    storageKey: () => STORAGE_KEY,
    availableIndicators: () => available,
    getChart: () => chart
  });

describe("groupIndicators", () => {
  it("同组指标聚合为一组，成员保持原顺序，placement 取首个成员", () => {
    const macd = [ind("MACD_diff", "MACD"), ind("MACD_dea", "MACD"), ind("MACD_macd", "MACD")];
    const groups = groupIndicators(macd);
    expect(groups).toHaveLength(1);
    expect(groups[0].name).toBe("MACD");
    expect(groups[0].members.map(m => m.name)).toEqual(["MACD_diff", "MACD_dea", "MACD_macd"]);
    expect(groups[0].placement).toBe("SUB");
  });

  it("无组指标（group 为空串）以 name 独立成组", () => {
    const groups = groupIndicators([ind("VOL"), ind("MA", "", "MAIN")]);
    expect(groups.map(g => g.name)).toEqual(["MA", "VOL"]);
    expect(groups.every(g => g.members.length === 1)).toBe(true);
    expect(groups[0].placement).toBe("MAIN");
    expect(groups[1].placement).toBe("SUB");
  });

  it("返回按组名排序的数组", () => {
    const groups = groupIndicators([ind("ZZZ_1", "ZZZ"), ind("AAA_1", "AAA"), ind("MMM_1", "MMM")]);
    expect(groups.map(g => g.name)).toEqual(["AAA", "MMM", "ZZZ"]);
  });
});

describe("useModuleChartIndicators", () => {
  beforeEach(() => {
    storageData.clear();
    messageMock.mockClear();
  });

  it("add：SUB 组依次占用空闲副图，MAIN 组固定主图", () => {
    const chart = makeChart();
    const store = makeStore(chart);
    const macdGroup: IndicatorGroup = {
      name: "MACD",
      members: [ind("MACD_diff", "MACD"), ind("MACD_dea", "MACD")],
      placement: "SUB"
    };
    store.add([macdGroup]);
    expect(chart.createIndicator).toHaveBeenCalledTimes(2);
    expect(chart.createIndicator).toHaveBeenCalledWith(
      {
        name: "MACD_diff",
        styles: undefined,
        createTooltipDataSource: expect.any(Function)
      },
      true,
      { id: "sub_pane1" }
    );
    expect(chart.createIndicator).toHaveBeenCalledWith(
      {
        name: "MACD_dea",
        styles: undefined,
        createTooltipDataSource: expect.any(Function)
      },
      true,
      { id: "sub_pane1" }
    );

    const kdjGroup: IndicatorGroup = {
      name: "KDJ",
      members: [ind("KDJ_k", "KDJ")],
      placement: "SUB"
    };
    store.add([kdjGroup]);
    expect(chart.createIndicator).toHaveBeenCalledWith(
      {
        name: "KDJ_k",
        styles: undefined,
        createTooltipDataSource: expect.any(Function)
      },
      true,
      { id: "sub_pane2" }
    );

    const maGroup: IndicatorGroup = {
      name: "MA",
      members: [ind("MA_5", "MA", "MAIN")],
      placement: "MAIN"
    };
    store.add([maGroup]);
    expect(chart.createIndicator).toHaveBeenCalledWith(
      {
        name: "MA_5",
        styles: undefined,
        createTooltipDataSource: expect.any(Function)
      },
      true,
      { id: "candle_pane" }
    );
  });

  it("add：副图占满后告警并跳过该组", () => {
    const chart = makeChart();
    const store = makeStore(chart);
    for (let i = 1; i <= 5; i++) {
      store.add([{ name: `G${i}`, members: [ind(`IND_${i}`, `G${i}`)], placement: "SUB" }]);
    }
    expect(chart.createIndicator).toHaveBeenCalledTimes(5);
    store.add([{ name: "G6", members: [ind("IND_6", "G6")], placement: "SUB" }]);
    expect(chart.createIndicator).toHaveBeenCalledTimes(5);
    expect(messageMock).toHaveBeenCalledWith("moduleRt.noFreePane", { type: "warning" });
  });

  it("add：重复添加同组不会重复创建指标", () => {
    const chart = makeChart();
    const store = makeStore(chart);
    const group: IndicatorGroup = {
      name: "MACD",
      members: [ind("MACD_diff", "MACD")],
      placement: "SUB"
    };
    store.add([group]);
    store.add([group]);
    expect(chart.createIndicator).toHaveBeenCalledTimes(1);
  });

  it("remove：成员按所存窗格移除并删除设置", () => {
    const chart = makeChart();
    const store = makeStore(chart);
    const group: IndicatorGroup = {
      name: "MACD",
      members: [ind("MACD_diff", "MACD"), ind("MACD_dea", "MACD")],
      placement: "SUB"
    };
    store.add([group]);
    store.remove([group]);
    expect(chart.removeIndicator).toHaveBeenCalledWith("sub_pane1", "MACD_diff");
    expect(chart.removeIndicator).toHaveBeenCalledWith("sub_pane1", "MACD_dea");
    expect(JSON.parse(storageData.get(STORAGE_KEY))).toEqual([]);
  });

  it("loadSettings：旧格式（无 members 数组）条目被丢弃", () => {
    const chart = makeChart();
    // 旧格式按单指标存储 {indicator, pane}
    storageData.set(
      STORAGE_KEY,
      JSON.stringify([{ indicator: { name: "OLD_IND" }, pane: "sub_pane1" }])
    );
    const store = makeStore(chart, [ind("OLD_IND")]);
    store.restore();
    expect(chart.createIndicator).not.toHaveBeenCalled();
  });

  it("restore：仅重建当前可用成员，整组不可用则跳过", () => {
    const chart = makeChart();
    const all = [ind("MACD_diff", "MACD"), ind("MACD_dea", "MACD"), ind("VOL")];
    makeStore(chart, all).add([
      { name: "MACD", members: all.slice(0, 2), placement: "SUB" },
      { name: "VOL", members: [all[2]], placement: "SUB" }
    ]);
    chart.createIndicator.mockClear();
    // 切换周期后 MACD_dea 与 VOL 不可用
    makeStore(chart, [all[0]]).restore();
    expect(chart.createIndicator).toHaveBeenCalledTimes(1);
    expect(chart.createIndicator).toHaveBeenCalledWith(
      {
        name: "MACD_diff",
        styles: undefined,
        createTooltipDataSource: expect.any(Function)
      },
      true,
      { id: "sub_pane1" }
    );
  });
});

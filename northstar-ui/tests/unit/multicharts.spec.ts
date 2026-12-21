import { describe, expect, it, vi, beforeEach } from "vitest";
import { ActionType, type KLineData } from "klinecharts";
import { useMultichartsStoreHook } from "@/store/modules/multicharts";

const makeBar = (timestamp: number): KLineData => ({
  timestamp,
  open: 1,
  high: 1,
  low: 1,
  close: 1,
  volume: 1
});

/**
 * 构造一个假的 klinecharts Chart 对象，仅实现联动图源用到的方法，
 * 并记录通过 subscribeAction 注册的事件回调，便于测试中手动触发
 */
const makeFakeChart = (data: KLineData[]) => {
  const handlers = new Map<string, (e: any) => void>();
  return {
    handlers,
    subscribeAction: vi.fn((type: string, cb: (e: any) => void) => handlers.set(type, cb)),
    unsubscribeAction: vi.fn((type: string, cb: (e: any) => void) => {
      if (handlers.get(type) === cb) {
        handlers.delete(type);
      }
    }),
    getDataList: () => data
  };
};

const makeCtx = (id: number, chart: ReturnType<typeof makeFakeChart>) =>
  ({
    getId: () => id,
    getChart: () => chart
  }) as any;

describe("联动图源（multicharts store）", () => {
  // 用例序号：系统时间单调递增且步长（10s）超过防抖窗口（2s），
  // 避免随机时间回退导致上一用例的防抖时间戳吞掉本用例的事件
  let caseSeq = 0;

  beforeEach(() => {
    vi.useFakeTimers();
    vi.clearAllTimers();
    // 重置共享 store，避免用例间状态泄漏（focusTimestamp、图源订阅）
    const store = useMultichartsStoreHook();
    store.updateChartSource(null);
    store.focusTimestamp = undefined;
    vi.setSystemTime(new Date("2024-06-01T00:00:00Z").getTime() + ++caseSeq * 10_000);
  });

  it("可见区间右边界等于数据长度时，应取最后一根K线时间且不报错", () => {
    const store = useMultichartsStoreHook();
    const data = [makeBar(1000), makeBar(2000), makeBar(3000)];
    const chart = makeFakeChart(data);
    store.updateChartSource(makeCtx(1, chart));

    const onVisibleRangeChange = chart.handlers.get(ActionType.OnVisibleRangeChange);
    // klinecharts 的可见区间 to 为右边界（不含），可能等于 data.length
    expect(() => {
      onVisibleRangeChange({ from: 0, to: data.length });
      vi.advanceTimersByTime(200);
    }).not.toThrow();
    expect(store.focusTimestamp).toBe(3000);
  });

  it("可见区间右边界超出数据长度时，应钳制到最后一根K线", () => {
    const store = useMultichartsStoreHook();
    const data = [makeBar(1000), makeBar(2000), makeBar(3000)];
    const chart = makeFakeChart(data);
    store.updateChartSource(makeCtx(2, chart));

    const onVisibleRangeChange = chart.handlers.get(ActionType.OnVisibleRangeChange);
    expect(() => {
      onVisibleRangeChange({ from: 0, to: data.length + 5 });
      vi.advanceTimersByTime(200);
    }).not.toThrow();
    expect(store.focusTimestamp).toBe(3000);
  });

  it("图表数据为空时，不应报错且 focusTimestamp 保持不变", () => {
    const store = useMultichartsStoreHook();
    const chart = makeFakeChart([]);
    store.updateChartSource(makeCtx(3, chart));
    const before = store.focusTimestamp;

    const onVisibleRangeChange = chart.handlers.get(ActionType.OnVisibleRangeChange);
    expect(() => {
      onVisibleRangeChange({ from: 0, to: 0 });
      vi.advanceTimersByTime(200);
    }).not.toThrow();
    expect(store.focusTimestamp).toBe(before);
  });

  it("防抖窗口内取消联动图源后，延迟回调不应报错", () => {
    const store = useMultichartsStoreHook();
    const data = [makeBar(1000), makeBar(2000)];
    const chart = makeFakeChart(data);
    store.updateChartSource(makeCtx(4, chart));

    const onVisibleRangeChange = chart.handlers.get(ActionType.OnVisibleRangeChange);
    const before = store.focusTimestamp;
    onVisibleRangeChange({ from: 0, to: 1 });
    // 定时器触发前取消图源
    store.updateChartSource(null);
    expect(() => vi.advanceTimersByTime(200)).not.toThrow();
    expect(store.focusTimestamp).toBe(before);
  });

  it("点击K线时应同步该K线的时间戳", () => {
    const store = useMultichartsStoreHook();
    const chart = makeFakeChart([makeBar(1000), makeBar(2000)]);
    store.updateChartSource(makeCtx(5, chart));

    const onCandleClick = chart.handlers.get(ActionType.OnCandleBarClick);
    onCandleClick({ data: makeBar(2000) });
    expect(store.focusTimestamp).toBe(2000);
  });

  it("点击图表空白区域（无K线数据）时不应报错", () => {
    const store = useMultichartsStoreHook();
    const chart = makeFakeChart([makeBar(1000)]);
    store.updateChartSource(makeCtx(6, chart));
    const before = store.focusTimestamp;

    const onCandleClick = chart.handlers.get(ActionType.OnCandleBarClick);
    expect(() => {
      onCandleClick({ data: null });
      onCandleClick({});
    }).not.toThrow();
    expect(store.focusTimestamp).toBe(before);
  });

  it("切换联动图源时应退订旧图表的事件", () => {
    const store = useMultichartsStoreHook();
    const chartA = makeFakeChart([makeBar(1000)]);
    const chartB = makeFakeChart([makeBar(1000)]);
    store.updateChartSource(makeCtx(7, chartA));
    store.updateChartSource(makeCtx(8, chartB));

    expect(chartA.unsubscribeAction).toHaveBeenCalledWith(
      ActionType.OnVisibleRangeChange,
      expect.any(Function)
    );
    expect(chartA.unsubscribeAction).toHaveBeenCalledWith(
      ActionType.OnCandleBarClick,
      expect.any(Function)
    );
    expect(chartA.handlers.size).toBe(0);
    expect(chartB.handlers.size).toBe(2);
  });
});

import { describe, expect, it } from "vitest";
import type { KLineData } from "klinecharts";
import { mergeHistoryData } from "@/components/Chart/kline-utils";

const makeBar = (timestamp: number): KLineData => ({
  timestamp,
  open: 1,
  high: 1,
  low: 1,
  close: 1,
  volume: 1
});

describe("mergeHistoryData（图表同步时的历史数据合并）", () => {
  it("历史数据与当前数据无重叠时，应直接拼接", () => {
    const older = [makeBar(1000), makeBar(2000)];
    const current = [makeBar(3000), makeBar(4000)];
    const merged = mergeHistoryData(older, current);
    expect(merged.map(b => b.timestamp)).toEqual([1000, 2000, 3000, 4000]);
  });

  it("历史数据末尾与当前数据首根K线时间相同时，应剔除重复边界K线", () => {
    // 后端历史数据查询区间为 (from, to] 闭区间，结果会包含当前数据的首根K线
    const older = [makeBar(1000), makeBar(2000), makeBar(3000)];
    const current = [makeBar(3000), makeBar(4000)];
    const merged = mergeHistoryData(older, current);
    expect(merged.map(b => b.timestamp)).toEqual([1000, 2000, 3000, 4000]);
  });

  it("历史数据末尾存在多根重复边界K线时，应全部剔除", () => {
    const older = [makeBar(1000), makeBar(3000), makeBar(3000)];
    const current = [makeBar(3000), makeBar(4000)];
    const merged = mergeHistoryData(older, current);
    expect(merged.map(b => b.timestamp)).toEqual([1000, 3000, 4000]);
  });

  it("历史数据为空时，应返回当前数据", () => {
    const current = [makeBar(1000)];
    expect(mergeHistoryData([], current)).toEqual(current);
  });

  it("当前数据为空时，应返回历史数据", () => {
    const older = [makeBar(1000)];
    expect(mergeHistoryData(older, [])).toEqual(older);
  });
});

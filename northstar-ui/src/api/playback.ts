import { http } from "@/utils/http";
import type { ChartVO, IndicatorSpec, PlaybackStatusVO } from "types/northstar";
const start = () => {
  return http.request("get", "/playback/start");
};

const pause = () => {
  return http.request("get", "/playback/pause");
};

const reset = () => {
  return http.request("get", "/playback/reset");
};

const setSpeed = (val: number) => {
  return http.request("put", `/playback/speed/${val}`);
};

const setTime = (val: number) => {
  return http.request("get", `/playback/time/${val}`);
};

const preload = () => {
  return http.request("get", "/playback/preload");
};

const getStatus = (): Promise<PlaybackStatusVO> => {
  return http.request<PlaybackStatusVO>("get", "/playback/status");
};

const playNext = (step: string) => {
  return http.request("get", `/playback/next/${step}`);
};

/**
 * 回放渠道的图表数据（K线 + 服务端按指标规格重算的指标序列，与交易复盘同一口径）。
 * 指标数值由服务端计算，前端只做透传渲染。
 */
const getChartData = (
  contractId: string,
  interval: string,
  from: number,
  to: number,
  indicators: IndicatorSpec[]
) => {
  return http.request<ChartVO>("get", `/playback/chart/${contractId}/${interval}`, {
    params: {
      from: from || "",
      to: to || "",
      indicators: indicators?.length ? JSON.stringify(indicators) : ""
    }
  });
};

export default {
  start,
  playNext,
  pause,
  reset,
  preload,
  setSpeed,
  setTime,
  getStatus,
  getChartData
};

import { http } from "@/utils/http";
import type { ChartVO, IndicatorSpec, TickVO } from "types/northstar";

/**
 * 图表数据（K线 + 服务端按指标规格重算的指标序列，与交易复盘同一口径）。
 * 指标数值由服务端计算，前端只做透传渲染。
 */
const getChartData = (
  contractId: string,
  interval: string,
  from: number,
  to: number,
  indicators: IndicatorSpec[]
) => {
  return http.request<ChartVO>("get", `/marketdata/chart/${contractId}/${interval}`, {
    params: {
      fromTime: from || "",
      toTime: to || "",
      indicators: indicators?.length ? JSON.stringify(indicators) : ""
    }
  });
};

const subscribeContracts = (contractIds: string[], intervals: string[]) => {
  return http.request(
    "get",
    `/marketdata/subscribe?contractIds=${contractIds.join(",")}&intervals=${intervals.join(",")}`
  );
};

const activeTicks = () => {
  return http.request<TickVO[]>("get", "/marketdata/active");
};

export default {
  getChartData,
  subscribeContracts,
  activeTicks
};

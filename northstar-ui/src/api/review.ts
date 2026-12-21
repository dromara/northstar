import { http } from "@/utils/http";
import Cookies from "js-cookie";
import type {
  AssertionRecordVO,
  AssertRequest,
  ChartContextVO,
  IndicatorSpec,
  LlmProviderVO,
  ReviewNoteVO,
  ReviewNoteDTO,
  ReviewRecordVO,
  SmartStrategy,
  SmartStrategyUpdateDTO,
  SmartStrategyVO,
  StrategyDistillRequest,
  SummaryDraftRequest
} from "types/northstar";

/**
 * 智能手工交易（复盘 + 智能总结 + AI行情分析）接口。
 * 三个大模型用例均为 POST + SSE 流式（事件：chunk / done / error），
 * 与 rl.ts 的 generateAnalysisStream 同一套读取方式。
 */

const listRecords = (accountId: string) => {
  return http.request<ReviewRecordVO[]>("get", "/review/records", { params: { accountId } });
};

const getNote = (noteId: string) => {
  return http.request<ReviewNoteVO>("get", `/review/note/${noteId}`);
};

/** 保存/更新批注（幂等：同关联键重复提交为更新） */
const saveNote = (data: ReviewNoteDTO) => {
  return http.request<ReviewNoteVO>("put", "/review/note", { data });
};

/** 确认总结（可附带用户修改稿） */
const confirmSummary = (noteId: string, summary: string) => {
  return http.request<ReviewNoteVO>("post", `/review/note/${noteId}/confirm`, {
    data: { value: summary }
  });
};

const listStrategies = () => {
  return http.request<SmartStrategyVO[]>("get", "/review/strategies");
};

const getStrategy = (id: string) => {
  return http.request<SmartStrategy>("get", `/review/strategy/${id}`);
};

const updateStrategy = (id: string, data: SmartStrategyUpdateDTO) => {
  return http.request<SmartStrategy>("put", `/review/strategy/${id}`, { data });
};

const deleteStrategy = (id: string) => {
  return http.request("delete", `/review/strategy/${id}`);
};

const listProviders = () => {
  return http.request<LlmProviderVO[]>("get", "/review/llm/providers");
};

/** 大模型模型目录（结构与 RL 分析目录一致；fallback 表示目录查询失败、已回退平台默认模型） */
export interface LlmModelCatalog {
  provider: string;
  models: string[];
  configuredModel: string;
  fallback: boolean;
  warning?: string;
}

const listModels = (provider: string) => {
  return http.request<LlmModelCatalog>("get", `/review/llm/providers/${provider}/models`);
};

/** 图表上下文查询参数（复盘图表渲染与 LLM 总结共用同一数据源） */
export interface ChartContextParams {
  accountId: string;
  openTradeId: string;
  closeTradeId: string;
  /** K线周期别名（如 "15m"/"1h"，服务端按 Interval.fromAlias 解析） */
  interval: string;
  /** 指标规格清单（服务端据此重算指标序列） */
  indicators?: IndicatorSpec[];
  /** 持仓窗口前置K线根数（<=0 或不传取服务端默认值120） */
  contextBefore?: number;
  /** 持仓窗口后置K线根数（<=0 或不传取服务端默认值20） */
  contextAfter?: number;
  /** 开仓成交时间戳（成交号跨交易日重复时消歧） */
  openTimestamp?: number;
  closeTimestamp?: number;
}

/** 指定回合的图表上下文（K线 + 服务端重算的指标序列） */
const getChartContext = (params: ChartContextParams) => {
  const { indicators, ...rest } = params;
  return http.request<ChartContextVO>("get", "/review/record/chart-context", {
    params: {
      ...rest,
      indicators: indicators?.length ? JSON.stringify(indicators) : ""
    }
  });
};

export interface ReviewSseHandlers<T> {
  onChunk?: (delta: string) => void;
  onDone: (payload: T) => void;
  onError: (message: string) => void;
}

/** POST + SSE 读取：逐块回调正文增量，done/error 事件回调最终结果 */
const ssePost = async <T>(
  path: string,
  data: unknown,
  handlers: ReviewSseHandlers<T>,
  signal?: AbortSignal
) => {
  let res: Response;
  try {
    res = await fetch(`/northstar${path}`, {
      method: "POST",
      credentials: "include",
      signal,
      headers: {
        "Content-Type": "application/json",
        // 与 utils/auth 的 TokenKey（authorized-token）一致；不直接 import auth 以免拉入 store/router 链
        CSRF_token: Cookies.get("authorized-token") ?? ""
      },
      body: JSON.stringify(data)
    });
  } catch (e) {
    if (!signal?.aborted) handlers.onError(String(e));
    return;
  }
  if (!res.ok) {
    handlers.onError((await res.text()) || `HTTP ${res.status}`);
    return;
  }
  const reader = res.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  let event = "message";
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    let idx: number;
    while ((idx = buffer.indexOf("\n")) >= 0) {
      const line = buffer.slice(0, idx).replace(/\r$/, "");
      buffer = buffer.slice(idx + 1);
      if (line.startsWith("event:")) {
        event = line.slice(6).trim();
      } else if (line.startsWith("data:")) {
        try {
          const parsed = JSON.parse(line.slice(5).trim());
          if (event === "chunk") handlers.onChunk?.(String(parsed));
          else if (event === "done") handlers.onDone(parsed as T);
          else if (event === "error") handlers.onError(String(parsed));
        } catch {
          // 忽略无法解析的片段
        }
      } else if (line === "") {
        event = "message";
      }
    }
  }
};

/** LLM 起草总结（SSE 流式） */
const draftSummaryStream = (
  noteId: string,
  data: SummaryDraftRequest,
  handlers: ReviewSseHandlers<ReviewNoteVO>,
  signal?: AbortSignal
) => ssePost<ReviewNoteVO>(`/review/note/${noteId}/summary`, data, handlers, signal);

/** 智能总结：按账号蒸馏生成AI策略（SSE 流式） */
const distillStrategyStream = (
  data: StrategyDistillRequest,
  handlers: ReviewSseHandlers<SmartStrategyVO>,
  signal?: AbortSignal
) => ssePost<SmartStrategyVO>("/review/strategy/distill", data, handlers, signal);

/** 触发AI行情分析（SSE 流式）。仅提示不下单 */
const assertEntryStream = (
  data: AssertRequest,
  handlers: ReviewSseHandlers<AssertionRecordVO>,
  signal?: AbortSignal
) => ssePost<AssertionRecordVO>("/review/assert", data, handlers, signal);

const PERIOD_TO_INTERVAL: Record<string, string> = {
  "1m": "M1",
  "3m": "M3",
  "5m": "M5",
  "10m": "M10",
  "15m": "M15",
  "30m": "M30",
  "1h": "H1",
  "2h": "H2",
  "4h": "H4",
  "1d": "D1",
  "1wk": "WK1"
};

const INTERVAL_TO_PERIOD: Record<string, string> = Object.fromEntries(
  Object.entries(PERIOD_TO_INTERVAL).map(([period, interval]) => [interval, period])
);

/** 前端周期别名（"15m"）→ 后端 Interval 枚举名（"M15"）。请求体中的枚举按名称序列化 */
export const periodToInterval = (period: string): string => PERIOD_TO_INTERVAL[period] ?? "M15";

/** 后端 Interval 枚举名（"M15"）→ 前端周期别名（"15m"）；未知值原样返回 */
export const intervalToPeriod = (interval: string): string =>
  INTERVAL_TO_PERIOD[interval] ?? interval;

export default {
  listRecords,
  getNote,
  saveNote,
  confirmSummary,
  listStrategies,
  getStrategy,
  updateStrategy,
  deleteStrategy,
  listProviders,
  listModels,
  getChartContext,
  draftSummaryStream,
  distillStrategyStream,
  assertEntryStream
};

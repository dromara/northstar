import { http } from "@/utils/http";
import Cookies from "js-cookie";
import type {
  RLAIAnalysisReport,
  RLAnalysisCapabilityVO,
  RLAnalysisChatRequest,
  RLAnalysisFeedback,
  RLAnalysisModelCatalogVO,
  RLAnalysisRequest,
  RLHyperParams,
  RLModelVO,
  RLSuggestionFeedbackRequest,
  RLStrategyVO,
  RLTrainingTaskDTO,
  RLTrainingTaskDetailVO,
  RLTrainingTaskVO
} from "types/rl";

const findAllTasks = () => {
  return http.request<RLTrainingTaskVO[]>("get", "/rl/training");
};

const createTask = (data: RLTrainingTaskDTO) => {
  return http.request<RLTrainingTaskVO>("post", "/rl/training", { data });
};

const taskDetail = (taskId: string) => {
  return http.request<RLTrainingTaskDetailVO>("get", `/rl/training/${taskId}`);
};

const updateParams = (taskId: string, params: RLHyperParams) => {
  return http.request<RLTrainingTaskVO>("put", `/rl/training/${taskId}/params`, { data: params });
};

const loadData = (taskId: string) => {
  return http.request<RLTrainingTaskVO>("get", `/rl/training/${taskId}/load-data`);
};

const startTask = (taskId: string) => {
  return http.request<RLTrainingTaskVO>("get", `/rl/training/${taskId}/start`);
};

const pauseTask = (taskId: string) => {
  return http.request<RLTrainingTaskVO>("get", `/rl/training/${taskId}/pause`);
};

const resumeTask = (taskId: string) => {
  return http.request<RLTrainingTaskVO>("get", `/rl/training/${taskId}/resume`);
};

const retryTask = (taskId: string) => {
  return http.request<RLTrainingTaskVO>("get", `/rl/training/${taskId}/retry`);
};

const stopTask = (taskId: string) => {
  return http.request<RLTrainingTaskVO>("get", `/rl/training/${taskId}/stop`);
};

const deleteTask = (taskId: string) => {
  return http.request("delete", `/rl/training/${taskId}`);
};

const addFeedback = (taskId: string, data: RLAnalysisFeedback) => {
  return http.request<RLTrainingTaskDetailVO>("post", `/rl/training/${taskId}/feedback`, { data });
};

const updateFeedback = (taskId: string, feedbackId: string, data: RLAnalysisFeedback) => {
  return http.request<RLTrainingTaskDetailVO>(
    "put",
    `/rl/training/${taskId}/feedback/${feedbackId}`,
    { data }
  );
};

const findModels = () => {
  return http.request<RLModelVO[]>("get", "/rl/models");
};

const findRLStrategies = () => {
  return http.request<RLStrategyVO[]>("get", "/rl/strategies");
};

const analysisCapability = () => {
  return http.request<RLAnalysisCapabilityVO>("get", "/rl/analysis/capability");
};

const analysisModels = (provider: string) => {
  return http.request<RLAnalysisModelCatalogVO>("get", `/rl/analysis/providers/${provider}/models`);
};

const generateAnalysis = (taskId: string, data: RLAnalysisRequest) => {
  return http.request<RLAIAnalysisReport>("post", `/rl/training/${taskId}/analysis`, { data });
};

const analysisChat = (taskId: string, data: RLAnalysisChatRequest) => {
  return http.request<RLTrainingTaskDetailVO>("post", `/rl/training/${taskId}/analysis/chat`, {
    data
  });
};

const createFeedbackFromSuggestion = (taskId: string, data: RLSuggestionFeedbackRequest) => {
  return http.request<RLTrainingTaskDetailVO>("post", `/rl/training/${taskId}/analysis/feedback`, {
    data
  });
};

export interface AnalysisStreamHandlers {
  onChunk: (delta: string) => void;
  onReasoning: (delta: string) => void;
  onDone: (report: RLAIAnalysisReport) => void;
  onError: (message: string) => void;
}

/** 流式报告生成：POST + SSE 读取，正文/思考增量实时回调，用户可感知 AI 是否仍在工作 */
const generateAnalysisStream = async (
  taskId: string,
  data: RLAnalysisRequest,
  handlers: AnalysisStreamHandlers,
  signal?: AbortSignal
) => {
  const res = await fetch(`/northstar/rl/training/${taskId}/analysis/stream`, {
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
          if (event === "chunk") handlers.onChunk(String(parsed));
          else if (event === "reasoning") handlers.onReasoning(String(parsed));
          else if (event === "done") handlers.onDone(parsed as RLAIAnalysisReport);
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

export default {
  findAllTasks,
  createTask,
  taskDetail,
  updateParams,
  loadData,
  startTask,
  pauseTask,
  resumeTask,
  retryTask,
  stopTask,
  deleteTask,
  addFeedback,
  updateFeedback,
  findModels,
  findRLStrategies,
  analysisCapability,
  analysisModels,
  generateAnalysis,
  generateAnalysisStream,
  analysisChat,
  createFeedbackFromSuggestion
};

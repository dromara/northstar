import { http } from "@/utils/http";
import type {
  BacktestModuleTradeDetailsVO,
  BacktestModuleVO,
  ExplorerTaskDescription,
  ExplorerTaskVO
} from "types/northstar";

const createTask = (data: ExplorerTaskDescription) => {
  return http.request<ExplorerTaskVO[]>("post", "/explorer/task", { data });
};

const removeTask = (name: string) => {
  return http.request<ExplorerTaskVO[]>("delete", `/explorer/task?taskName=${name}`);
};

const getTasks = () => {
  return http.request<ExplorerTaskVO[]>("get", `/explorer/task`);
};

const runTask = (name: string) => {
  return http.request("put", `/explorer/task?taskName=${name}`);
};

const getTaskDetails = (name: string) => {
  return http.request<BacktestModuleVO[]>("get", `/explorer/task/details?taskName=${name}`);
};

const getModuleTradeDetails = (moduleName: string) => {
  return http.request<BacktestModuleTradeDetailsVO>(
    "get",
    `/explorer/trades?moduleName=${moduleName}`
  );
};

export default {
  createTask,
  removeTask,
  getTasks,
  runTask,
  getTaskDetails,
  getModuleTradeDetails
};

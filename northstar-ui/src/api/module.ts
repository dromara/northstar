import { http } from "@/utils/http";
import type {
  ModuleChartDescription,
  ModuleDealRecordVO,
  ModuleDescription,
  ModuleMockTradeDTO,
  ModuleRuntimeVO,
  ModuleVO
} from "types/northstar";

const create = (data: ModuleDescription) => {
  return http.request<ModuleVO>("post", "/module", { data });
};

const update = (data: ModuleDescription, reset: boolean) => {
  return http.request<ModuleVO>("put", `/module?reset=${reset}`, { data });
};

const findAll = () => {
  return http.request<ModuleVO[]>("get", "/module");
};

const remove = (name: string) => {
  return http.request("delete", `/module?moduleName=${name}`);
};

const enable = (name: string) => {
  return http.request("get", `/module/${name}/enable`);
};

const disable = (name: string) => {
  return http.request("get", `/module/${name}/disable`);
};

const moduleRuntime = (name: string) => {
  return http.request<ModuleRuntimeVO>("get", `/module/${name}/rt`);
};

const moduleDealRecords = (name: string) => {
  return http.request<ModuleDealRecordVO[]>("get", `/module/${name}/deals`);
};

const moduleChartDescription = (name: string) => {
  return http.request<ModuleChartDescription>("get", `/module/${name}/chart`);
};

const submitMockTrade = (data: ModuleMockTradeDTO) => {
  return http.request("post", "/module/mocktrade", { data });
};

export default {
  create,
  update,
  findAll,
  remove,
  enable,
  disable,
  moduleRuntime,
  moduleDealRecords,
  moduleChartDescription,
  submitMockTrade
};

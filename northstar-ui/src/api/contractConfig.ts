import { http } from "@/utils/http";
import type { BatchResult, ContractConfig, ContractConfigDTO } from "types/contract-config";

const baseUrl = "/contract-config";

/** 查询所有配置 */
const findAll = (params?: { exchange?: string; onlyCustom?: boolean }) => {
  return http.request<ContractConfig[]>("get", `${baseUrl}/all`, { params });
};

/** 保存配置 */
const save = (data: ContractConfigDTO) => {
  return http.request<ContractConfig>("post", `${baseUrl}/save`, { data });
};

/** 批量保存 */
const saveBatch = (data: ContractConfigDTO[]) => {
  return http.request<BatchResult>("post", `${baseUrl}/batch`, { data });
};

/** 重置为默认配置 */
const resetToDefault = (contractId: string) => {
  return http.request("post", `${baseUrl}/${contractId}/reset`);
};

export default {
  findAll,
  save,
  saveBatch,
  resetToDefault
};

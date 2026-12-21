import { http } from "@/utils/http";
import type { ContractSimpleInfo, IndicatorTypeInfo, StrategyMetaInfo } from "types/northstar";

const channels = () => {
  return http.request("get", "/metadata/channels");
};

const contracts = (channel: string, query?: string) => {
  return http.request<ContractSimpleInfo[]>("get", `/metadata/contracts/${channel}?query=${query}`);
};

const subContracts = (channel: string, query?: string) => {
  return http.request<ContractSimpleInfo[]>(
    "get",
    `/metadata/contracts/${channel}/sub?query=${query}`
  );
};

const subContractsOfAccounts = (accountIds: string[], query) => {
  return http.request<ContractSimpleInfo[]>(
    "get",
    `/metadata/contracts/sub?accountIds=${accountIds.join(",")}&query=${query}`
  );
};

const gatewaySettings = () => {
  return http.request("get", "/metadata/gateway/settings");
};

const strategySettings = () => {
  return http.request<StrategyMetaInfo[]>("get", "/metadata/strategy/settings");
};

const notifiableEvents = () => {
  return http.request("get", "/metadata/notifiable/events");
};

const version = () => {
  return http.request("get", "/metadata/version");
};

const profile = () => {
  return http.request("get", "/metadata/profiles");
};

/** 图表指标类型元数据（服务端统一事实来源：选项、参数默认值、多值/多周期判定） */
const indicatorTypes = () => {
  return http.request<IndicatorTypeInfo[]>("get", "/metadata/indicator-types");
};

export default {
  channels,
  contracts,
  subContracts,
  subContractsOfAccounts,
  gatewaySettings,
  strategySettings,
  notifiableEvents,
  indicatorTypes,
  version,
  profile
};

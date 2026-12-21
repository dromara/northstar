import { http } from "@/utils/http";
import type {
  LineTraderDTO,
  ModuleDealRecordVO,
  SubmitOrderDTO,
  CancelOrderDTO
} from "types/northstar";

const submitOrder = (data: SubmitOrderDTO) => {
  return http.request("post", "/trade/order/submit", { data });
};

const cancelOrder = (data: CancelOrderDTO) => {
  return http.request("post", "/trade/order/cancel", { data });
};

const saveLineTrader = (dto: LineTraderDTO) => {
  return http.request("post", "/trade/plan", { data: dto });
};

const getLineTraders = (accountId: string, contractId: string) => {
  return http.request<LineTraderDTO[]>(
    "get",
    `/trade/plan?accountId=${accountId}&contractId=${contractId}`
  );
};

const removeLineTrader = (id: string) => {
  return http.request("delete", `/trade/plan?id=${id}`);
};

const resendCache = () => {
  return http.request("get", "/trade/cache/resend");
};

const getDealRecords = (accountId: string) => {
  return http.request<ModuleDealRecordVO[]>("get", `/trade/deals?accountId=${accountId}`);
};

export default {
  submitOrder,
  cancelOrder,
  saveLineTrader,
  getLineTraders,
  removeLineTrader,
  resendCache,
  getDealRecords
};

import { http } from "@/utils/http";
import type { GatewayDescription, GatewayVO } from "types/northstar";

const create = (data: GatewayDescription) => {
  return http.request<GatewayVO>("post", "/gateway/create", { data });
};

const update = (data: GatewayDescription) => {
  return http.request<GatewayVO>("put", "/gateway/update", { data });
};

const findAll = () => {
  return http.request<GatewayVO[]>("get", "/gateway/all");
};

const remove = (gd: GatewayDescription) => {
  return http.request("delete", `/gateway/remove/${gd.gatewayId}`);
};

const connect = (gd: GatewayDescription) => {
  return http.request("get", `/gateway/connect/${gd.gatewayId}`);
};

const disconnect = (gd: GatewayDescription) => {
  return http.request("get", `/gateway/disconnect/${gd.gatewayId}`);
};

const deposit = (gw: GatewayVO, amount: number) => {
  return http.request<number>(
    "put",
    `/gateway/deposit/${gw.description.gatewayId}?amount=${amount}`
  );
};

export default {
  create,
  update,
  findAll,
  remove,
  connect,
  disconnect,
  deposit
};

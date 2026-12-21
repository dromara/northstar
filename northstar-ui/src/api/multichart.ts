import type { Period } from "@/components/Chart";
import { http } from "@/utils/http";
import type { Overlay } from "klinecharts";

const saveOverlay = (contractId: string, overlay: Object) => {
  return http.request("post", `/multicharts/overlay/${contractId}`, { data: overlay });
};

const getOverlays = (contractId: string, period: Period) => {
  return http.request<Overlay[]>("get", `/multicharts/overlay/${contractId}/${period.text}`);
};

const removeOverlay = (overlapId: string) => {
  return http.request("delete", `/multicharts/overlay/${overlapId}`);
};

const updateOverlay = (overlay: Object) => {
  return http.request("put", `/multicharts/overlay`, overlay);
};

const removeAllOverlay = (contractId: string) => {
  return http.request("delete", `/multicharts/overlays/${contractId}`);
};

export default {
  saveOverlay,
  getOverlays,
  removeOverlay,
  updateOverlay,
  removeAllOverlay
};

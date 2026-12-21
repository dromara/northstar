import gatewayApi from "@/api/gateway";
import { store } from "@/store";
import { message } from "@/utils/message";
import { defineStore } from "pinia";
import type { GatewayDescription, GatewayVO } from "types/northstar";
import { computed, reactive } from "vue";
import { useI18n } from "vue-i18n";

export const useGatewayStore = defineStore("gatewayStore", () => {
  const { t } = useI18n();
  const gatewayMap = reactive(new Map());

  const gatewayList = computed(() => {
    return [...gatewayMap.values()];
  });
  function addGateway(gatewayDescription: GatewayDescription) {
    const elderGateway = gatewayMap.get(gatewayDescription.gatewayId);
    if (elderGateway) {
      message(t("message.duplicatedGateway", { gatewayId: gatewayDescription.gatewayId }), {
        type: "error"
      });
      throw new Error(t("message.duplicatedGateway", { gatewayId: gatewayDescription.gatewayId }));
    }
    gatewayApi.create(gatewayDescription).then((result: GatewayVO) => {
      gatewayMap.set(result.description.gatewayId, result);
    });
  }

  const updateGateway = (gatewayDescription: GatewayDescription) => {
    const elderGateway = gatewayMap.get(gatewayDescription.gatewayId);
    elderGateway.description = gatewayDescription;
    gatewayApi.update(gatewayDescription).then((result: GatewayVO) => {
      gatewayMap.set(result.description.gatewayId, result);
    });
  };

  const deleteGateway = (gateway: GatewayVO) => {
    const elderGateway = gatewayMap.get(gateway.description.gatewayId);
    gatewayApi.remove(elderGateway.description).then(() => {
      gatewayMap.delete(gateway.description.gatewayId);
    });
  };

  const updateGateways = (gateways: GatewayVO[]) => {
    const sortedResult = gateways.sort((a, b) =>
      a.description.gatewayId.localeCompare(b.description.gatewayId)
    );
    const sortedList = gatewayList.value.sort((a, b) =>
      a.description.gatewayId.localeCompare(b.description.gatewayId)
    );
    if (JSON.stringify(sortedResult) !== JSON.stringify(sortedList)) {
      gatewayMap.clear();
      gateways.forEach(item => {
        gatewayMap.set(item.description.gatewayId, item);
      });
    }
  };

  const loadGateways = () => {
    gatewayApi.findAll().then(updateGateways);
  };

  const connect = (gateway: GatewayVO) => {
    gateway.connection = "CONNECTING";
    gatewayApi.connect(gateway.description).then(() => loadGateways());
  };

  const disconnect = (gateway: GatewayVO) => {
    gateway.connection = "DISCONNECTING";
    gatewayApi.disconnect(gateway.description).then(() => loadGateways());
  };

  const getGateway = (id: string): GatewayVO => {
    return gatewayMap.get(id);
  };

  return {
    gatewayList,
    addGateway,
    getGateway,
    updateGateway,
    updateGateways,
    deleteGateway,
    connect,
    disconnect
  };
});

export function useGatewayStoreHook() {
  return useGatewayStore(store);
}

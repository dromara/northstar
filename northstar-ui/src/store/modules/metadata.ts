import metadataApi from "@/api/metadata";
import { store } from "@/store";
import { defineStore } from "pinia";
import type { ChannelDescription, ComponentField, StrategyMetaInfo } from "types/northstar";
import { computed, ref } from "vue";

export const useMetadataStore = defineStore("metadataStore", () => {
  const channelOptions = ref<ChannelDescription[]>([]);
  const gatewaySettings = ref<Map<string, ComponentField[]>>(new Map());
  const strategySettings = ref<StrategyMetaInfo[]>();
  const notifiableEvents = ref([]);

  const initMetadata = () => {
    metadataApi.channels().then((result: ChannelDescription[]) => {
      channelOptions.value = result;
    });

    metadataApi.gatewaySettings().then((result: Map<string, ComponentField[]>) => {
      gatewaySettings.value = result;
    });

    metadataApi.strategySettings().then((result: StrategyMetaInfo[]) => {
      strategySettings.value = result;
    });

    metadataApi.notifiableEvents().then((result: Array<string>) => {
      notifiableEvents.value = result;
    });
  };

  const marketChannels = computed(() => {
    const isSuperuser = !!localStorage.getItem("superuser");
    return channelOptions.value
      .filter(c => !c.adminOnly || isSuperuser)
      .filter(c => c.usage.indexOf("MARKET_DATA") > -1)
      .map(c => c.name);
  });

  const accountChannels = computed(() => {
    const isSuperuser = !!localStorage.getItem("superuser");
    return channelOptions.value
      .filter(c => !c.adminOnly || isSuperuser)
      .filter(c => c.usage.indexOf("TRADE") > -1)
      .map(c => c.name);
  });

  return {
    marketChannels,
    accountChannels,
    gatewaySettings,
    strategySettings,
    notifiableEvents,
    initMetadata
  };
});

export function useMetadataStoreHook() {
  return useMetadataStore(store);
}

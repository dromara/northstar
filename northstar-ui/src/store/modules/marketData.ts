import type { BarField, TickField } from "@/lib/xyz/redtorch/pb/core_field";
import { store } from "@/store";
import { defineStore } from "pinia";
import type { BarDataListener } from "types/northstar";
import { computed, reactive } from "vue";

export const useMarketDataStore = defineStore("marketData", () => {
  const tickMap = reactive(new Map());
  const feedMap = reactive(new Map<string, BarDataListener>());

  const updateTick = (tick: TickField) => {
    tickMap.set(`${tick.unifiedSymbol}@${tick.channelType}`, tick);
  };

  const updateBar = (bar: BarField) => {
    const key = `${bar.unifiedSymbol}@${bar.channelType}#${bar.interval}`;
    feedMap.get(key)?.onBar(bar);
  };

  const marketTicks = computed(() => {
    return [...tickMap.values()];
  });

  const registerFeed = (feed: BarDataListener) => {
    console.log("注册feed:", feed.name());
    feedMap.set(feed.name(), feed);
  };

  const unregisterFeed = (feed: BarDataListener) => {
    console.log("注销feed:", feed.name());
    feedMap.delete(feed.name());
  };

  return {
    marketTicks,
    updateTick,
    updateBar,
    registerFeed,
    unregisterFeed
  };
});

export function useMarketDataStoreHook() {
  return useMarketDataStore(store);
}

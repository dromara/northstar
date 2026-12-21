import tradeApi from "@/api/trade";
import {
  AccountField,
  BarField,
  OrderField,
  PositionField,
  TickField,
  TradeField
} from "@/lib/xyz/redtorch/pb/core_field";
import { store } from "@/store";
import { message } from "@/utils/message";
import { defineStore } from "pinia";
import type { ContractSimpleInfo, LineTraderDTO } from "types/northstar";
import { useI18n } from "vue-i18n";
import { useGatewayStoreHook } from "./gateway";
import { useMarketDataStoreHook } from "./marketData";
import { useModuleStoreHook } from "./module";
import { useTradePanelStoreHook } from "./tradePanel";
import { usePlaybackStoreHook } from "./playback";

export const useConnectionStore = defineStore("connStore", () => {
  const gatewayStore = useGatewayStoreHook();
  const moduleStore = useModuleStoreHook();
  const tradePanelStore = useTradePanelStoreHook();
  const marketDataStore = useMarketDataStoreHook();
  const playbackStore = usePlaybackStoreHook();
  const subscriptions = new Set();
  const { t } = useI18n();
  let socket: EventSource = null;
  const base64ToByteArray = (base64Str: string) => {
    const binaryString = atob(base64Str);
    const len = binaryString.length;
    const buffer = new ArrayBuffer(len);
    const bytes = new Uint8Array(buffer);
    for (let i = 0; i < len; i++) {
      bytes[i] = binaryString.charCodeAt(i);
    }
    return bytes;
  };

  const destroyClient = () => {
    if (socket) {
      console.log("销毁EventSource实例");
      socket.close();
      socket = null;
    }
  };

  const initClient = () => {
    if (socket && socket.readyState !== EventSource.CLOSED) {
      console.log("conn实例已存在，不重复初始化");
      return;
    }
    socket = new EventSource("/northstar/sse/stream");

    socket.onopen = () => {
      console.log("Socket连接成功");
      message(t("message.connectionSuccess"), { type: "success" });
      tradeApi.resendCache();
    };

    socket.onerror = e => {
      console.log("Socket连接异常", e);
      message(t("message.serverError"), { type: "error" });
      setTimeout(initClient, 1000);
    };

    socket.onmessage = e => {
      console.log("收到服务端数据", e.data);
    };

    socket.addEventListener("TICKS", e => {
      const data = JSON.parse(e.data);
      data.forEach(item => {
        const bytes = base64ToByteArray(item.replaceAll('"', ""));
        const tick = TickField.fromBinary(bytes);

        tradePanelStore.updateTick(tick);
        marketDataStore.updateTick(tick);
      });
    });

    socket.addEventListener("BAR", e => {
      const bytes = base64ToByteArray(e.data.replaceAll('"', ""));
      const bar = BarField.fromBinary(bytes);

      marketDataStore.updateBar(bar);
      // K线订阅会同时订阅所有周期的K线数据
      // console.log("更新K线数据", bar.unifiedSymbol, bar.interval, bar.actionDay, bar.actionTime, bar.closePrice);
    });

    socket.addEventListener("ACCOUNT", e => {
      const bytes = base64ToByteArray(e.data.replaceAll('"', ""));
      const account = AccountField.fromBinary(bytes);

      tradePanelStore.updateAccount(account);
    });

    socket.addEventListener("POSITION", e => {
      const bytes = base64ToByteArray(e.data.replaceAll('"', ""));
      const position = PositionField.fromBinary(bytes);

      tradePanelStore.updatePosition(position);
    });

    socket.addEventListener("ORDER", e => {
      const bytes = base64ToByteArray(e.data.replaceAll('"', ""));
      const order = OrderField.fromBinary(bytes);

      tradePanelStore.updateOrder(order);
    });

    socket.addEventListener("TRADE", e => {
      const bytes = base64ToByteArray(e.data.replaceAll('"', ""));
      const trade = TradeField.fromBinary(bytes);

      tradePanelStore.updateTrade(trade);
    });

    socket.addEventListener("GATEWAYS", e => {
      const data = JSON.parse(e.data);
      gatewayStore.updateGateways(data);
    });

    socket.addEventListener("MODULES", e => {
      const data = JSON.parse(e.data);
      moduleStore.updateModules(data);
    });

    socket.addEventListener("PLAYBACK_STATUS", e => {
      const data = JSON.parse(e.data);
      playbackStore.updatePlaybackStatus(data);
    });

    socket.addEventListener("COMS_ERROR", e => {
      message(JSON.parse(e.data), { type: "error" });
    });

    socket.addEventListener("COMS_WARN", e => {
      message(JSON.parse(e.data), { type: "warning" });
    });

    socket.addEventListener("LINE_TRADER_RUNNING", e => {
      const lineTraderId = JSON.parse(e.data);
      tradePanelStore.activateLineTrader(lineTraderId);
    });

    socket.addEventListener("LINE_TRADER_COMPLETED", e => {
      const lineTraderId = JSON.parse(e.data);
      tradePanelStore.removeLineTrader(lineTraderId);
    });

    socket.addEventListener("LINE_TRADERS", e => {
      const lineTraders: LineTraderDTO[] = JSON.parse(e.data);
      tradePanelStore.updateLineTraders(lineTraders);
    });
  };

  const subscribe = (contract: ContractSimpleInfo) => {
    if (contract) {
      subscriptions.add(contract.id);
    }
  };

  const unsubscribe = (contract: ContractSimpleInfo) => {
    if (contract) {
      subscriptions.delete(contract.id);
    }
  };

  return {
    initClient,
    destroyClient,
    subscribe,
    unsubscribe
  };
});

export function useConnectionStoreHook() {
  return useConnectionStore(store);
}

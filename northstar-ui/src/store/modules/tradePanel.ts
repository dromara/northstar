import tradeApi from "@/api/trade";
import {
  DirectionEnum,
  OffsetFlagEnum,
  OrderStatusEnum,
  PositionDirectionEnum
} from "@/lib/xyz/redtorch/pb/core_enum";
import type {
  AccountField,
  OrderField,
  PositionField,
  TickField,
  TradeField
} from "@/lib/xyz/redtorch/pb/core_field";
import { store } from "@/store";
import numeral from "numeraljs";
import { defineStore } from "pinia";
import type {
  ContractSimpleInfo,
  GatewayVO,
  LineTraderDTO,
  ModuleDealRecordVO,
  OrderVO,
  PositionVO,
  TradeVO
} from "types/northstar";
import { computed, reactive, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import { useConnectionStoreHook } from "./connectionStore";
import { message } from "@/utils/message";
import metadata from "@/api/metadata";
import { useTags } from "@/layout/hooks/useTag";

export const useTradePanelStore = defineStore("tradePanelStore", () => {
  const connStore = useConnectionStoreHook();
  const { pureSetting } = useTags();
  const { t } = useI18n();
  const isTradePanelOpen = ref(false);
  const currentAccountGateway = ref<GatewayVO>();
  const currentAccount = ref<AccountField>();
  const selectedContract = ref<ContractSimpleInfo>();
  const selectedPosition = ref<PositionVO>();
  const tradeVol = ref<number>(1);
  const tradePriceType = ref<string>("OPP");
  const activeLineTrader = ref<string>("");
  const completedLineTrader = ref<string>("");
  const showHistoricalPosition = ref<boolean>(
    localStorage.getItem("TRADE_PANEL:showHistoricalPosition") === "true"
  );

  const freshTick = ref<TickField>();
  const panelOverlap = ref<boolean>(
    localStorage.getItem("TRADE_PANEL:panelOverlapping") === "true"
  );
  const positionMap = reactive(new Map());
  const orderMap = reactive(new Map());
  const tradeMap = reactive(new Map());
  const lineTraderMap = reactive(new Map());
  const dealRecords = ref<ModuleDealRecordVO[]>([]);

  watch(
    () => showHistoricalPosition.value,
    val => {
      if (val) {
        updateDealRecords();
        localStorage.setItem("TRADE_PANEL:showHistoricalPosition", "true");
      } else {
        localStorage.removeItem("TRADE_PANEL:showHistoricalPosition");
      }
    }
  );

  watch(
    () => currentAccountGateway.value,
    gateway => {
      selectedContract.value = undefined;
      if (gateway) {
        tradeApi.resendCache();
        updateDealRecords();
      } else {
        dealRecords.value = [];
      }
      positionMap.clear();
      orderMap.clear();
      tradeMap.clear();
    }
  );

  watch(
    () => panelOverlap.value,
    val => localStorage.setItem("TRADE_PANEL:panelOverlapping", `${val}`)
  );

  watch(
    () => selectedContract.value,
    (val, oldVal) => {
      connStore.subscribe(val);
      connStore.unsubscribe(oldVal);
    }
  );

  const updateDealRecords = () => {
    const gateway = currentAccountGateway.value;
    tradeApi.getDealRecords(gateway.description.gatewayId).then(recs => {
      dealRecords.value = recs;
    });
  };

  const toggleTradePanel = () => {
    isTradePanelOpen.value = !isTradePanelOpen.value;
  };

  const updateAccount = (account: AccountField) => {
    if (
      !currentAccountGateway.value ||
      account.gatewayId !== currentAccountGateway.value.description.gatewayId
    ) {
      return;
    }
    currentAccount.value = account;
  };

  const updateTick = (tick: TickField) => {
    if (
      !currentAccountGateway.value ||
      tick.channelType !== currentAccountGateway.value.description.bindedMktGatewayId ||
      tick.unifiedSymbol !== selectedContract.value?.unifiedSymbol
    ) {
      return;
    }
    freshTick.value = tick;
  };

  const updatePosition = (position: PositionField) => {
    if (currentAccountGateway.value?.description.gatewayId === position.gatewayId) {
      positionMap.set(position.positionId, position);
    }
  };

  const updateOrder = (order: OrderField) => {
    if (currentAccountGateway.value?.description.gatewayId === order.gatewayId) {
      orderMap.set(order.originOrderId, order);
    }
  };

  const updateTrade = (trade: TradeField) => {
    if (currentAccountGateway.value?.description.gatewayId === trade.gatewayId) {
      tradeMap.set(trade.tradeId, trade);
    }
  };

  const getPosDir = (dir: PositionDirectionEnum) => {
    if (dir === PositionDirectionEnum.PD_Long) return "PD_Long";
    if (dir === PositionDirectionEnum.PD_Short) return "PD_Short";
    return "-";
  };
  const getDirection = (dir: DirectionEnum) => {
    if (dir === DirectionEnum.D_Buy) return t("tradePanel.direction.buy");
    if (dir === DirectionEnum.D_Sell) return t("tradePanel.direction.sell");
    return "-";
  };
  const getAction = (dir: DirectionEnum, offset: OffsetFlagEnum): string => {
    const dirStr = getDirection(dir);
    const oprStr =
      offset === OffsetFlagEnum.OF_Open
        ? t("tradePanel.direction.open")
        : t("tradePanel.direction.close");
    return dirStr + oprStr;
  };
  const formatDecimal = (value, precision): string => {
    const precisionFormat = Math.pow(0.1, precision).toFixed(precision);
    return numeral(value).format(precisionFormat);
  };

  const traderList = computed((): LineTraderDTO[] => {
    return [...lineTraderMap.values()];
  });

  const positionList = computed((): PositionVO[] => {
    return [...positionMap.values()].map((item: PositionField) => ({
      name: item.contract.name,
      symbol: item.contract.symbol,
      dir: getPosDir(item.positionDirection),
      total: `${formatDecimal(item.position, item.contract.quantityPrecision)}`,
      available: `${formatDecimal(item.position - item.frozen, item.contract.quantityPrecision)}`,
      openPrice: formatDecimal(item.openPrice, item.contract.pricePrecision),
      lastPrice: formatDecimal(item.lastPrice, item.contract.pricePrecision),
      profit: item.positionProfit.toFixed(Math.min(2, item.contract.pricePrecision)),
      contractId: item.contract.contractId,
      tdAvailable: (item as any).tdPosition - (item as any).tdFrozen,
      closingDir:
        item.positionDirection === PositionDirectionEnum.PD_Long
          ? DirectionEnum.D_Sell
          : DirectionEnum.D_Buy,
      gatewayId: item.gatewayId
    }));
  });

  const pendingOrderList = computed((): OrderVO[] => {
    return [...orderMap.values()]
      .filter((item: OrderField) => item.orderStatus !== OrderStatusEnum.OS_AllTraded)
      .filter((item: OrderField) => item.orderStatus !== OrderStatusEnum.OS_Canceled)
      .filter((item: OrderField) => item.orderStatus !== OrderStatusEnum.OS_Rejected)
      .map((item: OrderField) => ({
        name: item.contract.name,
        action: getAction(item.direction, item.offsetFlag),
        total: `${item.totalVolume}`,
        traded: `${item.tradedVolume}`,
        cancelled: `0`,
        price: formatDecimal(item.price, item.contract.pricePrecision),
        status: item.statusMsg,
        actionTime: item.updateTime,
        originOrderId: item.originOrderId,
        orderId: item.orderId,
        gatewayId: item.gatewayId
      }));
  });

  const orderList = computed((): OrderVO[] => {
    return [...orderMap.values()]
      .map((item: OrderField) => ({
        name: item.contract.name,
        action: getAction(item.direction, item.offsetFlag),
        total: `${item.totalVolume}`,
        traded: `${item.tradedVolume}`,
        cancelled: `${item.orderStatus === OrderStatusEnum.OS_Canceled ? item.totalVolume - item.tradedVolume : 0}`,
        price: formatDecimal(item.price, item.contract.pricePrecision),
        status: item.statusMsg,
        actionTime: `${item.orderDate} ${item.updateTime}`,
        originOrderId: item.originOrderId,
        orderId: item.orderId,
        gatewayId: item.gatewayId
      }))
      .sort((a: OrderVO, b: OrderVO) => b.actionTime.localeCompare(a.actionTime));
  });

  const tradeList = computed((): TradeVO[] => {
    return [...tradeMap.values()]
      .map((item: TradeField) => ({
        name: item.contract.name,
        action: getAction(item.direction, item.offsetFlag),
        traded: `${item.volume}`,
        price: formatDecimal(item.price, item.contract.pricePrecision),
        actionTime: `${item.tradeDate} ${item.tradeTime}`
      }))
      .sort((a: TradeVO, b: TradeVO) => b.actionTime.localeCompare(a.actionTime));
  });

  const onChoosePosition = async (pos: PositionVO) => {
    const contractId = pos.contractId;
    const parts = contractId.split("@");
    const symbol = parts[0];
    const channel = parts[parts.length - 1];
    const result = await metadata.subContracts(channel, symbol);
    if (!result.length) {
      message(t("message.noSubscriptionForContract", { contractName: pos.name }), {
        type: "warning"
      });
      throw new Error();
    }
    selectedContract.value = result[0];
    selectedPosition.value = pos;
  };

  const panelHeight = computed(() => {
    const purePanel = panelOverlap.value || !isTradePanelOpen.value ? 0 : 200;
    const tabHeight = pureSetting.hiddenSideBar ? -48 : 0;
    return purePanel + tabHeight;
  });

  const fixedOccupationHeight = computed(() => {
    return 176;
  });

  const updateTradeVolume = (vol: number) => {
    tradeVol.value = vol;
  };

  const updatePriceType = (priceTypeStr: string) => {
    tradePriceType.value = priceTypeStr;
  };

  const updateLineTraders = (lineTraders: LineTraderDTO[]) => {
    lineTraderMap.clear();
    lineTraders.forEach(item => lineTraderMap.set(item.id, item));
  };

  const getLineTrader = (id: string) => {
    return lineTraderMap.get(id);
  };

  const activateLineTrader = (id: string) => {
    activeLineTrader.value = id;
  };

  const removeLineTrader = (id: string) => {
    completedLineTrader.value = id;
    lineTraderMap.delete(id);
  };

  return {
    fixedOccupationHeight,
    isTradePanelOpen,
    showHistoricalPosition,
    currentAccountGateway,
    currentAccount,
    selectedContract,
    selectedPosition,
    freshTick,
    traderList,
    positionList,
    pendingOrderList,
    orderList,
    tradeList,
    panelHeight,
    panelOverlap,
    tradeVol,
    tradePriceType,
    activeLineTrader,
    completedLineTrader,
    dealRecords,
    toggleTradePanel,
    updateDealRecords,
    updateAccount,
    updateTick,
    updatePosition,
    updateOrder,
    updateTrade,
    onChoosePosition,
    updateTradeVolume,
    updatePriceType,
    getLineTrader,
    activateLineTrader,
    removeLineTrader,
    updateLineTraders
  };
});

export function useTradePanelStoreHook() {
  return useTradePanelStore(store);
}

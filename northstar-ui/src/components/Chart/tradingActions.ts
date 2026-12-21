import { transformI18n } from "@/plugins/i18n";
import { useTradePanelStoreHook } from "@/store/modules/tradePanel";
import type { Chart, OverlayEventCallback } from "klinecharts";

const TRADE_GROUP = "TradeGroup";
const LONG_COLOR_PENDING = "rgba(216, 41, 20, 0.5)";
const SHORT_COLOR_PENDING = "rgba(3, 145, 119, 0.5)";
const LONG_COLOR_RUNNING = "rgba(216, 41, 20, 1)";
const SHORT_COLOR_RUNNING = "rgba(3, 145, 119, 1)";

export function makeLongTakeProfit(
  chart: Chart,
  onDrawEnd?: Nullable<OverlayEventCallback>,
  onRightClick?: Nullable<OverlayEventCallback>
) {
  const tradePanelStore = useTradePanelStoreHook();
  chart.createOverlay({
    groupId: TRADE_GROUP,
    name: "lineTrading",
    styles: {
      line: { color: LONG_COLOR_RUNNING },
      text: { backgroundColor: LONG_COLOR_RUNNING }
    },
    extendData: {
      position: "long",
      type: "takeProfit",
      dirGroup: transformI18n("contextmenu.lineTrade.longPosition"),
      actionName: transformI18n("contextmenu.lineTrade.takeProfit"),
      volume: tradePanelStore.tradeVol
    },
    onDrawEnd,
    onRightClick
  });
}

export function makeShortTakeProfit(
  chart: Chart,
  onDrawEnd?: Nullable<OverlayEventCallback>,
  onRightClick?: Nullable<OverlayEventCallback>
) {
  const tradePanelStore = useTradePanelStoreHook();
  chart.createOverlay({
    groupId: TRADE_GROUP,
    name: "lineTrading",
    styles: {
      line: { color: SHORT_COLOR_RUNNING },
      text: { backgroundColor: SHORT_COLOR_RUNNING }
    },
    extendData: {
      position: "short",
      type: "takeProfit",
      dirGroup: transformI18n("contextmenu.lineTrade.shortPosition"),
      actionName: transformI18n("contextmenu.lineTrade.takeProfit"),
      volume: tradePanelStore.tradeVol
    },
    onDrawEnd,
    onRightClick
  });
}

export function makeLongStopLoss(
  chart: Chart,
  onDrawEnd?: Nullable<OverlayEventCallback>,
  onRightClick?: Nullable<OverlayEventCallback>
) {
  const tradePanelStore = useTradePanelStoreHook();
  chart.createOverlay({
    groupId: TRADE_GROUP,
    name: "lineTrading",
    styles: {
      line: { color: LONG_COLOR_RUNNING },
      text: { backgroundColor: LONG_COLOR_RUNNING }
    },
    extendData: {
      name: name,
      position: "long",
      type: "stopLoss",
      dirGroup: transformI18n("contextmenu.lineTrade.longPosition"),
      actionName: transformI18n("contextmenu.lineTrade.stopLoss"),
      volume: tradePanelStore.tradeVol
    },
    onDrawEnd,
    onRightClick
  });
}

export function makeShortStopLoss(
  chart: Chart,
  onDrawEnd?: Nullable<OverlayEventCallback>,
  onRightClick?: Nullable<OverlayEventCallback>
) {
  const tradePanelStore = useTradePanelStoreHook();
  chart.createOverlay({
    groupId: TRADE_GROUP,
    name: "lineTrading",
    styles: {
      line: { color: SHORT_COLOR_RUNNING },
      text: { backgroundColor: SHORT_COLOR_RUNNING }
    },
    extendData: {
      name: name,
      position: "short",
      type: "stopLoss",
      dirGroup: transformI18n("contextmenu.lineTrade.shortPosition"),
      actionName: transformI18n("contextmenu.lineTrade.stopLoss"),
      volume: tradePanelStore.tradeVol
    },
    onDrawEnd,
    onRightClick
  });
}

export function makeLongTradingPlan(
  chart: Chart,
  onDrawEnd?: Nullable<OverlayEventCallback>,
  onRightClick?: Nullable<OverlayEventCallback>
) {
  const tradePanelStore = useTradePanelStoreHook();
  chart.createOverlay({
    groupId: TRADE_GROUP,
    name: "comboTrading",
    styles: {
      line: { color: LONG_COLOR_PENDING },
      text: { backgroundColor: LONG_COLOR_PENDING }
    },
    extendData: {
      position: "long",
      volume: tradePanelStore.tradeVol
    },
    onDrawEnd,
    onRightClick
  });
}

export function makeShortTradingPlan(
  chart: Chart,
  onDrawEnd?: Nullable<OverlayEventCallback>,
  onRightClick?: Nullable<OverlayEventCallback>
) {
  const tradePanelStore = useTradePanelStoreHook();
  chart.createOverlay({
    groupId: TRADE_GROUP,
    name: "comboTrading",
    styles: {
      line: { color: SHORT_COLOR_PENDING },
      text: { backgroundColor: SHORT_COLOR_PENDING }
    },
    extendData: {
      position: "short",
      volume: tradePanelStore.tradeVol
    },
    onDrawEnd,
    onRightClick
  });
}

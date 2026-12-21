import BarChartIcon from "@/assets/svg/bar_chart.svg?component";
import CandleChartIcon from "@/assets/svg/candle_chart.svg?component";
import CircleIcon from "@/assets/svg/circle.svg?component";
import DrawingToolIcon from "@/assets/svg/drawing_tools.svg?component";
import FullScreenIcon from "@/assets/svg/full_screen.svg?component";
import ExitFullScreenIcon from "@/assets/svg/exit_screen.svg?component";
import HideIcon from "@/assets/svg/hide.svg?component";
import KlineChartIcon from "@/assets/svg/kline_chart.svg?component";
import LastIcon from "@/assets/svg/last.svg?component";
import LineChartIcon from "@/assets/svg/line_chart.svg?component";
import LineSegmentIcon from "@/assets/svg/line_segment.svg?component";
import OHLCChartIcon from "@/assets/svg/ohlc_chart.svg?component";
import ParallelLineIcon from "@/assets/svg/parallel_straight_lines.svg?component";
import FibonacciLineIcon from "@/assets/svg/fibonacci_line.svg?component";
import FibonacciSegementIcon from "@/assets/svg/fibonacci_segment.svg?component";
import ProfitLossMeasureIcon from "@/assets/svg/profit_loss_measure.svg?component";
import LighteningIcon from "@/assets/svg/lightening.svg?component";
import ArrowUpIcon from "@/assets/svg/arrow_up.svg?component";
import ArrowDownIcon from "@/assets/svg/arrow_down.svg?component";
import PushUpIcon from "@/assets/svg/push_up.svg?component";
import PushDownIcon from "@/assets/svg/push_down.svg?component";
import PullUpIcon from "@/assets/svg/pull_up.svg?component";
import PullDownIcon from "@/assets/svg/pull_down.svg?component";
import UpPlanIcon from "@/assets/svg/up_plan.svg?component";
import DownPlanIcon from "@/assets/svg/down_plan.svg?component";
import PeriodIcon from "@/assets/svg/period.svg?component";
import PriceLineIcon from "@/assets/svg/price_line.svg?component";
import PriceTunnelIcon from "@/assets/svg/price_tunnel_lines.svg?component";
import RulerIcon from "@/assets/svg/ruler_range.svg?component";
import RayLineIcon from "@/assets/svg/ray_line.svg?component";
import RectIcon from "@/assets/svg/rect.svg?component";
import ShowIcon from "@/assets/svg/show.svg?component";
import StraightLineIcon from "@/assets/svg/straight_line.svg?component";
import HorizontalLineIcon from "@/assets/svg/horizontal_line.svg?component";
import VerticalLineIcon from "@/assets/svg/vertical_line.svg?component";
import TrashCanIcon from "@/assets/svg/trash_can.svg?component";
import Wave3Icon from "@/assets/svg/wave3.svg?component";
import Wave5Icon from "@/assets/svg/wave5.svg?component";
import PolylineIcon from "@/assets/svg/polyline.svg?component";
import ContextMenu from "@imengyu/vue3-context-menu";
import { CandleType, type Chart } from "klinecharts";
import { h } from "vue";
import { useI18n } from "vue-i18n";
import type { ChartContext } from ".";
import { useMultichartsStoreHook } from "@/store/modules/multicharts";
import { indicatorChnName, indicatorEngName } from "./indicators";
import { useTradePanelStoreHook } from "@/store/modules/tradePanel";
import { message } from "@/utils/message";
import { deviceDetection } from "@pureadmin/utils";

export function useContextMenu(ctx: ChartContext) {
  const multichartsStore = useMultichartsStoreHook();
  const tradePanelStore = useTradePanelStoreHook();
  const isMobile = deviceDetection();
  const { t, locale } = useI18n();
  const chart: Chart = ctx.getChart();

  ctx.getContainer().addEventListener("touchstart", () => {
    ContextMenu.closeContextMenu();
  });

  ctx.getContainer().parentElement.addEventListener("contextmenu", (e: MouseEvent) => {
    if (ctx.isDrawingOverlay()) {
      return;
    }
    e.preventDefault();
    ContextMenu.showContextMenu({
      zIndex: 99999,
      x: e.x,
      y: e.y,
      theme: "default dark",
      items: [
        {
          label: t("contextmenu.period"),
          icon: h(PeriodIcon),
          children: ctx.getPeriods().map(item => ({
            label: item.text,
            checked: ctx.getPeriod().text === item.text,
            disabled: ctx.getPeriod().text === item.text,
            onClick: () => ctx.setPeriod(item)
          }))
        },
        {
          label: t("contextmenu.candleType"),
          icon: h(
            { candle_solid: CandleChartIcon, area: LineChartIcon, ohlc: OHLCChartIcon }[
              chart.getStyles().candle.type
            ]
          ),
          children: [
            {
              label: t("contextmenu.candleTypeVal.candle"),
              icon: h(CandleChartIcon),
              disabled: chart.getStyles().candle.type === CandleType.CandleSolid,
              onClick: () => chart.setStyles({ candle: { type: CandleType.CandleSolid } })
            },
            {
              label: t("contextmenu.candleTypeVal.area"),
              icon: h(LineChartIcon),
              disabled: chart.getStyles().candle.type === CandleType.Area,
              onClick: () => chart.setStyles({ candle: { type: CandleType.Area } })
            },
            {
              label: "OHLC",
              icon: h(OHLCChartIcon),
              disabled: chart.getStyles().candle.type === CandleType.Ohlc,
              onClick: () => chart.setStyles({ candle: { type: CandleType.Ohlc } })
            }
          ],
          divided: true
        },
        {
          label: t("contextmenu.mainIndicator"),
          icon: h(KlineChartIcon),
          children: ctx.getSupportedMainIndicators().map(item => ({
            label:
              item +
              `${locale.value === "zh" ? "（" + indicatorChnName(item) + "）" : " (" + indicatorEngName(item) + ")"}`,
            checked: ctx.getActiveIndicators().main.includes(item),
            // 指标数值由服务端按规格重算，增删后重新拉取指标序列并透传挂载
            onClick: () => ctx.toggleIndicator(item, true)
          }))
        },
        {
          label: t("contextmenu.subIndicator"),
          icon: h(BarChartIcon),
          children: ctx.getSupportedSubIndicators().map(item => ({
            label:
              item +
              `${locale.value === "zh" ? "（" + indicatorChnName(item) + "）" : " (" + indicatorEngName(item) + ")"}`,
            checked: ctx.getActiveIndicators().sub.includes(item),
            onClick: () => ctx.toggleIndicator(item, false)
          })),
          divided: true
        },
        {
          label: t("contextmenu.drawingTools"),
          icon: h(DrawingToolIcon),
          children: [
            {
              label: t("contextmenu.drawingToolsOptions.groups.lines"),
              children: [
                {
                  label: t("contextmenu.drawingToolsOptions.lineSegment"),
                  icon: h(LineSegmentIcon),
                  onClick: () => ctx.makeOverlay("segment")
                },
                {
                  label: t("contextmenu.drawingToolsOptions.straightLine"),
                  icon: h(StraightLineIcon),
                  onClick: () => ctx.makeOverlay("straightLine")
                },
                {
                  label: t("contextmenu.drawingToolsOptions.horizontalLine"),
                  icon: h(HorizontalLineIcon),
                  onClick: () => ctx.makeOverlay("horizontalStraightLine")
                },
                {
                  label: t("contextmenu.drawingToolsOptions.verticalLine"),
                  icon: h(VerticalLineIcon),
                  onClick: () => ctx.makeOverlay("verticalStraightLine")
                },
                {
                  label: t("contextmenu.drawingToolsOptions.rayLine"),
                  icon: h(RayLineIcon),
                  onClick: () => ctx.makeOverlay("rayLine")
                },
                {
                  label: t("contextmenu.drawingToolsOptions.priceLine"),
                  icon: h(PriceLineIcon),
                  onClick: () => ctx.makeOverlay("priceLine"),
                  divided: true
                },
                {
                  label: t("contextmenu.drawingToolsOptions.priceTunnelLines"),
                  icon: h(PriceTunnelIcon),
                  onClick: () => ctx.makeOverlay("priceChannelLine")
                },
                {
                  label: t("contextmenu.drawingToolsOptions.parallelLines"),
                  icon: h(ParallelLineIcon),
                  onClick: () => ctx.makeOverlay("parallelStraightLine")
                }
              ]
            },
            {
              label: t("contextmenu.drawingToolsOptions.groups.shapes"),
              children: [
                {
                  label: t("contextmenu.drawingToolsOptions.circle"),
                  icon: h(CircleIcon),
                  onClick: () => ctx.makeOverlay("circle")
                },
                {
                  label: t("contextmenu.drawingToolsOptions.rectangle"),
                  icon: h(RectIcon),
                  onClick: () => ctx.makeOverlay("rect")
                }
              ]
            },
            {
              label: t("contextmenu.drawingToolsOptions.groups.waves"),
              children: [
                {
                  label: t("contextmenu.drawingToolsOptions.polyline"),
                  icon: h(PolylineIcon),
                  onClick: () => ctx.makeOverlay("polyline")
                },
                {
                  label: t("contextmenu.drawingToolsOptions.wave3"),
                  icon: h(Wave3Icon),
                  onClick: () => ctx.makeOverlay("threeWaves")
                },
                {
                  label: t("contextmenu.drawingToolsOptions.wave5"),
                  icon: h(Wave5Icon),
                  onClick: () => ctx.makeOverlay("fiveWaves")
                }
              ]
            },
            {
              label: t("contextmenu.drawingToolsOptions.groups.measures"),
              children: [
                {
                  label: t("contextmenu.drawingToolsOptions.profitLossRatio"),
                  icon: h(ProfitLossMeasureIcon),
                  onClick: () => ctx.makeOverlay("profitLossRatio")
                },
                {
                  label: t("contextmenu.drawingToolsOptions.rangeMeasure"),
                  icon: h(RulerIcon),
                  onClick: () => ctx.makeOverlay("rangeMeasure")
                },
                {
                  label: t("contextmenu.drawingToolsOptions.fibonacciLine"),
                  icon: h(FibonacciLineIcon),
                  onClick: () => ctx.makeOverlay("fibonacciLine")
                },
                {
                  label: t("contextmenu.drawingToolsOptions.fibonacciSegment"),
                  icon: h(FibonacciSegementIcon),
                  onClick: () => ctx.makeOverlay("fibonacciSegment")
                }
              ]
            },
            {
              label: t("contextmenu.drawingToolsOptions.text"),
              onClick: () => ctx.makeOverlay("text")
            }
          ]
        },
        {
          label: ctx.isOverlaysVisible() ? t("contextmenu.hideLines") : t("contextmenu.showLines"),
          icon: ctx.isOverlaysVisible() ? h(HideIcon) : h(ShowIcon),
          onClick: () => ctx.toggleOverlaysVisibility()
        },
        {
          label: t("contextmenu.keepDrawing"),
          checked: ctx.isOverlayKeepDrawing(),
          onClick: () => ctx.toggleOverlayKeepDrawing()
        },
        {
          label: t("contextmenu.clearLines"),
          icon: h(TrashCanIcon),
          onClick: () => ctx.clearOverlays(),
          divided: !isMobile
        },
        ...(isMobile
          ? []
          : [
              {
                label: t("contextmenu.lineTrading"),
                icon: h(LighteningIcon),
                children: [
                  {
                    label: t("contextmenu.lineTrade.longPosition"),
                    icon: h(ArrowUpIcon),
                    children: [
                      {
                        label: t("contextmenu.lineTrade.tradingPlan"),
                        icon: h(UpPlanIcon),
                        onClick: () => {
                          if (!tradePanelStore.currentAccountGateway) {
                            message(t("message.selectAnAccountToTrade"), { type: "warning" });
                            return;
                          }
                          ctx.makeLineTrader("long", null);
                        }
                      },
                      {
                        label: t("contextmenu.lineTrade.takeProfit"),
                        icon: h(PushUpIcon),
                        onClick: () => {
                          if (!tradePanelStore.currentAccountGateway) {
                            message(t("message.selectAnAccountToTrade"), { type: "warning" });
                            return;
                          }
                          ctx.makeLineTrader("long", "takeProfit");
                        }
                      },
                      {
                        label: t("contextmenu.lineTrade.stopLoss"),
                        icon: h(PullUpIcon),
                        onClick: () => {
                          if (!tradePanelStore.currentAccountGateway) {
                            message(t("message.selectAnAccountToTrade"), { type: "warning" });
                            return;
                          }
                          ctx.makeLineTrader("long", "stopLoss");
                        }
                      }
                    ]
                  },
                  {
                    label: t("contextmenu.lineTrade.shortPosition"),
                    icon: h(ArrowDownIcon),
                    children: [
                      {
                        label: t("contextmenu.lineTrade.tradingPlan"),
                        icon: h(DownPlanIcon),
                        onClick: () => {
                          if (!tradePanelStore.currentAccountGateway) {
                            message(t("message.selectAnAccountToTrade"), { type: "warning" });
                            return;
                          }
                          ctx.makeLineTrader("short", null);
                        }
                      },
                      {
                        label: t("contextmenu.lineTrade.takeProfit"),
                        icon: h(PushDownIcon),
                        onClick: () => {
                          if (!tradePanelStore.currentAccountGateway) {
                            message(t("message.selectAnAccountToTrade"), { type: "warning" });
                            return;
                          }
                          ctx.makeLineTrader("short", "takeProfit");
                        }
                      },
                      {
                        label: t("contextmenu.lineTrade.stopLoss"),
                        icon: h(PullDownIcon),
                        onClick: () => {
                          if (!tradePanelStore.currentAccountGateway) {
                            message(t("message.selectAnAccountToTrade"), { type: "warning" });
                            return;
                          }
                          ctx.makeLineTrader("short", "stopLoss");
                        }
                      }
                    ]
                  }
                ],
                divided: true
              },
              {
                label: t("contextmenu.toLatest"),
                icon: h(LastIcon),
                onClick: () => chart.scrollToRealTime()
              },
              {
                label: ctx.isFullScreen()
                  ? t("contextmenu.exitFullScreen")
                  : t("contextmenu.fullScreen"),
                icon: ctx.isFullScreen() ? h(ExitFullScreenIcon) : h(FullScreenIcon),
                onClick: () => (ctx.isFullScreen() ? ctx.exitFullScreen() : ctx.enterFullScreen())
              },
              {
                label: t("contextmenu.sourceChart"),
                checked: multichartsStore.sourceChartContext?.getId() === ctx.getId(),
                onClick: () => {
                  if (multichartsStore.sourceChartContext?.getId() === ctx.getId()) {
                    multichartsStore.updateChartSource(null);
                  } else {
                    multichartsStore.updateChartSource(ctx);
                  }
                }
              }
            ])
      ]
    });
  });
}

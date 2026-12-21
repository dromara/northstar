<script setup lang="ts">
/**
 * 复盘K线图：一次性拉取后端 /review/record/chart-context（K线 + 服务端重算的指标序列，ChartVO），
 * 前端只做透传渲染（与模组运行时图表同一模式：指标值作为K线行的扩展字段，calc 恒等透传），
 * 保证「用户所见」与「LLM 总结所得」同源。持仓起止标注使用服务端返回的 openIndex/closeIndex。
 */
import { getCandleToolTip, getTheme } from "@/components/Chart/kline-utils";
import "@/components/Chart/extension";
import "@/components/Chart/i18n";
import reviewApi from "@/api/review";
import { specsFromPreference } from "../indicatorSpecs";
import { mergeIndicatorValues, mountServerIndicators } from "@/utils/serverIndicators";
import { handleIndicatorTooltipIconClick } from "@/utils/indicatorStyleDialog";
import { useReviewChartPreferenceStoreHook } from "@/store/modules/reviewChartPreference";
import { useIndicatorTypesStoreHook } from "@/store/modules/indicatorTypes";
import {
  ActionType,
  dispose,
  init,
  registerOverlay,
  type Chart,
  type KLineData
} from "klinecharts";
import type { ChartContextVO, ModuleDealRecordVO } from "types/northstar";
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from "vue";
import { useI18n } from "vue-i18n";

const props = defineProps<{
  record: ModuleDealRecordVO;
  period: string;
  accountId: string;
  /** 偏好保存后递增，强制图表按新预设重渲染 */
  refreshKey?: number;
}>();

const { t, locale } = useI18n();
const preferenceStore = useReviewChartPreferenceStoreHook();

const container = ref<HTMLElement>();
const loading = ref(false);
const dataAvailable = ref(true);

let chart: Chart | null = null;

/** 三角标记尺寸（像素）：半宽 / 高度 / 与K线的间距 */
const MARK_HALF_WIDTH = 6;
const MARK_HEIGHT = 9;
const MARK_GAP = 3;

/**
 * 开平仓三角标记：按开/平仓动作的方向标注——买入动作（开多、平空）标在K线最低点下方
 * （向上三角），卖出动作（开空、平多）标在K线最高点上方（向下三角）；
 * 开仓为实心三角、平仓为空心三角；颜色随动作方向取图表红涨绿跌配色（extendData.color 传入）。
 */
registerOverlay({
  name: "positionMark",
  totalStep: 1,
  needDefaultPointFigure: false,
  needDefaultXAxisFigure: false,
  needDefaultYAxisFigure: false,
  createPointFigures: ({ coordinates, overlay }) => {
    if (!coordinates.length) return [];
    const { x, y } = coordinates[0];
    const data = (overlay.extendData || {}) as {
      dir?: string;
      isOpen?: boolean;
      color?: string;
    };
    const isLong = data.dir !== "PD_Short";
    const apexY = isLong ? y + MARK_GAP : y - MARK_GAP;
    const baseY = isLong ? y + MARK_GAP + MARK_HEIGHT : y - MARK_GAP - MARK_HEIGHT;
    return [
      {
        type: "polygon",
        attrs: {
          coordinates: [
            { x, y: apexY },
            { x: x - MARK_HALF_WIDTH, y: baseY },
            { x: x + MARK_HALF_WIDTH, y: baseY }
          ]
        },
        styles: {
          style: data.isOpen ? "fill" : "stroke",
          color: data.color,
          borderColor: data.color,
          borderSize: 1.5
        }
      }
    ];
  }
});

const RED = "#D82914";
const GREEN = "#039177";

const upDownColor = () => {
  const preference = preferenceStore.loadPreference();
  const isRedUp =
    (locale.value === "zh" &&
      (preference.klineColorPreference === "followLocale" || !preference.klineColorPreference)) ||
    preference.klineColorPreference === "redUpGreenDown";
  return isRedUp ? { up: RED, down: GREEN } : { up: GREEN, down: RED };
};

const dirColor = (dir: string) => {
  const { up, down } = upDownColor();
  return dir === "PD_Short" ? down : up;
};

const rgbaOf = (hex: string, alpha: number) => {
  const r = parseInt(hex.slice(1, 3), 16);
  const g = parseInt(hex.slice(3, 5), 16);
  const b = parseInt(hex.slice(5, 7), 16);
  return `rgba(${r}, ${g}, ${b}, ${alpha})`;
};

const buildChart = () => {
  if (!container.value) return;
  chart = init(container.value);
  // 应用 KLineCharts locale（components/Chart/i18n 已全局注册 zh/en 语言包，与多图同列同一套）；
  // tooltip 的「品种/周期/时间」等标题键由该 locale 解析
  chart.setLocale(locale.value);
  const { up, down } = upDownColor();
  const theme = getTheme("dark", locale.value);
  chart.setStyles({
    ...theme,
    candle: {
      ...theme.candle,
      bar: {
        upColor: up,
        downColor: down,
        upBorderColor: up,
        downBorderColor: down,
        upWickColor: up,
        downWickColor: down
      }
    },
    indicator: {
      ...theme.indicator,
      // getTheme 的红绿配色取自多图同列偏好，复盘页按自己的配色偏好覆盖指标柱/点
      ohlc: { upColor: up, downColor: down },
      bars: theme.indicator.bars.map(item => ({ ...item, upColor: up, downColor: down })),
      circles: theme.indicator.circles.map(item => ({ ...item, upColor: up, downColor: down }))
    }
  });
  chart.setStyles(getCandleToolTip(props.record.symbol, props.period));
  // 记录中的价格由后端格式化为两位小数，图表精度保持一致
  chart.setPriceVolumePrecision(2, 0);
  // 指标 tooltip 图标：显隐切换 + 样式设置（颜色/线宽，本地缓存跨会话生效）
  chart.subscribeAction(ActionType.OnTooltipIconClick, data => {
    handleIndicatorTooltipIconClick(chart, data);
  });
};

/**
 * 渲染服务端指标：数值并入K线行（字段名 = 指标线名），注册 calc 恒等透传模板后按组挂载。
 * 主图指标固定在 candle_pane，副图指标按组（如 MACD 三线同组）各占一个窗格；
 * 参数编辑统一走复盘偏好对话框，样式（颜色/线宽）经 tooltip 设置图标调整。
 */
const renderIndicators = (ctx: ChartContextVO, rows: KLineData[]) => {
  if (!chart) return;
  mergeIndicatorValues(ctx.chart.indicators, rows);
  mountServerIndicators(chart, ctx.chart.indicators, {
    subPaneId: group => `sub_${group}`
  });
};

const drawPositionOverlays = (ctx: ChartContextVO, data: KLineData[]) => {
  if (!chart || !data.length || !ctx.anchorsMatched) return;
  const { openIndex, closeIndex } = ctx;
  if (openIndex < 0 || closeIndex < openIndex || closeIndex >= data.length) return;
  const openTs = data[openIndex].timestamp;
  const closeTs = data[closeIndex].timestamp;
  const record = props.record;
  const openPrice = parseFloat(record.openPrice);
  const closePrice = parseFloat(record.closePrice);
  const color = dirColor(record.dir);

  // 持仓区间带：盈/亏分色
  const holdingBars = data.filter(item => item.timestamp >= openTs && item.timestamp <= closeTs);
  if (holdingBars.length) {
    const hi = Math.max(...holdingBars.map(item => item.high));
    const lo = Math.min(...holdingBars.map(item => item.low));
    const bandColor =
      record.profit > 0 ? rgbaOf(upDownColor().up, 0.08) : rgbaOf(upDownColor().down, 0.08);
    chart.createOverlay(
      {
        name: "rect",
        lock: true,
        points: [
          { timestamp: openTs, value: hi },
          { timestamp: closeTs, value: lo }
        ],
        styles: { polygon: { color: bandColor, borderColor: "transparent" } }
      },
      "candle_pane"
    );
  }

  // 开平仓连线
  chart.createOverlay(
    {
      name: "segment",
      lock: true,
      points: [
        { timestamp: openTs, value: openPrice },
        { timestamp: closeTs, value: closePrice }
      ],
      styles: { line: { color, size: 3 } }
    },
    "candle_pane"
  );

  // 开平仓三角标记：买入动作（开多、平空）标在K线最低点下方，卖出动作（开空、平多）标在最高点上方；
  // 开仓实心、平仓空心；平仓动作方向与持仓方向相反，颜色随动作方向
  const { up, down } = upDownColor();
  const openIsBuy = record.dir !== "PD_Short";
  const openBar = data[openIndex];
  const closeBar = data[closeIndex];
  chart.createOverlay(
    {
      name: "positionMark",
      lock: true,
      points: [{ timestamp: openTs, value: openIsBuy ? openBar.low : openBar.high }],
      extendData: {
        dir: record.dir,
        isOpen: true,
        color: openIsBuy ? up : down
      }
    },
    "candle_pane"
  );
  chart.createOverlay(
    {
      name: "positionMark",
      lock: true,
      points: [{ timestamp: closeTs, value: openIsBuy ? closeBar.high : closeBar.low }],
      extendData: {
        dir: openIsBuy ? "PD_Short" : "PD_Long",
        isOpen: false,
        color: openIsBuy ? down : up
      }
    },
    "candle_pane"
  );
};

const reload = async () => {
  if (!props.record || !props.period || !props.accountId) return;
  loading.value = true;
  dataAvailable.value = true;
  await nextTick();

  // 指标规格构建依赖服务端指标类型注册表：启动时加载失败（如当时未登录）在此补一次重试，
  // 否则规格为空会导致图表不渲染任何指标
  await useIndicatorTypesStoreHook().load();

  const preference = preferenceStore.loadPreference();
  // 上下文K线数以「当前周期的实际K线根数」计
  const barsBefore = preference.contextBarsBefore ?? 120;
  const barsAfter = preference.contextBarsAfter ?? 20;

  let ctx: ChartContextVO;
  try {
    ctx = await reviewApi.getChartContext({
      accountId: props.accountId,
      openTradeId: props.record.openTradeId,
      closeTradeId: props.record.closeTradeId,
      // chart-context 端点的 interval 走 Interval.fromAlias，需要周期别名（"15m"/"1h"）而非枚举名
      interval: props.period,
      indicators: specsFromPreference(),
      contextBefore: barsBefore,
      contextAfter: barsAfter,
      openTimestamp: props.record.openTimestamp,
      closeTimestamp: props.record.closeTimestamp
    });
  } catch {
    ctx = null;
  }
  loading.value = false;

  if (chart) {
    dispose(chart);
    chart = null;
  }
  const bars = ctx?.chart?.bars ?? [];
  if (!ctx || !ctx.dataAvailable || !bars.length) {
    dataAvailable.value = false;
    return;
  }

  buildChart();
  const data: KLineData[] = bars.map(b => ({
    timestamp: b.timestamp,
    open: b.open,
    high: b.high,
    low: b.low,
    close: b.close,
    volume: b.volume
  }));
  renderIndicators(ctx, data);
  chart.applyNewData(data, false);
  const openIdx = Math.max(ctx.openIndex, 0);
  const closeIdx = Math.min(Math.max(ctx.closeIndex, openIdx), data.length - 1);
  const span = Math.max(closeIdx - openIdx + 1, 1);
  console.log(`复盘K线就绪：共 ${data.length} 根（开仓前 ${openIdx} 根，持仓区间 ${span} 根）`);
  // 视口一次展示全部上下文K线（前N根+持仓区间+后M根），可视数量与预设严格一致；
  // 数据量过大受最小K线宽度限制时，可通过滚轮缩放查看
  const width = container.value?.clientWidth || 800;
  const space = Math.max(2, Math.min(12, Math.floor(width / data.length)));
  chart.setBarSpace(space);
  chart.scrollToDataIndex(data.length - 1, 0);
  drawPositionOverlays(ctx, data);
};

const onResize = () => chart?.resize();

// 容器尺寸变化（如语言切换引发文案换行、侧栏宽度调整）时同步重设画布尺寸，
// 仅监听 window resize 会导致画布保持旧尺寸、图表底部被裁掉
let resizeObserver: ResizeObserver | null = null;

// 语言切换：只更新图表 locale（tooltip 标题等文案由 KLineCharts 语言包即时解析）；
// 开平仓 overlay 文案与红涨绿跌配色在下一次图表重载时才跟随新语言
watch(
  () => locale.value,
  val => chart?.setLocale(val)
);

onMounted(() => {
  window.addEventListener("resize", onResize);
  resizeObserver = new ResizeObserver(onResize);
  if (container.value) resizeObserver.observe(container.value);
  reload();
});

onBeforeUnmount(() => {
  window.removeEventListener("resize", onResize);
  resizeObserver?.disconnect();
  if (chart) {
    dispose(chart);
    chart = null;
  }
});

watch(() => [props.record, props.period, props.refreshKey, props.accountId], reload);
</script>

<template>
  <div v-loading="loading" class="review-chart-wrapper">
    <div ref="container" class="review-chart" />
    <div v-if="!dataAvailable && !loading" class="no-data-tip">
      {{ t("review.noKlineData") }}
    </div>
  </div>
</template>

<style scoped>
.review-chart-wrapper {
  position: relative;
  width: 100%;
  height: 100%;
  min-height: 320px;
}

.review-chart {
  width: 100%;
  height: 100%;
}

.no-data-tip {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--el-text-color-secondary);
  background: var(--el-bg-color);
}
</style>

<script setup lang="ts">
import { ChartSettings } from "types/northstar";
import { ActionType, type Crosshair } from "klinecharts";
import { computed, onMounted, onUnmounted, PropType, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import { useContextMenu } from "../useContextMenu";
import LineSegmentIcon from "@/assets/svg/line_segment.svg?component";
import ParallelLineIcon from "@/assets/svg/parallel_straight_lines.svg?component";
import HideIcon from "@/assets/svg/hide.svg?component";
import PriceLineIcon from "@/assets/svg/price_line.svg?component";
import PriceTunnelIcon from "@/assets/svg/price_tunnel_lines.svg?component";
import ExitFullScreen from "@/assets/svg/exit_screen.svg?component";
import RayLineIcon from "@/assets/svg/ray_line.svg?component";
import RectIcon from "@/assets/svg/rect.svg?component";
import CircleIcon from "@/assets/svg/circle.svg?component";
import ShowIcon from "@/assets/svg/show.svg?component";
import StraightLineIcon from "@/assets/svg/straight_line.svg?component";
import HorizontalLineIcon from "@/assets/svg/horizontal_line.svg?component";
import VerticalLineIcon from "@/assets/svg/vertical_line.svg?component";
import ProfitLossMeasureIcon from "@/assets/svg/profit_loss_measure.svg?component";
import FibonacciLineIcon from "@/assets/svg/fibonacci_line.svg?component";
import FibonacciSegementIcon from "@/assets/svg/fibonacci_segment.svg?component";
import RangeMeasureIcon from "@/assets/svg/ruler_range.svg?component";
import TrashCanIcon from "@/assets/svg/trash_can.svg?component";
import Wave3Icon from "@/assets/svg/wave3.svg?component";
import Wave5Icon from "@/assets/svg/wave5.svg?component";
import BarHandleIcon from "@/assets/svg/bar_handle.svg?component";
import LockKeepDrawingIcon from "@/assets/svg/keep_drawing_lock.svg?component";
import UnlockKeepDrawingIcon from "@/assets/svg/keep_drawing_unlock.svg?component";
import PolylineIcon from "@/assets/svg/polyline.svg?component";
import TextIcon from "@/assets/svg/text.svg?component";
import ScreenshotIcon from "@/assets/svg/screenshot.svg?component";
import { Overlay } from "klinecharts";
import ChartProxy from "../ChartProxy";
import Loading from "./Loading.vue";
import { Period } from "..";
import { useBreakpoints } from "@vueuse/core";
import { useMultichartsStoreHook } from "@/store/modules/multicharts";
import { useTradePanelStoreHook } from "@/store/modules/tradePanel";
import CloneIcon from "@/assets/svg/clone.svg?component";
import UnlockIcon from "@/assets/svg/unlock.svg?component";
import LockIcon from "@/assets/svg/lock.svg?component";
import TrashIcon from "@/assets/svg/trash.svg?component";
import { deviceDetection } from "@pureadmin/utils";

const props = defineProps({
  settings: {
    type: Object as PropType<ChartSettings>,
    default: null
  },
  height: {
    type: String,
    default: undefined
  }
});

const { t, locale } = useI18n();
const multichartsStore = useMultichartsStoreHook();
const tradePanelStore = useTradePanelStoreHook();
const isMobile = deviceDetection();
const chartContainer = ref<HTMLElement>();
const actionBar = ref<HTMLElement>();
const isLoading = ref(false);

// K线信息浮窗数据
const candleInfo = ref<{
  open: number;
  high: number;
  low: number;
  close: number;
  volume: number;
  openInterest?: number;
} | null>({
  open: undefined,
  high: undefined,
  low: undefined,
  close: undefined,
  volume: undefined,
  openInterest: undefined
});
const showCandleInfo = ref(true);
// 浮窗位置：'left' | 'right'，根据十字光标位置动态调整
const candleInfoPosition = ref<"left" | "right">("right");

// 拖动相关状态
const isDragging = ref(false);
const dragOffset = ref({ x: 0, y: 0 });
const actionBarPosition = ref(dragOffset.value);

// actionBar 功能按钮状态
const selectedOverlay = ref<Overlay>();
const currentColor = ref("#1677FF");
const currentLineWidth = ref(2);
const currentFontSize = ref(12);
const currentLineStyle = ref("solid");
const isLocked = ref(false);
const predefineColors = ref([
  "#1677FF",
  "#6161FF",
  "#FFA8A8",
  "#FF6600",
  "#FF1A1A",
  "#DBEB00",
  "#24FF24",
  "#F2D1FA",
  "#00F6FA",
  "#FFFFFF"
]);
const lineStyles = computed(() => {
  return [
    { label: t("multicharts.overlayActionBar.lineStyleVal.solid"), value: "solid", dashArray: "" },
    {
      label: t("multicharts.overlayActionBar.lineStyleVal.dashed"),
      value: "dashed",
      dashArray: "5,5"
    }
  ];
});

const onFontSizeChange = (size: number) => {
  currentFontSize.value = size;
  proxy.updateOverlayStyles(selectedOverlay.value.id);
};

// actionBar 功能方法
const onLineColorChange = (color: string) => {
  currentColor.value = color;
  proxy.updateOverlayStyles(selectedOverlay.value.id);
};

const onLineWidthChange = (width: number) => {
  currentLineWidth.value = width;
  proxy.updateOverlayStyles(selectedOverlay.value.id);
};

const onLineStyleChange = (style: string) => {
  currentLineStyle.value = style;
  proxy.updateOverlayStyles(selectedOverlay.value.id);
};

const toggleLock = () => {
  isLocked.value = !isLocked.value;
  proxy.updateOverlayStyles(selectedOverlay.value.id);
};

const cloneOverlay = () => {
  proxy.cloneOverlay();
};

const removeOverlay = () => {
  proxy.removeOverlay(selectedOverlay.value.id);
};

const currentPeriod = ref(props.settings.period);
const currentLine = ref("segment");
const currentParallel = ref("parallelStraightLine");
const currentShape = ref("rect");
const currentWave = ref("polyline");
const currentMeasure = ref("fibonacciLine");
const isFullScreen = ref(false);
const keepDrawing = ref(false);

let proxy: ChartProxy = null;
const overlayVisibility = ref(true);

// 暴露给父组件（AI行情分析页捕获图表快照等场景）
defineExpose({
  getChartProxy: () => proxy
});
watch(
  () => locale.value,
  val => {
    proxy.setLocale(val);
  }
);

watch(
  () => isFullScreen.value,
  val => {
    if (val) {
      keepDrawing.value = proxy.isOverlayKeepDrawing();
    }
  }
);

watch(
  () => tradePanelStore.currentAccountGateway,
  () => proxy.loadLineTraders()
);

watch(
  () => tradePanelStore.completedLineTrader,
  id => proxy.removeLineTrader(id)
);

watch(
  () => tradePanelStore.activeLineTrader,
  id => proxy.activateLineTrader(id)
);

watch(
  () => tradePanelStore.showHistoricalPosition,
  val => {
    if (val) {
      proxy.makePositionLine();
    } else {
      proxy.clearPositionLine();
    }
  }
);

// 初始位置在屏幕正中间（div中心点 = 屏幕中心点）
const getInitialCenterPosition = () => ({
  x: Math.max(
    chartContainer.value.offsetLeft,
    chartContainer.value.offsetLeft + chartContainer.value.clientWidth / 2 - 150
  ),
  y: Math.max(chartContainer.value.offsetTop, chartContainer.value.offsetTop + 40)
});

let handleMouseMove: ((e: MouseEvent) => void) | null = null;

onMounted(() => {
  // 设置 actionBar 初始位置（chartContainer 正中间）
  if (actionBar.value && chartContainer.value) {
    const centerPos = getInitialCenterPosition();
    actionBarPosition.value = centerPos;
    actionBar.value.style.left = `${centerPos.x}px`;
    actionBar.value.style.top = `${centerPos.y}px`;
  }
  proxy = new ChartProxy(
    {
      isFullScreen,
      isLoading,
      chartContainer,
      period: currentPeriod
    },
    props.settings!
  );
  proxy.setLocale(locale.value);
  proxy.setOverlayActionVO({
    color: currentColor,
    lineStyle: currentLineStyle,
    lineWidth: currentLineWidth,
    isLocked: isLocked,
    fontSize: currentFontSize,
    overlay: selectedOverlay
  });
  useContextMenu(proxy);

  const isMobile = deviceDetection();

  if (isMobile) {
    // 订阅十字光标变化事件
    proxy.getChart().subscribeAction(ActionType.OnCrosshairChange, (crosshair: Crosshair) => {
      if (crosshair && chartContainer.value) {
        // 获取图表容器的宽度
        const containerWidth = chartContainer.value.clientWidth;
        // 使用 realX 获取十字光标的 X 坐标（相对于图表区域）
        const crosshairX = crosshair.realX ?? crosshair.x ?? 0;
        // 判断十字光标在屏幕的左侧还是右侧
        // 如果在左侧（x < 容器宽度/2），浮窗显示在右上角
        // 如果在右侧（x >= 容器宽度/2），浮窗显示在左上角
        candleInfoPosition.value = crosshairX < containerWidth / 2 ? "right" : "left";
        candleInfo.value.close = crosshair.kLineData.close;
        candleInfo.value.high = crosshair.kLineData.high;
        candleInfo.value.low = crosshair.kLineData.low;
        candleInfo.value.open = crosshair.kLineData.open;
        candleInfo.value.openInterest = crosshair.kLineData.oi;
        candleInfo.value.volume = crosshair.kLineData.volume;
      }
    });

    // 使用鼠标移动事件作为备选，确保浮窗位置始终根据鼠标位置更新
    handleMouseMove = (e: MouseEvent) => {
      if (chartContainer.value) {
        const rect = chartContainer.value.getBoundingClientRect();
        const mouseX = e.clientX - rect.left;
        const containerWidth = rect.width;
        candleInfoPosition.value = mouseX < containerWidth / 2 ? "right" : "left";
      }
    };
    chartContainer.value?.addEventListener("mousemove", handleMouseMove);
  }

  overlayVisibility.value = proxy.isOverlaysVisible();
  keepDrawing.value = proxy.isOverlayKeepDrawing();

  if (tradePanelStore.currentAccountGateway) {
    proxy.loadLineTraders();
  }
});

onUnmounted(() => {
  // 移除鼠标移动事件监听
  if (handleMouseMove && chartContainer.value) {
    chartContainer.value.removeEventListener("mousemove", handleMouseMove);
  }
  proxy.destroy();
});

// 开始拖动
const startDrag = (e: MouseEvent) => {
  if (!actionBar.value || !chartContainer.value) return;
  isDragging.value = true;
  const containerRect = chartContainer.value.getBoundingClientRect();
  // 计算鼠标相对于 actionBar 左上角的偏移（使用相对于容器的坐标）
  const actionBarLeft = actionBarPosition.value.x;
  const actionBarTop = actionBarPosition.value.y;
  const mouseRelativeX = e.clientX - containerRect.left;
  const mouseRelativeY = e.clientY - containerRect.top;
  dragOffset.value = {
    x: mouseRelativeX - actionBarLeft,
    y: mouseRelativeY - actionBarTop
  };
  document.addEventListener("mousemove", onDrag);
  document.addEventListener("mouseup", stopDrag);
};

// 拖动中
const onDrag = (e: MouseEvent) => {
  if (!isDragging.value || !actionBar.value || !chartContainer.value) return;

  const containerRect = chartContainer.value.getBoundingClientRect();
  const barWidth = actionBar.value.clientWidth;
  const barHeight = actionBar.value.clientHeight;

  // 计算相对于 chartContainer 的新位置
  const newX = e.clientX - containerRect.left - dragOffset.value.x;
  const newY = e.clientY - containerRect.top - dragOffset.value.y;

  // 限制在 chartContainer 范围内（使用相对坐标）
  const maxX = chartContainer.value.offsetLeft + containerRect.width - barWidth;
  const maxY = chartContainer.value.offsetTop + containerRect.height - barHeight;

  const finalX = Math.max(chartContainer.value.offsetLeft, Math.min(newX, maxX));
  const finalY = Math.max(chartContainer.value.offsetTop, Math.min(newY, maxY));

  actionBarPosition.value = { x: finalX, y: finalY };
  actionBar.value.style.left = `${finalX}px`;
  actionBar.value.style.top = `${finalY}px`;
};

// 停止拖动
const stopDrag = () => {
  isDragging.value = false;
  document.removeEventListener("mousemove", onDrag);
  document.removeEventListener("mouseup", stopDrag);
};

const onPeriodChange = period => {
  const periods: Period[] = proxy.getPeriods();
  const item: Period = periods.find(item => item.text === period);
  proxy.setPeriod(item);
};

const onLineChange = (line: string) => {
  currentLine.value = line;
  proxy.makeOverlay(line);
};

const onParallelChange = (parallel: string) => {
  currentParallel.value = parallel;
  proxy.makeOverlay(parallel);
};

const onShapeChange = (shape: string) => {
  currentShape.value = shape;
  proxy.makeOverlay(shape);
};

const onWaveChange = (wave: string) => {
  currentWave.value = wave;
  proxy.makeOverlay(wave);
};

const onMeasureChange = (measure: string) => {
  currentMeasure.value = measure;
  proxy.makeOverlay(measure);
};

const makeTextOverlay = () => {
  proxy.makeOverlay("text");
};

const toggleOverlayVisibility = () => {
  proxy.toggleOverlaysVisibility();
  overlayVisibility.value = proxy.isOverlaysVisible();
};

const clearOverlay = () => {
  proxy.clearOverlays();
};

const toggleKeepDrawing = () => {
  proxy.toggleOverlayKeepDrawing();
  keepDrawing.value = proxy.isOverlayKeepDrawing();
};

const exitFullScreen = () => {
  proxy.exitFullScreen();
};

const takeScreenshot = () => {
  proxy.takeScreenshot();
};

const { greater } = useBreakpoints({ sm: 1750 });

const enoughSpace = greater("sm");

watch(
  () => multichartsStore.focusTimestamp,
  val => proxy?.scrollTo(val)
);
</script>

<template>
  <div
    ref="chartContainer"
    class="kline-container"
    :class="`${isFullScreen ? 'fullScreen' : ''} ${isMobile ? 'relative' : ''}`"
    :style="{ height: isFullScreen ? undefined : props?.height }"
  >
    <div v-if="isFullScreen" class="w-[55%] absolute right-0 border-white z-50 widget-bar flex">
      <div id="menuBar" class="h-full py-1 px-2 flex">
        <el-button
          text
          size="small"
          :title="t('contextmenu.exitFullScreen')"
          @click="exitFullScreen"
          ><ExitFullScreen width="24"
        /></el-button>

        <el-dropdown :show-timeout="1000">
          <el-button
            v-if="currentLine === 'segment'"
            text
            size="small"
            :title="t('contextmenu.drawingToolsOptions.lineSegment')"
            @click="onLineChange('segment')"
            ><LineSegmentIcon width="24"
          /></el-button>
          <el-button
            v-if="currentLine === 'straightLine'"
            text
            size="small"
            :title="t('contextmenu.drawingToolsOptions.straightLine')"
            @click="onLineChange('straightLine')"
            ><StraightLineIcon width="24"
          /></el-button>
          <el-button
            v-if="currentLine === 'horizontalStraightLine'"
            text
            size="small"
            :title="t('contextmenu.drawingToolsOptions.horizontalLine')"
            @click="onLineChange('horizontalStraightLine')"
            ><HorizontalLineIcon width="24"
          /></el-button>
          <el-button
            v-if="currentLine === 'verticalStraightLine'"
            text
            size="small"
            :title="t('contextmenu.drawingToolsOptions.verticalLine')"
            @click="onLineChange('verticalStraightLine')"
            ><VerticalLineIcon width="24"
          /></el-button>
          <el-button
            v-if="currentLine === 'rayLine'"
            text
            size="small"
            :title="t('contextmenu.drawingToolsOptions.rayLine')"
            @click="onLineChange('rayLine')"
            ><RayLineIcon width="24"
          /></el-button>
          <el-button
            v-if="currentLine === 'priceLine'"
            text
            size="small"
            :title="t('contextmenu.drawingToolsOptions.priceLine')"
            @click="onLineChange('priceLine')"
            ><PriceLineIcon width="24"
          /></el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item @click="onLineChange('segment')">
                <LineSegmentIcon width="24" />
                <span class="indent-1">{{ t("contextmenu.drawingToolsOptions.lineSegment") }}</span>
              </el-dropdown-item>
              <el-dropdown-item @click="onLineChange('straightLine')">
                <StraightLineIcon width="24" />
                <span class="indent-1">{{
                  t("contextmenu.drawingToolsOptions.straightLine")
                }}</span>
              </el-dropdown-item>
              <el-dropdown-item @click="onLineChange('horizontalStraightLine')">
                <HorizontalLineIcon width="24" />
                <span class="indent-1">{{
                  t("contextmenu.drawingToolsOptions.horizontalLine")
                }}</span>
              </el-dropdown-item>
              <el-dropdown-item @click="onLineChange('verticalStraightLine')">
                <VerticalLineIcon width="24" />
                <span class="indent-1">{{
                  t("contextmenu.drawingToolsOptions.verticalLine")
                }}</span>
              </el-dropdown-item>
              <el-dropdown-item @click="onLineChange('rayLine')">
                <RayLineIcon width="24" />
                <span class="indent-1">{{ t("contextmenu.drawingToolsOptions.rayLine") }}</span>
              </el-dropdown-item>
              <el-dropdown-item @click="onLineChange('priceLine')">
                <PriceLineIcon width="24" />
                <span class="indent-1">{{ t("contextmenu.drawingToolsOptions.priceLine") }}</span>
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        <el-dropdown :show-timeout="1000">
          <el-button
            v-if="currentParallel === 'parallelStraightLine'"
            text
            size="small"
            :title="t('contextmenu.drawingToolsOptions.parallelLines')"
            @click="onParallelChange('parallelStraightLine')"
            ><ParallelLineIcon width="24"
          /></el-button>
          <el-button
            v-if="currentParallel === 'priceChannelLine'"
            text
            size="small"
            :title="t('contextmenu.drawingToolsOptions.priceTunnelLines')"
            @click="onParallelChange('priceChannelLine')"
            ><PriceTunnelIcon width="24"
          /></el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item @click="onParallelChange('parallelStraightLine')">
                <ParallelLineIcon width="24" />
                <span class="indent-1">{{
                  t("contextmenu.drawingToolsOptions.parallelLines")
                }}</span>
              </el-dropdown-item>
              <el-dropdown-item @click="onParallelChange('priceChannelLine')">
                <PriceTunnelIcon width="24" />
                <span class="indent-1">{{
                  t("contextmenu.drawingToolsOptions.priceTunnelLines")
                }}</span>
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        <el-dropdown :show-timeout="1000">
          <el-button
            v-if="currentShape === 'rect'"
            text
            size="small"
            :title="t('contextmenu.drawingToolsOptions.rectangle')"
            @click="onShapeChange('rect')"
            ><RectIcon width="20"
          /></el-button>
          <el-button
            v-if="currentShape === 'circle'"
            text
            size="small"
            :title="t('contextmenu.drawingToolsOptions.circle')"
            @click="onShapeChange('circle')"
            ><CircleIcon width="20"
          /></el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item @click="onShapeChange('rect')">
                <RectIcon width="24" />
                <span class="indent-1">{{ t("contextmenu.drawingToolsOptions.rectangle") }}</span>
              </el-dropdown-item>
              <el-dropdown-item @click="onShapeChange('circle')">
                <CircleIcon width="24" />
                <span class="indent-1">{{ t("contextmenu.drawingToolsOptions.circle") }}</span>
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        <el-dropdown :show-timeout="1000">
          <el-button
            v-if="currentWave === 'polyline'"
            text
            size="small"
            :title="t('contextmenu.drawingToolsOptions.polyline')"
            @click="onWaveChange('polyline')"
            ><PolylineIcon width="24"
          /></el-button>
          <el-button
            v-if="currentWave === 'threeWaves'"
            text
            size="small"
            :title="t('contextmenu.drawingToolsOptions.wave3')"
            @click="onWaveChange('threeWaves')"
            ><Wave3Icon width="24"
          /></el-button>
          <el-button
            v-if="currentWave === 'fiveWaves'"
            text
            size="small"
            :title="t('contextmenu.drawingToolsOptions.wave5')"
            @click="onWaveChange('fiveWaves')"
            ><Wave5Icon width="24"
          /></el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item @click="onWaveChange('threeWaves')">
                <Wave3Icon width="24" />
                <span class="indent-1">{{ t("contextmenu.drawingToolsOptions.wave3") }}</span>
              </el-dropdown-item>
              <el-dropdown-item @click="onWaveChange('fiveWaves')">
                <Wave5Icon width="24" />
                <span class="indent-1">{{ t("contextmenu.drawingToolsOptions.wave5") }}</span>
              </el-dropdown-item>
              <el-dropdown-item @click="onWaveChange('polyline')">
                <PolylineIcon width="24" />
                <span class="indent-1">{{ t("contextmenu.drawingToolsOptions.polyline") }}</span>
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        <el-dropdown :show-timeout="1000">
          <el-button
            v-if="currentMeasure === 'fibonacciLine'"
            text
            size="small"
            :title="t('contextmenu.drawingToolsOptions.fibonacciLine')"
            @click="onMeasureChange('fibonacciLine')"
            ><FibonacciLineIcon width="24"
          /></el-button>
          <el-button
            v-if="currentMeasure === 'fibonacciSegment'"
            text
            size="small"
            :title="t('contextmenu.drawingToolsOptions.fibonacciSegment')"
            @click="onMeasureChange('fibonacciSegment')"
            ><FibonacciSegementIcon width="24"
          /></el-button>
          <el-button
            v-if="currentMeasure === 'profitLossRatio'"
            text
            size="small"
            :title="t('contextmenu.drawingToolsOptions.profitLossRatio')"
            @click="onMeasureChange('profitLossRatio')"
            ><ProfitLossMeasureIcon width="20"
          /></el-button>
          <el-button
            v-if="currentMeasure === 'rangeMeasure'"
            text
            size="small"
            :title="t('contextmenu.drawingToolsOptions.rangeMeasure')"
            @click="onMeasureChange('rangeMeasure')"
            ><RangeMeasureIcon width="24"
          /></el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item @click="onMeasureChange('fibonacciLine')">
                <FibonacciLineIcon width="24" />
                <span class="indent-1">{{
                  t("contextmenu.drawingToolsOptions.fibonacciLine")
                }}</span>
              </el-dropdown-item>
              <el-dropdown-item @click="onMeasureChange('fibonacciSegment')">
                <FibonacciSegementIcon width="24" />
                <span class="indent-1">{{
                  t("contextmenu.drawingToolsOptions.fibonacciSegment")
                }}</span>
              </el-dropdown-item>
              <el-dropdown-item @click="onMeasureChange('profitLossRatio')">
                <ProfitLossMeasureIcon width="24" />
                <span class="indent-1">{{
                  t("contextmenu.drawingToolsOptions.profitLossRatio")
                }}</span>
              </el-dropdown-item>
              <el-dropdown-item @click="onMeasureChange('rangeMeasure')">
                <RangeMeasureIcon width="24" />
                <span class="indent-1">{{
                  t("contextmenu.drawingToolsOptions.rangeMeasure")
                }}</span>
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        <el-button
          text
          size="small"
          :title="t('contextmenu.drawingToolsOptions.text')"
          @click="makeTextOverlay"
          ><TextIcon width="24"
        /></el-button>
        <el-button
          v-if="!overlayVisibility"
          text
          size="small"
          :title="t('contextmenu.showLines')"
          @click="toggleOverlayVisibility"
          ><ShowIcon width="24"
        /></el-button>
        <el-button
          v-if="overlayVisibility"
          text
          size="small"
          :title="t('contextmenu.hideLines')"
          @click="toggleOverlayVisibility"
          ><HideIcon width="24"
        /></el-button>
        <el-button
          v-if="keepDrawing"
          text
          size="small"
          style="color: black; background-color: var(--el-button-text-color)"
          :title="t('contextmenu.keepDrawing')"
          @click="toggleKeepDrawing"
          ><LockKeepDrawingIcon width="24"
        /></el-button>
        <el-button
          v-if="!keepDrawing"
          text
          size="small"
          :title="t('contextmenu.keepDrawing')"
          @click="toggleKeepDrawing"
          ><UnlockKeepDrawingIcon width="24"
        /></el-button>
        <el-button text size="small" :title="t('contextmenu.clearLines')" @click="clearOverlay"
          ><TrashCanIcon width="24"
        /></el-button>
        <el-button text size="small" :title="t('contextmenu.screenshot')" @click="takeScreenshot"
          ><ScreenshotIcon width="24"
        /></el-button>
        <el-dropdown v-if="!enoughSpace">
          <el-button v-if="currentPeriod === '1m'" text size="small" type="primary">1m</el-button>
          <el-button v-if="currentPeriod === '3m'" text size="small" type="primary">3m</el-button>
          <el-button v-if="currentPeriod === '5m'" text size="small" type="primary">5m</el-button>
          <el-button v-if="currentPeriod === '10m'" text size="small" type="primary">10m</el-button>
          <el-button v-if="currentPeriod === '15m'" text size="small" type="primary">15m</el-button>
          <el-button v-if="currentPeriod === '30m'" text size="small" type="primary">30m</el-button>
          <el-button v-if="currentPeriod === '1h'" text size="small" type="primary">1h</el-button>
          <el-button v-if="currentPeriod === '2h'" text size="small" type="primary">2h</el-button>
          <el-button v-if="currentPeriod === '4h'" text size="small" type="primary">4h</el-button>
          <el-button v-if="currentPeriod === '1d'" text size="small" type="primary">D</el-button>
          <el-button v-if="currentPeriod === '1wk'" text size="small" type="primary">W</el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item @click="onPeriodChange('1m')"> 1m </el-dropdown-item>
              <el-dropdown-item @click="onPeriodChange('3m')"> 3m </el-dropdown-item>
              <el-dropdown-item @click="onPeriodChange('5m')"> 5m </el-dropdown-item>
              <el-dropdown-item @click="onPeriodChange('10m')"> 10m </el-dropdown-item>
              <el-dropdown-item @click="onPeriodChange('15m')"> 15m </el-dropdown-item>
              <el-dropdown-item @click="onPeriodChange('30m')"> 30m </el-dropdown-item>
              <el-dropdown-item @click="onPeriodChange('1h')"> 1h </el-dropdown-item>
              <el-dropdown-item @click="onPeriodChange('2h')"> 2h </el-dropdown-item>
              <el-dropdown-item @click="onPeriodChange('4h')"> 4h </el-dropdown-item>
              <el-dropdown-item @click="onPeriodChange('1d')"> D </el-dropdown-item>
              <el-dropdown-item @click="onPeriodChange('1wk')"> W </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
      <div v-if="enoughSpace" id="periodBar" class="h-full py-1 px-2 flex">
        <el-button
          text
          size="small"
          :type="currentPeriod === '1m' ? 'primary' : ''"
          @click="onPeriodChange('1m')"
          >1m</el-button
        >
        <el-button
          text
          size="small"
          :type="currentPeriod === '3m' ? 'primary' : ''"
          @click="onPeriodChange('3m')"
          >3m</el-button
        >
        <el-button
          text
          size="small"
          :type="currentPeriod === '5m' ? 'primary' : ''"
          @click="onPeriodChange('5m')"
          >5m</el-button
        >
        <el-button
          text
          size="small"
          :type="currentPeriod === '10m' ? 'primary' : ''"
          @click="onPeriodChange('10m')"
          >10m</el-button
        >
        <el-button
          text
          size="small"
          :type="currentPeriod === '15m' ? 'primary' : ''"
          @click="onPeriodChange('15m')"
          >15m</el-button
        >
        <el-button
          text
          size="small"
          :type="currentPeriod === '30m' ? 'primary' : ''"
          @click="onPeriodChange('30m')"
          >30m</el-button
        >
        <el-button
          text
          size="small"
          :type="currentPeriod === '1h' ? 'primary' : ''"
          @click="onPeriodChange('1h')"
          >1h</el-button
        >
        <el-button
          text
          size="small"
          :type="currentPeriod === '2h' ? 'primary' : ''"
          @click="onPeriodChange('2h')"
          >2h</el-button
        >
        <el-button
          text
          size="small"
          :type="currentPeriod === '4h' ? 'primary' : ''"
          @click="onPeriodChange('4h')"
          >4h</el-button
        >
        <el-button
          text
          size="small"
          :type="currentPeriod === '1d' ? 'primary' : ''"
          @click="onPeriodChange('1d')"
          >D</el-button
        >
        <el-button
          text
          size="small"
          :type="currentPeriod === '1wk' ? 'primary' : ''"
          @click="onPeriodChange('1wk')"
          >W</el-button
        >
      </div>
    </div>
    <div
      v-show="!!selectedOverlay"
      id="overlayActionBar"
      ref="actionBar"
      class="overlay-action-bar flex"
    >
      <div class="p-2 flex items-center justify-center cursor-move" @mousedown="startDrag">
        <BarHandleIcon style="color: grey" />
      </div>
      <div class="flex items-center gap-1 px-1">
        <!-- 画线宽度 -->
        <el-dropdown
          v-if="selectedOverlay?.name !== 'text'"
          :show-timeout="100"
          @command="onLineWidthChange"
        >
          <el-button text size="small" :title="t('multicharts.overlayActionBar.lineWidth')"
            ><div class="flex items-center gap-2">
              <div
                :style="{
                  width: '20px',
                  height: currentLineWidth + 'px',
                  backgroundColor: currentColor
                }"
              />
              <span>{{ currentLineWidth }}px</span>
            </div></el-button
          >
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item
                v-for="width in [1, 2, 3, 4, 5]"
                :key="width"
                :command="width"
                :class="{ 'is-active': currentLineWidth === width }"
              >
                <div class="flex items-center gap-2">
                  <div
                    :style="{ width: '20px', height: width + 'px', backgroundColor: currentColor }"
                  />
                  <span>{{ width }}px</span>
                </div>
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        <!-- 画线样式 -->
        <el-dropdown
          v-if="selectedOverlay?.name !== 'text'"
          :show-timeout="100"
          @command="onLineStyleChange"
        >
          <el-button text size="small" :title="t('multicharts.overlayActionBar.lineStyle')"
            ><div class="flex items-center gap-2">
              <svg width="25" height="10">
                <line
                  x1="0"
                  y1="5"
                  x2="30"
                  y2="5"
                  :stroke="currentColor"
                  stroke-width="2"
                  :stroke-dasharray="currentLineStyle"
                />
              </svg></div
          ></el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item
                v-for="style in lineStyles"
                :key="style.value"
                :command="style.value"
                :class="{ 'is-active': currentLineStyle === style.value }"
              >
                <div class="flex items-center gap-2">
                  <svg width="25" height="10">
                    <line
                      x1="0"
                      y1="5"
                      x2="30"
                      y2="5"
                      :stroke="currentColor"
                      stroke-width="2"
                      :stroke-dasharray="style.dashArray"
                    />
                  </svg>
                  <span>{{ style.label }}</span>
                </div>
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        <!-- 画线颜色 -->
        <el-color-picker
          v-model="currentColor"
          size="small"
          :predefine="predefineColors"
          :title="t('multicharts.overlayActionBar.color')"
          @change="onLineColorChange"
        />
        <!-- 文字大小 -->
        <el-dropdown
          v-if="selectedOverlay?.name === 'text'"
          :show-timeout="100"
          @command="onFontSizeChange"
        >
          <el-button text size="small" :title="t('multicharts.overlayActionBar.fontSize')"
            ><div class="flex items-center gap-2">
              <span>{{ currentFontSize }}px</span>
            </div></el-button
          >
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item
                v-for="size in [12, 14, 16, 20, 24, 28, 36]"
                :key="size"
                :command="size"
                :class="{ 'is-active': currentFontSize === size }"
              >
                <div class="flex items-center gap-2">
                  <span>{{ size }}px</span>
                </div>
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        <!-- 锁定/解锁 -->
        <el-button
          text
          size="small"
          :title="
            isLocked
              ? t('multicharts.overlayActionBar.unlock')
              : t('multicharts.overlayActionBar.lock')
          "
          @click="toggleLock"
        >
          <LockIcon v-if="isLocked" />
          <UnlockIcon v-else />
        </el-button>
        <!-- 克隆 -->
        <el-button
          id="btnCloneOverlay"
          text
          size="small"
          :title="t('multicharts.overlayActionBar.clone')"
          :disabled="selectedOverlay?.name.startsWith('polyline')"
          @click="cloneOverlay"
        >
          <CloneIcon />
        </el-button>
        <!-- 移除 -->
        <el-button
          id="btnRemoveOverlay"
          text
          size="small"
          :title="t('multicharts.overlayActionBar.remove')"
          @click="removeOverlay"
        >
          <TrashIcon />
        </el-button>
      </div>
    </div>
    <Loading v-if="isLoading" />
    <!-- K线信息浮窗 -->
    <div
      v-if="showCandleInfo && candleInfo.volume"
      class="candle-info-float"
      :class="candleInfoPosition"
    >
      <div class="candle-row">
        <span class="candle-label">{{ t("multicharts.candleInfo.open") }}</span>
        <span class="candle-value">{{ candleInfo?.open }}</span>
      </div>
      <div class="candle-row">
        <span class="candle-label">{{ t("multicharts.candleInfo.high") }}</span>
        <span class="candle-value">{{ candleInfo?.high }}</span>
      </div>
      <div class="candle-row">
        <span class="candle-label">{{ t("multicharts.candleInfo.low") }}</span>
        <span class="candle-value">{{ candleInfo?.low }}</span>
      </div>
      <div class="candle-row">
        <span class="candle-label">{{ t("multicharts.candleInfo.close") }}</span>
        <span class="candle-value">{{ candleInfo?.close }}</span>
      </div>
      <div class="candle-row">
        <span class="candle-label">{{ t("multicharts.candleInfo.volume") }}</span>
        <span class="candle-value">{{ candleInfo?.volume }}</span>
      </div>
      <div v-if="candleInfo?.openInterest" class="candle-row">
        <span class="candle-label">{{ t("multicharts.candleInfo.openInterest") }}</span>
        <span class="candle-value">{{ candleInfo?.openInterest }}</span>
      </div>
    </div>
  </div>
</template>
<style>
.fullScreen {
  position: fixed;
  top: 0;
  left: 0;
  z-index: 1000;
  width: 100vw;
  height: 100vh !important;
  background-color: #202020;
}

.kline-container {
  overflow: hidden;
}

.kline-container .el-overlay {
  position: absolute !important;
}

.kline-container .el-overlay-message-box {
  position: absolute !important;
}

.widget-button {
  z-index: 999;
  padding: 4px;
  font-family: var(--el-font-family);
  line-height: 20px;
  color: var(--el-font-color);
  cursor: pointer;
}

.widget-bar .el-button + .el-button {
  margin: 0;
}

.widget-bar {
  min-width: 460px;
  max-width: calc(100vw - 800px);
  background-color: rgb(60 60 60 / 50%);
}

.icon-icon-invisible::before {
  color: #fff;
  content: "\e901";
}

.icon-icon-setting::before {
  color: #fff;
  content: "\e902";
}

.icon-icon-visible::before {
  color: #fff;
  content: "\e903";
}

.input-textarea {
  box-sizing: border-box;
  min-width: 100px;
  max-width: 100%;
  padding: 0 5px;
  overflow-x: hidden;
  white-space: nowrap;
  resize: none;
}

.overlay-action-bar {
  position: absolute;
  top: 100px;
  left: 100px;
  z-index: 999;
  display: flex;
  height: 30px;
  user-select: none;
  background-color: #303030;
  border-radius: 5px;
}

.overlay-action-bar .el-button {
  padding: 5px 6px;
  margin-left: 0;
}

/* K线信息浮窗 - 根据十字光标位置动态调整左右位置以避免遮挡 */
.candle-info-float {
  position: absolute;
  top: 0;
  z-index: 50;
  min-width: 90px;
  padding: 6px 10px;
  font-size: 12px;
  line-height: 1.5;
  pointer-events: none;
  background: rgb(32 32 32 / 50%);
  backdrop-filter: blur(4px);
  border: 1px solid #444;
}

.candle-info-float.left {
  right: auto;
}

.candle-info-float.right {
  right: 0;
  left: auto;
}

.candle-row {
  display: flex;
  gap: 12px;
  justify-content: space-between;
}

.candle-label {
  color: #888;
}

.candle-value {
  font-family: "Roboto Mono", monospace;
  font-weight: 500;
  color: #fff;
}
</style>

import type { Chart, KLineData, Overlay } from "klinecharts";
import type {
  BarDataListener,
  ContractSimpleInfo,
  ChartVO as ServerChartVO,
  IndicatorSpec
} from "types/northstar";
import ChartComponent from "./src/index.vue";
import type { Ref } from "vue";

export interface Period {
  multiplier: number;
  timespan: string;
  text: string;
}

export type DatafeedSubscribeCallback = (data: KLineData) => void;

export interface Datafeed {
  searchSymbols(search?: string): Promise<ContractSimpleInfo[]>;
  /**
   * 图表数据（K线 + 服务端按指标规格重算的指标序列，与交易复盘同一口径）。
   * 指标数值由服务端计算，前端只做透传渲染。
   */
  getChartData(
    contract: ContractSimpleInfo,
    period: Period,
    from: number,
    to: number
  ): Promise<ServerChartVO>;
  subscribe(
    contract: ContractSimpleInfo,
    period: Period,
    callback: DatafeedSubscribeCallback
  ): void;
  unsubscribe(contract: ContractSimpleInfo, period: Period): void;
}

export interface ChartContext {
  getId(): number;
  getContainer(): HTMLElement;
  getChart(): Chart;
  getDatafeed(): Datafeed & BarDataListener;
  getContract(): ContractSimpleInfo;
  getPeriods(): Period[];
  setPeriod(period: Period): void;
  getPeriod(): Period;
  getSupportedMainIndicators(): string[];
  getSupportedSubIndicators(): string[];
  /** 当前生效的指标规格（名称 + 参数，服务端据此重算指标序列） */
  getIndicatorSpecs(): IndicatorSpec[];
  /** 当前挂载的主/副图指标名称（指标选项名，如 MA/BOLL/MACD） */
  getActiveIndicators(): { main: string[]; sub: string[] };
  /** 增删指标（按最新规格重新拉取服务端指标序列并重挂载） */
  toggleIndicator(name: string, isMain: boolean): void;
  /** 按最新指标规格刷新服务端指标序列（参数/样式变更、K线收盘后调用） */
  refreshIndicators(): void;
  setLocale(locale: string): void;
  destroy(): void;
  enterFullScreen(): void;
  exitFullScreen(): void;
  isFullScreen(): boolean;
  makeOverlay(name: string): void;
  removeOverlay(id: string, useCommand: boolean): void;
  toggleOverlaysVisibility(): void;
  isOverlaysVisible(): boolean;
  toggleOverlayKeepDrawing(): void;
  isOverlayKeepDrawing(): boolean;
  updateOverlayStyles(id: string): void;
  clearOverlays(useCommand?: boolean): void;
  cloneOverlay(): void;
  isDrawingOverlay(): boolean;

  takeScreenshot(): void;
  makeLineTrader(dir: string, type: string): void;
  activateLineTrader(id: string): void;
  removeLineTrader(id: string): void;
  loadLineTraders(): void;
  scrollTo(timestamp: number): void;
  setOverlayActionVO(vo: OverlayActionBarVO): void;
}

export interface OverlayActionBarVO {
  isLocked: Ref<boolean>;
  color: Ref<string>;
  lineWidth: Ref<number>;
  lineStyle: Ref<string>;
  fontSize: Ref<number>;
  overlay: Ref<Overlay>;
}

export interface ChartVO {
  chartContainer: Ref<HTMLElement>;
  isLoading: Ref<boolean>;
  isFullScreen: Ref<boolean>;
  period: Ref<string>;
}

export interface Locales {
  time: string;
  open: string;
  high: string;
  low: string;
  close: string;
  volume: string;
  change: string;
  turnover: string;
  [key: string]: string;
}

export default ChartComponent;

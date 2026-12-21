import {
  ActionType,
  type Chart,
  type Coordinate,
  dispose,
  init,
  type KLineData,
  LineType,
  type LoadDataParams,
  type Overlay,
  type OverlayCreate,
  type OverlayEvent,
  type OverlayStyle,
  type Point,
  registerOverlay,
  utils
} from "klinecharts";

// ========== 命令模式相关接口和类 ==========

/**
 * 命令接口
 */
interface Command {
  execute(): void;
  undo(): void;
  getDescription(): string;
}

/**
 * 命令历史管理器
 */
class CommandHistory {
  private history: Command[] = [];
  private currentIndex: number = -1;
  private maxSize: number = 50; // 最大历史记录数

  /**
   * 执行命令并添加到历史
   */
  execute(command: Command): void {
    // 如果当前不在历史末尾，删除当前位置之后的所有命令
    if (this.currentIndex < this.history.length - 1) {
      this.history = this.history.slice(0, this.currentIndex + 1);
    }

    // 执行命令
    command.execute();

    // 添加到历史
    this.history.push(command);
    this.currentIndex++;

    // 限制历史记录大小
    if (this.history.length > this.maxSize) {
      this.history.shift();
      this.currentIndex--;
    }
  }

  /**
   * 撤销上一个命令
   */
  undo(): boolean {
    if (this.currentIndex >= 0) {
      const command = this.history[this.currentIndex];
      command.undo();
      console.log("撤回", command.getDescription());
      this.currentIndex--;
      return true;
    }
    return false;
  }

  /**
   * 重做下一个命令
   */
  redo(): boolean {
    if (this.currentIndex < this.history.length - 1) {
      this.currentIndex++;
      const command = this.history[this.currentIndex];
      command.execute();
      console.log("重做", command.getDescription());
      return true;
    }
    return false;
  }

  /**
   * 是否可以撤销
   */
  canUndo(): boolean {
    return this.currentIndex >= 0;
  }

  /**
   * 是否可以重做
   */
  canRedo(): boolean {
    return this.currentIndex < this.history.length - 1;
  }

  /**
   * 清空历史
   */
  clear(): void {
    this.history = [];
    this.currentIndex = -1;
  }

  /**
   * 获取当前命令描述
   */
  getCurrentDescription(): string | null {
    if (this.currentIndex >= 0 && this.currentIndex < this.history.length) {
      return this.history[this.currentIndex].getDescription();
    }
    return null;
  }
}

/**
 * 添加画线命令
 */
class AddOverlayCommand implements Command {
  private chartProxy: ChartProxy;
  private overlayData: Overlay;
  private isFirstExecute = true;

  constructor(chartProxy: ChartProxy, overlay: Overlay) {
    this.chartProxy = chartProxy;
    this.overlayData = utils.clone(overlay);
  }

  execute(): void {
    if (this.isFirstExecute) {
      this.isFirstExecute = false;
      // 交互式绘制已完成，画线已在图表上，只需持久化
      this.chartProxy.saveOverlayInternal(this.overlayData);
      this.chartProxy.registerOverlayId(this.overlayData.id);
    } else {
      // redo：重新创建画线
      const chart = this.chartProxy.getChart();
      chart.createOverlay(this.overlayData, this.overlayData.paneId);
      const restored = chart.getOverlayById(this.overlayData.id);
      if (restored) {
        this.chartProxy.attachOverlayHandlers(restored);
      }
      this.chartProxy.saveOverlayInternal(this.overlayData);
      this.chartProxy.registerOverlayId(this.overlayData.id);
    }
  }

  undo(): void {
    this.chartProxy.removeOverlay(this.overlayData.id, false);
    this.chartProxy.unregisterOverlayId(this.overlayData.id);
  }

  getDescription(): string {
    return `Add overlay: ${this.overlayData.name}`;
  }
}

/**
 * 移除单个画线命令
 */
class RemoveOverlayCommand implements Command {
  private chartProxy: ChartProxy;
  private overlayId: string;
  private overlayData: Overlay | null = null;

  constructor(chartProxy: ChartProxy, overlayId: string) {
    this.chartProxy = chartProxy;
    this.overlayId = overlayId;
    const overlay = this.chartProxy.getChart().getOverlayById(overlayId);
    if (overlay) {
      this.overlayData = utils.clone(overlay);
    }
  }

  execute(): void {
    this.chartProxy.removeOverlay(this.overlayId, false);
    this.chartProxy.unregisterOverlayId(this.overlayId);
  }

  undo(): void {
    if (this.overlayData) {
      const chart = this.chartProxy.getChart();
      // 恢复画线到原来的 pane
      chart.createOverlay(this.overlayData, this.overlayData.paneId);
      const restoredOverlay = chart.getOverlayById(this.overlayId);
      if (restoredOverlay) {
        this.chartProxy.attachOverlayHandlers(restoredOverlay);
      }
      this.chartProxy.saveOverlayInternal(this.overlayData);
      this.chartProxy.registerOverlayId(this.overlayId);
    }
  }

  getDescription(): string {
    return `Remove overlay: ${this.overlayId}`;
  }
}

/**
 * 更新画线命令（样式/点位修改）
 */
class UpdateOverlayCommand implements Command {
  private chartProxy: ChartProxy;
  private oldOverlayData: Overlay;
  private newOverlayData: Overlay;
  private isFirstExecute = true;

  constructor(chartProxy: ChartProxy, oldOverlay: Overlay, newOverlay: Overlay) {
    this.chartProxy = chartProxy;
    this.oldOverlayData = utils.clone(oldOverlay);
    this.newOverlayData = utils.clone(newOverlay);
  }

  execute(): void {
    if (this.isFirstExecute) {
      this.isFirstExecute = false;
      this.chartProxy.saveOverlayInternal(this.newOverlayData);
    } else {
      const chart = this.chartProxy.getChart();
      chart.overrideOverlay({
        id: this.newOverlayData.id,
        points: this.newOverlayData.points,
        styles: this.newOverlayData.styles,
        extendData: this.newOverlayData.extendData,
        lock: this.newOverlayData.lock
      });
      this.chartProxy.saveOverlayInternal(this.newOverlayData);
    }
  }

  undo(): void {
    const chart = this.chartProxy.getChart();
    chart.overrideOverlay({
      id: this.oldOverlayData.id,
      points: this.oldOverlayData.points,
      styles: this.oldOverlayData.styles,
      extendData: this.oldOverlayData.extendData,
      lock: this.oldOverlayData.lock
    });
    this.chartProxy.saveOverlayInternal(this.oldOverlayData);
  }

  getDescription(): string {
    return `Update overlay: ${this.newOverlayData.name}`;
  }
}

/**
 * 清空所有画线命令
 */
class ClearOverlaysCommand implements Command {
  private chartProxy: ChartProxy;
  private overlaysData: Overlay[] = [];

  constructor(chartProxy: ChartProxy) {
    this.chartProxy = chartProxy;
  }

  execute(): void {
    const overlays: Overlay[] = [];
    this.chartProxy.getToolOverlayIds().forEach(id => {
      const overlay = this.chartProxy.getChart().getOverlayById(id);
      if (overlay) {
        overlays.push(utils.clone(overlay));
      }
    });
    this.overlaysData = overlays;
    this.chartProxy.clearOverlays(false);
    this.chartProxy.clearToolOverlayIds();
  }

  undo(): void {
    const chart = this.chartProxy.getChart();
    this.overlaysData.forEach(overlayData => {
      chart.createOverlay(overlayData, overlayData.paneId);
      const restoredOverlay = chart.getOverlayById(overlayData.id);
      if (restoredOverlay) {
        this.chartProxy.attachOverlayHandlers(restoredOverlay);
      }
      this.chartProxy.saveOverlayInternal(overlayData);
      this.chartProxy.registerOverlayId(overlayData.id);
    });
  }

  getDescription(): string {
    return `Clear all overlays (${this.overlaysData.length} items)`;
  }
}

import moment from "moment";
import type {
  BarDataListener,
  ChartPreferenceSettings,
  ChartSettings,
  ContractSimpleInfo,
  ChartVO as ServerChartVO,
  IndicatorSpec,
  LineTraderDTO,
  OverlayStyles
} from "types/northstar";
import PlaybackDataFeed from "./datafeed/PlaybackDataFeed";
import RealTimeDataFeed from "./datafeed/RealTimeDataFeed";

import type { ChartContext, ChartVO, Datafeed, OverlayActionBarVO, Period } from "./index";
import { getCandleToolTip, getTheme, mergeHistoryData } from "./kline-utils";
import { mainIndicatorOptions, subIndicatorOptions } from "./indicators";
import { buildSpecs } from "@/utils/indicatorSpecs";
import {
  mergeIndicatorValues,
  mountServerIndicators,
  unmountServerIndicators,
  type MountedIndicator
} from "@/utils/serverIndicators";
import { indicatorTooltipDataSource } from "@/utils/indicatorStyleSettings";
import { handleIndicatorTooltipIconClick } from "@/utils/indicatorStyleDialog";

import "./extension";
import "./i18n";
import { useMultichartsStoreHook } from "@/store/modules/multicharts";
import { useIndicatorTypesStoreHook } from "@/store/modules/indicatorTypes";
import { useMarketDataStoreHook } from "@/store/modules/marketData";
import { useConnectionStoreHook } from "@/store/modules/connectionStore";
import { useTradePanelStoreHook } from "@/store/modules/tradePanel";
import { useI18n } from "vue-i18n";
import Wave3 from "./extension/threeWaves";
import Wave5 from "./extension/fiveWaves";
import Polyline from "./extension/polyLine";
import multichartApi from "@/api/multichart";
import tradeApi from "@/api/trade";
import { ElMessageBox } from "element-plus";
import { useMagicKeys, whenever } from "@vueuse/core";
import { watch } from "vue";
import { debounce } from "@pureadmin/utils";

const PERIOD_UNIT_MS = {
  minute: 60 * 1000,
  hour: 60 * 60 * 1000,
  day: 24 * 60 * 60 * 1000,
  week: 7 * 24 * 60 * 60 * 1000
};

const periodObjMap = {
  "1m": { multiplier: 1, timespan: "minute", text: "1m" },
  "3m": { multiplier: 3, timespan: "minute", text: "3m" },
  "5m": { multiplier: 5, timespan: "minute", text: "5m" },
  "10m": { multiplier: 10, timespan: "minute", text: "10m" },
  "15m": { multiplier: 15, timespan: "minute", text: "15m" },
  "30m": { multiplier: 30, timespan: "minute", text: "30m" },
  "1h": { multiplier: 1, timespan: "hour", text: "1h" },
  "2h": { multiplier: 2, timespan: "hour", text: "2h" },
  "4h": { multiplier: 4, timespan: "hour", text: "4h" },
  "1d": { multiplier: 1, timespan: "day", text: "1d" },
  "1wk": { multiplier: 1, timespan: "week", text: "1wk" }
};

const adjustFrom = (period: Period, toTimestamp: number) => {
  let from = toTimestamp;
  switch (period.timespan) {
    case "minute": {
      from = moment(toTimestamp)
        .subtract(period.multiplier, "days")
        .hour(16)
        .minute(0)
        .second(0)
        .millisecond(0)
        .valueOf();
      break;
    }
    case "hour": {
      from = moment(toTimestamp)
        .subtract(30, "days")
        .hour(16)
        .minute(0)
        .second(0)
        .millisecond(0)
        .valueOf();
      break;
    }
    case "day": {
      from = moment(toTimestamp)
        .subtract(250, "days")
        .hour(16)
        .minute(0)
        .second(0)
        .millisecond(0)
        .valueOf();
      break;
    }
    case "week": {
      from = moment(toTimestamp)
        .subtract(500, "days")
        .hour(16)
        .minute(0)
        .second(0)
        .millisecond(0)
        .valueOf();
      break;
    }
  }
  return from;
};

const adjustTo = (period: Period, fromTimestamp: number) => {
  let to = fromTimestamp;
  switch (period.timespan) {
    case "minute": {
      to = moment(fromTimestamp)
        .add(period.multiplier, "days")
        .hour(16)
        .minute(0)
        .second(0)
        .millisecond(0)
        .valueOf();
      break;
    }
    case "hour": {
      to = moment(fromTimestamp)
        .add(30, "days")
        .hour(16)
        .minute(0)
        .second(0)
        .millisecond(0)
        .valueOf();
      break;
    }
    case "day": {
      to = moment(fromTimestamp)
        .add(120, "days")
        .hour(16)
        .minute(0)
        .second(0)
        .millisecond(0)
        .valueOf();
      break;
    }
    case "week": {
      to = moment(fromTimestamp)
        .add(250, "days")
        .hour(16)
        .minute(0)
        .second(0)
        .millisecond(0)
        .valueOf();
      break;
    }
  }
  return to;
};

export default class ChartProxy implements ChartContext {
  private _chartApi: Chart;

  private _datafeed: Datafeed & BarDataListener;

  private _period: Period;

  private _locale: string;

  private _contract: ContractSimpleInfo;

  private _id: number;

  private _settings: ChartSettings;

  private _dataUpdateTime: number;

  private _t;

  private _chartVO: ChartVO;

  private _commandHistory: CommandHistory = new CommandHistory();

  /** window resize 监听（具名以便 destroy 时移除，避免图表重建后监听器累积泄漏） */
  private _onWindowResize = () => {
    this._chartApi?.resize();
  };

  constructor(chartVO: ChartVO, settings: ChartSettings) {
    this._chartVO = chartVO;
    const multichartsStore = useMultichartsStoreHook();
    const { locale, t } = useI18n();
    this._locale = locale.value;
    this._id = parseInt(Math.random() * 10000);
    this._t = t;

    this._datafeed =
      settings.dataType === "PLAYBACK"
        ? new PlaybackDataFeed(settings, () => this._indicatorSpecs())
        : new RealTimeDataFeed(settings, () => this._indicatorSpecs());
    this._period = periodObjMap[settings.period];
    this._contract = settings.item;
    this._settings = settings;

    this._chartApi = init(chartVO.chartContainer.value);
    this._chartApi.setStyles(getTheme("dark"));

    // 加载预设指标（指标数值由服务端重算，首批数据到达后透传挂载）。
    // 指标类型注册表（服务端元数据）未加载时不做失效清理，避免竞态下误删合法指标。
    const preference: ChartPreferenceSettings = multichartsStore.loadPreference();
    if (useIndicatorTypesStoreHook().loaded) {
      const validMainIndicators = mainIndicatorOptions();
      const validSubIndicators = subIndicatorOptions();

      // 过滤并清理已失效的主图指标
      preference.mainIndicators = (preference.mainIndicators || []).filter(name => {
        const isValid = validMainIndicators.includes(name);
        if (!isValid) {
          // 清理失效指标的 localStorage 数据
          localStorage.removeItem(`indicatorPreference_${name}`);
        }
        return isValid;
      });

      // 过滤并清理已失效的副图指标
      preference.subIndicators = (preference.subIndicators || []).filter(name => {
        const isValid = validSubIndicators.includes(name);
        if (!isValid) {
          // 清理失效指标的 localStorage 数据
          localStorage.removeItem(`indicatorPreference_${name}`);
        }
        return isValid;
      });

      // 保存清理后的 preference
      multichartsStore.savePreference(preference);
    }

    this._mainIndicators = [...preference.mainIndicators];
    this._subIndicators = [...preference.subIndicators];

    // 图表偏好（指标选项/参数）保存后，按最新偏好重取服务端指标序列并重挂载
    this._stopPreferenceWatch = watch(
      () => multichartsStore.preferenceVersion,
      () => {
        const latest = multichartsStore.loadPreference();
        this._mainIndicators = [...(latest.mainIndicators || [])];
        this._subIndicators = [...(latest.subIndicators || [])];
        this.refreshIndicators(true);
      }
    );

    window.addEventListener("resize", this._onWindowResize);

    this._chartApi.subscribeAction(ActionType.OnTooltipIconClick, data => {
      handleIndicatorTooltipIconClick(this._chartApi, data, {
        appendTo: this._chartVO.chartContainer.value
      });
    });

    this._chartApi.setPriceVolumePrecision(this._contract.precision, 0);
    // 分页加载回调：klinecharts 在每次 applyNewData 后（backwardMore 复位）且视口触及最右端时
    // 都会自动触发 backward。新K线本就由 SSE/回放流追加，backward 正常只应答「无新数据但保持
    // 机制待命」；仅当最右一根K线明显落后（如断线重连产生缺口）且为实时行情时才补拉缺口。
    // 旧实现无条件发请求并 scrollToTimestamp 抢滚动位置，与指标刷新的视口锚定互相打架（图表
    // 闪烁的根因）。取数期间切换周期的过期响应一律丢弃；取数异常时必须应答以释放加载锁。
    this._chartApi.setLoadDataCallback(async (params: LoadDataParams) => {
      const periodAtStart = this._period;
      if (params.type === "backward") {
        const isRealtime = this._settings.dataType !== "PLAYBACK";
        const lastTimestamp = params.data?.timestamp ?? 0;
        const staleMs = Math.max(
          3 * this._period.multiplier * PERIOD_UNIT_MS[this._period.timespan],
          5 * 60 * 1000
        );
        const hasGap = isRealtime && lastTimestamp > 0 && Date.now() - lastTimestamp > staleMs;
        if (!hasGap) {
          params.callback([], isRealtime);
          return;
        }
        try {
          const chartData = await this._datafeed.getChartData(
            this._contract,
            periodAtStart,
            lastTimestamp,
            Date.now()
          );
          if (this._period !== periodAtStart) {
            params.callback([], true);
            return;
          }
          // 过滤掉最右一根已有K线，避免重复拼接；不抢滚动位置，视口由图表自行延展
          const gapRows = this._applyChartData(chartData).filter(
            item => item.timestamp > lastTimestamp
          );
          // 补到数据则保持机制待命（下一拍复检为新鲜后空应答）；空响应（休市/假期）
          // 解除待命，避免无交易时段被反复触发空拉
          params.callback(gapRows, gapRows.length > 0);
          this.makePositionLine();
        } catch {
          params.callback([], true);
        }
        return;
      }
      if (new Date().getTime() - (this._dataUpdateTime || 0) < 1000) {
        params.callback([], true);
        return;
      }
      if (params.type === "forward") {
        this._chartVO.isLoading.value = true;
        try {
          const to = params.data?.timestamp || new Date().getTime();
          const from = adjustFrom(periodAtStart, to);
          console.log(`${this._contract.name}往前加载 ${periodAtStart.text}：${from} ${to}`);
          let chartData = await this._datafeed.getChartData(
            this._contract,
            periodAtStart,
            from,
            to - 1
          );
          let attempts = 0;
          while (!chartData?.bars?.length && ++attempts <= 3) {
            // 如果没有数据了，尝试往前推五天、十天、 十五天，避免遇到长假期等数据缺失导致无法加载更多
            const newFrom = from - attempts * 5 * 24 * 60 * 60 * 1000;
            chartData = await this._datafeed.getChartData(
              this._contract,
              periodAtStart,
              newFrom,
              to - 1
            );
          }
          if (this._period !== periodAtStart) {
            params.callback([], true);
            return;
          }
          const kLineDataList = this._applyChartData(chartData);
          params.callback(kLineDataList, kLineDataList.length > 0);
          this.makePositionLine();
        } catch {
          params.callback([], true);
        } finally {
          this._chartVO.isLoading.value = false;
        }
      }
    });

    this._initLoad();
  }

  _initLoad() {
    const marketDataStore = useMarketDataStoreHook();
    const connStore = useConnectionStoreHook();
    marketDataStore.registerFeed(this._datafeed);
    connStore.subscribe(this._settings.item);
    this._chartVO.isLoading.value = true;
    this._chartApi.setStyles(getCandleToolTip(this._contract.name, this._period.text));
    this._datafeed.getChartData(this._contract, this._period, null, null).then(chartData => {
      this._chartApi.applyNewData(this._applyChartData(chartData), true);
      this._datafeed.subscribe(this._contract, this._period, data => {
        if (this._period.text !== data.interval || this._chartVO.isLoading.value) {
          return;
        }
        const lastTimestamp = this._chartApi.getDataList().at(-1)?.timestamp ?? 0;
        this._chartApi.updateData(data);
        // K线收盘滚动到新一根时，按最新规格刷新服务端指标序列（数值透传，无前端计算）
        if (data.timestamp > lastTimestamp) {
          this.refreshIndicators();
        }
      });
      this.makePositionLine();
      // 显式结束加载（此前依赖分页回调的副作用关 loading，首屏会被拖慢且时序不稳定）
      this._onLoaded();
    });

    const keys = useMagicKeys();

    // Ctrl+Z: 撤销
    const debounceUndo = debounce(
      () => {
        this.undo();
      },
      100,
      true
    );
    whenever(keys["ctrl_z"], () => {
      debounceUndo();
    });

    // Ctrl+Y: 重做
    const debounceRedo = debounce(
      () => {
        this.redo();
      },
      100,
      true
    );
    whenever(keys["ctrl_y"], () => {
      debounceRedo();
    });
  }
  _onLoaded() {
    this._loadOverlays();
    this._chartVO.isLoading.value = false;
  }
  _paddingTimestamp = (data: KLineData[], time: number) => {
    return data.filter(item => item.timestamp >= time)[0]?.timestamp || Number.NaN;
  };

  clearPositionLine() {
    this.getChart().removeOverlay({ groupId: "POSITIONS" });
  }

  makePositionLine() {
    const { dealRecords, showHistoricalPosition } = useTradePanelStoreHook();
    if (!showHistoricalPosition) {
      return;
    }
    const preference: ChartPreferenceSettings = useMultichartsStoreHook().loadPreference();
    const POS_GROUP = "POSITIONS";
    const klineData: KLineData[] = this.getChart().getDataList();
    const startTime = klineData[0]?.timestamp;
    const endTime = klineData[klineData.length - 1]?.timestamp;

    this.getChart().removeOverlay({ groupId: POS_GROUP });
    const RED = "#FF0000";
    const GREEN = "#00FF00";
    const LONG_STYLE =
      (this._locale === "zh" && preference.klineColorPreference === "followLocale") ||
      preference.klineColorPreference === "redUpGreenDown"
        ? RED
        : GREEN;
    const SHORT_STYLE =
      (this._locale === "zh" && preference.klineColorPreference === "followLocale") ||
      preference.klineColorPreference === "redUpGreenDown"
        ? GREEN
        : RED;
    dealRecords
      .filter(item => item.contractId === this.getContract().id)
      .filter(item => item.openTimestamp >= startTime && item.closeTimestamp <= endTime)
      .forEach(item => {
        this.getChart().createOverlay(
          {
            groupId: POS_GROUP,
            name: "segment",
            lock: true,
            points: [
              {
                timestamp: this._paddingTimestamp(klineData, item.openTimestamp),
                value: parseFloat(item.openPrice)
              },
              {
                timestamp: this._paddingTimestamp(klineData, item.closeTimestamp),
                value: parseFloat(item.closePrice)
              }
            ],
            styles: {
              line: {
                color: { PD_Long: LONG_STYLE, PD_Short: SHORT_STYLE }[item.dir],
                size: 3
              }
            }
          },
          "candle_pane"
        );
      });
  }

  getId(): number {
    return this._id;
  }
  getContainer(): HTMLElement {
    return this._chartApi.getDom();
  }
  getChart(): Chart {
    return this._chartApi;
  }

  getDatafeed(): Datafeed & BarDataListener {
    return this._datafeed;
  }
  getContract(): ContractSimpleInfo {
    return this._contract;
  }
  getPeriods(): Period[] {
    return Object.values(periodObjMap);
  }
  setPeriod(period: Period): void {
    this._period = period;
    this._chartApi.setStyles(getCandleToolTip(this._contract.name, this._period.text));
    this._settings.period = period.text;
    this._chartVO.period.value = period.text;

    const { to } = this._chartApi.getVisibleRange();
    const data = this._chartApi.getDataList();
    const currentTime = data[to - 1]?.timestamp;
    console.log("当前时间:", new Date(currentTime));
    this._chartApi.clearData();
    const fromTime = adjustFrom(this._period, currentTime);
    const toTime = adjustTo(this._period, currentTime);
    this._chartVO.isLoading.value = true;
    this._datafeed.getChartData(this._contract, this._period, fromTime, toTime).then(chartData => {
      this._onLoaded();
      this._dataUpdateTime = new Date().getTime();
      this._chartApi.applyNewData(this._applyChartData(chartData), true, () => {
        this._chartApi.scrollToTimestamp(currentTime, 500);
        this._chartApi.resize();
      });
    });
  }
  getPeriod(): Period {
    return this._period;
  }
  getSupportedMainIndicators(): string[] {
    return mainIndicatorOptions();
  }
  getSupportedSubIndicators(): string[] {
    return subIndicatorOptions();
  }

  // ========== 服务端指标（数值由服务端按规格重算，前端透传渲染） ==========

  /** 当前挂载的主图指标选项名（如 MA/BOLL） */
  private _mainIndicators: string[] = [];
  /** 当前挂载的副图指标选项名（如 VOL/MACD） */
  private _subIndicators: string[] = [];
  /** 已挂载的指标线（窗格 + 线名），重挂载前逐条卸载 */
  private _mountedIndicators: MountedIndicator[] = [];
  /** 指标刷新中的重入保护 */
  private _indicatorRefreshing = false;
  /** 最近一次挂载的指标签名（线名@窗格），签名不变且非强制时跳过重挂载 */
  private _mountedSignature = "";
  /** 图表偏好监听器的停止句柄 */
  private _stopPreferenceWatch?: () => void;

  /** 当前生效的指标规格（选项名 + 本地缓存参数 → IndicatorSpec） */
  private _indicatorSpecs(): IndicatorSpec[] {
    return buildSpecs([...this._mainIndicators, ...this._subIndicators]);
  }

  getIndicatorSpecs(): IndicatorSpec[] {
    return this._indicatorSpecs();
  }

  getActiveIndicators(): { main: string[]; sub: string[] } {
    return { main: [...this._mainIndicators], sub: [...this._subIndicators] };
  }

  toggleIndicator(name: string, isMain: boolean): void {
    const list = isMain ? this._mainIndicators : this._subIndicators;
    const index = list.indexOf(name);
    if (index >= 0) {
      list.splice(index, 1);
    } else {
      list.push(name);
    }
    this.refreshIndicators(true);
  }

  /** 图表数据 → K线行：指标数值并入行（字段名 = 指标线名），并透传挂载指标 */
  private _applyChartData(chartData: ServerChartVO): KLineData[] {
    const rows: KLineData[] = (chartData?.bars || []).map(bar => ({
      timestamp: bar.timestamp,
      open: bar.open,
      high: bar.high,
      low: bar.low,
      close: bar.close,
      volume: bar.volume,
      oi: bar.oi
    }));
    const indicators = chartData?.indicators || [];
    mergeIndicatorValues(indicators, rows);
    // 空页（如无更早历史）不动指标挂载，否则自动翻页的空响应会把已挂载指标清掉
    if (rows.length) {
      this._remountIndicators(indicators);
    }
    return rows;
  }

  /** 透传挂载服务端指标：主图固定 candle_pane，副图按组各占一个窗格 */
  private _remountIndicators(indicators: ServerChartVO["indicators"], force = false): void {
    const signature = indicators
      .map(
        ind =>
          `${ind.metadata.name}@${ind.metadata.placement === "MAIN" ? "candle_pane" : `pane_${ind.metadata.group}`}`
      )
      .join("|");
    if (!force && signature === this._mountedSignature) {
      return;
    }
    if (this._mountedIndicators.length) {
      unmountServerIndicators(this._chartApi, this._mountedIndicators);
      this._mountedIndicators = [];
    }
    this._mountedIndicators = mountServerIndicators(this._chartApi, indicators, {
      createTooltipDataSource: () => indicatorTooltipDataSource()
    });
    this._mountedSignature = signature;
  }

  /**
   * 按最新指标规格刷新服务端指标序列：重新拉取当前数据窗口的指标数值，
   * 并入既有K线行后重挂载（K线本身以流式推送为准，不回写）。
   */
  refreshIndicators(forceRemount = false): void {
    const data: KLineData[] = this._chartApi.getDataList();
    if (!data.length || this._indicatorRefreshing) {
      return;
    }
    this._indicatorRefreshing = true;
    this._datafeed
      .getChartData(this._contract, this._period, data[0].timestamp, new Date().getTime())
      .then(chartData => {
        // 响应返回前数据行数组已被替换（周期切换/图表重建）时丢弃过期响应，
        // 避免向新序列写入旧周期数据或重挂载旧指标
        if (this._chartApi.getDataList() !== data) {
          return;
        }
        // 响应无K线（如回放边界）时保留已挂载指标，仅在有数据时按最新序列重挂载
        if (chartData?.bars?.length) {
          mergeIndicatorValues(chartData.indicators || [], data);
          this._remountIndicators(chartData.indicators || [], forceRemount);
          // getDataList 返回的是图表内部数据行（同一引用），指标数值已就地并入；
          // 仅更新最后一根K线触发指标重算与重绘，避免 applyNewData 全量回写导致的
          // 视口重置与分页回调连锁触发（图表闪烁、视口跳变）
          this._chartApi.updateData(data[data.length - 1]);
        }
      })
      .catch(() => {})
      .finally(() => {
        this._indicatorRefreshing = false;
      });
  }

  setLocale(locale: string): void {
    this._chartApi.setLocale(locale);
  }

  destroy(): void {
    const marketDataStore = useMarketDataStoreHook();
    const connStore = useConnectionStoreHook();
    marketDataStore.unregisterFeed(this._datafeed);
    connStore.unsubscribe(this._settings.item);
    this._stopPreferenceWatch?.();
    window.removeEventListener("resize", this._onWindowResize);
    dispose(this._chartApi);
  }

  enterFullScreen(): void {
    this.getContainer().parentElement.classList.add("fullScreen");
    this._chartVO.isFullScreen.value = true;
    this._actionBarVO;
    setTimeout(() => {
      this._chartApi.resize();
    }, 100);
    this._isFullScreen = true;
  }

  exitFullScreen(): void {
    this.getContainer().parentElement.classList.remove("fullScreen");
    this._chartVO.isFullScreen.value = false;
    setTimeout(() => {
      this._chartApi.resize();
    }, 100);
    this._isFullScreen = false;
  }

  private _isFullScreen = false;
  isFullScreen(): boolean {
    return this._isFullScreen;
  }

  _setOverlayStyles(templateName: string, styles: OverlayStyles): void {
    localStorage.setItem("OverlayStyle_" + templateName, JSON.stringify(styles));
  }

  _getOverlayStyles(templateName: string): OverlayStyles {
    const style = localStorage.getItem("OverlayStyle_" + templateName);
    if (style) {
      return JSON.parse(style);
    }
    if (templateName === "text") {
      return {
        color: "#FFFFFF",
        lineType: undefined,
        lineWidth: 12
      };
    }
    return {
      color: "#1677FF",
      lineType: LineType.Solid,
      lineWidth: 2
    };
  }

  _extractStyles(overlayStyles: OverlayStyles, isText: boolean) {
    let hex = overlayStyles.color.replace(/^#/, "");
    const r = parseInt(hex.substring(0, 2), 16);
    const g = parseInt(hex.substring(2, 4), 16);
    const b = parseInt(hex.substring(4, 6), 16);
    if (isText) {
      return {
        text: {
          color: overlayStyles.color,
          size: overlayStyles.lineWidth
        },
        point: {
          borderColor: overlayStyles.color,
          activeBorderColor: overlayStyles.color
        }
      };
    }
    return {
      line: {
        style: overlayStyles.lineType,
        smooth: false,
        color: overlayStyles.color,
        size: overlayStyles.lineWidth,
        dashedValue: [20, 10]
      },
      point: {
        borderColor: overlayStyles.color,
        activeBorderColor: overlayStyles.color
      },
      polygon: {
        style: "fill",
        color: `rgba(${r}, ${g}, ${b}, 0.15)`,
        borderColor: overlayStyles.color,
        borderSize: overlayStyles.lineWidth,
        borderStyle: overlayStyles.lineType,
        borderDashedValue: [20, 10]
      },
      circle: {
        style: "fill",
        color: `rgba(${r}, ${g}, ${b}, 0.25)`,
        borderColor: overlayStyles.color,
        borderSize: overlayStyles.lineWidth,
        borderStyle: overlayStyles.lineType,
        borderDashedValue: [20, 10]
      }
    };
  }

  getSuppressionHandler() {
    return this._suppressionHandler;
  }

  getOnOverlaySelected() {
    return this._onOverlaySelected;
  }

  getOnOverlayDeselected() {
    return this._onOverlayDeselected;
  }

  getUpdateOverlayHandler() {
    return this._updateOverlay;
  }

  getEditTextHandler() {
    return this._editText;
  }

  // ========== 公共辅助方法（供 Command 使用） ==========

  private _attachOverlayHandlers(overlay: Overlay): void {
    overlay.onSelected = this._onOverlaySelected;
    overlay.onDeselected = this._onOverlayDeselected;
    overlay.onRightClick = this._suppressionHandler;
    overlay.onClick = this._suppressionHandler;
    overlay.onPressedMoveEnd = this._updateOverlay;
    overlay.onPressedMoveStart = this._beforeUpdateOverlay;
    if (overlay.name === "text") {
      overlay.onDoubleClick = this._editText;
    }
  }

  public attachOverlayHandlers(overlay: Overlay): void {
    this._attachOverlayHandlers(overlay);
  }

  private _toolOverlayIds: Set<string> = new Set();

  public registerOverlayId(id: string): void {
    this._toolOverlayIds.add(id);
  }

  public unregisterOverlayId(id: string): void {
    this._toolOverlayIds.delete(id);
  }

  public clearToolOverlayIds(): void {
    this._toolOverlayIds.clear();
  }

  public getToolOverlayIds(): Set<string> {
    return this._toolOverlayIds;
  }

  public saveOverlayInternal(overlay: Overlay): void {
    this._saveOverlay(overlay);
  }

  private _beforeUpdateOverlay = (event: OverlayEvent) => {
    this._tempOverlayForUndo = utils.clone(this._chartApi.getOverlayById(event.overlay.id));
    return true;
  };

  // ==========

  private _suppressionHandler = (event: OverlayEvent) => {
    this._setupKeyboardListeners(event.overlay);
    event.preventDefault();
    return true;
  };

  private _onOverlaySelected = (event: OverlayEvent) => {
    this._actionBarVO.overlay.value = event.overlay;
    const styles = event.overlay.styles;
    const isText: boolean = event.overlay.name === "text";
    if (isText) {
      this._actionBarVO.color.value = styles.text.color;
      this._actionBarVO.fontSize.value = styles.text.size;
    } else {
      this._actionBarVO.color.value = styles.line.color;
      this._actionBarVO.lineStyle.value = styles.line.style;
      this._actionBarVO.lineWidth.value = styles.line.size;
    }
    this._objectInMemory = event.overlay;
    return true;
  };

  private _onOverlayDeselected = () => {
    this._actionBarVO.overlay.value = null;
    return true;
  };

  private _updateOverlay = (event: OverlayEvent) => {
    const oldOverlay = this._tempOverlayForUndo;
    const newOverlay = event.overlay;
    if (oldOverlay && oldOverlay.id === newOverlay.id) {
      const cmd = new UpdateOverlayCommand(this, oldOverlay, newOverlay);
      this._commandHistory.execute(cmd);
    } else {
      this._saveOverlay(newOverlay);
    }
    this._tempOverlayForUndo = null;
    return true;
  };

  updateOverlayStyles(id: string): void {
    const oldOverlay = utils.clone(this._chartApi.getOverlayById(id));
    const overlay: Overlay = this._chartApi.getOverlayById(id);
    const overlayStyles: OverlayStyles = {
      color: this._actionBarVO.color.value,
      lineType: this._actionBarVO.lineStyle.value as LineType,
      lineWidth:
        overlay.name === "text"
          ? this._actionBarVO.fontSize.value
          : this._actionBarVO.lineWidth.value
    };
    const styles = this._extractStyles(overlayStyles, overlay.name === "text");
    this._chartApi.overrideOverlay({
      id,
      // @ts-ignore
      styles,
      lock: this._actionBarVO.isLocked.value
    });
    this._setOverlayStyles(overlay.name, overlayStyles);
    const newOverlay = this._chartApi.getOverlayById(id);
    const cmd = new UpdateOverlayCommand(this, oldOverlay, newOverlay);
    this._commandHistory.execute(cmd);
  }

  private _objectInMemory: Overlay;

  private _copyOverlay = () => {
    let overlay: Overlay = this._objectInMemory;
    if (overlay.name.startsWith("polyline")) {
      return;
    }
    const styles = utils.clone(overlay.styles);
    const points = overlay.points;
    const coordinates: Partial<Coordinate>[] = this._chartApi.convertToPixel(points, {
      paneId: overlay.paneId
    }) as Partial<Coordinate>[];
    const adjustPoints: Partial<Point> | Array<Partial<Point>> = this._chartApi.convertFromPixel(
      coordinates.map(c => ({ x: c.x + 50, y: c.y + 30 })),
      {
        paneId: overlay.paneId
      }
    );

    const id = this._chartApi.createOverlay({
      name: overlay.name,
      groupId: overlay.groupId,
      extendData: utils.clone(overlay.extendData),
      points: adjustPoints as Array<Partial<Point>>,
      styles
    });

    overlay = this._chartApi.getOverlayById(id as string);
    this._attachOverlayHandlers(overlay);
    const cmd = new AddOverlayCommand(this, overlay);
    this._commandHistory.execute(cmd);
  };

  private _setupKeyboardListeners = (overlay: Overlay) => {
    const keys = useMagicKeys();

    // Ctrl+C: 复制选中的画线
    whenever(keys["ctrl_c"], () => {
      this._objectInMemory = overlay;
    });

    // Ctrl+V: 粘贴画线
    whenever(keys["ctrl_v"], () => {
      if (this._objectInMemory) {
        this._copyOverlay();
        this._objectInMemory = null;
      }
    });

    // Delete: 删除选中的画线
    whenever(keys["delete"], () => {
      if (this._objectInMemory) {
        this.removeOverlay(this._objectInMemory.id, true);
        this._objectInMemory = null;
      }
    });
  };

  private _editText = (event: OverlayEvent) => {
    const input = document.createElement("input");
    input.type = "text";
    input.style.position = "absolute";

    const fontSize = event.overlay.styles.text.size;
    input.style.width = `100px`;
    input.style.fontSize = `${fontSize}px`;
    input.style.fontFamily = "sans-serif";
    input.style.zIndex = "1000";
    input.style.background = "#181818";
    input.style.color = event.overlay.styles.text.color;
    input.className = "input-textarea";

    if (event.overlay.extendData?.text) {
      input.value = event.overlay.extendData.text;
      event.overlay.extendData.text = "";
      input.style.width = `${utils.calcTextWidth(input.value, fontSize, input.style.fontWeight, input.style.fontFamily) + fontSize}px`;
      const coordinates = event.overlay.points;
      const pixels = this._chartApi.convertToPixel(coordinates, {
        paneId: event.overlay.paneId
      });
      input.style.left = `${event.pageX - event.x + pixels[0].x - 2}px`;
      input.style.top = `${event.pageY - event.y + pixels[0].y - fontSize / 2 - fontSize / 3.5}px`;
    } else {
      input.style.left = `${event.pageX - 2}px`;
      input.style.top = `${event.pageY - fontSize / 2 - fontSize / 3.5}px`;
    }

    document.body.appendChild(input);
    input.focus();

    // 监听输入框失去焦点或按下回车键
    const removeInput = () => {
      if (input.value) {
        this._chartApi.overrideOverlay({
          id: event.overlay.id,
          extendData: { text: input.value }
        });
        this._saveOverlay(this._chartApi.getOverlayById(event.overlay.id));
      }
      document.body.removeChild(input);
    };

    input.addEventListener("blur", removeInput);
    input.addEventListener("keydown", e => {
      input.style.width =
        utils.calcTextWidth(input.value, fontSize, input.style.fontWeight, input.style.fontFamily) +
        fontSize +
        "px";
      if (e.key === "Enter") {
        input.blur();
      }
    });
    return true;
  };

  makeOverlay(name: string): void {
    this._isDrawingOverlay = true;
    const TOOLS_GROUP = "ToolsGroup";

    const overlayStyles: OverlayStyles = this._getOverlayStyles(name);
    // @ts-ignore
    const styles: OverlayStyle = this._extractStyles(overlayStyles, name === "text");

    const abortDrawing = () => {
      setTimeout(() => {
        this._isDrawingOverlay = false;
      }, 300);
      return false;
    };

    const onDrawEnd = (event: OverlayEvent) => {
      this._onOverlaySelected(event);
      this._isDrawingOverlay = false;
      if (this._keepDrawing) {
        this.makeOverlay(event.overlay.name);
      }
      setTimeout(() => {
        if (event.overlay.points.length >= 1) {
          this._attachOverlayHandlers(event.overlay);
          const cmd = new AddOverlayCommand(this, event.overlay);
          this._commandHistory.execute(cmd);
        }
      }, 300);
      return true;
    };

    if (name === "text") {
      this._chartApi.createOverlay({
        groupId: TOOLS_GROUP,
        name,
        styles,
        onDrawEnd: (event: OverlayEvent) => {
          this._isDrawingOverlay = false;
          this._editText(event);
          event.overlay.onSelected = this._onOverlaySelected;
          event.overlay.onDeselected = this._onOverlayDeselected;
          event.overlay.onRightClick = this._suppressionHandler;
          event.overlay.onClick = this._suppressionHandler;
          this._onOverlaySelected(event);
          const cmd = new AddOverlayCommand(this, event.overlay);
          this._commandHistory.execute(cmd);
          return true;
        },
        onDoubleClick: this._editText,
        onClick: this._suppressionHandler,
        onRightClick: abortDrawing
      });
    } else if (name === "rangeMeasure") {
      this._chartApi.createOverlay({
        groupId: TOOLS_GROUP,
        name,
        extendData: this._chartApi.getDataList(),
        onDrawEnd: (event: OverlayEvent) => {
          this._isDrawingOverlay = false;
          this._chartApi.removeOverlay(event.overlay.id);
          return true;
        },
        onClick: this._suppressionHandler,
        onRightClick: abortDrawing
      });
    } else {
      this._chartApi.createOverlay({
        groupId: TOOLS_GROUP,
        name,
        styles,
        onDrawEnd,
        onRightClick: abortDrawing,
        onClick: this._suppressionHandler,
        onPressedMoveStart: this._beforeUpdateOverlay,
        onPressedMoveEnd: this._updateOverlay
      });
    }
  }

  private _keepDrawing = false;

  toggleOverlayKeepDrawing(): void {
    this._keepDrawing = !this._keepDrawing;
  }

  isOverlayKeepDrawing(): boolean {
    return this._keepDrawing;
  }

  private _overlaysVisible = true;

  toggleOverlaysVisibility(): void {
    this._overlaysVisible = !this._overlaysVisible;
    this._chartApi.overrideOverlay({ visible: this._overlaysVisible });
  }

  isOverlaysVisible(): boolean {
    return this._overlaysVisible;
  }

  private _isDrawingOverlay = false;

  isDrawingOverlay(): boolean {
    return this._isDrawingOverlay;
  }

  removeOverlay(overlayId: string, useCommand: boolean = true): void {
    if (useCommand) {
      const command = new RemoveOverlayCommand(this, overlayId);
      this._commandHistory.execute(command);
    } else {
      this._chartApi.removeOverlay({ id: overlayId });
      multichartApi.removeOverlay(overlayId);
      this._actionBarVO.overlay.value = null;
    }
  }

  /**
   * 撤销上一个操作
   */
  undo(): boolean {
    return this._commandHistory.undo();
  }

  /**
   * 重做下一个操作
   */
  redo(): boolean {
    return this._commandHistory.redo();
  }

  private _saveOverlay(overlay: Overlay): void {
    multichartApi.saveOverlay(this._contract.id, overlay);
  }

  private _loadOverlays(): void {
    this._chartApi.removeOverlay({ groupId: "ToolsGroup" });
    this._toolOverlayIds.clear();
    multichartApi.getOverlays(this._contract.id, this._period).then(overlays => {
      const klineData: KLineData[] = this._chartApi.getDataList();
      if (klineData.length === 0) {
        return;
      }
      const from: number = klineData[0].timestamp;
      const to: number = klineData[klineData.length - 1].timestamp;

      const specialOverlayMap = { polyline: Polyline, threeWaves: Wave3, fiveWaves: Wave5 };
      overlays
        .filter((item: Overlay) => {
          const withinRanges = item.points.map(p => p.timestamp >= from && p.timestamp <= to);
          return withinRanges.indexOf(false) < 0;
        })
        .forEach(item => {
          const numOfPoints = item.points.length;
          if (item.name.includes("_Temp")) {
            item.name = item.name.split("_Temp")[0];
          }
          const tempName = item.name + "_Temp" + numOfPoints;
          if (specialOverlayMap[item.name]) {
            const tempOverlay = Object.assign({}, specialOverlayMap[item.name]);
            tempOverlay.totalStep = item.points.length + 1;
            tempOverlay.name = tempName;
            registerOverlay(tempOverlay);
            item.name = tempName;
            this._chartApi.createOverlay(item);
          } else {
            this._chartApi.createOverlay(item);
          }
          const overlay: Nullable<Overlay> = this._chartApi.getOverlayById(item.id);
          if (overlay) {
            this._attachOverlayHandlers(overlay);
            this._toolOverlayIds.add(item.id);
          }
        });
    });
  }

  clearOverlays(useCommand: boolean = true): void {
    if (useCommand) {
      const command = new ClearOverlaysCommand(this);
      this._commandHistory.execute(command);
    } else {
      this._chartApi.removeOverlay({ groupId: "ToolsGroup" });
      multichartApi.removeAllOverlay(this._contract.id);
      this._actionBarVO.overlay.value = null;
    }
  }

  cloneOverlay(): void {
    this._copyOverlay();
  }

  private TRADE_GROUP = "TraderGroup";
  private TEXT_PENDING = "rgba(255, 255, 255, 0.3)";
  private TEXT_RUNNING = "rgba(255, 255, 255, 1)";
  private LONG_COLOR_PENDING = "rgba(216, 41, 20, 0.3)";
  private SHORT_COLOR_PENDING = "rgba(3, 145, 119, 0.3)";
  private LONG_COLOR_RUNNING = "rgba(216, 41, 20, 1)";
  private SHORT_COLOR_RUNNING = "rgba(3, 145, 119, 1)";

  private _addLineTrader = (overlay: Overlay) => {
    const tradePanelStore = useTradePanelStoreHook();
    const accountGatewayId = tradePanelStore.currentAccountGateway.description.gatewayId;
    const contractId = this.getContract().id;
    const contractName = this.getContract().name;
    const pricePrecision = this.getContract().precision;
    const id = overlay.id;
    const positionDir = overlay.extendData.position;
    const isAnyPrice = tradePanelStore.tradePriceType === "ANY";
    const volume = tradePanelStore.tradeVol;
    const state = "STANDBY";
    const lineTrader: LineTraderDTO = {
      positionDir,
      isAnyPrice,
      volume,
      id,
      accountGatewayId,
      contractId,
      contractName,
      pricePrecision,
      state,
      overlay
    };
    if (overlay.name === "comboLineTrader") {
      lineTrader.orderPrice = overlay.extendData.entryPrice;
      lineTrader.stopLossPrice = overlay.extendData.stopLoss;
      lineTrader.takeProfitPrice = overlay.extendData.takeProfit;
    }
    if (overlay.name === "simpleLineTrader") {
      if (overlay.extendData.type === "stopLoss") {
        lineTrader.stopLossPrice = overlay.extendData.stopLoss;
      }
      if (overlay.extendData.type === "takeProfit") {
        lineTrader.takeProfitPrice = overlay.extendData.takeProfit;
      }
    }
    return lineTrader;
  };

  private _confirmAddLineTrader = (event: OverlayEvent) => {
    const tradePanelStore = useTradePanelStoreHook();
    ElMessageBox.confirm(
      this._t("message.confirmTradePlan", {
        account: tradePanelStore.currentAccountGateway.description.gatewayId
      }),
      this._t("tradePlan.confirmationTitle"),
      {
        type: "warning"
      }
    )
      .then(() => {
        const lineTrader = this._addLineTrader(event.overlay);
        tradeApi.saveLineTrader(lineTrader).catch(() => {
          this._chartApi.removeOverlay(event.overlay.id);
        });
      })
      .catch(() => {
        this._chartApi.removeOverlay(event.overlay.id);
      });
    return true;
  };

  private _tempOverlay;
  private _tempOverlayForUndo: Overlay | null = null;

  private _beforeUpdateLineTrader = (event: OverlayEvent) => {
    this._tempOverlay = utils.clone(event.overlay);
    return true;
  };

  private _updateLineTrader = (event: OverlayEvent) => {
    const tradePanelStore = useTradePanelStoreHook();
    const lineTraderOld: LineTraderDTO = tradePanelStore.getLineTrader(event.overlay.id);
    const lineTrader = this._addLineTrader(event.overlay);
    const rollback = () => {
      this._chartApi.removeOverlay(event.overlay);
      this._chartApi.createOverlay(this._tempOverlay);
    };

    ElMessageBox.confirm(
      this._t("message.updateTradePlan"),
      this._t("tradePlan.confirmationTitle"),
      {
        type: "warning"
      }
    )
      .then(() => {
        lineTrader.state = lineTraderOld.state;
        tradeApi.saveLineTrader(lineTrader).catch(rollback);
      })
      .catch(rollback);
    return true;
  };

  private _removeLineTrader = (event: OverlayEvent) => {
    ElMessageBox.confirm(
      this._t("message.removeTradePlan"),
      this._t("tradePlan.confirmationTitle"),
      {
        type: "warning"
      }
    ).then(() => {
      tradeApi.removeLineTrader(event.overlay.id);
      this._chartApi.removeOverlay(event.overlay.id);
    });
    return true;
  };

  makeLineTrader(dir: string, type: string): void {
    const colorMap = {
      long: this.LONG_COLOR_PENDING,
      short: this.SHORT_COLOR_PENDING
    };
    const key = `${dir}`;
    this._chartApi.createOverlay({
      groupId: this.TRADE_GROUP,
      name: type ? "simpleLineTrader" : "comboLineTrader",
      styles: {
        line: {
          color: colorMap[key]
        },
        text: {
          color: this.TEXT_PENDING,
          backgroundColor: colorMap[key]
        }
      },
      extendData: {
        position: dir,
        type: type || "combo"
      },
      onDrawEnd: this._confirmAddLineTrader,
      onPressedMoveStart: this._beforeUpdateLineTrader,
      onPressedMoveEnd: this._updateLineTrader,
      onRightClick: this._removeLineTrader
    });
  }

  activateLineTrader(id: string): void {
    const tradePanelStore = useTradePanelStoreHook();
    const lineTrader: LineTraderDTO = tradePanelStore.getLineTrader(id);
    if (lineTrader) {
      lineTrader.state = "RUNNING";
    }
    const overlay: Overlay = this._chartApi.getOverlayById(id);
    // 计划可能并非通过画线创建（如接口创建），无对应画线时仅更新状态
    if (!overlay) return;
    const colorMap = {
      long: this.LONG_COLOR_RUNNING,
      short: this.SHORT_COLOR_RUNNING
    };
    const color = colorMap[overlay.extendData.position];
    this._chartApi.overrideOverlay({
      id,
      styles: { line: { color }, text: { color: this.TEXT_RUNNING, backgroundColor: color } }
    });
    lineTrader.overlay = overlay;
    // 入场触发后后端已更新计划状态，此处仅同步本地样式，无需再回传保存，
    // 避免覆盖后端在途委托状态导致计划被误判完成
  }

  removeLineTrader(id: string): void {
    tradeApi.removeLineTrader(id);
    this._chartApi.removeOverlay(id);
  }

  loadLineTraders(): void {
    const tradePanelStore = useTradePanelStoreHook();
    const accountId = tradePanelStore.currentAccountGateway.description.gatewayId;
    this._chartApi.removeOverlay({ groupId: this.TRADE_GROUP });
    tradeApi.getLineTraders(accountId, this.getContract().id).then((results: LineTraderDTO[]) => {
      const chart = this.getChart();
      const overlays = results.map(item => {
        const overlay: OverlayCreate = item.overlay as OverlayCreate;
        overlay.onPressedMoveStart = this._beforeUpdateLineTrader;
        overlay.onPressedMoveEnd = this._updateLineTrader;
        overlay.onRightClick = this._removeLineTrader;
        // 运行中的计划恢复高亮颜色（颜色不再持久化到后端，加载时按状态重建）
        if (item.state === "RUNNING") {
          const color =
            item.positionDir === "long" ? this.LONG_COLOR_RUNNING : this.SHORT_COLOR_RUNNING;
          overlay.styles = {
            line: { color },
            text: { color: this.TEXT_RUNNING, backgroundColor: color }
          };
        }
        return overlay;
      });
      chart.createOverlay(overlays);
      tradePanelStore.updateLineTraders(results);
    });
  }

  takeScreenshot(): void {
    const url = this._chartApi.getConvertPictureUrl(true, "png", "#202020");
    const a = document.createElement("a");
    a.download = `${this._contract.name} ${new Date()}`;
    a.href = url;
    document.body.appendChild(a);
    a.click();
    a.remove();
  }

  scrollTo(timestamp: number): void {
    const { to } = this._chartApi.getVisibleRange();
    const data: KLineData[] = this._chartApi.getDataList();
    // to 为可见区间右边界（不含），最后一根可见K线为 data[to - 1]
    if (!timestamp || timestamp === data[to - 1]?.timestamp || !data[0]) {
      return;
    }
    // 目标时间已在已加载区间内时直接本地滚动：多周期联动下不同周期K线的时间戳几乎
    // 不可能相等（如 1m 的 10:35 与 1d 的当日日K），上面的相等放行基本不命中，
    // 若一律走清空重取，每次联动滚动/点击都会引发全量刷新与白屏闪烁
    if (timestamp >= data[0].timestamp && timestamp <= data[data.length - 1].timestamp) {
      this._chartApi.scrollToTimestamp(timestamp, 500);
      return;
    }
    console.log("滚动到图表时间： ", new Date(timestamp));
    const fromTime = adjustFrom(this._period, timestamp);
    // 后端查询区间为 (from, to] 闭区间，需减1ms排除现有数据的首根K线，避免边界重复
    const toTime = data[0].timestamp - 1;
    this._chartVO.isLoading.value = true;
    this._datafeed
      .getChartData(this._contract, this._period, fromTime, toTime)
      .then(chartData => {
        this._dataUpdateTime = new Date().getTime();
        const moreData = this._applyChartData(chartData);
        // applyNewData 内部会整体替换数据（等价于清空），不提前 clearData：
        // 取数期间保留旧数据展示避免白屏，且期间到达的流式K线不会丢失
        this._chartApi.applyNewData(mergeHistoryData(moreData, data), true, () => {
          this._chartApi.scrollToTimestamp(timestamp, 500);
          this._chartApi.resize();
        });
        this._onLoaded();
      })
      .catch(() => {
        // 取数失败复位加载态，避免 loading 卡死（此前无 catch，失败后转圈不止）
        this._chartVO.isLoading.value = false;
      });
  }

  private _actionBarVO: OverlayActionBarVO;

  setOverlayActionVO(vo: OverlayActionBarVO): void {
    this._actionBarVO = vo;
  }
}

import metadataApi from "@/api/metadata";
import playbackApi from "@/api/playback";
import type { BarField } from "@/lib/xyz/redtorch/pb/core_field";
import { transformI18n } from "@/plugins/i18n";
import { useIndicatorTypesStoreHook } from "@/store/modules/indicatorTypes";
import { message } from "@/utils/message";
import type {
  BarDataListener,
  ChartSettings,
  ContractSimpleInfo,
  ChartVO as ServerChartVO,
  IndicatorSpec
} from "types/northstar";
import type { Datafeed, DatafeedSubscribeCallback, Period } from "..";

export default class PlaybackDataFeed implements Datafeed, BarDataListener {
  private onBarCallback: DatafeedSubscribeCallback;

  private settings: ChartSettings;

  private onSubscription: boolean;

  private preloadOnce: boolean;

  /** 指标规格提供者：取数时带上最新规格，服务端据此重算指标序列 */
  private specsProvider: () => IndicatorSpec[];

  constructor(settings: ChartSettings, specsProvider: () => IndicatorSpec[]) {
    console.log("初始化PlaybackDataFeed");
    this.settings = settings;
    this.specsProvider = specsProvider;
  }
  async searchSymbols(search: string): Promise<ContractSimpleInfo[]> {
    const contracts = await metadataApi.subContracts(this.settings.item.channelType, search);
    const subset = contracts.slice(0, 50);
    if (subset.length && subset.length < contracts.length) {
      message(transformI18n("message.tooManyRecords"), { type: "warning" });
    }
    return Promise.resolve(subset);
  }

  async getChartData(
    contract: ContractSimpleInfo,
    period: Period,
    from: number,
    to: number
  ): Promise<ServerChartVO> {
    if (
      contract.unifiedSymbol !== this.settings.item.unifiedSymbol ||
      this.settings.period !== period.text ||
      !to
    ) {
      this.preloadOnce = false;
      this.settings.period = period.text;
      this.settings.item.unifiedSymbol = contract.unifiedSymbol;
    }
    if (!this.preloadOnce || to <= 0) {
      this.preloadOnce = true;
      console.log(`预加载${contract.name}的数据`);
      // 指标类型元数据（服务端统一定义）就绪后再取数，保证指标规格完整
      await useIndicatorTypesStoreHook().load();
      return playbackApi.getChartData(
        `${contract.id}`,
        period.text,
        null,
        null,
        this.specsProvider()
      );
    }
    console.log(
      `获取${contract.name} ${new Date(from).toLocaleString("zh")}->${new Date(to).toLocaleString("zh")}的数据`
    );
    return playbackApi.getChartData(`${contract.id}`, period.text, from, to, this.specsProvider());
  }

  subscribe(
    contract: ContractSimpleInfo,
    period: Period,
    callback: DatafeedSubscribeCallback
  ): void {
    this.onBarCallback = callback;
    if (
      this.onSubscription &&
      this.settings.item.id === contract.id &&
      this.settings.period === period.text
    ) {
      return;
    }
    this.settings.item = contract;
    this.settings.period === period.text;
    this.onSubscription = true;
    console.log(`订阅${this.name()}`);
  }

  unsubscribe(): void {
    console.log(`取消订阅${this.name()}`);
  }

  name() {
    return `${this.settings.item.id}#${this.settings.period}`;
  }

  onBar(bar: BarField): void {
    if (
      this.settings.item.unifiedSymbol !== bar.unifiedSymbol ||
      this.settings.item.channelType !== bar.channelType ||
      this.settings.period !== bar.interval ||
      !this.onBarCallback
    ) {
      return;
    }
    this.onBarCallback({
      timestamp: Number(bar.actionTimestamp),
      open: bar.openPrice,
      close: bar.closePrice,
      high: bar.highPrice,
      low: bar.lowPrice,
      volume: Number(bar.volumeDelta),
      oi: Number(bar.openInterest),
      interval: bar.interval
    });
  }
}

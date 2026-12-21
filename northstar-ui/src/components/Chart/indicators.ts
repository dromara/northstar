import { useIndicatorTypesStoreHook } from "@/store/modules/indicatorTypes";

/**
 * 多图同列的指标选项清单（由服务端 IndicatorTypeRegistry 元数据驱动，不再前端硬编码）。
 * 指标数值一律由服务端按 IndicatorSpec 重算（与交易复盘同一口径），
 * 因此选项即服务端注册表中的指标类型。
 */

/**
 * 获取主图指标选项
 */
export const mainIndicatorOptions = () =>
  useIndicatorTypesStoreHook()
    .types.filter(t => t.placement === "MAIN")
    .map(t => t.type);

/**
 * 获取副图指标选项
 */
export const subIndicatorOptions = () =>
  useIndicatorTypesStoreHook()
    .types.filter(t => t.placement === "SUB")
    .map(t => t.type);

// 中文名称映射（未知名称回退显示类型名）
const indicatorChnNameMap: Record<string, string> = {
  MA: "移动均线",
  EMA: "指数平滑移动均线",
  SMA: "简单平滑移动均线",
  BOLL: "布林带",
  SAR: "抛物线",
  BBI: "多空指标",
  PBX: "瀑布线",
  SP: "结算价",
  ZIGZAG: "Z字转向指标",
  VOL: "成交量",
  OI: "持仓量",
  MACD: "均线收敛背离指标",
  WR: "威廉指标",
  KDJ: "随机指标",
  RSI: "相对强弱指标",
  PSY: "心理线",
  OBV: "能量潮",
  ROC: "变动率",
  BIAS: "乖离率",
  CCI: "顺势指标",
  MTM: "动量线",
  DMI: "动向指标",
  DMA: "平行线差"
};

// 英文名称映射
const indicatorEngNameMap: Record<string, string> = {
  MA: "Moving Average",
  EMA: "Exponential Moving Average",
  SMA: "Simple Moving Average",
  BOLL: "Bollinger Bands",
  SAR: "Parabolic SAR",
  BBI: "Bull and Bear Index",
  PBX: "Waterfall Average Lines",
  SP: "Settlement Price",
  ZIGZAG: "ZigZag",
  VOL: "Volume",
  OI: "Open Interest",
  MACD: "Moving Average Convergence Divergence",
  WR: "Williams %R",
  KDJ: "Stochastic Oscillator",
  RSI: "Relative Strength Index",
  PSY: "Psychological Line",
  OBV: "On Balance Volume",
  ROC: "Price Rate of Change",
  BIAS: "Bias Ratio",
  CCI: "Commodity Channel Index",
  MTM: "Momentum Index",
  DMI: "Directional Movement Index",
  DMA: "Difference of Moving Averages"
};

/**
 * 获取指标中文名称
 */
export const indicatorChnName = (indicator: string) => {
  return indicatorChnNameMap[indicator] || indicator;
};

/**
 * 获取指标英文名称
 */
export const indicatorEngName = (indicator: string) => {
  return indicatorEngNameMap[indicator] || indicator;
};

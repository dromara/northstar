import type {
  Indicator,
  IndicatorDrawCallback,
  IndicatorFigureStyle,
  IndicatorTemplate,
  KLineData,
  SmoothLineStyle
} from "klinecharts";
import { IndicatorSeries, LineType, utils } from "klinecharts";
import type { IndicatorMetadata } from "types/northstar";

const colorOptions = [
  // 红色系
  "#FF1A1A",
  "#E00000",
  "#FFA8A8",
  "#D46868",
  // 黄色系
  "#8A9400",
  "#DBEB00",
  "#F4FF57",
  "#C3D100",
  // 绿色系
  "#008500",
  "#00C200",
  "#24FF24",
  "#8FFF8F",
  "#C7FFC7",
  // 紫色系
  "#C800FF",
  "#B152CB",
  "#E494F9",
  "#F2D1FA",
  "#AC6CBC",
  // 蓝色系
  "#9494FF",
  "#C7C7FF",
  "#6161FF",
  // 橙色系
  "#FF6600",
  "#B34700",
  "#FF9147",
  "#FFD7BD",
  // 青色系
  "#00F6FA",
  "#95F7F9",
  "#00B0B3",
  "#358A8D"
];
const LINE_TYPE = { LINES: "line", BARS: "bar", ZERO_BASED_BARS: "bar", DOTS: "circle" };

/** 指标线默认色：按线名散列取值，同一线名颜色稳定（可经 tooltip 设置图标自定义，见 indicatorStyleSettings） */
export const defaultColorOf = (name: string): string => {
  let hash = 0;
  for (let i = 0; i < name.length; i++) {
    hash = (hash * 31 + name.charCodeAt(i)) >>> 0;
  }
  return colorOptions[hash % colorOptions.length];
};

/** 指标实例上的样式覆盖（创建或 overrideIndicator 时透传），缺省回落到模板默认 */
const lineStyleOf = (indicator: Indicator): Partial<SmoothLineStyle> =>
  (indicator.styles?.lines?.[0] || {}) as Partial<SmoothLineStyle>;

export const makeTemplate = (indicatorMeta: IndicatorMetadata): IndicatorTemplate<KLineData> => {
  const color = defaultColorOf(indicatorMeta.name);

  let drawFn: IndicatorDrawCallback<KLineData> = undefined;
  if (indicatorMeta.style === "LINES") {
    drawFn = ({ ctx, kLineDataList, indicator, xAxis, yAxis }) => {
      const lineStyle = lineStyleOf(indicator);
      const data = kLineDataList
        .map((item, i) => ({
          index: i,
          value: item[indicator.name]
        }))
        .filter(item => !!item.value)
        .map(item => ({
          x: xAxis.convertToPixel(item.index),
          y: yAxis.convertToPixel(item.value)
        }));
      utils.drawLine(
        ctx,
        { coordinates: data },
        {
          style: LineType.Solid,
          smooth: false,
          size: lineStyle.size ?? 1,
          color: lineStyle.color ?? color
        }
      );
      return false;
    };
  }

  const lineType = LINE_TYPE[indicatorMeta.style];
  return {
    name: indicatorMeta.name,
    series: IndicatorSeries.Normal,
    calcParams: [],
    precision: 2,
    shouldOhlc: false,
    figures: [
      {
        key: indicatorMeta.name,
        title: "",
        type: lineType,
        baseValue: indicatorMeta.style === "ZERO_BASED_BARS" ? 0 : undefined,
        styles: (data, indicator, defaultStyles): IndicatorFigureStyle => {
          const { current } = data;
          if (lineType === "bar") {
            const style = defaultStyles.bars.find(styles => styles.style === "fill");
            const kData = current.kLineData;
            const value = kData?.[indicatorMeta.name];
            if (indicatorMeta.style === "ZERO_BASED_BARS") {
              // 零基柱（如 MACD 柱）：按值正负着色
              if (value > 0) {
                return { color: style.upColor };
              }
              if (value < 0) {
                return { color: style.downColor };
              }
              return { color: style.noChangeColor };
            }
            // 普通柱（如成交量）：跟随所属K线涨跌着色（红涨绿跌随用户配色偏好）
            if (kData) {
              if (kData.close > kData.open) {
                return { color: style.upColor };
              }
              if (kData.close < kData.open) {
                return { color: style.downColor };
              }
            }
            return { color: style.noChangeColor };
          }
          return { color: lineStyleOf(indicator).color ?? color };
        }
      }
    ],
    calc: (dataList: KLineData[]) => dataList,
    draw: drawFn
  };
};

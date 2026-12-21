// tslint:disable
import { useMultichartsStoreHook } from "@/store/modules/multicharts";
import {
  LineType,
  PolygonType,
  TooltipIconPosition,
  type DeepPartial,
  type KLineData,
  type Styles
} from "klinecharts";
import { useI18n } from "vue-i18n";
import { deviceDetection } from "@pureadmin/utils";

export function getCandleToolTip(symbolName: string, periodText: string): DeepPartial<Styles> {
  const isMobile = deviceDetection();
  const extraInfo = isMobile
    ? []
    : [
        { title: "symbol", value: symbolName },
        { title: "period", value: periodText },
        { title: "time", value: "{time}" },
        { title: "open", value: "{open}" },
        { title: "high", value: "{high}" },
        { title: "low", value: "{low}" },
        { title: "close", value: "{close}" },
        { title: "volume", value: "{volume}" }
      ];
  return {
    candle: {
      tooltip: {
        custom: [...extraInfo]
      }
    }
  };
}

export function getTheme(theme: string, localeValue?: string): DeepPartial<Styles> {
  const preferenceStore = useMultichartsStoreHook();
  // 调用方未传 locale 时回退到 useI18n（仅可在 setup 同步上下文使用）；
  // 异步流程（如复盘图表的数据回调）必须显式传入 locale，避免脱离 setup 上下文调用 useI18n
  const resolvedLocale = localeValue ?? useI18n().locale.value;
  const textColorDark = "#929AA5";
  const textHighlight = "rgba(255, 255, 0, 0.7)";
  const gridColorDark = "#292929";
  const axisLineColorDark = "#666666";
  const crossTextBackgroundColorDark = "#373a40";

  const textColorLight = "#76808F";
  const gridColorLight = "#ededed";
  const axisLineColorLight = "#DDDDDD";
  const crossTextBackgroundColorLight = "#686d76";

  const preference = preferenceStore.loadPreference();
  const GREEN = "#039177";
  const RED = "#D82914";
  const upColor =
    (resolvedLocale === "zh" && preference.klineColorPreference === "followLocale") ||
    preference.klineColorPreference === "redUpGreenDown"
      ? RED
      : GREEN;
  const downColor =
    (resolvedLocale === "zh" && preference.klineColorPreference === "followLocale") ||
    preference.klineColorPreference === "redUpGreenDown"
      ? GREEN
      : RED;

  const textColor = theme === "dark" ? textColorDark : textColorLight;
  const gridColor = theme === "dark" ? gridColorDark : gridColorLight;
  const axisLineColor = theme === "dark" ? axisLineColorDark : axisLineColorLight;
  const crossLineColor = theme === "dark" ? axisLineColorDark : axisLineColorLight;
  const crossTextBackgroundColor =
    theme === "dark" ? crossTextBackgroundColorDark : crossTextBackgroundColorLight;
  return {
    grid: {
      horizontal: {
        color: gridColor
      },
      vertical: {
        color: gridColor
      }
    },
    candle: {
      bar: {
        upColor: upColor,
        downColor: downColor,
        upBorderColor: upColor,
        downBorderColor: downColor,
        upWickColor: upColor,
        downWickColor: downColor
      },
      priceMark: {
        high: {
          color: textColor
        },
        low: {
          color: textColor
        },
        last: {
          upColor: upColor,
          downColor: downColor
        }
      },
      tooltip: {
        text: {
          color: textColor
        }
      }
    },
    overlay: {
      point: {
        color: "#181818",
        borderColor: "rgba(22, 119, 255, 1)",
        borderSize: 2,
        radius: 5,
        activeColor: "#181818",
        activeBorderColor: "rgba(22, 119, 255, 1)",
        activeBorderSize: 3,
        activeRadius: 5
      }
    },
    indicator: {
      ohlc: {
        upColor: upColor,
        downColor: downColor
      },
      lines: [
        { style: LineType.Solid, smooth: false, size: 1, dashedValue: [2, 2], color: "#FF9600" },
        { style: LineType.Solid, smooth: false, size: 1, dashedValue: [2, 2], color: "#935EBD" },
        { style: LineType.Solid, smooth: false, size: 1, dashedValue: [2, 2], color: "#2196F3" },
        { style: LineType.Solid, smooth: false, size: 1, dashedValue: [2, 2], color: "#E11D74" },
        { style: LineType.Solid, smooth: false, size: 1, dashedValue: [2, 2], color: "#01C5C4" },
        { style: LineType.Solid, smooth: false, size: 1, dashedValue: [2, 2], color: "#8FFF8F" },
        { style: LineType.Solid, smooth: false, size: 1, dashedValue: [2, 2], color: "#F2D1FA" },
        { style: LineType.Solid, smooth: false, size: 1, dashedValue: [2, 2], color: "#C83C3C" },
        { style: LineType.Solid, smooth: false, size: 1, dashedValue: [2, 2], color: "#00B0B3" },
        { style: LineType.Solid, smooth: false, size: 1, dashedValue: [2, 2], color: "#DBEB00" }
      ],
      bars: [
        {
          style: PolygonType.Fill,
          upColor: upColor,
          downColor: downColor
        },
        {
          style: PolygonType.Stroke,
          upColor: upColor,
          downColor: downColor
        },
        {
          style: PolygonType.StrokeFill,
          upColor: upColor,
          downColor: downColor
        }
      ],
      circles: [
        {
          style: PolygonType.Fill,
          upColor: upColor,
          downColor: downColor
        },
        {
          style: PolygonType.Stroke,
          upColor: upColor,
          downColor: downColor
        },
        {
          style: PolygonType.StrokeFill,
          upColor: upColor,
          downColor: downColor
        }
      ],
      tooltip: {
        icons: [
          {
            id: "setting",
            position: TooltipIconPosition.Middle,
            marginLeft: 0,
            marginTop: 1,
            marginBottom: 0,
            marginRight: 0,
            paddingLeft: 0,
            paddingTop: 0,
            paddingRight: 0,
            paddingBottom: 0,
            icon: "\ue902",
            fontFamily: "icomoon",
            size: 14,
            color: textColorDark,
            activeColor: textHighlight,
            backgroundColor: "transparent"
          },
          {
            id: "visible",
            position: TooltipIconPosition.Middle,
            marginLeft: 8,
            marginTop: 1,
            marginRight: 0,
            marginBottom: 0,
            paddingLeft: 0,
            paddingTop: 0,
            paddingRight: 0,
            paddingBottom: 0,
            icon: "\ue903",
            fontFamily: "icomoon",
            size: 14,
            color: textColorDark,
            activeColor: textHighlight,
            backgroundColor: "transparent"
          },
          {
            id: "invisible",
            position: TooltipIconPosition.Middle,
            marginLeft: 8,
            marginTop: 1,
            marginRight: 0,
            marginBottom: 0,
            paddingLeft: 0,
            paddingTop: 0,
            paddingRight: 0,
            paddingBottom: 0,
            icon: "\ue901",
            fontFamily: "icomoon",
            size: 14,
            color: textColorDark,
            activeColor: textHighlight,
            backgroundColor: "transparent"
          }
        ]
      }
    },
    xAxis: {
      axisLine: {
        color: axisLineColor
      },
      tickLine: {
        color: axisLineColor
      },
      tickText: {
        color: textColor
      }
    },
    yAxis: {
      axisLine: {
        color: axisLineColor
      },
      tickLine: {
        color: axisLineColor
      },
      tickText: {
        color: textColor
      }
    },
    separator: {
      color: axisLineColor
    },
    crosshair: {
      horizontal: {
        line: {
          color: crossLineColor
        },
        text: {
          backgroundColor: crossTextBackgroundColor
        }
      },
      vertical: {
        line: {
          color: crossLineColor
        },
        text: {
          backgroundColor: crossTextBackgroundColor
        }
      }
    }
  };
}

/**
 * 合并向前加载的历史数据与当前数据。
 * 后端历史数据查询区间为 (from, to] 闭区间，返回结果可能包含与当前数据首根K线
 * 时间戳相同的边界K线，此处统一剔除，避免拼接后出现重复K线。
 */
export function mergeHistoryData(older: KLineData[], current: KLineData[]): KLineData[] {
  if (!current.length) {
    return older;
  }
  const firstTimestamp = current[0].timestamp;
  return [...older.filter(item => item.timestamp < firstTimestamp), ...current];
}

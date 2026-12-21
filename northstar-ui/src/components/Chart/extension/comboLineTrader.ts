import type { Bounding, Coordinate, OverlayTemplate } from "klinecharts";

import { LineType } from "klinecharts";
import { transformI18n } from "@/plugins/i18n";

const makeLine = (coordinate: Coordinate, bounding: Bounding, style: any, text: string) => {
  return [
    {
      type: "line",
      attrs: { coordinates: [coordinate, { x: bounding.width, y: coordinate.y }] },
      styles: style.line
    },
    {
      type: "text",
      ignoreEvent: true,
      attrs: {
        x: Math.max(coordinate.x, 0),
        y: coordinate.y,
        text: text,
        baseline: "bottom"
      },
      styles: style.text
    }
  ];
};

const makeStyle = (lineStyle: LineType, dashedValue: number[]) => {
  return {
    line: {
      style: lineStyle,
      smooth: false,
      size: 1,
      dashedValue: dashedValue
    }
  };
};

const makeEntryLineStyle = () => {
  return makeStyle(LineType.Dashed, [40, 10, 3, 10]);
};

const makeTakeProfitStyle = () => {
  return makeStyle(LineType.Dashed, [10, 20]);
};

const makeStopLossStyle = () => {
  return makeStyle(LineType.Dashed, [20, 10]);
};

const styleMatrix = {
  long_higher: makeTakeProfitStyle(),
  short_lower: makeTakeProfitStyle(),
  long_lower: makeStopLossStyle(),
  short_higher: makeStopLossStyle()
};

const comboLineTrader: OverlayTemplate = {
  name: "comboLineTrader",
  totalStep: 4,
  needDefaultPointFigure: true,
  needDefaultYAxisFigure: true,
  createPointFigures: ({ coordinates, bounding, overlay, yAxis }) => {
    const nameMatrix = {
      long_higher: `${transformI18n("tradePlan.takeProfit")}`,
      short_lower: `${transformI18n("tradePlan.takeProfit")}`,
      long_lower: `${transformI18n("tradePlan.stopLoss")}`,
      short_higher: `${transformI18n("tradePlan.stopLoss")}`
    };
    let orderLine = [];
    let stopLossLine = [];
    let takeProfitLine = [];
    const dirGroup =
      overlay.extendData.position === "long"
        ? transformI18n("contextmenu.lineTrade.longPosition")
        : transformI18n("contextmenu.lineTrade.shortPosition");
    if (coordinates.length >= 1) {
      const lineName = `[${dirGroup.substring(0, 1)}]${transformI18n("tradePlan.entry")}`;
      const style = makeEntryLineStyle();
      orderLine = makeLine(coordinates[0], bounding, style, lineName);
      overlay.extendData.entryPrice = yAxis.convertFromPixel(coordinates[0].y);
    }
    if (coordinates.length >= 2) {
      const dir = overlay.extendData.position;
      const watermark =
        coordinates[1].y < coordinates[0].y
          ? "higher"
          : coordinates[1].y > coordinates[0].y
            ? "lower"
            : "";
      const key = `${dir}_${watermark}`;
      const lineName = `[${dirGroup.substring(0, 1)}]${nameMatrix[key]}`;
      const style = styleMatrix[key];
      if (["long_higher", "short_lower"].includes(key)) {
        takeProfitLine = makeLine(
          { x: coordinates[0].x, y: coordinates[1].y },
          bounding,
          style,
          lineName
        );
        overlay.extendData.takeProfit = yAxis.convertFromPixel(coordinates[1].y);
      }
      if (["long_lower", "short_higher"].includes(key)) {
        stopLossLine = makeLine(
          { x: coordinates[0].x, y: coordinates[1].y },
          bounding,
          style,
          lineName
        );
        overlay.extendData.stopLoss = yAxis.convertFromPixel(coordinates[1].y);
      }
    }
    if (coordinates.length >= 3) {
      const dir = overlay.extendData.position;
      const watermark =
        coordinates[2].y < coordinates[0].y
          ? "higher"
          : coordinates[2].y > coordinates[0].y
            ? "lower"
            : "";
      const key = `${dir}_${watermark}`;
      const lineName = `[${dirGroup.substring(0, 1)}]${nameMatrix[key]}`;
      const style = styleMatrix[key];
      if (!takeProfitLine.length && ["long_higher", "short_lower"].includes(key)) {
        takeProfitLine = makeLine(
          { x: coordinates[0].x, y: coordinates[2].y },
          bounding,
          style,
          lineName
        );
        overlay.extendData.takeProfit = yAxis.convertFromPixel(coordinates[2].y);
      }
      if (!stopLossLine.length && ["long_lower", "short_higher"].includes(key)) {
        stopLossLine = makeLine(
          { x: coordinates[0].x, y: coordinates[2].y },
          bounding,
          style,
          lineName
        );
        overlay.extendData.stopLoss = yAxis.convertFromPixel(coordinates[2].y);
      }
    }

    return [...orderLine, ...takeProfitLine, ...stopLossLine];
  }
};

export default comboLineTrader;

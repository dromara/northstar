import { transformI18n } from "@/plugins/i18n";
import type { Bounding, Coordinate, OverlayTemplate } from "klinecharts";

import { LineType } from "klinecharts";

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

const makeTakeProfitStyle = () => {
  return makeStyle(LineType.Dashed, [10, 20]);
};

const makeStopLossStyle = () => {
  return makeStyle(LineType.Dashed, [20, 10]);
};

const simpleLineTrader: OverlayTemplate = {
  name: "simpleLineTrader",
  totalStep: 2,
  needDefaultPointFigure: true,
  needDefaultYAxisFigure: true,
  createPointFigures: ({ coordinates, bounding, overlay, yAxis }) => {
    if (coordinates.length >= 1) {
      if (overlay.extendData.type === "takeProfit") {
        const style = makeTakeProfitStyle();
        const dirGroup =
          overlay.extendData.position === "long"
            ? transformI18n("contextmenu.lineTrade.longPosition")
            : transformI18n("contextmenu.lineTrade.shortPosition");
        const lineName = `[${dirGroup.substring(0, 1)}]${transformI18n("tradePlan.takeProfit")}`;
        overlay.extendData.takeProfit = yAxis.convertFromPixel(coordinates[0].y);
        return makeLine(coordinates[0], bounding, style, lineName);
      }
      if (overlay.extendData.type === "stopLoss") {
        const style = makeStopLossStyle();
        const dirGroup =
          overlay.extendData.position === "long"
            ? transformI18n("contextmenu.lineTrade.longPosition")
            : transformI18n("contextmenu.lineTrade.shortPosition");
        const lineName = `[${dirGroup.substring(0, 1)}]${transformI18n("tradePlan.stopLoss")}`;
        overlay.extendData.stopLoss = yAxis.convertFromPixel(coordinates[0].y);
        return makeLine(coordinates[0], bounding, style, lineName);
      }
    }
    return [];
  }
};

export default simpleLineTrader;

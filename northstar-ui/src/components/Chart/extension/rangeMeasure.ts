/**
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at

 * http://www.apache.org/licenses/LICENSE-2.0

 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import { type KLineData, type OverlayTemplate, utils } from "klinecharts";
import { transformI18n } from "@/plugins/i18n";
import moment from "moment";

const rangeMeasure: OverlayTemplate = {
  name: "rangeMeasure",
  totalStep: 3,
  needDefaultPointFigure: true,
  needDefaultXAxisFigure: true,
  needDefaultYAxisFigure: true,
  createPointFigures: ({ overlay, coordinates, bounding, xAxis, yAxis }) => {
    if (coordinates.length == 1) {
      return [
        {
          type: "polygon",
          attrs: {
            coordinates: [
              { x: 0, y: 0 },
              {
                x: coordinates[0].x,
                y: 0
              },
              {
                x: coordinates[0].x,
                y: bounding.height
              },
              { x: 0, y: bounding.height }
            ]
          },
          styles: {
            style: "stroke_fill",
            color: "rgba(24, 24, 24, 0.8)"
          }
        }
      ];
    }
    if (coordinates.length >= 2) {
      const klineData: KLineData[] = overlay.extendData;
      const endX = Math.min(coordinates[1].x, xAxis.convertToPixel(klineData.length - 1));
      const startIndex: number = xAxis.convertFromPixel(coordinates[0].x);
      const endIndex: number = xAxis.convertFromPixel(endX);
      if (startIndex >= endIndex) {
        return [];
      }
      const rangeData: KLineData[] = klineData.slice(startIndex, endIndex + 1);
      const startTime = moment(klineData[startIndex].timestamp).format("YYYY-MM-DD HH:mm");
      const endTime = moment(klineData[endIndex].timestamp).format("YYYY-MM-DD HH:mm");
      const rangeStart = klineData[startIndex].open;
      const rangeEnd = klineData[endIndex].close;
      const highPrice = rangeData.reduce(
        (prev, curr) => Math.max(prev, curr.high),
        klineData[startIndex].high
      );
      const lowPrice = rangeData.reduce(
        (prev, curr) => Math.min(prev, curr.low),
        klineData[startIndex].low
      );
      const volumeTotal = utils.formatBigNumber(
        klineData.slice(startIndex, endIndex + 1).reduce((prev, curr) => prev + curr.volume, 0)
      );
      const highRatio = (highPrice / rangeStart - 1) * 100;
      const lowRatio = (lowPrice / rangeStart - 1) * 100;
      const netPriceDiff = rangeEnd - rangeStart;
      const netPriceDiffRatio = (rangeEnd / rangeStart - 1) * 100;

      const timeRangeText = `${transformI18n("contextmenu.drawingToolsOptions.rangeMeasureTooltips.timeRange")}: ${startTime} - ${endTime}`;
      const barsText = `${transformI18n("contextmenu.drawingToolsOptions.rangeMeasureTooltips.bars")}: ${rangeData.length}`;
      const priceRangeText = `${transformI18n("contextmenu.drawingToolsOptions.rangeMeasureTooltips.priceRange")}: [ ${lowPrice} (${lowRatio.toFixed(2)}%), ${highPrice} (${highRatio.toFixed(2)}%) ]`;
      const volumeTotalText = `${transformI18n("contextmenu.drawingToolsOptions.rangeMeasureTooltips.volumeTotal")}: ${volumeTotal}`;
      const netPriceDiffText = `${transformI18n("contextmenu.drawingToolsOptions.rangeMeasureTooltips.netPriceDiff")}: ${netPriceDiff.toFixed(2)} (${netPriceDiffRatio.toFixed(2)}%)`;

      const BUCKETS = Math.min(50, rangeData.length);
      const bucketSize = (highPrice - lowPrice) / BUCKETS;
      const sumVolume = rangeData.map(item => item.volume).reduce((prev, item) => prev + item);
      const bucketArr = Array.from({ length: BUCKETS }, () => 0);

      rangeData.forEach(item => {
        const partialVol = item.volume / 4;
        const offsetC = parseInt((item.close - lowPrice) / bucketSize);
        const offsetH = parseInt((item.high - lowPrice) / bucketSize);
        const offsetL = parseInt((item.low - lowPrice) / bucketSize);
        bucketArr[offsetC] += (partialVol * 2) / sumVolume;
        bucketArr[offsetH] += partialVol / sumVolume;
        bucketArr[offsetL] += partialVol / sumVolume;
      });

      const bucketHeight =
        (yAxis.convertToPixel(bucketSize + lowPrice) - yAxis.convertToPixel(lowPrice)) * 0.8;

      const totalWidth = (xAxis.convertToPixel(endIndex) - xAxis.convertToPixel(startIndex)) * 10;

      const volBarFigures = bucketArr.map((bucket, i) => {
        return {
          type: "polygon",
          attrs: {
            coordinates: [
              {
                x: xAxis.convertToPixel(startIndex),
                y: yAxis.convertToPixel(lowPrice + i * bucketSize) - bucketHeight / 2
              },
              {
                x: xAxis.convertToPixel(startIndex) + bucket * totalWidth,
                y: yAxis.convertToPixel(lowPrice + i * bucketSize) - bucketHeight / 2
              },
              {
                x: xAxis.convertToPixel(startIndex) + bucket * totalWidth,
                y: yAxis.convertToPixel(lowPrice + i * bucketSize) + bucketHeight / 2
              },
              {
                x: xAxis.convertToPixel(startIndex),
                y: yAxis.convertToPixel(lowPrice + i * bucketSize) + bucketHeight / 2
              }
            ]
          },
          styles: {
            style: "stroke_fill",
            color: "rgba(255, 255, 0, 0.3)",
            borderColor: "rgba(255, 255, 0, 0.3)"
          }
        };
      });

      return [
        ...volBarFigures,
        {
          type: "polygon",
          attrs: {
            coordinates: [
              { x: 0, y: 0 },
              {
                x: coordinates[0].x,
                y: 0
              },
              {
                x: coordinates[0].x,
                y: bounding.height
              },
              { x: 0, y: bounding.height }
            ]
          },
          styles: {
            style: "stroke_fill",
            color: "rgba(24, 24, 24, 0.8)"
          }
        },
        {
          type: "polygon",
          attrs: {
            coordinates: [
              {
                x: endX,
                y: 0
              },
              {
                x: bounding.width,
                y: 0
              },
              {
                x: bounding.width,
                y: bounding.height
              },
              {
                x: endX,
                y: bounding.height
              }
            ]
          },
          styles: {
            style: "stroke_fill",
            color: "rgba(24, 24, 24, 0.8)"
          }
        },
        {
          type: "text",
          attrs: {
            x: coordinates[0].x,
            y: bounding.height - 19,
            text: `${timeRangeText}   ${barsText}`,
            baseline: "bottom"
          }
        },
        {
          type: "text",
          attrs: {
            x: coordinates[0].x,
            y: bounding.height,
            text: `${priceRangeText}   ${netPriceDiffText}   ${volumeTotalText}`,
            baseline: "bottom"
          }
        }
      ];
    }
    return [];
  }
};

export default rangeMeasure;

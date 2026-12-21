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

import type { OverlayTemplate } from "klinecharts";
import { transformI18n } from "@/plugins/i18n";

const profitLossRatio: OverlayTemplate = {
  name: "profitLossRatio",
  totalStep: 4,
  needDefaultPointFigure: true,
  needDefaultXAxisFigure: true,
  needDefaultYAxisFigure: true,
  createPointFigures: ({ coordinates }) => {
    if (coordinates.length == 2) {
      return [
        {
          type: "polygon",
          attrs: {
            coordinates: [
              coordinates[0],
              { x: coordinates[1].x, y: coordinates[0].y },
              coordinates[1],
              { x: coordinates[0].x, y: coordinates[1].y }
            ]
          },
          styles: {
            style: "stroke_fill",
            color: "rgba(255, 0, 0, 0.15)"
          }
        }
      ];
    } else if (coordinates.length > 2) {
      const profit = Math.min(
        Math.abs(coordinates[2].y - coordinates[0].y),
        Math.abs(coordinates[2].y - coordinates[1].y)
      );
      const loss = Math.abs(coordinates[0].y - coordinates[1].y);
      const ratio = loss ? profit / loss : 0;
      return [
        {
          type: "polygon",
          attrs: {
            coordinates: [
              coordinates[0],
              { x: coordinates[1].x, y: coordinates[0].y },
              coordinates[1],
              { x: coordinates[0].x, y: coordinates[1].y }
            ]
          },
          styles: {
            style: "stroke_fill",
            color: "rgba(255, 0, 0, 0.15)"
          }
        },
        {
          type: "polygon",
          attrs: {
            coordinates: [
              coordinates[1],
              { x: coordinates[1].x, y: coordinates[2].y },
              { x: coordinates[0].x, y: coordinates[2].y },
              { x: coordinates[0].x, y: coordinates[1].y }
            ]
          },
          styles: { style: "stroke_fill", color: "rgba(22, 119, 255, 0.15)" }
        },
        {
          type: "text",
          attrs: {
            x: (coordinates[0].x + coordinates[1].x - 70) / 2,
            y: coordinates[2].y,
            text: `${transformI18n("contextmenu.drawingToolsOptions.profitLossRatio")}: ${ratio.toFixed(1)}`,
            baseline: "bottom"
          }
        }
      ];
    }
    return [];
  }
};

export default profitLossRatio;

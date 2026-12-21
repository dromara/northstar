import type { OverlayTemplate } from "klinecharts";

const text: OverlayTemplate = {
  name: "text",
  totalStep: 2,
  needDefaultPointFigure: true,
  extendData: { text: "" },
  styles: {
    text: {
      color: "#FFFFFF",
      family: "sans-serif",
      size: 12
    }
  },
  createPointFigures: ({ coordinates, overlay }) => {
    if (coordinates.length > 0 && overlay.extendData.text) {
      return [
        {
          type: "text",
          attrs: {
            x: coordinates[0].x,
            y: coordinates[0].y,
            text: overlay.extendData.text,
            baseline: "middle"
          },
          styles: {
            backgroundColor: "none"
          }
        }
      ];
    }
    return [];
  }
};

export default text;

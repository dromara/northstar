/**
 * 指标线样式设置弹窗：点击任意指标 tooltip 的设置图标，即可一次性设置当前图表上
 * 所有指标线的颜色与线宽（不限于点击图标所在的指标组），即时生效并写入本地缓存；
 * 柱状指标（如 VOL/MACD 柱）随K线涨跌着色，不提供颜色设置。
 */
import { ElMessageBox } from "element-plus";
import { h } from "vue";
import { LineType, type Chart, type Indicator, type IndicatorStyle } from "klinecharts";
import IndicatorStyleSettings from "@/components/Chart/src/IndicatorStyleSettings.vue";
import { effectiveLineStyleOf, saveLineStyle } from "@/utils/indicatorStyleSettings";
import { transformI18n } from "@/plugins/i18n";

export interface IndicatorStyleSettingsOptions {
  /** 弹窗挂载容器（全屏图表内弹窗需要，缺省挂 body） */
  appendTo?: HTMLElement;
}

/** 打开指标线样式设置弹窗（点击任意指标 tooltip 设置图标时调用） */
export const openIndicatorStyleSettings = (
  chart: Chart,
  options: IndicatorStyleSettingsOptions = {}
) => {
  // getIndicatorByPaneId() 无参返回全部窗格的指标（窗格创建序，主图在前）
  const indicatorsByPane = chart.getIndicatorByPaneId() as Map<string, Map<string, Indicator>>;
  const lines = [...(indicatorsByPane?.values() || [])]
    .flatMap(byName => [...byName.values()])
    .filter(ind => ind.figures?.[0]?.type !== "bar")
    .map(ind => ({ name: ind.name, ...effectiveLineStyleOf(ind) }));
  if (!lines.length) {
    return;
  }
  ElMessageBox({
    title: transformI18n("contextmenu.indicatorStyleSettings"),
    // 宽度按内容精确设定：内容区 272px（名称80 + 色块24 + 间距12 + 输入框156）+ 两侧各12px内边距，
    // 使弹窗左右留白相等；调整宽度时需同步修改组件内输入框宽度
    customStyle: { width: "296px" },
    customClass: "indicator-style-settings-box",
    showConfirmButton: false,
    appendTo: options.appendTo ?? "body",
    message: h(IndicatorStyleSettings, {
      lines,
      onChange: ({ name, color, size }) => {
        const styles: Partial<IndicatorStyle> = {
          lines: [{ color, size, style: LineType.Solid, smooth: false, dashedValue: [] }]
        };
        // 不传 paneId：指标线名全图表唯一，overrideIndicator 会跨窗格按名匹配
        chart.overrideIndicator({ name, styles });
        saveLineStyle(name, color, size);
      }
    })
  });
};

/** 统一的 tooltip 图标点击处理：显隐切换 + 样式设置 */
export const handleIndicatorTooltipIconClick = (
  chart: Chart,
  data: any,
  options: IndicatorStyleSettingsOptions = {}
) => {
  if (!data?.indicatorName) {
    return;
  }
  switch (data.iconId) {
    case "visible": {
      chart.overrideIndicator({ name: data.indicatorName, visible: true }, data.paneId);
      break;
    }
    case "invisible": {
      chart.overrideIndicator({ name: data.indicatorName, visible: false }, data.paneId);
      break;
    }
    case "setting": {
      openIndicatorStyleSettings(chart, options);
      break;
    }
  }
};

/**
 * 服务端指标透传渲染：指标数值由服务端按 IndicatorSpec 重算（与交易复盘同一口径），
 * 前端只做透传——数值并入K线行（字段名 = 指标线名），注册 calc 恒等透传模板后按组挂载。
 */
import { registerIndicator, type Chart, type KLineData } from "klinecharts";
import { makeTemplate } from "@/utils/indicatorTemplate";
import { cachedIndicatorStyles, indicatorTooltipDataSource } from "@/utils/indicatorStyleSettings";
import type { IndicatorVO } from "types/northstar";

/** 已注册过的透传模板（全局共享，避免重复注册导致指标颜色不断变化） */
const registeredTemplates = new Set<string>();

/** 指标线数值并入K线行（字段名 = 指标线名，如 MA20 / DIFF / VOL） */
export const mergeIndicatorValues = (indicators: IndicatorVO[], rows: KLineData[]) => {
  const rowByTs = new Map(rows.map(row => [row.timestamp, row]));
  indicators.forEach(ind => {
    const field = ind.metadata.name;
    ind.data.forEach(tv => {
      const row = rowByTs.get(tv.timestamp);
      if (row) row[field] = tv.value;
    });
  });
};

export interface MountedIndicator {
  paneId: string;
  name: string;
}

export interface ServerIndicatorMountOptions {
  /** 副图窗格ID（默认 pane_<组名>；复盘图表用 sub_<组名>） */
  subPaneId?: (group: string) => string;
  /**
   * tooltip 图标定制（如某场景需要隐藏操作图标）：入参为指标线名，
   * 返回 klinecharts 的 createTooltipDataSource 回调；
   * 缺省展示「设置 + 显隐切换」图标（样式设置弹窗见 indicatorStyleSettings）
   */
  createTooltipDataSource?: (indicatorName: string) => (tooltipArgs: any) => { icons: any[] };
}

/**
 * 挂载服务端指标：主图指标固定在 candle_pane，副图指标按组（如 MACD 三线同组）各占一个窗格。
 * 返回挂载清单（窗格 + 线名），便于后续卸载。
 */
export const mountServerIndicators = (
  chart: Chart,
  indicators: IndicatorVO[],
  options: ServerIndicatorMountOptions = {}
): MountedIndicator[] => {
  const subPaneId = options.subPaneId ?? (group => `pane_${group}`);
  const subPanes = new Map<string, string>();
  const mounted: MountedIndicator[] = [];
  indicators.forEach(ind => {
    const meta = ind.metadata;
    if (!registeredTemplates.has(meta.name)) {
      registerIndicator(makeTemplate(meta));
      registeredTemplates.add(meta.name);
    }
    let paneId = "candle_pane";
    if (meta.placement !== "MAIN") {
      if (!subPanes.has(meta.group)) {
        subPanes.set(meta.group, subPaneId(meta.group));
      }
      paneId = subPanes.get(meta.group);
    }
    chart.createIndicator(
      {
        name: meta.name,
        styles: cachedIndicatorStyles(meta.name),
        // @ts-expect-error klinecharts 类型定义未包含 createTooltipDataSource
        createTooltipDataSource: options.createTooltipDataSource
          ? options.createTooltipDataSource(meta.name)
          : indicatorTooltipDataSource()
      },
      true,
      { id: paneId }
    );
    mounted.push({ paneId, name: meta.name });
  });
  return mounted;
};

/** 卸载服务端指标（按挂载清单逐条移除） */
export const unmountServerIndicators = (chart: Chart, mounted: MountedIndicator[]) => {
  mounted.forEach(({ paneId, name }) => chart.removeIndicator(paneId, name));
};

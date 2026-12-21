import type { Chart } from "klinecharts";
import type { IndicatorGroup, IndicatorSettings, IndicatorMetadata } from "types/northstar";
import { message } from "@/utils/message";
import { transformI18n } from "@/plugins/i18n";
import { cachedIndicatorStyles, indicatorTooltipDataSource } from "@/utils/indicatorStyleSettings";

// 主图窗格
const MAIN_PANE = "candle_pane";
// 副图窗格
const SUB_PANES = ["sub_pane1", "sub_pane2", "sub_pane3", "sub_pane4", "sub_pane5"];
// 指标可放置的窗格
const ALL_PANES = [MAIN_PANE, ...SUB_PANES];

/**
 * 挂载单个指标线：透传本地缓存的样式（颜色/线宽，经 tooltip 设置图标调整），
 * 并展示「设置 + 显隐切换」tooltip 图标
 */
const createIndicator = (chart: Chart, member: IndicatorMetadata, pane: string) =>
  chart.createIndicator(
    {
      name: member.name,
      styles: cachedIndicatorStyles(member.name),
      // @ts-expect-error klinecharts 类型定义未包含 createTooltipDataSource
      createTooltipDataSource: indicatorTooltipDataSource()
    },
    true,
    { id: pane }
  );

/**
 * 将指标按组聚合：以 ind.group 为组键，空串表示无组（独立指标），回退以 ind.name 为组键。
 * 组内成员保持原有顺序，组的 placement 取首个成员的 placement，返回按组名排序的数组。
 */
export function groupIndicators(indicators: IndicatorMetadata[]): IndicatorGroup[] {
  const groupMap = new Map<string, IndicatorGroup>();
  indicators.forEach(ind => {
    const key = ind.group || ind.name;
    const existing = groupMap.get(key);
    if (existing) {
      existing.members.push(ind);
    } else {
      groupMap.set(key, { name: key, members: [ind], placement: ind.placement });
    }
  });
  return [...groupMap.values()].sort((a, b) => a.name.localeCompare(b.name));
}

interface ModuleChartIndicatorOptions {
  // 本地缓存键，通常由 模组名 + 合约ID 组成；未选定合约时返回空值
  storageKey: () => string | undefined;
  // 当前周期与合约下可用的指标列表
  availableIndicators: () => IndicatorMetadata[];
  // 目标图表实例
  getChart: () => Chart | undefined;
}

/**
 * 模组图表指标的本地缓存与恢复机制（按“指标组”组织）：
 * - 指标组设置按“模组 + 合约”维度持久化到 localStorage，与周期无关；
 * - 同组指标共享同一窗格，同名组只保留一份设置，避免重复添加；
 * - 窗格按组的 placement 自动分配：MAIN 组固定主图，SUB 组依次占用空闲副图（sub_pane1~5），无空闲副图时告警并跳过；
 * - 切换周期或合约时调用 restore()，会自动移除旧指标并恢复当前周期下仍有可用成员的指标组。
 */
export function useModuleChartIndicators(options: ModuleChartIndicatorOptions) {
  const loadSettings = (): IndicatorSettings[] => {
    const key = options.storageKey();
    if (!key) return [];
    const data = localStorage.getItem(key);
    if (!data) return [];
    const settings = JSON.parse(data);
    if (!Array.isArray(settings)) return [];
    // 旧格式按单指标存储（{indicator, pane}），没有 members 数组，直接丢弃使旧缓存平滑失效
    return settings.filter(item => Array.isArray(item?.members));
  };

  const saveSettings = (settings: IndicatorSettings[]) => {
    const key = options.storageKey();
    if (key) {
      localStorage.setItem(key, JSON.stringify(settings));
    }
  };

  const removeAllIndicators = () => {
    const chart = options.getChart();
    if (chart) {
      ALL_PANES.forEach(pane => chart.removeIndicator(pane));
    }
  };

  // 添加指标组并写入缓存；同名组不重复添加，窗格按组的 placement 自动分配
  const add = (groups: IndicatorGroup[]) => {
    const chart = options.getChart();
    if (!chart || !options.storageKey()) return;
    const settings = loadSettings();
    groups.forEach(group => {
      if (settings.some(item => item.group === group.name)) return;
      const pane =
        group.placement === "MAIN"
          ? MAIN_PANE
          : SUB_PANES.find(p => !settings.some(item => item.pane === p));
      if (!pane) {
        // 副图窗格已占满，提示并跳过该组
        message(transformI18n("moduleRt.noFreePane"), { type: "warning" });
        return;
      }
      group.members.forEach(member => createIndicator(chart, member, pane));
      settings.push({ group: group.name, members: group.members, pane });
    });
    saveSettings(settings);
  };

  // 移除指标组，并同步删除缓存
  const remove = (groups: IndicatorGroup[]) => {
    const chart = options.getChart();
    if (!chart || !options.storageKey()) return;
    const settings = loadSettings();
    groups.forEach(group => {
      const existing = settings.find(item => item.group === group.name);
      if (existing) {
        existing.members.forEach(member => chart.removeIndicator(existing.pane, member.name));
      }
    });
    saveSettings(settings.filter(item => !groups.some(group => group.name === item.group)));
  };

  // 清空指标及本地缓存
  const clear = () => {
    const key = options.storageKey();
    if (key) {
      localStorage.removeItem(key);
    }
    removeAllIndicators();
  };

  // 恢复当前周期与合约下可用的缓存指标组（先清空再重建，仅重建至少有一名成员可用的组）
  const restore = () => {
    const chart = options.getChart();
    if (!chart) return;
    removeAllIndicators();
    const availableNames = options.availableIndicators().map(ind => ind.name);
    loadSettings().forEach(item => {
      const members = item.members.filter(member => availableNames.includes(member.name));
      if (members.length) {
        members.forEach(member => createIndicator(chart, member, item.pane));
      }
    });
  };

  return { add, remove, clear, restore };
}

/**
 * 指标线样式设置的纯数据部分：本地缓存（indicatorStyle_<线名>）与 tooltip 图标数据源。
 * 样式设置弹窗（依赖 Vue 组件与 ElMessageBox）见 indicatorStyleDialog。
 * 适用于所有透传渲染指标的场景（多图同列、交易复盘、模组运行时、回测明细），
 * 样式缓存在创建指标时透传给模板（见 indicatorTemplate / serverIndicators），
 * 同一线名跨图表、跨会话保持一致。
 */
import { LineType, type Indicator, type IndicatorStyle, type SmoothLineStyle } from "klinecharts";
import { defaultColorOf } from "@/utils/indicatorTemplate";

const STYLE_CACHE_PREFIX = "indicatorStyle_";

/** 读取指标线的本地缓存样式（无缓存时返回空对象） */
export const cachedLineStyle = (name: string): { color?: string; size?: number } =>
  JSON.parse(localStorage.getItem(`${STYLE_CACHE_PREFIX}${name}`) || "{}");

/** 保存指标线样式到本地缓存 */
export const saveLineStyle = (name: string, color: string, size: number) => {
  localStorage.setItem(`${STYLE_CACHE_PREFIX}${name}`, JSON.stringify({ color, size }));
};

/** 缓存优先的指标样式（用于创建指标时透传；无缓存时返回 undefined，由模板默认色接管） */
export const cachedIndicatorStyles = (name: string): Partial<IndicatorStyle> | undefined => {
  const cached = cachedLineStyle(name);
  if (!cached.color && !cached.size) {
    return undefined;
  }
  return {
    lines: [
      {
        color: cached.color,
        size: cached.size ?? 1,
        style: LineType.Solid,
        smooth: false,
        dashedValue: []
      }
    ]
  };
};

/**
 * tooltip 图标数据源：设置 + 显隐切换。
 * 主题图标顺序为 [setting, visible, invisible, close]，按 id 取，避免把关闭图标带出来
 */
export const indicatorTooltipDataSource =
  () =>
  ({ indicator, defaultStyles }) => {
    const icons = defaultStyles.tooltip?.icons || [];
    const settingIcon = icons.find(icon => icon.id === "setting");
    const toggleIcon = icons.find(
      icon => icon.id === (indicator.visible ? "invisible" : "visible")
    );
    return { icons: [settingIcon, toggleIcon].filter(Boolean) };
  };

/** 指标线当前生效的样式（实例覆盖 → 本地缓存 → 模板默认色） */
export const effectiveLineStyleOf = (indicator: Indicator): { color: string; size: number } => {
  const lineStyle = (indicator.styles?.lines?.[0] || {}) as SmoothLineStyle;
  const cached = cachedLineStyle(indicator.name);
  return {
    color: lineStyle.color || cached.color || defaultColorOf(indicator.name),
    size: lineStyle.size || cached.size || 1
  };
};

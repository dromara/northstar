import { defineStore } from "pinia";
import { store } from "..";
import type { ChartPreferenceSettings } from "types/northstar";
import { ref } from "vue";
import type { ChartContext } from "@/components/Chart";
import { ActionType, type KLineData } from "klinecharts";

const useMultichartsStore = defineStore("multichartsPreferenceStore", () => {
  const focusTimestamp = ref<number>();

  const sourceChartContext = ref<ChartContext>();

  /** 图表偏好版本号：保存偏好时递增，已打开的图表据此按最新偏好重取服务端指标序列 */
  const preferenceVersion = ref(0);

  let lastRangeUpdate = 0;
  let lastClickUpdate = 0;

  const updateFocusMid = (timestamp: number) => {
    if (focusTimestamp.value !== timestamp) {
      focusTimestamp.value = timestamp;
    }
  };

  let task;

  const onVisibleRangeChange = e => {
    // 增加事件防抖
    if (new Date().getTime() - lastClickUpdate < 2000) {
      return;
    }
    if (task) {
      clearTimeout(task);
    }
    task = setTimeout(() => {
      const srcCtx = sourceChartContext.value;
      if (!srcCtx) {
        return;
      }
      lastRangeUpdate = new Date().getTime();
      const data: KLineData[] = srcCtx.getChart().getDataList();
      if (!data.length) {
        return;
      }
      // e.to 为可见区间右边界（不含），可能等于 data.length，需取最后一根可见K线
      const item = data[Math.min(e.to, data.length) - 1];
      focusTimestamp.value = item?.timestamp;
    }, 200);
  };

  const onCandleClick = e => {
    // 增加事件防抖
    if (new Date().getTime() - lastRangeUpdate < 2000) {
      return;
    }
    // 点击空白区域时 e.data 可能为空
    if (!e.data?.timestamp) {
      return;
    }
    lastClickUpdate = new Date().getTime();
    focusTimestamp.value = e.data.timestamp;
  };

  const updateChartSource = (ctx: ChartContext) => {
    if (sourceChartContext.value) {
      sourceChartContext.value
        .getChart()
        .unsubscribeAction(ActionType.OnVisibleRangeChange, onVisibleRangeChange);
      sourceChartContext.value
        .getChart()
        .unsubscribeAction(ActionType.OnCandleBarClick, onCandleClick);
    }
    if (ctx) {
      ctx.getChart().subscribeAction(ActionType.OnVisibleRangeChange, onVisibleRangeChange);
      ctx.getChart().subscribeAction(ActionType.OnCandleBarClick, onCandleClick);
    }
    sourceChartContext.value = ctx;
  };

  const savePreference = (preference: ChartPreferenceSettings) => {
    localStorage.setItem("chartPreference", JSON.stringify(preference));
    preferenceVersion.value++;
  };

  const loadPreference = (): ChartPreferenceSettings => {
    const settings = localStorage.getItem("chartPreference");
    if (settings) {
      return JSON.parse(settings);
    }
    return {
      mainIndicators: [],
      subIndicators: [],
      klineColorPreference: "followLocale",
      showDeals: false
    };
  };

  return {
    sourceChartContext,
    focusTimestamp,
    preferenceVersion,
    updateChartSource,
    savePreference,
    loadPreference,
    updateFocusMid
  };
});

export function useMultichartsStoreHook() {
  return useMultichartsStore(store);
}

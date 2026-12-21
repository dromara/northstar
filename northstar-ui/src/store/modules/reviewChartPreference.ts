import { defineStore } from "pinia";
import { store } from "..";
import type { ReviewChartPreference } from "types/northstar";

const STORAGE_KEY = "reviewChartPreference";

const useReviewChartPreferenceStore = defineStore("reviewChartPreferenceStore", () => {
  const savePreference = (preference: ReviewChartPreference) => {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(preference));
  };

  const loadPreference = (): ReviewChartPreference => {
    const settings = localStorage.getItem(STORAGE_KEY);
    if (settings) {
      return JSON.parse(settings);
    }
    return {
      mainIndicators: ["MA"],
      subIndicators: ["VOL"],
      klineColorPreference: "followLocale",
      defaultPeriod: "",
      contextBarsBefore: 120,
      contextBarsAfter: 20
    };
  };

  return {
    savePreference,
    loadPreference
  };
});

export function useReviewChartPreferenceStoreHook() {
  return useReviewChartPreferenceStore(store);
}

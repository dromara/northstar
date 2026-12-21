<script setup lang="ts">
import type { ECharts } from "echarts/core";
import type { RLRoundMetrics } from "types/rl";
import { nextTick, onMounted, onUnmounted, ref, watch } from "vue";
import { useI18n } from "vue-i18n";
import echarts from "@/plugins/echarts";
import { buildOptimizerOption, buildRiskOption, buildSampleHealthOption } from "../chartOptions";

const props = defineProps<{
  metrics: RLRoundMetrics[];
}>();
const { t } = useI18n();
const sampleRef = ref();
const optimizerRef = ref();
const riskRef = ref();
let sampleChart: ECharts;
let optimizerChart: ECharts;
let riskChart: ECharts;

const textColor = () =>
  document.documentElement.classList.contains("dark") ? "#cccccc" : "#333333";
const labels = () => ({
  sampleHealthTitle: t("rl.trend.sampleHealth"),
  optimizerTitle: t("rl.trend.optimizer"),
  riskTitle: t("rl.trend.risk"),
  newSamples: t("rl.metric.newSamples"),
  bufferSize: t("rl.metric.bufferSize"),
  trainedSteps: t("rl.metric.trainedSteps"),
  gradNorm: t("rl.metric.gradNormMean"),
  returnPct: t("rl.metric.evalReturn"),
  maxDrawdown: t("rl.metric.evalMaxDrawdown")
});

const update = () => {
  if (!sampleChart) return;
  sampleChart.setOption(buildSampleHealthOption(props.metrics, labels(), textColor()));
  optimizerChart.setOption(buildOptimizerOption(props.metrics, labels(), textColor()));
  riskChart.setOption(buildRiskOption(props.metrics, labels(), textColor()));
};
const resize = () => {
  sampleChart?.resize();
  optimizerChart?.resize();
  riskChart?.resize();
};

let sizeObserver: ResizeObserver;
watch(
  () => props.metrics,
  () => nextTick(update),
  { deep: true }
);
onMounted(() => {
  sampleChart = echarts.init(sampleRef.value);
  optimizerChart = echarts.init(optimizerRef.value);
  riskChart = echarts.init(riskRef.value);
  update();
  // el-tabs 未启用 lazy，健康度页初始隐藏时容器宽度为 0，图表渲染为空；
  // 监听容器尺寸，标签页激活（宽度从 0 恢复）后立即 resize 重绘
  sizeObserver = new ResizeObserver(resize);
  sizeObserver.observe(sampleRef.value);
  window.addEventListener("resize", resize);
});
onUnmounted(() => {
  sizeObserver.disconnect();
  window.removeEventListener("resize", resize);
  sampleChart?.dispose();
  optimizerChart?.dispose();
  riskChart?.dispose();
});
</script>

<template>
  <div class="trend-grid">
    <div>
      <h4>{{ t("rl.trend.title") }}</h4>
      <div ref="sampleRef" class="chart" />
    </div>
    <div>
      <h4>{{ t("rl.trend.optimizerHealth") }}</h4>
      <div ref="optimizerRef" class="chart" />
    </div>
    <div>
      <h4>{{ t("rl.trend.riskHealth") }}</h4>
      <div ref="riskRef" class="chart" />
    </div>
  </div>
</template>

<style scoped>
.trend-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
  margin-top: 20px;
}

.chart {
  width: 100%;
  height: 280px;
}

@media (width <= 1200px) {
  .trend-grid {
    grid-template-columns: 1fr;
  }
}
</style>

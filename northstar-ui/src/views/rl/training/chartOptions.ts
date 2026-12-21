import type { EChartsCoreOption } from "echarts/core";
import type { RLRoundMetrics } from "types/rl";

/**
 * RL 训练详情页图表配置（纯函数，便于单元测试）。
 *
 * 防重叠约定（设计文档 §8.2）：
 * - y 轴名称 nameLocation: "middle" + nameGap: 50（竖向置于轴中部，避免与左上角标题相撞）
 * - 标题居左、图例居右
 * - grid 上边距 60 给标题/图例留位
 */

export interface RLChartLabels {
  rewardTitle: string;
  lossTitle: string;
  epsilonLrTitle: string;
  evalTitle: string;
  cumulativeReward: string;
  avgReward: string;
  loss: string;
  lr: string;
  winRate: string;
  profitFactor: string;
}

const baseOption = (title: string, textColor: string): EChartsCoreOption => ({
  title: {
    text: title,
    left: 0,
    textStyle: { color: textColor, fontSize: 14 }
  },
  tooltip: { trigger: "axis" },
  grid: { left: 70, right: 70, top: 60, bottom: 30 }
});

const makeXAxis = (data: number[], textColor: string) => ({
  type: "category" as const,
  data,
  axisLabel: { color: textColor },
  axisLine: { lineStyle: { color: textColor } }
});

const makeYAxis = (name: string, textColor: string, nameGap = 50) => ({
  type: "value" as const,
  name,
  nameLocation: "middle" as const,
  nameGap,
  nameTextStyle: { color: textColor },
  axisLabel: { color: textColor },
  splitLine: { lineStyle: { color: "rgba(128, 128, 128, 0.2)" } }
});

const legendStyle = (textColor: string) => ({
  textStyle: { color: textColor }
});

/** 累计回报 + 平均奖励 双轴折线 */
export const buildRewardOption = (
  metrics: RLRoundMetrics[],
  labels: RLChartLabels,
  textColor: string
): EChartsCoreOption => ({
  ...baseOption(labels.rewardTitle, textColor),
  legend: legendStyle(textColor),
  xAxis: makeXAxis(
    metrics.map(m => m.round),
    textColor
  ),
  yAxis: [makeYAxis(labels.cumulativeReward, textColor), makeYAxis(labels.avgReward, textColor)],
  series: [
    {
      name: labels.cumulativeReward,
      type: "line",
      showSymbol: false,
      data: metrics.map(m => m.cumulativeReward)
    },
    {
      name: labels.avgReward,
      type: "line",
      showSymbol: false,
      yAxisIndex: 1,
      data: metrics.map(m => m.avgReward)
    }
  ]
});

/** loss 折线 */
export const buildLossOption = (
  metrics: RLRoundMetrics[],
  labels: RLChartLabels,
  textColor: string
): EChartsCoreOption => ({
  ...baseOption(labels.lossTitle, textColor),
  xAxis: makeXAxis(
    metrics.map(m => m.round),
    textColor
  ),
  yAxis: [makeYAxis(labels.loss, textColor)],
  series: [
    {
      name: labels.loss,
      type: "line",
      showSymbol: false,
      color: "#F56C6C",
      data: metrics.map(m => m.loss)
    }
  ]
});

/** epsilon + lr 双轴折线 */
export const buildEpsilonLrOption = (
  metrics: RLRoundMetrics[],
  labels: RLChartLabels,
  textColor: string
): EChartsCoreOption => ({
  ...baseOption(labels.epsilonLrTitle, textColor),
  legend: legendStyle(textColor),
  xAxis: makeXAxis(
    metrics.map(m => m.round),
    textColor
  ),
  yAxis: [makeYAxis("Epsilon", textColor), makeYAxis(labels.lr, textColor)],
  series: [
    {
      name: "Epsilon",
      type: "line",
      showSymbol: false,
      color: "#E6A23C",
      data: metrics.map(m => m.epsilon)
    },
    {
      name: labels.lr,
      type: "line",
      showSymbol: false,
      yAxisIndex: 1,
      color: "#909399",
      data: metrics.map(m => m.lr)
    }
  ]
});

/** 验证集胜率 + 盈亏比 双轴折线（仅有评估数据的轮次） */
export const buildEvalOption = (
  metrics: RLRoundMetrics[],
  labels: RLChartLabels,
  textColor: string
): EChartsCoreOption => {
  const evalMetrics = metrics.filter(m => m.evalWinRate !== undefined && m.evalWinRate !== null);
  return {
    ...baseOption(labels.evalTitle, textColor),
    legend: legendStyle(textColor),
    xAxis: makeXAxis(
      evalMetrics.map(m => m.round),
      textColor
    ),
    yAxis: [
      makeYAxis(`${labels.winRate}(%)`, textColor),
      makeYAxis(labels.profitFactor, textColor)
    ],
    series: [
      {
        name: `${labels.winRate}(%)`,
        type: "line",
        color: "#67C23A",
        data: evalMetrics.map(m => +((m.evalWinRate ?? 0) * 100).toFixed(1))
      },
      {
        name: labels.profitFactor,
        type: "line",
        yAxisIndex: 1,
        color: "#409EFF",
        data: evalMetrics.map(m =>
          // 无亏损时后端返回 null（盈亏比数学上为 +∞，不可比），图上留空而非画 0
          m.evalProfitFactor === undefined || m.evalProfitFactor === null
            ? null
            : +m.evalProfitFactor.toFixed(2)
        )
      }
    ]
  };
};

/** 是否存在评估数据（决定评估图表是否渲染） */
export const hasEvalData = (metrics: RLRoundMetrics[]): boolean =>
  metrics.some(m => m.evalWinRate !== undefined && m.evalWinRate !== null);

export interface RLAnalysisChartLabels {
  sampleHealthTitle: string;
  optimizerTitle: string;
  riskTitle: string;
  newSamples: string;
  bufferSize: string;
  trainedSteps: string;
  gradNorm: string;
  returnPct: string;
  maxDrawdown: string;
}

export const buildSampleHealthOption = (
  metrics: RLRoundMetrics[],
  labels: RLAnalysisChartLabels,
  textColor: string
): EChartsCoreOption => ({
  ...baseOption(labels.sampleHealthTitle, textColor),
  legend: legendStyle(textColor),
  xAxis: makeXAxis(
    metrics.map(m => m.round),
    textColor
  ),
  yAxis: [makeYAxis(labels.newSamples, textColor), makeYAxis(labels.bufferSize, textColor)],
  series: [
    {
      name: labels.newSamples,
      type: "line",
      showSymbol: false,
      data: metrics.map(m => m.newSamples ?? m.newTransitions ?? null)
    },
    {
      name: labels.bufferSize,
      type: "line",
      showSymbol: false,
      yAxisIndex: 1,
      data: metrics.map(m => m.bufferSize ?? null)
    }
  ]
});

export const buildOptimizerOption = (
  metrics: RLRoundMetrics[],
  labels: RLAnalysisChartLabels,
  textColor: string
): EChartsCoreOption => ({
  ...baseOption(labels.optimizerTitle, textColor),
  legend: legendStyle(textColor),
  xAxis: makeXAxis(
    metrics.map(m => m.round),
    textColor
  ),
  yAxis: [makeYAxis(labels.trainedSteps, textColor), makeYAxis(labels.gradNorm, textColor)],
  series: [
    {
      name: labels.trainedSteps,
      type: "line",
      showSymbol: false,
      data: metrics.map(m => m.trainedSteps ?? null)
    },
    {
      name: labels.gradNorm,
      type: "line",
      showSymbol: false,
      yAxisIndex: 1,
      data: metrics.map(m => m.gradNormMean ?? null)
    }
  ]
});

export const buildRiskOption = (
  metrics: RLRoundMetrics[],
  labels: RLAnalysisChartLabels,
  textColor: string
): EChartsCoreOption => {
  const evaluated = metrics.filter(m => m.evalStatus || m.evalWinRate !== undefined);
  return {
    ...baseOption(labels.riskTitle, textColor),
    legend: legendStyle(textColor),
    xAxis: makeXAxis(
      evaluated.map(m => m.round),
      textColor
    ),
    yAxis: [makeYAxis(labels.returnPct, textColor), makeYAxis(labels.maxDrawdown, textColor)],
    series: [
      {
        name: labels.returnPct,
        type: "line",
        data: evaluated.map(m => m.evalReturn ?? null)
      },
      {
        name: labels.maxDrawdown,
        type: "line",
        yAxisIndex: 1,
        data: evaluated.map(m => m.evalMaxDrawdown ?? null)
      }
    ]
  };
};

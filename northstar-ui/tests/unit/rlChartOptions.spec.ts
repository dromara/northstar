import { describe, expect, it } from "vitest";
import type { RLRoundMetrics } from "types/rl";
import {
  buildEpsilonLrOption,
  buildEvalOption,
  buildLossOption,
  buildRewardOption,
  buildOptimizerOption,
  buildRiskOption,
  buildSampleHealthOption,
  hasEvalData,
  type RLChartLabels
} from "@/views/rl/training/chartOptions";

const labels: RLChartLabels = {
  rewardTitle: "回报曲线",
  lossTitle: "Loss 曲线",
  epsilonLrTitle: "Epsilon 与学习率",
  evalTitle: "验证集评估",
  cumulativeReward: "累计回报",
  avgReward: "平均奖励",
  loss: "Loss",
  lr: "学习率",
  winRate: "胜率",
  profitFactor: "盈亏比"
};

const metric = (over: Partial<RLRoundMetrics>): RLRoundMetrics => ({
  round: 1,
  avgReward: 0.5,
  cumulativeReward: 10,
  loss: 0.01,
  epsilon: 0.8,
  lr: 0.0005,
  ...over
});

describe("rl/training chartOptions", () => {
  it("回报曲线：双轴 + 轮次类目轴 + 图例居中", () => {
    const metrics = [metric({ round: 1 }), metric({ round: 2, cumulativeReward: 25 })];
    const option: any = buildRewardOption(metrics, labels, "#333333");

    expect(option.xAxis.data).toEqual([1, 2]);
    expect(option.yAxis).toHaveLength(2);
    expect(option.yAxis[0].nameLocation).toBe("middle");
    expect(option.yAxis[0].nameGap).toBe(50);
    expect(option.legend.right).not.toBe(0);
    expect(option.grid.top).toBe(60);
    expect(option.series[0].data).toEqual([10, 25]);
    expect(option.series[1].yAxisIndex).toBe(1);
  });

  it("Loss 曲线：单轴，数据逐轮映射", () => {
    const metrics = [metric({ loss: 0.5 }), metric({ round: 2, loss: 0.3 })];
    const option: any = buildLossOption(metrics, labels, "#cccccc");

    expect(option.series).toHaveLength(1);
    expect(option.series[0].data).toEqual([0.5, 0.3]);
    expect(option.yAxis).toHaveLength(1);
  });

  it("Epsilon 与学习率曲线：双轴", () => {
    const metrics = [metric({ epsilon: 1.0, lr: 0.001 })];
    const option: any = buildEpsilonLrOption(metrics, labels, "#cccccc");

    expect(option.series[0].data).toEqual([1.0]);
    expect(option.series[1].data).toEqual([0.001]);
    expect(option.series[1].yAxisIndex).toBe(1);
  });

  it("评估曲线：只包含有评估数据的轮次，胜率转百分比", () => {
    const metrics = [
      metric({ round: 1 }),
      metric({ round: 5, evalWinRate: 0.53, evalProfitFactor: 2.21, evalTrades: 120 }),
      metric({ round: 10, evalWinRate: 0.55, evalProfitFactor: 2.3, evalTrades: 150 })
    ];
    expect(hasEvalData(metrics)).toBe(true);
    expect(hasEvalData([metric({})])).toBe(false);

    const option: any = buildEvalOption(metrics, labels, "#cccccc");
    expect(option.xAxis.data).toEqual([5, 10]);
    expect(option.series[0].data).toEqual([53, 55]);
    expect(option.series[1].data).toEqual([2.21, 2.3]);
  });

  it("AI 分析扩展趋势：样本、优化器和风险数据映射", () => {
    const analysisLabels = {
      sampleHealthTitle: "样本",
      optimizerTitle: "优化器",
      riskTitle: "风险",
      newSamples: "新样本",
      bufferSize: "经验池",
      trainedSteps: "梯度步数",
      gradNorm: "梯度范数",
      returnPct: "收益率",
      maxDrawdown: "最大回撤"
    };
    const metrics = [
      metric({ round: 1, newSamples: 10, bufferSize: 100, trainedSteps: 20, gradNormMean: 0.5 }),
      metric({
        round: 5,
        newSamples: 20,
        bufferSize: 200,
        trainedSteps: 40,
        gradNormMean: 0.8,
        evalStatus: "COMPLETED",
        evalReturn: 3.5,
        evalMaxDrawdown: 1.2
      })
    ];
    const sample: any = buildSampleHealthOption(metrics, analysisLabels, "#333333");
    const optimizer: any = buildOptimizerOption(metrics, analysisLabels, "#333333");
    const risk: any = buildRiskOption(metrics, analysisLabels, "#333333");

    expect(sample.series[0].data).toEqual([10, 20]);
    expect(sample.series[1].data).toEqual([100, 200]);
    expect(optimizer.series[0].data).toEqual([20, 40]);
    expect(optimizer.series[1].data).toEqual([0.5, 0.8]);
    expect(risk.xAxis.data).toEqual([5]);
    expect(risk.series[0].data).toEqual([3.5]);
    expect(risk.series[1].data).toEqual([1.2]);
  });
});

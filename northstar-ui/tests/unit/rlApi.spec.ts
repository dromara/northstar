import { beforeEach, describe, expect, it, vi } from "vitest";

// mock PureHttp 实例，验证 RL API 的 URL/方法/参数契约
const { requestMock } = vi.hoisted(() => ({
  requestMock: vi.fn((method: string, url: string, config?: any) =>
    Promise.resolve({ method, url, config })
  )
}));
vi.mock("@/utils/http", () => ({
  http: {
    request: requestMock,
    get: (url: string, config?: any) => requestMock("get", url, config),
    post: (url: string, config?: any) => requestMock("post", url, config)
  }
}));

import rlApi from "@/api/rl";

/** 断言最近一次调用的 method/url（config 缺省时不参与比较） */
const expectLastCall = (method: string, url: string, config?: any) => {
  const call = requestMock.mock.lastCall;
  expect(call[0]).toBe(method);
  expect(call[1]).toBe(url);
  if (config !== undefined) {
    expect(call[2]).toEqual(config);
  }
};

describe("api/rl", () => {
  beforeEach(() => {
    requestMock.mockClear();
  });

  it("任务生命周期端点与设计文档一致", async () => {
    await rlApi.findAllTasks();
    expectLastCall("get", "/rl/training");

    const dto = {
      strategyClass: "org.dromara.northstar.rl.strategy.RlTestStrategy",
      modelId: "dqn-demo",
      baseVersion: 0,
      contracts: ["rb0000@SHFE@FUTURES"],
      trainStartDate: "2023-01-01",
      validationStartDate: "2024-07-01",
      totalRounds: 30,
      episodesPerRound: 20,
      initBalance: 100000,
      maxHoldingBars: 240,
      ruinThreshold: 0.5,
      maxEpisodeDays: 2000,
      defaultVolume: 1,
      hyperParams: { lr: 0.0005 }
    };
    await rlApi.createTask(dto);
    expectLastCall("post", "/rl/training", { data: dto });

    await rlApi.taskDetail("task-1");
    expectLastCall("get", "/rl/training/task-1");

    await rlApi.updateParams("task-1", { lr: 0.001 });
    expectLastCall("put", "/rl/training/task-1/params", { data: { lr: 0.001 } });

    await rlApi.loadData("task-1");
    expectLastCall("get", "/rl/training/task-1/load-data");

    await rlApi.startTask("task-1");
    expectLastCall("get", "/rl/training/task-1/start");

    await rlApi.pauseTask("task-1");
    expectLastCall("get", "/rl/training/task-1/pause");

    await rlApi.resumeTask("task-1");
    expectLastCall("get", "/rl/training/task-1/resume");

    await rlApi.retryTask("task-1");
    expectLastCall("get", "/rl/training/task-1/retry");

    await rlApi.stopTask("task-1");
    expectLastCall("get", "/rl/training/task-1/stop");

    await rlApi.deleteTask("task-1");
    expectLastCall("delete", "/rl/training/task-1");

    const feedback = { suggestion: "Lower learning rate", parameter: "lr", suggestedValue: 0.0001 };
    await rlApi.addFeedback("task-1", feedback);
    expectLastCall("post", "/rl/training/task-1/feedback", { data: feedback });

    await rlApi.updateFeedback("task-1", "feedback-1", { ...feedback, decision: "ACCEPTED" });
    expectLastCall("put", "/rl/training/task-1/feedback/feedback-1", {
      data: { ...feedback, decision: "ACCEPTED" }
    });
  });

  it("AI 报告、问答与模型目录端点相互独立", async () => {
    await rlApi.analysisCapability();
    expectLastCall("get", "/rl/analysis/capability");

    await rlApi.analysisModels("KIMI");
    expectLastCall("get", "/rl/analysis/providers/KIMI/models");

    const reportRequest = { round: 5, provider: "KIMI", model: "kimi-test" };
    await rlApi.generateAnalysis("task-1", reportRequest);
    expectLastCall("post", "/rl/training/task-1/analysis", { data: reportRequest });

    const chatRequest = { ...reportRequest, message: "解释 loss" };
    await rlApi.analysisChat("task-1", chatRequest);
    expectLastCall("post", "/rl/training/task-1/analysis/chat", { data: chatRequest });

    const feedbackRequest = { analysisId: "analysis-1", suggestionIndex: 0 };
    await rlApi.createFeedbackFromSuggestion("task-1", feedbackRequest);
    expectLastCall("post", "/rl/training/task-1/analysis/feedback", { data: feedbackRequest });
  });

  it("目录服务与合约查询端点", async () => {
    await rlApi.findModels();
    expectLastCall("get", "/rl/models");

    await rlApi.findRLStrategies();
    expectLastCall("get", "/rl/strategies");
  });
});

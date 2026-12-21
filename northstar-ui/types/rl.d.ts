// 强化学习训练相关类型声明

import type { ComponentField } from "types/northstar";

export type RLHyperParams = Record<string, number>;

export type RLTrainingStatus =
  | "CREATED"
  | "LOADING"
  | "READY"
  | "RUNNING"
  | "PAUSED"
  | "FINISHED"
  | "FAILED";

export type RLStrategyVO = {
  name: string;
  className: string;
};

export type RLEvaluationMetrics = {
  status: "COMPLETED" | "NO_TRADES" | "NO_LOSSES";
  trades?: number;
  winRate?: number;
  profitFactor?: number | null;
  returnPct?: number;
  profit?: number;
  fee?: number;
  maxDrawdownPct?: number;
  drawdownStart?: string;
  drawdownEnd?: string;
  avgWin?: number;
  avgLoss?: number;
  grossProfit?: number;
  grossLoss?: number;
  turnover?: number;
  exposurePct?: number;
  avgHoldingBars?: number | null;
  maxConsecutiveLosses?: number;
};

export type RLFeatureMetrics = {
  feature: string;
  samples: number;
  invalidValues: number;
  mean?: number | null;
  stdDev?: number | null;
  min?: number | null;
  max?: number | null;
};

export type RLContractMetrics = {
  contract: string;
  transitions?: number;
  episodes?: number;
  zeroSampleEpisodes?: number;
  warmupIncompleteEpisodes?: number;
  terminatedEpisodes?: number;
  truncatedEpisodes?: number;
  formalBars?: number;
  trainingTrades?: number;
  zeroTradeEpisodes?: number;
  cumulativeReward?: number;
  avgEpisodeReward?: number | null;
  avgRewardPerBar?: number | null;
  avgEpisodeReturn?: number | null;
  actionCounts?: Record<string, number>;
  explorationActionCounts?: Record<string, number>;
  exploitationActionCounts?: Record<string, number>;
  evaluation?: RLEvaluationMetrics | null;
};

export type RLRoundMetrics = {
  round: number;
  avgReward: number;
  cumulativeReward: number;
  loss?: number | null;
  epsilon: number;
  lr: number;
  avgDecisionInterval?: number;
  evalWinRate?: number;
  evalProfitFactor?: number;
  evalTrades?: number;
  evalReturn?: number;
  evalProfit?: number;
  evalFee?: number;
  evalStatus?: string;
  evalMaxDrawdown?: number;
  evalDrawdownStart?: string;
  evalDrawdownEnd?: string;
  evalAvgWin?: number;
  evalAvgLoss?: number;
  evalGrossProfit?: number;
  evalGrossLoss?: number;
  evalTurnover?: number;
  evalExposure?: number;
  evalAvgHoldingBars?: number;
  evalMaxConsecutiveLosses?: number;
  newTransitions?: number;
  newSamples?: number;
  requestedGradSteps?: number;
  trainedSteps?: number;
  bufferSize?: number;
  effectiveGamma?: number;
  episodeCount?: number;
  zeroSampleEpisodes?: number;
  warmupIncompleteEpisodes?: number;
  terminatedEpisodes?: number;
  truncatedEpisodes?: number;
  formalBars?: number;
  trainingTrades?: number;
  zeroTradeEpisodes?: number;
  avgEpisodeReward?: number;
  avgRewardPerBar?: number;
  avgEpisodeReturn?: number;
  rewardStdDev?: number;
  rewardMin?: number;
  rewardMax?: number;
  actionCounts?: Record<string, number>;
  explorationActionCounts?: Record<string, number>;
  exploitationActionCounts?: Record<string, number>;
  featureMetrics?: RLFeatureMetrics[];
  lossStdDev?: number;
  lossMax?: number;
  qMean?: number;
  targetQMean?: number;
  tdErrorMean?: number;
  gradNormMean?: number;
  gradClippedRatio?: number;
  trainingDurationMs?: number;
  evaluationDurationMs?: number;
  bufferActionCounts?: Record<string, number>;
  bufferContractCounts?: Record<string, number>;
  bufferTerminatedRatio?: number;
  contractMetrics?: RLContractMetrics[];
  testEvaluation?: RLEvaluationMetrics;
  effectiveHyperParams?: RLHyperParams;
};

export type RLDataSnapshot = {
  contract: string;
  interval: string;
  source: string;
  firstDay?: string;
  lastDay?: string;
  barCount: number;
  duplicateTimestamps: number;
  invalidBars: number;
  contentHash: string;
};

export type RLParameterChange = {
  effectiveRound: number;
  changedAt: number;
  source: string;
  oldValues: RLHyperParams;
  newValues: RLHyperParams;
};

export type RLAnalysisFeedback = {
  feedbackId?: string;
  suggestion: string;
  parameter?: string;
  suggestedValue?: number;
  decision?: "PENDING" | "ACCEPTED" | "REJECTED" | "MODIFIED";
  actualValue?: number;
  effectiveRound?: number;
  outcome?: string;
  createdAt?: number;
  evaluatedAt?: number;
};

export type RLRobustnessMetrics = {
  sampleSize: number;
  taskIds: string[];
  returnMean?: number;
  returnStdDev?: number;
  returnMin?: number;
  returnMax?: number;
  maxDrawdownMean?: number;
  independentTestCount: number;
  note: string;
};

export type RLTrainingTaskVO = {
  taskId: string;
  strategyClass: string;
  strategyName: string;
  modelId: string;
  modelName: string;
  baseVersion: number;
  targetVersion: number;
  contracts: string[];
  trainStartDate: string;
  validationStartDate: string;
  testStartDate?: string;
  totalRounds: number;
  episodesPerRound: number;
  initBalance: number;
  maxHoldingBars: number;
  ruinThreshold: number;
  maxEpisodeDays: number;
  defaultVolume: number;
  status: RLTrainingStatus;
  currentRound: number;
  createdAt: number;
  algo: string;
  hyperParams: RLHyperParams;
  optimizationObjective?: string;
  maxAcceptableDrawdown?: number;
  minEvalTrades?: number;
  maxFeeToProfitRatio?: number;
  experimentNote?: string;
  strategySemanticVersion?: string;
  latestAvgReward?: number;
  latestLoss?: number;
  dataLoadedContracts?: number;
  dataLoadedBars?: number;
  dataCurrentContract?: string;
  failReason?: string;
};

export type RLAnalysisFinding = {
  category: string;
  severity: "INFO" | "WARNING" | "CRITICAL";
  observation: string;
  interpretation?: string;
  confidence?: "LOW" | "MEDIUM" | "HIGH";
  evidence: string[];
};

export type RLParameterSuggestion = {
  parameter: string;
  currentValue?: number;
  suggestedValue: number;
  reason: string;
  expectedMetric?: string;
  risk?: string;
  scope: "CURRENT_TASK" | "NEXT_TASK";
};

export type RLAIAnalysisReport = {
  analysisId: string;
  basedOnRound: number;
  inputHash: string;
  status: "READY" | "INSUFFICIENT_DATA" | "FAILED";
  summary: string;
  findings: RLAnalysisFinding[];
  suggestions: RLParameterSuggestion[];
  experimentPlan?: string;
  limitations: string[];
  provider?: string;
  model?: string;
  generatedAt?: number;
  stale?: boolean;
  /** 生成该报告单次调用消耗的 token */
  usage?: RLTokenUsage;
  /** 深度思考模型的思考过程（平台返回 reasoning_content 时非空） */
  reasoningContent?: string;
};

export type RLAnalysisProviderVO = {
  provider: string;
  displayName: string;
  defaultModel: string;
  configuredModel: string;
};

export type RLAnalysisCapabilityVO = {
  defaultProvider?: string;
  providers: RLAnalysisProviderVO[];
};

export type RLAnalysisModelCatalogVO = {
  provider: string;
  models: string[];
  configuredModel: string;
  fallback: boolean;
  warning?: string;
};

export type RLAnalysisRequest = {
  round?: number;
  provider: string;
  model: string;
  /** 推理强度（reasoning_effort）；空表示不下发，由平台默认行为决定 */
  reasoningEffort?: "minimal" | "low" | "medium" | "high";
};

/** 单次大模型调用的 token 消耗 */
export type RLTokenUsage = {
  promptTokens?: number;
  completionTokens?: number;
  totalTokens?: number;
};

export type RLAnalysisChatRequest = RLAnalysisRequest & {
  message: string;
};

/** 一键将报告中的某条调参建议归纳生成分析反馈记录的请求 */
export type RLSuggestionFeedbackRequest = {
  analysisId: string;
  suggestionIndex: number;
  /** 外层选中的平台/模型；为空时后端回退到生成报告所用的平台与模型 */
  provider?: string;
  model?: string;
  reasoningEffort?: "minimal" | "low" | "medium" | "high";
};

export type RLAnalysisMessage = {
  messageId: string;
  role: "USER" | "ASSISTANT";
  content: string;
  createdAt: number;
  analysisId?: string;
  provider?: string;
  model?: string;
  basedOnRound?: number;
  inputHash?: string;
  /** 该条 AI 回答单次调用消耗的 token；用户消息无此数据 */
  usage?: RLTokenUsage;
  /** 深度思考模型的思考过程；用户消息无此数据 */
  reasoningContent?: string;
};

export type RLTrainingTaskDetailVO = {
  task: RLTrainingTaskVO;
  metrics: RLRoundMetrics[];
  evalInterval?: number;
  dataSnapshots: RLDataSnapshot[];
  parameterChanges: RLParameterChange[];
  analysisFeedback: RLAnalysisFeedback[];
  parentMetrics?: RLRoundMetrics;
  parentComparable?: boolean;
  parentComparisonNotes: string[];
  robustness?: RLRobustnessMetrics;
  aiAnalysis?: RLAIAnalysisReport;
  analysisHistory?: RLAIAnalysisReport[];
  analysisMessages?: RLAnalysisMessage[];
};

export type RLModelVO = {
  modelId: string;
  name: string;
  algo: string;
  strategyClass: string;
  network?: { hidden: number[]; activation: string } | null;
  hyperParamFields: ComponentField[];
  versionDetails: RLVersionMeta[];
  latestVersion: number;
};

export type RLVersionMeta = {
  version: number;
  hyperParams: RLHyperParams;
};

export type RLTrainingTaskDTO = {
  strategyClass: string;
  modelId: string;
  baseVersion: number;
  inheritWeights?: boolean;
  contracts: string[];
  trainStartDate: string;
  validationStartDate: string;
  testStartDate?: string;
  totalRounds: number;
  episodesPerRound: number;
  initBalance: number;
  maxHoldingBars: number;
  ruinThreshold: number;
  maxEpisodeDays: number;
  defaultVolume: number;
  hyperParams: RLHyperParams;
  optimizationObjective: string;
  maxAcceptableDrawdown?: number;
  minEvalTrades?: number;
  maxFeeToProfitRatio?: number;
  experimentNote?: string;
};

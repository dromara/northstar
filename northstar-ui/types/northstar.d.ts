import type { DirectionEnum } from "@/lib/xyz/redtorch/pb/core_enum";
import type { BarField } from "@/lib/xyz/redtorch/pb/core_field";
import type { LineType } from "klinecharts";

export type ComponentField = {
  label?: string;
  /** label 的补充说明（后端 @Setting description，前端以 hover title 展示） */
  description?: string;
  name?: string;
  order?: number;
  type?: string;
  value?: number | string;
  unit?: string;
  options?: string[];
  optionsVal?: string[];
  placeholder?: string;
  required?: boolean;
  min?: number;
  max?: number;
};

export type StrategyMetaInfo = {
  name: string;
  className?: string;
  settings?: ComponentField[];
};

/**
 * 图表指标类型元数据（服务端 IndicatorTypeRegistry 下发，
 * 前端指标选项、参数编辑与多周期展开的统一事实来源）
 */
export interface IndicatorTypeInfo {
  /** 指标类型（如 MA/MACD/BOLL） */
  type: string;
  /** 是否多值指标（一个指标对象包含多条指标线，如 MACD 含 DIFF/DEA/MACD） */
  multiValued: boolean;
  /** 参数个数（0 表示无参指标） */
  paramCount: number;
  /** 默认参数（长度与 paramCount 一致） */
  defaultParams: number[];
  /** 主副图归属 */
  placement: "MAIN" | "SUB";
}

export type ChartPreferenceSettings = {
  mainIndicators?: string[];
  subIndicators?: string[];
  klineType?: string;
  klineColorPreference?: string;
  showDeals?: boolean;
};

/** 复盘页图表偏好预设（独立存储，与多图同列互不干扰） */
export type ReviewChartPreference = ChartPreferenceSettings & {
  /** 默认K线周期（如 "15m"）；缺省时按持仓时长自动建议 */
  defaultPeriod?: string;
  /** 持仓窗口前置K线数，默认120（按当前周期的实际根数计） */
  contextBarsBefore?: number;
  /** 持仓窗口后置K线数，默认20 */
  contextBarsAfter?: number;
};

/** 复盘判定：正例=值得重复的操作（盈利或过程正确的亏损均可）；反例=似是而非、应当避开的机会 */
export type ReviewVerdict = "POSITIVE" | "NEGATIVE";

/** 复盘状态（由 dealRecord 与批注合并后动态推导） */
export type ReviewState = "UNREVIEWED" | "PENDING_VERDICT" | "POSITIVE" | "NEGATIVE";

/** 交易结果（由盈亏自动判定） */
export type ReviewOutcome = "WIN" | "LOSS" | "BREAKEVEN";

/** 大模型总结状态 */
export type SummaryStatus = "NONE" | "DRAFT" | "CONFIRMED";

/** 复盘批注中的单周期视角（前端 UI 形态，period 为周期别名如 "15m"；接口层负责与后端 Interval 枚举互转） */
export interface ReviewPerspective {
  period: string;
  comment?: string;
}

/** 后端批注视角：interval 为 Interval 枚举名（如 "M15"） */
export interface ReviewPerspectiveVO {
  interval: string;
  comment?: string;
}

/** 复盘记录合并视图：dealRecord（只读事实）左连接 ReviewNote（批注） */
export interface ReviewRecordVO {
  accountId: string;
  openTradeId: string;
  closeTradeId: string;
  name?: string;
  symbol: string;
  contractId: string;
  direction: string;
  volume: number;
  openPrice: number;
  closePrice: number;
  openTimestamp: number;
  closeTimestamp: number;
  profit: number;
  transactionFee: number;
  outcome: ReviewOutcome;
  noteId?: string;
  reviewState: ReviewState;
  verdict?: ReviewVerdict;
  tags?: string[];
  summaryStatus: SummaryStatus;
  noteUpdatedAt: number;
}

/** 复盘批注（人工输入 + 大模型总结产物） */
export interface ReviewNoteVO {
  id: string;
  accountId: string;
  openTradeId: string;
  closeTradeId: string;
  contractId: string;
  direction: string;
  volume: number;
  openPrice: number;
  closePrice: number;
  openTimestamp: number;
  closeTimestamp: number;
  profit: number;
  transactionFee: number;
  perspectives?: ReviewPerspectiveVO[];
  verdict?: ReviewVerdict;
  openReason?: string;
  closeReason?: string;
  tags?: string[];
  /** 总结正文（大模型起草，用户确认后定稿） */
  summary?: string;
  summaryStatus: SummaryStatus;
  createdAt: number;
  updatedAt: number;
}

/** 批注保存/更新请求（幂等：同关联键重复提交为更新） */
export interface ReviewNoteDTO {
  accountId: string;
  openTradeId: string;
  closeTradeId: string;
  /** 开仓成交时间戳（成交号跨交易日重复时消歧） */
  openTimestamp?: number;
  closeTimestamp?: number;
  verdict?: ReviewVerdict;
  openReason?: string;
  closeReason?: string;
  tags?: string[];
  perspectives?: ReviewPerspectiveVO[];
}

/** 指标规格（图表偏好预设传入的指标参数清单，服务端据此重算指标序列） */
export interface IndicatorSpec {
  /** 指标类型：MA/EMA/SMA/RSI/KD/KDJ/MACD/BOLL/VOL/OI（其余类型服务端跳过） */
  type: string;
  params?: Record<string, any>;
}

/** K线图数据对象（服务端生成，前端只负责渲染） */
export interface BarVO {
  timestamp: number;
  open: number;
  close: number;
  high: number;
  low: number;
  volume: number;
  turnover?: number;
  oi: number;
  tradingDay?: string;
  interval?: string;
}

/** 时序数值点 */
export interface TimeSeriesValue {
  value: number;
  timestamp: number;
  unsettled?: boolean;
}

/** 指标视图数据：一条指标线的元数据与数值序列（多线指标以 metadata.group 聚合） */
export interface IndicatorVO {
  metadata: IndicatorMetadata;
  data: TimeSeriesValue[];
}

/** K线图表数据对象：K线序列 + 指标序列，供前端渲染与 LLM 摘要共用同一份数据 */
export interface ChartVO {
  bars: BarVO[];
  indicators: IndicatorVO[];
}

/** 图表上下文：指定回合在某周期下的图表数据与持仓锚点 */
export interface ChartContextVO {
  contractId: string;
  /** Interval 枚举名（如 "M15"） */
  interval: string;
  openTimestamp: number;
  closeTimestamp: number;
  chart: ChartVO;
  /** 开仓点对应的 bars 下标（-1 表示不在序列内） */
  openIndex: number;
  closeIndex: number;
  dataAvailable: boolean;
  anchorsMatched: boolean;
}

/** LLM 总结起草请求 */
export interface SummaryDraftRequest {
  /** K线周期（Interval 枚举名，缺省时按批注视角或持仓时长推导） */
  interval?: string;
  indicators?: IndicatorSpec[];
  /** 大模型平台（LlmProvider 名） */
  provider: string;
  model?: string;
}

/** 智能总结（策略蒸馏）请求 */
export interface StrategyDistillRequest {
  accountId: string;
  provider: string;
  model?: string;
}

/** 大模型平台可选项 */
export interface LlmProviderVO {
  name: string;
  displayName: string;
  /** 是否已配置 API Key */
  available: boolean;
  defaultModel: string;
}

/** 入场断言请求（图表数据由服务端按合约与指标规格生成，前端不再上传快照数值） */
export interface AssertRequest {
  accountId: string;
  /** 引用的AI策略ID（可空） */
  strategyId?: string;
  /** 断言目标合约 */
  contractId: string;
  /** K线周期（Interval 枚举名，如 "M15"） */
  interval: string;
  /** 指标规格清单（可空） */
  indicators?: IndicatorSpec[];
  /** 取最近K线根数（可空，缺省300，上限600） */
  barCount?: number;
  provider: string;
  model?: string;
}

/** 参考价位 */
export interface KeyLevels {
  entryZoneLow?: number;
  entryZoneHigh?: number;
  stopLoss?: number;
  takeProfit?: number;
}

/** 入场断言记录（断言结果仅供一次性参考，后端不落库） */
export interface AssertionRecordVO {
  id: string;
  accountId: string;
  contractId: string;
  chart?: ChartVO;
  strategyId?: string;
  verdict: AnalysisVerdict;
  confidence: number;
  reasoning: string;
  keyLevels?: KeyLevels;
  provider: string;
  createdAt: number;
}

/** AI行情分析结果（UI 展示形态：断言记录 + 展示上下文字段） */
export type AnalysisVerdict = "FAVORABLE" | "NEUTRAL" | "UNFAVORABLE";

export interface SmartAnalysisResult {
  strategyId: string;
  strategyName: string;
  contractId: string;
  symbol: string;
  period: string;
  /** 三态结论：适合入场 / 观望 / 不适合入场 */
  verdict: AnalysisVerdict;
  /** 置信度 0-100 */
  confidence: number;
  /** 分析理由 */
  reasoning: string;
  keyLevels?: KeyLevels;
  createdAt: number;
}

/**
 * AI策略案例：生成AI策略时冻结的原始交易记录快照。
 * 交易账户/账户内交易记录被移除后，案例仍可独立查阅。
 */
export interface SmartStrategyCase {
  accountId: string;
  contractId: string;
  symbol: string;
  direction: string;
  volume: number;
  openPrice: number;
  closePrice: number;
  openTimestamp: number;
  closeTimestamp: number;
  profit: number;
  transactionFee: number;
  outcome: ReviewOutcome;
  /** 正例/反例判定（反例用于蒸馏时提炼应避开的似是而非的机会） */
  verdict?: ReviewVerdict;
  perspectives?: ReviewPerspectiveVO[];
  openReason?: string;
  closeReason?: string;
  tags?: string[];
}

/**
 * AI策略：由「智能总结」从复盘记录蒸馏生成。
 * 包含 LLM 策略提示词（可编辑）、案例快照与启用状态，独立存续于来源账户。
 */
export interface SmartStrategy {
  id: string;
  /** 策略名称（默认按来源账号与生成时间命名，可修改） */
  name: string;
  /** 来源交易账号（仅元信息；账号移除不影响策略存续） */
  accountId: string;
  /** LLM 蒸馏的策略提示词（用户可修改调整） */
  prompt: string;
  /** 启用/禁用（禁用的策略不参与后续断言等引用） */
  enabled: boolean;
  /** 生成时的原始交易记录快照 */
  cases: SmartStrategyCase[];
  /** 蒸馏所用大模型平台 */
  provider?: string;
  createdAt: number;
  updatedAt: number;
}

/** AI策略摘要（列表视图，不含案例快照全文） */
export interface SmartStrategyVO {
  id: string;
  name: string;
  accountId: string;
  enabled: boolean;
  caseCount: number;
  provider?: string;
  createdAt: number;
  updatedAt: number;
}

/** AI策略修改请求（名称/提示词/启用状态，均可选） */
export interface SmartStrategyUpdateDTO {
  name?: string;
  prompt?: string;
  enabled?: boolean;
}

export type ModuleDescription = {
  name: string;
  type?: string;
  usage?: string;
  weeksOfDataForPreparation?: number;
  moduleCacheDataSize?: number;
  closingPolicy?: string;
  initBalance?: number;
  defaultVolume?: number;
  orderPlusTick?: number;
  bindedAccounts: string[];
  bindedContracts: ContractSimpleInfo[];
  strategySetting: StrategyMetaInfo;
};

export type NotificationSettingsDescription = {
  subscribedEvents?: string[];
  settingsMap?: Map<string, ComponentField[]>;
};

export type ContractSimpleInfo = {
  id?: string;
  name?: string;
  symbol?: string;
  unifiedSymbol?: string;
  channelType?: string;
  precision?: number;
  quantityPrecision?: number;
  dueDate?: string;
};

export type ChannelDescription = {
  name: string;
  usage: string[];
  adminOnly: boolean;
  allowDuplication: boolean;
  precision: number;
};

export type GatewayDescription = {
  gatewayId?: string;
  description?: string;
  channelType?: string;
  gatewayUsage?: string;
  autoConnect?: boolean;
  settings?: Object;
  bindedMktGatewayId?: string;
  subscribedContracts?: ContractSimpleInfo[];
};

export type GatewayVO = {
  connection?: string;
  description?: GatewayDescription;
  active?: boolean;
  errorFlag?: boolean;
};

export type ModuleVO = {
  description?: ModuleDescription;
  enabled?: boolean;
  state?: string;
};

export type PlaybackStatusVO = {
  state: string;
  speed: number;
  playingTimestamp: number;
};

export type ChartSettings = {
  item: ContractSimpleInfo;
  period: string;
  dataType: string;
};

export type SubmitOrderDTO = {
  gatewayId: string;
  contractId: string;
  price: number;
  volume: number;
  action: string;
  stopLoss?: number;
  takeProfit?: number;
};

export type ContentDTO = {
  role: string;
  content: string;
};

export type ChatCompletionDTO = {
  helper: string;
  platform: string;
  contents: ContentDTO[];
};

export type CancelOrderDTO = {
  gatewayId: string;
  originOrderId: string;
  orderId: string;
};

export type PositionVO = {
  name: string;
  symbol: string;
  dir: string;
  total: string;
  available: string;
  openPrice: string;
  lastPrice: string;
  profit: string;
  contractId: string;
  closingDir: DirectionEnum;
  gatewayId: string;
  openTrades?: { timestamp: number; price: string }[];
};

export type OrderVO = {
  name: string;
  action: string;
  total: string;
  traded: string;
  cancelled: string;
  price: string;
  status: string;
  actionTime: string;
  originOrderId: string;
  orderId: string;
  gatewayId: string;
};

export type TradeVO = {
  name: string;
  action: string;
  traded: string;
  price: string;
  actionTime: string;
};

export type TickVO = {
  name: string;
  symbol: string;
  lastPrice: number;
  priceChange: number;
  openInterest: number;
  openInterestDelta: number;
  preOpenInterest: number;
  volume: number;
  precision: number;
  timestamp: number;
  channel: string;
};

// BarVO === KlineData

export type LogViewVO = {
  content: string;
  logLevel: string;
  fileOffset: number;
};

export interface BarDataListener {
  name(): string;
  onBar(bar: BarField): void;
}

export interface ModuleRuntimeVO {
  name?: string;
  accountRt?: ModuleAccountRuntimeVO;
}

export interface LineTraderDTO {
  positionDir: string;
  id: string;
  orderPrice?: number | null;
  stopLossPrice?: number | null;
  takeProfitPrice?: number | null;
  accountGatewayId: string;
  contractId: string;
  contractName: string;
  pricePrecision: number;
  isAnyPrice: boolean;
  volume: number;
  state: "STANDBY" | "RUNNING" | "COMPLETED";
  overlay: object;
}

export interface ModuleAccountRuntimeVO {
  initBalance?: number;
  available?: number;
  marginUtilized?: number;
  balance?: number;
  netPL?: number;
  realizedPL?: number;
  unrealizedPL?: number;
  totalFees?: number;
  maxDrawdown?: number;
  maxDrawdownRate?: number;
  annualizedReturnRate?: number;
  profitLossRatio?: number;
  winRate?: number;
  modulePositions?: PositionVO[];
}

export interface ModuleDealRecordVO {
  symbol: string;
  dir: string;
  vol: number;
  openPrice: string;
  closePrice: string;
  profit: number;
  transactionFee: number;
  closeTimestamp: number;
  openTimestamp: number;
  contractId: string;
  /** 开仓成交ID（后端补字段前可能缺省，缺省时以 openTimestamp 兜底关联） */
  openTradeId?: string;
  /** 平仓成交ID（同上） */
  closeTradeId?: string;
}

export interface IndicatorMetadata {
  name: string;
  style: string;
  group: string;
  placement: "MAIN" | "SUB";
  /** CONTINUOUS / DISCRETE */
  type?: string;
  /** 指标规格类型（如 MA/MACD/BOLL），服务端重算场景回填 */
  specType?: string;
}

export interface IndicatorGroup {
  name: string;
  members: IndicatorMetadata[];
  placement: "MAIN" | "SUB";
}

export interface TimeValues {
  timestamp: number;
  values: number[];
}

export interface ContractChartDescription {
  contract: ContractSimpleInfo;
  fields: string[];
  timedValues: TimeValues[];
  indicators: IndicatorMetadata[];
}

export type KlineInterval =
  | "M1"
  | "M3"
  | "M5"
  | "M10"
  | "M15"
  | "M30"
  | "H1"
  | "H2"
  | "H4"
  | "D1"
  | "WK1";

export interface ModuleChartDescription {
  data: Partial<Record<KlineInterval, ContractChartDescription[]>>;
  strategyInfos: Array<any>;
}

export interface StringValue {
  name: string;
  value: string;
}
export interface ListValue {
  name: string;
  value: StringValue[];
}

export interface ModuleMockTradeDTO {
  moduleName: string;
  item: ContractSimpleInfo;
  price: number;
  volume: number;
  direction: string;
  offsetFlag: string;
}

export interface ExplorerTaskDescription {
  taskName: string;
  startDate: string;
  endDate: string;
  preloadFrom: string;
  initBalance: number;
  contracts: ContractSimpleInfo[];
  strategySetting: StrategyMetaInfo;
}

export interface ExplorerTaskVO {
  description: ExplorerTaskDescription;
  progress: number;
}

export interface BacktestModuleVO {
  moduleName: string;
  contract: ContractSimpleInfo;
  period: number;
  totalTrades: number;
  transactionFees: number;
  balance: number;
  realizedProfit: number;
  unrealizedProfit: number;
  maxDrawdown: number;
  maxDrawdownPercentage: number;
  annualizedReturn: number;
  profitLossRatio: number | null;
  tradeSize: number;
  winRate: number;
}

export interface BacktestModuleTradeDetailsVO {
  chartData: ModuleChartDescription;
  dealRecords: ModuleDealRecordVO[];
}

export interface IndicatorSettings {
  group: string;
  members: IndicatorMetadata[];
  pane: string;
}

export type OverlayStyles = {
  color: string;
  lineType: LineType;
  lineWidth: number;
};

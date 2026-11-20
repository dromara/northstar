# Changelog

本文档记录本仓库各版本的变更。格式参考 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)，版本号遵循 [SemVer](https://semver.org/lang/zh-CN/)。

## [Unreleased] — 9.2.0（`feature/rl` 分支，相对 `master` 9.1.6）

> 对比基准：最近正式 release tag `v9.1.6` → `feature/rl`（`310e951`），共 108 个提交（其中 105 个在合并基点 `a8b509e` 之后，另 3 个为 master 侧已合入的维护性提交）、714 个文件变更（约 +27041 / -9599 行）；前端子模块 `northstar-monitor-next` 另有 47 个提交。
> 本文档按提交主题归纳整理，未逐条罗列「更新前端资源 / 更新文档」类维护性提交。

### 新增（Added）

#### 强化学习（RL）训练与推理全链路
- 新增 Maven 模块 `northstar-rl`：基于 DJL 0.38.0（PyTorch Engine）的 Java 推理、`RLModelStore` 模型/版本仓库与血缘元数据（`metadata.json`）、`ExperienceStore` 经验存储、`DqnAgent` / `RLModelLoader`；Python 训练侧（`training/train_round.py`、`dqn/` 网络与 buffer、`registry.py` 模型注册）及 pytest 用例。
- 主应用新增 `app.rl` 包：`RLTrainingService` / `RLTrainingRunner` 按轮编排训练，每合约 `TradingEnvironment`（`MarketReplay` × `RLModuleSandbox` × Agent），任务行情 CSV 加载（`RLTrainingDataManager`），支持创建 → 加载数据 → 启动训练的三段式生命周期，以及暂停、继续、失败重试、停止、删除。
- 新增 `RLController`（`/northstar/rl/**` REST 接口）与 SSE 事件 `RL_TRAINING` 推送训练进度。
- API 层新增 `strategy.rl` 契约：`RLStrategy` 策略基类及 `RLModelSpec`、`RLFeatureSpec`、`RLRewardContext`、`TradeAction`、预处理/归一化/算法枚举；模型与版本 `specHash` 阻止不兼容规格加载。
- 策略示例新增 `RlTestStrategy`。
- 运行配置：`application.yml` 新增 `northstar.rl.*`（`NS_RL_MODELS_ROOT` / `NS_RL_PYTHON` / `NS_RL_TRAINING_DIR` / `NS_RL_TRAIN_EXECUTOR` / `NS_RL_DATA_ROOT`），含模型目录与 Python 解释器自动寻址；`stub` 训练执行器供无 PyTorch 的测试环境使用。

#### RL 训练 AI 分析
- 新增 `RLAnalysisService`、`RLMetricsFactory`、`RLAnalysisModelGateway` 等：训练轮次指标计算、AI 分析报告与指标问答（chat），复用 Copilot 多平台大模型接入；API 层新增 `common.model.rl` 分析契约（报告、指标、建议、反馈等）。

#### 智能手工交易复盘
- 新增 `ReviewController`（`/northstar/review/**`）与 `review` 包：`ReviewNoteService`（复盘批注合并视图）、`ChartContextService` / `IndicatorSeriesCalculator`（图表上下文重建与指标后端重算）、`SnapshotSummarizer`（LLM 摘要压缩）、`SmartStrategyService`（AI策略维护）。
- 新增 `review.llm` 三用例：总结起草、策略蒸馏、入场断言（SSE 流式，仅提示不下单，断言结果不落库）。
- 新增持久化实体与仓库：`ReviewNoteDO`、`SmartStrategyDO` 及对应 Adapter；`RLTrainingTaskDO` / `RLTrainingTaskRepository`。
- API 层新增 `common.model.review` 复盘/策略/断言契约。
- 新增设计稿 `docs/智能手工交易设计.md`。

#### Copilot 大模型接入（重建）
- `northstar-copilot` 重建为基于 Spring AI 2.0.0 的轻量模块：`LlmProvider` + `LlmChatClientFactory` 统一通过 OpenAI ChatModel 接入 Kimi、DeepSeek、MiniMax、GLM、OpenAI；`@CopilotTool` / `ToolLoader` 支持运行时扫描工具（含查询合约、训练信息、天气示例函数）。

#### 指标与可视化
- 指标计算前移后端：`IndicatorVO` 重构为 `IndicatorMetadata`，新增 `IndicatorPlacement`（主图/副图摆放）与 `IndicatorType`，`Setting` 注解扩展；模组指标可视化只罗列可视化指标。
- `RingArray` 新增克隆方法；KD、RSI 指标实现优化。

#### 前端（`northstar-monitor-next`，独立仓库 47 个提交）
- 新增 RL 训练任务页面（任务定义弹窗、运行时操作、重试机制与 UX 优化）。
- 新增 RL 训练的 AI 分析页面框架与完整功能。
- 新增AI策略页面、AI行情分析页面，智能复盘功能前后端接线。
- 指标改为后端运算；`IndicatorVO` → `IndicatorMetadata` 重构；模组列表加载优化。
- 持仓线、成交量柱等图表样式优化。

#### 工程与文档
- `env.sh` / `env.ps1`：一键准备 JDK 25 与 RL Python 虚拟环境（rl-venv），并设置 `NS_RL_PYTHON`。
- 新增 `.kimi-code/skills/northstar-strategy` 策略开发技能说明；新增 `AGENTS.md` 仓库导航文档与 `.gitattributes`。

### 变更（Changed）
- 功能命名调整：「智能策略」更名为「AI策略」、「智能分析」更名为「AI行情分析」（前端菜单与页面文案、后端错误提示与日志、默认策略命名后缀，中英文语言包同步；接口路径与类名不变）。
- 版本号 `9.1.6` → `9.2.0`（`<northstar-version>` 统一定义，前后端对齐）。
- **Spring Boot 3.5.11 → 4.1.1**（Spring Framework 7），JDK 保持 25；Boot 4 默认 Jackson 3（`tools.jackson`）与项目内 Jackson 2（2.22.3）并存，`application.yml` 显式对齐关键序列化默认行为以避免破坏性变化。
- 启动方式：Spring Boot 4 可执行 jar 默认使用 `JarLauncher`，`startup.sh` 改为 `PropertiesLauncher` + `-Dloader.path` 以保留外挂策略/网关 jar 的加载能力。
- 常量 `TradeAction` 重命名为 `TradeOperation`（`strategy.rl` 包下新增同名 `TradeAction` 表示 RL 动作，注意区分）。
- 测试基础设施：`e2e` Profile 改用独立内存库 `jdbc:h2:mem:e2edb`，避免单 JVM 混跑测试时与其他 Profile 共享 H2 内存库导致数据互相污染。
- 依赖治理：H2、SLF4J 等版本交由 Boot BOM 管理；引入 DJL BOM；依赖去重（`90b021a`）。
- 多项 RL 训练细节优化：超参数精度显示、默认下单数量、每局最长天数、去掉预热起始日设置、观测间隔对 gamma 折扣的影响、合约与数据加载、模型自动寻址等。

### 修复（Fixed）
- 修复 `RingArray` 并发异常（`e92120d`）。
- 修复模组图表把非可视化指标也罗列出来的问题（`7bd3059`）。
- 修复强化学习无法训练的问题及训练数据加载问题（`0a3b5d5`、`f456e19` 等）。
- 修复误删的资源文件、优化依赖项（`1d637a0`）。
- 修复多轮单元测试问题（`6429d05`、`4cd897d`、`87fec31` 等）。

### 移除（Removed）
- 旧智能助手实现：`CopilotChatController`、`CopilotChatService`、`CopilotConfig`、`ChatCompletionDTO` 及 `copilot-ref` 提示词资源（`8bcc25b`、`d7519bd`）。
- `northstar-copilot` 旧实现整体移除后重建：删除 Pinecone 向量库、SearXNG 联网搜索、`ToolUtil` / `ValidateUtil` 等（模块净 -6713 行）。
- 移除 `InternalLoopCallUtils`、`ProtoBeanUtils` 等废弃工具类。
- 移除旧智能策略文档与 RL PoC 实现类（`89ecc27`、`e1fb97f`）。

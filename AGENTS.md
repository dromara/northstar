# Northstar Pro - AGENTS.md

> 本文件面向首次接触本仓库的 AI 编程代理，内容依据当前源码、构建配置、测试与脚本核对整理。源码与配置变化后，应以源码为准并同步更新本文件。

## 1. 项目概述

**Northstar Pro（Northstar 盈富量化交易平台）** 是一个事件驱动、插件式的 B/S 量化交易平台，主要面向期货、股票、外汇和数字资产等场景，提供：

- Java 交易策略、指标框架与交易模组运行时；
- 实时行情接入、模拟交易、历史回放与批量回测；
- 网关、账户、持仓、订单、绩效、日志和通知管理；
- Vue 监控台、多图表分析、画线交易与智能手工交易复盘；
- Java/DJL 推理与 Python/PyTorch 训练分离的强化学习链路；
- 基于 Spring AI 的 OpenAI 兼容大模型接入与工具调用能力；
- 通过同步 Streamable HTTP 向 Agent 开放核心 Service 的 MCP 服务层。

关键事实：

- 根项目：`org.dromara.northstar.pro:northstar`，仓库地址 `https://gitee.com/dromara/northstar`。
- 当前后端源码版本：**10.0.0**，由根 `pom.xml` 的 `<northstar-version>` 定义；`northstar-monitor-next/package.json` 同为 `10.0.0`，`northstar-dist/` 中已有对应产物。
- 后端：Java 25、Maven、Spring Boot 4.1.1（Spring Framework 7）。
- 本地存储：H2；生产默认文件数据库，测试使用内存数据库。历史行情主要依赖外部数据服务。
- 实时架构：LMAX Disruptor 事件引擎 + 可插拔网关/策略 + SSE 前端推送。
- 根 README 提醒：`master` 不是稳定分支，稳定发布以 tag 为准。

## 2. 项目结构与模块职责

```text
northstar/
├── pom.xml                         # Maven 父 POM：版本、模块、依赖与插件管理
├── northstar-api/                  # 核心模型、策略/指标/网关 SPI、事件与仓库接口
├── northstar-gateway-sim/          # SIM 模拟行情与模拟交易网关
├── northstar-gateway-playback/     # PLAYBACK 历史行情回放网关
├── northstar-strategy-example/     # 普通策略与 RL 策略示例
├── northstar-rl/                   # DJL 推理、模型版本仓库、经验格式、Python 训练器
├── northstar-copilot/              # Spring AI 大模型工厂与工具动态加载
├── northstar-main/                 # Spring Boot 主应用、REST、MCP、持久化、事件处理、模组运行时
├── northstar-monitor-next/         # Vue 3 监控台，独立 Git 仓库/子模块
├── northstar-e2e/                  # Playwright 浏览器端 E2E，独立 pnpm 项目
├── northstar-doc/                  # VitePress 用户文档站点
├── northstar-dsh/                  # DeepSeek Harness 集成；mcp/ 为 Northstar MCP 配置型 bundle
├── docs/                           # 独立设计稿，例如智能手工交易设计；不等同于已实现功能
└── northstar-dist/                 # 可执行 jar 输出目录，不是 Maven 模块
```

根 `pom.xml` 聚合七个 Maven 模块：`northstar-api`、两个网关模块、`northstar-strategy-example`、`northstar-rl`、`northstar-copilot`、`northstar-main`。前端、浏览器端 E2E、文档站点和 dsh 集成插件不参与 Maven 聚合。

`northstar-main` 依赖 API、RL、SIM、PLAYBACK、策略示例和 Copilot 模块，并通过 `spring-ai-starter-mcp-server-webmvc` 内嵌 MCP Server；RL 训练的 AI 报告与指标问答复用 Copilot 的多平台大模型接入。

### 后端根包

| 模块 | 根包 |
|---|---|
| `northstar-api` | `org.dromara.northstar` |
| `northstar-main` | `org.dromara.northstar` |
| `northstar-gateway-sim` | `org.dromara.northstar.gateway.sim` |
| `northstar-gateway-playback` | `org.dromara.northstar.gateway.playback` |
| `northstar-strategy-example` | `org.dromara.northstar.strategy.example` |
| `northstar-rl` | `org.dromara.northstar.rl` |
| `northstar-copilot` | `org.dromara.northstar.copilot` |

## 3. 技术栈与关键配置

### 后端与 AI

- Spring Boot Web、Data JPA、Scheduling、Cache、Mail、RestClient。
- H2、Spring Data JPA/Hibernate；复杂对象常以 JSON 字符串存入实体字段。
- LMAX Disruptor 3.4.4、Protocol Buffers 4.28.3、Lombok 1.18.46。
- Fastjson2（2.0.56）是项目主要 JSON 工具之一；同时存在 Jackson 2（项目代码/Retrofit，2.22.3）和 Boot 4 使用的 Jackson 3（`tools.jackson`），修改序列化行为时不要混用 API。
- OkHttp、Retrofit、Guava、Apache Commons、Hutool Crypto、Spring Retry。
- `smart` Maven Profile 为 `northstar-main` 增加 TensorFlow Java 0.5.0，并改变产物名。
- `northstar-rl` 使用 DJL 0.38.0、PyTorch Engine 和 CPU 原生库；原生库不打入运行时产物，由 DJL 首次推理时按平台自动下载到 `~/.djl.ai`（离线环境见 `northstar-rl/README.md`「PyTorch 原生库」一节）；仅 test scope 保留 win-x86_64 打包版供本模块单测使用。
- 后端共享 Spring AI 2.0.4 BOM；`northstar-copilot` 统一通过 OpenAI ChatModel 接入 Kimi、DeepSeek、MiniMax、GLM 和 OpenAI，`northstar-main` 使用同版本 MCP WebMVC Server。

### 前端与文档

- Vue 3、TypeScript、Vite 5、Vue Router、Pinia、Vue I18n。
- Element Plus、Tailwind CSS、SCSS、ECharts、KLineCharts、Monaco Editor。
- Axios、SSE、protobuf-ts；Vitest 单元测试，Playwright 浏览器端 E2E 位于独立的 `northstar-e2e/`。
- Node 要求：`^18.18.0 || ^20.9.0 || >=21.1.0`；pnpm 引擎要求 `>=9`，`packageManager` 固定为 `pnpm@12.8.1`，安装脚本通过 `only-allow` 强制 pnpm。
- `northstar-doc` 是独立的 VitePress 1.x 静态站点，其 package 版本 `9.1.0` 不代表主程序版本。

### 关键文件

| 文件 | 作用 |
|---|---|
| `pom.xml` | 后端版本、聚合模块、依赖管理、Surefire/Failsafe/JaCoCo 配置 |
| `CHANGELOG.md` | 变更日志，由维护者手动更新，代理不要主动修改；仅在用户明确要求更新时，按第 7 节「变更日志」规则协助编写 |
| `northstar-main/pom.xml` | 可执行 jar、前端资源复制、`smart` Profile、产物输出目录 |
| `northstar-main/src/main/resources/application.yml` | Profile、端口、SSL、H2、虚拟线程、数据服务、RL 和 MCP 配置 |
| `northstar-main/src/main/resources/logback-spring.xml` | 主日志、分主题 DEBUG 日志和 MCP 审计日志 |
| `northstar-monitor-next/package.json` | 前端依赖、测试、构建、lint 和 protobuf 脚本 |
| `northstar-monitor-next/vite.config.ts` | 开发服务器、`/northstar` 代理与构建输出 |
| `northstar-monitor-next/pnpm-workspace.yaml` | pnpm 10+ 的构建许可、提升安装和依赖规则 |
| `northstar-monitor-next/AGENTS.md` | 更详细的前端目录、组件、状态、样式和 E2E 约定；其中版本号等事实以当前源码清单为准 |
| `northstar-e2e/playwright.config.ts`、`northstar-e2e/support/northstar.ts` | Playwright 浏览器项目、执行配置与页面操作 fixture |
| `northstar-rl/README.md`、`northstar-rl/DESIGN.md`、`northstar-rl/AI_ANALYSIS.md` | RL 模型目录、版本血缘、训练/推理契约，以及 AI 分析报告与指标问答的分离式设计 |
| `northstar-rl/training/requirements.txt` | Python 训练与测试依赖：torch、gymnasium、numpy、pytest |
| `northstar-copilot/README.md` | 大模型平台配置、工具调用与测试示例 |
| `northstar-doc/package.json` | VitePress 开发、构建、预览脚本 |
| `env.sh` / `env.ps1` | JDK 25 与 RL Python 虚拟环境准备 |
| `startup.sh` | Linux 生产启动，显式使用 `PropertiesLauncher` |
| `update-protobuf-obj.ps1` | 根据 proto 重新生成 Java 类 |
| `lombok.config` | 为 Lombok 生成代码添加 `@Generated` 标记 |

仓库没有根级 `pyproject.toml`、`Cargo.toml` 或通用 JavaScript 工作区清单；不要按这些工具链处理项目。

## 4. 构建、运行与常用命令

### 环境准备

- 后端必须使用与 POM 一致的 JDK 25。
- 前端使用符合 engines 要求的 Node 与 pnpm。
- RL 训练要求 Python 3.10+ 及 `requirements.txt` 中的依赖。可用根目录 `env.sh`（Linux）或 `env.ps1`（Windows）同时准备 JDK 和 RL 虚拟环境。
- Linux 脚本默认安装到 `~/northstar-env`、`~/northstar-dist`；Windows 脚本使用 `c:\northstar_env`、`c:\northstar_dist`，并设置 `NS_RL_PYTHON`。

### 后端

在仓库根目录执行：

```bash
# 单元测试与打包
mvn clean package

# 跳过测试打包
mvn clean package -DskipTests

# 仅运行单元测试
mvn test

# 运行 Failsafe 集成测试
mvn failsafe:integration-test

# 完整验证：单元测试、集成测试、JaCoCo 报告与覆盖率检查
mvn clean verify

# 生成覆盖率报告
mvn jacoco:report

# 包含 TensorFlow 的 smart 产物
mvn clean package -P smart
```

`northstar-main` 的 Spring Boot 插件把可执行 jar 输出到 `northstar-dist/`：普通产物为 `northstar-10.0.0.jar`，`smart` 产物为 `northstar-10.0.0-smart.jar`。

要得到**包含监控台静态资源**的完整 jar，必须先构建前端：

```bash
cd northstar-monitor-next
pnpm install
pnpm build       # 会先执行 pnpm test，再清理 dist 并执行 Vite 构建
cd ..
mvn clean package
```

`northstar-main` 在 Maven `generate-resources` 阶段把 `northstar-monitor-next/dist/` 复制到 `northstar-main/src/main/resources/static/`。没有前端产物时，该复制步骤没有可复制的监控台内容。

### 前端

在 `northstar-monitor-next/` 下执行：

```bash
pnpm install
pnpm dev           # 默认端口 8848，可由 VITE_PORT 覆盖
pnpm test          # Vitest
pnpm typecheck     # tsc + vue-tsc
pnpm build         # 先跑 Vitest，再输出 dist/
pnpm build:staging # staging 构建，不隐式运行测试
pnpm preview
pnpm lint          # ESLint + Prettier + Stylelint
```

浏览器端 E2E 在 `northstar-e2e/` 下执行：

```bash
pnpm test
pnpm test:chrome
pnpm test:firefox
pnpm test:edge
```

注意：`pnpm lint` 中各命令带 `--fix` 或 `--write`，会修改文件，不是只读检查。Vite 把 `/northstar` 代理到 `http://localhost`，本地联调需启动相应后端；Playwright 也需要可访问的被测前端、后端及浏览器。

### 文档站点

在 `northstar-doc/` 下执行：

```bash
pnpm install
pnpm dev
pnpm build         # 输出 docs/.vitepress/dist/
pnpm preview
```

构建产物是纯静态文件，可部署到 Nginx、对象存储或静态页面服务。

## 5. 代码组织与运行时架构

### 主应用

入口：`northstar-main/src/main/java/org/dromara/northstar/NorthstarApplication.java`，启用 `@SpringBootApplication`、`@EnableScheduling` 和指定包下的 JPA Repository。

`northstar-api` 的主要包：

- `common.model.core`：`Tick`、`Bar`、`Contract`、`Order`、`Trade`、`Position`、`Account`、`SubmitOrderReq` 等核心记录/模型。
- `common.model`：网关、模组、回测、图表、通知等 Web/配置模型；RL 契约在 `common.model.rl`；智能手工交易（复盘/策略/断言）契约在 `common.model.review`。
- `strategy`：`TradeStrategy`、`AbstractStrategy`、`IModuleContext`、`IModuleStrategyContext`、`IAccount`、`IModuleAccount`。
- `strategy.rl`：`RLStrategy`、`RLModelSpec`、`RLFeatureSpec`、`RLRewardContext`、`TradeAction`、预处理与算法枚举。
- `indicator`：指标接口、抽象类与实现；`Configuration`、`Num`、`RingArray` 位于 `indicator.model`。指标自描述契约：主副图归属由 `Indicator.placement()` 声明（`AbstractIndicator` 默认 MAIN，副图指标类重写返回 SUB，多值指标在构造期给组装的指标线统一下发）；多值指标（一个指标对象包含多条指标线，如 MACD 含 DIFF/DEA/MACD、BOLL 含 MID/UPPER/LOWER）只实现 `MultiIndicator` 接口（通常继承 `AbstractMultiIndicator`，提供 `lines()`/`get(name)`/`isReady()`/`groupName()`），不再实现 `Indicator`。图表指标类型的元数据（类型、参数默认值、单/多值、主副图归属）由实现类上的 `@ChartIndicatorType` 注解（位于 `indicator.meta`）自描述，`app.service.IndicatorTypeService` 扫描 `org.dromara.northstar.indicator` 包并用默认参数实例化探针生成，经 `GET /northstar/metadata/indicator-types` 下发给前端；新增图表指标只需在类上标注注解，无需注册动作。前端据此推导指标选项、参数表单与多周期展开（单参数的单值指标即支持多周期，不再前端硬编码名单）。
- `gateway`：`Gateway`、`MarketGateway`、`TradeGateway`、`IMarketCenter`、合约抽象。
- `gateway.mktdata`：行情中心、数据服务与合约定义相关实现。
- `kline`：K 线生成和不同周期的 Bar 合并。
- `common.event`：事件模型、事件引擎接口和处理器抽象。
- `data`：`IGatewayRepository`、`IModuleRepository`、`IMarketDataRepository`、`IAccountRepository`、`IReviewNoteRepository`、`ISmartStrategyRepository`。
- `ai`：AI 采样数据契约（`SampleData`、`SamplingAware`）；`datasource`：数据服务 DTO；`meta`：网关与消息通道的元数据提供接口（`GatewayMetaProvider`、`MsgSenderMetaProvider`）。

`northstar-main` 的主要包：

- `app.restful`： `/northstar/**` REST 控制器，包括网关、模组、交易、行情、回放、策略探索、用户、SSE、多图表、日志、元数据、通知、合约配置、RL 和智能手工交易复盘（`ReviewController`，`/northstar/review/**`）。
- `app.mcp`：通过 `/mcp` 的同步 Streamable HTTP 向 Agent 开放核心 Service；按 `config`、`security`、`tool`、`model`、`support` 分层，复用 Service 并集中处理 Bearer 认证、scope、限流、脱敏、确认和审计。
- `app.service`：与上述领域对应的应用服务；RL 服务独立放在 `app.rl`。
- `app.auth`、`app.security`：Session/CSRF 校验、登录锁定与恶意请求过滤。
- `app.rl`：训练任务生命周期、CSV 数据加载、按轮 Runner、单合约交易环境、模组沙箱、执行器装配与 AI 分析。
- `account`：`GatewayManager`、`AccountManager`、`TradeAccount`。
- `module`：`TradeModule`、`ModuleManager`、`ModuleContext`、`ModuleAccount`、状态机、订单过滤器与回测运行器。
- `event`：Disruptor 引擎、内部/K 线分发器及账户、连接、模组、模拟市场、持久化、通知、废单、计划交易和 SSE 处理器。
- `data.jdbc`：Spring Data Repository、Adapter 和以 `DO` 结尾的 JPA 实体。
- `review`：智能手工交易的复盘批注合并视图（`ReviewNoteService`）、图表上下文重建与指标重算（`ChartContextService` / `IndicatorSeriesCalculator`）、LLM 摘要压缩（`SnapshotSummarizer`）与 AI 策略维护（`SmartStrategyService`）；`review.llm` 封装 Copilot 大模型的总结起草/策略蒸馏/入场断言三用例（SSE 流式，仅提示不下单；断言结果仅供一次性参考，不落库）。
- `config`：事件引擎、处理器、仓库、Web、认证、CORS 和数据源装配。
- `trader`：画线交易执行逻辑；`support` 包含定时任务、消息与工具；`indicator` 仅含指标值更新辅助类。

### 事件与数据流

`EngineConfig` 创建使用 `BlockingWaitStrategy` 的 `DisruptorFastEventEngine`。`InternalDispatcher` 注册到 RingBuffer，并按固定顺序调用计划交易、模组、模拟市场、SSE、账户、连接、行情持久化、废单和通知处理器；`KlineDispatcher` 独立处理已注册合约/周期的 Bar SSE 推送。

主要链路可概括为：

1. 行情：外部或内置行情网关 → `MarketCenter`/事件引擎 → `ModuleHandler` → `TradeModule` → 策略的 `onTick` / `onMergedBar`。
2. 下单：策略 → `IModuleContext.submitOrderReq` → 模组风控、状态机与账户 → `TradeGateway` → 外部交易接口或模拟实现。
3. 委托/成交/账户事件：事件引擎 → 对应处理器更新运行时状态、持久化并广播。
4. 前端实时数据：事件 → `SseBroadcastHandler` 或 `KlineDispatcher` → `SseStreamController` → 浏览器 SSE。

`ModuleHandler` 使用并行流遍历模组，而 `TradeModule.onEvent` 在单个模组上同步执行：不要假定不同模组或策略的回调全局串行，也不要在模组间无保护地共享可变状态。

### 数据访问

数据访问采用 Adapter 模式：API 模块定义仓库接口，`northstar-main/data.jdbc` 提供 JPA Repository 和 Adapter，`RepositoryConfig` 将 Adapter 暴露为接口 Bean。部分 `DO` 使用 `dataStr` / `dataEncoded` 保存 JSON，并提供 `convertFrom` / `convertTo`。

### 前端组织

`northstar-monitor-next/src/` 下：

- `api`：按领域封装 `/northstar` REST 请求。
- `views`：网关、模组、图表、策略探索、RL 训练、日志等页面。
- `components/Chart`：KLineCharts 封装、实时/回放 DataFeed、画线扩展；图表指标一律由服务端按 IndicatorSpec 重算（`/marketdata/chart/{contractId}/{interval}`、`/playback/chart/{contractId}/{interval}`，与交易复盘共用 `IndicatorSeriesCalculator` 口径），前端只做透传渲染（`utils/indicatorSpecs.ts` 构建规格、`utils/serverIndicators.ts` 透传挂载），不再前端计算指标，也不再有前端自定义指标功能。服务端重算统一在可见窗口之前加载暖机前缀（`IndicatorSeriesCalculator.WARMUP_BARS`，`ChartDataService` 按时间窗扩展、`ChartContextService` 按根数扩展），暖机段只参与计算不下发，避免窗口首根K线恰好成为 EMA 类指标播种点导致 DIF/DEA 归零爬坡的假象。指标线样式（颜色/线宽）在所有用到指标的图表（多图同列、交易复盘、模组运行时、回测明细）统一经 tooltip 设置图标调整：点击任意指标的设置图标即可在一个弹窗中设置当前图表全部指标线（`utils/indicatorStyleDialog.ts` + `utils/indicatorStyleSettings.ts`，本地缓存键 `indicatorStyle_<线名>`），模板默认色按线名散列取值（`utils/indicatorTemplate.ts`）。
- `store`：Pinia 状态；`router`：静态/动态路由和守卫；`utils/http`：Axios 与 CSRF 头处理。
- `lib/xyz/redtorch/pb`：proto 与生成的 TypeScript 文件。
- `locales`：中英文资源；`types`：全局和领域类型。

前端默认通过同源 `/northstar` 访问后端，运行时平台配置从 `public/platform-config.json` 加载。前端开发还需遵守其独立 `AGENTS.md`；版本号等事实以当前 `package.json` 为准。

### RL 训练与推理

RL 使用“Java 采样/编排/推理，Python 单轮训练”的分离架构：

```text
RLTrainingService / RLTrainingRunner
  ├─ 每合约 TradingEnvironment（MarketReplay × RLModuleSandbox × RLAgent）
  ├─ 经验 CSV 分片
  ├─ python train_round.py --model-dir <dir> --version <n>
  └─ 验证评估 → REST / SSE（事件名 RL_TRAINING）
```

- Python 网络结构由 `training/registry.py` 按模型名注册；Java 策略通过 `RLStrategy.modelName()` 绑定同名模型。
- 模型级和版本级 `metadata.json` 使用 snake_case；REST VO 使用 camelCase。
- 版本目录包含 `checkpoint.pt`、TorchScript `model.pt`、`rounds/`、`buffer.npz`、`ingested.json` 等长期资产。
- 任务行情 CSV 位于 `<data-root>/<taskId>/`，属于任务级临时数据。
- 任务采用创建 → 加载数据 → 启动训练的三段式生命周期，并支持暂停、继续、失败重试、停止和删除；超参数修改在下一轮生效。
- 训练与实盘复用策略的 `observe`、`shouldObserve`、`onAction` 等钩子；模型/版本 `specHash` 用于阻止不兼容的特征、动作或预处理规格加载。
- 完整契约必须查阅 `northstar-rl/README.md` 和 `DESIGN.md`，不要仅凭通用 DQN 经验修改目录或经验格式。

### Copilot

`org.dromara.northstar.copilot.llm` 中的 `LlmProvider` 定义平台地址、默认模型和环境变量，`LlmChatClientFactory` 创建 Spring AI `ChatClient` / `ChatModel`。`copilot.tool` 中的 `@CopilotTool` 与 `ToolLoader` 支持运行时扫描工具。

API Key 通过 `KIMI_API_KEY`、`DEEPSEEK_API_KEY`、`MINIMAX_API_KEY`、`GLM_API_KEY`、`OPENAI_API_KEY` 配置，模型可用对应 `*_MODEL` 覆盖。真实密钥不得写入源码。

### MCP

`app.mcp` 将元数据、网关、行情、账户、模组、回放、手工交易、交易复盘、AI 策略和大模型分析 Service 显式注册为 50 个 MCP 工具。网关创建、配置更新和删除只能通过人工维护；交易计划的 MCP 修改/删除仅适用于 MCP 创建的计划；`northstar_market_chart` 复用前端 `ChartDataService` 返回 K 线与服务端重算指标序列；复盘总结、策略蒸馏与入场分析复用 `ReviewLlmService` 的同步方法及专用 LLM 线程池，原 REST SSE 接口保留，大模型不直接下单。图表类工具通过 `McpIndicatorSemantics` 统一发布 `group`、`specType`、组内指标线、时间戳及未收盘值的语义说明。`spring.ai.mcp.server.enabled` 与 `NS_MCP_ENABLED` 默认关闭；开启后必须配置 `NS_MCP_CLIENTS_JSON`，并通过 `NS_MCP_ALLOWED_IPS` 和 `NS_MCP_ALLOWED_ORIGINS` 限制来源。完整工具目录与接入示例见 `docs/MCP层设计.md`。

权限分为 `read`、`write`、`trade:sim`、`trade:live`。SIM 与非 SIM 由实际网关渠道判定，PROD 模组单独识别；实盘还要求 `NS_MCP_ALLOW_LIVE_TRADING=true` 和一次性确认 token。下单必须提供 `originOrderId`，用于客户端级防重。新增工具必须使用专用输入模型、脱敏输出和统一 `McpToolExecutor`，不得绕过权限、确认和审计。

## 6. 运行时配置

主配置：`northstar-main/src/main/resources/application.yml`。默认 Profile 由环境变量 `env` 决定：`spring.profiles.active=${env:prod}`，也可用 JVM 参数覆盖。

| Profile | 端口 / SSL | 数据库 | 虚拟线程 |
|---|---|---|---|
| `prod`、`demo`（默认 `prod`） | 443 / 开启 | H2 文件 `./data/storage` | 开启 |
| `dev` | 80 / 关闭 | H2 文件 `./data/storage` | 关闭 |
| `test`、`unittest`、`train`、`devtest` | 80 / 关闭 | H2 内存 `testdb` | 继承默认开启 |
| `e2e` | 443 / 开启 | H2 内存 `e2edb` | 继承默认开启 |

`e2e` 使用独立的 `e2edb` 内存库而不是共享的 `testdb`：H2 内存库按名字在 JVM 内共享，单 JVM 混跑测试（如 IDE 全量执行）时其他 Profile 的测试上下文会删改同库数据，导致 e2e 上下文内存态与库表脱节。

其他运行要点：

- SSL 使用 `classpath:keystore/demo.jks`；配置注释明确要求生产替换示例证书。
- Session Cookie 设置 `SameSite=strict` 和 `secure=true`。
- JPA `ddl-auto=update`；H2 Console 在所有 Profile 开启，路径 `/h2-console`。
- 数据服务默认地址为 `https://marketplace.quantit.tech`；令牌来自 `quantit.datasource.secret`，未配置时使用 `NS_DS_SECRET`。
- 主日志为 `logs/Northstar_yyyy-MM-dd.log`，保留 30 天；SSE（BroadcastHandler）、MarketCenter、KlineData 的 DEBUG 日志在 `logs/DEBUG/`，保留 3 天。
- 根 README 建议最大堆内存不小于 2G，服务器时间校准为北京时间，并尽量避免开市期间重启。

### RL 配置

| 配置 | 环境变量 | 默认值/行为 |
|---|---|---|
| `northstar.rl.models-root` | `NS_RL_MODELS_ROOT` | `models`，并按仓库布局回退到 `northstar-rl/models` 等候选路径 |
| `northstar.rl.python` | `NS_RL_PYTHON` | `python`；裸默认值会优先探测环境脚本创建的 rl-venv |
| `northstar.rl.training-dir` | `NS_RL_TRAINING_DIR` | 自动查找 `train_round.py` 所在目录 |
| `northstar.rl.train-executor` | `NS_RL_TRAIN_EXECUTOR` | `python`；`stub` 仅供无 PyTorch 的测试环境 |
| `northstar.rl.data-root` | `NS_RL_DATA_ROOT` | `data/rl-training` |

`stub` 不产生真实模型，生产环境不得使用。

### MCP 配置

| 配置 | 环境变量 | 默认值/行为 |
|---|---|---|
| `spring.ai.mcp.server.enabled` | `NS_MCP_ENABLED` | `false` |
| `northstar.mcp.clients-json` | `NS_MCP_CLIENTS_JSON` | `[]`；启用时至少一个带 32 字节以上随机 token 的客户端 |
| `northstar.mcp.allowed-ips` | `NS_MCP_ALLOWED_IPS` | `127.0.0.1,::1` |
| `northstar.mcp.allowed-origins` | `NS_MCP_ALLOWED_ORIGINS` | 空；请求存在 Origin 时必须精确匹配 |
| `northstar.mcp.allow-live-trading` | `NS_MCP_ALLOW_LIVE_TRADING` | `false` |
| `northstar.mcp.confirmation-ttl` | `NS_MCP_CONFIRMATION_TTL` | `60s` |
| `northstar.mcp.max-requests-per-minute` | `NS_MCP_MAX_REQUESTS_PER_MINUTE` | `120` |
| `northstar.mcp.max-request-body-bytes` | `NS_MCP_MAX_REQUEST_BODY_BYTES` | `262144` |
| `northstar.mcp.max-bars-per-response` | `NS_MCP_MAX_BARS_PER_RESPONSE` | `1000` |
| `northstar.mcp.max-market-query-range-days` | `NS_MCP_MAX_MARKET_QUERY_RANGE_DAYS` | `92` |

MCP 成功启动后会在控制台和主日志输出 endpoint、协议、客户端数量、实盘开关及来源白名单，不包含 token 或客户端配置原文。MCP 审计日志位于 `logs/MCP/Audit_yyyy-MM-dd.<序号>.log`，采用单行 JSON 格式，保留 30 天，单文件上限 100MB、总量上限 2GB，认证失败日志按来源限频。静态 Bearer 配置只通过环境变量注入，不能写入源码或日志。

## 7. 开发约定

### Java 与策略

- 源码、编译和测试均使用 UTF-8；遵循现有代码格式，不为后端引入项目未配置的格式化工具。
- 使用 Lombok（`@Data`、`@Builder`、`@Slf4j` 等）；字段注入与构造器注入并存，修改时跟随所在类风格。
- 接口可使用 `I` 前缀（如 `IModuleContext`）或领域名（如 `TradeStrategy`）；抽象类常用 `Abstract` 前缀；JPA 实体以 `DO` 结尾；Web 模型按现有用途使用 `DTO` / `VO`。
- 测试类命名为 `*Test.java`，Failsafe 集成测试命名为 `*IT.java`。
- 新策略通常继承 `AbstractStrategy`，用 `@StrategicComponent` 注册；动态参数类按现有约定命名为 static `InitParams`、继承 `common.model.DynamicParams`，字段用 `@Setting` 描述。示例见 `BeginnerExampleStrategy`；RL 策略示例见 `RlTestStrategy`。
- 策略及参数对象由模组框架按类名反射创建，需要可用的无参构造器；不要把策略当作可自由注入其他 Bean 的普通 Spring Service。
- `onTick` / `onMergedBar` 在模组停用期间仍可能回调；上下文会忽略停用时的下单请求。下单应通过模组上下文，不要绕过风控和状态机。
- 策略需要时间语义时使用 Tick/Bar 自带的交易时间戳，不要用机器当前时间替代，否则回放与实盘会不一致。
- 指标、策略、网关和 protobuf 生成代码在 JaCoCo 中有特定排除，不代表可以省略行为测试。

### 前端

- 新组件使用 Vue 3 `<script setup>`；TypeScript strict 当前为 `false`，但仍应尽量保持明确类型。
- 路径别名：`@/` → `src/`，`@build/` → `build/`；类型导入使用 `import type`。
- API 统一走 `@/utils/http`，状态遵循 Pinia `useXxxStoreHook()` 模式。
- 用户可见文案同时维护 `locales/zh-CN.yaml` 与 `locales/en.yaml`。
- Prettier：2 空格、100 列、双引号、无尾逗号、单参数箭头省略括号。
- Git hooks 使用 Husky、lint-staged 和 Conventional Commits；提交头最大长度 108。
- Playwright 依赖大量固定元素 ID，重命名或删除前必须检查 E2E 选择器。
- 简单样式可使用 Tailwind，复杂样式沿用 SCSS 和 Element Plus CSS 变量。

### 生成代码、版本与子模块

- `xyz.redtorch.pb` 下 Java 生成类不要手改。proto 源位于 `northstar-api/src/main/resources/proto/`；Java 可用根 `update-protobuf-obj.ps1` 重新生成，前端在 `northstar-monitor-next` 运行 `pnpm update-proto`。
- 当前 PowerShell 生成脚本含开发机绝对路径，换环境使用前必须调整脚本中的源码和输出目录。
- 版本由 `<northstar-version>` 和 `<revision>` 管理，Flatten Maven Plugin 1.7.3 在构建时生成 `.flattened-pom.xml`。后者未纳入 Git，不作为配置事实来源，也不要手工编辑。
- `target/`、前端 `dist/`、主应用复制出的静态资源、日志和运行数据属于构建/运行产物，不要当作手写源码修改。
- `.gitmodules` 登记 `northstar-monitor-next` 与 `northstar-external`。监控台目录本身是独立 Git 克隆，修改前端时需分别检查父仓库与前端仓库状态；当前工作区没有 `northstar-external` 目录。

### 变更日志

根目录 `CHANGELOG.md` 由维护者手动更新，代理不要主动修改；仅在用户明确要求更新 CHANGELOG 时按以下规则协助编写：

- 对比基准必须是**最近一个正式 release tag**（`vX.Y.Z`），预发布（`-rcN`）和快照（`SNAPSHOT`）tag 一律排除：`git tag --sort=-v:refname | grep -E '^v[0-9]+\.[0-9]+\.[0-9]+$' | head -1`。
- 变更内容归纳自该 tag 到当前分支 HEAD 的提交（`git log` / `git diff --stat <tag>..HEAD`），按「新增 / 变更 / 修复 / 移除」分类，按主题归纳，跳过「更新前端资源」类维护性提交。
- 前端子模块的变更在 `northstar-monitor-next/` 内用同样规则单独统计。

## 8. 测试策略

### Java 单元与切片测试

- 测试位于各模块 `src/test/java`，使用 JUnit 5、Mockito、AssertJ、Spring Boot Test、MockMvc 和 Spring Data JPA 测试切片。
- Surefire 3.5.6 默认执行 `*Test.java`；多数主应用 Spring 测试使用 `spring.profiles.active=unittest`，该 Profile 不注册认证拦截器。
- Spring Boot 4.1 使用新测试包名，新增测试应沿用：
  - `org.springframework.test.context.bean.override.mockito.MockitoBean`
  - `org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest`
  - `org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc`
- 普通 REST 单元/Controller 测试与 `app/restful/it` 下的 Failsafe 测试不是同一层，不要混淆 Profile 和认证假设。

### REST 集成测试

`northstar-main/src/test/java/org/dromara/northstar/app/restful/it/` 当前有七条流程：认证、网关生命周期、模组生命周期、交易、回放、RL 训练和 MCP 核心操作。

- 统一继承 `RestE2ESupport`，使用 `e2e` Profile、真实 Spring Context 和 MockMvc，不启动真实 SSL 连接。
- 会注册认证拦截器并启用 `ResetController`，通过真实登录获取 Session + CSRF Token，再调用 Controller。
- 测试事件引擎是异步的，沿用支撑类的条件轮询，不要随意加固定长时间 `sleep`。
- RL 全链路测试使用数据源与训练执行器替身，不要求真实 PyTorch 训练。
- `McpFlowIT` 启用独立测试客户端，以 Bearer 和真实 JSON-RPC 完成 initialize、tools/list、tools/call，并在 SIM 中验证开平仓和防重；不连接真实交易账户。

```bash
mvn failsafe:integration-test
# 或随完整验证一起运行
mvn clean verify
```

### 覆盖率

JaCoCo 0.8.13 在 `verify` 阶段检查 bundle 行覆盖率，最低 **30%**。`northstar-api` 排除 protobuf 生成代码、指标、策略和 `gateway/contract/**`；`northstar-gateway-sim` 排除 `gateway/sim/market/*`。

### RL Java 与 Python 测试

```bash
# RL 常规模块测试（同时构建其依赖模块）
mvn -pl northstar-rl -am test

# 额外运行真实 model.pt / PyTorch 原生库推理示例
mvn -pl northstar-rl -am test -Drl.inference.test=true

# Python 训练侧 pytest；使用已安装 requirements.txt 依赖的解释器
python -m pytest northstar-rl/training/tests
```

`DqnInferenceExampleTest` 默认跳过，只有显式设置 `rl.inference.test=true` 才运行；Windows 下使用 test scope 打包的 win-x86_64 原生库，其他平台首次运行由 DJL 自动下载。

### Copilot 测试

`northstar-copilot/pom.xml` 当前设置 `<skipTests>true</skipTests>`，所以即使模块参与根聚合，默认 `mvn test` 也会跳过它的测试。需要显式覆盖：

```bash
mvn -pl northstar-copilot -am test -DskipTests=false
```

`LlmChatClientFactoryTest` 和 `ToolsRegistrationTest` 为离线测试；Kimi、DeepSeek、OpenAI 的真实调用测试由对应 API Key 环境变量控制，未配置时跳过。真实调用会产生外部请求，运行前确认密钥和平台额度。

### 前端测试

- `northstar-monitor-next/tests/**/*.spec.ts`：Vitest，Node 环境；在监控台目录运行 `pnpm test`。
- `northstar-e2e/tests/*.spec.ts`：Playwright；在 `northstar-e2e/` 运行 `pnpm test`，或用 `pnpm test:chrome` / `test:firefox` / `test:edge` 分浏览器运行。
- `pnpm build` 已包含 Vitest，但不包含 Playwright 和 typecheck；交付前端改动时按改动范围分别执行。
- Playwright 默认使用 `https://localhost`，可通过 `E2E_BASE_URL`、`E2E_USERNAME`、`E2E_PASSWORD` 覆盖；运行前准备对应浏览器和后端 `e2e` 环境。

仓库当前没有 GitHub Actions、Gitee CI 或 Jenkinsfile。`.github` 下只有 Java 升级辅助脚本，`.gitee` 下只有 Issue 模板，不能把它们当作自动 CI。

## 9. 安全考虑

### 认证与授权边界

项目未使用 Spring Security，而是自定义 **HTTP Session + CSRF Token**：

1. `POST /northstar/user/login` 校验单租户账号密码。
2. 成功后生成 UUID，存入 Session 的 `SESS_CSRF` 并返回给前端。
3. 后续受保护请求必须携带同一 Session，以及与 Session 匹配的 `CSRF_token` 请求头。
4. `GET /northstar/user/validate` 检查 Session；登出使 Session 失效。

默认账号为 `admin` / `123456`。凭据优先级为 JVM 系统属性 `monitor.user` / `monitor.pwd`，其次环境变量 `NS_USER` / `NS_PWD`，最后才是默认值；生产必须修改默认凭据。

`AuthCheckerInterceptor` 拦截 `/northstar/**`，但：

- 注册时排除 `/northstar/user/**` 和 `/northstar/reset`；
- 内部直接放行 `/northstar/sse/stream`；
- `unittest` Profile 不注册该拦截器；
- `/h2-console` 不在 `/northstar/**` 范围内，**不受此 CSRF 拦截器保护**。

`ResetController` 仅在 `dev`、`e2e` Profile 注册，`DELETE /northstar/reset` 无认证即可清空模组、网关、指标、合约配置和 RL 任务，绝不能在不受控环境开放。

`/mcp` 使用独立的预注册 Bearer 客户端认证，每个请求校验 token、来源 IP 和可选 Origin，并限制请求体大小和频率。浏览器 Session/CSRF 不能替代 MCP 凭据。工具执行前还会检查 scope、demo 写保护、实际交易渠道、实盘总开关和一次性确认 token；网关 settings 与认证 token 均不得进入工具输出或审计日志。

### 失败锁定与请求过滤

- 账号连续登录失败 3 次后的锁定只在 `prod` Profile 生效。
- `LoginIPLockService` 对同一 IP 连续失败 5 次冻结 1 小时；冻结期间再次失败升级为封禁 1 天。
- `MaliciousIPCollector` 记录 404 来源 IP 与请求路径，一天内累计达到 10 次后，`MaliciousRequestFilter` 拒绝其请求；本机回环地址（127.0.0.1、::1 等）只记录日志不参与计数，避免本地调试与 E2E 测试被误封。
- CORS 当前允许任意 Origin Pattern、任意方法/请求头并允许凭据，同时暴露 `token` 响应头；收紧部署边界时需同步评估前端 Cookie 与 CSRF 流程。

### 密钥与令牌

- `java-jwt` 只用于解码数据服务订阅令牌，不是平台登录认证机制。
- `NS_DS_SECRET`、各 LLM API Key、生产证书和默认登录凭据都属于部署敏感配置，不要提交真实值或写入测试断言。
- 示例 JKS 仅用于演示；生产应替换证书，并重新评估 H2 Console、CORS、SSE 与 reset 的暴露范围。

## 10. 部署与运行注意事项

### 主程序

根 `startup.sh` 假设 jar 位于 `/root/northstar-dist`，以 2G 初始/最大堆、`prod` Profile 后台启动，并将输出写入 `/root/northstar-dist/ns.log`。外部策略和网关 jar 放在程序同级目录，通过 `-Dloader.path=$(pwd)` 加载。

Spring Boot 4 默认可执行 jar 使用 `JarLauncher`，因此脚本不是简单 `java -jar`，而是：

```bash
java -Xms2g -Xmx2g -Dloader.path=$(pwd) -Denv=prod \
  -cp <northstar-jar> org.springframework.boot.loader.launch.PropertiesLauncher
```

需要外挂 jar 时必须保留 `PropertiesLauncher` 方式；仅把 `loader.path` 与 `-jar` 组合不会得到同样的外置依赖加载行为。CTP、OKX 等实盘网关是独立项目，不在本仓库内。

### 前端与文档

- 通常将前端构建进主 jar，由后端同源提供页面和 API。
- `northstar-monitor-next/Dockerfile` 也提供 Node 构建 + Nginx 静态部署的两阶段镜像，监听容器 80 端口。
- 该 Dockerfile 当前固定 `pnpm@8.6.10`，与 `package.json` 的 `pnpm@12.8.1` 不一致；使用或修改 Docker 部署时需先核对 pnpm 与 `pnpm-workspace.yaml` 的兼容性，不能默认该镜像路径已随当前依赖验证。
- 仓库没有后端 Dockerfile 或 docker-compose 配置。
- `northstar-doc` 构建结果可独立部署到静态服务器；截图工具在 `northstar-doc/tools/screenshots/`，使用 Playwright 和本机 Edge，不属于主程序运行依赖。

### 交易运行约束

- 实盘操作具有真实资金风险；代码验证优先使用 SIM、PLAYBACK、单元测试或 MockMvc，不要在测试中连接真实交易账户。
- 服务器时间应为北京时间；策略回测与实盘统一依赖行情时间戳。
- 尽量避免开市期间重启，以免实时接收的当日 K 线出现缺口。
- Mac 对 CTP、XTP 动态库的支持受根 README 明确限制；生产建议 Linux 云服务器或 Windows。

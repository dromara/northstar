# Northstar MCP 服务层设计

## 1. 架构

MCP 服务嵌入 `northstar-main`，通过同步 Streamable HTTP 在 `/mcp` 暴露 50 个工具。工具适配器位于 `org.dromara.northstar.app.mcp`，直接复用现有 Service 与领域对象。

```text
Agent → Bearer/Origin/IP/请求体限制 → Spring AI MCP Server
     → 按域 @McpTool → 统一权限/审计执行器 → Northstar Service
```

包职责：

- `config`：条件装配、配置属性和 transport context。
- `security`：客户端注册、认证、授权、限流、确认 token 和订单防重。
- `tool`：元数据、网关、行情、模组、账户、回放和交易工具。
- `model`：MCP 专用输入命令、脱敏视图和分页模型。
- `support`：统一执行、参数校验、异常映射和审计。

MCP 使用独立机器凭据，浏览器 `/northstar/**` 继续使用 Session + CSRF。MCP Server 默认关闭，开启但没有有效客户端配置时应用启动失败。

## 2. 配置

```yaml
spring:
  ai:
    mcp:
      server:
        enabled: ${NS_MCP_ENABLED:false}
        protocol: STREAMABLE
        type: SYNC
        name: northstar
        streamable-http:
          mcp-endpoint: /mcp
```

主要环境变量：

| 环境变量 | 默认值 | 作用 |
|---|---|---|
| `NS_MCP_ENABLED` | `false` | 是否启用 MCP Server |
| `NS_MCP_CLIENTS_JSON` | `[]` | 预注册客户端、token 和 scope |
| `NS_MCP_ALLOWED_IPS` | `127.0.0.1,::1` | 来源 IP 白名单 |
| `NS_MCP_ALLOWED_ORIGINS` | 空 | 浏览器 Origin 精确白名单；存在 Origin 时校验 |
| `NS_MCP_ALLOW_LIVE_TRADING` | `false` | 实盘交易总开关 |
| `NS_MCP_CONFIRMATION_TTL` | `60s` | 危险操作确认 token 有效期 |
| `NS_MCP_MAX_REQUESTS_PER_MINUTE` | `120` | 单客户端来源限流 |
| `NS_MCP_MAX_REQUEST_BODY_BYTES` | `262144` | MCP 请求体上限 |
| `NS_MCP_MAX_BARS_PER_RESPONSE` | `1000` | 单次 K 线最大返回条数 |
| `NS_MCP_MAX_MARKET_QUERY_RANGE_DAYS` | `92` | K 线查询最大时间跨度 |

客户端配置示例，token 应使用独立随机值：

```json
[
  {"clientId":"research-agent","token":"<至少32字节随机值>","scopes":["read"]},
  {"clientId":"sim-operator","token":"<至少32字节随机值>","scopes":["read","write","trade:sim"]}
]
```

通用 Agent 连接信息：

- URL：`https://<northstar-host>/mcp`
- Transport：Streamable HTTP
- 请求头：`Authorization: Bearer <token>`
- 本地开发可使用主应用 `dev` Profile 的 HTTP 地址；生产使用有效 HTTPS 证书。

## 3. 权限与风险

| Scope | 能力 |
|---|---|
| `read` | 查询行情、账户、模组、复盘记录、AI 策略、配置和元数据 |
| `write` | 网关连接管理、模组/回放管理、非实盘计划操作、停用模组、复盘批注与大模型调用 |
| `trade:sim` | SIM 出入金、下单、撤单和交易计划；同时需要 `read` |
| `trade:live` | 非 SIM 交易、PROD 模组启用和实盘计划；同时需要 `read` 与全局实盘开关 |

工具风险由实际 `ChannelType` 和 `ModuleUsage` 判定，Agent 不能通过输入声明绕过。`demo` Profile 拒绝所有 MCP 写操作。工具声明 `readOnlyHint`、`destructiveHint`、`idempotentHint`、`openWorldHint`，Agent 宿主可据此增加人工确认。

非 SIM 下单和 PROD 模组启用采用两阶段确认：

1. 调用 `northstar_trade_prepare_order` 或 `northstar_module_prepare_enable`，取得与 Agent、操作和参数指纹绑定的 token。
2. 在有效期内将 token 传给 `northstar_trade_submit_order` 或 `northstar_module_enable`。

token 一次性消费，跨 Agent、参数变化、过期或重复使用都会失败。SIM 下单可直接执行，也支持同样的预确认流程。

## 4. 工具目录

### 元数据

- `northstar_contract_search`
- `northstar_strategy_list`
- `northstar_gateway_metadata`
- `northstar_indicator_types`：查询指标类型、默认参数、单多值及主副图归属

### 网关

网关创建、配置更新和删除只能通过人工界面或 REST 维护，MCP 不提供这些操作接口。

- `northstar_gateway_list`
- `northstar_gateway_connect`
- `northstar_gateway_disconnect`
- `northstar_sim_money_io`

### 行情

- `northstar_market_active_ticks`
- `northstar_market_range_bars`
- `northstar_market_chart`：复用前端 `ChartDataService`，按 `IndicatorSpec` 返回 K 线和服务端重算的指标序列，自动适配实时与回放合约；截断时 K 线与指标采用相同时间窗

### 模组

- `northstar_module_list`
- `northstar_module_runtime`
- `northstar_module_deals`
- `northstar_module_create`
- `northstar_module_update`
- `northstar_module_remove`
- `northstar_module_prepare_enable`
- `northstar_module_enable`
- `northstar_module_disable`

### 账户与成交

- `northstar_account_get`
- `northstar_trade_deals`
- `northstar_trade_plan_list`

### 回放

- `northstar_playback_status`
- `northstar_playback_start`
- `northstar_playback_pause`
- `northstar_playback_preload`
- `northstar_playback_reset`
- `northstar_playback_set_speed`
- `northstar_playback_set_time`
- `northstar_playback_next`

### 交易

- `northstar_trade_prepare_order`
- `northstar_trade_submit_order`
- `northstar_trade_cancel_order`
- `northstar_trade_plan_save`
- `northstar_trade_plan_remove`

### 交易复盘

- `northstar_review_records`
- `northstar_review_chart_context`
- `northstar_review_note_get`
- `northstar_review_note_save`
- `northstar_review_summary_draft`
- `northstar_review_summary_confirm`

### AI 策略与大模型分析

- `northstar_ai_strategy_list`
- `northstar_ai_strategy_get`
- `northstar_ai_strategy_distill`
- `northstar_ai_strategy_update`
- `northstar_ai_strategy_delete`
- `northstar_ai_assert_entry`
- `northstar_llm_providers`
- `northstar_llm_models`

总结起草、策略蒸馏和入场分析复用 `ReviewLlmService` 的同步方法及专用 LLM 线程池，MCP 返回最终结构化结果，原 REST SSE 流式接口保持不变。大模型仅用于记录、总结和提示，不直接下单。

### 图表指标线语义

`northstar_market_chart`、`northstar_review_chart_context` 和 `northstar_ai_assert_entry` 的工具描述统一包含以下语义，供 Agent/LLM 解释原始图表 JSON：

- `specType`：指标算法类型，如 MACD、BOLL；`group`：同一次指标计算所属的组；`name`：组内指标线名称。
- 相同 `group`、相同 `timestamp` 的值对应同一根 K 线；单值指标的 `group` 可包含参数，如 `EMA20`。
- MACD 的 `DIFF`、`DEA`、`MACD` 三条线属于一组，其中 `MACD` 线通常表示 MACD 柱，不代表整个指标。
- `placement`、`style`、`type` 主要用于图表展示；`unsettled=true` 表示 K 线未收盘，数值仍可能变化。
- `northstar_market_chart` 的 `indicators` 输入是完整指标规格列表，增减指标需提交完整新列表，空列表不返回指标。

统一说明由 `app.mcp.support.McpIndicatorSemantics` 提供，避免不同工具的描述出现分歧。

## 5. 数据与安全边界

- 网关输出使用 `McpGatewayView`，不包含 `settings`；PASSWORD 元数据不返回值。
- 输入使用 MCP 专用命令记录，明确必填/可选字段，再转换为现有 Service DTO。
- 行情和账户输出不包含内部 `ContractDefinition`。
- 列表采用条数上限或 `items/total/truncated` 分页结果，时间统一为 epoch millis。
- 工具成功返回 `structuredContent` 和 JSON 文本；业务失败以 `isError=true` 返回稳定错误码和安全消息。
- `northstar_trade_plan_save` / `northstar_trade_plan_remove` 仅允许修改或删除由 MCP 创建的交易计划，人工创建的计划会被拒绝；来源校验与计划变更在同一同步边界内完成，已有计划按实际绑定账户判定交易权限。
- 复盘批注、总结确认、AI 策略维护及所有外部大模型调用要求 `write`；总结起草仅生成 `DRAFT`，策略蒸馏保存策略及冻结案例，入场分析仅供一次性参考且不落库。模型目录与平台信息不包含 API Key。
- 服务成功启动后，控制台与主日志输出 endpoint、协议、客户端数量、实盘开关及来源白名单，不包含 token 或客户端配置原文。
- 审计文件为 `logs/MCP/Audit_yyyy-MM-dd.<序号>.log`，采用单行 JSON 记录 clientId、requestId、工具、目标、结果和耗时，动态字段中的换行与控制字符由序列化器转义；单文件上限 100MB、总量上限 2GB，认证失败日志按来源限频。敏感配置与 token 不写入审计。

下单时 `originOrderId` 必填。以 `(clientId, originOrderId)` 防止并发和网络重试造成重复委托：相同参数返回首次 `ACCEPTED`，相同 ID 不同参数返回 `REQUEST_ID_CONFLICT`。`ACCEPTED` 表示请求已交给网关，成交状态需继续查询账户或订单。

订单防重缓存为单实例内存，服务重启会清空。Agent 应持久化受理结果，重启后先查询订单状态，再决定后续动作。

当前认证适合本机或受信网络中的预注册 Agent。面向公网和多用户开放时，可在保持工具授权接口不变的前提下接入 OAuth 2.1 Resource Server。

## 6. 验证

```bash
mvn -pl northstar-main -am -Dtest=Mcp*Test -Dsurefire.failIfNoSpecifiedTests=false test
mvn -pl northstar-main -Dit.test=McpFlowIT failsafe:integration-test failsafe:verify
mvn clean verify
```

集成测试通过真实 JSON-RPC 完成 initialize、tools/list、tools/call，通过人工 REST 路径准备网关，并在 SIM 中验证入金、连接、买开、卖平、成交查询、订单防重、交易计划来源限制、模组启停和回放控制；图表测试覆盖服务端指标重算与序列裁剪，AI 工具使用服务替身验证权限和同步调用。测试不会连接真实交易账户或真实大模型。

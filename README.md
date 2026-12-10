这是一个 **Spring Boot 业务服务 + AgentScope 审查内核** 的组合：

- Spring Boot 负责登录、仓库、Git 凭证、任务表、MQ、SSE。
- AgentScope 负责「读 diff → 派三个专家子 Agent → 落库问题 → 写报告」。
- DeepSeek（`deepseek-v4-flash`，思考模式）是模型。
- AgentScope Studio 是开发期可视化（trace / 工具调用），不是审查业务本身。

一句话：**业务系统决定审哪段代码，AgentScope 决定怎么审。**

<img width="1137" height="309" alt="image" src="https://github.com/user-attachments/assets/98d9d23b-9103-450e-9cbe-5e448bf05347" />

## 2. 用到了哪些 AgentScope 技术

Maven 坐标都钉在 `2.1.0-beta2`，见 `pom.xml`。

| 依赖                                  | 本项目拿它干什么                                             |
| ------------------------------------- | ------------------------------------------------------------ |
| `agentscope-harness`                  | `HarnessAgent`：带工作区、子 Agent、工具通道的工程化 Agent。父 Agent 编排就靠它。 |
| `agentscope-core`（harness 传递进来） | `Model`、`Toolkit`、`@Tool`、`RuntimeContext`、`UserMessage`、`streamEvents`、Hook。 |
| `agentscope-extensions-model-openai`  | `ModelRegistry.resolve("deepseek:...")`。DeepSeek 走 OpenAI 兼容协议。 |
| `agentscope-extensions-studio`        | `StudioManager` + `StudioMessageHook`，把一次 run 推到 Studio。 |
| `agentscope-extensions-mysql`         | 依赖在 pom 里，当前审查主路径没有用它做会话存储。会话是每次 `build()` 新 Agent。 |

对应到 AgentScope 2.1 的概念，本项目实际用了这些：

| AgentScope 概念           | 本仓库落点                                | 学习要点                                                     |
| ------------------------- | ----------------------------------------- | ------------------------------------------------------------ |
| **Model / ModelRegistry** | `config/AgentScopeConfig.java`            | 用 `deepseek:` 前缀解析模型；`GenerateOptions` + `ExecutionConfig` 改超时；`ReactorNettyHttpTransport` 改 HTTP 超时。 |
| **Toolkit + @Tool**       | `agent/tool/*`                            | 业务方法加上 `@Tool` / `@ToolParam` 就变成模型可调用的函数。 |
| **RuntimeContext**        | `ReviewExecutorImpl.runAgent`             | 一次调用的用户、会话、以及自定义对象（这里是 `ReviewScope`）。 |
| **HarnessAgent**          | `agent/ReviewAgentFactory.java`           | 比 ReActAgent 多了 workspace、subagent、默认工具开关。       |
| **SubagentDeclaration**   | 同上 `buildSubagent`                      | 声明式子 Agent：名字、提示词、共享工作区、工具白名单、步数。运行时父 Agent 调 `agent_spawn`。 |
| **Workspace**             | `data/workspaces/{userId}/{taskId}/agent` | 沙箱根目录。本项目故意只放 `review.diff`。                   |
| **streamEvents**          | `ReviewExecutorImpl.runAgent`             | 反应式事件流：工具开始、Agent 最终回复。                     |
| **System Hook / Studio**  | `config/AgentScopeStudioInitializer.java` | 进程级 Hook，每个新建的 Agent 自动带上。                     |
| **TelemetryTracer**       | `StudioManager.initialize()` 内部         | 把 trace 推到 `http://localhost:3000/v1/traces`。            |

本项目 **没有用** 的 AgentScope 能力（读代码时不要往这些方向联想）：

- 全局单例 Agent 扛所有用户对话（约定禁止）
- Durable / Super Agent / A2A / MCP
- 默认 shell、默认读文件、联网、动态再生成子 Agent、记忆工具（工厂里全部 `disable*`）
- `StudioUserAgent` 人工介入

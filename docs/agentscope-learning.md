# 本项目里的 AgentScope：用了什么、一次审查怎么跑

这份文档对着 `code-review` 仓库讲 AgentScope Java **2.1.0-beta2**。目标不是复述官方手册，而是：你打开本仓库的哪些文件，能对应上 AgentScope 的哪些概念；一次审查从点按钮到 Markdown 报告，Agent 在中间到底做了什么。

配套代码都在 `src/main/java/com/codereview/`。读的时候建议按「先流程、再概念、最后对着源码」的顺序。

---

## 1. 先建立图景

这是一个 **Spring Boot 业务服务 + AgentScope 审查内核** 的组合：

- Spring Boot 负责登录、仓库、Git 凭证、任务表、MQ、SSE。
- AgentScope 负责「读 diff → 派三个专家子 Agent → 落库问题 → 写报告」。
- DeepSeek（`deepseek-v4-flash`，思考模式）是模型。
- AgentScope Studio 是开发期可视化（trace / 工具调用），不是审查业务本身。

一句话：**业务系统决定审哪段代码，AgentScope 决定怎么审。**

```mermaid
flowchart LR
  UI["管理端 Vue"] --> API["Spring Controller"]
  API --> MQ["RabbitMQ"]
  MQ --> EX["ReviewExecutorImpl"]
  EX --> GIT["Git clone / filter / diff"]
  EX --> HA["HarnessAgent"]
  HA --> DS["DeepSeek"]
  HA --> T["Toolkit 三个工具"]
  HA --> SUB["三个子 Agent"]
  T --> DB["MySQL cr_finding"]
  HA --> ST["AgentScope Studio"]
```

---

## 2. 用到了哪些 AgentScope 技术

Maven 坐标都钉在 `2.1.0-beta2`，见 `pom.xml`。

| 依赖 | 本项目拿它干什么 |
|---|---|
| `agentscope-harness` | `HarnessAgent`：带工作区、子 Agent、工具通道的工程化 Agent。父 Agent 编排就靠它。 |
| `agentscope-core`（harness 传递进来） | `Model`、`Toolkit`、`@Tool`、`RuntimeContext`、`UserMessage`、`streamEvents`、Hook。 |
| `agentscope-extensions-model-openai` | `ModelRegistry.resolve("deepseek:...")`。DeepSeek 走 OpenAI 兼容协议。 |
| `agentscope-extensions-studio` | `StudioManager` + `StudioMessageHook`，把一次 run 推到 Studio。 |
| `agentscope-extensions-mysql` | 依赖在 pom 里，当前审查主路径没有用它做会话存储。会话是每次 `build()` 新 Agent。 |

对应到 AgentScope 2.1 的概念，本项目实际用了这些：

| AgentScope 概念 | 本仓库落点 | 学习要点 |
|---|---|---|
| **Model / ModelRegistry** | `config/AgentScopeConfig.java` | 用 `deepseek:` 前缀解析模型；`GenerateOptions` + `ExecutionConfig` 改超时；`ReactorNettyHttpTransport` 改 HTTP 超时。 |
| **Toolkit + @Tool** | `agent/tool/*` | 业务方法加上 `@Tool` / `@ToolParam` 就变成模型可调用的函数。 |
| **RuntimeContext** | `ReviewExecutorImpl.runAgent` | 一次调用的用户、会话、以及自定义对象（这里是 `ReviewScope`）。 |
| **HarnessAgent** | `agent/ReviewAgentFactory.java` | 比 ReActAgent 多了 workspace、subagent、默认工具开关。 |
| **SubagentDeclaration** | 同上 `buildSubagent` | 声明式子 Agent：名字、提示词、共享工作区、工具白名单、步数。运行时父 Agent 调 `agent_spawn`。 |
| **Workspace** | `data/workspaces/{userId}/{taskId}/agent` | 沙箱根目录。本项目故意只放 `review.diff`。 |
| **streamEvents** | `ReviewExecutorImpl.runAgent` | 反应式事件流：工具开始、Agent 最终回复。 |
| **System Hook / Studio** | `config/AgentScopeStudioInitializer.java` | 进程级 Hook，每个新建的 Agent 自动带上。 |
| **TelemetryTracer** | `StudioManager.initialize()` 内部 | 把 trace 推到 `http://localhost:3000/v1/traces`。 |

本项目 **没有用** 的 AgentScope 能力（读代码时不要往这些方向联想）：

- 全局单例 Agent 扛所有用户对话（约定禁止）
- Durable / Super Agent / A2A / MCP
- 默认 shell、默认读文件、联网、动态再生成子 Agent、记忆工具（工厂里全部 `disable*`）
- `StudioUserAgent` 人工介入

---

## 3. 一次审查怎么跑（业务 + Agent 合在一起）

从管理端点「提交审查」开始。

```mermaid
sequenceDiagram
  participant U as 管理端
  participant C as ReviewController
  participant S as ReviewServiceImpl
  participant Q as RabbitMQ
  participant E as ReviewExecutorImpl
  participant G as GitService
  participant F as ReviewAgentFactory
  participant H as HarnessAgent
  participant M as DeepSeek
  participant Sub as 三个子 Agent
  participant Tool as Toolkit

  U->>C: POST /api/reviews
  C->>S: submit(仓库/分支/关键字)
  S->>S: 落库 PENDING
  S->>Q: afterCommit 发消息
  Q->>E: consume → execute(taskId)
  E->>G: clone 到 workspaces/{userId}/{taskId}/repo
  E->>G: 按关键字筛提交，git show 拼 diff
  E->>E: 只把 review.diff 写到 .../agent/
  E->>F: build(agentDir)
  F-->>E: HarnessAgent（父 + 三个子声明）
  E->>H: streamEvents(UserMessage, RuntimeContext)
  H->>M: ReAct 循环（最多 30 轮）
  H->>Tool: read_source(review.diff)
  H->>Sub: agent_spawn 安全/质量/性能
  Sub->>Tool: read_source / save_finding / analyze_java_structure
  Tool-->>E: 问题写入 cr_finding
  H-->>E: AGENT_RESULT（父 Agent 最终 Markdown）
  E->>E: 报告落库，状态 SUCCESS
  U->>C: SSE / 抽屉看进度、问题、报告
```

分两段看会更清楚。

### 3.1 业务段：谁决定「审什么」

1. `ReviewController.submit` → `ReviewServiceImpl.submit`
2. 校验当前用户进行中任务数（默认同时 1 个）
3. 插入 `cr_review_task`，状态 `PENDING`
4. **事务提交之后** 才发 RabbitMQ，避免消费者比落库更快
5. 消息头带上用户 id / 用户名。消费线程由 `UserContextRestoreAdvice` 恢复 `LoginUserContext`，`finally` 清掉
6. `ReviewTaskConsumer` 幂等：已经 SUCCESS / CANCELLED 的直接跳过
7. `ReviewExecutorImpl.execute`：
   - 工作区 `data/workspaces/{creatorId}/{taskId}/`
   - `repo/`：完整 clone，给 git 用
   - `agent/`：**只给 Agent 看**，里面只有 `review.diff`
   - 关键字命中的提交用 `git show` 拼 diff，超过 `codereview.max-diff-size`（48000 字符）截断
   - 没有命中提交就直接空报告，不启动模型

这一段和 AgentScope 无关，但决定了模型的输入有多大、路径是否合法。

### 3.2 Agent 段：谁决定「怎么审」

入口是 `ReviewExecutorImpl.runAgent`：

```java
RuntimeContext ctx = RuntimeContext.builder()
        .userId(String.valueOf(LoginUserContext.getUserId()))
        .sessionId("review-" + task.getId())
        .put(ReviewScope.class, scope)
        .build();

try (HarnessAgent agent = reviewAgentFactory.build(workspace)) {
    agent.streamEvents(new UserMessage(prompt), ctx)
            .doOnNext(event -> handleEvent(task.getId(), event, report))
            .blockLast();
}
```

这里有四条必须记住的约定：

1. **每个任务 `build()` 一次 Agent，用完 `close()`**。`try-with-resources` 就是这个约定。
2. **不要用全局单例 Agent 保存对话。** `sessionId` 用任务 id，只服务这一次。
3. `ReviewScope` 塞进 `RuntimeContext`，工具方法的 `ReviewScope` 参数由框架注入，不需要模型传。
4. 进度来自事件：`TOOL_CALL_START` 写成「调用工具 xxx」；父 Agent 的 `AGENT_RESULT` 当作报告正文。子 Agent 的结果带 `source`，会被丢掉，避免把子 Agent 摘要误当最终报告。

父 Agent 被提示词约束成编排者，理想路径是：

1. `read_source(file_path=review.diff)`
2. `agent_spawn` 派出 `security-reviewer` / `quality-reviewer` / `performance-reviewer`
3. 三个子 Agent 各自 `read_source` + 多次 `save_finding`
4. 父 Agent 汇总 Markdown：总体结论 / 安全 / 质量 / 性能 / 修复优先级

如果父 Agent 把「尚未闭环 / 最终报告未产出 / 迭代上限」写成正文，`isUsableReport` 会判定失败，改用已落库的 `cr_finding` 拼一份报告。这是业务兜底，不是 AgentScope 能力。

---

## 4. 每个类干什么、每个方法干什么

这一节对着源码过一遍 AgentScope 相关类。getter 一类一眼能懂的不展开；**不好懂的代码会贴出来，并写这段逻辑有什么用**。

建议按编号顺序读，和一次审查的启动顺序一致：先配模型 → 再工厂 → 再工具 → 再作用域 → 最后执行器和 Studio。

---

### 4.1 `AgentScopeConfig` — 进程级模型 + 工具箱

**类干什么：** Spring 配置类。应用启动时创建两个 Bean：`Model deepseekModel`（所有任务共用的 DeepSeek 连接）和 `Toolkit reviewToolkit`（三个审查工具）。它不跑审查，只准备原料给 `ReviewAgentFactory`。

| 方法 | 干什么 |
|---|---|
| `deepseekModel(...)` | 用 `ModelRegistry` 解析 `deepseek:模型名`，打开思考模式，把单次请求超时从默认 5 分钟改成配置值（默认 15 分钟）。 |
| `reviewToolkit(...)` | `new Toolkit()`，把三个 `@Tool` 类注册进去。模型之后只能看见这三件套（外加 Harness 自己的 `agent_spawn`）。 |

**不好懂的代码：为什么超时要写两遍？**

```java
GenerateOptions options = GenerateOptions.builder()
        .executionConfig(ExecutionConfig.mergeConfigs(
                ExecutionConfig.builder().timeout(timeout).build(),
                ExecutionConfig.MODEL_DEFAULTS))
        .build();
HttpTransport transport = new ReactorNettyHttpTransport(HttpTransportConfig.builder()
        .responseTimeout(timeout)
        .readTimeout(timeout)
        .streamIdleTimeout(timeout)
        .build());
return ModelRegistry.resolve("deepseek:" + modelName,
        ModelCreationContext.builder()
                .apiKey(apiKey)
                .enableThinking(true)
                .component(GenerateOptions.class, options)
                .component(HttpTransport.class, transport)
                .build());
```

这段逻辑的用处：

- AgentScope **不让你 `new` 一个 DeepSeek 客户端**，而是用字符串 id `deepseek:xxx` 找已注册的工厂。`:` 前面是厂商，后面是模型名。
- `.enableThinking(true)` 打开思考模式。模型会先「想」再答，一次 HTTP 经常超过 5 分钟。框架默认 `MODEL_DEFAULTS` 里超时是 `PT5M`，不改就会报 `Model request timeout after PT5M`。
- `mergeConfigs(自定义, MODEL_DEFAULTS)`：用你的 timeout **覆盖**默认值，其它默认（重试等）还留着。
- 只改 `ExecutionConfig` 不够。真正发 HTTP 的是 `ReactorNettyHttpTransport`，它另有读超时。两边必须一起改，否则执行层还没到 15 分钟，传输层先断。
- `.component(Class, 实例)` 是 AgentScope 的依赖注入口：把超时配置和传输实现塞进这次模型创建。

**不好懂的代码：Toolkit 为什么要 register 三次？**

```java
Toolkit toolkit = new Toolkit();
toolkit.registerTool(findingTool);
toolkit.registerTool(sourceReadTool);
toolkit.registerTool(javaStructureTool);
```

这段逻辑的用处：Spring 已经把三个工具 new 成 Bean 了，但 AgentScope 不扫 Spring 容器。必须显式 `registerTool`，框架才会扫描 `@Tool` 方法，生成给模型看的 JSON Schema（函数名、参数、description）。没注册 = 模型调不了。

---

### 4.2 `ReviewAgentFactory` — 按任务组装 HarnessAgent

**类干什么：** 审查 Agent 工厂。每次审查调用 `build(workspace)` 得到一个 **新的** `HarnessAgent`（父编排者 + 三个子专家的声明）。提示词写在这个类的常量里。用完必须 `close()`，所以调用方用 try-with-resources。

字段：`deepseekModel`、`reviewToolkit`，都是上一节的 Bean。

| 方法 | 干什么 |
|---|---|
| `build(Path workspace)` | 拼出父 Agent：名字、提示词、模型、工具、工作区、三个子 Agent、关掉默认危险工具、最多 30 轮。 |
| `buildSubagent(name, description, prompt)` | 拼一个子 Agent **声明**（蓝图）。此时还不跑模型。父 Agent 以后调 `agent_spawn` 才真正创建。 |

**不好懂的代码：`build()` 那一长串 builder。**

```java
return HarnessAgent.builder()
        .name("code-reviewer")
        .agentId("code-reviewer")
        .sysPrompt(ORCHESTRATOR_PROMPT)
        .model(deepseekModel)
        .toolkit(reviewToolkit)
        .workspace(workspace)
        .subagent(buildSubagent("security-reviewer", "代码安全审查专家", SECURITY_PROMPT))
        .subagent(buildSubagent("quality-reviewer", "代码质量审查专家", QUALITY_PROMPT))
        .subagent(buildSubagent("performance-reviewer", "代码性能审查专家", PERFORMANCE_PROMPT))
        .disableShellTool()
        .disableFilesystemTools()
        .disableWebTools()
        .disableDynamicSubagents()
        .disableMemoryTools()
        .maxIters(30)
        .build();
```

这段逻辑的用处：

| 调用 | 有什么用 |
|---|---|
| `name` / `agentId` | Studio、日志、事件用来认人。`agentId` 要稳定，不要每次随机。 |
| `sysPrompt` | 系统提示词。父 Agent 被规定成「只编排、不自己审」。 |
| `workspace` | Harness 的沙箱根。本项目传入的是 `.../agent/`，里面只有 `review.diff`。 |
| `subagent(...)` × 3 | 预先告诉父 Agent：你可以 spawn 这三个人。不是现在就起三个进程。 |
| `disableShellTool` | 关掉 `execute`。否则模型会用 PowerShell 翻仓库，30 轮很快耗尽。 |
| `disableFilesystemTools` | 关掉默认 `read_file`。只允许走我们自己的 `read_source`（带路径沙箱）。 |
| `disableWebTools` | 审查不许联网。 |
| `disableDynamicSubagents` | 不许运行时再发明第四个专家。角色固定三个。 |
| `disableMemoryTools` | 不许把上次任务的记忆带过来。每次审查独立。 |
| `maxIters(30)` | 父 Agent ReAct 最多 30 轮。一轮 = 模型回复一次（里面可能含工具调用）。 |

**不好懂的代码：子 Agent 声明。**

```java
return SubagentDeclaration.builder()
        .name(name)
        .description(description)
        .inlineAgentsBody(prompt)
        .workspaceMode(WorkspaceMode.SHARED)
        .tools(List.of("read_source", "save_finding", "analyze_java_structure"))
        .steps(20)
        .build();
```

这段逻辑的用处：

- `name` 必须和父提示词里写的 `agent_spawn` 名字一致，例如 `security-reviewer`。
- `description` 给父 Agent「选人」看，不是给人看的注释。
- `inlineAgentsBody` 是子 Agent 自己的系统提示词（安全 / 质量 / 性能各一份）。
- `SHARED`：三个专家和工作区与父共用，直接读同一份 `review.diff`，不用拷贝目录。
- `tools(...)` 是白名单。子 Agent 看不到 shell，也 spawn 不了新 Agent。
- `steps(20)` 是子 Agent 自己的轮次上限，和父的 30 轮独立。

---

### 4.3 `SourceReadTool` — 模型读文件的唯一入口

**类干什么：** 把「读工作区文件」暴露成工具 `read_source`。模型不能直接 `Files.readString`，必须调这个方法。只读当前任务的 `agent/` 目录。

| 方法 | 干什么 |
|---|---|
| `readSource(filePath, scope)` | 校验路径在工作区内，读文件，超过 50000 字符截断。失败返回中文错误，不抛异常。 |

**不好懂的代码：为什么失败不 throw？为什么有一个没 `@ToolParam` 的参数？**

```java
@Tool(name = "read_source",
        description = "读取当前审查工作区里的文件内容。...",
        readOnly = true,
        concurrencySafe = true)
public String readSource(
        @ToolParam(name = "file_path", description = "工作区内路径，优先传 review.diff") String filePath,
        ReviewScope scope) {
    if (scope == null || scope.getWorkspace() == null) {
        return "当前不在审查任务上下文中，无法读取文件。";
    }
    Path target = scope.resolveInside(filePath);
    if (target == null) {
        return "非法的文件路径：" + filePath;
    }
    ...
}
```

这段逻辑的用处：

- `@Tool` 让 AgentScope 把这个方法登记成模型可调用的函数。`name` 必须和提示词、子 Agent 白名单一致。
- `description` 就是给模型的说明书，写得越具体，模型越不容易乱传路径。
- `readOnly` / `concurrencySafe`：告诉框架这是只读且可并行。三个子 Agent 可以同时读 `review.diff`。
- `filePath` 有 `@ToolParam` → 模型填。`ReviewScope scope` **没有** `@ToolParam` → 框架从 `RuntimeContext` 注入。模型看不到任务 id，也改不了工作区。
- 返回 String 而不是抛异常：工具结果会进下一轮模型上下文。返回「非法路径」模型还能改参数再调；抛异常可能直接把整次审查打断。

---

### 4.4 `FindingTool` — 模型把问题写入数据库

**类干什么：** 工具 `save_finding`。子 Agent 每发现一个问题就调一次，插入 `cr_finding`。任务 id、报告 id、用户从 `ReviewScope` 来，模型传不了。

| 方法 | 干什么 |
|---|---|
| `saveFinding(...)` | 校验 scope，规范化级别/类别，insert 一行，返回「已保存问题：标题」。 |
| `normalizeSeverity` | 非法级别回落成 `MINOR`，避免模型胡写 `high` / `严重` 导致库里脏数据。 |
| `normalizeCategory` | 非法类别回落成 `QUALITY`。 |

**不好懂的代码：为什么要 normalize，而不是校验失败就拒绝？**

```java
finding.setSeverity(normalizeSeverity(severity));
finding.setCategory(normalizeCategory(category));
findingMapper.insert(finding);
return "已保存问题：" + title;
```

```java
private String normalizeSeverity(String severity) {
    if (severity == null) {
        return "MINOR";
    }
    String normalized = severity.trim().toUpperCase(Locale.ROOT);
    return SEVERITIES.contains(normalized) ? normalized : "MINOR";
}
```

这段逻辑的用处：模型经常把 `critical` 写成 `Critical` 或 `严重`。如果直接拒绝，它可能反复重试耗步数，问题却没落库。回落成合法枚举，至少这条问题能进表，后面拼报告、打分都靠这些行。`save_finding` 是审查的「事实层」，父 Agent 的 Markdown 是「表述层」，事实层优先保住。

---

### 4.5 `JavaStructureTool` — 可选的结构速览

**类干什么：** 工具 `analyze_java_structure`。用 JavaParser 解析工作区里的 `.java`，返回类名和方法签名，让模型少读一遍全文。当前工作区通常只有 `review.diff`，这个工具对 diff 文本会解析失败并返回「不是可解析的 Java 源码」。它是预留能力：如果以后把单个源文件放进工作区，子 Agent 可以直接用。

| 方法 | 干什么 |
|---|---|
| `analyzeStructure(filePath, scope)` | 路径沙箱 + 读文件 + 交给 `parseStructure`。 |
| `parseStructure(content, filePath)` | `StaticJavaParser.parse`，列出每个类和 `方法名 -> 返回类型`。 |

**不好懂的代码：解析失败为什么当普通字符串返回？**

```java
try {
    unit = StaticJavaParser.parse(content);
} catch (Exception e) {
    return "不是可解析的 Java 源码：" + filePath;
}
```

这段逻辑的用处：Agent 可能把 `review.diff` 传进来。diff 不是合法 Java。抛异常会变成工具错误事件；返回一句话，模型会改去调 `read_source`。工具要当「模型的同事」，不要当「会炸的 API」。

---

### 4.6 `ReviewScope` — 一次审查的护照

**类干什么：** 不可变对象，表示「这次审查是谁的、任务/报告 id 是多少、工作区在哪」。放进 `RuntimeContext` 后，工具在哪个线程都能拿到。**这是自定义类，不是 AgentScope 自带的。** AgentScope 只提供 `.put(Class, value)` 这个槽。

| 方法 | 干什么 |
|---|---|
| 构造器 | 把 taskId、reportId、userId、userName、workspace 一次定死。 |
| `getTaskId` / `getReportId` / `getUserId` / `getUserName` / `getWorkspace` | 取值。`save_finding` 用前四个落库，读文件用 workspace。 |
| `resolveInside(filePath)` | 把模型传来的路径限制在工作区内。越界返回 `null`。 |

**不好懂的代码：相对路径和绝对路径两套处理。**

```java
public Path resolveInside(String filePath) {
    Path absRoot = workspace.toAbsolutePath().normalize();
    Path raw = Paths.get(filePath.trim());
    Path resolved;
    if (raw.isAbsolute()) {
        // 模型常把沙箱里看到的绝对路径原样传回来
        resolved = raw.normalize().toAbsolutePath();
    } else {
        if (filePath.contains("..")) {
            return null;
        }
        resolved = absRoot.resolve(raw).normalize().toAbsolutePath();
    }
    if (!resolved.startsWith(absRoot)) {
        return null;
    }
    return resolved;
}
```

这段逻辑的用处：

- 提示词要求传 `review.diff`（相对路径）。相对路径如果允许 `../`，模型就能读到 `agent/` 外面的 clone 仓库甚至其它用户目录。所以相对路径禁止 `..`。
- 实际跑起来，模型经常把沙箱里看到的绝对路径原样送回来，例如 `D:\code\codereview\data\workspaces\1\5\agent\review.diff`。如果只接受相对路径，`read_source` 会一直失败，模型就会改去调 `execute`。
- 绝对路径：只要 `normalize` 之后仍以工作区为前缀，就放行。`startsWith(absRoot)` 是最后闸门，防止 `D:\code\codereview\data\workspaces\1\5\agent\..\..\其它人`。

---

### 4.7 `ReviewTaskContext` — 消费线程上的任务 ThreadLocal

**类干什么：** 另一个上下文，用 ThreadLocal 存当前 `taskId` / `reportId`。给 **非 Agent 工具** 的代码用。Agent 工具应走 `ReviewScope`，因为工具回调不一定在当初那个线程。

| 方法 | 干什么 |
|---|---|
| `set(taskId, reportId)` | `doReview` 里创建完空报告后写入。 |
| `getTaskId` / `getReportId` | 读取。 |
| `clear()` | `execute` 的 `finally` 里清掉，避免线程池复用串任务。 |

和 `LoginUserContext` 是同一类套路：MQ 消费线程写入，用完必须清。

---

### 4.8 `ReviewExecutorImpl` — 一次审查的总指挥

**类干什么：** 真正跑审查的服务。MQ 消费者只调 `execute(taskId)`。这里把 git、工作区、Agent、报告、评分串起来。AgentScope 只出现在 `runAgent` / `handleEvent` / `buildPrompt`；其它方法是业务。

| 方法 | 干什么 |
|---|---|
| `execute` | 入口。标 RUNNING，调 `doReview`，成功/失败都写进度并 `markDone`。`finally` 清上下文、删工作区。 |
| `doReview` | 清半成品 → clone → 筛提交 → 建空报告 → 组 `ReviewScope` → 没提交就空报告，有提交就写 diff 并跑 Agent。 |
| `finishEmpty` | 关键字没命中提交：分数 100，不启动模型。 |
| `finishSuccess` | 读已落库问题，判断 Agent 正文能不能用，写报告/评分/SUCCESS。 |
| `writeDiff` | 只对命中 SHA 做 `git show`，截断后写入 `agent/review.diff`。 |
| `runAgent` | **AgentScope 调用点**：build Agent、塞 RuntimeContext、`streamEvents`、等到结束。 |
| `handleEvent` | 工具开始 → 进度；父 Agent 最终回复 → 报告缓冲。 |
| `buildPrompt` | 拼这一次任务的用户消息（分支、关键字、SHA）。系统提示词不在这里。 |
| `createReport` | 先 insert 空报告，拿到 reportId，工具才能 `save_finding`。 |
| `saveCommitShas` | 只更新 SHA 字段，避免把 RUNNING 状态盖回 PENDING。 |
| `clearPreviousResult` | MQ 重试时删掉上次的 finding 和 report，避免重复问题。 |
| `isUsableReport` | 正文如果在喊「尚未闭环」就当失败。 |
| `assembleReport` | 用已落库问题拼一份完整 Markdown，当 Agent 没写好报告时的兜底。 |
| `appendFindingSection` | 按 SECURITY / QUALITY / PERFORMANCE 追加一节。 |
| `nvl` | null 当空串，拼 Markdown 时不出现 `null`。 |
| `scoreOf` / `severityPenalty` | 从 100 扣：CRITICAL 30、MAJOR 15、MINOR 5、其它 1，最低 0。 |
| `extractSummary` | 取报告第一行当摘要，去掉 `#`。 |
| `updateStatus` / `truncate` | 改任务状态；失败原因截断 500 字。 |

**不好懂的代码：`runAgent` 为什么必须 try-with-resources + `put` + `streamEvents`？**

```java
RuntimeContext ctx = RuntimeContext.builder()
        .userId(String.valueOf(LoginUserContext.getUserId()))
        .sessionId("review-" + task.getId())
        .put(ReviewScope.class, scope)
        .build();

StringBuilder report = new StringBuilder();
try (HarnessAgent agent = reviewAgentFactory.build(workspace)) {
    agent.streamEvents(new UserMessage(prompt), ctx)
            .doOnNext(event -> handleEvent(task.getId(), event, report))
            .blockLast();
}
return report.toString();
```

这段逻辑的用处：

- `userId` / `sessionId` 是 AgentScope 标准字段。Studio 按 session 把一次审查收成一棵 trace。session 用任务 id，避免两次审查混在一起。
- `.put(ReviewScope.class, scope)` 把护照塞进这次调用。后面工具参数类型是 `ReviewScope` 时，框架按 Class 取出来注入。**不 put，所有工具都会说「不在审查任务上下文中」。**
- `try (HarnessAgent agent = ...)`：`HarnessAgent` 实现了 `AutoCloseable`。工作区沙箱、子 Agent、打开的资源在 `close()` 释放。漏 close 会把临时目录和线程留在进程里。
- `streamEvents` 返回 Reactor `Flux`。每来一个事件就 `handleEvent`。`blockLast()` 在 MQ 线程上同步等到流结束——审查是「一条消息做完一件事」，适合阻塞等，不必把整个消费者改成 WebFlux。
- `UserMessage` 只带这一次任务的具体信息。角色设定已经在 `sysPrompt` 里，不要把长提示词每轮再发一遍。

**不好懂的代码：为什么只收 `source` 为空的 AGENT_RESULT？**

```java
if (event.getType() == AgentEventType.TOOL_CALL_START && event instanceof ToolCallStartEvent start) {
    reviewProgressService.append(taskId, "调用工具 " + start.getToolCallName());
    return;
}
if (event.getType() == AgentEventType.AGENT_RESULT && event instanceof AgentResultEvent result) {
    if (event.getSource() == null || event.getSource().isBlank()) {
        String text = result.getResult() == null ? "" : result.getResult().getTextContent();
        if (text != null && !text.isBlank()) {
            report.setLength(0);
            report.append(text);
        }
    }
}
```

这段逻辑的用处：

- `TOOL_CALL_START`：前端进度条要显示「调用工具 save_finding」。不需要等工具结束。
- 子 Agent 跑完也会发 `AGENT_RESULT`，但 `source` 是 `security-reviewer` 这种名字。如果不过滤，报告会被子 Agent 的三行摘要覆盖掉。
- 父 Agent 的结果 `source` 为空。`setLength(0)` 再写入：ReAct 过程中父 Agent 可能多次给出中间回复，我们只要最后一次完整报告。

**不好懂的代码：为什么 `updateById` 只带 id 和 commitShas？**

```java
ReviewTaskDO update = new ReviewTaskDO();
update.setId(task.getId());
update.setCommitShas(task.getCommitShas());
reviewTaskMapper.updateById(update);
```

这段逻辑的用处：内存里的 `task` 对象状态可能还是 PENDING。MyBatis-Plus `updateById(task)` 会把非空字段全写回去，包括把已经改成 RUNNING 的状态覆盖成 PENDING。只构造「id + SHA」的补丁对象，其它字段保持数据库现值。

**不好懂的代码：Agent 说「尚未闭环」时为什么不信它？**

```java
private boolean isUsableReport(String content) {
    if (content == null || content.isBlank()) {
        return false;
    }
    if (content.contains("尚未闭环") || content.contains("最终报告未产出")
            || content.contains("迭代上限")) {
        return false;
    }
    return content.contains("# 代码审查报告") || content.contains("## 总体结论");
}
```

这段逻辑的用处：步数不够时，模型喜欢把过程状态当成最终答案。子 Agent 可能已经 `save_finding` 了十几条。信模型正文，页面上就是一句「尚未闭环」；不信正文、改用表里的 finding 拼报告，用户至少能看到已发现的问题。这是业务兜底，AgentScope 不会替你做。

---

### 4.9 `ReviewProgressServiceImpl` — 把 Agent 事件变成前端进度

**类干什么：** 进度存在 Redis List。AgentScope 不管 UI。`handleEvent` 每看到一次工具调用就 `append` 一句，前端 SSE 去 list。

| 方法 | 干什么 |
|---|---|
| `append(taskId, message)` | `RPUSH cr:progress:{id}`，TTL 2 小时。 |
| `list(taskId)` | 取出目前所有进度行，给 SSE 推送。 |
| `markDone(taskId)` | 写 `cr:progress:done:{id}`。SSE 看到后关连接。 |
| `isDone(taskId)` | 判断审查是否结束。 |

没有 AgentScope API。它是事件流和浏览器之间的桥梁。

---

### 4.10 `AgentScopeStudioInitializer` — 进程级接 Studio

**类干什么：** 应用启动（`ApplicationRunner`）时连一次 AgentScope Studio。成功后框架自动给以后每一个 `new` 出来的 Agent 挂上 `StudioMessageHook`。`@ConditionalOnProperty(agentscope.studio.enabled=true)` 控制是否启用。实现 `DisposableBean`，进程退出时断开。

| 方法 | 干什么 |
|---|---|
| `run(args)` | `StudioManager.init()...initialize().block(10s)`。失败只打 warn，审查照跑。 |
| `destroy()` | 应用关闭时调用 `shutdownQuietly`。 |
| `shutdownQuietly()` | 已初始化才 `StudioManager.shutdown()`，避免二次关闭。 |

**不好懂的代码：为什么失败还要 shutdown？为什么工厂里不再 `.hook()`？**

```java
try {
    StudioManager.init()
            .studioUrl(studioUrl)
            .project(project)
            .runName(runName)
            .initialize()
            .block(INIT_TIMEOUT);
} catch (Exception e) {
    log.warn("AgentScope Studio unavailable, review continues without Studio, url={}",
            studioUrl, e);
    shutdownQuietly();
}
```

这段逻辑的用处：

- `initialize()` 内部会：注册 run、连 WebSocket、`AgentBase.addSystemHook(new StudioMessageHook(...))`、注册 `TelemetryTracer`（推 `http://localhost:3000/v1/traces`）。
- `block(10s)`：Studio 没开时不要把整个 Spring Boot 卡住。
- 失败后 `shutdownQuietly`：半初始化可能留下 HTTP/WS 客户端，清掉避免后台重连刷日志。
- 系统 Hook 在 **每个 Agent 构造时拷贝进去**。所以 `ReviewAgentFactory` 不要再 `.hook(new StudioMessageHook)`，否则每条消息推两次。

Studio 是进程单例，Agent 是任务实例：启动 init 一次，任务里只 build/close Agent。

---

### 4.11 `StudioController` / `StudioRespVO` — 给管理端嵌画面

**类干什么：** `GET /api/studio` 返回开关、是否已连接、Studio URL、项目名、run 名。管理端「Agent 运行信息」用 URL 去 iframe `.../tracing`。这不是审查 API。

| 类 / 方法 | 干什么 |
|---|---|
| `StudioRespVO` | 五个字段：`enabled`、`connected`、`url`、`project`、`runName`。 |
| `StudioController.info()` | 读配置 + `StudioManager.isInitialized()`。 |

`connected=false` 只表示后端还没挂上 Hook（例如没重启）。Studio 进程自己可能已经在 3000 端口开着，iframe 仍能打开空的 Traces 页。

---

## 5. AgentScope 代码精读（按主题串一遍）

上面是「按类」。下面把同一段逻辑按主题再串一次，方便对照官方概念。

### 5.1 模型

AgentScope 2.1 不 `new OpenAiChatModel()`，用 `ModelRegistry.resolve("deepseek:" + name, context)`。思考模式 + 双层超时见 4.1。`Model` 是进程级 Bean，**Agent 实例按任务创建**，两者生命周期分开。

Boot 3.3.5 默认 reactor-netty 1.1，AgentScope 要 1.3，否则 `NoClassDefFoundError: Http2ConnectionLiveness`。`pom.xml` 钉了 `reactor-netty 1.3.6`。

### 5.2 工具

三个 `@Tool` 注册进同一个 `Toolkit`。模型看见的是函数名：`read_source` / `save_finding` / `analyze_java_structure`。带 `@ToolParam` 的参数由模型填；`ReviewScope` 由上下文注入。失败返回人话 String。

### 5.3 工作区

`data/workspaces/{userId}/{taskId}/repo` 给 git；`.../agent` 给 Harness，只放 `review.diff`。默认 shell/读文件全部 disable。这是 HarnessAgent 默认能力太强时的正确用法。

### 5.4 父子 Agent

Orchestrator + Specialists：父只 spawn 和汇总，子只审自己的类别并 `save_finding`。`SubagentDeclaration` 是蓝图，`agent_spawn` 才实例化。`SHARED` 工作区，白名单三个工具。

---

## 6. 目录对照

```
com.codereview
├── config
│   ├── AgentScopeConfig.java              模型 + Toolkit Bean
│   └── AgentScopeStudioInitializer.java   Studio 进程级接入
├── agent
│   ├── ReviewAgentFactory.java            HarnessAgent / 子 Agent 声明 / 提示词
│   └── tool
│       ├── SourceReadTool.java            @Tool read_source
│       ├── FindingTool.java               @Tool save_finding
│       └── JavaStructureTool.java         @Tool analyze_java_structure
├── framework.context
│   ├── ReviewScope.java                   注入给工具的作用域 + 路径沙箱
│   ├── LoginUserContext.java              登录用户（MQ 恢复）
│   └── ReviewTaskContext.java             任务 ThreadLocal
├── service.impl
│   ├── ReviewExecutorImpl.java            一次审查：git + RuntimeContext + streamEvents
│   └── ReviewProgressServiceImpl.java     Redis 进度，给 SSE
├── controller
│   └── StudioController.java              给前端嵌 Studio
└── controller.vo
    └── StudioRespVO.java                  Studio 接入信息
```

---

## 7. 建议的阅读顺序

1. `ReviewAgentFactory.build` / `buildSubagent`：先看 builder 每一行和三个提示词。
2. `AgentScopeConfig.deepseekModel`：模型 id、两层超时、`component`。
3. `SourceReadTool.readSource`：`@Tool` / `@ToolParam` / `ReviewScope` 注入。
4. `FindingTool.saveFinding`：模型参数 vs 注入参数、normalize。
5. `ReviewExecutorImpl.runAgent` + `handleEvent`：一次调用怎么驱动。
6. `ReviewScope.resolveInside`：相对路径和绝对路径为什么都要。
7. `isUsableReport` + `assembleReport`：为什么不能信模型正文。
8. `AgentScopeStudioInitializer.run`：系统 Hook 和任务级 Agent。

对照官方文档：

- [HarnessAgent](https://java.agentscope.io/)（workspace / subagent / disable*）
- [Studio 接入](https://java.agentscope.io/v2/zh/integration/ecosystem/studio)
- 本机 Studio：`as_studio` → `http://localhost:3000/tracing`

---

## 8. 从本项目能学到的设计取舍

1. **默认工具先关再开。** Harness 自带 shell 和读文件，对代码审查是事故源。
2. **工作区最小化。** 只给模型看 `review.diff`。
3. **工具做鉴权，不要信模型传的路径。** `resolveInside` 是最后一道闸。
4. **Agent 输出不可靠，业务要兜底。** `isUsableReport` + 落库 finding 拼报告。
5. **超时要改两层。** 模型执行超时和 HTTP 传输超时。
6. **Agent 实例按任务，模型配置按进程。**
7. **Studio 失败不能影响主链路。** 可视化用 Hook，业务用事件流。

读完第 4 节每个类的方法，你就已经覆盖了 AgentScope Java 2.1 在 Spring Boot 里最常用的一条路径：Model → Toolkit → HarnessAgent → Subagent → RuntimeContext → streamEvents → Studio。

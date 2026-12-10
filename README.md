这是一个 **Spring Boot 业务服务 + AgentScope 审查内核** 的组合：

- Spring Boot 负责登录、仓库、Git 凭证、任务表、MQ、SSE。
- AgentScope 负责「读 diff → 派三个专家子 Agent → 落库问题 → 写报告」。
- DeepSeek（`deepseek-v4-flash`，思考模式）是模型。
- AgentScope Studio 是开发期可视化（trace / 工具调用），不是审查业务本身。

一句话：**业务系统决定审哪段代码，AgentScope 决定怎么审。**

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
  

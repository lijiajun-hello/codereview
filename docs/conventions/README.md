# 编码规范

改代码前先读这一页。细则再按下面的索引打开，不要把本目录从头读到尾。

本仓库是单模块代码审查服务：JDK 17、Spring Boot、MyBatis-Plus、MySQL、Redis、RabbitMQ、AgentScope 2.1。包名 `com.codereview`。不要套用别的仓库的模块名、包名、RocketMQ、Nacos、租户上下文。

## 冲突时听谁的

从上到下，上面的覆盖下面的：

1. 用户这次对话里写明的要求。
2. **正在改的那个类已经怎么写**（注入、异常、测试、注释密度）。新代码贴着同目录现有类，不要按一份旧文档把整个类换一种风格。
3. `.cursor/rules` 里 `alwaysApply: true` 的规则：项目边界、可读性、方法注释、MySQL 索引。
4. 本目录。
5. `config/checkstyle/checkstyle.xml` 里**没有被注释掉**的检查。

不要每次通读 `checkstyle.xml`。真正会让检查失败的只有三条：`System.out.println`、`printStackTrace()`、方法体超过 50 行（空行不计）。`FileLength` 不作为失败项。

和可读性冲突时：方法能顺着读完就不要为了 50 行硬拆。用户要求跑 checkstyle 且它因为 `MethodLength` 失败时，再按职责拆开，不要改成策略模式或长 stream。

## 写代码时不要做

- 不要为了压到 50 行或 300 行，把一段业务拆成 `*Kit` / `*Support`，或改成策略模式、长链式 `stream`。
- 不要把业务类里的 `@Resource` 改成构造器注入。`di.md` 是现行要求。
- 不要编造字段名、方法签名、错误码。先在本仓库搜到再写；没有就加到已有的枚举或错误码类里。
- 不要把密钥、数据库密码、Git Token、DeepSeek Key 写进会提交的文件，也不要打进日志。
- 不要在业务类里 `new RestTemplate()`，也不要按模型传入的绝对路径去读磁盘。
- 不要用全局单例 Agent 扛所有用户。每个审查任务 `build()` 一个 `HarnessAgent`，跑完 `close()`。

## 这一页就够用的硬规则

- **可读性**：步骤用 `for` / `if` 和中间变量写清楚。stream 只用于一眼能懂的映射或收集，例如 `map(X::getId).toList()`。
- **注释**：新增或修改的方法都要有 JavaDoc（做什么；有参数写 `@param`，有返回值写 `@return`）。方法里有多步时，校验、分支、组装、落库、回写每步一行中文注释，说明这一步在干什么。一行委托只留 JavaDoc。不要写「赋值」「返回结果」。
- **日志**：`@Slf4j`。禁止 `System.out` 和 `printStackTrace()`。`log.error("msg {}", arg, e)`，异常对象放最后一个参数。
- **注入**：业务类用 `@Resource` 字段注入。注入的 bean 按种类包在 `/*===================================service start=====================================*/` 到 `end` 这种分段里（`mapper` / `service` / `other`）。类里已有对应段时放进那段。
- **索引**：不建唯一索引。不给时间、状态、是否类标记建索引，也不放进组合索引。单表不超过 5 个索引，组合不超过 5 列。细则见 `.cursor/rules/mysql-index.mdc`。
- **线程**：消息消费线程里写入的登录用户上下文，在 `finally` 里清掉。
- **分层**：`DO → Mapper → Service → Controller`。Controller 不直接调 Mapper。
- **用户隔离**：业务查询带当前用户 id。Agent 的 `RuntimeContext.userId` 用这个 id，`sessionId` 用审查任务 id。

## 细则索引

| 要做的事 | 看 |
|---|---|
| 类太长、要不要拆 | [file-size.md](file-size.md) |
| 方法太长、checkstyle 报 50 行 | [method-size.md](method-size.md) |
| 注入怎么写 | [di.md](di.md) |
| 日志、禁止裸 HTTP | [logging.md](logging.md) |
| 测试放哪、用哪套 JUnit | [testing.md](testing.md) |
| 注释长示例 | `.cursor/rules/java-method-javadoc.mdc` |
| 复杂流程不要用 stream | `.cursor/rules/java-readability.mdc` |
| 建索引 | `.cursor/rules/mysql-index.mdc` |

## 命名

| 类型 | 命名 | 位置 |
|---|---|---|
| Controller | `XxxController` | `controller/` |
| 入参出参 | `XxxReqVO`、`XxxRespVO`、`XxxPageReqVO` | `controller/vo/` |
| Service | `XxxService` + `XxxServiceImpl`，第二条业务线用 `XxxHelper` | `service/`、`service/impl/`、`service/helper/` |
| Mapper | `XxxMapper extends BaseMapper<XxxDO>` | `dal/mysql/` |
| DO | `XxxDO` | `dal/dataobject/` |
| Convert | `XxxConvert` | `convert/` |
| MQ | `XxxMessage` / `XxxProducer` / `XxxConsumer` | `mq/` |
| Agent / 工具 | `XxxAgentConfig`、`XxxTool` | `agent/`、`tool/` |

同目录已经有别的名字时，跟现有文件，不要另起一套。

## 分层

- Controller 做入参校验、取当前用户、返回 `ApiResult`。业务在 Service / Helper，查询在 Mapper，字段转换在 Convert。
- `ApiResult` 放在 `framework/web`。成功码用 `0`。错误码集中放，不要在 Service 里散落新的魔法数字。
- Mapper 用 MyBatis-Plus 的 `LambdaQueryWrapper` 能写清的查询，不要再造一份 XML。手写 SQL 放在 Mapper XML 里时，列要带表别名。
- Agent 编排放在 `agent` 和 `service`。工具类只做一件事，并且只读本任务工作区。

## 包名

- 业务与框架都在 `com.codereview` 下面，用子包分开：`controller`、`service`、`dal`、`mq`、`agent`、`tool`、`framework`。
- 不要新建 `com.link_trans` 或其他仓库的包。

## MyBatis 一级缓存

`saveBatch`、`saveOrUpdateBatch` 以及手写的 BATCH SqlSession **不会清掉**当前事务 SqlSession 的一级缓存。

同一事务里如果先查出空列表，再批量插入，再按相同条件查询，第二次可能返回插入前的旧数据。

处理，按这个顺序选：

1. 批量插入之后、再次查询之前调用 `sqlSession.clearCache()`。
2. 直接用内存里刚组装的列表做后续统计，不要再查一遍。

## 数据库与配置

- 建表、改表 SQL 放在 `src/main/resources/sql/`，文件名与表名对应，文件顶部写明执行顺序。
- 索引按 `.cursor/rules/mysql-index.mdc`。不建唯一索引，不给时间、状态、是否类标记建索引。
- 会提交的配置只放在 `application.yml`，里面用环境变量占位，不写真实密码和 Key。
- 本机和服务器上的真实连接写在 `src/main/resources/application-local.yml`。这个文件已在 `.gitignore` 里。模板看 `application-local.yml.example`。
- 分布式锁用 Redis。加锁用 `tryLock`，释放前确认是当前线程持有。

## 消息队列

用的是 RabbitMQ，不是 RocketMQ。

- 消费者监听本项目声明的队列。消费前按任务状态做幂等，已经审查完的直接返回。
- `catch` 里打完 `log.error(..., e)` 必须再抛出，让容器按重试策略再投。不要吞掉。
- 消息体里带用户 id。消费线程写入登录上下文，`finally` 里清掉。
- 事务里发消息要挂到事务提交之后，提交成功再发。

## 模型

- 依赖 `agentscope-extensions-model-openai`。模型 id 用 `deepseek:` 前缀，默认 `deepseek:deepseek-v4-flash`。
- Key 只从 `DEEPSEEK_API_KEY` 或 `application-local.yml` 读取。
- 父 Agent 和子 Agent 用同一模型配置。审查任务打开 thinking。

## 其他

- 只有两处以上要用的工具才放进 `framework`。
- 不改 Lombok、Spring Boot、Java、AgentScope 的版本，除非用户明确要求。
- 不改 `target/` 里的生成物。

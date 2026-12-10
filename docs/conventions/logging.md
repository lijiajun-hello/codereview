# 日志与外部调用规范

checkstyle 会拦住 `System.out.println` 和 `printStackTrace()`。裸 `new RestTemplate()` 是约定，不是这条 checkstyle 在查的。

## 一、日志规范

### 1. 统一使用 SLF4J

```java
// ❌ 不好
System.out.println("审查任务已创建");
e.printStackTrace();

// ✅ 好
@Slf4j
@Service
public class ReviewTaskServiceImpl implements ReviewTaskService {

    /**
     * 创建审查任务并在事务提交后投递队列。
     *
     * @param userId 当前用户 id
     * @param reqVO  分支、关键字和仓库
     * @return 任务 id
     */
    public Long create(Long userId, ReviewCreateReqVO reqVO) {
        log.info("create review task, userId={}, repoId={}", userId, reqVO.getRepoId());
        try {
            // 落库并发送消息
            return doCreate(userId, reqVO);
        } catch (RuntimeException e) {
            log.error("create review task failed, userId={}, repoId={}", userId, reqVO.getRepoId(), e);
            throw e;
        }
    }
}
```

### 2. 占位符而非字符串拼接

```java
// ❌ 不好
log.info("review finished, taskId=" + task.getId());

// ✅ 好
log.info("review finished, taskId={}", task.getId());
```

### 3. 异常必须带堆栈

```java
// ❌ 不好（堆栈丢失）
log.error("review failed: " + e.getMessage());

// ✅ 好（最后一个参数是 Throwable，会打印完整堆栈）
log.error("review failed, taskId={}", taskId, e);
```

### 4. 日志级别

| 级别 | 用途 |
|------|------|
| ERROR | 这条请求或这次消费失败了，需要人看堆栈 |
| WARN | 这次没做成，但流程还能继续（跳过文件、截断 diff、重试） |
| INFO | 关键节点：登录、创建任务、状态变化、MQ 收发、审查开始和结束 |
| DEBUG | 排查用的中间数据。默认不要用 INFO 打每条 diff 或每条 finding |
| TRACE | 比 DEBUG 更细的入参出参。业务代码里基本不用 |

不要把源码、diff、Git Token、API Key、密码打进日志。

业务 `catch` 里要打 `log.error(..., e)`。能抛业务异常就抛业务异常，不要一律 `new RuntimeException(e)`。只有 MQ 消费者必须再抛出，让队列重试。

### 5. MQ 消费者日志

```java
/**
 * 消费审查任务。已完成的任务直接返回。
 *
 * @param message 任务 id 和用户 id
 */
public void onMessage(ReviewTaskMessage message) {
    log.info("receive review task, taskId={}, userId={}", message.getTaskId(), message.getUserId());
    try {
        // 写入当前用户并执行审查
        reviewExecuteService.execute(message);
    } catch (Exception e) {
        log.error("review consume failed, taskId={}", message.getTaskId(), e);
        throw new RuntimeException(e);
    } finally {
        LoginUserContext.clear();
    }
}
```

## 二、外部调用

- DeepSeek 只通过 AgentScope 的模型 id 调用，不在业务类里自己拼 HTTP。
- Git 拉取、列分支、取 diff 收口到一个 Git 组件，Service 不散落命令行字符串。
- 不要 `new RestTemplate()`。要调别的 HTTP 接口时，先有一个可注入的 Client。

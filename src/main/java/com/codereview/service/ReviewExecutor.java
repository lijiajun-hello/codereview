package com.codereview.service;

/**
 * 审查执行器。由 MQ 消费者调用，完成克隆、筛选提交、跑 Agent、落库报告。
 */
public interface ReviewExecutor {

    /**
     * 执行一次审查任务。失败时抛出异常，由消费者重试。
     *
     * @param taskId 任务 id
     */
    void execute(Long taskId);
}

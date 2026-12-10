package com.codereview.framework.context;

/**
 * 当前审查任务的上下文。用 ThreadLocal 保存正在执行的任务 id 和报告 id，
 * 供 Agent 工具落库时读取。只在 MQ 消费线程内写入，用完必须清理。
 */
public final class ReviewTaskContext {

    /** 任务 id 的 ThreadLocal */
    private static final ThreadLocal<Long> TASK_ID = new ThreadLocal<>();

    /** 报告 id 的 ThreadLocal */
    private static final ThreadLocal<Long> REPORT_ID = new ThreadLocal<>();

    /**
     * 私有构造，禁止实例化。
     */
    private ReviewTaskContext() {
    }

    /**
     * 写入当前任务和报告 id。
     *
     * @param taskId   任务 id
     * @param reportId 报告 id
     */
    public static void set(Long taskId, Long reportId) {
        TASK_ID.set(taskId);
        REPORT_ID.set(reportId);
    }

    /**
     * 读取当前任务 id。
     *
     * @return 任务 id，未写入时为 null
     */
    public static Long getTaskId() {
        return TASK_ID.get();
    }

    /**
     * 读取当前报告 id。
     *
     * @return 报告 id，未写入时为 null
     */
    public static Long getReportId() {
        return REPORT_ID.get();
    }

    /**
     * 清理上下文。在 finally 里调用。
     */
    public static void clear() {
        TASK_ID.remove();
        REPORT_ID.remove();
    }
}

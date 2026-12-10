package com.codereview.service;

/**
 * 审查进度服务。把执行过程写进 Redis，供 SSE 接口推送给前端。
 */
public interface ReviewProgressService {

    /**
     * 追加一条进度。
     *
     * @param taskId  任务 id
     * @param message 进度说明
     */
    void append(Long taskId, String message);

    /**
     * 读取已有进度。
     *
     * @param taskId 任务 id
     * @return 进度列表，按时间正序
     */
    java.util.List<String> list(Long taskId);

    /**
     * 标记任务进度结束。
     *
     * @param taskId 任务 id
     */
    void markDone(Long taskId);

    /**
     * 判断进度是否已结束。
     *
     * @param taskId 任务 id
     * @return 已结束返回 true
     */
    boolean isDone(Long taskId);
}

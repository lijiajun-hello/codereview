package com.codereview.mq.message;

import java.io.Serializable;

/**
 * 审查任务消息体。只带任务 id，用户信息通过消息头传递。
 */
public class ReviewTaskMessage implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 任务 id */
    private Long taskId;

    /**
     * 读取任务 id。
     *
     * @return 任务 id
     */
    public Long getTaskId() {
        return taskId;
    }

    /**
     * 写入任务 id。
     *
     * @param taskId 任务 id
     */
    public void setTaskId(Long taskId) {
        this.taskId = taskId;
    }
}

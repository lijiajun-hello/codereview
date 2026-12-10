package com.codereview.enums;

/**
 * 审查任务状态常量。与 {@code cr_review_task.status} 字段对应，
 * 业务代码统一引用这里的常量，避免散落魔法数字。
 */
public final class ReviewStatus {

    /** 待处理 */
    public static final int PENDING = 0;

    /** 审查中 */
    public static final int RUNNING = 1;

    /** 成功 */
    public static final int SUCCESS = 2;

    /** 失败 */
    public static final int FAILED = 3;

    /** 已取消 */
    public static final int CANCELLED = 4;

    /**
     * 私有构造，禁止实例化。
     */
    private ReviewStatus() {
    }
}

package com.codereview.controller.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审查任务响应。
 */
@Data
public class ReviewTaskRespVO {

    /** 任务 id */
    private Long id;

    /** 仓库 id */
    private Long repoId;

    /** 仓库名 */
    private String repoName;

    /** 目标分支 */
    private String branch;

    /** 基线分支 */
    private String baseBranch;

    /** 提交筛选关键字 */
    private String keyword;

    /** 命中的提交 SHA，逗号分隔 */
    private String commitShas;

    /** 状态：0 待处理，1 审查中，2 成功，3 失败，4 已取消 */
    private Integer status;

    /** 失败原因 */
    private String errorMsg;

    /** 创建时间 */
    private LocalDateTime createTime;
}

package com.codereview.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 审查任务表 DO。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cr_review_task")
public class ReviewTaskDO extends AuditBaseDO {

    /** 仓库 id */
    private Long repoId;

    /** 目标分支 */
    private String branch;

    /** 基线分支 */
    private String baseBranch;

    /** 提交筛选关键字 */
    private String keyword;

    /** 命中的 commit SHA，逗号分隔 */
    private String commitShas;

    /** 状态：0 待处理，1 审查中，2 成功，3 失败，4 已取消 */
    private Integer status;

    /** 失败原因 */
    private String errorMsg;
}

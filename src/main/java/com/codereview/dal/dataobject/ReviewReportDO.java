package com.codereview.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 审查报告表 DO。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cr_review_report")
public class ReviewReportDO extends AuditBaseDO {

    /** 任务 id */
    private Long taskId;

    /** 总体评分 */
    private Integer score;

    /** 摘要 */
    private String summary;

    /** Markdown 报告正文 */
    private String content;
}

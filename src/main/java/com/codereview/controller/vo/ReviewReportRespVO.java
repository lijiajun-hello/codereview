package com.codereview.controller.vo;

import lombok.Data;

/**
 * 审查报告响应。
 */
@Data
public class ReviewReportRespVO {

    /** 报告 id */
    private Long id;

    /** 任务 id */
    private Long taskId;

    /** 总体评分 */
    private Integer score;

    /** 摘要 */
    private String summary;

    /** Markdown 报告正文 */
    private String content;
}

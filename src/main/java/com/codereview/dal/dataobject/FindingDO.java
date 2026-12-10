package com.codereview.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 审查问题表 DO。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cr_finding")
public class FindingDO extends AuditBaseDO {

    /** 报告 id */
    private Long reportId;

    /** 任务 id */
    private Long taskId;

    /** 引入该问题的提交 SHA */
    private String commitSha;

    /** 提交说明 */
    private String commitMsg;

    /** 文件路径 */
    private String filePath;

    /** 行号 */
    private Integer lineNumber;

    /** 严重级别：CRITICAL/MAJOR/MINOR/INFO */
    private String severity;

    /** 类别：SECURITY/QUALITY/PERFORMANCE */
    private String category;

    /** 问题标题 */
    private String title;

    /** 问题说明 */
    private String description;

    /** 修复建议 */
    private String suggestion;
}

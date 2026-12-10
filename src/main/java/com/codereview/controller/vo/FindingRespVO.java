package com.codereview.controller.vo;

import lombok.Data;

/**
 * 审查问题响应。
 */
@Data
public class FindingRespVO {

    /** 问题 id */
    private Long id;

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

package com.codereview.controller.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 仓库响应。不回传凭证明文。
 */
@Data
public class RepositoryRespVO {

    /** 仓库 id */
    private Long id;

    /** 仓库名 */
    private String name;

    /** 仓库地址 */
    private String url;

    /** 默认分支 */
    private String defaultBranch;

    /** 基线分支 */
    private String baseBranch;

    /** 状态：1 正常，0 停用 */
    private Integer status;

    /** 创建时间 */
    private LocalDateTime createTime;
}

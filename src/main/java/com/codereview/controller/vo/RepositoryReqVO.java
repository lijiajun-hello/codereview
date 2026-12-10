package com.codereview.controller.vo;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 仓库登记 / 更新入参。
 */
@Data
public class RepositoryReqVO {

    /** 仓库名 */
    @NotBlank(message = "仓库名不能为空")
    private String name;

    /** HTTPS 或 SSH 地址 */
    @NotBlank(message = "仓库地址不能为空")
    private String url;

    /** 默认分支 */
    private String defaultBranch;

    /** 基线分支 */
    private String baseBranch;

    /** 仓库级凭证覆盖。一般留空，改用当前用户在 /api/git-credentials 绑定的令牌 */
    private String credential;
}

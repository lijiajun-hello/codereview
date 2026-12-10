package com.codereview.controller.vo;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 保存当前用户 Git 凭证入参。
 */
@Data
public class GitCredentialReqVO {

    /** 云效登录名，例如 aliyun2829812118 */
    @NotBlank(message = "Git 用户名不能为空")
    private String gitUsername;

    /** 个人访问令牌。更新时留空表示不改令牌 */
    private String credential;
}

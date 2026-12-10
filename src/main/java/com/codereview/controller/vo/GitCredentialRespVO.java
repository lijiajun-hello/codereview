package com.codereview.controller.vo;

import lombok.Data;

/**
 * 当前用户 Git 凭证响应。不回传令牌明文。
 */
@Data
public class GitCredentialRespVO {

    /** 云效登录名 */
    private String gitUsername;

    /** 是否已绑定令牌 */
    private Boolean bound;
}

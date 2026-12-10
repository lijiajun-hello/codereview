package com.codereview.controller.vo;

import lombok.Data;

/**
 * 登录响应。
 */
@Data
public class LoginRespVO {

    /** token */
    private String token;

    /** 用户 id */
    private Long userId;

    /** 登录名 */
    private String username;

    /** 显示名 */
    private String nickname;
}

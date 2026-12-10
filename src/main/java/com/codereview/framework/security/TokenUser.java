package com.codereview.framework.security;

/**
 * 从 JWT 解析出的用户身份。
 *
 * @param userId   用户 id
 * @param username 登录名
 * @param nickname 显示名，可为空
 */
public record TokenUser(Long userId, String username, String nickname) {
}

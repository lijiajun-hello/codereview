package com.codereview.framework.security;

import com.codereview.framework.context.LoginUserContext;
import com.codereview.framework.exception.BizException;
import com.codereview.framework.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.annotation.Resource;

/**
 * 认证拦截器。从 Authorization 头解析 token，把用户写进登录上下文。
 */
@Slf4j
@Component
public class AuthInterceptor implements HandlerInterceptor {

    /** 认证头名称 */
    private static final String AUTHORIZATION_HEADER = "Authorization";

    /** Bearer 前缀 */
    private static final String BEARER_PREFIX = "Bearer ";

    /*===================================other start=====================================*/

    @Resource
    private JwtUtil jwtUtil;

    /*===================================other end=====================================*/

    /** 管理员登录名，与首次初始化账号一致 */
    @Value("${codereview.admin.username:admin}")
    private String adminUsername;

    /**
     * 请求前解析 token 并写入用户上下文。
     *
     * @param request  请求
     * @param response 响应
     * @param handler  处理器
     * @return 放行为 true，认证失败抛异常
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String token = resolveToken(request);
        if (token == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        try {
            TokenUser user = jwtUtil.parseToken(token);
            boolean admin = user.username() != null && user.username().equals(adminUsername);
            LoginUserContext.set(user.userId(), user.username(), user.nickname(), admin);
            return true;
        } catch (Exception e) {
            log.warn("invalid token", e);
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
    }

    /**
     * 请求完成后清理用户上下文。
     *
     * @param request  请求
     * @param response 响应
     * @param handler  处理器
     * @param ex       异常，可为空
     */
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        LoginUserContext.clear();
    }

    /**
     * 从请求头或 query 参数提取 token。SSE 无法自定义头，允许用 token 参数。
     *
     * @param request 请求
     * @return token，没有时为 null
     */
    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader(AUTHORIZATION_HEADER);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            if (!token.isEmpty()) {
                return token;
            }
        }
        String queryToken = request.getParameter("token");
        if (queryToken == null || queryToken.isBlank()) {
            return null;
        }
        return queryToken.trim();
    }
}

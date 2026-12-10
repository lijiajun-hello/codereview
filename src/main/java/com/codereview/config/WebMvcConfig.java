package com.codereview.config;

import com.codereview.framework.security.AuthInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import jakarta.annotation.Resource;

/**
 * Web MVC 配置：注册认证拦截器，登录和健康检查放行。
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    /*===================================other start=====================================*/

    @Resource
    private AuthInterceptor authInterceptor;

    /*===================================other end=====================================*/

    /**
     * 注册拦截器。登录、健康检查、错误页放行，其余都需要登录态。
     *
     * @param registry 拦截器注册表
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/login", "/api/health");
    }
}

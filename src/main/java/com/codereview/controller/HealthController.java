package com.codereview.controller;

import com.codereview.framework.web.ApiResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * 健康检查接口，用于部署后确认服务与依赖状态。
 */
@RestController
@RequestMapping("/api/health")
public class HealthController {

    /**
     * 返回服务存活信息。
     *
     * @return 服务名和当前时间
     */
    @GetMapping
    public ApiResult<Map<String, Object>> health() {
        Map<String, Object> body = new HashMap<>();
        body.put("service", "code-review");
        body.put("status", "up");
        body.put("time", System.currentTimeMillis());
        return ApiResult.success(body);
    }
}

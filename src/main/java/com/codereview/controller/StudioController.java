package com.codereview.controller;

import com.codereview.controller.vo.StudioRespVO;
import com.codereview.framework.web.ApiResult;
import io.agentscope.core.studio.StudioManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AgentScope Studio 接入信息。管理端用它嵌运行画面。
 */
@RestController
@RequestMapping("/api/studio")
public class StudioController {

    /** 是否开启 Studio */
    @Value("${agentscope.studio.enabled:true}")
    private boolean enabled;

    /** Studio 地址 */
    @Value("${agentscope.studio.url:http://localhost:3000}")
    private String url;

    /** Studio 项目名 */
    @Value("${agentscope.studio.project:code-review}")
    private String project;

    /** 本次运行名 */
    @Value("${agentscope.studio.run-name:code-review}")
    private String runName;

    /**
     * 返回 Studio 开关、连接状态和地址。
     *
     * @return Studio 接入信息
     */
    @GetMapping
    public ApiResult<StudioRespVO> info() {
        StudioRespVO vo = new StudioRespVO();
        vo.setEnabled(enabled);
        vo.setConnected(StudioManager.isInitialized());
        vo.setUrl(url);
        vo.setProject(project);
        vo.setRunName(runName);
        return ApiResult.success(vo);
    }
}

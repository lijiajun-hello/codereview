package com.codereview.config;

import io.agentscope.core.studio.StudioManager;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 应用就绪后接入 AgentScope Studio。默认先拉起本机 as_studio，再连上并挂系统 Hook。
 * Studio 没装或没起来时只打警告，审查照常跑。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "agentscope.studio.enabled", havingValue = "true")
public class AgentScopeStudioInitializer
        implements ApplicationListener<ApplicationReadyEvent>, DisposableBean {

    /** Studio 客户端连不上时最多等这么久，避免把整个应用卡住 */
    private static final Duration INIT_TIMEOUT = Duration.ofSeconds(10);

    /*===================================other start=====================================*/

    @Resource
    private AgentScopeStudioProcess studioProcess;

    /*===================================other end=====================================*/

    /** Studio 地址，例如 http://localhost:3000 */
    @Value("${agentscope.studio.url:http://localhost:3000}")
    private String studioUrl;

    /** Studio 里的项目名 */
    @Value("${agentscope.studio.project:code-review}")
    private String project;

    /** 本次运行在 Studio 里显示的 run 名 */
    @Value("${agentscope.studio.run-name:code-review}")
    private String runName;

    /** 为 true 时应用就绪后自动拉起 as_studio */
    @Value("${agentscope.studio.auto-start:true}")
    private boolean autoStart;

    /**
     * Web 已经对外服务之后再启动并连接 Studio，避免阻塞其它启动步骤。
     *
     * @param event 应用就绪事件
     */
    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        if (autoStart) {
            // 本机没有 Studio 就拉起 as_studio，已经在听则复用
            studioProcess.ensureRunning();
        }
        connectStudio();
    }

    /**
     * 应用关闭时先断客户端，再停掉本进程拉起的 Studio。
     */
    @Override
    public void destroy() {
        shutdownQuietly();
        studioProcess.stop();
    }

    /**
     * 连接 Studio 并注册消息 Hook。失败只记日志。
     */
    private void connectStudio() {
        log.info("connecting AgentScope Studio, url={}, project={}", studioUrl, project);
        try {
            // 建立 HTTP/WebSocket，并把 StudioMessageHook 注册成系统 Hook
            StudioManager.init()
                    .studioUrl(studioUrl)
                    .project(project)
                    .runName(runName)
                    .initialize()
                    .block(INIT_TIMEOUT);
            log.info("AgentScope Studio connected, url={}, project={}", studioUrl, project);
        } catch (Exception e) {
            log.warn("AgentScope Studio unavailable, review continues without Studio, url={}",
                    studioUrl, e);
            shutdownQuietly();
        }
    }

    /**
     * 关闭 Studio 客户端。未初始化或关闭失败都不影响进程退出。
     */
    private void shutdownQuietly() {
        if (!StudioManager.isInitialized()) {
            return;
        }
        try {
            StudioManager.shutdown();
        } catch (Exception e) {
            log.warn("AgentScope Studio shutdown failed", e);
        }
    }
}

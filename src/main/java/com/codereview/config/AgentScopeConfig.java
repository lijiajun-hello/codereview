package com.codereview.config;

import com.codereview.agent.tool.FindingTool;
import com.codereview.agent.tool.JavaStructureTool;
import com.codereview.agent.tool.SourceReadTool;
import io.agentscope.core.model.ExecutionConfig;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ModelCreationContext;
import io.agentscope.core.model.ModelRegistry;
import io.agentscope.core.model.transport.HttpTransport;
import io.agentscope.core.model.transport.HttpTransportConfig;
import io.agentscope.core.model.transport.ReactorNettyHttpTransport;
import io.agentscope.core.tool.Toolkit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * AgentScope 2.1 基础设施配置。构建 DeepSeek 模型和工具集，供审查执行时组装 HarnessAgent。
 */
@Configuration
public class AgentScopeConfig {

    /**
     * 构建 DeepSeek 模型。key 从配置读取，思考模式开启，并拉长单次请求超时。
     *
     * @param apiKey    DeepSeek API Key
     * @param modelName 模型名
     * @param timeout   单次模型请求超时，思考模式默认 5 分钟不够
     * @return 模型实例
     */
    @Bean
    public Model deepseekModel(@Value("${deepseek.api-key:}") String apiKey,
                               @Value("${deepseek.model-name:deepseek-v4-flash}") String modelName,
                               @Value("${deepseek.timeout:15m}") Duration timeout) {
        // 覆盖 AgentScope 默认 PT5M，否则思考模式会报 Model request timeout
        GenerateOptions options = GenerateOptions.builder()
                .executionConfig(ExecutionConfig.mergeConfigs(
                        ExecutionConfig.builder().timeout(timeout).build(),
                        ExecutionConfig.MODEL_DEFAULTS))
                .build();
        // HTTP 读超时必须不短于上面的执行超时，否则会先被传输层掐断
        HttpTransport transport = new ReactorNettyHttpTransport(HttpTransportConfig.builder()
                .responseTimeout(timeout)
                .readTimeout(timeout)
                .streamIdleTimeout(timeout)
                .build());
        return ModelRegistry.resolve("deepseek:" + modelName,
                ModelCreationContext.builder()
                        .apiKey(apiKey)
                        .enableThinking(true)
                        .component(GenerateOptions.class, options)
                        .component(HttpTransport.class, transport)
                        .build());
    }

    /**
     * 构建审查工具集。把落库、读源码、结构分析三个工具注册进同一个 Toolkit。
     *
     * @param findingTool       问题落库工具
     * @param sourceReadTool    源码读取工具
     * @param javaStructureTool 结构分析工具
     * @return 工具集
     */
    @Bean
    public Toolkit reviewToolkit(FindingTool findingTool,
                                 SourceReadTool sourceReadTool,
                                 JavaStructureTool javaStructureTool) {
        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(findingTool);
        toolkit.registerTool(sourceReadTool);
        toolkit.registerTool(javaStructureTool);
        return toolkit;
    }
}

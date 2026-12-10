package com.codereview.agent;

import io.agentscope.core.model.Model;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.subagent.SubagentDeclaration;
import io.agentscope.harness.agent.subagent.WorkspaceMode;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.List;

/**
 * 审查 Agent 工厂。按任务工作区组装 HarnessAgent：父 Agent 负责编排，
 * 三个子 Agent（安全 / 质量 / 性能）共享工作区，各自审查并把问题落库。
 * Studio 由 {@code AgentScopeStudioInitializer} 在启动时接入，系统 Hook 会自动挂到本 Agent。
 */
@Component
public class ReviewAgentFactory {

    /** 父 Agent 编排提示词 */
    private static final String ORCHESTRATOR_PROMPT = """
            你是资深代码审查编排者。工作区里只有 review.diff，那是关键字命中提交的变更。
            硬性规则：
            - 禁止 execute / shell / PowerShell，禁止列目录、禁止自己逐文件审查。
            - 只允许用 read_source 读 review.diff，路径就传 review.diff。
            - 读完后立刻用 agent_spawn 派出三个子 Agent，不要自己写审查意见。
            流程：
            1. read_source(file_path=review.diff)
            2. agent_spawn：security-reviewer、quality-reviewer、performance-reviewer，
               任务说明写「请审查工作区 review.diff」。
            3. 三个子 Agent 都返回后，必须输出完整 Markdown 报告。
            即使某个子 Agent 超时、partial 或你自己步数不够，也必须按已有结论写完整报告，
            禁止输出「尚未闭环」「最终报告未产出」「迭代上限」这类过程状态。
            报告格式：
            # 代码审查报告
            ## 总体结论
            ## 安全问题
            ## 质量问题
            ## 性能问题
            ## 修复建议优先级
            只报告与本次 diff 相关的问题，引用文件路径和行号。
            """;

    /** 安全审查子 Agent 提示词 */
    private static final String SECURITY_PROMPT = """
            你是安全审查专家。审查工作区 review.diff 中的代码变更，重点排查：
            SQL 注入、XSS、命令注入、越权、认证绕过、敏感信息泄露、硬编码密钥、
            不安全加密算法、路径穿越、SSRF、反序列化漏洞。
            流程：
            1. 用 read_source 读取 review.diff，路径传 review.diff。
            2. 每发现一个问题，调用 save_finding 保存，category 固定为 SECURITY，
               severity 取 CRITICAL/MAJOR/MINOR/INFO，并给出具体修复建议。
            3. 结束后返回你发现的所有问题摘要（文件、行号、级别、一句话描述）。
            没有问题时返回"未发现安全问题"。
            """;

    /** 质量审查子 Agent 提示词 */
    private static final String QUALITY_PROMPT = """
            你是代码质量审查专家。审查工作区 review.diff 中的代码变更，重点排查：
            命名不规范、重复代码、过长方法、复杂度过高、缺少边界处理、异常吞掉、
            空指针风险、资源未释放、日志缺失、魔法数字、不合理的耦合。
            流程：
            1. 用 read_source 读取 review.diff，路径传 review.diff。
            2. 每发现一个问题，调用 save_finding 保存，category 固定为 QUALITY，
               severity 取 CRITICAL/MAJOR/MINOR/INFO，并给出具体修复建议。
            3. 结束后返回你发现的所有问题摘要（文件、行号、级别、一句话描述）。
            没有问题时返回"未发现质量问题"。
            """;

    /** 性能审查子 Agent 提示词 */
    private static final String PERFORMANCE_PROMPT = """
            你是性能审查专家。审查工作区 review.diff 中的代码变更，重点排查：
            循环内的数据库查询、N+1 查询、不必要的对象创建、大对象拷贝、锁粒度过大、
            阻塞调用、缓存缺失、字符串频繁拼接、集合使用不当。
            流程：
            1. 用 read_source 读取 review.diff，路径传 review.diff。
            2. 每发现一个问题，调用 save_finding 保存，category 固定为 PERFORMANCE，
               severity 取 CRITICAL/MAJOR/MINOR/INFO，并给出具体修复建议。
            3. 结束后返回你发现的所有问题摘要（文件、行号、级别、一句话描述）。
            没有问题时返回"未发现性能问题"。
            """;

    /*===================================other start=====================================*/

    @Resource
    private Model deepseekModel;

    @Resource
    private Toolkit reviewToolkit;

    /*===================================other end=====================================*/

    /**
     * 为指定工作区组装一个 HarnessAgent。调用方需在使用后 close()。
     *
     * @param workspace 任务工作区目录
     * @return 组装好的 Agent
     */
    public HarnessAgent build(Path workspace) {
        return HarnessAgent.builder()
                .name("code-reviewer") // 父 Agent 显示名
                .agentId("code-reviewer") // 父 Agent 稳定 id，日志和事件用
                .sysPrompt(ORCHESTRATOR_PROMPT) // 编排提示词：读 diff、派三个子 Agent、汇总报告
                .model(deepseekModel) // DeepSeek 模型
                .toolkit(reviewToolkit) // 注册 read_source / save_finding / analyze_java_structure
                .workspace(workspace) // 本任务工作区，只放 review.diff
                .subagent(buildSubagent("security-reviewer", "代码安全审查专家", SECURITY_PROMPT)) // 安全审查子 Agent
                .subagent(buildSubagent("quality-reviewer", "代码质量审查专家", QUALITY_PROMPT)) // 质量审查子 Agent
                .subagent(buildSubagent("performance-reviewer", "代码性能审查专家", PERFORMANCE_PROMPT)) // 性能审查子 Agent
                .disableShellTool() // 禁止 execute / PowerShell，避免翻仓库耗尽步数
                .disableFilesystemTools() // 禁止默认读文件工具，只走 read_source
                .disableWebTools() // 禁止联网
                .disableDynamicSubagents() // 禁止运行时再生成新的子 Agent
                .disableMemoryTools() // 禁止记忆工具
                .maxIters(30) // 父 Agent 最多 30 轮
                .build(); // 组装完成，调用方用完必须 close()
    }

    /**
     * 构建一个共享父工作区的子 Agent 声明。
     *
     * @param name        子 Agent 名
     * @param description 子 Agent 描述
     * @param prompt      子 Agent 系统提示词
     * @return 子 Agent 声明
     */
    private SubagentDeclaration buildSubagent(String name, String description, String prompt) {
        return SubagentDeclaration.builder()
                .name(name) // 子 Agent 名，父 Agent spawn 时用这个名字
                .description(description) // 子 Agent 职责说明，给父 Agent 选人用
                .inlineAgentsBody(prompt) // 子 Agent 系统提示词
                .workspaceMode(WorkspaceMode.SHARED) // 和工作区与父 Agent 共用，直接读 review.diff
                .tools(List.of("read_source", "save_finding", "analyze_java_structure")) // 只开放审查用的三个工具
                .steps(20) // 子 Agent 最多 20 轮
                .build(); // 声明组装完成，由 HarnessAgent 在 spawn 时真正创建
    }
}

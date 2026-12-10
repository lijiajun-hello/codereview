package com.codereview.agent.tool;

import com.codereview.dal.dataobject.FindingDO;
import com.codereview.dal.mysql.FindingMapper;
import com.codereview.framework.context.ReviewScope;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

/**
 * 审查问题落库工具。Agent 每发现一个代码问题就调用一次，把问题写入 {@code cr_finding} 表。
 * 任务 id、报告 id 从 RuntimeContext 注入的 ReviewScope 读取。
 */
@Slf4j
@Component
public class FindingTool {

    /** 合法的严重级别 */
    private static final Set<String> SEVERITIES = Set.of("CRITICAL", "MAJOR", "MINOR", "INFO");

    /** 合法的类别 */
    private static final Set<String> CATEGORIES = Set.of("SECURITY", "QUALITY", "PERFORMANCE");

    /*===================================mapper start=====================================*/

    @Resource
    private FindingMapper findingMapper;

    /*===================================mapper end=====================================*/

    /**
     * 保存一条代码问题。
     *
     * @param filePath    文件路径
     * @param lineNumber  行号
     * @param severity    严重级别
     * @param category    类别
     * @param title       问题标题
     * @param description 问题说明
     * @param suggestion  修复建议
     * @param scope       当前审查作用域，由框架注入
     * @return 保存结果提示
     */
    @Tool(name = "save_finding",
            description = "保存一条代码审查发现的问题到数据库。发现问题后必须调用，"
                    + "severity 取 CRITICAL/MAJOR/MINOR/INFO，category 取 SECURITY/QUALITY/PERFORMANCE。")
    public String saveFinding(
            @ToolParam(name = "file_path", description = "问题所在文件路径") String filePath,
            @ToolParam(name = "line_number", description = "问题所在行号，可为空") Integer lineNumber,
            @ToolParam(name = "severity", description = "严重级别") String severity,
            @ToolParam(name = "category", description = "问题类别") String category,
            @ToolParam(name = "title", description = "问题标题，一句话") String title,
            @ToolParam(name = "description", description = "问题详细说明") String description,
            @ToolParam(name = "suggestion", description = "修复建议") String suggestion,
            ReviewScope scope) {

        if (scope == null || scope.getTaskId() == null || scope.getReportId() == null) {
            return "当前不在审查任务上下文中，无法保存问题。";
        }

        FindingDO finding = new FindingDO();
        finding.setTaskId(scope.getTaskId());
        finding.setReportId(scope.getReportId());
        finding.setFilePath(filePath);
        finding.setLineNumber(lineNumber);
        finding.setSeverity(normalizeSeverity(severity));
        finding.setCategory(normalizeCategory(category));
        finding.setTitle(title);
        finding.setDescription(description);
        finding.setSuggestion(suggestion);
        finding.setCreatorId(scope.getUserId());
        finding.setCreatorName(scope.getUserName());
        finding.setUpdaterId(scope.getUserId());
        finding.setUpdaterName(scope.getUserName());

        findingMapper.insert(finding);
        log.info("save finding, taskId={}, reportId={}, severity={}, title={}",
                scope.getTaskId(), scope.getReportId(), finding.getSeverity(), title);
        return "已保存问题：" + title;
    }

    /**
     * 把严重级别规范化为合法枚举，非法值回落为 MINOR。
     *
     * @param severity 原始级别
     * @return 规范化后的级别
     */
    private String normalizeSeverity(String severity) {
        if (severity == null) {
            return "MINOR";
        }
        String normalized = severity.trim().toUpperCase(Locale.ROOT);
        return SEVERITIES.contains(normalized) ? normalized : "MINOR";
    }

    /**
     * 把类别规范化为合法枚举，非法值回落为 QUALITY。
     *
     * @param category 原始类别
     * @return 规范化后的类别
     */
    private String normalizeCategory(String category) {
        if (category == null) {
            return "QUALITY";
        }
        String normalized = category.trim().toUpperCase(Locale.ROOT);
        return CATEGORIES.contains(normalized) ? normalized : "QUALITY";
    }
}

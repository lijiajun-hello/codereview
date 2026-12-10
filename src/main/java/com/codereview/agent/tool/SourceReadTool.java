package com.codereview.agent.tool;

import com.codereview.framework.context.ReviewScope;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 审查工作区源码读取工具。只允许读当前任务工作区内的文件。
 */
@Component
public class SourceReadTool {

    /** 单次读取字符上限，与 review.diff 截断上限对齐，一次读完 */
    private static final int MAX_CHARS = 50000;

    /**
     * 读取当前任务工作区内的文件内容。
     *
     * @param filePath 相对工作区的文件路径
     * @param scope    当前审查作用域，由框架注入
     * @return 文件内容，失败时返回错误提示
     */
    @Tool(name = "read_source",
            description = "读取当前审查工作区里的文件内容。filePath 是相对工作区的路径，"
                    + "例如 review.diff 或某个源文件。",
            readOnly = true,
            concurrencySafe = true)
    public String readSource(
            @ToolParam(name = "file_path", description = "工作区内路径，优先传 review.diff") String filePath,
            ReviewScope scope) {
        if (scope == null || scope.getWorkspace() == null) {
            return "当前不在审查任务上下文中，无法读取文件。";
        }

        Path target = scope.resolveInside(filePath);
        if (target == null) {
            return "非法的文件路径：" + filePath;
        }
        if (!Files.isRegularFile(target)) {
            return "文件不存在：" + filePath;
        }

        try {
            String content = Files.readString(target, StandardCharsets.UTF_8);
            if (content.length() > MAX_CHARS) {
                return content.substring(0, MAX_CHARS) + "\n...（内容过长已截断）";
            }
            return content;
        } catch (IOException e) {
            return "读取文件失败：" + filePath;
        }
    }
}

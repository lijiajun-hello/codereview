package com.codereview.agent.tool;

import com.codereview.framework.context.ReviewScope;
import com.github.javaparser.StaticJavaParser;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Java 代码结构分析工具。解析工作区里的 Java 源文件，返回类名与方法签名，
 * 帮助 Agent 快速理解代码结构。
 */
@Component
public class JavaStructureTool {

    /**
     * 分析 Java 文件结构。
     *
     * @param filePath 相对工作区的 Java 文件路径
     * @param scope    当前审查作用域，由框架注入
     * @return 类与方法签名列表
     */
    @Tool(name = "analyze_java_structure",
            description = "解析工作区里的 Java 源文件，返回类名和方法签名列表，帮助理解代码结构。",
            readOnly = true,
            concurrencySafe = true)
    public String analyzeStructure(
            @ToolParam(name = "file_path", description = "相对工作区的 Java 文件路径") String filePath,
            ReviewScope scope) {
        if (scope == null || scope.getWorkspace() == null) {
            return "当前不在审查任务上下文中。";
        }

        Path target = scope.resolveInside(filePath);
        if (target == null || !Files.isRegularFile(target)) {
            return "文件不存在或路径非法：" + filePath;
        }

        try {
            String content = Files.readString(target, StandardCharsets.UTF_8);
            return parseStructure(content, filePath);
        } catch (Exception e) {
            return "解析失败：" + e.getMessage();
        }
    }

    /**
     * 解析 Java 源码，输出类与方法签名。
     *
     * @param content  源码内容
     * @param filePath 文件路径
     * @return 结构描述文本
     */
    private String parseStructure(String content, String filePath) {
        CompilationUnit unit;
        try {
            unit = StaticJavaParser.parse(content);
        } catch (Exception e) {
            return "不是可解析的 Java 源码：" + filePath;
        }

        StringBuilder builder = new StringBuilder();
        builder.append("文件：").append(filePath).append("\n");

        List<ClassOrInterfaceDeclaration> classes = unit.findAll(ClassOrInterfaceDeclaration.class);
        for (ClassOrInterfaceDeclaration clazz : classes) {
            builder.append("类：").append(clazz.getNameAsString()).append("\n");
            for (MethodDeclaration method : clazz.getMethods()) {
                builder.append("  方法：").append(method.getNameAsString())
                        .append(" -> ").append(method.getType().asString())
                        .append("\n");
            }
        }
        if (classes.isEmpty()) {
            builder.append("未发现类定义。\n");
        }
        return builder.toString();
    }
}

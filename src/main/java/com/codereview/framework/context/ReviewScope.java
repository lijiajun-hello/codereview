package com.codereview.framework.context;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 一次审查执行的作用域。放进 Agent 的 RuntimeContext，工具在任意线程都能读到。
 */
public class ReviewScope {

    /** 任务 id */
    private final Long taskId;

    /** 报告 id */
    private final Long reportId;

    /** 用户 id */
    private final Long userId;

    /** 用户显示名 */
    private final String userName;

    /** 任务工作区 */
    private final Path workspace;

    /**
     * 构造审查作用域。
     *
     * @param taskId    任务 id
     * @param reportId  报告 id
     * @param userId    用户 id
     * @param userName  用户显示名
     * @param workspace 任务工作区
     */
    public ReviewScope(Long taskId, Long reportId, Long userId, String userName, Path workspace) {
        this.taskId = taskId;
        this.reportId = reportId;
        this.userId = userId;
        this.userName = userName;
        this.workspace = workspace;
    }

    /**
     * 读取任务 id。
     *
     * @return 任务 id
     */
    public Long getTaskId() {
        return taskId;
    }

    /**
     * 读取报告 id。
     *
     * @return 报告 id
     */
    public Long getReportId() {
        return reportId;
    }

    /**
     * 读取用户 id。
     *
     * @return 用户 id
     */
    public Long getUserId() {
        return userId;
    }

    /**
     * 读取用户显示名。
     *
     * @return 用户显示名
     */
    public String getUserName() {
        return userName;
    }

    /**
     * 读取任务工作区。
     *
     * @return 工作区路径
     */
    public Path getWorkspace() {
        return workspace;
    }

    /**
     * 把文件路径解析到本任务工作区内。相对路径、工作区内的绝对路径都可以；越界返回 null。
     *
     * @param filePath Agent 传入的路径
     * @return 工作区内的绝对路径，非法时返回 null
     */
    public Path resolveInside(String filePath) {
        if (workspace == null || filePath == null || filePath.isBlank()) {
            return null;
        }
        Path absRoot = workspace.toAbsolutePath().normalize();
        Path raw = Paths.get(filePath.trim());
        Path resolved;
        if (raw.isAbsolute()) {
            // 模型常把沙箱里看到的绝对路径原样传回来，只要还在工作区内就允许
            resolved = raw.normalize().toAbsolutePath();
        } else {
            // 相对路径不允许带 ..，避免跳出工作区
            if (filePath.contains("..")) {
                return null;
            }
            resolved = absRoot.resolve(raw).normalize().toAbsolutePath();
        }
        if (!resolved.startsWith(absRoot)) {
            return null;
        }
        return resolved;
    }
}

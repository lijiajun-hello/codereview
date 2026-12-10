package com.codereview.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.codereview.agent.ReviewAgentFactory;
import com.codereview.dal.dataobject.FindingDO;
import com.codereview.dal.dataobject.RepositoryDO;
import com.codereview.dal.dataobject.ReviewReportDO;
import com.codereview.dal.dataobject.ReviewTaskDO;
import com.codereview.dal.mysql.FindingMapper;
import com.codereview.dal.mysql.RepositoryMapper;
import com.codereview.dal.mysql.ReviewReportMapper;
import com.codereview.dal.mysql.ReviewTaskMapper;
import com.codereview.enums.ReviewStatus;
import com.codereview.framework.context.LoginUserContext;
import com.codereview.framework.context.ReviewScope;
import com.codereview.framework.context.ReviewTaskContext;
import com.codereview.framework.exception.BizException;
import com.codereview.framework.exception.ErrorCode;
import com.codereview.service.ReviewExecutor;
import com.codereview.service.ReviewProgressService;
import com.codereview.service.git.CommitInfo;
import com.codereview.service.git.GitService;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.event.AgentEvent;
import io.agentscope.core.event.AgentEventType;
import io.agentscope.core.event.AgentResultEvent;
import io.agentscope.core.event.ToolCallStartEvent;
import io.agentscope.core.message.UserMessage;
import io.agentscope.harness.agent.HarnessAgent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import jakarta.annotation.Resource;

/**
 * 审查执行器实现。每个任务独立工作区、独立 HarnessAgent，跑完关闭。
 */
@Slf4j
@Service
public class ReviewExecutorImpl implements ReviewExecutor {

    /** 工作区根目录 */
    @Value("${codereview.workspace-root:data/workspaces}")
    private String workspaceRoot;

    /** diff 总量上限（字符数） */
    @Value("${codereview.max-diff-size:204800}")
    private int maxDiffSize;

    /*===================================mapper start=====================================*/

    @Resource
    private ReviewTaskMapper reviewTaskMapper;

    @Resource
    private RepositoryMapper repositoryMapper;

    @Resource
    private ReviewReportMapper reviewReportMapper;

    @Resource
    private FindingMapper findingMapper;

    /*===================================mapper end=====================================*/

    /*===================================service start=====================================*/

    @Resource
    private GitService gitService;

    @Resource
    private ReviewProgressService reviewProgressService;

    /*===================================service end=====================================*/

    /*===================================other start=====================================*/

    @Resource
    private ReviewAgentFactory reviewAgentFactory;

    /*===================================other end=====================================*/

    /**
     * 执行一次审查。失败抛出，由消费者重试。
     *
     * @param taskId 任务 id
     */
    @Override
    public void execute(Long taskId) {
        ReviewTaskDO task = reviewTaskMapper.selectById(taskId);
        if (task == null) {
            log.warn("review task not found, taskId={}", taskId);
            return;
        }

        updateStatus(taskId, ReviewStatus.RUNNING, null);
        reviewProgressService.append(taskId, "开始审查");
        Path workspace = Paths.get(workspaceRoot, String.valueOf(task.getCreatorId()), String.valueOf(taskId));

        try {
            doReview(task, workspace);
            reviewProgressService.append(taskId, "审查完成");
            reviewProgressService.markDone(taskId);
        } catch (Exception e) {
            log.error("review execute failed, taskId={}", taskId, e);
            updateStatus(taskId, ReviewStatus.FAILED, truncate(e.getMessage(), 500));
            reviewProgressService.append(taskId, "审查失败");
            reviewProgressService.markDone(taskId);
            throw e instanceof RuntimeException ? (RuntimeException) e : new RuntimeException(e);
        } finally {
            ReviewTaskContext.clear();
            gitService.cleanWorkspace(task.getCreatorId(), taskId);
        }
    }

    /**
     * 完成克隆、筛选、跑 Agent、落库报告。
     *
     * @param task      任务
     * @param workspace 工作区
     */
    private void doReview(ReviewTaskDO task, Path workspace) {
        RepositoryDO repo = repositoryMapper.selectById(task.getRepoId());
        if (repo == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "仓库不存在");
        }

        // 重试时清掉上次半成品
        clearPreviousResult(task.getId());

        reviewProgressService.append(task.getId(), "克隆仓库");
        Path repoDir = gitService.cloneRepo(repo, task.getCreatorId(), task.getId());

        reviewProgressService.append(task.getId(), "筛选命中提交");
        List<CommitInfo> commits = gitService.filterCommits(
                repoDir, task.getBaseBranch(), task.getBranch(), task.getKeyword());
        saveCommitShas(task, commits);

        ReviewReportDO report = createReport(task.getId());
        ReviewTaskContext.set(task.getId(), report.getId());
        // Agent 工作区只放 review.diff，不要把整个克隆仓库暴露给默认文件系统工具
        Path agentDir = workspace.resolve("agent");
        ReviewScope scope = new ReviewScope(
                task.getId(),
                report.getId(),
                LoginUserContext.getUserId(),
                LoginUserContext.getDisplayName(),
                agentDir);

        if (commits.isEmpty()) {
            finishEmpty(task, report);
            return;
        }

        writeDiff(agentDir, repoDir, task, commits);
        String content = runAgent(task, agentDir, scope);
        finishSuccess(task, report, content);
    }

    /**
     * 没有命中提交时直接给出空报告。
     *
     * @param task   任务
     * @param report 报告
     */
    private void finishEmpty(ReviewTaskDO task, ReviewReportDO report) {
        report.setScore(100);
        report.setSummary("未命中任何提交，无需审查。");
        report.setContent("# 代码审查报告\n\n未命中任何提交，无需审查。\n");
        reviewReportMapper.updateById(report);
        updateStatus(task.getId(), ReviewStatus.SUCCESS, null);
    }

    /**
     * 跑完 Agent 后写入报告和评分。
     *
     * @param task    任务
     * @param report  报告
     * @param content Markdown 正文
     */
    private void finishSuccess(ReviewTaskDO task, ReviewReportDO report, String content) {
        List<FindingDO> findings = findingMapper.selectList(new LambdaQueryWrapper<FindingDO>()
                .eq(FindingDO::getTaskId, task.getId()));
        boolean usable = isUsableReport(content);
        // Agent 把「步数用尽」写成正文时，改用已落库问题拼一份完整报告
        String body = usable ? content : assembleReport(findings);
        report.setContent(body);
        report.setSummary(extractSummary(body));
        if (!usable && findings.isEmpty()) {
            report.setScore(0);
        } else {
            report.setScore(scoreOf(findings));
        }
        reviewReportMapper.updateById(report);
        updateStatus(task.getId(), ReviewStatus.SUCCESS, null);
    }

    /**
     * 取命中提交的 diff 写入工作区 review.diff。
     *
     * @param workspace 工作区
     * @param repoDir   仓库目录
     * @param task      任务
     * @param commits   命中提交
     */
    private void writeDiff(Path workspace, Path repoDir, ReviewTaskDO task, List<CommitInfo> commits) {
        reviewProgressService.append(task.getId(), "生成 diff");
        List<String> shas = new ArrayList<>();
        for (CommitInfo commit : commits) {
            shas.add(commit.getSha());
        }
        // 只审查关键字命中的提交，不要把整条分支相对基线的 diff 灌进模型
        String diff = gitService.diffCommits(repoDir, shas);
        if (diff.length() > maxDiffSize) {
            diff = diff.substring(0, maxDiffSize) + "\n...（diff 过长已截断）";
        }
        log.info("write review diff, taskId={}, commits={}, chars={}",
                task.getId(), shas.size(), diff.length());
        try {
            Files.createDirectories(workspace);
            Files.writeString(workspace.resolve("review.diff"), diff, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "写入 diff 失败");
        }
    }

    /**
     * 构建 HarnessAgent 并执行审查，返回 Markdown 报告。
     *
     * @param task      任务
     * @param workspace 工作区
     * @param scope     审查作用域，注入给工具
     * @return 报告正文
     */
    private String runAgent(ReviewTaskDO task, Path workspace, ReviewScope scope) {
        reviewProgressService.append(task.getId(), "启动审查 Agent");
        String prompt = buildPrompt(task);
        RuntimeContext ctx = RuntimeContext.builder()
                .userId(String.valueOf(LoginUserContext.getUserId()))
                .sessionId("review-" + task.getId())
                .put(ReviewScope.class, scope)
                .build();

        StringBuilder report = new StringBuilder();
        try (HarnessAgent agent = reviewAgentFactory.build(workspace)) {
            agent.streamEvents(new UserMessage(prompt), ctx)
                    .doOnNext(event -> handleEvent(task.getId(), event, report))
                    .blockLast();
        }
        return report.toString();
    }

    /**
     * 处理 Agent 事件：工具调用推进度，父 Agent 结果作为报告。
     *
     * @param taskId 任务 id
     * @param event  事件
     * @param report 报告缓冲
     */
    private void handleEvent(Long taskId, AgentEvent event, StringBuilder report) {
        if (event.getType() == AgentEventType.TOOL_CALL_START && event instanceof ToolCallStartEvent start) {
            reviewProgressService.append(taskId, "调用工具 " + start.getToolCallName());
            return;
        }
        if (event.getType() == AgentEventType.AGENT_RESULT && event instanceof AgentResultEvent result) {
            // 只取父 Agent 最终回复，子 Agent 带 source
            if (event.getSource() == null || event.getSource().isBlank()) {
                String text = result.getResult() == null ? "" : result.getResult().getTextContent();
                if (text != null && !text.isBlank()) {
                    report.setLength(0);
                    report.append(text);
                }
            }
        }
    }

    /**
     * 组装发给 Agent 的用户提示。
     *
     * @param task 任务
     * @return 提示词
     */
    private String buildPrompt(ReviewTaskDO task) {
        return "请审查工作区中的 review.diff。"
                + "目标分支：" + task.getBranch()
                + "，基线分支：" + task.getBaseBranch()
                + "，关键字：" + task.getKeyword()
                + "。命中提交：" + task.getCommitShas()
                + "。按系统提示走完审查流程，最后输出完整 Markdown 报告。";
    }

    /**
     * 创建空报告记录，拿到报告 id 供工具落库。
     *
     * @param taskId 任务 id
     * @return 报告
     */
    private ReviewReportDO createReport(Long taskId) {
        ReviewReportDO report = new ReviewReportDO();
        report.setTaskId(taskId);
        reviewReportMapper.insert(report);
        return report;
    }

    /**
     * 把命中的 SHA 写回任务。
     *
     * @param task    任务
     * @param commits 命中提交
     */
    private void saveCommitShas(ReviewTaskDO task, List<CommitInfo> commits) {
        List<String> shas = new ArrayList<>();
        for (CommitInfo commit : commits) {
            shas.add(commit.getSha());
        }
        task.setCommitShas(String.join(",", shas));
        ReviewTaskDO update = new ReviewTaskDO();
        update.setId(task.getId());
        update.setCommitShas(task.getCommitShas());
        reviewTaskMapper.updateById(update);
        reviewProgressService.append(task.getId(), "命中 " + commits.size() + " 个提交");
    }

    /**
     * 重试时清掉上次半成品报告和问题。
     *
     * @param taskId 任务 id
     */
    private void clearPreviousResult(Long taskId) {
        findingMapper.delete(new LambdaQueryWrapper<FindingDO>().eq(FindingDO::getTaskId, taskId));
        reviewReportMapper.delete(new LambdaQueryWrapper<ReviewReportDO>().eq(ReviewReportDO::getTaskId, taskId));
    }

    /**
     * 判断 Agent 最终文本是不是可用的审查报告。
     *
     * @param content Agent 最终回复
     * @return 是完整报告返回 true
     */
    private boolean isUsableReport(String content) {
        if (content == null || content.isBlank()) {
            return false;
        }
        if (content.contains("尚未闭环") || content.contains("最终报告未产出")
                || content.contains("迭代上限")) {
            return false;
        }
        return content.contains("# 代码审查报告") || content.contains("## 总体结论");
    }

    /**
     * 用已落库问题拼一份完整 Markdown 报告。
     *
     * @param findings 已保存的问题
     * @return Markdown 正文
     */
    private String assembleReport(List<FindingDO> findings) {
        StringBuilder md = new StringBuilder();
        md.append("# 代码审查报告\n\n");
        md.append("## 总体结论\n\n");
        if (findings == null || findings.isEmpty()) {
            md.append("审查 Agent 未在步数内产出完整结论，也没有落库任何问题。请重新提交本任务。\n");
            return md.toString();
        }
        md.append("共发现 ").append(findings.size()).append(" 个问题。\n\n");
        appendFindingSection(md, "安全问题", "SECURITY", findings);
        appendFindingSection(md, "质量问题", "QUALITY", findings);
        appendFindingSection(md, "性能问题", "PERFORMANCE", findings);
        md.append("## 修复建议优先级\n\n");
        for (FindingDO finding : findings) {
            md.append("- ").append(finding.getSeverity()).append(" ")
                    .append(nvl(finding.getTitle()))
                    .append("：").append(nvl(finding.getSuggestion())).append('\n');
        }
        return md.toString();
    }

    /**
     * 按类别追加一节问题列表。
     *
     * @param md       报告缓冲
     * @param heading  小节标题
     * @param category 类别
     * @param findings 全部问题
     */
    private void appendFindingSection(StringBuilder md, String heading, String category,
                                      List<FindingDO> findings) {
        md.append("## ").append(heading).append("\n\n");
        boolean hit = false;
        for (FindingDO finding : findings) {
            if (!category.equals(finding.getCategory())) {
                continue;
            }
            hit = true;
            md.append("- **").append(nvl(finding.getTitle())).append("**（")
                    .append(finding.getSeverity()).append("）");
            if (finding.getFilePath() != null) {
                md.append(" `").append(finding.getFilePath()).append("`");
            }
            if (finding.getLineNumber() != null) {
                md.append(" 第 ").append(finding.getLineNumber()).append(" 行");
            }
            md.append('\n');
            if (finding.getDescription() != null && !finding.getDescription().isBlank()) {
                md.append("  ").append(finding.getDescription()).append('\n');
            }
        }
        if (!hit) {
            md.append("未发现问题。\n");
        }
        md.append('\n');
    }

    /**
     * 空字符串回落为空串。
     *
     * @param text 原文
     * @return 非空文本
     */
    private String nvl(String text) {
        return text == null ? "" : text;
    }

    /**
     * 按问题严重级别计算评分，满分 100，最低 0。
     *
     * @param findings 已落库问题
     * @return 评分
     */
    private int scoreOf(List<FindingDO> findings) {
        int score = 100;
        for (FindingDO finding : findings) {
            score -= severityPenalty(finding.getSeverity());
        }
        return Math.max(score, 0);
    }

    /**
     * 严重级别对应的扣分。
     *
     * @param severity 严重级别
     * @return 扣分
     */
    private int severityPenalty(String severity) {
        if ("CRITICAL".equals(severity)) {
            return 30;
        }
        if ("MAJOR".equals(severity)) {
            return 15;
        }
        if ("MINOR".equals(severity)) {
            return 5;
        }
        return 1;
    }

    /**
     * 从报告正文抽出摘要。
     *
     * @param content 报告正文
     * @return 摘要
     */
    private String extractSummary(String content) {
        if (content == null || content.isBlank()) {
            return "审查完成";
        }
        String trimmed = content.trim().replace("\r", "");
        int idx = trimmed.indexOf('\n');
        String first = idx >= 0 ? trimmed.substring(0, idx) : trimmed;
        first = first.replace("#", "").trim();
        return truncate(first.isEmpty() ? "审查完成" : first, 200);
    }

    /**
     * 更新任务状态和失败原因。
     *
     * @param taskId   任务 id
     * @param status   状态
     * @param errorMsg 失败原因，成功时为 null
     */
    private void updateStatus(Long taskId, int status, String errorMsg) {
        ReviewTaskDO update = new ReviewTaskDO();
        update.setId(taskId);
        update.setStatus(status);
        update.setErrorMsg(errorMsg);
        reviewTaskMapper.updateById(update);
    }

    /**
     * 截断字符串。
     *
     * @param text 原文
     * @param max  最大长度
     * @return 截断后的文本
     */
    private String truncate(String text, int max) {
        if (text == null) {
            return null;
        }
        return text.length() > max ? text.substring(0, max) : text;
    }
}

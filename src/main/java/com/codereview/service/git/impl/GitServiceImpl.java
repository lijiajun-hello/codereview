package com.codereview.service.git.impl;

import com.codereview.dal.dataobject.RepositoryDO;
import com.codereview.framework.exception.BizException;
import com.codereview.framework.exception.ErrorCode;
import com.codereview.service.UserGitCredentialService;
import com.codereview.service.git.CommitInfo;
import com.codereview.service.git.GitService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Git 操作服务实现。通过系统 git 命令完成 clone、列分支、筛选提交、取 diff。
 */
@Slf4j
@Service
public class GitServiceImpl implements GitService {

    /** 工作区根目录 */
    @Value("${codereview.workspace-root:data/workspaces}")
    private String workspaceRoot;

    /** 单次审查最多纳入的提交数 */
    @Value("${codereview.max-commits:20}")
    private int maxCommits;

    /*===================================service start=====================================*/

    @Resource
    private UserGitCredentialService userGitCredentialService;

    /*===================================service end=====================================*/

    /**
     * 列出远程分支。
     *
     * @param repo 仓库
     * @return 分支名列表
     */
    @Override
    public List<String> listBranches(RepositoryDO repo) {
        String output = runGit(null, "ls-remote", "--heads", buildAuthUrl(repo));
        List<String> branches = new ArrayList<>();
        for (String line : output.split("\n")) {
            int idx = line.indexOf("refs/heads/");
            if (idx >= 0) {
                branches.add(line.substring(idx + "refs/heads/".length()).trim());
            }
        }
        branches.sort(Comparator.naturalOrder());
        return branches;
    }

    /**
     * 把仓库克隆到临时目录，用于预览。
     *
     * @param repo 仓库
     * @return 临时目录
     */
    @Override
    public Path cloneToTemp(RepositoryDO repo) {
        Path tmpDir = Paths.get(workspaceRoot, ".preview", UUID.randomUUID().toString());
        runGit(null, "clone", "--quiet", buildAuthUrl(repo), tmpDir.toString());
        return tmpDir;
    }

    /**
     * 筛选相对基线、提交说明或 diff 含关键字的提交。
     *
     * @param repoDir    已克隆的仓库目录
     * @param baseBranch 基线分支
     * @param branch     目标分支
     * @param keyword    关键字
     * @return 命中的提交列表
     */
    @Override
    public List<CommitInfo> filterCommits(Path repoDir, String baseBranch, String branch, String keyword) {
        List<CommitInfo> result = new ArrayList<>();
        String needle = keyword.toLowerCase(Locale.ROOT);

        // 取基线之后多出的提交，格式：SHA\u001f提交说明\u001f作者
        String log = runGit(repoDir, "log",
                "--format=%H%x1f%s%x1f%an", "origin/" + baseBranch + "..origin/" + branch);
        for (String line : log.split("\n")) {
            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }
            String[] parts = line.split("\u001f");
            if (parts.length < 2) {
                continue;
            }
            CommitInfo commit = new CommitInfo();
            commit.setSha(parts[0]);
            commit.setMessage(parts[1]);
            commit.setAuthor(parts.length >= 3 ? parts[2] : "");

            if (commit.getMessage().toLowerCase(Locale.ROOT).contains(needle)
                    || diffContainsKeyword(repoDir, commit.getSha(), needle)) {
                result.add(commit);
            }
            if (result.size() >= maxCommits) {
                break;
            }
        }
        return result;
    }

    /**
     * 克隆仓库到任务工作区，返回仓库目录。
     *
     * @param repo   仓库
     * @param userId 用户 id
     * @param taskId 任务 id
     * @return 仓库目录
     */
    @Override
    public Path cloneRepo(RepositoryDO repo, Long userId, Long taskId) {
        Path repoDir = Paths.get(workspaceRoot, String.valueOf(userId), String.valueOf(taskId), "repo");
        runGit(null, "clone", "--quiet", buildAuthUrl(repo), repoDir.toString());
        return repoDir;
    }

    /**
     * 生成基线到目标分支的 diff 文本。
     *
     * @param repoDir    仓库目录
     * @param baseBranch 基线分支
     * @param branch     目标分支
     * @return diff 文本
     */
    @Override
    public String diffBaseToBranch(Path repoDir, String baseBranch, String branch) {
        return runGit(repoDir, "diff", "origin/" + baseBranch + "..origin/" + branch, "--");
    }

    /**
     * 拼接指定提交各自的 diff，避免把整条分支相对基线的变更灌进模型。
     *
     * @param repoDir 仓库目录
     * @param shas    命中的提交 SHA
     * @return 拼接后的 diff 文本
     */
    @Override
    public String diffCommits(Path repoDir, List<String> shas) {
        StringBuilder all = new StringBuilder();
        for (String sha : shas) {
            // 只取该提交自身的变更，含提交说明，方便审查引用
            String one = runGit(repoDir, "show", "--format=commit %H%n%s%nAuthor: %an%n", sha, "--");
            if (!all.isEmpty()) {
                all.append('\n');
            }
            all.append(one);
        }
        return all.toString();
    }

    /**
     * 删除任务工作区。
     *
     * @param userId 用户 id
     * @param taskId 任务 id
     */
    @Override
    public void cleanWorkspace(Long userId, Long taskId) {
        Path dir = Paths.get(workspaceRoot, String.valueOf(userId), String.valueOf(taskId));
        deleteQuietly(dir);
    }

    /**
     * 删除任意目录。
     *
     * @param dir 目录
     */
    @Override
    public void deleteDir(Path dir) {
        deleteQuietly(dir);
    }

    /**
     * 判断某个提交的 diff 是否含关键字。
     *
     * @param dir    仓库目录
     * @param sha    提交 SHA
     * @param needle 关键字（小写）
     * @return 含关键字返回 true
     */
    private boolean diffContainsKeyword(Path dir, String sha, String needle) {
        String diff = runGit(dir, "show", sha, "--format=");
        return diff.toLowerCase(Locale.ROOT).contains(needle);
    }

    /**
     * 把仓库 URL 拼上当前用户（或仓库覆盖）的凭证，生成带认证的 URL。
     *
     * @param repo 仓库
     * @return 带凭证的 URL
     */
    private String buildAuthUrl(RepositoryDO repo) {
        String url = repo.getUrl();
        String auth = userGitCredentialService.resolveAuth(repo);
        if (url.startsWith("https://")) {
            return "https://" + auth + "@" + url.substring("https://".length());
        }
        if (url.startsWith("http://")) {
            return "http://" + auth + "@" + url.substring("http://".length());
        }
        return url;
    }

    /**
     * 执行 git 命令，返回标准输出。非零退出码时抛业务异常。
     *
     * @param dir  工作目录，可为 null
     * @param args git 参数
     * @return 标准输出
     */
    private String runGit(Path dir, String... args) {
        List<String> command = new ArrayList<>();
        command.add("git");
        // Windows 上 Java 仓库路径经常超过 260 字符，必须打开 longpaths
        command.add("-c");
        command.add("core.longpaths=true");
        if (dir != null) {
            command.add("-C");
            command.add(dir.toString());
        }
        for (String arg : args) {
            command.add(arg);
        }

        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        builder.environment().put("GIT_TERMINAL_PROMPT", "0");
        try {
            Process process = builder.start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            int exit = process.waitFor();
            if (exit != 0) {
                log.warn("git command failed, command={}, output={}", command, output);
                throw new BizException(ErrorCode.REPO_ACCESS_FAILED, "git 操作失败：" + firstLine(output));
            }
            return output;
        } catch (IOException e) {
            throw new BizException(ErrorCode.REPO_ACCESS_FAILED, "git 命令执行失败：" + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException(ErrorCode.REPO_ACCESS_FAILED, "git 命令被中断");
        }
    }

    /**
     * 取输出首行，作为错误摘要，避免把大段输出抛给前端。
     *
     * @param output 输出文本
     * @return 首行
     */
    private String firstLine(String output) {
        if (output == null || output.isBlank()) {
            return "未知错误";
        }
        int idx = output.indexOf('\n');
        String line = idx >= 0 ? output.substring(0, idx) : output;
        return line.length() > 200 ? line.substring(0, 200) : line;
    }

    /**
     * 递归删除目录，失败只记日志不抛出。
     *
     * @param dir 目录
     */
    private void deleteQuietly(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    log.warn("delete file failed, path={}", path);
                }
            });
        } catch (IOException e) {
            log.warn("clean workspace failed, dir={}", dir, e);
        }
    }
}

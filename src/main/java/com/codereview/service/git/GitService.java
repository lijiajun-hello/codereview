package com.codereview.service.git;

import com.codereview.dal.dataobject.RepositoryDO;

import java.nio.file.Path;
import java.util.List;

/**
 * Git 操作服务。封装 clone、列分支、按关键字筛选提交、取 diff 等操作。
 */
public interface GitService {

    /**
     * 列出仓库的远程分支。
     *
     * @param repo 仓库
     * @return 分支名列表
     */
    List<String> listBranches(RepositoryDO repo);

    /**
     * 把仓库克隆到临时目录，用于预览，调用方用完需删除。
     *
     * @param repo 仓库
     * @return 临时目录
     */
    Path cloneToTemp(RepositoryDO repo);

    /**
     * 相对基线分支，筛选出提交说明或 diff 含关键字的提交。
     *
     * @param repoDir    已克隆的仓库目录
     * @param baseBranch 基线分支
     * @param branch     目标分支
     * @param keyword    关键字
     * @return 命中的提交列表
     */
    List<CommitInfo> filterCommits(Path repoDir, String baseBranch, String branch, String keyword);

    /**
     * 克隆仓库到任务工作区，返回仓库目录。
     *
     * @param repo   仓库
     * @param userId 用户 id
     * @param taskId 任务 id
     * @return 克隆后的仓库目录
     */
    Path cloneRepo(RepositoryDO repo, Long userId, Long taskId);

    /**
     * 生成基线分支到目标分支的 diff 文本。
     *
     * @param repoDir    仓库目录
     * @param baseBranch 基线分支
     * @param branch     目标分支
     * @return diff 文本
     */
    String diffBaseToBranch(Path repoDir, String baseBranch, String branch);

    /**
     * 拼接指定提交各自的 diff，供审查 Agent 阅读。
     *
     * @param repoDir 仓库目录
     * @param shas    命中的提交 SHA，顺序与筛选结果一致
     * @return 拼接后的 diff 文本
     */
    String diffCommits(Path repoDir, List<String> shas);

    /**
     * 删除某个任务的工作区目录。
     *
     * @param userId 用户 id
     * @param taskId 任务 id
     */
    void cleanWorkspace(Long userId, Long taskId);

    /**
     * 删除任意目录。
     *
     * @param dir 目录
     */
    void deleteDir(Path dir);
}

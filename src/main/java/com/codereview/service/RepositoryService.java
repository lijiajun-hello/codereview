package com.codereview.service;

import com.codereview.controller.vo.RepositoryReqVO;
import com.codereview.controller.vo.RepositoryRespVO;
import com.codereview.service.git.CommitInfo;

import java.util.List;

/**
 * 仓库管理服务。
 */
public interface RepositoryService {

    /**
     * 登记仓库。
     *
     * @param reqVO 仓库入参
     * @return 仓库 id
     */
    Long create(RepositoryReqVO reqVO);

    /**
     * 更新仓库。
     *
     * @param id    仓库 id
     * @param reqVO 仓库入参
     */
    void update(Long id, RepositoryReqVO reqVO);

    /**
     * 删除仓库（逻辑删除）。
     *
     * @param id 仓库 id
     */
    void delete(Long id);

    /**
     * 查询当前用户的仓库列表。
     *
     * @return 仓库列表
     */
    List<RepositoryRespVO> list();

    /**
     * 列出仓库远程分支。
     *
     * @param id 仓库 id
     * @return 分支名列表
     */
    List<String> listBranches(Long id);

    /**
     * 预览命中的提交。
     *
     * @param id      仓库 id
     * @param branch  目标分支
     * @param keyword 关键字
     * @return 命中的提交列表
     */
    List<CommitInfo> previewCommits(Long id, String branch, String keyword);
}

package com.codereview.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.codereview.controller.vo.RepositoryReqVO;
import com.codereview.controller.vo.RepositoryRespVO;
import com.codereview.dal.dataobject.RepositoryDO;
import com.codereview.dal.mysql.RepositoryMapper;
import com.codereview.framework.context.LoginUserContext;
import com.codereview.framework.crypto.CryptoUtil;
import com.codereview.framework.exception.BizException;
import com.codereview.framework.exception.ErrorCode;
import com.codereview.service.RepositoryService;
import com.codereview.service.git.CommitInfo;
import com.codereview.service.git.GitService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import jakarta.annotation.Resource;

/**
 * 仓库管理服务实现。登记、更新、删除仓库，列分支和预览命中提交。
 * 所有读写都限定在当前用户，防止越权看到他人仓库。
 */
@Slf4j
@Service
public class RepositoryServiceImpl implements RepositoryService {

    /** 默认分支名 */
    private static final String DEFAULT_BRANCH = "main";

    /** 正常状态 */
    private static final int STATUS_NORMAL = 1;

    /** Git 凭证加解密密钥 */
    @Value("${codereview.crypto.secret:}")
    private String cryptoSecret;

    /*===================================mapper start=====================================*/

    @Resource
    private RepositoryMapper repositoryMapper;

    /*===================================mapper end=====================================*/

    /*===================================service start=====================================*/

    @Resource
    private GitService gitService;

    /*===================================service end=====================================*/

    /**
     * 登记仓库。
     *
     * @param reqVO 仓库入参
     * @return 仓库 id
     */
    @Override
    public Long create(RepositoryReqVO reqVO) {
        RepositoryDO repo = new RepositoryDO();
        repo.setName(reqVO.getName());
        repo.setUrl(reqVO.getUrl());
        repo.setDefaultBranch(blankToDefault(reqVO.getDefaultBranch()));
        repo.setBaseBranch(blankToDefault(reqVO.getBaseBranch()));
        repo.setStatus(STATUS_NORMAL);

        // 凭证非空时加密后存储
        if (reqVO.getCredential() != null && !reqVO.getCredential().isBlank()) {
            repo.setCredential(CryptoUtil.encrypt(reqVO.getCredential(), cryptoSecret));
        }

        repositoryMapper.insert(repo);
        log.info("create repository, id={}, userId={}", repo.getId(), LoginUserContext.getUserId());
        return repo.getId();
    }

    /**
     * 更新仓库。
     *
     * @param id    仓库 id
     * @param reqVO 仓库入参
     */
    @Override
    public void update(Long id, RepositoryReqVO reqVO) {
        RepositoryDO repo = getOwned(id);
        repo.setName(reqVO.getName());
        repo.setUrl(reqVO.getUrl());
        repo.setDefaultBranch(blankToDefault(reqVO.getDefaultBranch()));
        repo.setBaseBranch(blankToDefault(reqVO.getBaseBranch()));

        // 凭证留空表示不变，非空则重新加密
        if (reqVO.getCredential() != null && !reqVO.getCredential().isBlank()) {
            repo.setCredential(CryptoUtil.encrypt(reqVO.getCredential(), cryptoSecret));
        }

        repositoryMapper.updateById(repo);
        log.info("update repository, id={}", id);
    }

    /**
     * 删除仓库。
     *
     * @param id 仓库 id
     */
    @Override
    public void delete(Long id) {
        getOwned(id);
        repositoryMapper.deleteById(id);
        log.info("delete repository, id={}", id);
    }

    /**
     * 查询当前用户仓库列表。
     *
     * @return 仓库列表
     */
    @Override
    public List<RepositoryRespVO> list() {
        List<RepositoryDO> repos = repositoryMapper.selectList(new LambdaQueryWrapper<RepositoryDO>()
                .eq(RepositoryDO::getCreatorId, LoginUserContext.getUserId())
                .orderByDesc(RepositoryDO::getId));

        List<RepositoryRespVO> result = new ArrayList<>();
        for (RepositoryDO repo : repos) {
            result.add(toRespVO(repo));
        }
        return result;
    }

    /**
     * 列出远程分支。
     *
     * @param id 仓库 id
     * @return 分支名列表
     */
    @Override
    public List<String> listBranches(Long id) {
        RepositoryDO repo = getOwned(id);
        return gitService.listBranches(repo);
    }

    /**
     * 预览命中提交。
     *
     * @param id      仓库 id
     * @param branch  目标分支
     * @param keyword 关键字
     * @return 命中的提交列表
     */
    @Override
    public List<CommitInfo> previewCommits(Long id, String branch, String keyword) {
        RepositoryDO repo = getOwned(id);
        Path tmpDir = gitService.cloneToTemp(repo);
        try {
            return gitService.filterCommits(tmpDir, repo.getBaseBranch(), branch, keyword);
        } finally {
            gitService.deleteDir(tmpDir);
        }
    }

    /**
     * 查询仓库并校验归属。
     *
     * @param id 仓库 id
     * @return 仓库
     */
    private RepositoryDO getOwned(Long id) {
        RepositoryDO repo = repositoryMapper.selectById(id);
        if (repo == null || !LoginUserContext.canAccess(repo.getCreatorId())) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
        return repo;
    }

    /**
     * 空分支名回落为默认分支。
     *
     * @param branch 分支名
     * @return 非空分支名
     */
    private String blankToDefault(String branch) {
        return (branch == null || branch.isBlank()) ? DEFAULT_BRANCH : branch;
    }

    /**
     * DO 转响应 VO。
     *
     * @param repo 仓库 DO
     * @return 响应 VO
     */
    private RepositoryRespVO toRespVO(RepositoryDO repo) {
        RepositoryRespVO vo = new RepositoryRespVO();
        vo.setId(repo.getId());
        vo.setName(repo.getName());
        vo.setUrl(repo.getUrl());
        vo.setDefaultBranch(repo.getDefaultBranch());
        vo.setBaseBranch(repo.getBaseBranch());
        vo.setStatus(repo.getStatus());
        vo.setCreateTime(repo.getCreateTime());
        return vo;
    }
}

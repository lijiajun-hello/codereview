package com.codereview.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.codereview.controller.vo.GitCredentialReqVO;
import com.codereview.controller.vo.GitCredentialRespVO;
import com.codereview.dal.dataobject.RepositoryDO;
import com.codereview.dal.dataobject.UserGitCredentialDO;
import com.codereview.dal.mysql.UserGitCredentialMapper;
import com.codereview.framework.context.LoginUserContext;
import com.codereview.framework.crypto.CryptoUtil;
import com.codereview.framework.exception.BizException;
import com.codereview.framework.exception.ErrorCode;
import com.codereview.service.UserGitCredentialService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;

/**
 * 用户 Git 凭证服务。一人一条，按当前登录用户读写，令牌加密入库。
 */
@Slf4j
@Service
public class UserGitCredentialServiceImpl implements UserGitCredentialService {

    /** 正常状态 */
    private static final int STATUS_NORMAL = 1;

    /** Git 凭证加解密密钥 */
    @Value("${codereview.crypto.secret:}")
    private String cryptoSecret;

    /*===================================mapper start=====================================*/

    @Resource
    private UserGitCredentialMapper userGitCredentialMapper;

    /*===================================mapper end=====================================*/

    /**
     * 保存或更新当前用户凭证。
     *
     * @param reqVO 入参
     */
    @Override
    public void save(GitCredentialReqVO reqVO) {
        UserGitCredentialDO existing = loadCurrent();
        if (existing == null) {
            insertNew(reqVO);
            return;
        }
        existing.setGitUsername(reqVO.getGitUsername());
        if (reqVO.getCredential() != null && !reqVO.getCredential().isBlank()) {
            existing.setCredential(CryptoUtil.encrypt(reqVO.getCredential(), cryptoSecret));
        }
        userGitCredentialMapper.updateById(existing);
        log.info("update git credential, userId={}", LoginUserContext.getUserId());
    }

    /**
     * 查询当前用户凭证摘要。
     *
     * @return 摘要，未绑定返回 null
     */
    @Override
    public GitCredentialRespVO getCurrent() {
        UserGitCredentialDO existing = loadCurrent();
        if (existing == null) {
            return null;
        }
        GitCredentialRespVO vo = new GitCredentialRespVO();
        vo.setGitUsername(existing.getGitUsername());
        vo.setBound(existing.getCredential() != null && !existing.getCredential().isBlank());
        return vo;
    }

    /**
     * 解析 Git 认证串。仓库上单独配了凭证则覆盖，否则用当前用户表里的令牌。
     *
     * @param repo 仓库
     * @return user:token
     */
    @Override
    public String resolveAuth(RepositoryDO repo) {
        if (repo != null && repo.getCredential() != null && !repo.getCredential().isBlank()) {
            return CryptoUtil.decrypt(repo.getCredential(), cryptoSecret);
        }

        UserGitCredentialDO existing = loadCurrent();
        if (existing == null || existing.getCredential() == null || existing.getCredential().isBlank()) {
            throw new BizException(ErrorCode.GIT_CREDENTIAL_MISSING);
        }
        String token = CryptoUtil.decrypt(existing.getCredential(), cryptoSecret);
        return existing.getGitUsername() + ":" + token;
    }

    /**
     * 插入当前用户的第一条凭证。新建时令牌必填。
     *
     * @param reqVO 入参
     */
    private void insertNew(GitCredentialReqVO reqVO) {
        if (reqVO.getCredential() == null || reqVO.getCredential().isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "首次绑定必须填写 Git 令牌");
        }
        UserGitCredentialDO record = new UserGitCredentialDO();
        record.setGitUsername(reqVO.getGitUsername());
        record.setCredential(CryptoUtil.encrypt(reqVO.getCredential(), cryptoSecret));
        record.setStatus(STATUS_NORMAL);
        userGitCredentialMapper.insert(record);
        log.info("create git credential, userId={}", LoginUserContext.getUserId());
    }

    /**
     * 按当前登录用户查询未删除的凭证。
     *
     * @return 凭证，没有则 null
     */
    private UserGitCredentialDO loadCurrent() {
        Long userId = LoginUserContext.getUserId();
        return userGitCredentialMapper.selectOne(new LambdaQueryWrapper<UserGitCredentialDO>()
                .eq(UserGitCredentialDO::getCreatorId, userId)
                .eq(UserGitCredentialDO::getStatus, STATUS_NORMAL)
                .last("LIMIT 1"));
    }
}

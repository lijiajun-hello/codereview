package com.codereview.service;

import com.codereview.controller.vo.GitCredentialReqVO;
import com.codereview.controller.vo.GitCredentialRespVO;
import com.codereview.dal.dataobject.RepositoryDO;

/**
 * 当前用户的 Git 凭证。clone / 列分支时优先用登录用户自己的云效令牌。
 */
public interface UserGitCredentialService {

    /**
     * 保存或更新当前用户的 Git 用户名和令牌。
     *
     * @param reqVO 入参
     */
    void save(GitCredentialReqVO reqVO);

    /**
     * 查询当前用户是否已绑定 Git 凭证。
     *
     * @return 凭证摘要，未绑定返回 null
     */
    GitCredentialRespVO getCurrent();

    /**
     * 解析本次 Git 操作要用的 user:token。优先仓库覆盖凭证，否则用当前用户凭证。
     *
     * @param repo 仓库
     * @return user:token，未配置时抛业务异常
     */
    String resolveAuth(RepositoryDO repo);
}

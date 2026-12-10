package com.codereview.controller;

import com.codereview.controller.vo.GitCredentialReqVO;
import com.codereview.controller.vo.GitCredentialRespVO;
import com.codereview.framework.web.ApiResult;
import com.codereview.service.UserGitCredentialService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.annotation.Resource;

/**
 * 当前用户 Git 凭证接口。每个登录用户绑定自己的云效账号。
 */
@RestController
@RequestMapping("/api/git-credentials")
public class GitCredentialController {

    /*===================================service start=====================================*/

    @Resource
    private UserGitCredentialService userGitCredentialService;

    /*===================================service end=====================================*/

    /**
     * 查询当前用户 Git 凭证摘要。
     *
     * @return 摘要，未绑定时 data 为空
     */
    @GetMapping
    public ApiResult<GitCredentialRespVO> getCurrent() {
        return ApiResult.success(userGitCredentialService.getCurrent());
    }

    /**
     * 保存或更新当前用户 Git 凭证。
     *
     * @param reqVO 用户名和令牌
     * @return 成功
     */
    @PutMapping
    public ApiResult<Void> save(@Valid @RequestBody GitCredentialReqVO reqVO) {
        userGitCredentialService.save(reqVO);
        return ApiResult.success();
    }
}

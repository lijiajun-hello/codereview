package com.codereview.controller;

import com.codereview.controller.vo.LoginReqVO;
import com.codereview.controller.vo.LoginRespVO;
import com.codereview.framework.web.ApiResult;
import com.codereview.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.annotation.Resource;

/**
 * 认证接口。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    /*===================================service start=====================================*/

    @Resource
    private AuthService authService;

    /*===================================service end=====================================*/

    /**
     * 登录。
     *
     * @param reqVO 登录入参
     * @return token 和用户信息
     */
    @PostMapping("/login")
    public ApiResult<LoginRespVO> login(@Valid @RequestBody LoginReqVO reqVO) {
        return ApiResult.success(authService.login(reqVO));
    }
}

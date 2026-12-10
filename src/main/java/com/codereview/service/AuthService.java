package com.codereview.service;

import com.codereview.controller.vo.LoginReqVO;
import com.codereview.controller.vo.LoginRespVO;

/**
 * 认证服务。
 */
public interface AuthService {

    /**
     * 校验用户名密码，签发 token。
     *
     * @param reqVO 登录入参
     * @return 登录响应，含 token 和用户信息
     */
    LoginRespVO login(LoginReqVO reqVO);
}

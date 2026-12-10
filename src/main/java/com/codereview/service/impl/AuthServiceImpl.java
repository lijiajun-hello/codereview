package com.codereview.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.codereview.controller.vo.LoginReqVO;
import com.codereview.controller.vo.LoginRespVO;
import com.codereview.dal.dataobject.SysUserDO;
import com.codereview.dal.mysql.SysUserMapper;
import com.codereview.framework.exception.BizException;
import com.codereview.framework.exception.ErrorCode;
import com.codereview.framework.security.JwtUtil;
import com.codereview.service.AuthService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;

/**
 * 认证服务实现。校验密码并签发 token。
 */
@Slf4j
@Service
public class AuthServiceImpl implements AuthService {

    /** 用户正常状态 */
    private static final int STATUS_NORMAL = 1;

    /*===================================mapper start=====================================*/

    @Resource
    private SysUserMapper sysUserMapper;

    /*===================================mapper end=====================================*/

    /*===================================other start=====================================*/

    @Resource
    private PasswordEncoder passwordEncoder;

    @Resource
    private JwtUtil jwtUtil;

    /*===================================other end=====================================*/

    /**
     * 校验用户名密码，签发 token。
     *
     * @param reqVO 登录入参
     * @return 登录响应
     */
    @Override
    public LoginRespVO login(LoginReqVO reqVO) {
        // 按用户名查询未删除用户
        SysUserDO user = sysUserMapper.selectOne(new LambdaQueryWrapper<SysUserDO>()
                .eq(SysUserDO::getUsername, reqVO.getUsername()));

        // 用户不存在或密码不匹配
        if (user == null || !passwordEncoder.matches(reqVO.getPassword(), user.getPassword())) {
            throw new BizException(ErrorCode.LOGIN_FAILED);
        }

        // 账号被禁用
        if (user.getStatus() == null || user.getStatus() != STATUS_NORMAL) {
            throw new BizException(ErrorCode.ACCOUNT_DISABLED);
        }

        // 签发 token 并组装响应
        String token = jwtUtil.generateToken(user.getId(), user.getUsername(), user.getNickname());
        LoginRespVO respVO = new LoginRespVO();
        respVO.setToken(token);
        respVO.setUserId(user.getId());
        respVO.setUsername(user.getUsername());
        respVO.setNickname(user.getNickname());
        log.info("user login success, userId={}, username={}", user.getId(), user.getUsername());
        return respVO;
    }
}

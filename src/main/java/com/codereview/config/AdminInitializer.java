package com.codereview.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.codereview.dal.dataobject.SysUserDO;
import com.codereview.dal.mysql.SysUserMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;

/**
 * 管理员初始化。启动时若用户表为空，用配置的账号创建一个管理员，便于首次登录。
 */
@Slf4j
@Component
public class AdminInitializer implements ApplicationRunner {

    /** 用户正常状态 */
    private static final int STATUS_NORMAL = 1;

    /*===================================mapper start=====================================*/

    @Resource
    private SysUserMapper sysUserMapper;

    /*===================================mapper end=====================================*/

    /*===================================other start=====================================*/

    @Resource
    private PasswordEncoder passwordEncoder;

    /*===================================other end=====================================*/

    /** 管理员用户名 */
    @Value("${codereview.admin.username:admin}")
    private String adminUsername;

    /** 管理员初始密码 */
    @Value("${codereview.admin.password:admin123}")
    private String adminPassword;

    /** 管理员显示名 */
    @Value("${codereview.admin.nickname:管理员}")
    private String adminNickname;

    /**
     * 应用启动后检查用户表，为空则创建管理员。
     *
     * @param args 启动参数
     */
    @Override
    public void run(ApplicationArguments args) {
        // 已有用户则跳过
        Long count = sysUserMapper.selectCount(new LambdaQueryWrapper<>());
        if (count != null && count > 0) {
            log.info("admin init skip, user table already has {} users", count);
            return;
        }

        // 创建默认管理员
        SysUserDO admin = new SysUserDO();
        admin.setUsername(adminUsername);
        admin.setPassword(passwordEncoder.encode(adminPassword));
        admin.setNickname(adminNickname);
        admin.setStatus(STATUS_NORMAL);
        sysUserMapper.insert(admin);
        log.info("admin initialized, username={}", adminUsername);
    }
}

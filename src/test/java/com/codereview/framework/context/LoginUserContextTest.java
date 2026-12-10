package com.codereview.framework.context;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 登录上下文的管理员标记和归属判断。
 */
class LoginUserContextTest {

    /**
     * 每个用例结束清掉登录上下文。
     */
    @AfterEach
    void tearDown() {
        LoginUserContext.clear();
    }

    /**
     * 管理员可以访问别人创建的数据。
     */
    @Test
    void should_allow_admin_access_any_creator() {
        LoginUserContext.set(1L, "admin", "管理员", true);

        assertThat(LoginUserContext.isAdmin()).isTrue();
        assertThat(LoginUserContext.canAccess(99L)).isTrue();
    }

    /**
     * 普通用户只能访问自己创建的数据。
     */
    @Test
    void should_reject_other_creator_when_not_admin() {
        LoginUserContext.set(8L, "alice", "Alice", false);

        assertThat(LoginUserContext.isAdmin()).isFalse();
        assertThat(LoginUserContext.canAccess(8L)).isTrue();
        assertThat(LoginUserContext.canAccess(99L)).isFalse();
    }
}

package com.codereview.framework.mybatis;

import com.codereview.framework.context.LoginUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 创建人隔离：非管理员拦截业务表，管理员和用户表放行。
 */
class CreatorIdLineHandlerTest {

    private final CreatorIdLineHandler handler = new CreatorIdLineHandler();

    /**
     * 每个用例结束清掉登录上下文，避免串到下一个。
     */
    @AfterEach
    void tearDown() {
        LoginUserContext.clear();
    }

    /**
     * 普通用户查审查任务表时要加创建人条件。
     */
    @Test
    void should_not_ignore_review_task_when_normal_user() {
        LoginUserContext.set(8L, "alice", "Alice", false);

        assertThat(handler.ignoreTable("cr_review_task")).isFalse();
        assertThat(handler.getTenantIdColumn()).isEqualTo("creator_id");
        assertThat(handler.getTenantId().toString()).isEqualTo("8");
    }

    /**
     * 管理员查任何表都不加创建人条件。
     */
    @Test
    void should_ignore_all_when_admin() {
        LoginUserContext.set(1L, "admin", "管理员", true);

        assertThat(handler.ignoreTable("cr_review_task")).isTrue();
        assertThat(handler.ignoreTable("cr_repository")).isTrue();
    }

    /**
     * 用户表没有创建人字段，登录查询不能拼 creator_id。
     */
    @Test
    void should_ignore_sys_user() {
        LoginUserContext.set(8L, "alice", "Alice", false);

        assertThat(handler.ignoreTable("sys_user")).isTrue();
    }

    /**
     * 还没登录时不能拼条件，否则启动和登录会失败。
     */
    @Test
    void should_ignore_when_not_logged_in() {
        assertThat(handler.ignoreTable("cr_review_task")).isTrue();
    }
}

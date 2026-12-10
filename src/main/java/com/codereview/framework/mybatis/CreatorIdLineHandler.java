package com.codereview.framework.mybatis;

import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.codereview.framework.context.LoginUserContext;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 按创建人隔离查询。非管理员的 SELECT / UPDATE / DELETE 自动加上 {@code creator_id = 当前用户}。
 * 管理员、未登录、没有创建人字段的表不加条件。
 */
@Component
public class CreatorIdLineHandler implements TenantLineHandler {

    /** 有 creator_id、需要按用户隔离的表 */
    private static final Set<String> ISOLATED_TABLES = Set.of(
            "cr_review_task",
            "cr_review_report",
            "cr_finding",
            "cr_repository",
            "cr_user_git_credential",
            "mq_message"
    );

    /**
     * 拼到 SQL 上的创建人条件值。
     *
     * @return 当前用户 id，没有登录时为 -1，配合 ignoreTable 实际不会用到
     */
    @Override
    public Expression getTenantId() {
        Long userId = LoginUserContext.getUserId();
        return new LongValue(userId == null ? -1L : userId);
    }

    /**
     * 隔离列名，对应 {@code AuditBaseDO.creatorId}。
     *
     * @return 列名
     */
    @Override
    public String getTenantIdColumn() {
        return "creator_id";
    }

    /**
     * 哪些表、哪些身份不加创建人条件。
     *
     * @param tableName 当前 SQL 的表名
     * @return true 表示不拦截
     */
    @Override
    public boolean ignoreTable(String tableName) {
        // 没有创建人字段的表，例如 sys_user
        if (tableName == null || !ISOLATED_TABLES.contains(tableName.toLowerCase())) {
            return true;
        }
        // 启动、登录等还没有用户上下文时不能拼条件
        if (LoginUserContext.getUserId() == null) {
            return true;
        }
        // 管理员看全部
        return LoginUserContext.isAdmin();
    }
}

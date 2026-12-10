package com.codereview.config;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.codereview.framework.context.LoginUserContext;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 审计字段自动填充。
 *
 * 插入时填创建时间、更新时间、逻辑删除、创建人和更新人；
 * 更新时填更新时间和更新人。取不到登录用户时，人员字段保持为空，不强行塞值。
 */
@Component
public class AuditMetaObjectHandler implements MetaObjectHandler {

    /** 未登录时的逻辑删除默认值 */
    private static final int NOT_DELETED = 0;

    /**
     * 插入时填充审计字段。
     *
     * @param metaObject 待插入的实体元数据
     */
    @Override
    public void insertFill(MetaObject metaObject) {
        LocalDateTime now = LocalDateTime.now();
        Long userId = LoginUserContext.getUserId();
        String name = LoginUserContext.getDisplayName();

        // 时间和逻辑删除始终填充
        this.strictInsertFill(metaObject, "createTime", LocalDateTime.class, now);
        this.strictInsertFill(metaObject, "updateTime", LocalDateTime.class, now);
        this.strictInsertFill(metaObject, "deleted", Integer.class, NOT_DELETED);

        // 人员字段只在登录上下文存在时填充
        if (userId != null) {
            this.strictInsertFill(metaObject, "creatorId", Long.class, userId);
            this.strictInsertFill(metaObject, "updaterId", Long.class, userId);
        }
        if (name != null) {
            this.strictInsertFill(metaObject, "creatorName", String.class, name);
            this.strictInsertFill(metaObject, "updaterName", String.class, name);
        }
    }

    /**
     * 更新时填充审计字段。
     *
     * @param metaObject 待更新的实体元数据
     */
    @Override
    public void updateFill(MetaObject metaObject) {
        LocalDateTime now = LocalDateTime.now();
        Long userId = LoginUserContext.getUserId();
        String name = LoginUserContext.getDisplayName();

        this.strictUpdateFill(metaObject, "updateTime", LocalDateTime.class, now);

        // 人员字段只在登录上下文存在时填充
        if (userId != null) {
            this.strictUpdateFill(metaObject, "updaterId", Long.class, userId);
        }
        if (name != null) {
            this.strictUpdateFill(metaObject, "updaterName", String.class, name);
        }
    }
}

package com.codereview.dal.dataobject;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 带创建人/更新人审计字段的 DO 基类。
 *
 * 创建人、更新人在插入或更新时由 {@link com.codereview.config.AuditMetaObjectHandler} 从登录上下文自动填充。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class AuditBaseDO extends BaseDO {

    /** 创建人 id，插入时自动填充 */
    @TableField(fill = FieldFill.INSERT)
    private Long creatorId;

    /** 创建人姓名，插入时自动填充 */
    @TableField(fill = FieldFill.INSERT)
    private String creatorName;

    /** 更新人 id，插入和更新时自动填充 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updaterId;

    /** 更新人姓名，插入和更新时自动填充 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private String updaterName;
}

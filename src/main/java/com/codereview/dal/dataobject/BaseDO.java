package com.codereview.dal.dataobject;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 所有 DO 的通用基类：主键、创建/更新时间、逻辑删除。
 *
 * 时间和删除字段由 {@link com.codereview.config.AuditMetaObjectHandler} 自动填充。
 */
@Data
public class BaseDO {

    /** 主键，自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 创建时间，插入时自动填充 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 更新时间，插入和更新时自动填充 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /** 逻辑删除：0 未删，1 已删，插入时填充为 0 */
    @TableLogic
    @TableField(fill = FieldFill.INSERT)
    private Integer deleted;
}

package com.codereview.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户表 DO。用户本身不记录创建人，只保留通用时间与逻辑删除字段。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user")
public class SysUserDO extends BaseDO {

    /** 登录名 */
    private String username;

    /** BCrypt 密码哈希 */
    private String password;

    /** 显示名 */
    private String nickname;

    /** 状态：1 正常，0 禁用 */
    private Integer status;
}

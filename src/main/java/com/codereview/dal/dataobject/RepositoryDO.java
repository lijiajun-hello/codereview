package com.codereview.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 代码仓库表 DO。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cr_repository")
public class RepositoryDO extends AuditBaseDO {

    /** 仓库名 */
    private String name;

    /** HTTPS 或 SSH 地址 */
    private String url;

    /** 默认分支 */
    private String defaultBranch;

    /** 基线分支，关键字相对它多出来的提交做筛选 */
    private String baseBranch;

    /** 加密后的 Git 凭证 */
    private String credential;

    /** 状态：1 正常，0 停用 */
    private Integer status;
}

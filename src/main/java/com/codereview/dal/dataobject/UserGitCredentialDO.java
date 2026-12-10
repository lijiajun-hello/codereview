package com.codereview.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户 Git 凭证表 DO。每个登录用户保存自己的云效用户名和加密令牌。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cr_user_git_credential")
public class UserGitCredentialDO extends AuditBaseDO {

    /** 云效登录名或 Git 用户名 */
    private String gitUsername;

    /** 加密后的 Git 令牌 */
    private String credential;

    /** 状态：1 正常，0 停用 */
    private Integer status;
}

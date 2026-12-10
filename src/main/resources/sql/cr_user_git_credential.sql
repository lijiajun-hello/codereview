-- 执行顺序：7（在 schema.sql 六张业务表之后）
-- 每个登录用户保存自己的云效/Git 用户名和加密令牌。不建唯一索引，应用层按 creator_id 保证一人一条。

CREATE TABLE IF NOT EXISTS `cr_user_git_credential` (
    `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `git_username` VARCHAR(128) NOT NULL COMMENT '云效登录名或 Git 用户名',
    `credential`   VARCHAR(512) NOT NULL COMMENT '加密后的 Git 令牌',
    `status`       TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1 正常，0 停用',
    `creator_id`   BIGINT       NOT NULL COMMENT '创建人 id',
    `creator_name` VARCHAR(64)  NOT NULL COMMENT '创建人姓名',
    `updater_id`   BIGINT       DEFAULT NULL COMMENT '更新人 id',
    `updater_name` VARCHAR(64)  DEFAULT NULL COMMENT '更新人姓名',
    `deleted`      TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0 未删，1 已删',
    `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_creator_id` (`creator_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户 Git 凭证表';

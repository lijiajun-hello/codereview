-- 代码审查服务建表脚本
-- 执行顺序：按文件内从上到下执行。业务表由本脚本创建，Agent 会话表由 MysqlAgentStateStore 自动创建。
-- 索引约定：不建唯一索引；不给时间、状态、是否类标记建索引。单表索引不超过 5 个。
-- 审计字段：creator_id/creator_name 由 MyBatis 拦截器在插入时自动填充，
--           updater_id/updater_name 在更新时自动填充，业务代码不手动赋值。

-- 1. 用户表（用户本身无创建人，保留通用时间与逻辑删除字段）
CREATE TABLE IF NOT EXISTS `sys_user` (
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `username`    VARCHAR(64)  NOT NULL COMMENT '登录名',
    `password`    VARCHAR(100) NOT NULL COMMENT 'BCrypt 密码哈希',
    `nickname`    VARCHAR(64)  DEFAULT NULL COMMENT '显示名',
    `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1 正常，0 禁用',
    `deleted`     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0 未删，1 已删',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_username` (`username`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户表';

-- 2. 仓库表
CREATE TABLE IF NOT EXISTS `cr_repository` (
    `id`             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`           VARCHAR(128) NOT NULL COMMENT '仓库名',
    `url`            VARCHAR(512) NOT NULL COMMENT 'HTTPS 或 SSH 地址',
    `default_branch` VARCHAR(128) DEFAULT NULL COMMENT '默认分支',
    `base_branch`    VARCHAR(128) DEFAULT 'main' COMMENT '基线分支，关键字相对它多出来的提交做筛选',
    `credential`     VARCHAR(512) DEFAULT NULL COMMENT '加密后的 Git 凭证',
    `status`         TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1 正常，0 停用',
    `creator_id`     BIGINT       NOT NULL COMMENT '创建人 id',
    `creator_name`   VARCHAR(64)  NOT NULL COMMENT '创建人姓名',
    `updater_id`     BIGINT       DEFAULT NULL COMMENT '更新人 id',
    `updater_name`   VARCHAR(64)  DEFAULT NULL COMMENT '更新人姓名',
    `deleted`        TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0 未删，1 已删',
    `create_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_creator_id` (`creator_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '代码仓库表';

-- 3. 审查任务表
CREATE TABLE IF NOT EXISTS `cr_review_task` (
    `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `repo_id`     BIGINT       NOT NULL COMMENT '仓库 id',
    `branch`      VARCHAR(128) NOT NULL COMMENT '目标分支',
    `base_branch` VARCHAR(128) DEFAULT 'main' COMMENT '基线分支',
    `keyword`     VARCHAR(128) NOT NULL COMMENT '提交筛选关键字',
    `commit_shas` TEXT         DEFAULT NULL COMMENT '命中的 commit SHA，逗号分隔',
    `status`      TINYINT      NOT NULL DEFAULT 0 COMMENT '状态：0 待处理，1 审查中，2 成功，3 失败，4 已取消',
    `error_msg`   VARCHAR(512) DEFAULT NULL COMMENT '失败原因',
    `creator_id`  BIGINT       NOT NULL COMMENT '创建人 id',
    `creator_name` VARCHAR(64) NOT NULL COMMENT '创建人姓名',
    `updater_id`  BIGINT       DEFAULT NULL COMMENT '更新人 id',
    `updater_name` VARCHAR(64) DEFAULT NULL COMMENT '更新人姓名',
    `deleted`     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0 未删，1 已删',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_creator_id` (`creator_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '审查任务表';

-- 4. 审查报告表
CREATE TABLE IF NOT EXISTS `cr_review_report` (
    `id`           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    `task_id`      BIGINT        NOT NULL COMMENT '任务 id',
    `score`        INT           DEFAULT NULL COMMENT '总体评分',
    `summary`      VARCHAR(1024) DEFAULT NULL COMMENT '摘要',
    `content`      MEDIUMTEXT    DEFAULT NULL COMMENT 'Markdown 报告正文',
    `creator_id`   BIGINT        NOT NULL COMMENT '创建人 id',
    `creator_name` VARCHAR(64)   NOT NULL COMMENT '创建人姓名',
    `updater_id`   BIGINT        DEFAULT NULL COMMENT '更新人 id',
    `updater_name` VARCHAR(64)   DEFAULT NULL COMMENT '更新人姓名',
    `deleted`      TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除：0 未删，1 已删',
    `create_time`  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_task_id` (`task_id`),
    KEY `idx_creator_id` (`creator_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '审查报告表';

-- 5. 审查问题表
CREATE TABLE IF NOT EXISTS `cr_finding` (
    `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `report_id`    BIGINT       NOT NULL COMMENT '报告 id',
    `task_id`      BIGINT       NOT NULL COMMENT '任务 id',
    `commit_sha`   VARCHAR(64)  DEFAULT NULL COMMENT '引入该问题的提交 SHA',
    `commit_msg`   VARCHAR(512) DEFAULT NULL COMMENT '提交说明',
    `file_path`    VARCHAR(512) DEFAULT NULL COMMENT '文件路径',
    `line_number`  INT          DEFAULT NULL COMMENT '行号',
    `severity`     VARCHAR(16)  NOT NULL COMMENT '严重级别：CRITICAL/MAJOR/MINOR/INFO',
    `category`     VARCHAR(32)  NOT NULL COMMENT '类别：SECURITY/QUALITY/PERFORMANCE',
    `title`        VARCHAR(256) NOT NULL COMMENT '问题标题',
    `description`  TEXT         DEFAULT NULL COMMENT '问题说明',
    `suggestion`   TEXT         DEFAULT NULL COMMENT '修复建议',
    `creator_id`   BIGINT       NOT NULL COMMENT '创建人 id',
    `creator_name` VARCHAR(64)  NOT NULL COMMENT '创建人姓名',
    `updater_id`   BIGINT       DEFAULT NULL COMMENT '更新人 id',
    `updater_name` VARCHAR(64)  DEFAULT NULL COMMENT '更新人姓名',
    `deleted`      TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0 未删，1 已删',
    `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_report_id` (`report_id`),
    KEY `idx_task_id` (`task_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '审查问题表';

-- 6. MQ 消息记录表
CREATE TABLE IF NOT EXISTS `mq_message` (
    `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `message_id`   VARCHAR(64)  NOT NULL COMMENT '消息唯一标识，取任务 id，用于幂等',
    `exchange`     VARCHAR(128) NOT NULL COMMENT '交换机',
    `routing_key`  VARCHAR(128) NOT NULL COMMENT '路由键',
    `queue`        VARCHAR(128) DEFAULT NULL COMMENT '消费队列',
    `body`         TEXT         DEFAULT NULL COMMENT '消息体 JSON',
    `status`       TINYINT      NOT NULL DEFAULT 0 COMMENT '状态：0 待发送，1 已发送，2 消费成功，3 消费失败',
    `retry_count`  INT          NOT NULL DEFAULT 0 COMMENT '重试次数',
    `error_msg`    VARCHAR(512) DEFAULT NULL COMMENT '失败原因',
    `creator_id`   BIGINT       NOT NULL COMMENT '创建人 id',
    `creator_name` VARCHAR(64)  NOT NULL COMMENT '创建人姓名',
    `updater_id`   BIGINT       DEFAULT NULL COMMENT '更新人 id',
    `updater_name` VARCHAR(64)  DEFAULT NULL COMMENT '更新人姓名',
    `deleted`      TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0 未删，1 已删',
    `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_message_id` (`message_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'MQ 消息记录表';

-- 7. 用户 Git 凭证表（每个登录用户自己的云效用户名和加密令牌）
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

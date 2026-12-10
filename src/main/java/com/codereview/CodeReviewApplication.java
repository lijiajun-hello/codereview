package com.codereview;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 代码审查服务启动类。
 *
 * 基于 AgentScope 2.1 实现，负责按用户隔离地审查指定分支上命中关键字的提交。
 */
@SpringBootApplication
@MapperScan("com.codereview.dal.mysql")
public class CodeReviewApplication {

    /**
     * 应用入口。
     *
     * @param args 启动参数
     */
    public static void main(String[] args) {
        SpringApplication.run(CodeReviewApplication.class, args);
    }
}

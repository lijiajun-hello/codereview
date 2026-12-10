package com.codereview.controller.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 创建审查任务入参。
 */
@Data
public class ReviewCreateReqVO {

    /** 仓库 id */
    @NotNull(message = "仓库 id 不能为空")
    private Long repoId;

    /** 目标分支 */
    @NotBlank(message = "目标分支不能为空")
    private String branch;

    /** 提交筛选关键字 */
    @NotBlank(message = "关键字不能为空")
    private String keyword;
}

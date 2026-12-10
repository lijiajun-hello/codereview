package com.codereview.service;

import com.codereview.controller.vo.FindingRespVO;
import com.codereview.controller.vo.PageRespVO;
import com.codereview.controller.vo.ReviewCreateReqVO;
import com.codereview.controller.vo.ReviewReportRespVO;
import com.codereview.controller.vo.ReviewTaskRespVO;

import java.util.List;

/**
 * 审查任务服务。负责提交审查、查询任务、报告和问题。
 */
public interface ReviewService {

    /**
     * 提交审查任务，创建任务记录并投递 MQ。
     *
     * @param reqVO 创建入参
     * @return 任务 id
     */
    Long submit(ReviewCreateReqVO reqVO);

    /**
     * 分页查询当前用户的任务列表。
     *
     * @param pageNo   页码，从 1 开始
     * @param pageSize 每页条数
     * @return 分页结果
     */
    PageRespVO<ReviewTaskRespVO> list(int pageNo, int pageSize);

    /**
     * 查询任务详情。
     *
     * @param taskId 任务 id
     * @return 任务详情
     */
    ReviewTaskRespVO detail(Long taskId);

    /**
     * 查询任务报告。
     *
     * @param taskId 任务 id
     * @return 报告
     */
    ReviewReportRespVO report(Long taskId);

    /**
     * 查询任务的全部问题。
     *
     * @param taskId 任务 id
     * @return 问题列表
     */
    List<FindingRespVO> findings(Long taskId);
}

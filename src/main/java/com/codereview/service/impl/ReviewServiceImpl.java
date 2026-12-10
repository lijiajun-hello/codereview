package com.codereview.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.codereview.controller.vo.FindingRespVO;
import com.codereview.controller.vo.PageRespVO;
import com.codereview.controller.vo.ReviewCreateReqVO;
import com.codereview.controller.vo.ReviewReportRespVO;
import com.codereview.controller.vo.ReviewTaskRespVO;
import com.codereview.dal.dataobject.FindingDO;
import com.codereview.dal.dataobject.RepositoryDO;
import com.codereview.dal.dataobject.ReviewReportDO;
import com.codereview.dal.dataobject.ReviewTaskDO;
import com.codereview.dal.mysql.FindingMapper;
import com.codereview.dal.mysql.RepositoryMapper;
import com.codereview.dal.mysql.ReviewReportMapper;
import com.codereview.dal.mysql.ReviewTaskMapper;
import com.codereview.enums.ReviewStatus;
import com.codereview.framework.context.LoginUserContext;
import com.codereview.framework.exception.BizException;
import com.codereview.framework.exception.ErrorCode;
import com.codereview.mq.ReviewTaskProducer;
import com.codereview.mq.message.ReviewTaskMessage;
import com.codereview.service.ReviewService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.annotation.Resource;

/**
 * 审查任务服务实现。提交审查并查询任务、报告、问题。
 */
@Slf4j
@Service
public class ReviewServiceImpl implements ReviewService {

    /** 单用户最多允许的进行中任务数 */
    @Value("${codereview.max-running-per-user:1}")
    private int maxRunningPerUser;

    /*===================================mapper start=====================================*/

    @Resource
    private ReviewTaskMapper reviewTaskMapper;

    @Resource
    private RepositoryMapper repositoryMapper;

    @Resource
    private ReviewReportMapper reviewReportMapper;

    @Resource
    private FindingMapper findingMapper;

    /*===================================mapper end=====================================*/

    /*===================================other start=====================================*/

    @Resource
    private ReviewTaskProducer reviewTaskProducer;

    /*===================================other end=====================================*/

    /**
     * 提交审查任务。
     *
     * @param reqVO 创建入参
     * @return 任务 id
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long submit(ReviewCreateReqVO reqVO) {
        Long userId = LoginUserContext.getUserId();
        RepositoryDO repo = getOwnedRepo(reqVO.getRepoId());

        // 限制单用户进行中的任务数
        long running = reviewTaskMapper.selectCount(new LambdaQueryWrapper<ReviewTaskDO>()
                .eq(ReviewTaskDO::getCreatorId, userId)
                .in(ReviewTaskDO::getStatus, ReviewStatus.PENDING, ReviewStatus.RUNNING));
        if (running >= maxRunningPerUser) {
            throw new BizException(ErrorCode.TASK_ALREADY_RUNNING);
        }

        // 创建任务，基线分支取仓库快照
        ReviewTaskDO task = new ReviewTaskDO();
        task.setRepoId(repo.getId());
        task.setBranch(reqVO.getBranch());
        task.setBaseBranch(repo.getBaseBranch());
        task.setKeyword(reqVO.getKeyword());
        task.setStatus(ReviewStatus.PENDING);
        reviewTaskMapper.insert(task);

        // 事务提交后再发 MQ，避免库还没落库消费者就来了
        Long taskId = task.getId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                ReviewTaskMessage message = new ReviewTaskMessage();
                message.setTaskId(taskId);
                reviewTaskProducer.send(message);
            }
        });

        log.info("submit review task, taskId={}, userId={}", taskId, userId);
        return taskId;
    }

    /**
     * 分页查询任务列表。
     *
     * @param pageNo   页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    @Override
    public PageRespVO<ReviewTaskRespVO> list(int pageNo, int pageSize) {
        Page<ReviewTaskDO> page = new Page<>(pageNo, pageSize);
        reviewTaskMapper.selectPage(page, new LambdaQueryWrapper<ReviewTaskDO>()
                .eq(ReviewTaskDO::getCreatorId, LoginUserContext.getUserId())
                .orderByDesc(ReviewTaskDO::getId));

        // 批量取仓库名，避免逐条查询
        Map<Long, String> repoNameMap = loadRepoNameMap(page.getRecords());

        List<ReviewTaskRespVO> list = new ArrayList<>();
        for (ReviewTaskDO task : page.getRecords()) {
            list.add(toTaskRespVO(task, repoNameMap.get(task.getRepoId())));
        }

        PageRespVO<ReviewTaskRespVO> result = new PageRespVO<>();
        result.setTotal(page.getTotal());
        result.setList(list);
        return result;
    }

    /**
     * 查询任务详情。
     *
     * @param taskId 任务 id
     * @return 任务详情
     */
    @Override
    public ReviewTaskRespVO detail(Long taskId) {
        ReviewTaskDO task = getOwnedTask(taskId);
        RepositoryDO repo = repositoryMapper.selectById(task.getRepoId());
        return toTaskRespVO(task, repo == null ? null : repo.getName());
    }

    /**
     * 查询任务报告。
     *
     * @param taskId 任务 id
     * @return 报告
     */
    @Override
    public ReviewReportRespVO report(Long taskId) {
        getOwnedTask(taskId);
        ReviewReportDO report = reviewReportMapper.selectOne(new LambdaQueryWrapper<ReviewReportDO>()
                .eq(ReviewReportDO::getTaskId, taskId));
        if (report == null) {
            return null;
        }
        ReviewReportRespVO vo = new ReviewReportRespVO();
        vo.setId(report.getId());
        vo.setTaskId(report.getTaskId());
        vo.setScore(report.getScore());
        vo.setSummary(report.getSummary());
        vo.setContent(report.getContent());
        return vo;
    }

    /**
     * 查询任务问题列表。
     *
     * @param taskId 任务 id
     * @return 问题列表
     */
    @Override
    public List<FindingRespVO> findings(Long taskId) {
        getOwnedTask(taskId);
        List<FindingDO> findings = findingMapper.selectList(new LambdaQueryWrapper<FindingDO>()
                .eq(FindingDO::getTaskId, taskId)
                .orderByAsc(FindingDO::getId));

        List<FindingRespVO> result = new ArrayList<>();
        for (FindingDO finding : findings) {
            FindingRespVO vo = new FindingRespVO();
            vo.setId(finding.getId());
            vo.setFilePath(finding.getFilePath());
            vo.setLineNumber(finding.getLineNumber());
            vo.setSeverity(finding.getSeverity());
            vo.setCategory(finding.getCategory());
            vo.setTitle(finding.getTitle());
            vo.setDescription(finding.getDescription());
            vo.setSuggestion(finding.getSuggestion());
            result.add(vo);
        }
        return result;
    }

    /**
     * 查询仓库并校验归属。
     *
     * @param repoId 仓库 id
     * @return 仓库
     */
    private RepositoryDO getOwnedRepo(Long repoId) {
        RepositoryDO repo = repositoryMapper.selectById(repoId);
        if (repo == null || !LoginUserContext.canAccess(repo.getCreatorId())) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
        return repo;
    }

    /**
     * 查询任务并校验归属。
     *
     * @param taskId 任务 id
     * @return 任务
     */
    private ReviewTaskDO getOwnedTask(Long taskId) {
        ReviewTaskDO task = reviewTaskMapper.selectById(taskId);
        if (task == null || !LoginUserContext.canAccess(task.getCreatorId())) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
        return task;
    }

    /**
     * 批量加载任务对应的仓库名。
     *
     * @param tasks 任务列表
     * @return 仓库 id 到仓库名的映射
     */
    private Map<Long, String> loadRepoNameMap(List<ReviewTaskDO> tasks) {
        Map<Long, String> map = new HashMap<>();
        if (tasks.isEmpty()) {
            return map;
        }
        List<Long> repoIds = new ArrayList<>();
        for (ReviewTaskDO task : tasks) {
            if (!repoIds.contains(task.getRepoId())) {
                repoIds.add(task.getRepoId());
            }
        }
        List<RepositoryDO> repos = repositoryMapper.selectBatchIds(repoIds);
        for (RepositoryDO repo : repos) {
            map.put(repo.getId(), repo.getName());
        }
        return map;
    }

    /**
     * 任务 DO 转响应 VO。
     *
     * @param task     任务 DO
     * @param repoName 仓库名
     * @return 响应 VO
     */
    private ReviewTaskRespVO toTaskRespVO(ReviewTaskDO task, String repoName) {
        ReviewTaskRespVO vo = new ReviewTaskRespVO();
        vo.setId(task.getId());
        vo.setRepoId(task.getRepoId());
        vo.setRepoName(repoName);
        vo.setBranch(task.getBranch());
        vo.setBaseBranch(task.getBaseBranch());
        vo.setKeyword(task.getKeyword());
        vo.setCommitShas(task.getCommitShas());
        vo.setStatus(task.getStatus());
        vo.setErrorMsg(task.getErrorMsg());
        vo.setCreateTime(task.getCreateTime());
        return vo;
    }
}

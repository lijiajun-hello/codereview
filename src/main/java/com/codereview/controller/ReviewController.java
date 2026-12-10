package com.codereview.controller;

import com.codereview.controller.vo.FindingRespVO;
import com.codereview.controller.vo.PageRespVO;
import com.codereview.controller.vo.ReviewCreateReqVO;
import com.codereview.controller.vo.ReviewReportRespVO;
import com.codereview.controller.vo.ReviewTaskRespVO;
import com.codereview.framework.web.ApiResult;
import com.codereview.service.ReviewProgressService;
import com.codereview.service.ReviewService;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;

import jakarta.annotation.Resource;

/**
 * 审查任务接口。
 */
@Slf4j
@RestController
@RequestMapping("/api/reviews")
public class ReviewController {

    /** SSE 超时时间，30 分钟 */
    private static final long SSE_TIMEOUT_MS = 30 * 60 * 1000L;

    /** SSE 轮询间隔 */
    private static final long SSE_POLL_MS = 1000L;

    /*===================================service start=====================================*/

    @Resource
    private ReviewService reviewService;

    @Resource
    private ReviewProgressService reviewProgressService;

    /*===================================service end=====================================*/

    /**
     * 提交审查任务。
     *
     * @param reqVO 创建入参
     * @return 任务 id
     */
    @PostMapping
    public ApiResult<Long> submit(@Valid @RequestBody ReviewCreateReqVO reqVO) {
        return ApiResult.success(reviewService.submit(reqVO));
    }

    /**
     * 分页查询任务列表。
     *
     * @param pageNo   页码，从 1 开始
     * @param pageSize 每页条数
     * @return 分页结果
     */
    @GetMapping
    public ApiResult<PageRespVO<ReviewTaskRespVO>> list(@RequestParam(defaultValue = "1") int pageNo,
                                                        @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResult.success(reviewService.list(pageNo, pageSize));
    }

    /**
     * 查询任务详情。
     *
     * @param id 任务 id
     * @return 任务详情
     */
    @GetMapping("/{id}")
    public ApiResult<ReviewTaskRespVO> detail(@PathVariable Long id) {
        return ApiResult.success(reviewService.detail(id));
    }

    /**
     * 查询任务报告。
     *
     * @param id 任务 id
     * @return 报告
     */
    @GetMapping("/{id}/report")
    public ApiResult<ReviewReportRespVO> report(@PathVariable Long id) {
        return ApiResult.success(reviewService.report(id));
    }

    /**
     * 查询任务问题列表。
     *
     * @param id 任务 id
     * @return 问题列表
     */
    @GetMapping("/{id}/findings")
    public ApiResult<List<FindingRespVO>> findings(@PathVariable Long id) {
        return ApiResult.success(reviewService.findings(id));
    }

    /**
     * 订阅审查进度。浏览器 EventSource 可用 query 参数 token 传登录态。
     *
     * @param id 任务 id
     * @return SSE 流
     */
    @GetMapping(value = "/{id}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter events(@PathVariable Long id) {
        // 校验归属后再推送
        reviewService.detail(id);
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        Thread thread = new Thread(() -> pushProgress(id, emitter), "review-sse-" + id);
        thread.setDaemon(true);
        thread.start();
        return emitter;
    }

    /**
     * 轮询 Redis 进度并推送给前端，结束后关闭连接。
     *
     * @param taskId  任务 id
     * @param emitter SSE 连接
     */
    private void pushProgress(Long taskId, SseEmitter emitter) {
        int sent = 0;
        try {
            while (true) {
                List<String> events = reviewProgressService.list(taskId);
                for (int i = sent; i < events.size(); i++) {
                    emitter.send(SseEmitter.event().name("progress").data(events.get(i)));
                }
                sent = events.size();
                if (reviewProgressService.isDone(taskId)) {
                    emitter.send(SseEmitter.event().name("done").data("ok"));
                    emitter.complete();
                    return;
                }
                Thread.sleep(SSE_POLL_MS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            emitter.complete();
        } catch (IOException e) {
            log.warn("sse push stopped, taskId={}", taskId);
            emitter.complete();
        }
    }
}

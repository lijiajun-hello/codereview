package com.codereview.service.impl;

import com.codereview.service.ReviewProgressService;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import jakarta.annotation.Resource;

/**
 * 审查进度服务实现。进度以 Redis List 保存，结束标记单独一个 key。
 */
@Service
public class ReviewProgressServiceImpl implements ReviewProgressService {

    /** 进度列表 key 前缀 */
    private static final String KEY_PREFIX = "cr:progress:";

    /** 结束标记 key 前缀 */
    private static final String DONE_PREFIX = "cr:progress:done:";

    /** 进度过期时间 */
    private static final Duration TTL = Duration.ofHours(2);

    /*===================================other start=====================================*/

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /*===================================other end=====================================*/

    /**
     * 追加一条进度。
     *
     * @param taskId  任务 id
     * @param message 进度说明
     */
    @Override
    public void append(Long taskId, String message) {
        String key = KEY_PREFIX + taskId;
        stringRedisTemplate.opsForList().rightPush(key, message);
        stringRedisTemplate.expire(key, TTL);
    }

    /**
     * 读取已有进度。
     *
     * @param taskId 任务 id
     * @return 进度列表
     */
    @Override
    public List<String> list(Long taskId) {
        List<String> events = stringRedisTemplate.opsForList().range(KEY_PREFIX + taskId, 0, -1);
        return events == null ? new ArrayList<>() : events;
    }

    /**
     * 标记任务进度结束。
     *
     * @param taskId 任务 id
     */
    @Override
    public void markDone(Long taskId) {
        String key = DONE_PREFIX + taskId;
        stringRedisTemplate.opsForValue().set(key, "1", TTL);
    }

    /**
     * 判断进度是否已结束。
     *
     * @param taskId 任务 id
     * @return 已结束返回 true
     */
    @Override
    public boolean isDone(Long taskId) {
        return Boolean.TRUE.equals(stringRedisTemplate.hasKey(DONE_PREFIX + taskId));
    }
}

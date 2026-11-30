package com.edu.aitutor.module.track.controller;

import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.track.dto.TrackBatchRequest;
import com.edu.aitutor.module.track.service.FeatureService;
import com.edu.aitutor.module.track.service.TrackService;
import com.edu.aitutor.module.track.vo.FeatureVO;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 埋点采集与实时特征查询接口。
 * 两个接口都需要登录（不在 Security 白名单），userId 从 JWT 取，不信任前端传值。
 */
@RestController
@RequestMapping("/api/v1/track")
public class TrackController {

    @Resource
    private TrackService trackService;
    @Resource
    private FeatureService featureService;

    /**
     * 批量上报埋点事件。前端 SDK 满 10 条或 5 秒 flush 一次调本接口。
     */
    @PostMapping("/batch")
    public Result<Void> batch(@Valid @RequestBody TrackBatchRequest request) {
        Long userId = SecurityUtils.currentUserId();
        if (userId == null) {
            return Result.error(401, "未登录");
        }
        trackService.recordBatch(userId, request.getEvents());
        return Result.success(null);
    }

    /**
     * 查询当前用户的实时特征（近 1h / 24h 滑动窗口）。
     * 演示：页面上点几下 → 刷新本接口 → 数值立刻变化。
     */
    @GetMapping("/feature/mine")
    public Result<FeatureVO> mine() {
        Long userId = SecurityUtils.currentUserId();
        if (userId == null) {
            return Result.error(401, "未登录");
        }
        return Result.success(featureService.getMine(userId));
    }

    /**
     * 队列状态（演示反压：积压量 + 丢弃数）。
     */
    @GetMapping("/queue/stats")
    public Result<Object> queueStats() {
        return Result.success(featureService.getQueueStats());
    }
}

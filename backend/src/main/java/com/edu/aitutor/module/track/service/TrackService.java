package com.edu.aitutor.module.track.service;

import com.edu.aitutor.module.track.dto.TrackEventItem;
import com.edu.aitutor.module.track.entity.TrackEvent;
import com.edu.aitutor.module.track.mapper.TrackEventMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 埋点采集入口服务：落库 + 投递缓冲队列。
 * 单一入口原则：所有前端上报都走 recordBatch，禁止在业务代码里再手动写 track_event。
 */
@Slf4j
@Service
public class TrackService {

    public static final String CUSTOM_COURSE = "custom_course";
    public static final String CUSTOM_COURSE_PAGE = "/courses";
    private static final long MAX_COURSE_EVENT_DELAY_MS = 5 * 60_000L;
    private static final Set<String> CLIENT_COURSE_EVENTS = Set.of("click", "share", "stay", "course_rec_view");
    private static final int INSERT_CHUNK = 500;

    @Resource
    private TrackEventMapper trackEventMapper;
    @Resource
    private TrackQueueService trackQueueService;

    // ===== 【2.2 事件校验｜开始】 ===== 检查学生身份、课程是否已发布、行为类型和停留时长，修正异常时间戳。
    // 课程埋点仅接收学生对已发布自建课的允许事件。
    public void recordClientBatch(Long userId, List<TrackEventItem> items, boolean canTrackCustomCourses) {
        List<Long> requestedIds = canTrackCustomCourses ? items.stream()
                .filter(this::isCourseEvent)
                .map(TrackEventItem::getTargetId)
                .filter(Objects::nonNull)
                .filter(id -> id > 0)
                .distinct().toList() : List.of();
        Set<Long> activeIds = requestedIds.isEmpty() ? Set.of()
                : new HashSet<>(trackEventMapper.publishedCustomCourseIds(requestedIds));
        List<TrackEventItem> accepted = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (TrackEventItem item : items) {
            if (isCourseEvent(item)) {
                if (!canTrackCustomCourses || !CLIENT_COURSE_EVENTS.contains(item.getEventType()) || item.getTargetId() == null
                        || !activeIds.contains(item.getTargetId())) continue;
                if ("stay".equals(item.getEventType())) {
                    if (item.getStayMs() == null || item.getStayMs() < 1000 || item.getStayMs() > 300000) continue;
                } else {
                    item.setStayMs(null);
                }
                item.setTargetType(CUSTOM_COURSE);
                item.setPagePath(CUSTOM_COURSE_PAGE);
                // 客户端时钟异常或延迟超过 5 分钟时，用接收时间进入窗口计算。
                Long timestamp = item.getClientTs();
                item.setClientTs(timestamp == null || timestamp > now || timestamp < now - MAX_COURSE_EVENT_DELAY_MS
                        ? now : timestamp);
            }
            accepted.add(item);
        }
        recordBatch(userId, accepted);
    }
    // ===== 【2.2 事件校验｜结束】 =====

    private boolean isCourseEvent(TrackEventItem item) {
        return item.getTargetType() != null && CUSTOM_COURSE.equalsIgnoreCase(item.getTargetType().strip());
    }

    // ===== 【2.3 批量落库｜开始】 ===== 将行为整理成数据库记录，每批最多写入 500 条，有事务时等提交后再入队。
    /**
     * 接收一批事件：先落库（事实源），再投队列（供实时消费）。
     * 落库失败直接抛异常让接口返回错误，前端会重试；投队列失败（队列满）静默丢弃。
     */
    public void recordBatch(Long userId, List<TrackEventItem> items) {
        long now = System.currentTimeMillis();
        List<TrackEvent> events = new ArrayList<>(items.size());
        for (TrackEventItem item : items) {
            TrackEvent e = new TrackEvent();
            e.setUserId(userId);                              // 服务端注入，不信前端
            e.setEventType(item.getEventType());
            e.setTargetType(item.getTargetType());
            e.setTargetId(item.getTargetId());
            e.setPagePath(item.getPagePath());
            e.setStayMs(item.getStayMs());
            e.setClientTs(item.getClientTs() != null ? item.getClientTs() : now);
            e.setSessionId(item.getSessionId());
            events.add(e);
        }
        // 分片写入 MySQL 的 track_event，供原始流水查询和后续聚合使用。
        for (int i = 0; i < events.size(); i += INSERT_CHUNK) {
            List<TrackEvent> chunk = events.subList(i, Math.min(i + INSERT_CHUNK, events.size()));
            trackEventMapper.insertBatch(chunk);
        }
        log.info("[埋点] 批量接收完成 userId={} count={}", userId, events.size());
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    enqueue(events);
                }
            });
        } else {
            enqueue(events);
        }
    }
    // ===== 【2.3 批量落库｜结束】 =====

    private void enqueue(List<TrackEvent> events) {
        events.forEach(trackQueueService::offer);
        log.debug("[埋点] 接收 {} 条事件，队列积压 {}", events.size(), trackQueueService.size());
    }
}

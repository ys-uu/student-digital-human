package com.edu.aitutor.module.track.service;

import com.edu.aitutor.module.track.dto.TrackEventItem;
import com.edu.aitutor.module.track.entity.TrackEvent;
import com.edu.aitutor.module.track.mapper.TrackEventMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 埋点采集入口服务：落库 + 投递缓冲队列。
 * 单一入口原则：所有前端上报都走 recordBatch，禁止在业务代码里再手动写 track_event。
 */
@Slf4j
@Service
public class TrackService {

    private static final int INSERT_CHUNK = 500;

    @Resource
    private TrackEventMapper trackEventMapper;
    @Resource
    private TrackQueueService trackQueueService;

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
            events.add(e);
        }
        // 分片落库
        for (int i = 0; i < events.size(); i += INSERT_CHUNK) {
            List<TrackEvent> chunk = events.subList(i, Math.min(i + INSERT_CHUNK, events.size()));
            trackEventMapper.insertBatch(chunk);
        }
        // 投递缓冲队列（满了丢弃，不阻塞）
        for (TrackEvent e : events) {
            trackQueueService.offer(e);
        }
        log.debug("[埋点] 接收 {} 条事件，队列积压 {}", events.size(), trackQueueService.size());
    }
}

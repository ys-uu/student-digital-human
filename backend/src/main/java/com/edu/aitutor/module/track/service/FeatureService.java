package com.edu.aitutor.module.track.service;

import com.edu.aitutor.common.RedisKeys;
import com.edu.aitutor.module.track.entity.TrackEvent;
import com.edu.aitutor.module.track.vo.FeatureVO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 实时特征计算服务（档位 A：纯 Spring Boot 实现，不依赖大数据组件）。
 *
 * <p>数据流：采集接口落库 → TrackQueueService 缓冲 → {@link #consume()} 微批消费
 * → 写 Redis 滑动窗口（分钟桶）→ {@link #getMine(Long)} 查询近 1h/24h 特征。</p>
 *
 * <p>这是 PPT「固定延迟任务」的活教材：consume 用 @Scheduled(fixedDelay) 每秒跑一次，
 * 体现「微批 + 窗口」的流计算思想；数据量大了只需把计算层换成 Flink/Kafka Streams，
 * 埋点和存储不动。</p>
 */
@Slf4j
@Service
public class FeatureService {

    /** 单次微批最多消费 500 条，避免一次 drain 把内存吃满 */
    private static final int CONSUME_BATCH = 500;
    /** 窗口桶保留 25h（覆盖近 24h 查询 + 余量） */
    private static final long WINDOW_TTL_SECONDS = 25 * 3600L;
    /** 一分钟毫秒数 */
    private static final long MINUTE_MS = 60_000L;

    @Resource
    private TrackQueueService trackQueueService;
    @Resource(name = "stringRedisTemplate")
    private StringRedisTemplate redis;

    /**
     * 微批消费器：固定延迟 1 秒，从队列取一批 → 写 Redis 滑动窗口。
     * 注意：DB 落库已在 TrackService.recordBatch 同步完成，这里只维护实时特征窗口，
     * 不再写 DB（避免双写）。跑在调度线程池（sched-*）上，不占用请求线程。
     */
    @Scheduled(fixedDelayString = "${job.track-consumer.fixed-delay-ms:1000}")
    public void consume() {
        List<TrackEvent> batch = trackQueueService.drain(CONSUME_BATCH);
        if (batch.isEmpty()) {
            return;
        }
        // 写 Redis（实时特征立即生效，演示核心）；失败只记日志，不影响已落库的事实源
        try {
            ingestToRedis(batch);
        } catch (Exception e) {
            log.warn("[埋点] 写 Redis 窗口失败：{}", e.getMessage());
        }
    }

    /**
     * 把一批事件聚合进 Redis 滑动窗口（本地先合并同桶，减少 Redis 往返）。
     */
    private void ingestToRedis(List<TrackEvent> events) {
        // key = userId:eventType:bucket -> delta
        Map<String, Long> cntDelta = new LinkedHashMap<>();
        // key = userId:bucket -> delta
        Map<String, Long> staySumDelta = new LinkedHashMap<>();
        Map<String, Long> stayCntDelta = new LinkedHashMap<>();

        for (TrackEvent e : events) {
            long bucket = (e.getClientTs() != null ? e.getClientTs() : System.currentTimeMillis()) / MINUTE_MS;
            String type = e.getEventType();
            cntDelta.merge(e.getUserId() + ":" + type + ":" + bucket, 1L, Long::sum);
            if ("stay".equals(type) && e.getStayMs() != null && e.getStayMs() > 0) {
                String kb = e.getUserId() + ":" + bucket;
                staySumDelta.merge(kb, (long) e.getStayMs(), Long::sum);
                stayCntDelta.merge(kb, 1L, Long::sum);
            }
        }
        // 计数桶：首次 increment 返回 1 时设 TTL，避免每次都刷新 TTL 导致永不过期
        for (Map.Entry<String, Long> en : cntDelta.entrySet()) {
            String[] p = en.getKey().split(":");
            String key = String.format(RedisKeys.TRACK_CNT, p[0], p[1], p[2]);
            Long val = redis.opsForValue().increment(key, en.getValue());
            if (val != null && val.equals(en.getValue())) {
                redis.expire(key, java.time.Duration.ofSeconds(WINDOW_TTL_SECONDS));
            }
        }
        for (Map.Entry<String, Long> en : staySumDelta.entrySet()) {
            String[] p = en.getKey().split(":");
            String key = String.format(RedisKeys.TRACK_STAY_SUM, p[0], p[1]);
            Long val = redis.opsForValue().increment(key, en.getValue());
            if (val != null && val.equals(en.getValue())) {
                redis.expire(key, java.time.Duration.ofSeconds(WINDOW_TTL_SECONDS));
            }
        }
        for (Map.Entry<String, Long> en : stayCntDelta.entrySet()) {
            String[] p = en.getKey().split(":");
            String key = String.format(RedisKeys.TRACK_STAY_CNT, p[0], p[1]);
            Long val = redis.opsForValue().increment(key, en.getValue());
            if (val != null && val.equals(en.getValue())) {
                redis.expire(key, java.time.Duration.ofSeconds(WINDOW_TTL_SECONDS));
            }
        }
    }

    /**
     * 查询当前用户实时特征（近 1h / 24h 滑动窗口）。
     */
    public FeatureVO getMine(Long userId) {
        long nowBucket = System.currentTimeMillis() / MINUTE_MS;

        long click1h = sumCntWindow(userId, "click", nowBucket, 60);
        long click24h = sumCntWindow(userId, "click", nowBucket, 1440);
        long like24h = sumCntWindow(userId, "like", nowBucket, 1440);
        long favorite24h = sumCntWindow(userId, "favorite", nowBucket, 1440);
        long share24h = sumCntWindow(userId, "share", nowBucket, 1440);
        long staySum24h = sumWindow(String.format(RedisKeys.TRACK_STAY_SUM, userId, "%s"), nowBucket, 1440);
        long stayCnt24h = sumWindow(String.format(RedisKeys.TRACK_STAY_CNT, userId, "%s"), nowBucket, 1440);

        FeatureVO vo = new FeatureVO();
        vo.setClickCount1h(click1h);
        vo.setClickCount24h(click24h);
        vo.setLikeCount24h(like24h);
        vo.setFavoriteCount24h(favorite24h);
        vo.setShareCount24h(share24h);
        vo.setStayCount24h(stayCnt24h);
        vo.setTotalStayMs24h(staySum24h);
        vo.setLikeRate24h(click24h > 0 ? (double) like24h / click24h : 0);
        vo.setAvgStayMs24h(stayCnt24h > 0 ? (double) staySum24h / stayCnt24h : 0);

        long total24h = click24h + like24h + favorite24h + share24h + stayCnt24h;
        vo.setActiveLevel(total24h >= 100 ? "HIGH" : (total24h >= 20 ? "MID" : "LOW"));
        return vo;
    }

    private long sumCntWindow(Long userId, String eventType, long nowBucket, int minutes) {
        return sumWindow(String.format(RedisKeys.TRACK_CNT, userId, eventType, "%s"), nowBucket, minutes);
    }

    /**
     * 对过去 minutes 个分钟桶的 key 做批量求和。
     * 用 multiGet（单条 MGET 命令）而非 executePipelined：
     * 后者回调里的 connection 是 JDK 动态代理，强转 StringRedisConnection 会抛 ClassCastException。
     */
    private long sumWindow(String keyPattern, long nowBucket, int minutes) {
        List<String> keys = new ArrayList<>(minutes);
        for (int i = minutes - 1; i >= 0; i--) {
            keys.add(String.format(keyPattern, nowBucket - i));
        }
        List<String> values = redis.opsForValue().multiGet(keys);
        long sum = 0;
        if (values != null) {
            for (String v : values) {
                if (v != null && !v.isEmpty()) {
                    try {
                        sum += Long.parseLong(v);
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        return sum;
    }

    /**
     * 暴露队列积压与丢弃计数（演示反压用）。
     */
    public Map<String, Object> getQueueStats() {
        Map<String, Object> m = new HashMap<>();
        m.put("queueSize", trackQueueService.size());
        m.put("droppedCount", trackQueueService.getDroppedCount());
        return m;
    }
}

package com.edu.aitutor.module.course;

import com.edu.aitutor.framework.log.MdcTaskDecorator;
import com.edu.aitutor.framework.schedule.ScheduledTaskGuard;
import com.edu.aitutor.module.course.CourseFeatureMapper.WindowSignal;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Slf4j
@Service
public class CourseFeatureStore {
    private static final String KEY = "course:{recommendation}:snapshot";
    private static final String ITEMS = "items";
    /** 退避标识：数据库不可用时远程 2s 一次的白跑要按它退避 */
    private static final String REFRESH_TASK = "course-feature-refresh";
    private static final long MINUTE = 60_000L;
    private static final long IDLE_REFRESH_MS = 15_000;
    private static final DefaultRedisScript<Long> PUBLISH = new DefaultRedisScript<>("""
            redis.call('DEL', KEYS[2])
            for i = 2, #ARGV, 2 do
                redis.call('HSET', KEYS[2], ARGV[i], ARGV[i+1])
            end
            redis.call('EXPIRE', KEYS[2], ARGV[1])
            redis.call('RENAME', KEYS[2], KEYS[1])
            return 1
            """, Long.class);

    public record Item(int subjectType, double heat, long impressions5m, long clicks5m) {
        static final Item EMPTY = new Item(0, 0, 0, 0);

        Item add(WindowSignal signal) {
            return new Item(signal.subjectType(), heat + signal.heat(), impressions5m + signal.impressions5m(),
                    clicks5m + signal.clicks5m());
        }
    }

    public record User(Map<Integer, Double> subjects) {}

    public record Features(Map<String, Item> items, Map<Integer, Double> subjects) {
        static final Features EMPTY = new Features(Map.of(), Map.of());
    }

    private final CourseFeatureMapper mapper;
    private final StringRedisTemplate redis;
    private final HashOperations<String, String, String> hashes;
    private final ObjectMapper json;
    private final ScheduledTaskGuard taskGuard;
    private final ThreadPoolTaskExecutor onlineReads = createOnlineReads();
    private long lastEventId = -1;
    private long lastRefresh;
    private long nextWarning;

    public CourseFeatureStore(CourseFeatureMapper mapper, StringRedisTemplate redis, ObjectMapper json,
                              ScheduledTaskGuard taskGuard) {
        this.mapper = mapper;
        this.redis = redis;
        this.hashes = redis.opsForHash();
        this.json = json;
        this.taskGuard = taskGuard;
    }

    /**
     * 读取快照的专用线程池：核心 0 + SynchronousQueue，突发最多 4 个线程，满了直接拒绝，
     * 由 {@link #read(long)} 兜底返回空特征，绝不阻塞业务线程。
     *
     * <p>用 Spring 的 {@link ThreadPoolTaskExecutor} 而不是原生 {@code ThreadPoolExecutor}，
     * 是为了能装配 {@link MdcTaskDecorator}：traceId 在提交时快照、在工作线程恢复，日志链路不断。
     */
    private static ThreadPoolTaskExecutor createOnlineReads() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(0);
        executor.setMaxPoolSize(4);
        executor.setKeepAliveSeconds(15);
        executor.setQueueCapacity(0);   // 0 → SynchronousQueue，不排队、满载即拒绝
        executor.setThreadNamePrefix("course-feature-read");
        executor.setTaskDecorator(new MdcTaskDecorator());
        executor.setWaitForTasksToCompleteOnShutdown(false);   // 关闭时直接中断，等价原 shutdownNow
        executor.initialize();
        return executor;
    }

    // ===== 【3.2 定时汇总｜开始】 ===== 默认每轮结束 2 秒后再检查。按课程累加热度和次数，按学生和学科累加兴趣分。
    @Scheduled(fixedDelayString = "${job.course-feature.fixed-delay-ms:2000}")
    public void refresh() {
        // 数据库/Redis 不可用时进入退避：跳过执行而不是每 2 秒白跑一次（日志也随之收敛）
        if (!taskGuard.allow(REFRESH_TASK)) {
            return;
        }
        long now = System.currentTimeMillis();
        try {
            long eventId = mapper.latestEventId();
            // 能查到事件就说明数据库已经恢复：先清退避状态，再判断是否需要重建快照。
            // 否则「无新事件 → 提前 return」会让退避状态永远清不掉，库好了也一直按 60s 跑。
            taskGuard.recordSuccess(REFRESH_TASK);
            if (eventId == lastEventId && now - lastRefresh < IDLE_REFRESH_MS) return;
            Map<String, Item> items = new HashMap<>();
            Map<Long, Map<Integer, Double>> interests = new HashMap<>();
            for (WindowSignal row : mapper.currentWindow(now, now - 1440 * MINUTE, now - 60 * MINUTE, now - 5 * MINUTE)) {
                items.compute(row.courseId(), (id, current) -> (current == null ? Item.EMPTY : current).add(row));
                if (row.interest() > 0) {
                    interests.computeIfAbsent(row.studentId(), ignored -> new HashMap<>())
                            .merge(row.subjectType(), row.interest(), Double::sum);
                }
            }
            Map<String, String> snapshot = new HashMap<>();
            snapshot.put(ITEMS, json.writeValueAsString(items));
            interests.forEach((student, subjects) -> snapshot.put(userField(student), json.writeValueAsString(new User(subjects))));
            replaceSnapshot(snapshot);
            lastEventId = eventId;
            lastRefresh = now;
        } catch (RuntimeException error) {
            // 首次失败带堆栈，之后每次退避只打一行摘要（连续次数 / 根因 / SQLState）
            taskGuard.recordFailure(REFRESH_TASK, "刷新课程实时特征失败", error);
        }
    }
    // ===== 【3.2 定时汇总｜结束】 =====

    public Features read(long studentId) {
        try {
            return onlineReads.submit(() -> readSnapshot(studentId))
                    .get(120, TimeUnit.MILLISECONDS);
        } catch (InterruptedException error) {
            log.debug("读取课程实时特征被中断", error);
            Thread.currentThread().interrupt();
        } catch (TimeoutException | RejectedExecutionException | ExecutionException error) {
            warn("读取课程实时特征失败", error);
        }
        return Features.EMPTY;
    }

    @PreDestroy
    void stopOnlineReads() {
        onlineReads.shutdown();
    }

    // ===== 【4.2 读取｜开始】 ===== Redis 一次读取课程统计和当前学生的兴趣分，没有个人记录时用空的兴趣表。
    private Features readSnapshot(long studentId) {
        List<String> values = hashes.multiGet(KEY, List.of(ITEMS, userField(studentId)));
        if (values == null || values.isEmpty() || values.get(0) == null) return Features.EMPTY;
        var mapType = json.getTypeFactory().constructMapType(HashMap.class, String.class, Item.class);
        Map<String, Item> items = json.readValue(values.get(0), mapType);
        User user = values.get(1) == null ? new User(Map.of()) : json.readValue(values.get(1), User.class);
        return new Features(items, user.subjects());
    }
    // ===== 【4.2 读取｜结束】 =====

    // ===== 【3.3 写入｜开始】 ===== Redis 把课程统计和学生兴趣先写到临时键，再整体替换旧快照，有效期 45 秒。
    private void replaceSnapshot(Map<String, String> snapshot) {
        List<String> args = new ArrayList<>(1 + snapshot.size() * 2);
        args.add("45");
        snapshot.forEach((field, value) -> {
            args.add(field);
            args.add(value);
        });
        redis.execute(PUBLISH, List.of(KEY, KEY + ":staging"), args.toArray());
    }
    // ===== 【3.3 写入｜结束】 =====

    private static String userField(long studentId) {
        return "user:" + studentId;
    }

    private synchronized void warn(String message, Exception error) {
        long now = System.currentTimeMillis();
        if (now < nextWarning) return;
        nextWarning = now + MINUTE;
        log.warn("{}", message, error);
    }
}

package com.edu.aitutor.module.privatechat.service;

import com.edu.aitutor.module.privatechat.repository.redis.OnlineStateRedisRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 私信在线状态管理。
 * 每个 WebSocket 连接对应一个独立 Redis key，并单独设置 TTL，避免一个活跃连接续期旧连接。
 *
 * <p>本类只负责在线状态的读写与半开连接清理的<b>业务逻辑</b>，
 * 不承担调度职责——定时触发由 {@code module/privatechat/job/PrivateChatScheduleJob} 负责。
 */
@Service
public class OnlineUserService {

    private static final Logger log = LoggerFactory.getLogger(OnlineUserService.class);

    /** 单连接在线标记 TTL：心跳每 30 秒续期，60 秒容忍一次丢包。 */
    private static final Duration ONLINE_TTL = Duration.ofSeconds(60);

    private final OnlineStateRedisRepository onlineStateRedisRepository;

    /** 本实例持有的连接：userId → (sessionId → session)。 */
    private final Map<Long, Map<String, WebSocketSession>> localSessions = new ConcurrentHashMap<>();

    public OnlineUserService(OnlineStateRedisRepository onlineStateRedisRepository) {
        this.onlineStateRedisRepository = onlineStateRedisRepository;
    }

    public void online(Long userId, WebSocketSession session) {
        localSessions.computeIfAbsent(userId, key -> new ConcurrentHashMap<>())
                .put(session.getId(), session);
        try {
            onlineStateRedisRepository.saveSession(userId, session.getId(), ONLINE_TTL);
        } catch (Exception e) {
            log.warn("写入在线标记失败，userId={}：{}", userId, e.getMessage());
        }
    }

    public void offline(Long userId, WebSocketSession session) {
        Map<String, WebSocketSession> sessions = localSessions.get(userId);
        if (sessions != null) {
            sessions.remove(session.getId());
            if (sessions.isEmpty()) {
                localSessions.remove(userId);
            }
        }
        try {
            onlineStateRedisRepository.deleteSession(userId, session.getId());
        } catch (Exception e) {
            log.warn("清理在线标记失败，userId={}：{}", userId, e.getMessage());
        }
    }

    public void touch(Long userId, WebSocketSession session) {
        try {
            onlineStateRedisRepository.saveSession(userId, session.getId(), ONLINE_TTL);
        } catch (Exception e) {
            log.debug("心跳续期失败，userId={}：{}", userId, e.getMessage());
        }
    }

    public boolean isOnline(Long userId) {
        try {
            if (onlineStateRedisRepository.existsAnySession(userId)) {
                return true;
            }
        } catch (Exception e) {
            log.debug("Redis 在线状态查询失败，退化为本地判断：{}", e.getMessage());
        }

        Map<String, WebSocketSession> sessions = localSessions.get(userId);
        return sessions != null && !sessions.isEmpty();
    }

    /**
     * 清理本实例中已成半开状态的 WebSocket 连接。
     *
     * <p>由 {@code PrivateChatScheduleJob} 定时触发，本方法只做业务，不关心调度周期。
     *
     * <p>判定规则（按顺序，命中任意一条即视为半开）：
     * <ol>
     *   <li><b>连接已不可用</b>：{@code session.isOpen() == false}，
     *       说明 TCP 已断、对端异常关闭或心跳早已超时；</li>
     *   <li><b>Redis 在线标记已消失</b>：单连接 key 带 60s TTL，心跳每 30s 续期，
     *       key 不存在说明该连接已连续两个心跳周期没有续期。
     *       同时要求 {@code session.isOpen()} 为真才继续判断，避免把刚建立、
     *       Redis 尚未写入的连接误判——写入失败时 {@code online()} 只记 warn 不影响本机推送。</li>
     * </ol>
     *
     * <p>Redis 异常时不清理：宁可保留连接交给 TTL 兜底，也不能因 Redis 抖动
     * 把所有在线用户踢下线。
     *
     * <p>幂等：已在上一轮被移除的连接不会出现在 {@code localSessions} 中，
     * 重复执行不会重复关闭；空集合在每轮结束时清理。
     *
     * @return 结构化执行结果，永不为 null
     */
    public StaleSessionCleanupResult evictStaleLocalSessions() {
        long start = System.currentTimeMillis();
        int scanned = 0;
        int removed = 0;
        String errorMessage = null;

        try {
            for (Map.Entry<Long, Map<String, WebSocketSession>> userEntry : localSessions.entrySet()) {
                Long userId = userEntry.getKey();
                Map<String, WebSocketSession> sessions = userEntry.getValue();
                Iterator<Map.Entry<String, WebSocketSession>> iterator = sessions.entrySet().iterator();
                while (iterator.hasNext()) {
                    Map.Entry<String, WebSocketSession> sessionEntry = iterator.next();
                    scanned++;
                    String sessionId = sessionEntry.getKey();
                    WebSocketSession session = sessionEntry.getValue();

                    if (isStale(userId, sessionId, session)) {
                        closeQuietly(session);
                        iterator.remove();
                        removed++;
                        log.debug("清理半开连接：userId={}，sessionId={}", userId, sessionId);
                    }
                }
            }
            // 清理已经没有任何连接的用户条目，避免 Map 无限增长
            localSessions.entrySet().removeIf(entry -> entry.getValue().isEmpty());
        } catch (Exception e) {
            errorMessage = e.getMessage();
            log.warn("私信半开连接清理失败：{}", e.getMessage(), e);
        }

        long elapsed = System.currentTimeMillis() - start;
        return new StaleSessionCleanupResult(errorMessage == null, scanned, removed, elapsed, errorMessage);
    }

    /**
     * 判断单个连接是否已成半开。
     *
     * @return true 表示应关闭并移除
     */
    private boolean isStale(Long userId, String sessionId, WebSocketSession session) {
        // 条件一：连接对象本身已不可用
        if (session == null || !session.isOpen()) {
            return true;
        }
        // 条件二：连接仍 open 但 Redis 标记已过期（心跳断开但 TCP 尚未感知）
        try {
            return !onlineStateRedisRepository.hasSession(userId, sessionId);
        } catch (Exception e) {
            // Redis 不可用时保守处理：不清理，交给下次执行或 TTL 兜底
            log.debug("Redis 查询失败，保留连接 userId={}，sessionId={}：{}", userId, sessionId, e.getMessage());
            return false;
        }
    }

    private void closeQuietly(WebSocketSession session) {
        if (session == null) {
            return;
        }
        try {
            if (session.isOpen()) {
                session.close(CloseStatus.SESSION_NOT_RELIABLE);
            }
        } catch (Exception e) {
            log.debug("关闭半开连接失败，sessionId={}：{}", session.getId(), e.getMessage());
        }
    }

    public Map<String, WebSocketSession> localSessionsOf(Long userId) {
        Map<String, WebSocketSession> sessions = localSessions.get(userId);
        return sessions == null ? Collections.emptyMap() : sessions;
    }

    public Set<Long> localOnlineUserIds() {
        return localSessions.keySet();
    }

    /**
     * 半开连接清理的执行结果，供 Job 记录日志、供测试断言。
     *
     * @param success         是否执行成功
     * @param scannedSessions 本轮扫描的本地连接数
     * @param removedSessions 本轮清理的半开连接数
     * @param elapsedMs       执行耗时（毫秒）
     * @param errorMessage    失败原因，成功时为 null
     */
    public record StaleSessionCleanupResult(
            boolean success,
            int scannedSessions,
            int removedSessions,
            long elapsedMs,
            String errorMessage) {
    }
}
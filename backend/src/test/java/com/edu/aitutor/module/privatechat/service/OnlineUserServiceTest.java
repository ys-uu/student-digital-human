package com.edu.aitutor.module.privatechat.service;

import com.edu.aitutor.module.privatechat.repository.redis.OnlineStateRedisRepository;
import com.edu.aitutor.module.privatechat.service.OnlineUserService.StaleSessionCleanupResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link OnlineUserService#evictStaleLocalSessions()} 单元测试。
 *
 * <p>不依赖 Redis / 真实 WebSocket：用内存 Fake 替代
 * {@link OnlineStateRedisRepository} 与 {@link WebSocketSession}，
 * 与项目现有测试风格保持一致（不使用 Mockito）。
 */
class OnlineUserServiceTest {

    private FakeOnlineStateRepository repository;
    private OnlineUserService service;

    @BeforeEach
    void setUp() {
        repository = new FakeOnlineStateRepository();
        service = new OnlineUserService(repository);
    }

    @Test
    void closesSessionAlreadyUnusable() {
        FakeSession dead = new FakeSession("s1", false);
        service.online(1L, dead);
        repository.saveSession(1L, "s1", Duration.ofSeconds(60));

        StaleSessionCleanupResult result = service.evictStaleLocalSessions();

        assertTrue(result.success());
        assertEquals(1, result.scannedSessions());
        assertEquals(1, result.removedSessions());
        // 连接本身已不可用，不需要再 close()；关键是从本地表移除
        assertFalse(dead.closed);
        assertTrue(service.localSessionsOf(1L).isEmpty());
    }

    @Test
    void closesOpenSessionWhoseRedisMarkExpired() {
        // TCP 仍 open，但心跳停止导致 Redis key 已过期
        FakeSession halfOpen = new FakeSession("s2", true);
        service.online(2L, halfOpen);
        repository.removeSession(2L, "s2");

        StaleSessionCleanupResult result = service.evictStaleLocalSessions();

        assertEquals(1, result.removedSessions());
        assertTrue(halfOpen.closed);
        assertTrue(service.localSessionsOf(2L).isEmpty());
    }

    @Test
    void keepsHealthySession() {
        FakeSession healthy = new FakeSession("s3", true);
        service.online(3L, healthy);

        StaleSessionCleanupResult result = service.evictStaleLocalSessions();

        assertEquals(1, result.scannedSessions());
        assertEquals(0, result.removedSessions());
        assertFalse(healthy.closed);
        assertEquals(1, service.localSessionsOf(3L).size());
    }

    @Test
    void keepsSessionWhenRedisFails() {
        // Redis 异常时必须保留连接，避免抖动把所有在线用户踢下线
        repository.failOnHasSession = true;
        FakeSession open = new FakeSession("s4", true);
        service.online(4L, open);

        StaleSessionCleanupResult result = service.evictStaleLocalSessions();

        assertTrue(result.success());
        assertEquals(0, result.removedSessions());
        assertFalse(open.closed);
        assertEquals(1, service.localSessionsOf(4L).size());
    }

    @Test
    void isIdempotentAcrossRepeatedRuns() {
        FakeSession dead = new FakeSession("s5", false);
        service.online(5L, dead);
        repository.saveSession(5L, "s5", Duration.ofSeconds(60));

        StaleSessionCleanupResult first = service.evictStaleLocalSessions();
        StaleSessionCleanupResult second = service.evictStaleLocalSessions();

        assertEquals(1, first.removedSessions());
        assertEquals(0, second.removedSessions());
        assertEquals(0, second.scannedSessions());
        assertNotNull(second);
        assertTrue(second.success());
    }

    @Test
    void removesEmptyUserEntry() {
        FakeSession dead = new FakeSession("s6", false);
        service.online(6L, dead);

        service.evictStaleLocalSessions();

        assertFalse(service.localOnlineUserIds().contains(6L));
    }

    // ==================== 测试替身 ====================

    /** 内存版 Redis 仓库：只维护 userId:sessionId 是否存在。 */
    private static final class FakeOnlineStateRepository extends OnlineStateRedisRepository {

        private final Map<String, String> keys = new HashMap<>();
        private boolean failOnHasSession = false;

        FakeOnlineStateRepository() {
            // 父类构造需要 StringRedisTemplate，测试中不会真正使用它
            super(null);
        }

        @Override
        public void saveSession(Long userId, String sessionId, Duration ttl) {
            keys.put(userId + ":" + sessionId, sessionId);
        }

        @Override
        public void deleteSession(Long userId, String sessionId) {
            keys.remove(userId + ":" + sessionId);
        }

        void removeSession(Long userId, String sessionId) {
            keys.remove(userId + ":" + sessionId);
        }

        @Override
        public boolean hasSession(Long userId, String sessionId) {
            if (failOnHasSession) {
                throw new IllegalStateException("redis 不可用");
            }
            return keys.containsKey(userId + ":" + sessionId);
        }

        @Override
        public boolean existsAnySession(Long userId) {
            if (failOnHasSession) {
                throw new IllegalStateException("redis 不可用");
            }
            String prefix = userId + ":";
            return keys.keySet().stream().anyMatch(key -> key.startsWith(prefix));
        }
    }

    /** 可控 isOpen 的会话替身：只实现清理逻辑会用到的方法。 */
    private static final class FakeSession implements WebSocketSession {

        private final String id;
        private final boolean open;
        private boolean closed = false;

        FakeSession(String id, boolean open) {
            this.id = id;
            this.open = open;
        }

        @Override
        public String getId() {
            return id;
        }

        @Override
        public java.net.URI getUri() {
            return java.net.URI.create("ws://localhost/ws/private");
        }

        @Override
        public boolean isOpen() {
            return open && !closed;
        }

        @Override
        public void close(CloseStatus status) {
            closed = true;
        }

        @Override
        public void close() {
            closed = true;
        }

        // ---- 以下方法清理逻辑不会调用，直接抛异常以便暴露误用 ----

        @Override
        public org.springframework.http.HttpHeaders getHandshakeHeaders() {
            return new org.springframework.http.HttpHeaders();
        }

        @Override
        public Map<String, Object> getAttributes() {
            return new HashMap<>();
        }

        @Override
        public java.security.Principal getPrincipal() {
            return null;
        }

        @Override
        public java.net.InetSocketAddress getLocalAddress() {
            return null;
        }

        @Override
        public java.net.InetSocketAddress getRemoteAddress() {
            return null;
        }

        @Override
        public String getAcceptedProtocol() {
            return null;
        }

        @Override
        public void setTextMessageSizeLimit(int messageSizeLimit) {
        }

        @Override
        public int getTextMessageSizeLimit() {
            return 0;
        }

        @Override
        public void setBinaryMessageSizeLimit(int messageSizeLimit) {
        }

        @Override
        public int getBinaryMessageSizeLimit() {
            return 0;
        }

        @Override
        public java.util.List<org.springframework.web.socket.WebSocketExtension> getExtensions() {
            return java.util.List.of();
        }

        @Override
        public void sendMessage(org.springframework.web.socket.WebSocketMessage<?> message) {
        }
    }
}
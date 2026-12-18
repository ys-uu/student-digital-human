package com.edu.aitutor.module.privatechat.service;

import com.edu.aitutor.module.privatechat.repository.redis.OnlineStateRedisRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import java.time.Duration;
import java.util.Collections;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 私信在线状态管理。
 * 每个 WebSocket 连接对应一个独立 Redis key，并单独设置 TTL，避免一个活跃连接续期旧连接。
 *
 * <p>本类只负责在线状态的读写与半开连接清理的<b>业务逻辑</b>，
 * 不承担调度职责——定时触发由 {@code module/privatechat/job/PrivateChatScheduleJob} 负责。
 *
 * ============================================================================
 * 【半开连接（Half-Open Connection）核心说明】
 * ----------------------------------------------------------------------------
 * 什么是半开连接？
 *   WebSocket 连接建立后，如果客户端异常退出（拔网线、进程被 kill、手机休眠、
 *   网络切换），TCP 层不会立刻感知到对端已死——连接在服务端看来仍是 "open"，
 *   但实际上已经收不到任何数据。这样的连接就叫「半开连接」。
 *
 * 不清理会怎样？
 *   1. 内存泄漏：localSessions 里的 WebSocketSession 对象永远不释放；
 *   2. 无效推送：PrivatePushService 会往死连接写消息，写一次失败一次；
 *   3. 在线状态错误：用户明明已经下线，系统仍显示「在线」；
 *   4. 资源耗尽：连接数持续增长，最终拖垮服务。
 *
 * 怎么发现半开连接？
 *   本系统用「Redis 在线标记 + TTL」做心跳检测：
 *     - 连接建立时：写入 Redis key，TTL 60 秒；
 *     - 客户端每 30 秒：发一次 ping，服务端 touch() 把 TTL 重置为 60 秒；
 *     - 客户端异常断开：不再发 ping，60 秒后 Redis key 自动过期；
 *     - 定时任务每 15 秒：检查「本地 session 还在，但 Redis key 没了」→ 判定为半开。
 *
 * 双重判定（本类的核心设计）：
 *   条件一：session.isOpen() == false  → 连接确实断了
 *   条件二：Redis key 不存在          → 心跳停了 60 秒以上
 *   命中任意一条即清理；但 Redis 查询异常时「保守不清理」，防止 Redis 抖动
 *   把所有在线用户误杀。
 * ============================================================================
 */
@Service
public class OnlineUserService {

    private static final Logger log = LoggerFactory.getLogger(OnlineUserService.class);

    /**
     * 单连接在线标记 TTL。
     *
     * <p>为什么是 60 秒而不是 30 秒？
     * 客户端心跳间隔是 30 秒。取 60 秒 = 容忍**连续两次心跳丢失**，
     * 这样偶发的网络抖动（丢一个包）不会导致误判下线。
     *
     * <p>为什么不设得更长（比如 5 分钟）？
     * TTL 越长，半开连接被发现的延迟越大，用户「已下线却显示在线」的时间越久。
     * 60 秒是在「抗抖动」和「及时性」之间的折中。
     */
    private static final Duration ONLINE_TTL = Duration.ofSeconds(60);

    /** Redis 在线标记读写，用于跨实例判断在线状态与半开检测。 */
    private final OnlineStateRedisRepository onlineStateRedisRepository;

    /**
     * 本实例持有的连接表：userId → (sessionId → session)。
     *
     * <p>结构说明：
     * <ul>
     *   <li>外层 Map 的 key 是 userId —— 一个用户可能有多端在线；</li>
     *   <li>内层 Map 的 key 是 sessionId（WebSocket 唯一标识），value 是连接对象本身；</li>
     * </ul>
     *
     * <p>为什么用 ConcurrentHashMap：
     * 这张表会被多个线程同时访问——
     * <ul>
     *   <li>WebSocket 线程：连接建立/断开时 put/remove；</li>
     *   <li>调度线程：半开清理时遍历、迭代删除；</li>
     *   <li>推送线程：发消息时读取。</li>
     * </ul>
     * 普通 HashMap 在这种并发场景下会抛 ConcurrentModificationException，
     * 所以必须用线程安全的容器。
     *
     * <p>为什么只存本机的连接：
     * WebSocketSession 是 JVM 内的对象，无法跨进程传递。
     * 多实例部署时，每个实例只管自己机器上的连接；
     * 「用户是否在线」这种跨实例的判断走 Redis（见 isOnline）。
     */
    private final Map<Long, Map<String, WebSocketSession>> localSessions = new ConcurrentHashMap<>();

    public OnlineUserService(OnlineStateRedisRepository onlineStateRedisRepository) {
        this.onlineStateRedisRepository = onlineStateRedisRepository;
    }

    // ==========================================================================
    //  一、在线标记的写入与维护（半开检测的数据基础）
    // ==========================================================================

    /**
     * 连接建立时调用：登记本地连接 + 写入 Redis 在线标记。
     *
     * <p>调用时机：{@code PrivateWebSocketHandler.afterConnectionEstablished()}
     *
     * <p>做两件事：
     * <ol>
     *   <li><b>本地登记</b>：把 session 放进 localSessions，
     *       后续推送和半开清理都基于这张表；</li>
     *   <li><b>Redis 标记</b>：写入带 60s TTL 的 key，作为跨实例在线判断依据。</li>
     * </ol>
     *
     * <p>Redis 写入失败为什么不抛异常？
     * 因为本机推送仍然可用（PushService 直接读 localSessions）。
     * 只是跨实例能力降级——其他实例可能认为该用户不在线。
     * 这时只记 warn 日志，不影响连接建立。
     *
     * @param userId  用户 ID
     * @param session 刚建立的 WebSocket 连接
     */
    public void online(Long userId, WebSocketSession session) {
        // ① 本地登记：同一 userId 允许多个 session（手机 + 电脑 + 多标签页）
        //    computeIfAbsent 保证并发安全：不存在则创建内层 Map，存在则直接使用
        localSessions.computeIfAbsent(userId, key -> new ConcurrentHashMap<>())
                .put(session.getId(), session);
        try {
            // ② Redis 标记：key 格式见 RedisKeys.WS_ONLINE，带 60s TTL
            //    这是半开检测的基础——心跳停止 60s 后此 key 会自动消失
            onlineStateRedisRepository.saveSession(userId, session.getId(), ONLINE_TTL);
        } catch (Exception e) {
            // Redis 挂了也不阻断连接：本机推送仍可用，仅跨实例在线判断降级
            log.warn("写入在线标记失败，userId={}：{}", userId, e.getMessage(), e);
        }
    }

    /**
     * 连接正常断开时调用：清理本地连接 + 删除 Redis 标记。
     *
     * <p>调用时机：{@code PrivateWebSocketHandler.afterConnectionClosed()}
     *
     * <p>这是「半开连接」的**正常路径**——客户端主动关闭时，
     * WebSocket 协议会触发 close 回调，这里立刻把本地和 Redis 都清干净，
     * 不用等定时任务。定时任务只处理「没有走到这里」的异常情况。
     *
     * @param userId  用户 ID
     * @param session 断开的连接
     */
    public void offline(Long userId, WebSocketSession session) {
        // ① 从本地表移除该连接
        Map<String, WebSocketSession> sessions = localSessions.get(userId);
        if (sessions != null) {
            sessions.remove(session.getId());
            // ② 该用户已无任何连接时，移除外层 Map 条目，防止 Map 无限增长
            if (sessions.isEmpty()) {
                localSessions.remove(userId);
            }
        }
        try {
            // ③ 删除 Redis 标记（正常情况下这里删掉后，定时任务就不会再扫到它）
            onlineStateRedisRepository.deleteSession(userId, session.getId());
        } catch (Exception e) {
            log.warn("清理在线标记失败，userId={}：{}", userId, e.getMessage(), e);
        }
    }

    /**
     * 收到客户端心跳（ping）时调用：重置 Redis 标记的 TTL。
     *
     * <p>调用时机：{@code PrivateWebSocketHandler.handleTextMessage()} 收到 ping 帧时。
     *
     * <p>为什么心跳只续期 Redis、不动 localSessions：
     * localSessions 的条目在连接建立时就写好了，心跳不需要重复写。
     * 心跳的唯一作用是「告诉系统我还活着」，所以只续 Redis TTL。
     *
     * <p>这就是半开检测的「生命信号」：
     * 客户端只要每 30 秒发一次 ping，Redis key 就会一直续期到 60 秒后，
     * 定时任务就永远不会把它当成半开连接。
     *
     * @param userId  用户 ID
     * @param session 连接的 session
     */
    public void touch(Long userId, WebSocketSession session) {
        try {
            // 重新写入同样的 key，TTL 重置为 60s
            onlineStateRedisRepository.saveSession(userId, session.getId(), ONLINE_TTL);
        } catch (Exception e) {
            // 心跳失败只记 debug：偶发失败不重要，下次心跳会补上
            log.debug("心跳续期失败，userId={}：{}", userId, e.getMessage(), e);
        }
    }

    /**
     * 判断用户是否在线（跨实例准确）。
     *
     * <p>查询顺序：
     * <ol>
     *   <li>先查 Redis —— 能感知其他实例上的连接；</li>
     *   <li>Redis 异常或查不到时，退化为查本地表。</li>
     * </ol>
     *
     * @param userId 用户 ID
     * @return true 表示至少有一个活跃连接
     */
    public boolean isOnline(Long userId) {
        try {
            // ① 优先查 Redis：key 存在且未过期 = 有心跳的连接
            if (onlineStateRedisRepository.existsAnySession(userId)) {
                return true;
            }
        } catch (Exception e) {
            // ② Redis 异常时退化为本地判断，宁可漏判也不误判
            log.debug("Redis 在线状态查询失败，退化为本地判断", e);
        }

        // ③ 本地兜底：本实例上的连接也算在线
        Map<String, WebSocketSession> sessions = localSessions.get(userId);
        return sessions != null && !sessions.isEmpty();
    }

    // ==========================================================================
    //  二、半开连接清理（本类核心）
    // ==========================================================================

    /**
     * 清理本实例中已成半开状态的 WebSocket 连接。
     *
     * <p>由 {@code PrivateChatScheduleJob} 定时触发（默认每 15 秒），
     * 本方法只做业务，不关心调度周期。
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
     * <p>执行流程：
     * <pre>
     *   记录开始时间
     *     ↓
     *   遍历 localSessions（userId → sessionId → session）
     *     ↓
     *   对每个 session 调用 isStale() 判断
     *     ↓ 是
     *   closeQuietly() 关闭连接 → iterator.remove() 从 Map 移除 → removed++
     *     ↓ 否
     *   保留，继续下一个
     *     ↓
     *   清理空用户条目
     *     ↓
     *   计算耗时，返回 StaleSessionCleanupResult
     * </pre>
     *
     * @return 结构化执行结果（扫描数、清理数、耗时、错误信息），永不为 null
     */
    public StaleSessionCleanupResult evictStaleLocalSessions() {
        // ---- ① 记录开始时间，用于统计耗时（规范要求可观测性）----
        long start = System.currentTimeMillis();
        int scanned = 0;          // 本轮扫描的连接总数
        int removed = 0;          // 本轮清理的半开连接数
        String errorMessage = null;  // 执行失败时的原因

        try {
            // ---- ② 遍历所有用户的所有连接 ----
            // 外层：userId → 内层 Map
            for (Map.Entry<Long, Map<String, WebSocketSession>> userEntry : localSessions.entrySet()) {
                Long userId = userEntry.getKey();
                Map<String, WebSocketSession> sessions = userEntry.getValue();

                // 用 iterator 而不是 for-each：需要在遍历过程中安全删除元素
                // 直接调用 sessions.remove() 会抛 ConcurrentModificationException
                Iterator<Map.Entry<String, WebSocketSession>> iterator = sessions.entrySet().iterator();
                while (iterator.hasNext()) {
                    Map.Entry<String, WebSocketSession> sessionEntry = iterator.next();
                    scanned++;                                  // 统计扫描数
                    String sessionId = sessionEntry.getKey();   // WebSocket 连接 ID
                    WebSocketSession session = sessionEntry.getValue();  // 连接对象

                    // ---- ③ 判定这个连接是否已成半开 ----
                    if (isStale(userId, sessionId, session)) {
                        // ---- ④ 关闭连接 ----
                        // 用 SESSION_NOT_RELIABLE(1011) 状态码告诉对端"这条连接不可靠了"
                        // 内部有 isOpen 判断和 try-catch，关闭失败不会中断清理
                        closeQuietly(session);

                        // ---- ⑤ 从本地表移除 ----
                        // 用 iterator.remove() 而不是 sessions.remove()，避免并发修改异常
                        iterator.remove();
                        removed++;  // 统计清理数

                        // ---- ⑥ 记录 debug 日志 ----
                        // 用 debug 而不是 info：半开连接是正常现象（用户关浏览器等），
                        // 每个都打 info 会刷屏；数量汇总在 Job 层用 info 输出
                        log.debug("清理半开连接：userId={}，sessionId={}", userId, sessionId);
                    }
                }
            }
            // ---- ⑦ 清理已经没有任何连接的用户条目 ----
            // 例如用户 5 是最后一个连接被清理了，那么 localSessions 里的 "5 → {}" 也要删掉，
            // 否则随着用户登录登出，外层 Map 会无限增长（内存泄漏）
            localSessions.entrySet().removeIf(entry -> entry.getValue().isEmpty());
        } catch (Exception e) {
            // ---- ⑧ 兜底异常捕获 ----
            // 理论上走到这里的概率极低（内部方法都单独 try-catch 了），
            // 但按规范要求：定时任务绝不能把异常抛到调度线程，否则后续任务不再执行
            errorMessage = e.getMessage();
            log.warn("私信半开连接清理失败：{}", e.getMessage(), e);
        }

        // ---- ⑨ 计算耗时并返回结构化结果 ----
        long elapsed = System.currentTimeMillis() - start;
        return new StaleSessionCleanupResult(errorMessage == null, scanned, removed, elapsed, errorMessage);
    }

    /**
     * 判断单个连接是否已成半开。
     *
     * <p>判定规则（双重条件，命中任意一条即视为半开）：
     *
     * <p><b>条件一：连接对象本身已不可用</b>
     * <ul>
     *   <li>session 为 null（极端情况的防御）；</li>
     *   <li>{@code session.isOpen() == false}：说明已经收到 close 帧、TCP 断开、
     *       或者容器已经标记该连接关闭。这是最直接的信号。</li>
     * </ul>
     *
     * <p><b>条件二：连接仍 open，但 Redis 标记已过期</b>
     * <ul>
     *   <li>Redis key 带 60s TTL，客户端心跳每 30s 续期一次；</li>
     *   <li>key 不存在 = 已经连续 60 秒没收到心跳 = 客户端实际已死；</li>
     *   <li>典型场景：用户手机休眠、拔网线、切飞行模式——
     *       TCP 还没来得及感知，但心跳已经停了。</li>
     * </ul>
     *
     * <p><b>为什么必须两个条件都要？</b>
     * <ul>
     *   <li><b>只查 isOpen</b>：TCP 半开场景下 isOpen() 仍返回 true，
     *       这类连接永远清不掉（这是很多项目的通病）；</li>
     *   <li><b>只查 Redis</b>：Redis 一挂就查不到任何 key，
     *       会把所有在线用户全部踢下线（灾难性故障）。</li>
     * </ul>
     *
     * <p><b>Redis 异常时的保守策略</b>：
     * 查不到（抛异常）时返回 false（保留连接），交给 TTL 自然过期或下次执行。
     * 宁可漏清理几个半开连接，也不能误杀几千个正常在线用户。
     *
     * <p>判定优先级：先查 isOpen（纯内存判断，零成本）→ 再查 Redis（有网络开销）。
     * 这样大部分已断开的连接不消耗 Redis 查询。
     *
     * @param userId    用户 ID（Redis key 需要）
     * @param sessionId 连接 ID（Redis key 需要）
     * @param session   连接对象
     * @return true 表示应关闭并从本地表移除
     */
    private boolean isStale(Long userId, String sessionId, WebSocketSession session) {
        // ---- 条件一：连接对象本身已不可用 ----
        // 纯内存判断，不访问网络，速度最快，所以放在第一位
        if (session == null || !session.isOpen()) {
            return true;  // 立即可判定为半开
        }

        // ---- 条件二：连接仍 open，但 Redis 标记已过期 ----
        // 说明心跳断了 60 秒以上，但 TCP 层还没感知到（典型的"僵尸连接"）
        try {
            // hasSession 等价于 Redis EXISTS 命令
            // 返回 false = key 不存在 = 心跳停了 = 这个连接已经死了
            return !onlineStateRedisRepository.hasSession(userId, sessionId);
        } catch (Exception e) {
            // Redis 查询失败（连接超时、服务不可用等）
            // 保守策略：判不了就不清理，保留连接
            // 理由：Redis 抖动是暂时的，误杀在线用户的影响远大于漏清理几个连接
            log.debug("Redis 查询失败，保留连接 userId={}，sessionId={}：{}", userId, sessionId, e.getMessage(), e);
            return false;
        }
    }

    /**
     * 安静地关闭连接：任何异常都被吞掉并记 debug 日志。
     *
     * <p>为什么不直接抛异常？
     * 关闭连接是"尽力而为"的操作——
     * <ul>
     *   <li>连接可能已经被对端关掉了（再 close 会抛 IllegalStateException）；</li>
     *   <li>网络可能已经断了（close 会抛 IOException）；</li>
     *   <li>但无论哪种情况，我们的目标都已达成：这条连接不会再被使用。</li>
     * </ul>
     * 所以关闭失败不影响清理流程，只需记一条 debug。
     *
     * <p>为什么用 {@link CloseStatus#SESSION_NOT_RELIABLE}（1011）？
     * 这是 WebSocket 协议定义的标准状态码，含义是「服务端遇到意外情况，
     * 无法继续处理该连接」。告诉客户端这不代表它主动断开，
     * 客户端可以根据这个码决定是否重连。
     *
     * @param session 要关闭的连接，可能为 null
     */
    private void closeQuietly(WebSocketSession session) {
        // 空值防护：理论上不会出现，但防御性编程避免 NPE
        if (session == null) {
            return;
        }
        try {
            // 只有连接还 open 时才需要 close，已关闭的再 close 会抛异常
            if (session.isOpen()) {
                session.close(CloseStatus.SESSION_NOT_RELIABLE);
            }
        } catch (Exception e) {
            // 关闭失败很正常（对端已先断开），记 debug 即可，不影响后续清理
            log.debug("关闭半开连接失败，sessionId={}：{}", session.getId(), e.getMessage(), e);
        }
    }

    // ==========================================================================
    //  三、查询接口（供推送服务使用）
    // ==========================================================================

    /**
     * 获取本实例持有的某个用户的全部连接。
     *
     * <p>供 {@code PrivatePushService} 推送消息时使用：
     * 用户在多端登录时，这个方法返回所有活跃连接，逐个推送。
     *
     * @param userId 用户 ID
     * @return 只读视图，该用户在本实例上的所有连接；用户不在本机时返回空 Map
     */
    public Map<String, WebSocketSession> localSessionsOf(Long userId) {
        Map<String, WebSocketSession> sessions = localSessions.get(userId);
        return sessions == null ? Collections.emptyMap() : sessions;
    }

    /**
     * 本实例当前持有连接的在线用户集合（仅用于日志与诊断）。
     *
     * @return 用户 ID 集合
     */
    public Set<Long> localOnlineUserIds() {
        return localSessions.keySet();
    }

    // ==========================================================================
    //  四、执行结果数据结构
    // ==========================================================================

    /**
     * 半开连接清理的执行结果，供 Job 记录日志、供测试断言。
     *
     * <p>为什么用 record 而不是普通类：
     * <ul>
     *   <li>不可变——结果一旦返回就不应该被修改；</li>
     *   <li>自动生成 equals/hashCode/toString——测试断言方便；</li>
     *   <li>代码简洁——不用写 getter 和构造函数。</li>
     * </ul>
     *
     * <p>这 5 个字段对应规范第 7 节「可观测性」的要求：
     * 每次执行都能说出「扫了多少、清了多少、花了多久、有没有错」。
     *
     * @param success         是否执行成功（false 表示内部抛了未预期异常）
     * @param scannedSessions 本轮扫描的本地连接数（无论是否清理）
     * @param removedSessions 本轮清理的半开连接数（正常运行时通常为 0）
     * @param elapsedMs       执行耗时（毫秒），用于监控性能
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

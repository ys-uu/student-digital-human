package com.edu.aitutor.framework.schedule;

import com.edu.aitutor.common.DbExceptionClassifier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 定时任务失败退避：连续失败后按 2 的幂拉长重试间隔，成功一次立刻恢复原节奏。
 *
 * <p>解决两个问题：
 *
 * <ol>
 *   <li><b>不再白跑</b>：数据库/中间件挂了时，固定 2 秒一次的任务会一直打库，自己也把日志刷满；
 *       退避期间直接跳过执行，库好了自动恢复，不需要人工重启。</li>
 *   <li><b>不再刷屏</b>：首次失败 WARN + 堆栈；之后每次只打一行摘要，跳过的轮次只在 DEBUG 留痕。</li>
 * </ol>
 *
 * <p><b>关键名词（读代码前先看这里）</b>
 *
 * <ul>
 *   <li><b>task（任务名）</b>：调用方起的字符串标识，如 {@code "course-feature-refresh"}。
 *       每个任务名独立记账、互不影响，也决定了日志里 {@code [task]} 前缀显示什么。</li>
 *   <li><b>consecutive（连续失败次数）</b>：本轮连续失败了几次，首次失败为 1。成功一次后
 *       整个状态对象被移除，所以它只会从 1 往上加，不需要归零逻辑。</li>
 *   <li><b>firstFailureAt（本轮首败时间）</b>：这一轮第一次失败发生在什么时候（毫秒时间戳）。
 *       只在恢复日志里用来算「持续 N 秒」，不参与退避计算。</li>
 *   <li><b>nextAttemptAt（下次放行时间）</b>：毫秒时间戳。当前时间小于它 → {@link #allow(String)} 返回 false。</li>
 *   <li><b>baseCooldownMs（退避基数）</b>：第一次失败后要等多久，默认 15000ms（15 秒）。</li>
 *   <li><b>maxCooldownMs（退避上限）</b>：无论失败多少次，两次尝试的间隔都不超过它，默认 60000ms（60 秒）。</li>
 * </ul>
 *
 * <p>退避节奏（默认 15s / 60s）：第 1 次失败等 15s，第 2 次 30s，第 3 次 60s，之后一直是 60s。
 * 可用 {@code job.backoff.base-ms / job.backoff.max-ms} 调整，配置非法时构造器会自动纠正。
 *
 * <p>用法（三个动作就够）：
 *
 * <pre>{@code
 * if (!guard.allow("course-feature-refresh")) return;      // 开头：冷却中直接跳过
 * try {
 *     doWork();
 *     guard.recordSuccess("course-feature-refresh");        // 成功：清零并打一条恢复日志
 * } catch (RuntimeException e) {
 *     guard.recordFailure("course-feature-refresh", "刷新课程实时特征失败", e);
 * }
 * }</pre>
 */
@Slf4j
@Component
public class ScheduledTaskGuard {

    /**
     * 每个任务名一份失败状态。用 ConcurrentHashMap 是因为多个定时任务可能在不同线程同时进出；
     * 从没失败过的任务在这里没有条目，所以正常情况下这个 map 是空的（零内存、零日志开销）。
     */
    private final Map<String, FailureState> states = new ConcurrentHashMap<>();

    /** 时间源：生产用系统时钟；单测注入可手动推进的假时钟，避免 Thread.sleep 拖慢测试 */
    private final Clock clock;

    /** 退避基数（毫秒）：第一次失败后等多久。构造器兜底到 ≥1000ms，防止配置成 0 让退避失效 */
    private final long baseCooldownMs;

    /** 退避上限（毫秒）：间隔封顶。若配得比基数还小，构造器会自动抬到基数，保证公式单调 */
    private final long maxCooldownMs;

    /**
     * 生产用构造器：读配置，默认基数 15s、上限 60s。
     *
     * <p>必须标 {@code @Autowired}：本类还有一个给单测注入可控时钟的构造器，
     * 两个构造器不标注时 Spring 不会去猜，而是找无参构造，
     * 启动直接报「No default constructor found」（2026-12-10 实际踩过）。
     *
     * <p>{@code ${key:默认值}} 是 Spring 的占位符语法：配置里没写这个键时用冒号后的默认值。
     */
    @Autowired
    public ScheduledTaskGuard(@Value("${job.backoff.base-ms:15000}") long baseCooldownMs,
                              @Value("${job.backoff.max-ms:60000}") long maxCooldownMs) {
        this(Clock.systemDefaultZone(), baseCooldownMs, maxCooldownMs);
    }

    /**
     * 单测用构造器：注入可控时钟。
     *
     * <p>这里做两道参数纠正，避免配置写错把退避搞成负数或倒挂：
     * 基数至少 1 秒；上限至少等于基数（否则「封顶」比「起步」还小，公式没有意义）。
     */
    ScheduledTaskGuard(Clock clock, long baseCooldownMs, long maxCooldownMs) {
        this.clock = clock;
        this.baseCooldownMs = Math.max(1000L, baseCooldownMs);
        this.maxCooldownMs = Math.max(this.baseCooldownMs, maxCooldownMs);
    }

    /**
     * 是否允许本次执行。
     *
     * @param task 任务名，必须与 {@link #recordFailure}/{@link #recordSuccess} 用同一个字符串
     * @return true＝可以跑；false＝还在冷却期，调用方应直接 return
     */
    public boolean allow(String task) {
        FailureState state = states.get(task);
        if (state == null) {
            // 从没失败过：快速放行。正常运行时每 2 秒走一次，这里不能有任何日志或锁开销
            return true;
        }
        // 锁住单个任务的状态，避免与 recordFailure 里「改 nextAttemptAt」交错时读到半更新值
        synchronized (state) {
            long now = clock.millis();
            if (now >= state.nextAttemptAt) {
                // 冷却到期：放行一次让它去试；成功与否由调用方回报
                return true;
            }
            // 冷却中：只留 DEBUG，默认 INFO 级别不落盘，所以「跳过」本身不会刷屏
            log.debug("[{}] 处于失败退避期，跳过本次执行，剩余 {} ms", task, state.nextAttemptAt - now);
            return false;
        }
    }

    /**
     * 执行成功：清除退避状态；如果之前处于连续失败，打一条恢复日志。
     *
     * @param task 任务名
     */
    public void recordSuccess(String task) {
        // remove 而不是把 consecutive 置 0：正常任务不该在 map 里留空壳，
        // 下次再失败时也能重新从「基数」开始退避
        FailureState state = states.remove(task);
        if (state == null) {
            // 本来就是正常状态：静默返回，避免每个成功轮次都打一行日志
            return;
        }
        synchronized (state) {
            // 「现在 - 本轮首败时间」= 这波故障持续了多久，给运维一个可核对的数字
            long seconds = Math.max(0, (clock.millis() - state.firstFailureAt) / 1000);
            log.info("[{}] 执行恢复：此前连续失败 {} 次、持续 {}s，本次已成功", task, state.consecutive, seconds);
        }
    }

    /**
     * 执行失败：累计连续失败次数，并按退避公式推迟下次尝试时间。
     *
     * <p>日志分两档：首次失败 WARN + 完整堆栈（需要定位）；之后每个退避节点只打一行摘要，
     * 因为同一个根因的堆栈重复一百遍不会带来新信息，只会撑爆日志文件。
     *
     * @param task  任务名
     * @param scene 人话场景，如「刷新课程实时特征失败」，会拼在日志开头
     * @param error 原始异常，首次失败时整段打进日志
     */
    public void recordFailure(String task, String scene, Throwable error) {
        // 没有状态就新建，已有则复用；computeIfAbsent 保证并发下同一任务只创建一个状态对象
        FailureState state = states.computeIfAbsent(task, ignored -> new FailureState());
        synchronized (state) {
            long now = clock.millis();
            // ① 失败次数 +1：既是日志里的「连续失败 N 次」，也是退避公式里的指数来源
            state.consecutive++;
            // ② 记录本轮第一次失败的时间（只在首败写入，之后不覆盖），供恢复日志算持续时长
            if (state.firstFailureAt == 0) {
                state.firstFailureAt = now;
            }
            // ③ 按失败次数算出本次冷却时长，并推出「下次最早允许执行」的时间点
            long cooldown = cooldownOf(state.consecutive);
            state.nextAttemptAt = now + cooldown;
            // ④ 取最内层根因和 SQLState：外壳类型（如 MyBatisSystemException）对排查没有价值
            String cause = rootCauseOf(error);
            String sqlState = DbExceptionClassifier.sqlStateOf(error);
            if (state.consecutive == 1) {
                // 首次失败：带堆栈，第一次就把现场留住
                log.warn("[{}] {} rootCause={} sqlState={}，进入退避：{}s 后重试",
                        task, scene, cause, sqlState, cooldown / 1000, error);
            } else {
                // 后续失败：只打摘要（次数、根因、SQLState、本次退避多久），不带堆栈
                log.warn("[{}] {} 连续失败 {} 次 rootCause={} sqlState={}，退避 {}s",
                        task, scene, state.consecutive, cause, sqlState, cooldown / 1000);
            }
        }
    }

    /**
     * 当前连续失败次数（0 表示正常），供运维接口或单测使用。
     *
     * @param task 任务名
     */
    public int consecutiveFailures(String task) {
        FailureState state = states.get(task);
        return state == null ? 0 : state.consecutive;
    }

    /**
     * 计算冷却时长，也就是退避公式本体：
     *
     * <pre>
     * 冷却时长 = min( 上限, 基数 × 2^(连续失败次数 - 1) )
     * </pre>
     *
     *
     * <p>写法说明：{@code base << shift} 等价于 {@code base × 2^shift}，
     * 用左移只是省一次乘法，语义就是「基数翻倍 shift 次」。
     */
    private long cooldownOf(int consecutive) {
        // 第 1 次失败 shift=0（1 倍基数）；第 2 次 shift=1（2 倍）……最多 shift=10
        int shift = Math.min(Math.max(consecutive - 1, 0), 10);
        // 15s << 0 = 15s；<< 1 = 30s；<< 2 = 60s；<< 3 = 120s（随后被上限截断）
        return Math.min(maxCooldownMs, baseCooldownMs << shift);
    }

    /**
     * 取最深层的原因类型与消息，例如把
     * {@code MyBatisSystemException → CannotGetJdbcConnectionException → SQLException: Communications link failure}
     * 压成最后的 {@code SQLException: Communications link failure}。
     *
     * <p>深度封顶 12 层，并防自引用（cause == this），避免异常链成环时死循环。
     */
    private String rootCauseOf(Throwable error) {
        Throwable current = error;
        for (int depth = 0; current.getCause() != null && current.getCause() != current && depth < 12; depth++) {
            current = current.getCause();
        }
        return current.getClass().getSimpleName() + ": " + current.getMessage();
    }

    /**
     * 单个任务的失败状态。三个字段总是一起读写，所以用状态对象自身的锁保护（见各方法里的 synchronized）。
     */
    private static final class FailureState {

        /** 连续失败次数：从 1 起步；成功时整个对象被移除，因此不需要归零逻辑 */
        private int consecutive;

        /** 本轮第一次失败的时间戳（毫秒）；只在首败时写入，用于恢复日志里的「持续 Ns」 */
        private long firstFailureAt;

        /** 下次允许执行的时间戳（毫秒）＝最后失败时间 + 冷却时长；allow() 用它判断是否放行 */
        private long nextAttemptAt;
    }
}

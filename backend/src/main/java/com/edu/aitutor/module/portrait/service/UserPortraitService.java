package com.edu.aitutor.module.portrait.service;

import com.edu.aitutor.common.RedisKeys;
import com.edu.aitutor.module.portrait.dto.UserPortraitStatRow;
import com.edu.aitutor.module.portrait.entity.UserPortraitTag;
import com.edu.aitutor.module.track.mapper.TrackEventMapper;
import com.edu.aitutor.module.portrait.mapper.UserPortraitTagMapper;
import tools.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 用户画像服务（离线聚合）：
 *
 * <p>每日由 {@code UserPortraitJob} 调用 {@link #refreshAll()}，一条 SQL 把近 N 天的 track_event
 * 按用户聚合 → 内存中换算出活跃档位/偏好类型/平均停留 → upsert 到 user_portrait_tag → 失效该用户缓存。
 * 查询 {@link #getMine(Long)} 走 Redis 缓存，未命中回落 DB，保证低延迟。</p>
 *
 * <p>设计取舍：画像用「近 N 天滚动窗口」而非「仅昨日」，避免单日数据波动导致标签剧烈抖动；
 * 阈值与档位与实时特征 FeatureService 同源，口径一致。</p>
 */
@Slf4j
@Service
public class UserPortraitService {

    /** 聚合窗口天数，默认近 7 天；演示时可临时调小 */
    @Value("${job.portrait.window-days:7}")
    private int windowDays;

    /** 画像缓存 TTL（秒），兜底防止 Job 失败时读到无限旧的缓存 */
    private static final long CACHE_TTL_SECONDS = 3600L;

    /** 活跃档位阈值（近窗口总事件数）：与实时特征口径一致 */
    private static final int ACTIVE_HIGH = 200;
    private static final int ACTIVE_MID = 50;

    @Resource
    private TrackEventMapper trackEventMapper;
    @Resource
    private UserPortraitTagMapper userPortraitTagMapper;
    @Resource
    private StringRedisTemplate redis;
    @Resource
    private ObjectMapper objectMapper;

    /**
     * 聚合全部活跃用户画像并落库，返回处理的用户数。窗口为 [今日-N天 零点, 当前时刻]，
     * 含当天截至触发时的数据（定时 02:00 跑则覆盖前一日全天 + 当日凌晨，手动触发则覆盖至今）。
     */
    public int refreshAll() {
        LocalDateTime end = LocalDateTime.now();
        LocalDateTime start = LocalDate.now().minusDays(windowDays).atStartOfDay();

        List<UserPortraitStatRow> rows = trackEventMapper.statPortraitByRange(start, end);
        if (rows == null || rows.isEmpty()) {
            log.info("[画像聚合] 窗口 {} ~ {} 无活跃用户数据", start, end);
            return 0;
        }

        int upserted = 0;
        for (UserPortraitStatRow row : rows) {
            UserPortraitTag tag = toTag(row);
            userPortraitTagMapper.upsert(tag);
            // 落库后失效该用户缓存，下次查询回落 DB 读到新值
            redis.delete(String.format(RedisKeys.USER_PORTRAIT, row.getUserId()));
            upserted++;
        }
        log.info("[画像聚合] 完成：窗口 {} ~ {} 共处理 {} 个用户", start, end, upserted);
        return upserted;
    }

    /**
     * 查当前用户画像：Redis 缓存优先，未命中读 DB 并回填；无画像返回默认空画像（不返回 null）。
     */
    public UserPortraitTag getMine(Long userId) {
        String key = String.format(RedisKeys.USER_PORTRAIT, userId);
        String cached = redis.opsForValue().get(key);
        if (cached != null) {
            try {
                return objectMapper.readValue(cached, UserPortraitTag.class);
            } catch (Exception e) {
                log.warn("[画像查询] 缓存反序列化失败 user={}，回落 DB：{}", userId, e.getMessage(), e);
            }
        }

        UserPortraitTag tag = userPortraitTagMapper.findByUserId(userId);
        if (tag == null) {
            tag = emptyTag(userId);
        }
        try {
            redis.opsForValue().set(key, objectMapper.writeValueAsString(tag), CACHE_TTL_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("[画像查询] 缓存写入失败 user={}：{}", userId, e.getMessage(), e);
        }
        return tag;
    }

    /** 统计行 → 画像标签：算档位、偏好、平均停留 */
    private UserPortraitTag toTag(UserPortraitStatRow row) {
        long click = nz(row.getClickCnt());
        long like = nz(row.getLikeCnt());
        long fav = nz(row.getFavoriteCnt());
        long share = nz(row.getShareCnt());
        long stay = nz(row.getStayCnt());
        long staySum = nz(row.getStaySum());

        long total = click + like + fav + share + stay;
        long avgStay = stay > 0 ? staySum / stay : 0L;

        UserPortraitTag tag = new UserPortraitTag();
        tag.setUserId(row.getUserId());
        tag.setActiveLevel(activeLevel(total));
        tag.setPrefType(prefType(like, fav, share));
        tag.setAvgStayMs(avgStay);
        tag.setTotalEvents((int) total);
        tag.setClickCount((int) click);
        tag.setLikeCount((int) like);
        tag.setFavoriteCount((int) fav);
        tag.setShareCount((int) share);
        tag.setStatDate(LocalDate.now().minusDays(1));
        tag.setWindowDays(windowDays);
        return tag;
    }

    /** 活跃档位：>=200 HIGH，>=50 MID，其余 LOW */
    private String activeLevel(long total) {
        if (total >= ACTIVE_HIGH) {
            return "HIGH";
        }
        if (total >= ACTIVE_MID) {
            return "MID";
        }
        return "LOW";
    }

    /** 偏好类型：like/favorite/share 取最高，平票优先级 like > favorite > share，全零为 viewer */
    private String prefType(long like, long fav, long share) {
        long max = Math.max(like, Math.max(fav, share));
        if (max == 0) {
            return "viewer";
        }
        if (like == max) {
            return "like";
        }
        if (fav == max) {
            return "favorite";
        }
        return "share";
    }

    /** 无画像记录时的默认空画像，保证前端字段齐全 */
    private UserPortraitTag emptyTag(Long userId) {
        UserPortraitTag tag = new UserPortraitTag();
        tag.setUserId(userId);
        tag.setActiveLevel("LOW");
        tag.setPrefType("viewer");
        tag.setAvgStayMs(0L);
        tag.setTotalEvents(0);
        tag.setClickCount(0);
        tag.setLikeCount(0);
        tag.setFavoriteCount(0);
        tag.setShareCount(0);
        tag.setStatDate(LocalDate.now());
        tag.setWindowDays(windowDays);
        return tag;
    }

    private static long nz(Long v) {
        return v == null ? 0L : v;
    }
}

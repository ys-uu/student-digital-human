package com.edu.aitutor.module.reminder.service;

import com.edu.aitutor.module.dashboard.mq.DashboardRefreshPublisher;
import com.edu.aitutor.module.reminder.entity.Notification;
import com.edu.aitutor.module.reminder.entity.ReviewReminder;
import com.edu.aitutor.module.reminder.mapper.NotificationMapper;
import com.edu.aitutor.module.reminder.mapper.ReviewReminderMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 学习提醒服务：扫描到期复习提醒 → 幂等生成通知（前端按轮询刷新通知中心）。
 *
 * <p>幂等保证：插入前按 (biz_type, biz_id) 判重，
 * 同一条 reminder 无论扫描多少次，只生成一条通知。</p>
 */
@Slf4j
@Service
public class ReminderService {

    /** 通知业务类型：2 复习提醒 */
    private static final int BIZ_TYPE_REVIEW = 2;
    /** 发送渠道：1 站内 */
    private static final int CHANNEL_IN_APP = 1;

    @Resource
    private ReviewReminderMapper reviewReminderMapper;
    @Resource
    private NotificationMapper notificationMapper;
    @Resource
    private DashboardRefreshPublisher dashboardRefreshPublisher;

    /**
     * 扫描到期提醒，为每条生成通知并推送给在线用户。
     * @return 本次新生成的通知条数（去重后）
     */
    public int scanDue() {
        List<ReviewReminder> dueList = reviewReminderMapper.findDue();
        if (dueList.isEmpty()) {
            log.info("[提醒扫描] 无到期提醒");
            return 0;
        }
        int generated = 0;
        for (ReviewReminder r : dueList) {
            // 幂等：同一 (biz_type, biz_id) 已生成过则跳过，不重复插通知、不重复推送
            if (notificationMapper.existsByBiz(BIZ_TYPE_REVIEW, r.getId()) > 0) {
                continue;
            }
            Notification notice = buildNotice(r);
            notificationMapper.insert(notice);
            generated++;
        }
        log.info("[提醒扫描] 到期 {} 条，新生成通知 {} 条", dueList.size(), generated);
        if (generated > 0) {
            Map<String, Object> extra = new LinkedHashMap<>();
            extra.put("generated", generated);
            dashboardRefreshPublisher.publish("reminder.generated", extra);
        }
        return generated;
    }

    /**
     * 每天 00:05 初始化：激活当天开始的学习计划。
     * @return 激活的计划数
     */
    public int dailyInit() {
        int activated = reviewReminderMapper.activateTodayPlans();
        log.info("[每日初始化] 激活当天学习计划 {} 条", activated);
        return activated;
    }

    /**
     * 演示造数：给指定用户生成一条 offsetSeconds 秒后到期的复习提醒。
     * @return 新提醒 id
     */
    public Long createDemo(Long userId, Long kpId, int offsetSeconds, String content) {
        ReviewReminder r = new ReviewReminder();
        r.setUserId(userId);
        r.setKpId(kpId == null ? 1L : kpId);
        r.setStage(1);
        r.setRemindAt(LocalDateTime.now().plusSeconds(offsetSeconds));
        r.setRemindContent(content == null || content.isBlank() ? "考点抽背：演示提醒内容" : content);
        r.setStatus(0);
        reviewReminderMapper.insert(r);
        return r.getId();
    }

    // ==================== 私有 ====================

    private Notification buildNotice(ReviewReminder r) {
        Notification n = new Notification();
        n.setUserId(r.getUserId());
        n.setBizType(BIZ_TYPE_REVIEW);
        n.setBizId(r.getId());
        n.setTitle("复习提醒");
        n.setContent(r.getRemindContent());
        n.setSendChannel(CHANNEL_IN_APP);
        return n;
    }
}

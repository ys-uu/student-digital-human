package com.edu.aitutor.module.reminder.service;

import com.edu.aitutor.module.reminder.entity.Notification;
import com.edu.aitutor.module.reminder.mapper.NotificationMapper;
import com.edu.aitutor.module.reminder.mapper.ReviewReminderMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 通知查询服务：学生查自己的通知列表 / 未读数 / 标记已读；
 * 教务可删除单条或清空某学生的通知（同步跳过底层复习提醒，避免扫描再生）。
 */
@Service
public class NotificationService {

    /** 通知列表默认拉取条数 */
    private static final int DEFAULT_LIMIT = 50;

    /** 清空时最多处理的通知条数 */
    private static final int CLEAR_LIMIT = 1000;

    /** 通知业务类型：2 复习提醒 */
    private static final int BIZ_TYPE_REVIEW = 2;

    @Resource
    private NotificationMapper notificationMapper;
    @Resource
    private ReviewReminderMapper reviewReminderMapper;

    public List<Notification> listMine(Long userId) {
        return notificationMapper.findByUserId(userId, DEFAULT_LIMIT);
    }

    public int unreadCount(Long userId) {
        return notificationMapper.countUnread(userId);
    }

    public boolean markRead(Long id, Long userId) {
        return notificationMapper.markRead(id, userId) > 0;
    }

    /**
     * 删除一条通知。若为复习提醒，同时把底层 review_reminder 置为「已跳过」，
     * 否则下一轮扫描会重新生成同样的通知。
     */
    public boolean deleteOne(Long id, Long userId) {
        Notification notification = notificationMapper.findById(id);
        if (notification == null || !userId.equals(notification.getUserId())) {
            return false;
        }
        skipReviewReminder(notification);
        return notificationMapper.deleteById(id, userId) > 0;
    }

    /**
     * 清空某学生的全部通知，并跳过所有关联的复习提醒。
     *
     * @return 删除通知数、跳过提醒数
     */
    public Map<String, Object> clearByUser(Long userId) {
        List<Notification> list = notificationMapper.findByUserId(userId, CLEAR_LIMIT);
        int skipped = 0;
        for (Notification notification : list) {
            if (skipReviewReminder(notification)) {
                skipped++;
            }
        }
        int deleted = notificationMapper.deleteByUser(userId);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("deleted", deleted);
        data.put("skippedReminders", skipped);
        data.put("tip", "已删除 " + deleted + " 条通知，跳过 " + skipped + " 条复习提醒");
        return data;
    }

    /** 复习提醒类型的通知，删除时把对应提醒置为已跳过，防止扫描再生 */
    private boolean skipReviewReminder(Notification notification) {
        if (!Integer.valueOf(BIZ_TYPE_REVIEW).equals(notification.getBizType())
                || notification.getBizId() == null) {
            return false;
        }
        return reviewReminderMapper.skip(notification.getBizId()) > 0;
    }
}

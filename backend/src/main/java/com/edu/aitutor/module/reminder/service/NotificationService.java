package com.edu.aitutor.module.reminder.service;

import com.edu.aitutor.module.reminder.entity.Notification;
import com.edu.aitutor.module.reminder.mapper.NotificationMapper;
import com.edu.aitutor.module.reminder.mapper.ReviewReminderMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 通知查询服务：学生查自己的通知列表 / 未读数 / 标记已读 / 删除自己的通知。
 */
@Slf4j
@Service
public class NotificationService {

    /** 通知列表默认拉取条数 */
    private static final int DEFAULT_LIMIT = 50;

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
        boolean updated = notificationMapper.markRead(id, userId) > 0;
        log.info("通知标记已读 notificationId={} userId={} changed={}", id, userId, updated);
        return updated;
    }

    /**
     * 删除一条通知。若为复习提醒，同时把底层 review_reminder 置为「已跳过」，
     * 否则下一轮扫描会重新生成同样的通知。
     */
    public boolean deleteOne(Long id, Long userId) {
        Notification notification = notificationMapper.findById(id);
        if (notification == null || !userId.equals(notification.getUserId())) {
            log.warn("删除通知失败：通知不存在或不属于当前用户 notificationId={} userId={}", id, userId);
            return false;
        }
        skipReviewReminder(notification);
        boolean deleted = notificationMapper.deleteById(id, userId) > 0;
        if (deleted) {
            log.info("删除通知成功 notificationId={} userId={} bizType={}",
                    id, userId, notification.getBizType());
        } else {
            log.warn("删除通知未生效 notificationId={} operator={}", id, userId);
        }
        return deleted;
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

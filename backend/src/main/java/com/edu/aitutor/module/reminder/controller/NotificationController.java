package com.edu.aitutor.module.reminder.controller;

import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.reminder.entity.Notification;
import com.edu.aitutor.module.reminder.service.NotificationService;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 通知中心接口：学生查自己的通知列表、未读数、标记已读。
 */
@RestController
@RequestMapping("/api/v1/notification")
public class NotificationController {

    @Resource
    private NotificationService notificationService;

    /** 当前用户的通知列表（倒序） */
    @GetMapping("/mine")
    public Result<List<Notification>> mine() {
        Long userId = SecurityUtils.currentUserId();
        if (userId == null) {
            return Result.error(401, "未登录");
        }
        return Result.success(notificationService.listMine(userId));
    }

    /** 当前用户未读通知数（前端红点用，可高频轮询） */
    @GetMapping("/unread-count")
    public Result<Map<String, Object>> unreadCount() {
        Long userId = SecurityUtils.currentUserId();
        if (userId == null) {
            return Result.error(401, "未登录");
        }
        Map<String, Object> data = new HashMap<>();
        data.put("count", notificationService.unreadCount(userId));
        return Result.success(data);
    }

    /** 标记某条通知已读 */
    @PutMapping("/read/{id}")
    public Result<Boolean> read(@PathVariable Long id) {
        Long userId = SecurityUtils.currentUserId();
        if (userId == null) {
            return Result.error(401, "未登录");
        }
        return Result.success(notificationService.markRead(id, userId));
    }

    /** 删除自己的一条通知；复习提醒会同步置为已跳过，防止扫描再生 */
    @DeleteMapping("/{id}")
    public Result<Boolean> delete(@PathVariable Long id) {
        Long userId = SecurityUtils.currentUserId();
        if (userId == null) {
            return Result.error(401, "未登录");
        }
        if (notificationService.deleteOne(id, userId)) {
            return Result.success(true);
        }
        return Result.error(ErrorCode.NOT_FOUND, "通知不存在或不属于当前用户");
    }

    /** 【教务】查看指定学生的通知列表与未读数（演示控制台用） */
    @GetMapping("/admin/list")
    @PreAuthorize("@ss.hasRole('admin')")
    public Result<Map<String, Object>> listByUser(@RequestParam Long userId) {
        Map<String, Object> data = new HashMap<>();
        data.put("list", notificationService.listMine(userId));
        data.put("unread", notificationService.unreadCount(userId));
        return Result.success(data);
    }

    /** 【教务】删除指定学生的一条通知；复习提醒会同步置为已跳过，防止扫描再生 */
    @DeleteMapping("/admin/{id}")
    @PreAuthorize("@ss.hasRole('admin')")
    public Result<Boolean> deleteByUser(@PathVariable Long id, @RequestParam Long userId) {
        if (notificationService.deleteOne(id, userId)) {
            return Result.success(true);
        }
        return Result.error(ErrorCode.NOT_FOUND, "通知不存在或不属于该学生");
    }

    /** 【教务】清空指定学生的全部通知，并跳过关联的复习提醒 */
    @DeleteMapping("/admin/clear")
    @PreAuthorize("@ss.hasRole('admin')")
    public Result<Map<String, Object>> clearByUser(@RequestParam Long userId) {
        return Result.success(notificationService.clearByUser(userId));
    }
}

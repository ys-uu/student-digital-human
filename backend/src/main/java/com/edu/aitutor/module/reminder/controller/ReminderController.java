package com.edu.aitutor.module.reminder.controller;

import com.edu.aitutor.common.Result;
import com.edu.aitutor.module.reminder.service.ReminderService;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * 学习提醒管理接口（仅教务 admin）：手动触发扫描 + 造演示数据。
 * 与画像的 /admin/refresh 同套路，方便演示免等到点。
 */
@RestController
@RequestMapping("/api/v1/reminder")
public class ReminderController {

    @Resource
    private ReminderService reminderService;

    /** 手动触发一次到期提醒扫描，返回新生成的通知数（教师端演示"发布→扫描→学生收到"回路） */
    @PostMapping("/admin/scan-now")
    @PreAuthorize("@ss.hasRole('admin') or @ss.hasRole('teacher')")
    public Result<Map<String, Object>> scanNow() {
        int generated = reminderService.scanDue();
        Map<String, Object> data = new HashMap<>();
        data.put("generated", generated);
        data.put("tip", generated > 0 ? "扫描完成，已生成 " + generated + " 条通知"
                                     : "扫描完成，暂无新到期提醒（或通知已生成过）");
        return Result.success(data);
    }

    /**
     * 造演示数据：给指定学生生成一条 offsetSeconds 秒后到期的复习提醒。
     * @param userId        目标学生 user_id
     * @param offsetSeconds 多少秒后到期（演示用 60~120）
     * @param kpId          知识点 id（可空，默认 1）
     * @param content       提醒内容（可空）
     */
    @PostMapping("/admin/demo-create")
    @PreAuthorize("@ss.hasRole('admin')")
    public Result<Map<String, Object>> demoCreate(
            @RequestParam Long userId,
            @RequestParam(defaultValue = "90") int offsetSeconds,
            @RequestParam(required = false) Long kpId,
            @RequestParam(required = false) String content) {
        Long id = reminderService.createDemo(userId, kpId, offsetSeconds, content);
        Map<String, Object> data = new HashMap<>();
        data.put("reminderId", id);
        data.put("tip", "已生成 " + offsetSeconds + " 秒后到期的提醒，点击「立即扫描」即可触发通知");
        return Result.success(data);
    }
}

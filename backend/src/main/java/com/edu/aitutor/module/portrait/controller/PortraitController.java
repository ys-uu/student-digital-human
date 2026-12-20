package com.edu.aitutor.module.portrait.controller;

import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.framework.security.SecurityUtils;
import lombok.extern.slf4j.Slf4j;
import com.edu.aitutor.module.portrait.entity.UserPortraitTag;
import com.edu.aitutor.module.portrait.service.UserPortraitService;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * 用户画像接口：学生查自己的画像标签，教务可手动触发重算（便于演示，免等到凌晨 02:00）。
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/portrait")
public class PortraitController {

    @Resource
    private UserPortraitService userPortraitService;

    /** 查当前登录用户的画像标签（缓存优先） */
    @GetMapping("/mine")
    public Result<UserPortraitTag> mine() {
        Long userId = SecurityUtils.currentUserId();
        if (userId == null) {
            return Result.error(401, "未登录");
        }
        return Result.success(userPortraitService.getMine(userId));
    }

    /** 手动触发全量画像重算，仅教务(admin)可调，方便演示与补算 */
    @OperationLog(title = "重算用户画像", businessType = BusinessType.UPDATE)
    @PostMapping("/admin/refresh")
    @PreAuthorize("@ss.hasRole('admin')")
    public Result<Map<String, Object>> refresh() {
        Long operator = SecurityUtils.currentUserId();
        int count = userPortraitService.refreshAll();
        log.info("手动刷新用户画像完成 processed={} operator={}", count, operator);
        Map<String, Object> data = new HashMap<>();
        data.put("processed", count);
        data.put("tip", "画像已重算，各用户缓存已失效，下次查询即读新值");
        return Result.success(data);
    }
}

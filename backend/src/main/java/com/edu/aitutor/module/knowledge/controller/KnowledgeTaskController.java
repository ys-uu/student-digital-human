package com.edu.aitutor.module.knowledge.controller;

import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.knowledge.service.KnowledgeTaskService;
import com.edu.aitutor.module.knowledge.vo.TaskProgressVO;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 通用异步任务进度查询（接口文档 4.9），当前承接文档入库任务。
 */
@PreAuthorize("isAuthenticated()")
@RestController
@RequestMapping("/api/v1/tasks")
public class KnowledgeTaskController {

    @Resource
    private KnowledgeTaskService knowledgeTaskService;

    /** 4.9 异步任务进度查询：返回 {taskId, status, progress, msg}，校验任务归属 */
    @GetMapping("/{taskId}")
    public Result<TaskProgressVO> get(@PathVariable String taskId) {
        return Result.success(knowledgeTaskService.getTask(taskId, SecurityUtils.currentUserId()));
    }
}

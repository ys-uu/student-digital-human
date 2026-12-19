package com.edu.aitutor.module.chat.controller;

import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.chat.dto.AvatarConfigUpdateRequest;
import com.edu.aitutor.module.chat.dto.ChatSessionCreateRequest;
import com.edu.aitutor.module.chat.dto.FeedbackRequest;
import com.edu.aitutor.module.chat.dto.SwitchCourseKbRequest;
import com.edu.aitutor.module.chat.mapper.CourseKnowledgeBaseMapper.CourseOption;
import com.edu.aitutor.module.chat.service.ChatService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 数字人配置与对话会话接口（接口文档第 5、6 章）。
 *
 * <p>注意：AI 流式对话本身走后端 Python 服务的 {@code /api/v1/ai/chat/sessions/{id}/stream}
 * （接口文档 17.5.1），不在本控制器内。本控制器只负责会话的创建、查询、反馈与结束。</p>
 */
@Validated
@RestController
@RequestMapping("/api/v1")
public class ChatController {

    @Resource
    private ChatService chatService;

    // ==================== 5. 数字人伴侣 ====================

    /** 5.1 获取数字人配置 */
    @GetMapping("/digital-human/config")
    public Result<Map<String, Object>> getAvatarConfig() {
        return Result.success(chatService.getAvatarConfig(SecurityUtils.currentUserId()));
    }

    /** 5.2 更新数字人配置（形象自定义） */
    @PutMapping("/digital-human/config")
    @OperationLog(title = "更新数字人配置", businessType = BusinessType.UPDATE)
    public Result<Map<String, Object>> updateAvatarConfig(@Valid @RequestBody AvatarConfigUpdateRequest request) {
        return Result.success(chatService.updateAvatarConfig(SecurityUtils.currentUserId(), request));
    }

    /** 5.3 数字人欢迎语（状态感知） */
    @GetMapping("/digital-human/greeting")
    public Result<Map<String, Object>> greeting(@RequestParam(required = false) Integer sceneType) {
        return Result.success(chatService.greeting(SecurityUtils.currentUserId(), sceneType));
    }

    // ==================== 6.1 创建会话 ====================

    @PostMapping("/chat/sessions")
    @OperationLog(title = "创建 AI 会话", businessType = BusinessType.INSERT)
    public Result<Map<String, Object>> createSession(@Valid @RequestBody ChatSessionCreateRequest request) {
        return Result.success(chatService.createSession(SecurityUtils.currentUserId(), request));
    }

    // ==================== 6.3 会话列表 ====================

    @GetMapping("/chat/sessions")
    public Result<Map<String, Object>> listSessions(@RequestParam(required = false) Long courseId,
                                                    @RequestParam(required = false) Integer sceneType,
                                                    @RequestParam(required = false) Integer status,
                                                    @RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(chatService.listSessions(
                SecurityUtils.currentUserId(), courseId, sceneType, status, page, pageSize));
    }

    // ==================== 6.4 会话详情（消息历史） ====================

    @GetMapping("/chat/sessions/{sessionId}")
    public Result<Map<String, Object>> sessionDetail(@PathVariable @Positive(message = "sessionId 必须为正整数") Long sessionId) {
        return Result.success(chatService.sessionDetail(sessionId, SecurityUtils.currentUserId()));
    }

    // ==================== 6.5 消息反馈 ====================

    @PostMapping("/chat/messages/{messageId}/feedback")
    @OperationLog(title = "AI 消息反馈", businessType = BusinessType.UPDATE)
    public Result<Map<String, Object>> feedback(@PathVariable @Positive(message = "messageId 必须为正整数") Long messageId,
                                                @Valid @RequestBody FeedbackRequest request) {
        return Result.success(chatService.feedback(
                messageId, SecurityUtils.currentUserId(), request.getFeedback()));
    }

    // ==================== 6.6 结束会话 ====================

    @PostMapping("/chat/sessions/{sessionId}/close")
    @OperationLog(title = "结束 AI 会话", businessType = BusinessType.UPDATE)
    public Result<Map<String, Object>> closeSession(@PathVariable @Positive(message = "sessionId 必须为正整数") Long sessionId) {
        return Result.success(chatService.closeSession(sessionId, SecurityUtils.currentUserId()));
    }

    // ==================== 6.6.1 删除会话 ====================

    /**
     * 删除（逻辑删除）自己的历史会话。
     *
     * <p>前端在会话列表项上提供删除按钮，弹确认框后再调用本接口；
     * 服务端校验会话归属，删除只置 is_deleted=1，消息记录保留。</p>
     */
    @DeleteMapping("/chat/sessions/{sessionId}")
    @OperationLog(title = "删除 AI 会话", businessType = BusinessType.DELETE)
    public Result<Map<String, Object>> deleteSession(@PathVariable @Positive(message = "sessionId 必须为正整数") Long sessionId) {
        return Result.success(chatService.deleteSession(sessionId, SecurityUtils.currentUserId()));
    }

    // ==================== 6.7 课程对应的知识库 ====================

    @GetMapping("/chat/available-courses")
    public Result<List<CourseOption>> availableCourses() {
        return Result.success(chatService.availableCourses(SecurityUtils.currentUserId()));
    }

    @GetMapping("/chat/course-kb")
    public Result<Map<String, Object>> courseKb(
            @RequestParam @Positive(message = "courseId 必须为正整数") Long courseId) {
        return Result.success(chatService.findCourseKb(SecurityUtils.currentUserId(), courseId));
    }

    // ==================== 6.8 对话中切换课程知识库 ====================

    /**
     * 把当前对话挂到另一门课程的知识库上。
     *
     * <p>用于「对话不绑定课程，随时切换课程知识库」的交互：前端在输入框上方放一个课程下拉，
     * 选中即调用本接口。只接收 courseId，知识库由后端按课程反查，前端传的 kbId 一概不采信。</p>
     *
     * @param sessionId 会话 ID
     * @param request   {@code courseId} 为目标课程；传 null 表示取消挂载、回到通用问答
     */
    @PutMapping("/chat/sessions/{sessionId}/course-kb")
    @OperationLog(title = "切换对话知识库", businessType = BusinessType.UPDATE)
    public Result<Map<String, Object>> switchCourseKb(
            @PathVariable @Positive(message = "sessionId 必须为正整数") Long sessionId,
            @RequestBody(required = false) SwitchCourseKbRequest request) {
        return Result.success(chatService.switchCourseKb(
                sessionId, SecurityUtils.currentUserId(), request == null ? null : request.getCourseId()));
    }
}
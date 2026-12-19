package com.edu.aitutor.module.chat.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.module.chat.dto.ChatContextVO;
import com.edu.aitutor.module.chat.dto.SaveMessagesRequest;
import com.edu.aitutor.module.chat.entity.AiUsageLog;
import com.edu.aitutor.module.chat.entity.ChatMessage;
import com.edu.aitutor.module.chat.entity.ChatSession;
import com.edu.aitutor.module.chat.mapper.AiUsageLogMapper;
import com.edu.aitutor.module.chat.mapper.ChatMessageMapper;
import com.edu.aitutor.module.chat.mapper.ChatSessionMapper;
import com.edu.aitutor.module.chat.mapper.CourseKnowledgeBaseMapper;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * 会话与消息的内部接口服务（接口文档 17.6.1 / 17.6.2）。
 *
 * <p>供 Python AI 服务调用，必须在同一服务内完成：会话归属校验、上下文读取、消息与用量落库。</p>
 */
@Slf4j
@Service
public class ChatInternalService {

    /** 上下文默认携带的最近消息条数 */
    private static final int DEFAULT_CONTEXT_LIMIT = 20;

    /** 发送方：1 学生，2 数字人 */
    private static final int ROLE_STUDENT = 1;
    private static final int ROLE_ASSISTANT = 2;

    @Resource
    private ChatSessionMapper chatSessionMapper;

    @Resource
    private CourseKnowledgeBaseMapper courseKnowledgeBaseMapper;

    @Resource
    private ChatMessageMapper chatMessageMapper;

    @Resource
    private AiUsageLogMapper aiUsageLogMapper;

    @Resource
    private ObjectMapper objectMapper;

    /**
     * 17.6.1 拉取会话上下文。
     *
     * <p>会话不存在返回 1005，归属不匹配返回 1004（Python 侧会转成 SSE error 事件）。</p>
     */
    public ChatContextVO loadContext(Long sessionId, Long userId) {
        ChatSession session = chatSessionMapper.findById(sessionId);
        if (session == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        // 归属校验：越权必须拦在调用模型之前，避免白烧 token
        if (!session.getUserId().equals(userId)) {
            log.warn("[AI会话] 上下文越权访问 sessionId={} ownerId={} requestUserId={}",
                    sessionId, session.getUserId(), userId);
            throw new BusinessException(ErrorCode.NO_PERMISSION, "无权访问该会话");
        }

        int limit = Math.max(1, DEFAULT_CONTEXT_LIMIT);
        List<ChatMessage> messages = chatMessageMapper.listRecent(sessionId, limit);

        ChatContextVO vo = new ChatContextVO();
        vo.setUserId(String.valueOf(session.getUserId()));
        // 旧会话不得沿用已失效的权限，也不自动改挂另一知识库。
        if (session.getCourseId() != null && session.getKbId() != null) {
            var course = courseKnowledgeBaseMapper.findAvailable(userId, session.getCourseId());
            if (course != null && session.getKbId().toString().equals(course.kbId())) {
                vo.setKbId(course.kbId());
            }
        }
        vo.setSceneType(session.getSceneType());

        List<ChatContextVO.MessageItem> items = new ArrayList<>(messages.size());
        for (ChatMessage m : messages) {
            ChatContextVO.MessageItem item = new ChatContextVO.MessageItem();
            item.setSenderRole(m.getSenderRole());
            item.setMsgType(m.getMsgType());
            item.setContent(m.getContent());
            item.setMediaUrl(m.getMediaUrl());
            items.add(item);
        }
        vo.setMessages(items);

        log.info("[AI会话] 拉取上下文 sessionId={} userId={} 历史消息 {} 条", sessionId, userId, items.size());
        return vo;
    }

    /**
     * 17.6.2 消息落库。
     *
     * <p>一次事务内完成三件事：写两条 chat_message、更新会话计数、写一条 ai_usage_log。
     * 失败也写（status=0 + failReason），保证失败可审计。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public Long saveMessages(SaveMessagesRequest request) {
        Long sessionId = parseId(request.getSessionId(), "sessionId");
        ChatSession session = chatSessionMapper.findById(sessionId);
        if (session == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "会话不存在");
        }

        SaveMessagesRequest.UserMessage user = request.getUserMessage();
        SaveMessagesRequest.AssistantMessage assistant = request.getAssistantMessage();
        SaveMessagesRequest.Usage usage = request.getUsage();

        // ---------- 1. 学生消息 ----------
        ChatMessage userMsg = new ChatMessage();
        userMsg.setSessionId(sessionId);
        userMsg.setSenderRole(ROLE_STUDENT);
        userMsg.setMsgType(user.getMsgType() == null ? 1 : user.getMsgType());
        userMsg.setContent(nullToEmpty(user.getContent()));
        userMsg.setMediaUrl(user.getMediaUrl());
        chatMessageMapper.insert(userMsg);

        // ---------- 2. 数字人消息 ----------
        ChatMessage aiMsg = new ChatMessage();
        aiMsg.setSessionId(sessionId);
        aiMsg.setSenderRole(ROLE_ASSISTANT);
        aiMsg.setMsgType(1);
        aiMsg.setContent(nullToEmpty(assistant.getContent()));
        aiMsg.setCitedSources(toJson(assistant.getCitedSources()));
        aiMsg.setGuideStage(assistant.getGuideStage());
        aiMsg.setReplyDurationMs(assistant.getReplyDurationMs());
        chatMessageMapper.insert(aiMsg);

        // ---------- 3. 会话计数 ----------
        chatSessionMapper.increaseMessageCount(sessionId, 2);

        // ---------- 4. 用量日志 ----------
        AiUsageLog usageLog = new AiUsageLog();
        usageLog.setUserId(session.getUserId());
        usageLog.setSessionId(sessionId);
        usageLog.setKbId(null);
        usageLog.setModelName(nullToEmpty(usage.getModelName()));
        usageLog.setSceneType(session.getSceneType());
        usageLog.setPromptTokens(nvl(usage.getPromptTokens()));
        usageLog.setCompletionTokens(nvl(usage.getCompletionTokens()));
        usageLog.setTotalTokens(nvl(usage.getTotalTokens()));
        usageLog.setDurationMs(assistant.getReplyDurationMs());
        usageLog.setStatus(usage.getStatus() == null ? 1 : usage.getStatus());
        usageLog.setFailReason(truncate(usage.getFailReason(), 200));
        aiUsageLogMapper.insert(usageLog);

        log.info("[AI会话] 消息落库完成 sessionId={} userMsgId={} aiMsgId={} 状态={} "
                        + "tokens={}/{}/{} clientMsgId={}",
                sessionId, userMsg.getId(), aiMsg.getId(), usageLog.getStatus(),
                usageLog.getPromptTokens(), usageLog.getCompletionTokens(),
                usageLog.getTotalTokens(), request.getClientMsgId());
        return aiMsg.getId();
    }

    // ---------------- 工具方法 ----------------

    private Long parseId(String raw, String field) {
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException | NullPointerException e) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, field + " 必须是数字");
        }
    }

    private String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private Integer nvl(Integer v) {
        return v == null ? 0 : v;
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException e) {
            // 引用来源序列化失败不应阻断落库，降级为空数组并留日志
            log.warn("[AI会话] 引用来源序列化失败，已降级为空数组", e);
            return "[]";
        }
    }
}
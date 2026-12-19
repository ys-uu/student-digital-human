package com.edu.aitutor.module.chat.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.module.chat.dto.AvatarConfigUpdateRequest;
import com.edu.aitutor.module.chat.dto.ChatSessionCreateRequest;
import com.edu.aitutor.module.chat.entity.AvatarConfig;
import com.edu.aitutor.module.chat.entity.ChatMessage;
import com.edu.aitutor.module.chat.entity.ChatSession;
import com.edu.aitutor.module.chat.mapper.AvatarConfigMapper;
import com.edu.aitutor.module.chat.mapper.ChatMessageMapper;
import com.edu.aitutor.module.chat.mapper.ChatSessionMapper;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 数字人与会话的公开接口服务（接口文档第 5、6 章）。
 *
 * <p>所有写操作均校验归属，防止越权读取或修改他人数据。</p>
 */
@Slf4j
@Service
public class ChatService {

    /** 发送方：1 学生，2 数字人 */
    private static final int ROLE_ASSISTANT = 2;

    private static final String[] SCENE_NAMES = {
            "", "课前预习", "课中伴学", "作业辅导", "课后复习", "日常陪伴"
    };

    @Resource
    private AvatarConfigMapper avatarConfigMapper;

    @Resource
    private ChatSessionMapper chatSessionMapper;

    @Resource
    private ChatMessageMapper chatMessageMapper;

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private com.edu.aitutor.module.chat.mapper.CourseKnowledgeBaseMapper courseKnowledgeBaseMapper;

    // ==================== 5.1 数字人配置 ====================

    /**
     * 取数字人配置：学生个性化配置优先，没有则回退系统默认模板。
     */
    public Map<String, Object> getAvatarConfig(Long userId) {
        AvatarConfig config = avatarConfigMapper.findByUserId(userId);
        if (config == null) {
            config = avatarConfigMapper.findSystemDefault();
        }
        if (config == null) {
            // 连模板都没有时返回内置默认值，保证前端能正常渲染
            return builtinDefaultConfig();
        }
        return toAvatarVO(config);
    }

    // ==================== 5.2 更新数字人配置 ====================

    /**
     * 更新配置：学生没有个人配置时先复制系统模板再合并修改。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateAvatarConfig(Long userId, AvatarConfigUpdateRequest request) {
        AvatarConfig existing = avatarConfigMapper.findByUserId(userId);
        boolean isNew = existing == null;

        AvatarConfig target;
        if (isNew) {
            // 以系统模板为底，避免未传字段变成 null
            AvatarConfig template = avatarConfigMapper.findSystemDefault();
            target = new AvatarConfig();
            target.setUserId(userId);
            target.setConfigName(template != null ? template.getConfigName() : "我的数字人");
            target.setAvatarStyle(template != null ? template.getAvatarStyle() : 1);
            target.setAvatarImageUrl(template != null ? template.getAvatarImageUrl() : null);
            target.setVoiceId(template != null ? template.getVoiceId() : "female_warm");
            target.setToneStyle(template != null ? template.getToneStyle() : 1);
            target.setSpeechRate(template != null ? template.getSpeechRate() : BigDecimal.ONE);
            target.setActionConfig(template != null ? template.getActionConfig() : null);
            target.setSubjectStyle(template != null ? template.getSubjectStyle() : null);
            target.setIsDefault(1);
        } else {
            target = existing;
        }

        if (request.getConfigName() != null) {
            target.setConfigName(request.getConfigName());
        }
        if (request.getAvatarStyle() != null) {
            target.setAvatarStyle(request.getAvatarStyle());
        }
        if (request.getAvatarImageUrl() != null) {
            target.setAvatarImageUrl(request.getAvatarImageUrl());
        }
        if (request.getVoiceId() != null) {
            target.setVoiceId(request.getVoiceId());
        }
        if (request.getToneStyle() != null) {
            target.setToneStyle(request.getToneStyle());
        }
        if (request.getSpeechRate() != null) {
            target.setSpeechRate(request.getSpeechRate());
        }
        if (request.getActionConfig() != null) {
            target.setActionConfig(toJson(request.getActionConfig()));
        }
        if (request.getSubjectStyle() != null) {
            target.setSubjectStyle(request.getSubjectStyle());
        }

        if (isNew) {
            avatarConfigMapper.insert(target);
        } else {
            avatarConfigMapper.update(target);
        }
        // 保证同一学生只有一条默认配置
        avatarConfigMapper.clearOtherDefaults(userId, target.getId());

        log.info("[数字人] 配置更新完成 userId={} configId={} 新建={}", userId, target.getId(), isNew);
        return toAvatarVO(target);
    }

    // ==================== 5.3 欢迎语 ====================

    /**
     * 状态感知欢迎语。
     *
     * <p>一期先返回固定话术 + 当前场景，任务数 / 连击 / 疲劳度等真实状态待 D 的学情接口就绪后接入。</p>
     */
    public Map<String, Object> greeting(Long userId, Integer sceneType) {
        String scene = (sceneType != null && sceneType >= 1 && sceneType <= 5)
                ? SCENE_NAMES[sceneType] : "学习";
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("text", "同学你好，我是你的学习伙伴，今天想在「" + scene + "」上聊点什么？");
        vo.put("audioUrl", null);
        vo.put("durationMs", 0);
        vo.put("action", "wave");
        // 真实学情数据由 D 的模块提供，这里先给占位，避免前端为空导致报错
        vo.put("stateHints", Map.of(
                "unfinishedTasks", 0,
                "streakDays", 0,
                "fatigueLevel", "unknown"
        ));
        log.info("[数字人] 获取欢迎语 userId={} sceneType={}", userId, sceneType);
        return vo;
    }

    // ==================== 6.1 创建会话 ====================

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createSession(Long userId, ChatSessionCreateRequest request) {
        ChatSession session = new ChatSession();
        session.setSessionNo("SS" + UUID.randomUUID().toString().replace("-", "").substring(0, 18).toUpperCase());
        session.setUserId(userId);
        session.setCourseId(request.getCourseId());
        session.setKpId(request.getKpId());
        session.setKbId(request.getKbId());
        session.setSceneType(request.getSceneType());
        session.setTitle(hasText(request.getTitle()) ? request.getTitle() : defaultTitle(request.getSceneType()));
        session.setStatus(1);
        session.setMessageCount(0);
        chatSessionMapper.insert(session);

        log.info("[AI会话] 创建成功 sessionId={} userId={} sceneType={} title={}",
                session.getId(), userId, session.getSceneType(), session.getTitle());
        return toSessionVO(session);
    }

    // ==================== 6.3 会话列表 ====================

    public Map<String, Object> listSessions(Long userId, Long courseId, Integer sceneType,
                                            Integer status, int page, int pageSize) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, pageSize), 100);
        int offset = (safePage - 1) * safeSize;

        List<ChatSession> rows = chatSessionMapper.pageByUser(userId, courseId, sceneType, status, offset, safeSize);
        long total = chatSessionMapper.countByUser(userId, courseId, sceneType, status);

        List<Map<String, Object>> list = new ArrayList<>(rows.size());
        for (ChatSession s : rows) {
            list.add(toSessionVO(s));
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("list", list);
        data.put("total", total);
        data.put("page", safePage);
        data.put("pageSize", safeSize);
        data.put("hasMore", (long) offset + rows.size() < total);
        return data;
    }

    // ==================== 6.4 会话详情 ====================

    public Map<String, Object> sessionDetail(Long sessionId, Long userId) {
        ChatSession session = requireOwnedSession(sessionId, userId);

        List<ChatMessage> messages = chatMessageMapper.listBySession(sessionId);
        List<Map<String, Object>> list = new ArrayList<>(messages.size());
        for (ChatMessage m : messages) {
            list.add(toMessageVO(m));
        }

        Map<String, Object> data = toSessionVO(session);
        data.put("messages", list);
        data.put("messageCount", list.size());
        return data;
    }

    // ==================== 6.5 消息反馈 ====================

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> feedback(Long messageId, Long userId, Integer feedback) {
        ChatMessage message = chatMessageMapper.findById(messageId);
        if (message == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "消息不存在");
        }
        // 通过消息 → 会话校验归属，防止给他人消息打分
        requireOwnedSession(message.getSessionId(), userId);

        chatMessageMapper.updateFeedback(messageId, feedback);
        log.info("[AI会话] 反馈已记录 messageId={} userId={} feedback={}", messageId, userId, feedback);

        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("messageId", String.valueOf(messageId));
        vo.put("feedback", feedback);
        return vo;
    }

    // ==================== 6.6 结束会话 ====================

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> closeSession(Long sessionId, Long userId) {
        requireOwnedSession(sessionId, userId);
        chatSessionMapper.close(sessionId);
        log.info("[AI会话] 会话已结束 sessionId={} userId={}", sessionId, userId);

        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("sessionId", String.valueOf(sessionId));
        vo.put("status", 0);
        return vo;
    }

    // ==================== 6.8 对话中切换课程知识库 ====================

    /**
     * 把已有会话挂到另一门课程的知识库上（对话中切换课程）。
     *
     * <p>设计要点：</p>
     * <ol>
     *   <li><b>不切断对话</b>：只改 {@code chat_session.course_id / kb_id}，消息历史原样保留，
     *       切换后 AI 从下一条提问起按新知识库检索；</li>
     *   <li><b>不信任前端传来的 kbId</b>：只接收 courseId，知识库由
     *       {@link CourseKnowledgeBaseMapper#findKbIdByCourse} 反查，
     *       避免前端伪造 kbId 越权读取别人的私有库；</li>
     *   <li><b>课程可以取消挂载</b>：courseId 传 null 表示本对话回到通用问答；</li>
     *   <li><b>归属校验在前</b>：不是本人的会话直接 1004，不落任何库。</li>
     * </ol>
     *
     * @param sessionId 会话 ID
     * @param userId    当前登录用户
     * @param courseId  目标课程 ID；null 表示取消挂载（通用问答）
     * @return 切换后的会话摘要（含新的 courseId / kbId）
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> switchCourseKb(Long sessionId, Long userId, Long courseId) {
        ChatSession session = requireOwnedSession(sessionId, userId);

        Long kbId = null;
        if (courseId != null) {
            // 课程维度反查知识库：课程 2 → 知识库 3，两套编号不能互相代替
            kbId = courseKnowledgeBaseMapper.findKbIdByCourse(courseId);
            if (kbId == null) {
                log.info("[AI会话] 课程暂未建知识库，切换后走通用问答 sessionId={} courseId={}", sessionId, courseId);
            }
        }

        chatSessionMapper.updateCourseAndKb(sessionId, courseId, kbId);

        log.info("[AI会话] 切换课程知识库 sessionId={} userId={} courseId={} kbId={} 原kbId={}",
                sessionId, userId, courseId, kbId, session.getKbId());

        // 切换只影响后续检索，历史消息的引用保持原样；回读一次拿到落库后的最终值
        ChatSession updated = chatSessionMapper.findById(sessionId);
        return toSessionVO(updated != null ? updated : session);
    }

    // ==================== 6.9 删除会话 ====================

    /**
     * 删除（逻辑删除）会话：学生清理自己的历史对话。
     *
     * <p>设计要点：</p>
     * <ol>
     *   <li><b>只删自己的</b>：先走 {@link #requireOwnedSession} 校验归属，
     *       他人的 sessionId 一律 403，避免遍历 id 删别人的对话；</li>
     *   <li><b>逻辑删除</b>：只置 {@code is_deleted = 1}，会话与消息记录保留，
     *       既便于审计与误删排查，也不破坏已有的引用统计；</li>
     *   <li><b>幂等</b>：已删除的会话再次删除返回 404，不报 500。</li>
     * </ol>
     *
     * @return 删除结果摘要（sessionId / deleted=true）
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> deleteSession(Long sessionId, Long userId) {
        requireOwnedSession(sessionId, userId);
        int affected = chatSessionMapper.softDelete(sessionId, userId);
        if (affected == 0) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "会话不存在或已删除");
        }
        log.info("[AI会话] 会话已删除 sessionId={} userId={}", sessionId, userId);

        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("sessionId", String.valueOf(sessionId));
        vo.put("deleted", true);
        return vo;
    }

    // ==================== 内部工具 ====================

    /** 校验会话存在且属于该用户 */
    private ChatSession requireOwnedSession(Long sessionId, Long userId) {
        ChatSession session = chatSessionMapper.findById(sessionId);
        if (session == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        if (!session.getUserId().equals(userId)) {
            log.warn("[AI会话] 越权访问 sessionId={} ownerId={} requestUserId={}",
                    sessionId, session.getUserId(), userId);
            throw new BusinessException(ErrorCode.NO_PERMISSION, "无权访问该会话");
        }
        return session;
    }

    private String defaultTitle(Integer sceneType) {
        String scene = (sceneType != null && sceneType >= 1 && sceneType <= 5) ? SCENE_NAMES[sceneType] : "学习";
        return scene + "-新会话";
    }

    private boolean hasText(String s) {
        return s != null && !s.isBlank();
    }

    /** 会话 VO：ID 一律转字符串，避免前端大整数精度丢失 */
    private Map<String, Object> toSessionVO(ChatSession s) {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("sessionId", String.valueOf(s.getId()));
        vo.put("sessionNo", s.getSessionNo());
        vo.put("courseId", s.getCourseId() == null ? null : String.valueOf(s.getCourseId()));
        vo.put("kpId", s.getKpId() == null ? null : String.valueOf(s.getKpId()));
        // kbId 必须返回：前端头部要显示「当前对话挂的知识库」，对话中切换课程也依赖它
        vo.put("kbId", s.getKbId() == null ? null : String.valueOf(s.getKbId()));
        vo.put("sceneType", s.getSceneType());
        vo.put("title", s.getTitle());
        vo.put("status", s.getStatus());
        vo.put("messageCount", s.getMessageCount());
        vo.put("lastMessageAt", s.getLastMessageAt());
        vo.put("createdAt", s.getCreateTime());
        return vo;
    }

    private Map<String, Object> toMessageVO(ChatMessage m) {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("id", String.valueOf(m.getId()));
        vo.put("senderRole", m.getSenderRole());
        vo.put("msgType", m.getMsgType());
        vo.put("content", m.getContent());
        vo.put("mediaUrl", m.getMediaUrl());
        vo.put("citedSources", fromJson(m.getCitedSources()));
        vo.put("guideStage", m.getGuideStage());
        vo.put("feedback", m.getFeedback());
        vo.put("replyDurationMs", m.getReplyDurationMs());
        vo.put("createTime", m.getCreateTime());
        return vo;
    }

    private Map<String, Object> toAvatarVO(AvatarConfig c) {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("id", String.valueOf(c.getId()));
        vo.put("configName", c.getConfigName());
        vo.put("avatarStyle", c.getAvatarStyle());
        vo.put("avatarImageUrl", c.getAvatarImageUrl());
        vo.put("voiceId", c.getVoiceId());
        vo.put("toneStyle", c.getToneStyle());
        vo.put("speechRate", c.getSpeechRate());
        vo.put("actionConfig", fromJson(c.getActionConfig()));
        vo.put("subjectStyle", c.getSubjectStyle());
        vo.put("isDefault", c.getIsDefault());
        return vo;
    }

    private Map<String, Object> builtinDefaultConfig() {
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("id", "0");
        vo.put("configName", "学习伙伴");
        vo.put("avatarStyle", 1);
        vo.put("avatarImageUrl", null);
        vo.put("voiceId", "female_warm");
        vo.put("toneStyle", 1);
        vo.put("speechRate", BigDecimal.ONE);
        vo.put("actionConfig", new HashMap<>());
        vo.put("subjectStyle", null);
        vo.put("isDefault", 1);
        return vo;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException e) {
            log.warn("[数字人] JSON 序列化失败，已降级为 null", e);
            return null;
        }
    }

    private Object fromJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, Object.class);
        } catch (JacksonException e) {
            log.warn("[数字人] JSON 解析失败，已返回原始字符串", e);
            return json;
        }
    }

    // ==================== 课程知识库映射 ====================

    /**
     * 查课程挂载的课程知识库。
     *
     * <p>课程 id 与知识库 id 不是同一套编号（课程 2 可能对应知识库 3），
     * 前端建会话时必须拿到真实 kbId，否则会因外键校验失败报「关联的记录不存在」。</p>
     *
     * @return {courseId, kbId}；kbId 为 null 表示该课程暂无知识库
     */
    public Map<String, Object> findCourseKb(long courseId) {
        Long kbId = courseKnowledgeBaseMapper.findKbIdByCourse(courseId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("courseId", String.valueOf(courseId));
        // 统一按字符串序列化，与项目其它接口的 BIGINT 约定保持一致
        result.put("kbId", kbId == null ? null : String.valueOf(kbId));
        log.info("[AI会话] 查询课程知识库 courseId={} kbId={}", courseId, kbId);
        return result;
    }
}
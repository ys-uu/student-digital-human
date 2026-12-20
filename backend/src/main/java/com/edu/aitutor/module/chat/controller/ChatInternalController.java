package com.edu.aitutor.module.chat.controller;

import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.module.chat.dto.ChatContextVO;
import com.edu.aitutor.module.chat.dto.SaveMessagesRequest;
import com.edu.aitutor.module.chat.service.ChatInternalService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 内部接口（接口文档 17.6.1 / 17.6.2）。
 *
 * <p>仅供 Python AI 服务在容器内网调用，鉴权由 {@link InternalTokenInterceptor}
 * 校验 {@code X-Internal-Token}；Nginx 侧对 {@code /internal/**} 一律返回 404，
 * 因此外部无法访问。</p>
 */
@Slf4j
@RestController
@RequestMapping("/internal/chat")
public class ChatInternalController {

    @Resource
    private ChatInternalService chatInternalService;

    /**
     * 17.6.1 拉取会话上下文。
     *
     * <p>会话归属由 Java 校验，不匹配抛 1004（HTTP 403 语义由全局处理器转换）。</p>
     */
    @GetMapping("/sessions/{sessionId}/context")
    public Result<ChatContextVO> context(@PathVariable Long sessionId,
                                         @RequestParam Long userId) {
        return Result.success(chatInternalService.loadContext(sessionId, userId));
    }

    /**
     * 17.6.2 消息落库。
     *
     * <p>一次调用写入用户消息与 AI 回复两条 chat_message、更新会话计数，并写一条 ai_usage_log。</p>
     *
     * <p>saveParam=false：请求体是完整对话内容与引用片段，体量大且含隐私，
     * 不落操作日志参数；成功留痕由 ChatInternalService#saveMessages 的 info 日志承担。</p>
     */
    @OperationLog(title = "AI 服务消息落库", businessType = BusinessType.INSERT, saveParam = false)
    @PostMapping("/messages")
    public Result<Map<String, Object>> saveMessages(@Valid @RequestBody SaveMessagesRequest request) {
        Long messageId = chatInternalService.saveMessages(request);
        return Result.success(Map.of("messageId", String.valueOf(messageId)));
    }
}